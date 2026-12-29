# Manual de Usuario — Finanzas Iglesia v1.0

Guía práctica para pastores, administradores generales, tesoreros y secretarios de iglesia. Versión **simplificada**: solo **entradas** y **salidas**, filtros compactos y reportes sencillos con firmas.

---

## 1. Descarga e instalación en Android

### Requisitos del teléfono
- **Sistema operativo:** Android 8.0 (Oreo) o superior.
- **Internet:** **No requerido.** Todo funciona localmente en el dispositivo.
- **Espacio libre recomendado:** al menos 60 MB libres (más espacio si se adjuntan muchas fotografías de comprobantes).

### Instalación paso a paso
1. Descarga el archivo [`dist/FinanzasIglesia-debug.apk`](../dist/FinanzasIglesia-debug.apk) en tu teléfono (desde GitHub tocando **Download raw file**, o copiándolo por cable USB / tarjeta SD desde una computadora).
2. Abre la aplicación **Archivos** (o **Mis Archivos**) en tu teléfono y ve a la carpeta **Descargas**.
3. Toca `FinanzasIglesia-debug.apk`.
4. Si Android muestra *"Por tu seguridad, tu teléfono no tiene permitido instalar apps desconocidas desde esta fuente"*:
   - Toca **Configuración**.
   - Activa **Confiar en esta fuente** / **Permitir desde esta fuente**.
   - Regresa y toca **Instalar**.
5. Al finalizar, toca **Abrir**.

---

## 2. Primer inicio: asistente de configuración (7 pasos)

Al abrir la app por primera vez (sin iglesias registradas), verás la pantalla de **Bienvenida**:
- **Configurar mi iglesia:** crea una iglesia nueva desde cero.
- **Ya tengo cuenta · Iniciar sesión:** si ya configuraste otra iglesia previamente.
- **Restaurar respaldo cifrado (`.fibk`):** si estás trasladando los datos desde otro teléfono mediante un archivo de respaldo (también disponible en la pantalla de inicio de sesión).

Si eliges **Configurar mi iglesia**, completarás 7 pasos:
1. **Datos de la iglesia:** nombre, dirección, municipio, departamento de El Salvador, pastor/representante legal y datos de contacto opcionales.
2. **Administrador general:** nombre completo, usuario (mínimo 4 caracteres en minúsculas, sin espacios), contraseña (mínimo 8 caracteres combinando letras y números) y PIN opcional de 6 dígitos.
3. **Primer departamento:** nombre (ej. *Administración General*, *Departamento de Jóvenes*) y descripción opcional.
4. **Secretario/a:** usuario con permisos iniciales de consulta, registro de ingresos, revisión, reportes y sincronización.
5. **Tesorero/a:** usuario con permisos iniciales de ingresos, egresos, fondos, reportes y sincronización.
6. **Fondos iniciales:** agrega al menos un fondo con su **saldo inicial real** en USD a la fecha de inicio.
   > **Importante:** el saldo inicial de un fondo **no se puede editar después de crearlo**. Si necesitas ajustarlo luego, registra una entrada o salida.
7. **Período financiero inicial:** nombre y rango de fechas en estado **Abierto** (ej. todo el año en curso). Solo se pueden registrar movimientos cuya fecha contable esté dentro de un período abierto.

Al finalizar, la app inicia sesión automáticamente como **Administrador general**.

---

## 3. Inicio de sesión y seguridad de acceso

- **Credenciales:** puedes iniciar sesión con tu **usuario + contraseña**, o con tu **usuario + PIN de 6 dígitos** (si lo configuraste).
- **Bloqueo por intentos fallidos:** tras **5 intentos incorrectos**, la cuenta se bloquea temporalmente por **5 minutos**. Un administrador puede cambiar la contraseña o el PIN de un usuario desde *Más → Usuarios y permisos*.
- **Cierre por inactividad:** si dejas la aplicación en segundo plano durante **10 minutos**, la sesión se cierra automáticamente por seguridad.
- **Protección contra capturas (`FLAG_SECURE`):** en **Más → Mi perfil → Seguridad en este dispositivo**, puedes activar *"Proteger pantalla contra capturas"* para evitar capturas, grabaciones y vistas previas en la lista de apps recientes.

---

## 4. Navegación y módulos diarios

En teléfonos verás una barra inferior con 5 pestañas (**Inicio**, **Movimientos**, **Fondos**, **Reportes**, **Más**). En tabletas o pantallas anchas, estas opciones aparecen en un riel lateral izquierdo.

