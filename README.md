# SunnyDay — lienzo de pareja

App Android nativa (Kotlin + Jetpack Compose) para dibujar y compartir un lienzo en tiempo real con tu pareja.

## Estado actual (v0.16.2)

- **Nombre SunnyDay** e **icono del sol** (Icon.png adaptativo).
- **Título del inicio**: frases de la pareja que rotan, o una **cita única** con estilo editorial. La elección es **por persona** (lo que tú eliges lo ve la otra persona) y se gestiona en «Mensajes».
- **Vista previa del inicio:** puedes arrastrarla y pellizcar para acercar/alejar sin entrar a dibujar; toca el aviso «Toca aquí para centrar» para volver al centro.
- **Interfaz de dibujo compacta**: barra superior fina + dos filas de herramientas con iconos (sin panel apilado).
- **Herramientas**: Dibujar (con 6 pinceles), Formas (11 formas), Emoji (por categorías), Rellenar, Borrar, Mover y Pipeta.
- **Pinceles**: bolígrafo, lápiz, marcador, resaltador, punteado y neón; se aplican al trazo libre y al borde de las formas.
- **Formas geométricas**: línea, rectángulo, rectángulo redondeado, círculo, triángulo, rombo, flecha, polígono, estrella, corazón y media luna; con relleno/contorno, lados/puntas ajustables, rotación y redimensionado por esquinas antes de fijarlas.
- **Emojis**: se colocan como stickers editables (mover, redimensionar y girar) desde un selector con categorías.
- **Selector de color completo**: cuadrado saturación/brillo, barra de tono, paleta, colores recientes y hex.
- **Opacidad** ajustable (10–100 %).
- **Color de fondo del lienzo** (6 tonos suaves).
- **Cargar una foto**: como **fondo** (se ve el dibujo encima mientras la colocas) o como **imagen encima del dibujo**. Se puede **arrastrar y pellizcar** antes de confirmar; se sincroniza y la imagen superior se puede deshacer.
- **Reinicio diario global:** el día de la sala cambia a las **00:00 de Colombia** (`America/Bogota`) para los dos teléfonos, sin importar en qué país esté cada uno. Al cambiar se archiva el dibujo anterior y el lienzo empieza limpio. Si un teléfono estaba desconectado, al volver conserva y reenvía lo que dibujó después del corte; el servidor solo cierra lo anterior al corte y no permite reinicios hacia atrás.
- **Historial de dibujos:** cuadrícula por día con visor y opción de guardar en galería. **Ahora se guarda en Supabase**, así que los dos teléfonos ven los mismos días y no se pierde si uno reinicia la sala.
- **Segundo plano:** el servicio de conexión arranca activo por defecto, sobrevive al cerrar la tarea, se reinicia con el teléfono y un worker sube el historial cada 15 minutos aunque la app esté cerrada.
- **Tablero consistente:** proporción fija 3:4 en todos los dispositivos. Cada trazo guarda el tamaño de página en el que se dibujó y se reescala al tablero local, así que en un teléfono con pantalla distinta ya no se recorta parte del dibujo; al reconectar, la pareja intercambia su página para recolocar también los trazos antiguos.
- **Mover todo el contenido:** arrastra para explorar también los trazos que quedaron fuera del tablero y pellizca para zoom **0,25×–5×** (acercar o alejar). Toca «Mover» otra vez para centrar.
- **Gestos universales:** con **dos dedos** haces zoom y paneo del lienzo **en cualquier herramienta**; con un dedo dibujas. Al colocar un emoji/forma, un dedo **sobre el objeto** lo mueve y sobre **el fondo** mueve la vista; las esquinas redimensionan y la manilla **↻** gira.
- **Encuadre de la pareja:** se muestra un rectángulo azul con la zona que está viendo la otra persona y un botón en la barra superior para **centrar tu vista en su encuadre**.
- **Colocación centrada:** el emoji/forma aparece centrado en el área visible, sin resetear el zoom ni el paneo.
- **Recorte del fondo nítido:** vista previa a alta resolución con rejilla de regla de tercios.
- **Fondo ajustable:** modo **«Dibujo completo»** (todo el contenido, como la vista del inicio) con zoom y desplazamiento libre; se aplica a inicio, bloqueo o ambos.
- **Nombres editables:** cada uno cambia solo su nombre (por defecto «Juli» y «Pao») en «Pareja»; la identidad se asigna sola y el nombre se sincroniza. Cada uno edita y borra solo sus mensajes; el servidor también lo comprueba.
- **Grosor ajustable** con deslizador (2–40 dp).
- **Deshacer y rehacer**.
- **Guardar el dibujo actual en la galería** (Pictures/SunnyDay).
- **Exportar time-lapse:** convierte el dibujo (actual o de un día del historial) en un vídeo MP4 que reproduce los trazos en orden cronológico y lo guarda en Películas/SunnyDay.
- Guardado local automático del dibujo (JSON + PNG).
- **Reinicio diario atómico:** `pao_start_day` limpia la sala solo una vez por día; si el otro teléfono ya inició el día, no borra lo que se acaba de escribir. Los trazos dibujados después de medianoche se conservan.
- **Sincronización en tiempo real** por salas (Supabase Realtime Broadcast). Los trazos se guardan en una cola ordenada y, si falla la red, se reintentan: no se descartan al reconectar. El cambio de día conserva lo dibujado después de medianoche.
- **Convergencia estable:** el orden de dibujo lo fija una secuencia del servidor (`seq`) y el borrado es durable (lápidas). Las fotos se guardan en **Supabase Storage** y solo viaja su URL, sin re-descargarse en cada conexión.
- **Historial en la nube** de los trazos por sala (Supabase REST + Postgres).
- **Fondo de pantalla con destino**: inicio, bloqueo o ambas.
- **Fondo automático** (~1 s tras cada cambio) o **fondo animado en tiempo real** que respeta el recorte elegido.
- Widget de inicio con el último dibujo (se refresca al guardar y cada ~15 min).

