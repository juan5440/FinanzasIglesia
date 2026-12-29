# Documentación Técnica de Instalación y Compilación — Finanzas Iglesia

Guía técnica para preparar el entorno, compilar, probar, firmar y distribuir **Finanzas Iglesia**.

---

## 1. Requisitos del entorno de desarrollo

| Componente | Versión requerida / verificada | Notas |
|---|---|---|
| **Sistema operativo** | Windows 10/11, macOS o Linux | Proyecto probado en Windows PowerShell 5.1 |
| **JDK** | JDK 17 o JDK 21 | `compileOptions` y `kotlinOptions` configurados a target `1.8` para compatibilidad amplia sin depender de `jlink` en JREs reducidos |
| **Gradle** | `8.9` | Configurado en `gradle.properties` (`-Xmx3072m`, `parallel=true`, `caching=true`) |
| **Android Gradle Plugin** | `8.7.3` | Definido en `gradle/libs.versions.toml` |
| **Kotlin / KSP** | Kotlin `2.0.21` / KSP `2.0.21-1.0.28` | Procesamiento de anotaciones para Room y Hilt |
| **Android SDK** | `platforms;android-35` y `build-tools;35.0.0` | `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35` |

---

## 2. Configuración inicial del proyecto

1. **Clonar el repositorio:**
   ```bash
   git clone https://github.com/TU_USUARIO/FinanzasIglesia.git
   cd FinanzasIglesia
   ```

2. **Configurar la ruta del Android SDK (`local.properties`):**
   Este archivo **no** se sube al repositorio (está en `.gitignore`). Crea `local.properties` en la raíz con la ruta de tu SDK:
   - **Windows:**
     ```properties
     sdk.dir=C:\\AndroidSdk
     ```
     *(o `C:\\Users\\TU_USUARIO\\AppData\\Local\\Android\\Sdk` si usas Android Studio)*
   - **Linux / macOS:**
     ```properties
     sdk.dir=/Users/TU_USUARIO/Library/Android/sdk
     ```

3. **Abrir en Android Studio (opcional):**
   - Abre la carpeta raíz `FinanzasIglesia` en Android Studio (Ladybug o superior).
   - Espera a que finalice **Gradle Sync**.

---

## 3. Comandos de compilación y pruebas

> Si tu máquina no tiene `gradle` en el `PATH`, usa la ruta completa al binario de Gradle 8.9 o ejecuta desde Android Studio.

### Ejecutar suite completa de pruebas unitarias
```powershell
gradle testDebugUnitTest --no-configuration-cache
```
- Los resultados XML se generan en `app/build/test-results/testDebugUnitTest/`.
- El reporte HTML se genera en `app/build/reports/tests/testDebugUnitTest/index.html`.
- Suites actuales verificadas (**51 pruebas en 12 suites, 0 fallos**):
  - `MoneyTest` (4)
  - `DateUtilsTest` (4)
  - `CredentialPolicyTest` (5)
  - `Pbkdf2PasswordHasherTest` (2)
  - `EncryptedReceiptStorageTest` (3)
  - `BackupCipherTest` (5)
  - `ReportBuilderTest` (7)
  - `CsvReportExporterTest` (4)
  - `XlsxReportExporterTest` (5)
  - `MergePlannerTest` (9)
  - `SyncProtocolRoundTripTest` (1)
  - `TransactionUseCasesTest` (2)

### Generar APK Debug (para pruebas)
```powershell
gradle assembleDebug --no-configuration-cache
```
- Salida en: `app/build/outputs/apk/debug/app-debug.apk`
- Copia distribuible en repositorio: [`dist/FinanzasIglesia-1.0.0-debug.apk`](../dist/FinanzasIglesia-1.0.0-debug.apk)

### Verificar código + compilar en un solo paso
```powershell
gradle testDebugUnitTest assembleDebug --no-configuration-cache
```

---

## 4. Compilación de producción (Release firmado)

En `app/build.gradle.kts`, la variante `release` ya tiene habilitados `isMinifyEnabled = true` y `isShrinkResources = true` junto con `proguard-rules.pro`.

Para generar un APK o AAB de producción firmado:
1. Genera o usa tu keystore de firma (`keytool -genkeypair ...`).
2. En Android Studio, usa **Build → Generate Signed App Bundle / APK...** o agrega `signingConfigs` en `app/build.gradle.kts` leyendo credenciales desde variables de entorno o un `keystore.properties` excluido en `.gitignore`.
3. Ejecuta:
   ```powershell
   gradle assembleRelease --no-configuration-cache
   ```
   o para Google Play:
   ```powershell
   gradle bundleRelease --no-configuration-cache
   ```

---

## 5. Instalación por ADB (opcional para desarrolladores)

Si tienes `platform-tools` (`adb`) instalado y un dispositivo con **Depuración USB** activa:

```powershell
adb install -r dist/FinanzasIglesia-1.0.0-debug.apk
```

---

## 6. Configuración de seguridad relevante en compilación

- `android:allowBackup="false"` + `backup_rules.xml` / `data_extraction_rules.xml`: desactiva respaldos automáticos en la nube de Google/Android para evitar fuga de la base SQLite o llaves.
- `android:usesCleartextTraffic="false"`: bloquea tráfico HTTP en texto plano.
- Permisos de red (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`): usados exclusivamente para sincronización TCP local en el puerto `8988` con canal cifrado AES-256-GCM.
- `FileProvider` (`${applicationId}.fileprovider`): limitado a `cache/captures/` y `cache/receipt_previews/` en `res/xml/file_paths.xml`.
- Sin Firebase, analítica ni SDKs externos de telemetría.
