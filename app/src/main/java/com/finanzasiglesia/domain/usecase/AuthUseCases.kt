package com.finanzasiglesia.domain.usecase

import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.FundDraft
import com.finanzasiglesia.domain.model.RegisterDepartmentDraft
import com.finanzasiglesia.domain.model.RegisterRequest
import com.finanzasiglesia.domain.model.SetupRequest
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.AuthRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.security.CredentialPolicy
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import com.finanzasiglesia.util.appRunCatching
import javax.inject.Inject

class RegisterUserUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(request: RegisterRequest): Result<UserSession> = appRunCatching {
        val fullName = request.fullName.trim()
        if (fullName.length < 3) throw AppException("El nombre completo debe tener al menos 3 caracteres.")
        CredentialPolicy.validateUsername(request.username)?.let { throw AppException(it) }
        CredentialPolicy.validatePassword(request.password, "La contraseña")?.let { throw AppException(it) }
        val pin = request.pin?.trim()?.takeIf { it.isNotBlank() }
        if (pin != null) CredentialPolicy.validatePin(pin)?.let { throw AppException(it) }

        val creatingChurch = request.churchId.isNullOrBlank()
        val churchName = request.churchName.trim()
        val pastorName = request.pastorName.trim()
        if (creatingChurch) {
            if (churchName.length < 3) throw AppException("El nombre de la iglesia debe tener al menos 3 caracteres.")
            if (pastorName.length < 3) throw AppException("Indique el nombre del pastor de la iglesia (mínimo 3 caracteres).")
        }

        if (request.departments.isEmpty()) {
            throw AppException("Agregue al menos un departamento al que pertenece.")
        }
        val cleanedDepts = request.departments.mapIndexed { index, dept ->
            val cleanName = dept.name.trim()
            if (dept.departmentId.isNullOrBlank() && cleanName.length < 3) {
                throw AppException("El nombre del departamento #${index + 1} debe tener al menos 3 caracteres.")
            }
            RegisterDepartmentDraft(
                departmentId = dept.departmentId?.takeIf { it.isNotBlank() },
                name = cleanName,
                role = dept.role
            )
        }
        val keys = cleanedDepts.map { it.departmentId ?: it.name.lowercase() }
        if (keys.toSet().size != keys.size) {
            throw AppException("No seleccione ni repita el mismo departamento más de una vez.")
        }

        authRepository.registerUser(
            request.copy(
                fullName = fullName,
                username = request.username.trim().lowercase(),
                pin = pin,
                churchId = request.churchId?.takeIf { it.isNotBlank() },
                churchName = churchName,
                pastorName = pastorName,
                position = request.position.trim().ifBlank { request.role.label },
                departments = cleanedDepts
            )
        )
    }
}

class SelectDepartmentUseCase @Inject constructor(
    private val sessionRepository: SessionRepository
) {
    suspend operator fun invoke(departmentId: String): Result<Unit> = appRunCatching {
        sessionRepository.selectDepartment(departmentId)
    }
}

class SwitchDepartmentUseCase @Inject constructor(
    private val sessionRepository: SessionRepository
) {
    suspend operator fun invoke() = sessionRepository.clearActiveDepartment()
}

class SetupChurchUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(request: SetupRequest): Result<UserSession> = appRunCatching {
        val churchName = request.churchName.trim()
        if (churchName.length < 3) throw AppException("El nombre de la iglesia debe tener al menos 3 caracteres.")
        if (request.address.trim().isBlank()) throw AppException("La dirección de la iglesia es obligatoria.")
        if (request.municipality.trim().isBlank()) throw AppException("El municipio es obligatorio.")
        if (request.department.trim().isBlank()) throw AppException("Seleccione el departamento de El Salvador.")
        if (request.pastorName.trim().length < 3) throw AppException("Indique el nombre del pastor o representante.")

        validatePerson("administrador", request.adminFullName, request.adminUsername, request.adminPassword, request.adminPin)
        validatePerson("secretario/a", request.secretaryFullName, request.secretaryUsername, request.secretaryPassword, request.secretaryPin)
        validatePerson("tesorero/a", request.treasurerFullName, request.treasurerUsername, request.treasurerPassword, request.treasurerPin)
        val usernames = listOf(request.adminUsername, request.secretaryUsername, request.treasurerUsername).map { it.trim().lowercase() }
        if (usernames.toSet().size != usernames.size) {
            throw AppException("Los nombres de usuario del administrador, secretario y tesorero deben ser diferentes.")
        }

