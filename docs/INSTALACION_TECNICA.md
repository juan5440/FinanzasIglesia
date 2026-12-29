# Documentación Técnica de Instalación y Compilación — RAVAD v1.0

Guía técnica para preparar el entorno, compilar, probar, verificar y distribuir **RAVAD**.

---

## 1. Requisitos del entorno de desarrollo

| Componente | Versión requerida / verificada | Notas |
|---|---|---|
| **Sistema operativo** | Windows 10/11, macOS o Linux | Proyecto probado en Windows PowerShell 5.1 |
| **JDK** | JDK 17 o JDK 21 | `compileOptions` y `kotlinOptions` configurados a `VERSION_17` / `jvmTarget = "17"`; verificado con JDK 21 |
| **Gradle** | `8.9` | Incluye `gradlew.bat` / `gradlew` y `gradle/libs.versions.toml` |
| **Android Gradle Plugin** | `8.7.3` | Definido en `gradle/libs.versions.toml` |
| **Kotlin / KSP** | Kotlin `2.0.21` / KSP `2.0.21-1.0.28` | Procesamiento de anotaciones para Room y Hilt |
| **Hilt** | `2.52` | DI con `@HiltViewModel` y `SingletonComponent` |
| **Android SDK** | `platforms;android-35` y `build-tools;35.0.0` | `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`, `buildToolsVersion = "35.0.0"` |

`gradle.properties` incluye `android.builder.sdkDownload=false` para evitar descargas automáticas de componentes del SDK durante la compilación; instale `platforms;android-35` y `build-tools;35.0.0` previamente.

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

> Si `gradlew.bat` no puede descargar la distribución de Gradle 8.9, use una instalación local de Gradle 8.9 o Android Studio.

### Ejecutar suite completa de pruebas unitarias
```powershell
.\gradlew.bat testDebugUnitTest
```
- Los resultados XML se generan en `app/build/test-results/testDebugUnitTest/`.
- El reporte HTML se genera en `app/build/reports/tests/testDebugUnitTest/index.html`.
- **Suites verificadas: 13 suites, 54 pruebas, 0 fallos:**
  | Suite | Pruebas |
  |---|---|
  | `MoneyTest` | 4 |
  | `DateUtilsTest` | 4 |
  | `CredentialPolicyTest` | 5 |
  | `Pbkdf2PasswordHasherTest` | 2 |
  | `EncryptedReceiptStorageTest` | 3 |
  | `BackupCipherTest` | 5 |
  | `ReportBuilderTest` | 7 |
  | `CsvReportExporterTest` | 4 |
  | `XlsxReportExporterTest` | 5 |
  | `MergePlannerTest` | 9 |
  | `SyncProtocolRoundTripTest` | 1 |
  | `RegistrationAndDepartmentIsolationTest` | 3 |
  | `TransactionUseCasesTest` | 2 |

### Generar APK Debug (para pruebas)
```powershell
.\gradlew.bat assembleDebug
```
- Salida: `app/build/outputs/apk/debug/app-debug.apk`
- Copia distribuible: [`dist/FinanzasIglesia-debug.apk`](../dist/FinanzasIglesia-debug.apk)
- SHA-256 verificado: `7A44974EA7B26EC901C89FD4A3857B00CE8943729611416D82F4EB0B597BECBC`
- Firma debug verificada con `apksigner verify --min-sdk-version 18` (esquemas **v1 y v2** habilitados en `signingConfigs.debug`).

### Verificar código + compilar en un solo paso
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

---

## 4. Compilación de producción (Release firmado)

En `app/build.gradle.kts`, la variante `release` tiene habilitados `isMinifyEnabled = true` y `isShrinkResources = true` junto con `proguard-rules.pro`, pero **no incluye un keystore de firma**.

Para generar un APK o AAB de producción firmado:
1. Genera o usa tu keystore de firma (`keytool -genkeypair ...`).
2. En Android Studio, usa **Build → Generate Signed App Bundle / APK...** o agrega `signingConfigs` en `app/build.gradle.kts` leyendo credenciales desde variables de entorno o un `keystore.properties` excluido en `.gitignore`.
3. Ejecuta `.\gradlew.bat assembleRelease` o `.\gradlew.bat bundleRelease` para Google Play.

---

## 5. Instalación por ADB (opcional para desarrolladores)

Si tienes `platform-tools` (`adb`) instalado y un dispositivo con **Depuración USB** activa:

```powershell
adb install -r dist/FinanzasIglesia-debug.apk
```

---

## 6. Configuración de seguridad relevante en compilación

- `android:allowBackup="false"` + `backup_rules.xml` / `data_extraction_rules.xml`: desactiva respaldos automáticos en la nube de Google/Android para evitar fuga de la base SQLite o llaves.
- `android:usesCleartextTraffic="false"`: bloquea tráfico HTTP en texto plano.
- Permisos de red (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`): usados exclusivamente para sincronización TCP local en el puerto `8988` con canal cifrado AES-256-GCM.
- `FileProvider` (`${applicationId}.fileprovider`): limitado a `cache/captures/` y `cache/receipt_previews/` en `res/xml/file_paths.xml`.
- `FLAG_SECURE` opcional desde *Mi perfil* para bloquear capturas de pantalla.
- Sin Firebase, analítica ni SDKs externos de telemetría.

---

## 7. Identidad visual y nombre

- Nombre visible (`@string/app_name`): **RAVAD**; se muestra también en Splash, Bienvenida, Login, Acerca de y encabezados/pies de PDF y CSV.
- Icono: adaptado desde `C:\Users\Juan Gabriel Soto\Pictures\fotos_iglesia\RAVAD.png` a `res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher*.png` (icono cuadrado con fondo blanco) y `res/drawable/ic_launcher_foreground.png` (icono adaptativo con el arte dentro de la zona segura central y fondo blanco).
- `applicationId = com.finanzasiglesia` **sin cambios**: permite actualizar sobre una instalación previa sin desinstalar ni perder la base local.

## 8. Estado de validación

- Compilación `assembleDebug` y pruebas `testDebugUnitTest`: **ejecutadas y aprobadas en este entorno**.
- **No se ejecutó en dispositivo físico ni se corrieron pruebas instrumentadas**; queda pendiente la validación interactiva y de sincronización entre dos teléfonos reales.
