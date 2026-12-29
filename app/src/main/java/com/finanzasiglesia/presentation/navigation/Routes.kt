package com.finanzasiglesia.presentation.navigation

import androidx.lifecycle.SavedStateHandle

object Routes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val REGISTER = "register"
    const val LOGIN = "login"
    const val SELECT_DEPARTMENT = "select_department"

    const val INICIO = "inicio"
    const val MOVIMIENTOS = "movimientos"
    const val FONDOS = "fondos"
    const val REPORTES = "reportes"
    const val MAS = "mas"

    const val TX_DETAIL = "tx_detail/{id}"
    const val TX_FORM = "tx_form?type={type}&originalId={originalId}&deptId={deptId}"
    const val FUND_FORM = "fund_form?fundId={fundId}&deptId={deptId}"

    const val DEPARTMENTS = "departments"
    const val USERS = "users"
    const val USER_FORM = "user_form?userId={userId}"
    const val CATEGORIES = "categories"
    const val PERIODS = "periods"
    const val AUDIT = "audit"
    const val SYNC = "sync"
    const val BACKUPS = "backups"
    const val CHURCH = "church"
    const val PROFILE = "profile"
    const val ABOUT = "about"

    fun txDetail(id: String) = "tx_detail/$id"
    fun txForm(type: String, originalId: String? = null, deptId: String? = null): String {
        val o = originalId ?: ""
        val d = deptId ?: ""
        return "tx_form?type=$type&originalId=$o&deptId=$d"
    }
    fun fundForm(fundId: String? = null, deptId: String? = null) =
        "fund_form?fundId=${fundId ?: ""}&deptId=${deptId ?: ""}"
    fun userForm(userId: String? = null) = "user_form?userId=${userId ?: ""}"
}

/** Lee un argumento opcional de navegación como cadena no nula. */
fun SavedStateHandle.stringArg(key: String): String = get<String>(key).orEmpty()
