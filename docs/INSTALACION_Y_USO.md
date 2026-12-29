# RAVAD — Guía rápida de instalación y uso

> Consulta la documentación completa por tema:
> - **Para usuarios finales:** [`MANUAL_USUARIO.md`](MANUAL_USUARIO.md)
> - **Para compilación y entorno técnico:** [`INSTALACION_TECNICA.md`](INSTALACION_TECNICA.md)
> - **Para estructura y flujo de trabajo:** [`FLUJO_DE_TRABAJO.md`](FLUJO_DE_TRABAJO.md)
> - **Diagramas actualizados:** [`DIAGRAMAS.md`](DIAGRAMAS.md)
> - **Arquitectura y modelo de datos:** [`ARQUITECTURA.md`](ARQUITECTURA.md) · [`MODELO_ER.md`](MODELO_ER.md)

## 1. Descarga e instalación rápida del APK

- **APK debug listo para pruebas:** [`dist/FinanzasIglesia-debug.apk`](../dist/FinanzasIglesia-debug.apk) (18,78 MB, nombre **RAVAD**, icono adaptado)
- **SHA-256:** `7A44974EA7B26EC901C89FD4A3857B00CE8943729611416D82F4EB0B597BECBC`
- **Firmado:** esquemas v1 (JAR) y v2 (APK Signature Scheme), verificado con `apksigner`.
- **Requisitos mínimos:** Android 8.0 (API 26) o superior (`targetSdk = 35`). Sin conexión a Internet.

1. Descarga o copia `dist/FinanzasIglesia-debug.apk` a tu teléfono Android.
2. Ábrelo desde el gestor de archivos.
3. Habilita **"Instalar apps desconocidas"** si Android lo solicita para esa app.
4. Instala y abre **RAVAD**.

## 2. Resumen de uso diario

1. **Primer registro (una sola pantalla):** datos personales (nombre, usuario, contraseña, PIN) → iglesia y pastor → cargo → departamento(s) al que pertenece; fondos y período abierto se crean automáticamente.
2. **Registro sencillo desde Inicio:** botones *Registrar entrada* y *Registrar salida*; solo **Entradas** (ofrendas, donaciones) y **Salidas** (insumos para actividades, compras), con hasta 3 comprobantes cifrados; sin transferencias. Salida mayor al saldo requiere autorización del administrador con justificación. Los movimientos confirmados se corrigen (`-C1`, `-C2`) o anulan con motivo, sin borrarse nunca.
3. **Movimientos:** solo un botón de búsqueda; al tocarlo se despliegan el buscador y los filtros (Todos/Entradas/Salidas, Categoría, Estado) sin tapar la lista.
4. **Fondos:** saldos calculados dinámicamente desde el saldo inicial y los movimientos confirmados.
5. **Reportes sencillos:** por departamento o generales, con presets Hoy/Semana/Mes/Año o fechas personalizadas; resumen, lista de movimientos y **firmas al final**; exportables a **PDF**, **Excel (`.xlsx`)** y **CSV**.
6. **Sincronización local:** intercambio cifrado AES-256-GCM entre dos teléfonos en la misma red Wi-Fi o hotspot (puerto `8988`, código de 6 dígitos) con resolución manual de conflictos.
7. **Respaldos cifrados (`.fibk`):** copia completa cifrada con tu frase (PBKDF2 + AES-256-GCM), restaurable desde *Más* o desde la pantalla de inicio de sesión.

## 2b. Instalar en iPhone (PWA, sin App Store)

1. Activar GitHub Pages en el repositorio: *Settings → Pages → Deploy from a branch → main / (root)*.
2. Abrir `https://juan5440.github.io/FinanzasIglesia/` en **Safari** del iPhone.
3. **Compartir → Agregar a pantalla de inicio → Agregar**. Abre a pantalla completa y funciona offline tras la primera carga.
4. Hacer respaldos cifrados `.ravad` desde *Más → Respaldos cifrados*: los datos viven en el navegador del iPhone y no se sincronizan con la app Android.

Detalle completo en [`PWA_IPHONE.md`](PWA_IPHONE.md).

## 3. Compilación y pruebas rápidas

```powershell
# Ejecutar suite de 54 pruebas unitarias y generar APK debug
.\gradlew.bat testDebugUnitTest assembleDebug
```