### 4.1 Inicio (Panel principal)
- Muestra el **Saldo total disponible** calculado en tiempo real con la suma de los fondos activos accesibles para tu usuario.
- Muestra el resumen de **Entradas** y **Salidas** del mes actual.
- Botones de **Acciones rápidas** según tus permisos: *Registrar entrada*, *Registrar salida* y *Sincronizar*.
- Listado de fondos activos y los 6 movimientos más recientes.

### 4.2 Movimientos (Entradas, Salidas, Comprobantes, Correcciones y Anulaciones)

#### Cómo buscar y filtrar sin perder de vista la lista
- La **búsqueda** es un campo compacto siempre visible (descripción, categoría o fondo); no abre ningún panel que cubra la pantalla.
- Debajo hay una sola fila de filtros: **Todos**, **Entradas**, **Salidas**, **Categoría ▾** y **Estado ▾**, más **Limpiar** cuando haya filtros activos. Los menús se abren anclados a su chip.
- Se muestra el total de **Entradas** y **Salidas confirmadas** correspondiente a lo filtrado, y la lista permanece visible debajo.

#### Registrar una entrada o salida
1. Toca **+ Entrada** o **− Salida** en **Movimientos** (o las acciones rápidas de **Inicio**).
2. Elige el **tipo** tocando la categoría (entradas: *Ofrendas*, *Donaciones*, *Actividades*, *Diezmos*, *Aportes*, *Otros ingresos*; salidas: *Insumos para actividades*, *Compras*, *Alimentación*, *Materiales*, *Servicios*, *Transporte*, *Mantenimiento*, *Ayuda social*, *Construcción*, *Otros gastos*).
3. Completa **Monto (USD)**, **Descripción**, **Fecha contable** (dentro de un período abierto) y, si hay varios fondos, el **Fondo**. Opcionalmente **Beneficiario** (en salidas), **N° de comprobante** y **Observaciones**.
4. **Adjuntar comprobantes:** toca **Adjuntar comprobante (imagen)** para elegir hasta **3 imágenes** (JPG/PNG). Se comprimen y se guardan cifradas en el almacenamiento privado de la app.
5. **Sobregiro:** si una salida supera el saldo disponible del fondo:
   - Un usuario normal no podrá guardarla.
   - Un **Administrador general** (con permiso `Autorizar sobregiro`) puede marcar la casilla de autorización y escribir una **justificación obligatoria (mínimo 10 caracteres)**, que quedará registrada en el movimiento y en la auditoría.
6. Toca **Guardar entrada** o **Guardar salida**. El sistema asigna automáticamente un número único (ej. `ING-2026-A1B2-000001` o `EGR-2026-A1B2-000001`).

> **Nota:** la aplicación **no ofrece transferencias entre fondos** porque la iglesia no las utiliza. Para mover dinero entre fondos, registre la salida del fondo de origen y la entrada del fondo destino según su control interno.

#### Consultar, corregir o anular un movimiento
Toca cualquier movimiento de la lista para abrir su **Detalle**:
- **Corregir movimiento** (si tienes permiso `Corregir movimientos`):
  - Los movimientos confirmados **nunca se eliminan ni editan directamente**.
  - Al corregir, el original queda visible en estado **Corregido** (deja de sumar al saldo) y se crea un movimiento nuevo enlazado con sufijo `-C1`, `-C2`, etc., junto con un **motivo obligatorio (mínimo 5 caracteres)**.
  - Puedes conservar los comprobantes del original o adjuntar nuevos.
- **Anular movimiento** (si tienes permiso `Anular movimientos`):
  - Cambia el estado a **Anulado** y deja de afectar el saldo, pero permanece visible en el historial con su motivo y usuario responsable.

### 4.3 Fondos
- **Fondos:** consulta por departamento el saldo inicial, entradas confirmadas, salidas confirmadas, movimiento neto y **saldo actual** (si hubiera transferencias históricas, también se muestran sus totales).
- **Nuevo fondo / Editar fondo** (permiso `Administrar fondos`): permite crear fondos o cambiar nombre, descripción y estado (`Activo`/`Inactivo`). Un fondo inactivo conserva su historial y saldo, pero no admite nuevos movimientos.

