# RAVAD — Ríos de Agua Viva

Aplicación Android nativa **offline-first** de control financiero interno para iglesias en El Salvador. Kotlin + Jetpack Compose + MVVM/Clean Architecture + Room (SQLite) + Hilt + DataStore. No requiere Internet, cuentas externas ni Firebase para funcionar.

**APK compilado (Android):** [`dist/FinanzasIglesia-debug.apk`](dist/FinanzasIglesia-debug.apk) (`com.finanzasiglesia`, versión `1.0.0-debug`, nombre visible **RAVAD** e icono adaptado desde `RAVAD.png`). El identificador de paquete se conserva para que la actualización se instale sobre la versión anterior sin desinstalar.

**Versión para iPhone (PWA):** los archivos en la raíz (`index.html`, `app.js`, `exporters.js`, `styles.css`, `sw.js`, `manifest.webmanifest`, `icons/`) forman una PWA offline-first que se abre en Safari del iPhone y se agrega a la pantalla de inicio. Guía completa en [`docs/PWA_IPHONE.md`](docs/PWA_IPHONE.md). Un `.apk` no se puede instalar en iPhone; para iOS se usa esta PWA (sin App Store ni Apple Developer).

## Qué hace

- **Primer registro sencillo (una sola pantalla):** datos personales (nombre completo, usuario, contraseña y PIN opcional) → iglesia a la que pertenece y pastor → cargo → departamento(s) al que pertenece. Al crear la cuenta se preparan automáticamente los fondos iniciales y un período abierto.
- **Registro sencillo de entradas y salidas:**
  - Entradas: ofrendas, donaciones, diezmos, aportes, actividades y otros ingresos.
  - Salidas: insumos para actividades, compras, alimentación, materiales, servicios, transporte, mantenimiento, ayuda social, construcción y otros gastos.
  - No hay registro de transferencias en la interfaz (la iglesia no las utiliza); el dominio las conserva solo para compatibilidad con datos históricos y respaldos.
  - Comprobantes fotográficos cifrados (AES-256-GCM con clave de Android Keystore), número de recibo, beneficiario y observaciones.
  - Egresos mayores al saldo disponible requieren autorización especial del administrador general con justificación.
- **Vista de movimientos cómoda:** solo un **botón de búsqueda** en la barra superior; al tocarlo se despliegan el campo de búsqueda y los filtros compactos (Todos/Entradas/Salidas, Categoría, Estado), sin tapar la lista. Los botones *Registrar entrada* y *Registrar salida* están en **Inicio**.
- **Sin borrado silencioso:** las correcciones conservan el original (`CORREGIDO`) y crean un reemplazo enlazado; las anulaciones quedan visibles (`ANULADO`) con motivo, usuario y fecha. Cada acción relevante se registra en auditoría.
- **Multi-iglesia con aislamiento estricto**, roles `ADMIN_GENERAL`, `TESORERO` y `SECRETARIO`, permisos configurables validados en el dominio, departamentos, fondos, categorías y períodos financieros.
- **Reportes sencillos** por departamento o generales, con presets diario/semanal/mensual/anual o rango de fechas: encabezado, resumen (saldo inicial, entradas, salidas, saldo final), movimientos y **firmas al final** (Elaborado por, Revisado por, Autorizado por) más nota legal. Exportación real a **PDF** (`PdfDocument`), **Excel `.xlsx`** (OOXML propio) y **CSV** (UTF-8 con BOM y `;`), mediante el selector de archivos del sistema.
- **Sincronización local cifrada** entre dos teléfonos en la misma red Wi-Fi/hotspot (TCP puerto `8988`, código de 6 dígitos, PBKDF2-HMAC-SHA256 + AES-256-GCM, sin servidor). Mezcla sin sobrescrituras silenciosas: los conflictos quedan `PENDIENTE` para resolverlos en la pantalla de sincronización.
- **Respaldos cifrados `.fibk`** de toda la base local (GZIP + AES-256-GCM con frase ≥ 8 caracteres) y restauración validada, tanto desde la pantalla de respaldos como desde el inicio de sesión.

## Arquitectura y documentación

- [`docs/DIAGRAMAS.md`](docs/DIAGRAMAS.md): **diagramas nuevos y actualizados** (general, registro de entrada/salida, estados, filtros compactos, reportes con firmas, navegación, capas, sincronización, respaldos y ER).
- [`docs/ARQUITECTURA.md`](docs/ARQUITECTURA.md): decisiones, capas, numeración de movimientos, sincronización, respaldos, riesgos y puntos legales.
- [`docs/MODELO_ER.md`](docs/MODELO_ER.md): modelo entidad-relación, columnas, índices e invariantes.
- [`docs/PWA_IPHONE.md`](docs/PWA_IPHONE.md): instalación y uso de la PWA en iPhone (GitHub Pages, Safari, límites).

### Diagrama general (versión simplificada)

