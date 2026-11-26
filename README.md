# SunnyDay — lienzo de pareja

App Android nativa (Kotlin + Jetpack Compose) para dibujar y compartir un lienzo en tiempo real con tu pareja.

## Estado actual (v0.9.0)

- **Nombre SunnyDay** e **icono del sol** (Icon.png adaptativo).
- **Título con 62 frases** sacadas de la conversación: rota sola cada 25 s y cambia al tocarlo.
- **Interfaz de dibujo compacta**: barra superior fina + dos filas de herramientas con iconos (sin panel apilado).
- Herramientas: **pincel, línea, rectángulo, círculo, bote, pipeta y borrador**.
- **Selector de color completo**: cuadrado saturación/brillo, barra de tono, paleta, colores recientes y hex.
- **Opacidad** ajustable (10–100 %).
- **Color de fondo del lienzo** (6 tonos suaves).
- **Cargar una foto** como fondo: se puede **arrastrar y pellizcar** para colocarla antes de confirmar (se sincroniza y se puede quitar).
- **Reinicio diario:** al cambiar el día se archiva el dibujo anterior y el lienzo empieza limpio.
- **Historial de dibujos:** cuadrícula por día con visor y opción de guardar en galería.
- **Conexión en segundo plano:** interruptor en «Pareja» con notificación fija; acceso directo a la optimización de batería.
- **Tablero consistente:** proporción fija 3:4 en todos los dispositivos, con herramienta **Mover** (arrastrar y pellizcar para zoom 1×–5×).
- **Mensajes de título compartidos:** cada uno escribe, edita y borra sus mensajes; los del otro aparecen en tu inicio (y viceversa).
- **Grosor ajustable** con deslizador (2–40 dp).
- **Deshacer y rehacer**.
- **Guardar el dibujo actual en la galería** (Pictures/SunnyDay).
- Guardado local automático del dibujo (JSON + PNG).
- **Sincronización en tiempo real** por salas (Supabase Realtime Broadcast).
- **Historial en la nube** de los trazos por sala (Supabase REST + Postgres).
- **Fondo de pantalla con destino**: inicio, bloqueo o ambas.
- **Fondo automático** (~1 s tras cada cambio) o **fondo animado en tiempo real** que ajusta el dibujo completo a la pantalla.
- Widget de inicio con el último dibujo (se refresca al guardar y cada ~15 min).

## Configuración de Supabase (una sola vez)

1. Entra en el proyecto de Supabase y abre **SQL Editor → New query**.
2. Pega el contenido de [`supabase/schema.sql`](supabase/schema.sql) y pulsa **Run**.
3. Listo. La app ya puede guardar y recuperar los trazos de cada sala.

El esquema crea la tabla `pao_strokes` con RLS activado y sin políticas directas: el cliente solo accede mediante las funciones `pao_get_strokes`, `pao_add_stroke`, `pao_delete_stroke` y `pao_clear_room`.

También crea `pao_messages` para los mensajes de título compartidos. Si ya ejecutaste una versión anterior del esquema, vuelve a ejecutar el archivo completo: es idempotente y añade lo que falta.

## Cómo usar la sincronización

1. En los dos teléfonos: **Conectar** → escribe el mismo código de 8 caracteres → **Conectar**.
2. El indicador debe ponerse verde (**En vivo**).
3. Lo que dibuje uno aparece en el otro; deshacer y limpiar también se sincronizan.
4. Si uno entra más tarde, recibe el historial guardado de la sala.

El código de sala es el secreto compartido: usa uno generado por la app (8 caracteres aleatorios) y no lo publiques.

## Compilar

Requisitos: JDK 21, Android SDK (platform 35, build-tools 35) y Gradle 8.11+.

```bash
export JAVA_HOME=$HOME/.local/opt/jdk21
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew :app:assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

Validación:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

## Instalar en el teléfono

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O copia el APK al teléfono, ábrelo y permite «instalar apps desconocidas».

## Probar el fondo

- **Estático:** abre Pao → botón «Fondo» → elige *Inicio*, *Bloqueo* o *Ambas*.
- **Widget:** mantén pulsado el inicio → Widgets → Pao.
- **Animado:** Ajustes → Fondo de pantalla → Fondos animados → Pao.

## Guardar en la galería

Dentro del lienzo, despliega «Herramientas» y pulsa **«Guardar en galería»**. La imagen se guarda en `Pictures/SunnyDay` como PNG.

## Estructura

```
app/src/main/java/com/apppao/couplecanvas/
├── MainActivity.kt
├── PaoApplication.kt          # refresco periódico del widget
├── PaoViewModel.kt            # estado, guardado, sync y fondo
├── data/DrawingRepository.kt  # JSON + render PNG
├── model/Drawing.kt           # trazos serializables
├── sync/
│   ├── SyncManager.kt         # orquesta Realtime + REST
│   ├── SupabaseRealtime.kt    # WebSocket (protocolo Phoenix)
│   ├── SupabaseApi.kt         # funciones RPC
│   └── SyncModels.kt          # mensajes y estado
├── ui/                        # Compose: inicio, lienzo, pareja, tema
├── wallpaper/                 # fondo animado nativo
└── widget/                    # widget + worker
supabase/schema.sql            # tabla y funciones (ejecutar una vez)
```

## Notas técnicas

- Los trazos se identifican por `id` y `sender`, lo que permite deduplicar y deshacer solo los trazos propios.
- El canal Realtime lleva el código de sala en el nombre; el historial se recupera por RPC al conectar.
- Las claves de Supabase van en `BuildConfig` (la publishable key es pública por diseño). **Nunca** uses la secret key en la app.