### 4.4 Reportes sencillos y exportación
Ve a la pestaña **Reportes**:
1. Elige el **Ámbito**: **Por departamento** o **General de la iglesia** (si tu usuario tiene acceso parcial, el reporte se limita a sus departamentos y lo indica con un aviso).
2. Elige el **Período** con los botones **Hoy**, **Semana**, **Mes** o **Año**, y ajusta las fechas **Desde** y **Hasta** si necesitas otro rango (máximo 10 años).
3. Toca **Generar reporte** para ver la vista previa: encabezado, resumen (**saldo inicial, entradas, salidas, saldo final**), lista de movimientos del rango y **firmas al final** (*Elaborado por*, *Revisado por*, *Autorizado por*) junto con la nota legal.
4. En **Exportar**, elige **PDF**, **Excel** (`.xlsx`) o **CSV**: se abrirá el selector de archivos de Android para guardarlo donde prefieras. Los tres formatos incluyen el resumen, los movimientos, las firmas al final y la nota legal. Solo suman los movimientos **Confirmados**; los corregidos y anulados se listan para trazabilidad.

---

## 5. Administración y resguardo (`Más`)

Según los permisos de tu usuario, en **Más** encontrarás:
- **Departamentos:** crear o editar departamentos y asignar Secretario/a y Tesorero/a (deben ser personas distintas y activas).
- **Usuarios y permisos:** crear usuarios, cambiar roles, activar/inactivar cuentas, cambiar contraseñas/PIN y personalizar los 14 permisos individuales.
- **Categorías:** crear categorías de entrada/salida y activar o desactivar las existentes sin perder historial.
- **Períodos financieros:** crear períodos (sin fechas superpuestas), cerrarlos para bloquear cambios en fechas pasadas o reabrirlos con motivo obligatorio.
- **Datos de la iglesia:** editar nombre, dirección, municipio, departamento, pastor/a, contacto o estado (`Activa` / `Inactiva`). *(Si una iglesia pasa a Inactiva, ningún usuario podrá iniciar sesión en ella hasta restaurar un respaldo).*
- **Auditoría:** historial de solo lectura de acciones relevantes con usuario, fecha, motivo y JSON antes/después.

---

## 6. Sincronización local sin Internet (Wi-Fi / Hotspot)

Permite intercambiar datos entre dos teléfonos de la **misma iglesia** sin servidores ni Internet:

1. Conecta ambos teléfonos a la **misma red Wi-Fi** (o activa un hotspot portátil en uno y conecta el otro).
2. Ambos usuarios deben tener el permiso **Sincronizar** e iniciar sesión en la misma iglesia.
3. En **Más → Sincronización local**:
   - **Teléfono A (Anfitrión):** toca **Iniciar como anfitrión**. La pantalla mostrará la **dirección IP** (puerto `8988`) y un **código de 6 dígitos** de un solo uso.
   - **Teléfono B (Invitado):** escribe la IP del anfitrión y el código de 6 dígitos, y toca **Conectar y sincronizar**.
4. Mantén ambas pantallas abiertas y encendidas hasta ver el resumen de registros enviados, recibidos y aplicados.
5. **Conflictos:** si ambos teléfonos modificaron el mismo registro entre sincronizaciones, ninguno sobrescribe al otro; el registro aparece en **Conflictos pendientes** para que revises ambas versiones y elijas **Conservar versión local** o **Usar versión remota**.

---

## 7. Respaldos cifrados (`.fibk`)

- **Crear respaldo:** ve a **Más → Respaldos cifrados**, escribe y confirma una frase de respaldo de al menos **8 caracteres** y elige dónde guardar el archivo `.fibk`.
  > **Importante:** la frase **no se guarda** en la aplicación. Si la pierdes, el respaldo no se puede descifrar.
- **Restaurar respaldo:** puedes restaurar desde **Más → Respaldos cifrados** o directamente desde la pantalla de **Bienvenida / Iniciar sesión** sin haber iniciado sesión. Restaurar **reemplaza todos los datos actuales** del dispositivo por los del archivo y cierra la sesión activa.

---

## 8. Preguntas frecuentes

- **¿Por qué no me deja registrar un movimiento en una fecha pasada?**
  Verifica en *Más → Períodos financieros* que exista un período en estado **Abierto** que cubra esa fecha.
- **¿Por qué no veo un departamento o fondo?**
  Los usuarios no administradores solo ven los departamentos donde fueron asignados como secretario/a o tesorero/a en *Más → Departamentos*.
- **¿Dónde están las transferencias?**
  Se retiraron de la interfaz porque la iglesia no las utiliza. Solo existen entradas y salidas.
- **¿La aplicación sirve como contabilidad fiscal oficial?**
  No. Genera libros de control interno y exportaciones ordenadas en PDF/Excel/CSV con espacios para firma, para facilitar la revisión de tu contador.
