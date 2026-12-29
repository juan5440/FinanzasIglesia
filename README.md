# Finanzas Iglesia

Aplicación Android nativa, **100 % offline-first**, para el control financiero interno de iglesias en El Salvador (montos expresados en dólares estadounidenses `USD`, almacenados en centavos `Long` sin punto flotante).

> **Aviso de alcance:** Este sistema es una herramienta de **control financiero interno y trazabilidad**. No sustituye la contabilidad formal ni los documentos tributarios legales (CCF/DTE) en El Salvador. Se recomienda validar los reportes con un contador autorizado.

---

## Descarga rápida e instalación (APK)

Puedes descargar e instalar la versión lista para pruebas directamente desde este repositorio:

- **Archivo APK:** [`dist/FinanzasIglesia-1.0.0-debug.apk`](dist/FinanzasIglesia-1.0.0-debug.apk) *(en GitHub, haz clic en el enlace y luego en **"Download raw file"** / **"View raw"**)*
- **Versión:** `1.0.0-debug` (`versionCode = 1`)
- **Tamaño:** 18,327,432 bytes (~17.5 MB)
- **SHA-256:** `F6151E34BCB1057E693C9B03527F5D0088B420284091915BE9FC2301AA155B76`
- **Requisitos:** Android 8.0 (API 26) o superior (`targetSdk = 35`). No requiere conexión a Internet.

### Pasos rápidos en tu teléfono Android
1. Descarga [`FinanzasIglesia-1.0.0-debug.apk`](dist/FinanzasIglesia-1.0.0-debug.apk) en el dispositivo (o cópialo por USB).
2. Ábrelo desde el gestor de archivos de Android.
3. Si Android lo solicita, habilita **"Instalar apps desconocidas"** para tu navegador o gestor de archivos.
4. Toca **Instalar** y abre **Finanzas Iglesia**.

---

## Características principales

- **Multi-iglesia con aislamiento estricto:** cada iglesia opera como un entorno independiente; usuarios inactivos o iglesias inactivas bloquean el acceso automáticamente.
- **Asistente de configuración en 7 pasos:** iglesia, administrador general, primer departamento, secretario/a, tesorero/a, fondos iniciales y período financiero.
- **Control por roles y permisos granulares:** `ADMIN_GENERAL`, `TESORERO`, `SECRETARIO` y 14 permisos verificados tanto en interfaz como en casos de uso.
- **Libro inmutable y trazable:** los movimientos confirmados no se borran; se **corrigen** (reemplazo enlazado `-C1`, `-C2`) o se **anulan** con motivo obligatorio y registro en auditoría.
- **Comprobantes cifrados:** hasta 3 fotografías por movimiento comprimidas y cifradas en el dispositivo con AES-256-GCM usando Android Keystore.
- **Autorización de sobregiro:** egresos mayores al saldo disponible solo mediante autorización explícita de un administrador general con justificación.
- **Reportes y exportación real (SAF):** reportes por departamento, general o por encargado (diario, semanal, mensual, anual o personalizado) exportables a **PDF**, **Excel (`.xlsx`)** y **CSV**.
- **Sincronización local sin Internet:** intercambio cifrado AES-256-GCM por TCP (`puerto 8988`) en la misma red Wi-Fi o hotspot, con código temporal de 6 dígitos y detección/resolución manual de conflictos.
- **Respaldos cifrados `.fibk`:** exportación e importación completa (base + comprobantes) comprimida con GZIP y cifrada con AES-256-GCM + PBKDF2-HMAC-SHA256 (200,000 iteraciones).
- **Seguridad adicional:** bloqueo temporal tras 5 intentos fallidos (5 min), caducidad de sesión tras 10 min en segundo plano, respaldo de Android deshabilitado (`allowBackup=false`) y protección opcional de pantalla (`FLAG_SECURE`).

---

## Software y tecnologías utilizadas

### Lenguaje, compilación y arquitectura
- **Lenguaje:** Kotlin `2.0.21` (JVM target `1.8`, kotlinx-serialization `1.7.3`, Coroutines `1.9.0`)
- **Sistema de compilación:** Gradle `8.9` y Android Gradle Plugin (AGP) `8.7.3` con KSP `2.0.21-1.0.28`
- **SDK de Android:** `compileSdk = 35`, `buildToolsVersion = 35.0.0`, `minSdk = 26`, `targetSdk = 35`
- **Arquitectura:** MVVM + Clean Architecture (capas `presentation`, `domain`, `data`)
- **Inyección de dependencias:** Dagger Hilt `2.52` y Hilt Navigation Compose `1.2.0`

### Interfaz gráfica y experiencia de usuario
- **UI declarativa:** Jetpack Compose (BOM `2024.12.01`)
- **Sistema de diseño:** Material Design 3 (`material3` + `material-icons-extended`)
- **Navegación y ciclo de vida:** Navigation Compose `2.8.5`, Activity Compose `1.9.3`, Lifecycle `2.8.7`, Core KTX `1.15.0`

