package com.finanzasiglesia.domain.usecase

import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.AccountingPeriod
import com.finanzasiglesia.domain.model.AccountStatus
import com.finanzasiglesia.domain.model.Church
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentDraft
import com.finanzasiglesia.domain.model.Fund
import com.finanzasiglesia.domain.model.FundDraft
import com.finanzasiglesia.domain.model.FundUpdateDraft
import com.finanzasiglesia.domain.model.PeriodDraft
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.TransactionCategory
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.User
import com.finanzasiglesia.domain.model.UserDraft
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.model.defaultPermissionsFor
import com.finanzasiglesia.domain.repository.CategoryRepository
import com.finanzasiglesia.domain.repository.ChurchRepository
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.FundRepository
import com.finanzasiglesia.domain.repository.PeriodRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.repository.UserRepository
import com.finanzasiglesia.domain.security.CredentialPolicy
import com.finanzasiglesia.domain.security.PasswordHasher
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import com.finanzasiglesia.util.appRunCatching
import javax.inject.Inject

class SaveDepartmentUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: DepartmentRepository
) {
    suspend operator fun invoke(draft: DepartmentDraft): Result<Department> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.ADMINISTRAR_DEPARTAMENTOS)
        if (draft.name.trim().length < 3) throw AppException("El nombre del departamento debe tener al menos 3 caracteres.")
        repository.saveDepartment(actor, draft.copy(name = draft.name.trim(), description = draft.description.trim()))
    }
}

class CreateFundUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: FundRepository
) {
    suspend operator fun invoke(departmentId: String, draft: FundDraft): Result<Fund> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.ADMINISTRAR_FONDOS)
        actor.requireActiveDepartment(departmentId)
        val cents = Money.parseToCents(draft.initialBalanceInput)
            ?: throw AppException("El saldo inicial no es un monto válido. Use por ejemplo 150.00.")
        if (cents < 0) throw AppException("El saldo inicial no puede ser negativo.")
        repository.createFund(actor, departmentId, draft.copy(name = draft.name.trim(), description = draft.description.trim()), cents)
    }
}

class UpdateFundUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: FundRepository
) {
    suspend operator fun invoke(fundId: String, draft: FundUpdateDraft): Result<Fund> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.ADMINISTRAR_FONDOS)
        val fund = repository.getFund(fundId) ?: throw AppException("Fondo no encontrado.")
        actor.requireActiveDepartment(fund.departmentId)
        if (fund.churchId != actor.churchId) throw AppException("El fondo no pertenece a su iglesia.")
        repository.updateFund(actor, fundId, draft.copy(name = draft.name.trim(), description = draft.description.trim()))
    }
}

class CreateUserUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: UserRepository,
    private val hasher: PasswordHasher
) {
    suspend operator fun invoke(draft: UserDraft): Result<User> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.ADMINISTRAR_USUARIOS)
        if (draft.fullName.trim().length < 3) throw AppException("El nombre completo debe tener al menos 3 caracteres.")
        CredentialPolicy.validateUsername(draft.username)?.let { throw AppException(it) }
        CredentialPolicy.validatePassword(draft.password, "La contraseña")?.let { throw AppException(it) }
        val pin = draft.pin?.trim()?.takeIf { it.isNotBlank() }
        if (pin != null) CredentialPolicy.validatePin(pin)?.let { throw AppException(it) }
        val permissions = when {
            draft.role == UserRole.ADMIN_GENERAL -> PermissionCode.entries.toSet()
            draft.permissions != null -> draft.permissions
            else -> defaultPermissionsFor(draft.role)
        }
        repository.createUser(
            actor = actor,
            draft = draft.copy(
                fullName = draft.fullName.trim(), username = draft.username.trim().lowercase(),
                position = draft.position.trim(), password = "", pin = null, permissions = permissions
            ),
            passwordHash = hasher.hash(draft.password),
            pinHash = pin?.let(hasher::hash)
        )
    }
}

class UpdateUserUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: UserRepository,
    private val hasher: PasswordHasher
) {
    suspend operator fun invoke(
        userId: String,
        draft: UserDraft,
        removePin: Boolean = false
    ): Result<User> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.ADMINISTRAR_USUARIOS)
        if (draft.fullName.trim().length < 3) throw AppException("El nombre completo debe tener al menos 3 caracteres.")
        CredentialPolicy.validateUsername(draft.username)?.let { throw AppException(it) }
        val newPasswordHash = if (draft.password.isNotBlank()) {
            CredentialPolicy.validatePassword(draft.password, "La nueva contraseña")?.let { throw AppException(it) }
            hasher.hash(draft.password)
        } else null
        val pin = draft.pin?.trim()?.takeIf { it.isNotBlank() && !removePin }
        if (pin != null) CredentialPolicy.validatePin(pin)?.let { throw AppException(it) }
        val permissions = when {
            draft.role == UserRole.ADMIN_GENERAL -> PermissionCode.entries.toSet()
            draft.permissions != null -> draft.permissions
            else -> defaultPermissionsFor(draft.role)
        }
        repository.updateUser(
            actor = actor,
            userId = userId,
            draft = draft.copy(
                fullName = draft.fullName.trim(), username = draft.username.trim().lowercase(),
                position = draft.position.trim(), password = "", pin = null,
                status = draft.status,
                permissions = permissions
            ),
            newPasswordHash = newPasswordHash,
            newPinHash = pin?.let(hasher::hash),
            removePin = removePin
        )
    }
}

class UpdateChurchUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: ChurchRepository
) {
    suspend operator fun invoke(
        churchId: String,
        name: String,
        address: String,
        municipality: String,
        department: String,
        contactPhone: String,
        contactEmail: String,
        pastorName: String,
        active: Boolean
    ): Result<Church> = appRunCatching {
        val actor = session.requireContext()
        if (!actor.isAdmin) throw AppException("Solo el administrador general puede modificar los datos de la iglesia.")
        repository.updateChurch(
            actor, churchId, name, address, municipality, department, contactPhone, contactEmail, pastorName, active
        )
    }
}

class CreateCategoryUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: CategoryRepository
) {
    suspend operator fun invoke(name: String, type: TransactionType): Result<TransactionCategory> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.ADMINISTRAR_FONDOS)
        if (type != TransactionType.INGRESO && type != TransactionType.EGRESO) {
            throw AppException("Seleccione si la categoría es de ingreso o de egreso.")
        }
        repository.createCategory(actor, name, type)
    }
}

class SetCategoryActiveUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: CategoryRepository
) {
    suspend operator fun invoke(categoryId: String, active: Boolean): Result<TransactionCategory> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.ADMINISTRAR_FONDOS)
        repository.setCategoryActive(actor, categoryId, active)
    }
}

class CreatePeriodUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: PeriodRepository
) {
    suspend operator fun invoke(name: String, startDate: Long, endDate: Long): Result<AccountingPeriod> = appRunCatching {
        val actor = session.requireContext()
        if (!actor.isAdmin) throw AppException("Solo el administrador general puede crear períodos financieros.")
        val start = DateUtils.startOfDayUtc(DateUtils.toLocalDate(startDate))
        val end = DateUtils.endOfDayUtc(DateUtils.toLocalDate(endDate))
        if (start > end) throw AppException("La fecha de inicio no puede ser posterior a la fecha de fin.")
        repository.createPeriod(actor, PeriodDraft(name.trim(), start, end))
    }
}

class SetPeriodStatusUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: PeriodRepository
) {
    suspend operator fun invoke(periodId: String, close: Boolean, reason: String?): Result<AccountingPeriod> = appRunCatching {
        val actor = session.requireContext()
        if (!actor.isAdmin) throw AppException("Solo el administrador general puede cerrar o reabrir períodos.")
        if (!close && reason.isNullOrBlank()) {
            throw AppException("Indique el motivo para reabrir el período (mínimo 5 caracteres).")
        }
        repository.setPeriodStatus(actor, periodId, close, reason)
    }
}
