package com.finanzasiglesia.domain

/** Error de negocio con mensaje apto para mostrar al usuario. */
class AppException(message: String, val code: String = "APP_ERROR") : Exception(message)
