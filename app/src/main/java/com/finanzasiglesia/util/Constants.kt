package com.finanzasiglesia.util

object Constants {
    const val DATABASE_NAME = "finanzas_iglesia.db"
    const val DATASTORE_NAME = "finanzas_iglesia_prefs"
    const val CURRENCY_CODE = "USD"
    const val CURRENCY_SYMBOL = "$"
    const val SYNC_PORT = 8988
    const val SYNC_PROTOCOL_VERSION = 1
    const val SESSION_TIMEOUT_MILLIS = 10 * 60 * 1000L
    const val MAX_LOGIN_ATTEMPTS = 5
    const val LOCKOUT_MILLIS = 5 * 60 * 1000L
    const val MIN_PASSWORD_LENGTH = 8
    const val PIN_LENGTH = 6
    const val MAX_RECEIPT_BYTES = 6 * 1024 * 1024
    const val APP_VERSION_FALLBACK = "1.0.0"

    val EL_SALVADOR_DEPARTMENTS = listOf(
        "Ahuachapán", "Cabañas", "Chalatenango", "Cuscatlán", "La Libertad",
        "La Paz", "La Unión", "Morazán", "San Miguel", "San Salvador",
        "San Vicente", "Santa Ana", "Sonsonate", "Usulután"
    )

    val DEFAULT_INCOME_CATEGORIES = listOf(
        "Ofrendas", "Donaciones", "Actividades", "Diezmos", "Aportes", "Otros ingresos"
    )

    val DEFAULT_EXPENSE_CATEGORIES = listOf(
        "Insumos para actividades", "Compras", "Alimentación", "Materiales",
        "Servicios", "Transporte", "Mantenimiento", "Ayuda social",
        "Construcción", "Otros gastos"
    )

    val SUGGESTED_FUNDS = listOf(
        "Fondo general", "Fondo de ofrendas", "Fondo de actividades", "Fondo de construcción",
        "Fondo de misiones", "Fondo de ayuda social", "Fondo de diezmos"
    )

    val SUGGESTED_DEPARTMENTS = listOf(
        "Departamento de Jóvenes", "Concilio Femenil", "Concilio de Caballeros",
        "Escuela Dominical", "Departamento de Evangelismo", "Departamento de Misiones",
        "Departamento de Construcción", "Administración General"
    )
}