        if (request.departmentName.trim().length < 3) throw AppException("El nombre del primer departamento debe tener al menos 3 caracteres.")
        if (request.funds.isEmpty()) throw AppException("Debe configurar al menos un fondo inicial.")
        val cleanedFunds = request.funds.mapIndexed { index, fund ->
            val name = fund.name.trim()
            if (name.length < 3) throw AppException("El nombre del fondo #${index + 1} debe tener al menos 3 caracteres.")
            val cents = Money.parseToCents(fund.initialBalanceInput)
                ?: throw AppException("El saldo inicial de \"$name\" no es válido. Use un monto como 150.00.")
            if (cents < 0) throw AppException("El saldo inicial de \"$name\" no puede ser negativo.")
            FundDraft(name, fund.description.trim(), fund.initialBalanceInput.trim()) to name.lowercase()
        }
        if (cleanedFunds.map { it.second }.toSet().size != cleanedFunds.size) {
            throw AppException("No puede haber dos fondos iniciales con el mismo nombre.")
        }

        val periodStart = DateUtils.startOfDayUtc(DateUtils.toLocalDate(request.periodStart))
        val periodEnd = DateUtils.endOfDayUtc(DateUtils.toLocalDate(request.periodEnd))
        if (periodStart > periodEnd) throw AppException("La fecha de inicio del período no puede ser posterior a la de fin.")
        val periodName = request.periodName.trim().ifBlank { "Período ${DateUtils.toLocalDate(periodStart).year}" }
        if (periodName.length < 3) throw AppException("El nombre del período financiero debe tener al menos 3 caracteres.")

        authRepository.setupChurch(
            request.copy(
                churchName = churchName,
                address = request.address.trim(),
                municipality = request.municipality.trim(),
                department = request.department.trim(),
                contactPhone = request.contactPhone.trim(),
                contactEmail = request.contactEmail.trim(),
                pastorName = request.pastorName.trim(),
                adminFullName = request.adminFullName.trim(),
                adminUsername = request.adminUsername.trim().lowercase(),
                adminPin = request.adminPin?.trim()?.takeIf { it.isNotBlank() },
                departmentName = request.departmentName.trim(),
                departmentDescription = request.departmentDescription.trim(),
                secretaryFullName = request.secretaryFullName.trim(),
                secretaryUsername = request.secretaryUsername.trim().lowercase(),
                secretaryPin = request.secretaryPin?.trim()?.takeIf { it.isNotBlank() },
                treasurerFullName = request.treasurerFullName.trim(),
                treasurerUsername = request.treasurerUsername.trim().lowercase(),
                treasurerPin = request.treasurerPin?.trim()?.takeIf { it.isNotBlank() },
                funds = cleanedFunds.map { it.first },
                periodName = periodName,
                periodStart = periodStart,
                periodEnd = periodEnd
            )
        )
    }

    private fun validatePerson(label: String, fullName: String, username: String, password: String, pin: String?) {
        if (fullName.trim().length < 3) throw AppException("El nombre completo del $label debe tener al menos 3 caracteres.")
        CredentialPolicy.validateUsername(username)?.let { throw AppException("Usuario del $label: $it") }
        CredentialPolicy.validatePassword(password, "La contraseña del $label")?.let { throw AppException(it) }
        if (!pin.isNullOrBlank()) {
            CredentialPolicy.validatePin(pin.trim())?.let { throw AppException("PIN del $label: $it") }
        }
    }
}

class LoginUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(username: String, credential: String): Result<UserSession> =
        appRunCatching { authRepository.login(username.trim(), credential) }
}

class LogoutUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke() {
        authRepository.logout()
    }
}

class UpdateProfileUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(
        fullName: String,
        position: String,
        photoPath: String?,
        newPin: String?,
        removePin: Boolean
    ): Result<UserSession> = appRunCatching {
        if (fullName.trim().length < 3) throw AppException("El nombre completo debe tener al menos 3 caracteres.")
        if (!removePin && !newPin.isNullOrBlank()) {
            CredentialPolicy.validatePin(newPin)?.let { throw AppException(it) }
        }
        authRepository.updateOwnProfile(
            fullName = fullName.trim(),
            position = position.trim(),
            photoPath = photoPath,
            newPin = newPin?.trim()?.takeIf { it.isNotBlank() && !removePin },
            removePin = removePin
        )
    }
}

class ChangePasswordUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(currentPassword: String, newPassword: String): Result<Unit> = appRunCatching {
        if (currentPassword.isBlank()) throw AppException("Ingrese su contraseña actual.")
        CredentialPolicy.validatePassword(newPassword, "La nueva contraseña")?.let { throw AppException(it) }
        authRepository.changeOwnPassword(currentPassword, newPassword)
    }
}
