<div align="center">

<img src="Icon.png" width="132" alt="Icono de SunnyDay: un sol sonriente" />

# Sunny Day

**Un lienzo privado para dos, en tiempo real.**

Dibujen juntos aunque estén a kilómetros, déjense mensajes que se quedan y conviertan cada día en un recuerdo que pueden enmarcar.

[![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white&style=flat-square)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white&style=flat-square)](https://developer.android.com/jetpack/compose)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white&style=flat-square)](#-compilar-y-ejecutar)
[![Supabase](https://img.shields.io/badge/Supabase-tu%20propia%20base-3FCF8E?logo=supabase&logoColor=white&style=flat-square)](#-conecta-tu-propia-base-de-datos)
[![Versión](https://img.shields.io/badge/versi%C3%B3n-0.16.3-E85D8B?style=flat-square)](CHANGELOG.md)

</div>

> [!IMPORTANT]
> **Esta app necesita tu propia base de datos para funcionar.** El repositorio no incluye credenciales ni una instancia compartida de Supabase. Sigue la guía [Conecta tu propia base de datos](#-conecta-tu-propia-base-de-datos): crear tu proyecto gratuito y ejecutar el SQL toma unos minutos.

## ✨ Qué es Sunny Day

Sunny Day es una app Android nativa para compartir un lienzo de dibujo con tu pareja en tiempo real. Lo que uno dibuja aparece en el teléfono del otro mientras lo está haciendo; al final del día el dibujo se archiva en el historial compartido y la sala empieza limpia a la medianoche de Colombia (`America/Bogota`), sin importar en qué país esté cada persona.

Nació como un regalo para dos y está construida para sentirse cercana, bonita y estable: sincronización en tiempo real, historial en la nube, fondos de pantalla personalizados, widget y pequeños detalles para demostrarse cariño todos los días.

## 📸 Capturas

<p align="center">
  <img src="docs/screenshots/inicio.jpg" width="280" alt="Pantalla de inicio de Sunny Day" />
</p>

<p align="center"><em>Inicio: la cita de la pareja, el último dibujo compartido y el estado de la sala. El código de sala está ocultado por privacidad.</em></p>

### Dibujos hechos a cuatro manos

<p align="center">Estas son capturas reales de dibujos creados desde el lienzo compartido y vistos con la herramienta <strong>Mover</strong>.</p>

<table align="center">
  <tr>
    <td align="center"><img src="docs/screenshots/dibujo-will-u-kiss-me.jpg" width="225" alt="Dibujo con el mensaje Will u kiss me, corazón y emoji de beso" /><br/><sub><b>Will u kiss me</b></sub></td>
    <td align="center"><img src="docs/screenshots/dibujo-i-love-your-bright.jpg" width="225" alt="Dibujo con el mensaje I love your bright, estrella y corazón amarillo" /><br/><sub><b>I love your bright</b></sub></td>
    <td align="center"><img src="docs/screenshots/dibujo-i-love-u.jpg" width="225" alt="Dibujo con el mensaje I love u y un corazón grande rosa" /><br/><sub><b>I love u</b></sub></td>
  </tr>
</table>

## 🎨 Lo que puede hacer

### Dibujar sin soltar el teléfono

- **Lienzo 3:4 compartido** en todos los dispositivos, con pinceles, formas, emojis y fotos.
- **Seis pinceles**: bolígrafo, lápiz, marcador, resaltador, punteado y neón; grosor ajustable de 2 a 40 dp y opacidad del 10 % al 100 %.
- **Once formas geométricas**: línea, rectángulo, rectángulo redondeado, círculo, triángulo, rombo, flecha, polígono, estrella, corazón y luna; con contorno o relleno, lados/puntas, rotación y redimensionado por esquinas.
- **Emojis como stickers**: se colocan como objetos editables (mover, redimensionar y girar) desde un selector con categorías.
- **Selector de color completo**: cuadrado de saturación/brillo, barra de tono, paleta, colores recientes y hexadecimal.
- **Relleno, borrador, mover, pipeta, deshacer y rehacer**; fondos de lienzo en seis tonos suaves.
- **Fotos**: como fondo o como imagen encima del dibujo, con arrastre y pellizco antes de confirmar.
- **Gestos universales**: dos dedos para pellizcar y mover la vista en cualquier herramienta (`0,25×–5×`); un dedo dibuja.

### Cercanía en tiempo real

- **Salas privadas con código de 8 caracteres**: los dos teléfonos escriben el mismo código y el lienzo se vuelve a unir al instante.
- **Sincronización robusta**: los trazos se guardan en una cola ordenada y se reintentan si falla la red; el orden definitivo lo asigna el servidor (`seq`) y los borrados usan lápidas durables, así nada «resucita» al reconectar.
- **Historial en la nube**: cada día se archiva y se sincroniza en Supabase; los dos teléfonos ven los mismos días aunque uno reinstale la app.
- **Encuadre de la pareja**: un rectángulo azul muestra la zona que está mirando la otra persona y un botón permite centrar tu vista en su encuadre.
- **Mensajes y citas por persona**: cada uno edita su nombre, su cita editorial y su subtítulo; lo que eliges lo ve tu pareja en el inicio.
- **Servicio en segundo plano**: la conexión sigue viva al salir de la app, se reinicia con el teléfono y un worker sincroniza el historial aunque la app esté cerrada.

### Recuerdos y personalización

- **Reinicio diario global** a las 00:00 de Colombia (`America/Bogota`) para ambos teléfonos; lo dibujado después de medianoche se conserva.
- **Historial de dibujos** en cuadrícula diaria, con visor y opción de guardar en la galería.
- **Time-lapse**: convierte el dibujo actual o un día del historial en un vídeo MP4 que reproduce los trazos en orden cronológico y lo guarda en `Películas/SunnyDay`.
- **Guardar en galería** el dibujo actual como PNG en `Pictures/SunnyDay`.
- **Widget de inicio** con el último dibujo.
- **Fondo de pantalla** estático o animado en tiempo real, con destino inicio, bloqueo o ambos; recorte con zoom, paneo y rejilla de tercios.

## 🔌 Conecta tu propia base de datos

Sunny Day no trae claves ni apunta a ninguna base de datos compartida. Para hacerlo funcionar necesitas crear tu propio proyecto de **Supabase** (tiene plan gratuito):

1. Entra en [supabase.com](https://supabase.com/) y crea un proyecto nuevo.
2. Abre **SQL Editor → New query**, pega el contenido completo de [`supabase/schema.sql`](supabase/schema.sql) y pulsa **Run**. El script es idempotente: crea las tablas `pao_strokes`, `pao_messages` y `pao_history`, las funciones RPC, las políticas de acceso y el bucket de Storage `pao-images`. Si actualizas el esquema más adelante, vuelve a ejecutar el archivo completo.
3. Ve a **Project Settings → API** y copia la **Project URL** y la **publishable key** (`sb_publishable_...`). Usa solo esa clave pública; **nunca** pongas la `service_role` o una clave secreta dentro de la app.
4. Copia `local.properties.example` a `local.properties` y completa tus datos:

```properties
sdk.dir=/ruta/a/tu/Android/Sdk
SUPABASE_URL=https://tu-proyecto.supabase.co
SUPABASE_KEY=tu_publishable_key
```

5. Listo. Si faltan `SUPABASE_URL` o `SUPABASE_KEY`, Gradle se detiene con un mensaje claro que recuerda cómo configurarlas. También puedes pasarlas como variables de entorno o propiedades de Gradle con esos mismos nombres.

> [!WARNING]
> `local.properties` está en `.gitignore` y no debe subirse al repositorio. No publiques tus claves, capturas con el código de sala ni el contenido de tu base de datos. El código de sala es el secreto compartido de la pareja: usa uno generado por la app y trátalo como una contraseña.

## 🔒 Privacidad

- Tus dibujos, mensajes e imágenes viven en **tu proyecto de Supabase**; no hay un servidor intermedio de Sunny Day.
- La tabla de trazos tiene RLS activado y sin políticas directas: el cliente solo accede mediante funciones `security definer` acotadas a la sala.
- Las fotos se suben al bucket público `pao-images` de tu proyecto y en la sala solo viaja su URL.
- Las claves de Supabase se leen en tiempo de compilación desde `local.properties` (ignorado por git) y no forman parte del código fuente.

## 🛠️ Compilar y ejecutar

**Requisitos:** JDK 17 o 21, Android SDK con platform 35 y build-tools 35, y Gradle 8.11+ (el wrapper incluido se encarga).

> [!NOTE]
> JDK 25 o 27 no funcionan con el Kotlin DSL de Gradle 8.11. Usa JDK 17 o 21.

```bash
git clone https://github.com/Crownyny/SunnyDay.git
cd SunnyDay
cp local.properties.example local.properties   # edita SUPABASE_URL y SUPABASE_KEY
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk   # ajusta a tu JDK 17/21
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew :app:assembleDebug
```

El APK de debug queda en `app/build/outputs/apk/debug/app-debug.apk`.

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Validación completa (build, tests unitarios y lint):

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

## 🧪 Probar la sincronización en dos teléfonos

1. Instala la app en los dos teléfonos y abre **Conectar** en ambos.
2. Escribe el mismo código de 8 caracteres (puedes generarlo con **Generar**) y pulsa **Conectar**.
3. El indicador superior debe ponerse verde (**En vivo**). Lo que dibuje uno aparece en el otro en tiempo real.
4. Si uno entra más tarde, descarga el historial guardado de la sala. En **Historial** aparecen los días archivados y se pueden abrir, guardar o exportar como time-lapse.

## 🧱 Arquitectura

```text
Teléfono A  ⇄  Supabase (Postgres + RPC + Realtime + Storage)  ⇄  Teléfono B
   │                ▲
   │                └── SQL en supabase/schema.sql (RLS + funciones security definer)
   └── Room + LiveData/Compose + SyncManager (Realtime Broadcast + REST + reintentos)
```

- **Realtime Broadcast** muestra los trazos al instante; **RPC REST** los persiste y el servidor asigna el orden total (`seq`).
- **Borrado durable con lápidas**: deshacer y limpiar se propagan y no se pierden si un teléfono está desconectado.
- **Historial y fotos**: el historial se guarda en `pao_history` y las imágenes en el bucket `pao-images`; el cliente reintenta la carga al abrir la app.
- **Reinicio diario atómico**: `pao_start_day` cierra el día una sola vez y solo hacia adelante, con la medianoche de Colombia como referencia global.

## 🗂️ Estructura del proyecto

```text
app/src/main/java/com/apppao/couplecanvas/
├── MainActivity.kt
├── PaoApplication.kt          # refresco periódico del widget
├── PaoViewModel.kt            # estado, guardado, sync y fondo
├── data/                      # JSON + PNG, historial, time-lapse, recortes
├── model/                     # Drawing, Stroke, Shape, Brush, PageSize…
├── sync/                      # SyncManager, SupabaseApi, SupabaseRealtime, MergeEngine
├── ui/                        # Compose: inicio, lienzo, pareja, historial, mensajes
├── wallpaper/                 # fondo animado nativo
├── widget/                    # widget + worker
└── service/                   # conexión en segundo plano y arranque
supabase/schema.sql            # esquema completo para tu proyecto (ejecutar una vez)
docs/screenshots/              # capturas usadas en este README
```

## 📚 Más documentación

- [`CHANGELOG.md`](CHANGELOG.md): historial de versiones y cambios por release.
- [`VERSIONAMIENTO.md`](VERSIONAMIENTO.md): reglas de versionado, tags y compatibilidad de datos/sync.
- [`AGENTS.md`](AGENTS.md): guía de contribución para agentes y desarrolladores (validación, tests de regresión y prueba en dispositivo).

## 💛 Créditos

Hecho con cariño para dibujar juntos un poquito cada día. Si te sirve para tu propia historia, ¡me encantará saberlo!

<div align="center">
  <sub>Sunny Day · un rayito de sol para compartir de a dos</sub>
</div>