## Versionamiento

Las versiones siguen **SemVer adaptado** (`MAJOR.MINOR.PATCH`) y cada release se etiqueta en git como `vX.Y.Z`. Las reglas completas (cuándo subir MINOR/PATCH, uso de `versionCode`, convención de commits, naming del APK y compatibilidad de datos/sincronización) están en [`VERSIONAMIENTO.md`](VERSIONAMIENTO.md); el historial por versión está en [`CHANGELOG.md`](CHANGELOG.md).

Versión actual: **0.16.0** (versionCode 32).

## Configuración de Supabase (una sola vez)

1. Entra en el proyecto de Supabase y abre **SQL Editor → New query**.
2. Pega el contenido de [`supabase/schema.sql`](supabase/schema.sql) y pulsa **Run**.
3. Listo. La app ya puede guardar y recuperar los trazos de cada sala.

El esquema crea la tabla `pao_strokes` con RLS activado y sin políticas directas: el cliente solo accede mediante las funciones `pao_get_strokes`, `pao_add_stroke`, `pao_delete_stroke` y `pao_clear_room`.

También crea `pao_messages` para los mensajes de título compartidos. Las funciones de editar y borrar exigen `p_author`, así que la base solo modifica el mensaje del autor que lo pide.

Y crea `pao_history` para el historial diario compartido: guarda los trazos de cada día (`pao_get_history` / `pao_save_history`) y una lista ligera de días (`pao_get_history_days`). Al abrir el historial, cada teléfono sube los días que solo tenga en local y descarga los del otro.

Si ya ejecutaste una versión anterior del esquema, vuelve a ejecutar el archivo completo: es idempotente, elimina las firmas antiguas y termina con `notify pgrst, 'reload schema'` para que el cambio surta efecto de inmediato.

## Historial en la nube

- El historial se guarda en Supabase por sala; los dos teléfonos ven los mismos días.
- Si un teléfono reinicia la sala primero, el otro archiva su copia local antes de aceptar el reinicio.
- Un worker cada 15 minutos sube el historial pendiente aunque la app esté cerrada.
- Los historiales antiguos que solo tengan PNG se suben como imagen para poder recuperarlos en el otro teléfono.