### Persistencia, seguridad y exportación
- **Base de datos local:** SQLite mediante AndroidX Room `2.6.1` (`room-runtime`, `room-ktx`, `room-compiler`)
- **Preferencias de sesión y dispositivo:** AndroidX DataStore Preferences `1.1.1`
- **Cifrado y hashing:**
  - Contraseñas y PIN: `PBKDF2WithHmacSHA256` (120,000 iteraciones, sal aleatoria de 16 bytes)
  - Comprobantes en dispositivo: `AES/GCM/NoPadding` (256 bits) con clave no exportable en `AndroidKeyStore`
  - Respaldos `.fibk`: GZIP + `AES/GCM/NoPadding` (256 bits) derivado con PBKDF2-HMAC-SHA256 (200,000 iteraciones)
  - Sincronización local: TCP local + canal `AES/GCM/NoPadding` (256 bits) derivado del código de 6 dígitos
- **Exportación de reportes (sin dependencias pesadas externas):**
  - PDF nativo: `android.graphics.pdf.PdfDocument`
  - Excel: generador OOXML `.xlsx` propio (`ZipOutputStream` + XML)
  - CSV: UTF-8 con BOM y delimitador `;`

### Pruebas y calidad
- **Framework de pruebas:** JUnit `4.13.2` y `kotlinx-coroutines-test` `1.9.0` (51 pruebas unitarias en 12 suites verificadas)

---

## Estructura del flujo de trabajo

### Flujo operativo de la aplicación

```mermaid
flowchart LR
    A[Inicio / Bienvenida] -->|Sin iglesia| B[Asistente 7 pasos]
    A -->|Con iglesia| C[Login usuario / PIN]
    A -->|Recuperación| R[Restaurar respaldo .fibk]
    B --> D[Panel Principal]
    C --> D
    D --> M[Movimientos<br/>Ingreso / Egreso / Comprobantes]
    M --> MD[Detalle<br/>Corregir -C1 / Anular]
    D --> F[Fondos y Transferencias]
    D --> REP[Reportes<br/>PDF / XLSX / CSV]
    D --> MAS[Más<br/>Admin · Auditoría · Sync Wi-Fi · Respaldos]
```

### Estructura del proyecto

```text
FinanzasIglesia/
├─ app/src/main/java/com/finanzasiglesia/
│  ├─ domain/         # Modelos, enums, contratos de repositorio, políticas y casos de uso
│  ├─ data/           # Room (AppDatabase, DAOs, entidades), repositorios, cifrado, exportadores, SyncEngine, BackupManager
│  ├─ presentation/   # Pantallas Compose, ViewModels, navegación y tema
│  ├─ di/             # Módulos Hilt
│  └─ util/           # Money (Long centavos), DateUtils (UTC / America/El_Salvador), ImageUtils, Constants
├─ app/src/test/      # Pruebas unitarias (seguridad, reportes, exportadores, sync, casos de uso)
├─ dist/              # APK debug compilado listo para instalar
├─ docs/              # Manuales, arquitectura, modelo ER y flujo de trabajo
├─ gradle/            # Catálogo de dependencias (libs.versions.toml)
├─ build.gradle.kts
└─ settings.gradle.kts
```

---

## Documentación disponible

| Documento | Audiencia | Contenido |
|---|---|---|
| [Manual de Usuario](docs/MANUAL_USUARIO.md) | Tesoreros, secretarios, administradores | Instalación en Android, configuración inicial, movimientos, correcciones, reportes, sincronización y respaldos |
| [Instalación Técnica y Compilación](docs/INSTALACION_TECNICA.md) | Desarrolladores / soporte técnico | Requisitos SDK/JDK, configuración de `local.properties`, compilación debug/release, firma y pruebas |
| [Estructura y Flujo de Trabajo](docs/FLUJO_DE_TRABAJO.md) | Todo el equipo | Flujo operativo financiero, flujo de arquitectura MVVM, flujo de sincronización y flujo Git/Releases |
| [Arquitectura Técnica](docs/ARQUITECTURA.md) | Desarrolladores / auditores | Decisiones transversales, diseño por capas, seguridad, protocolo de sync y notas normativas |
| [Modelo Entidad-Relación](docs/MODELO_ER.md) | Desarrolladores / DBA | Tablas SQLite/Room, llaves foráneas, índices e invariantes |
| [Guía Rápida](docs/INSTALACION_Y_USO.md) | General | Resumen de instalación, uso y comandos rápidos |

---

## Licencia

Este proyecto se distribuye bajo la licencia **MIT**. Consulta el archivo [`LICENSE`](LICENSE) para ver el texto completo y los permisos de uso, modificación y distribución.