```mermaid
flowchart TB
    INI["Registro único: datos personales → iglesia/pastor<br/>→ cargo → departamentos → Login<br/>(o restaurar respaldo .fibk desde Login)"] --> TAB["Inicio · Movimientos · Fondos · Reportes · Más"]
    TAB -->|"Registrar entrada / Registrar salida"| FORM["Formulario simple<br/>Categoría · Monto · Descripción · Fecha · Comprobante"]
    FORM --> VAL["Validaciones de dominio<br/>Permiso · Iglesia/Departamento · Período abierto · Saldo"]
    VAL -->|"Salida > saldo"| AUTH["Autorización del Administrador general<br/>+ justificación"]
    VAL --> SAVE["Room: movimiento CONFIRMADO + contador +<br/>comprobante cifrado (Keystore) + auditoría"]
    AUTH --> SAVE
    SAVE --> MOV["Movimientos: botón de búsqueda plegable<br/>despliega búsqueda y filtros sin tapar la lista"]
    TAB --> REP["Reporte sencillo<br/>Resumen + movimientos + FIRMAS AL FINAL"]
    REP --> EXP["PDF · Excel .xlsx · CSV"]
    TAB --> SYNC["Sincronización local cifrada<br/>Wi-Fi · TCP :8988 · código 6 dígitos"]
    TAB --> BAK["Respaldo cifrado .fibk"]
```

Estructura: `app/src/main/java/com/finanzasiglesia/{domain,data,presentation,di,util}`, `app/src/test/java/com/finanzasiglesia/`.

| Capa | Tecnología |
|---|---|
| UI | Jetpack Compose, Material3, Navigation Compose, Hilt Navigation Compose |
| Estado | `ViewModel` + `StateFlow` / `UiState` |
| Dominio | Casos de uso puros con validaciones de permisos, iglesia, departamento, período y saldo |
| Datos | Room 2.6.1, DataStore Preferences, archivos privados cifrados |
| Seguridad | PBKDF2-HMAC-SHA256 (contraseñas/PIN y respaldos), AES-256-GCM (Keystore y canal local), `allowBackup=false` |
| Dinero | `Long` en centavos de USD con `BigDecimal`; fechas contables UTC, presentación `America/El_Salvador` |

## Compilar y probar

Requisitos: **JDK 17+** (probado con JDK 21), **Android SDK 35**, **Android SDK Build-Tools 35.0.0**, Gradle 8.9 (incluye `gradlew.bat` / `gradlew`).

```powershell
# Desde la carpeta del proyecto
.\gradlew.bat assembleDebug testDebugUnitTest
```

Si el wrapper no puede descargar Gradle, use una instalación local de Gradle 8.9:

```powershell
gradle.bat -p "C:\Users\Juan Gabriel Soto\FinanzasIglesia" assembleDebug testDebugUnitTest
```

El APK debug se genera en `app\build\outputs\apk\debug\app-debug.apk` y una copia en `dist\FinanzasIglesia-debug.apk`.

**Estado verificado en este entorno:** `assembleDebug` y `testDebugUnitTest` ejecutados correctamente; **54 pruebas unitarias, 0 fallos** (dinero, fechas, política de credenciales, cifrado de respaldos, comprobantes, hasher, planificador de mezcla, protocolo de sincronización, constructor de reportes, permisos/aislamiento, casos de uso de registro y exportadores CSV/XLSX). El APK firmado en modo debug pasa `apksigner verify --min-sdk-version 18` (esquemas v1 y v2); SHA-256 `7A44974EA7B26EC901C89FD4A3857B00CE8943729611416D82F4EB0B597BECBC`.

**PWA verificada en navegador:** registro único, entrada, salida, buscador plegable y generación de CSV / XLSX / PDF ejecutados sin errores de consola. **No se ejecutó en un iPhone físico ni en un Android físico desde este entorno**; la instalación en pantalla de inicio del iPhone y la sincronización entre dos teléfonos reales quedan pendientes de probar en dispositivo.

## Límites y seguridad

- La base de datos SQLite principal **no está cifrada a nivel de archivo**; se apoya en el sandbox de Android. Los comprobantes y respaldos sí están cifrados individualmente. En un dispositivo con root o comprometido podría leerse la base.
- La sincronización requiere que ambos dispositivos estén activos, con la pantalla encendida, en la misma red Wi-Fi o zona Wi-Fi del anfitrión; no hay servicio en segundo plano.
- La restauración de un respaldo reemplaza todos los datos del dispositivo y cierra la sesión. Sin la frase de respaldo no es posible recuperar el archivo.
- `buildToolsVersion = "35.0.0"` y `android.builder.sdkDownload=false` evitan descargas automáticas del SDK durante la compilación.

## Nota legal (El Salvador)

Esta aplicación es una herramienta de **control financiero interno**. No constituye libro contable legalizado, no emite DTE/CCF ni sustituye la contabilidad formal o las obligaciones tributarias salvadoreñas. Los reportes incluyen una nota legal y bloques de firma para que la información sea revisada y validada por el contador o asesor fiscal de la iglesia. Los puntos a validar (Código Tributario, Ley de Impuesto sobre la Renta, libros contables, documentos tributarios, protección de datos personales) están detallados en la pantalla "Acerca de" y en `docs/ARQUITECTURA.md`.