## Mensajes e identidad

1. En **Pareja → ¿Quién eres?** cada teléfono elige **Julio** o **Pao**.
2. En **Mensajes** solo aparecen los mensajes propios: cada uno escribe, edita y borra los suyos. Los de la otra persona se ven en el inicio, no en la pantalla de edición.
3. El inicio muestra únicamente los mensajes de la otra persona. Si aún no hay ninguno, aparece «Te amuu <3».
4. El teléfono del dueño se reconoce solo; el de Pao también en cuanto tenga algún mensaje suyo en la sala. Si no, basta con elegir **Pao** una vez.

## Mover y recortar

- **Mover** no mueve una foto plana: renderiza todo el contenido del dibujo, incluidos los trazos que quedaron fuera del tablero 3:4. Arrastra para descubrirlos y pellizca para acercarte.
- **Fondo → Mover y recortar** muestra el dibujo completo con un recuadro fijo de la proporción de la pantalla. **Arrastra el dibujo** para moverlo bajo el recuadro y **pellizca o usa el deslizador «Tablero»** para acercarlo o alejarlo (100–600 %). El recuadro rosa marca siempre la zona que quedará de fondo. Elige inicio, bloqueo o ambos; el recorte se guarda para el fondo automático y el animado.
- Para el **fondo animado**: ajusta el recorte y pulsa **«Usar este recorte en el fondo animado»**. El servicio usa la proporción real de la pantalla aunque la superficie del fondo animado sea más ancha o cuadrada.

## Cómo usar la sincronización

1. En los dos teléfonos: **Conectar** → escribe el mismo código de 8 caracteres → **Conectar**.
2. El indicador debe ponerse verde (**En vivo**).
3. Lo que dibuje uno aparece en el otro; deshacer y limpiar también se sincronizan.
4. Si uno entra más tarde, recibe el historial guardado de la sala.

El código de sala es el secreto compartido: usa uno generado por la app (8 caracteres aleatorios) y no lo publiques.

## Compilar

Requisitos: JDK 17 o 21, Android SDK (platform 35, build-tools 35) y Gradle 8.11+.

> Importante: JDK 25 o 27 **no** funcionan con el Kotlin DSL de Gradle 8.11 (falla con `JavaVersion.parse`). Usa JDK 17 o 21.

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk   # o la ruta a tu JDK 17/21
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

- **Estático:** abre SunnyDay → botón «Fondo» → elige *Inicio*, *Bloqueo* o *Ambas*.
- **Recortado:** «Fondo» → *Recortar zona del dibujo*, ajusta y elige destino.
- **Widget:** mantén pulsado el inicio → Widgets → SunnyDay.
- **Animado:** Ajustes → Fondo de pantalla → Fondos animados → SunnyDay.

## Guardar en la galería

Dentro del lienzo, despliega «Herramientas» y pulsa **«Guardar en galería»**. La imagen se guarda en `Pictures/SunnyDay` como PNG.

## Exportar time-lapse

Convierte un dibujo en vídeo: en el lienzo, «Herramientas» → **«Exportar time-lapse»**; o en el historial, abre un día y pulsa **«Exportar time-lapse»**. Reproduce los trazos en orden cronológico y guarda el MP4 en `Movies/SunnyDay`.

## Estructura

```
app/src/main/java/com/apppao/couplecanvas/
├── MainActivity.kt
├── PaoApplication.kt          # refresco periódico del widget
├── PaoViewModel.kt            # estado, guardado, sync y fondo
├── data/DrawingRepository.kt  # JSON + render PNG y contenido completo
├── data/WallpaperCrop.kt      # recorte de fondo persistente
├── data/DefaultTitleMessages.kt # 62 frases iniciales (migración)
├── model/Drawing.kt           # trazos serializables
├── model/TitleMessage.kt      # mensajes del título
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
