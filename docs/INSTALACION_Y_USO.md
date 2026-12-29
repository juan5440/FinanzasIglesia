# FINANZAS IGLESIA — Guía rápida de instalación y uso

> Consulta la documentación completa por tema:
> - **Para usuarios finales:** [`MANUAL_USUARIO.md`](MANUAL_USUARIO.md)
> - **Para compilación y entorno técnico:** [`INSTALACION_TECNICA.md`](INSTALACION_TECNICA.md)
> - **Para estructura y flujo de trabajo:** [`FLUJO_DE_TRABAJO.md`](FLUJO_DE_TRABAJO.md)
> - **Arquitectura y modelo de datos:** [`ARQUITECTURA.md`](ARQUITECTURA.md) · [`MODELO_ER.md`](MODELO_ER.md)

## 1. Descarga e instalación rápida del APK

- **APK debug listo para pruebas:** [`dist/FinanzasIglesia-1.0.0-debug.apk`](../dist/FinanzasIglesia-1.0.0-debug.apk)
- **SHA-256:** `F6151E34BCB1057E693C9B03527F5D0088B420284091915BE9FC2301AA155B76`
- **Requisitos mínimos:** Android 8.0 (API 26) o superior (`targetSdk = 35`). Sin conexión a Internet.

1. Descarga o copia `dist/FinanzasIglesia-1.0.0-debug.apk` a tu teléfono Android.
2. Ábrelo desde el gestor de archivos.
3. Habilita **"Instalar apps desconocidas"** si Android lo solicita para esa app.
4. Instala y abre **Finanzas Iglesia**.

## 2. Resumen de uso diario

1. **Configuración inicial (7 pasos):** iglesia, administrador general, departamento, secretario/a, tesorero/a, fondos iniciales y período abierto.
2. **Movimientos:** registra ingresos, egresos (con sobregiro autorizado solo por administrador) y hasta 3 comprobantes cifrados. Los movimientos confirmados se corrigen (`-C1`, `-C2`) o anulan con motivo obligatorio, sin borrarse nunca.
3. **Fondos y transferencias:** saldos calculados dinámicamente y traslados entre fondos activos.
4. **Reportes:** por departamento, general o por encargado, exportables a **PDF**, **Excel (`.xlsx`)** y **CSV**.
5. **Sincronización local:** intercambio cifrado AES-256-GCM entre dos teléfonos en la misma red Wi-Fi o hotspot (puerto `8988`, código de 6 dígitos) con resolución manual de conflictos.
6. **Respaldos cifrados (`.fibk`):** copia completa cifrada con tu frase de contraseña (PBKDF2 + AES-256-GCM), restaurable desde *Más* o desde la pantalla de inicio de sesión.

## 3. Compilación y pruebas rápidas

```powershell
# Ejecutar suite de 51 pruebas unitarias
gradle testDebugUnitTest --no-configuration-cache

# Generar APK debug
gradle assembleDebug --no-configuration-cache
```
