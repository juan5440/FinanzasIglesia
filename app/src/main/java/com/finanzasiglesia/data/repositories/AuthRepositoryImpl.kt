package com.finanzasiglesia.data.repositories

import androidx.room.withTransaction
import com.finanzasiglesia.data.dao.AuthDao
import com.finanzasiglesia.data.dao.CategoryDao
import com.finanzasiglesia.data.dao.ChurchDao
import com.finanzasiglesia.data.dao.DepartmentDao
import com.finanzasiglesia.data.dao.DepartmentMemberDao
import com.finanzasiglesia.data.dao.FundDao
import com.finanzasiglesia.data.dao.PeriodDao
import com.finanzasiglesia.data.dao.PermissionDao
import com.finanzasiglesia.data.database.AppDatabase
import com.finanzasiglesia.data.entities.AccountingPeriodEntity
import com.finanzasiglesia.data.entities.ChurchEntity
import com.finanzasiglesia.data.entities.DepartmentEntity
import com.finanzasiglesia.data.entities.DepartmentMemberEntity
import com.finanzasiglesia.data.entities.FundEntity
import com.finanzasiglesia.data.entities.TransactionCategoryEntity
import com.finanzasiglesia.data.entities.UserEntity
import com.finanzasiglesia.data.entities.UserPermissionEntity
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.AccountStatus
import com.finanzasiglesia.domain.model.ChurchStatus
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.FundStatus
import com.finanzasiglesia.domain.model.MemberRole
import com.finanzasiglesia.domain.model.PeriodStatus
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.RegisterRequest
import com.finanzasiglesia.domain.model.SetupRequest
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.model.defaultPermissionsFor
import com.finanzasiglesia.domain.repository.AuthRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.security.CredentialPolicy
import com.finanzasiglesia.domain.security.PasswordHasher
import com.finanzasiglesia.util.Constants
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import com.finanzasiglesia.util.normalizedUsername
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val authDao: AuthDao,
    private val churchDao: ChurchDao,
    private val permissionDao: PermissionDao,
    private val departmentDao: DepartmentDao,
    private val memberDao: DepartmentMemberDao,
    private val fundDao: FundDao,
    private val categoryDao: CategoryDao,
    private val periodDao: PeriodDao,
    private val hasher: PasswordHasher,
    private val session: SessionRepository,
    private val sessionBuilder: SessionBuilder,
    private val auditWriter: AuditWriter,
    private val json: Json
) : AuthRepository {

    override suspend fun login(username: String, credential: String): UserSession {
        val normalized = username.normalizedUsername()
        if (normalized.isBlank() || credential.isBlank()) {
            throw AppException("Ingrese su usuario y contraseña o PIN.")
        }
        val user = authDao.getUserByUsername(normalized)
            ?: throw AppException("Usuario o contraseña incorrectos.")
        val now = System.currentTimeMillis()
        if (user.lockedUntil > now) {
            val minutes = ceil((user.lockedUntil - now) / 60_000.0).toInt().coerceAtLeast(1)
            throw AppException("Cuenta bloqueada temporalmente. Intente nuevamente en $minutes minuto(s).")
        }
        if (user.status != AccountStatus.ACTIVO.name) {
            throw AppException("La cuenta está inactiva. Contacte al administrador de la iglesia.")
        }
        val church = churchDao.getById(user.churchId)
        if (church == null || church.status != ChurchStatus.ACTIVA.name) {
            throw AppException("La iglesia está inactiva y no permite iniciar sesión. Contacte al administrador general.")
        }
        val passwordOk = hasher.verify(credential, user.passwordHash)
        val pinOk = user.pinHash != null && credential.length == Constants.PIN_LENGTH &&
            credential.all { it.isDigit() } && hasher.verify(credential, user.pinHash)
        if (!passwordOk && !pinOk) {
            val attempts = user.failedAttempts + 1
            if (attempts >= Constants.MAX_LOGIN_ATTEMPTS) {
                authDao.updateUser(
                    user.copy(
                        failedAttempts = 0,
                        lockedUntil = now + Constants.LOCKOUT_MILLIS,
                        updatedAt = now
                    )
                )
                throw AppException("Demasiados intentos fallidos. La cuenta quedó bloqueada por 5 minutos.")
            }
            authDao.updateUser(user.copy(failedAttempts = attempts, updatedAt = now))
            val remaining = Constants.MAX_LOGIN_ATTEMPTS - attempts
            throw AppException("Usuario o contraseña incorrectos. Intentos restantes: $remaining.")
        }
        authDao.updateUser(
            user.copy(
                failedAttempts = 0,
                lockedUntil = 0L,
                lastAccessAt = now,
                updatedAt = now
            )
        )
        session.start(user.id)
        val built = sessionBuilder.buildSession(user.id, null)
            ?: throw AppException("No se pudo iniciar la sesión. Verifique que la cuenta esté activa.")
        if (built.activeDepartmentId != null) {
            session.selectDepartment(built.activeDepartmentId)
        }
        return session.currentSession() ?: built
    }

    override suspend fun registerUser(request: RegisterRequest, switchSession: Boolean): UserSession {
        val now = System.currentTimeMillis()
        val username = request.username.normalizedUsername()
        val fullName = request.fullName.trim()
        if (fullName.length < 3) throw AppException("El nombre completo debe tener al menos 3 caracteres.")
        if (request.departments.isEmpty()) throw AppException("Debe pertenecer al menos a un departamento.")

        val userId = UUID.randomUUID().toString()
        val resolvedDeptIds = mutableListOf<String>()

        db.withTransaction {
            if (authDao.countByUsernameExcluding(username, "") > 0) {
                throw AppException("El usuario \"$username\" ya existe. Elija otro nombre de usuario.")
            }

            val existingChurches = churchDao.getAll()
            val matchedChurch = when {
                !request.churchId.isNullOrBlank() -> churchDao.getById(request.churchId)
                    ?: throw AppException("La iglesia seleccionada no existe.")
                else -> existingChurches.firstOrNull {
                    it.name.equals(request.churchName.trim(), ignoreCase = true)
                }
            }

            val churchId: String
            if (matchedChurch != null) {
                if (matchedChurch.status != ChurchStatus.ACTIVA.name) {
                    throw AppException("La iglesia seleccionada está inactiva y no admite nuevos registros.")
                }
                churchId = matchedChurch.id
                if (matchedChurch.pastorName.isBlank() && request.pastorName.trim().isNotBlank()) {
                    churchDao.update(matchedChurch.copy(pastorName = request.pastorName.trim(), updatedAt = now))
                }
            } else {
                val cleanChurch = request.churchName.trim()
                val cleanPastor = request.pastorName.trim()
                if (cleanChurch.length < 3) throw AppException("El nombre de la iglesia debe tener al menos 3 caracteres.")
                if (cleanPastor.length < 3) throw AppException("El nombre del pastor debe tener al menos 3 caracteres.")

                churchId = UUID.randomUUID().toString()
                val church = ChurchEntity(
                    id = churchId,
                    name = cleanChurch,
                    address = "",
                    municipality = "",
                    department = "",
                    contactPhone = "",
                    contactEmail = "",
                    pastorName = cleanPastor,
                    status = ChurchStatus.ACTIVA.name,
                    createdAt = now,
                    updatedAt = now
                )
                churchDao.insert(church)

                Constants.DEFAULT_INCOME_CATEGORIES.forEach { name ->
                    categoryDao.insert(
                        TransactionCategoryEntity(
                            id = UUID.randomUUID().toString(), churchId = churchId, name = name,
                            type = TransactionType.INGRESO.name, isDefault = true, active = true,
                            createdAt = now, updatedAt = now
                        )
                    )
                }
                Constants.DEFAULT_EXPENSE_CATEGORIES.forEach { name ->
                    categoryDao.insert(
                        TransactionCategoryEntity(
                            id = UUID.randomUUID().toString(), churchId = churchId, name = name,
                            type = TransactionType.EGRESO.name, isDefault = true, active = true,
                            createdAt = now, updatedAt = now
                        )
                    )
                }

                val year = DateUtils.today().year
                val period = AccountingPeriodEntity(
                    id = UUID.randomUUID().toString(),
                    churchId = churchId,
                    name = "Período $year",
                    startDate = DateUtils.startOfDayUtc(LocalDate.of(year, 1, 1)),
                    endDate = DateUtils.endOfDayUtc(LocalDate.of(year, 12, 31)),
                    status = PeriodStatus.ABIERTO.name,
                    createdAt = now,
                    updatedAt = now,
                    updatedBy = userId
                )
                periodDao.insert(period)

                auditWriter.log(churchId, userId, null, "CONFIGURACION_INICIAL", "IGLESIA", churchId, afterJson = json.encodeAudit(church), now = now)
                auditWriter.log(churchId, userId, null, "CREAR_PERIODO", "PERIODO", period.id, afterJson = json.encodeAudit(period), now = now)
            }

            val user = newUser(
                id = userId,
                churchId = churchId,
                fullName = fullName,
                position = request.position.trim().ifBlank { request.role.label },
                username = username,
                password = request.password,
                pin = request.pin,
                role = request.role,
                now = now
            )
            authDao.insertUser(user)
            insertPermissions(user.id, defaultPermissionsFor(request.role))
            auditWriter.log(churchId, userId, null, "REGISTRAR_USUARIO", "USUARIO", user.id, afterJson = user.toAuditJson(), now = now)

            val existingDepartments = departmentDao.getRowsByChurch(churchId).map { it.department }
            request.departments.forEach { deptDraft ->
                val matchedDept = when {
                    !deptDraft.departmentId.isNullOrBlank() -> existingDepartments.firstOrNull { it.id == deptDraft.departmentId }
                    else -> existingDepartments.firstOrNull { it.name.equals(deptDraft.name.trim(), ignoreCase = true) }
                }

                val deptId: String
                if (matchedDept != null) {
                    if (matchedDept.status != DepartmentStatus.ACTIVO.name) {
                        throw AppException("El departamento \"${matchedDept.name}\" está inactivo.")
                    }
                    deptId = matchedDept.id
                    val updatedDept = when {
                        deptDraft.role == MemberRole.SECRETARIO && matchedDept.secretaryUserId == null ->
                            matchedDept.copy(secretaryUserId = userId, updatedAt = now, updatedBy = userId)
                        deptDraft.role == MemberRole.TESORERO && matchedDept.treasurerUserId == null ->
                            matchedDept.copy(treasurerUserId = userId, updatedAt = now, updatedBy = userId)
                        else -> null
                    }
                    if (updatedDept != null) {
                        departmentDao.update(updatedDept)
                    }
                } else {
                    val cleanDeptName = deptDraft.name.trim()
                    if (cleanDeptName.length < 3) {
                        throw AppException("El nombre del departamento debe tener al menos 3 caracteres.")
                    }
                    deptId = UUID.randomUUID().toString()
                    val newDept = DepartmentEntity(
                        id = deptId,
                        churchId = churchId,
                        name = cleanDeptName,
                        description = "",
                        secretaryUserId = if (deptDraft.role == MemberRole.SECRETARIO) userId else null,
                        treasurerUserId = if (deptDraft.role == MemberRole.TESORERO) userId else null,
                        status = DepartmentStatus.ACTIVO.name,
                        createdAt = now,
                        updatedAt = now,
                        updatedBy = userId
                    )
                    departmentDao.insert(newDept)
                    auditWriter.log(churchId, userId, deptId, "CREAR_DEPARTAMENTO", "DEPARTAMENTO", deptId, afterJson = json.encodeAudit(newDept), now = now)

                    val defaultFund = FundEntity(
                        id = UUID.randomUUID().toString(),
                        churchId = churchId,
                        departmentId = deptId,
                        name = "Fondo general",
                        description = "Fondo inicial del departamento",
                        initialBalanceCents = 0L,
                        status = FundStatus.ACTIVO.name,
                        createdAt = now,
                        updatedAt = now,
                        updatedBy = userId
                    )
                    fundDao.insert(defaultFund)
                    auditWriter.log(churchId, userId, deptId, "CREAR_FONDO", "FONDO", defaultFund.id, afterJson = json.encodeAudit(defaultFund), now = now)
                }

                resolvedDeptIds += deptId
                memberDao.upsert(
                    DepartmentMemberEntity(
                        id = UUID.randomUUID().toString(),
                        churchId = churchId,
                        departmentId = deptId,
                        userId = userId,
                        role = deptDraft.role.name,
                        joinedAt = now,
                        updatedAt = now
                    )
                )
            }
        }

        if (switchSession) {
            session.start(userId)
            if (resolvedDeptIds.size == 1) {
                session.selectDepartment(resolvedDeptIds.first())
            } else {
                session.clearActiveDepartment()
            }
            return session.currentSession()
                ?: sessionBuilder.buildSession(userId, resolvedDeptIds.singleOrNull())
                ?: throw AppException("La cuenta se registró, pero no se pudo iniciar la sesión.")
        }
        return sessionBuilder.buildSession(userId, resolvedDeptIds.singleOrNull())
            ?: throw AppException("La cuenta se registró, pero no se pudo cargar el perfil.")
    }

    override suspend fun logout() {
        session.clear()
    }

    override suspend fun setupChurch(request: SetupRequest, switchSession: Boolean): UserSession {
        val now = System.currentTimeMillis()
        val adminUsername = request.adminUsername.normalizedUsername()
        val secretaryUsername = request.secretaryUsername.normalizedUsername()
        val treasurerUsername = request.treasurerUsername.normalizedUsername()
        if (adminUsername == secretaryUsername || adminUsername == treasurerUsername || secretaryUsername == treasurerUsername) {
            throw AppException("Los nombres de usuario del administrador, secretario y tesorero deben ser diferentes.")
        }
        val parsedFunds = request.funds.map { draft ->
            val cents = Money.parseToCents(draft.initialBalanceInput)
                ?: throw AppException("El saldo inicial de \"${draft.name.ifBlank { "fondo" }}\" no es un monto válido. Use por ejemplo 150.00.")
            draft to cents
        }
        val churchId = UUID.randomUUID().toString()
        val adminId = UUID.randomUUID().toString()
        val secretaryId = UUID.randomUUID().toString()
        val treasurerId = UUID.randomUUID().toString()
        val departmentId = UUID.randomUUID().toString()

        db.withTransaction {
            listOf(adminUsername, secretaryUsername, treasurerUsername).forEach { username ->
                if (authDao.countByUsernameExcluding(username, "") > 0) {
                    throw AppException("El usuario \"$username\" ya existe. Elija otro nombre de usuario.")
                }
            }
            val church = ChurchEntity(
                id = churchId, name = request.churchName.trim(), address = request.address.trim(),
                municipality = request.municipality.trim(), department = request.department.trim(),
                contactPhone = request.contactPhone.trim(), contactEmail = request.contactEmail.trim(),
                pastorName = request.pastorName.trim(), status = ChurchStatus.ACTIVA.name,
                createdAt = now, updatedAt = now
            )
            churchDao.insert(church)

            val admin = newUser(
                id = adminId, churchId = churchId, fullName = request.adminFullName.trim(),
                position = "Administrador general", username = adminUsername,
                password = request.adminPassword, pin = request.adminPin, role = UserRole.ADMIN_GENERAL,
                now = now
            )
            val secretary = newUser(
                id = secretaryId, churchId = churchId, fullName = request.secretaryFullName.trim(),
                position = "Secretario/a", username = secretaryUsername,
                password = request.secretaryPassword, pin = request.secretaryPin, role = UserRole.SECRETARIO,
                now = now
            )
            val treasurer = newUser(
                id = treasurerId, churchId = churchId, fullName = request.treasurerFullName.trim(),
                position = "Tesorero/a", username = treasurerUsername,
                password = request.treasurerPassword, pin = request.treasurerPin, role = UserRole.TESORERO,
                now = now
            )
            listOf(admin, secretary, treasurer).forEach { user ->
                authDao.insertUser(user)
                insertPermissions(user.id, defaultPermissionsFor(UserRole.from(user.roleId)))
            }

            val department = DepartmentEntity(
                id = departmentId, churchId = churchId, name = request.departmentName.trim(),
                description = request.departmentDescription.trim(),
                secretaryUserId = secretaryId, treasurerUserId = treasurerId,
                status = DepartmentStatus.ACTIVO.name, createdAt = now, updatedAt = now, updatedBy = adminId
            )
            departmentDao.insert(department)
            memberDao.insert(
                DepartmentMemberEntity(
                    id = UUID.randomUUID().toString(), churchId = churchId, departmentId = departmentId,
                    userId = secretaryId, role = MemberRole.SECRETARIO.name, joinedAt = now, updatedAt = now
                )
            )
            memberDao.insert(
                DepartmentMemberEntity(
                    id = UUID.randomUUID().toString(), churchId = churchId, departmentId = departmentId,
                    userId = treasurerId, role = MemberRole.TESORERO.name, joinedAt = now, updatedAt = now
                )
            )

            val categoryEntities = mutableListOf<TransactionCategoryEntity>()
            Constants.DEFAULT_INCOME_CATEGORIES.forEach { name ->
                categoryEntities += TransactionCategoryEntity(
                    id = UUID.randomUUID().toString(), churchId = churchId, name = name,
                    type = TransactionType.INGRESO.name, isDefault = true, active = true,
                    createdAt = now, updatedAt = now
                )
            }
            Constants.DEFAULT_EXPENSE_CATEGORIES.forEach { name ->
                categoryEntities += TransactionCategoryEntity(
                    id = UUID.randomUUID().toString(), churchId = churchId, name = name,
                    type = TransactionType.EGRESO.name, isDefault = true, active = true,
                    createdAt = now, updatedAt = now
                )
            }
            categoryEntities.forEach { categoryDao.insert(it) }

            val fundEntities = parsedFunds.map { (draft, cents) ->
                FundEntity(
                    id = UUID.randomUUID().toString(), churchId = churchId, departmentId = departmentId,
                    name = draft.name.trim(), description = draft.description.trim(),
                    initialBalanceCents = cents, status = FundStatus.ACTIVO.name,
                    createdAt = now, updatedAt = now, updatedBy = adminId
                )
            }
            fundEntities.forEach { fundDao.insert(it) }

            val period = AccountingPeriodEntity(
                id = UUID.randomUUID().toString(), churchId = churchId, name = request.periodName.trim(),
                startDate = request.periodStart, endDate = request.periodEnd,
                status = PeriodStatus.ABIERTO.name, createdAt = now, updatedAt = now, updatedBy = adminId
            )
            periodDao.insert(period)

            auditWriter.log(churchId, adminId, null, "CONFIGURACION_INICIAL", "IGLESIA", churchId, afterJson = json.encodeAudit(church), now = now)
            listOf(admin, secretary, treasurer).forEach { user ->
                auditWriter.log(churchId, adminId, null, "CREAR_USUARIO", "USUARIO", user.id, afterJson = user.toAuditJson(), now = now)
            }
            auditWriter.log(churchId, adminId, departmentId, "CREAR_DEPARTAMENTO", "DEPARTAMENTO", departmentId, afterJson = json.encodeAudit(department), now = now)
            fundEntities.forEach { fund ->
                auditWriter.log(churchId, adminId, departmentId, "CREAR_FONDO", "FONDO", fund.id, afterJson = json.encodeAudit(fund), now = now)
            }
            auditWriter.log(churchId, adminId, null, "CREAR_PERIODO", "PERIODO", period.id, afterJson = json.encodeAudit(period), now = now)
        }

        if (switchSession) {
            session.start(adminId)
            return session.currentSession() ?: sessionBuilder.buildSession(adminId)
                ?: throw AppException("La iglesia se creó, pero no se pudo iniciar la sesión del administrador.")
        }
        return sessionBuilder.buildSession(adminId)
            ?: throw AppException("La iglesia se creó, pero no se pudo cargar el perfil del administrador.")
    }

    override suspend fun updateOwnProfile(
        fullName: String,
        position: String,
        photoPath: String?,
        newPin: String?,
        removePin: Boolean
    ): UserSession {
        val current = session.requireSession()
        val user = authDao.getUserById(current.userId) ?: throw AppException("Usuario no encontrado.")
        val cleanName = fullName.trim()
        if (cleanName.length < 3) throw AppException("El nombre completo debe tener al menos 3 caracteres.")
        val cleanPosition = position.trim()
        var newPinHash = user.pinHash
        if (removePin) {
            newPinHash = null
        } else if (!newPin.isNullOrBlank()) {
            CredentialPolicy.validatePin(newPin)?.let { throw AppException(it) }
            newPinHash = hasher.hash(newPin)
        }
        val now = System.currentTimeMillis()
        val updated = user.copy(
            fullName = cleanName,
            position = cleanPosition,
            photoPath = photoPath,
            pinHash = newPinHash,
            updatedAt = now
        )
        db.withTransaction {
            authDao.updateUser(updated)
            auditWriter.log(
                churchId = user.churchId, userId = user.id, departmentId = null,
                action = "ACTUALIZAR_PERFIL", entityType = "USUARIO", entityId = user.id,
                beforeJson = user.toAuditJson(), afterJson = updated.toAuditJson(),
                now = now
            )
        }
        return session.currentSession() ?: sessionBuilder.buildSession(user.id)
            ?: throw AppException("No se pudo actualizar la sesión.")
    }

    override suspend fun changeOwnPassword(currentPassword: String, newPassword: String) {
        val current = session.requireSession()
        val user = authDao.getUserById(current.userId) ?: throw AppException("Usuario no encontrado.")
        if (!hasher.verify(currentPassword, user.passwordHash)) {
            throw AppException("La contraseña actual no es correcta.")
        }
        CredentialPolicy.validatePassword(newPassword, "La nueva contraseña")?.let { throw AppException(it) }
        if (hasher.verify(newPassword, user.passwordHash)) {
            throw AppException("La nueva contraseña debe ser diferente de la actual.")
        }
        val now = System.currentTimeMillis()
        db.withTransaction {
            authDao.updateUser(user.copy(passwordHash = hasher.hash(newPassword), updatedAt = now))
            auditWriter.log(
                churchId = user.churchId, userId = user.id, departmentId = null,
                action = "CAMBIAR_CONTRASEÑA", entityType = "USUARIO", entityId = user.id,
                afterJson = """{"passwordChanged":true}""", reason = "Cambio de contraseña por el propio usuario", now = now
            )
        }
    }

    private suspend fun insertPermissions(userId: String, permissions: Set<PermissionCode>) {
        permissionDao.insertAll(permissions.map { UserPermissionEntity(userId, it.name, true) })
    }

    private fun newUser(
        id: String,
        churchId: String,
        fullName: String,
        position: String,
        username: String,
        password: String,
        pin: String?,
        role: UserRole,
        now: Long
    ): UserEntity = UserEntity(
        id = id, churchId = churchId, fullName = fullName, photoPath = null, position = position,
        username = username, passwordHash = hasher.hash(password),
        pinHash = pin?.takeIf { it.isNotBlank() }?.let(hasher::hash),
        roleId = role.name, status = AccountStatus.ACTIVO.name, failedAttempts = 0,
        lockedUntil = 0L, lastAccessAt = 0L, createdAt = now, updatedAt = now
    )

    private fun UserEntity.toAuditJson(): String = buildJsonObject {
        put("id", id)
        put("churchId", churchId)
        put("fullName", fullName)
        put("position", position)
        put("username", username)
        put("role", roleId)
        put("status", status)
        put("hasPin", pinHash != null)
        put("permissions", "")
    }.toString()
}
