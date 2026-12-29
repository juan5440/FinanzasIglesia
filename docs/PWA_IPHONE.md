# RAVAD en iPhone (PWA)

RAVAD también tiene una **PWA** ( Progressive Web App ) que se abre en **Safari del iPhone**, se agrega a la pantalla de inicio y funciona **sin Internet** después de la primera carga. No requiere App Store ni cuenta de Apple Developer.

> El APK de Android (`dist/FinanzasIglesia-debug.apk`) **no se puede instalar en iPhone**. Esta PWA es la versión para probar RAVAD en iOS.

## 1. Publicar / abrir la URL (GitHub Pages)

Los archivos de la PWA están en la **raíz del repositorio** (`index.html`, `app.js`, `exporters.js`, `styles.css`, `manifest.webmanifest`, `sw.js`, `icons/`). Para tener una dirección HTTPS válida (obligatoria para que iPhone permita el modo offline):

1. En GitHub, abre **https://github.com/juan5440/FinanzasIglesia → Settings → Pages**.
2. En *Build and deployment*, elige **Source: Deploy from a branch**, rama **`main`**, carpeta **`/ (root)`** y guarda.
3. Espera 1–3 minutos y abre en Safari del iPhone:
   **`https://juan5440.github.io/FinanzasIglesia/`**

> La primera apertura necesita Internet para descargar la app; después el *service worker* (`sw.js`) guarda todos los archivos en el iPhone y la app abre sin conexión.

## 2. Instalarla en la pantalla de inicio del iPhone

1. Abre la URL en **Safari** (no en Chrome ni en el navegador interno de WhatsApp; usa *Abrir en Safari*).
2. Toca el botón **Compartir** (cuadrado con flecha arriba).
3. Elige **Agregar a pantalla de inicio** → **Agregar**.
4. Aparecerá el icono **RAVAD** con el logotipo de *Ríos de Agua Viva*. Ábrelo: se muestra a pantalla completa, sin barra de Safari.

## 3. Qué incluye esta versión

- **Primer registro sencillo** en el orden pedido: datos personales (nombre completo, usuario, contraseña, PIN) → iglesia y pastor → cargo → departamento(s) al que pertenece. Crea automáticamente fondo y período abierto.
- **Inicio:** saldo calculado, entradas/salidas del mes, botones *Registrar entrada* y *Registrar salida*, fondos y movimientos recientes.
- **Movimientos:** solo un **botón 🔍**; al tocarlo se despliegan buscador y filtros (Todos/Entradas/Salidas, Categoría, Estado) sin tapar la lista. Detalle con **Corregir** y **Anular** (motivo obligatorio, sin borrado silencioso).
- **Entradas y salidas:** categorías de la iglesia (Ofrendas, Donaciones, Insumos para actividades, Compras…), montos exactos en centavos, comprobante/observaciones y autorización de sobregiro para el administrador general.
- **Fondos, categorías, períodos, departamentos, usuarios y auditoría** (según permisos del rol).
- **Reportes sencillos** con resumen, movimientos y **firmas al final** + nota legal; exportación real a **PDF**, **Excel `.xlsx`** y **CSV** (se guardan en *Archivos* del iPhone).
- **Respaldos cifrados `.ravad`** (PBKDF2-HMAC-SHA256 200 000 iteraciones + AES-256-GCM con frase ≥ 8 caracteres), restaurables desde el login o desde *Más*.

## 4. Límites y precauciones (importante)

- Los datos se guardan **solo en el almacenamiento local de Safari/navegador en ese iPhone**. Si borras *Datos de sitios web* o desinstalas la PWA, se pierden: **haz respaldos cifrados `.ravad` con frecuencia**.
- **No comparte datos con la app Android**: la PWA no tiene la sincronización Wi-Fi TCP de Android (los navegadores no pueden abrir sockets TCP crudos). Para pasar información entre dispositivos, use exportaciones/respaldos.
- No hay cámara/galería adjunta en esta primera versión PWA; sí se registra número de comprobante y observaciones.
- No sustituye la contabilidad formal ni emite DTE/CCF; la nota legal está en cada reporte y en *Acerca de*.
- Si decides dejar de usar la PWA, puedes quitarla desde la pantalla de inicio manteniéndola pulsada → *Quitar aplicación*.

## 5. Prueba local en computadora (opcional)

```powershell
cd "C:\Users\Juan Gabriel Soto\FinanzasIglesia"
py -3 -m http.server 8765
```
Abre `http://localhost:8765` en el navegador. Para probar el modo *Agregar a pantalla de inicio* en el iPhone, usa la URL HTTPS de GitHub Pages (Safari no permite service worker sobre `http://` de otra computadora).
