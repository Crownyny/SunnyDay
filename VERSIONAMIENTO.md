# Versionamiento de SunnyDay

Este documento define cómo se numeran, publican y etiquetan las versiones de la app, y las reglas de compatibilidad de datos que hay que respetar al evolucionar el modelo y la sincronización.

## Esquema

Usamos **Versionado Semántico (SemVer) adaptado**, con el formato `MAJOR.MINOR.PATCH` (por ejemplo `0.13.0`).

Mientras la app esté en la serie **0.x** (antes de la primera versión estable) se aplican estas reglas:

- **MAJOR** — reservado. Se queda en `0` hasta la primera versión considerada estable y distribuida de forma general; ese día se publica `1.0.0`. A partir de ahí, un cambio **incompatible** sube MAJOR.
- **MINOR** — **funcionalidades nuevas compatibles** (pinceles, formas, emojis, historial, etc.). Al subir MINOR, PATCH vuelve a `0`. Ejemplo: `0.12.x → 0.13.0`.
- **PATCH** — **correcciones y ajustes** sin funcionalidad nueva (bugs, textos, rendimiento, refactors internos). Ejemplo: `0.13.0 → 0.13.1`.

> Regla de oro: si el usuario **nota algo nuevo**, es MINOR; si solo se **arregla o pule** algo existente, es PATCH.

### Cambios incompatibles en la serie 0.x

Aunque `0.x` no promete estabilidad, cualquier cambio **no retrocompatible** (por ejemplo, un esquema de datos que ya no pueda leer lo guardado, o un protocolo de sincronización que rompa entre versiones) se publica como **MINOR** y se marca de forma explícita en el changelog y en el mensaje del commit con el sufijo `(BREAKING)`. A partir de `1.0.0`, ese mismo tipo de cambio sube **MAJOR**.

## versionCode

- Es un entero **positivo, estrictamente creciente y único** por cada build publicado.
- Se incrementa **siempre en +1** en cada release, aunque sea un PATCH; no se saltan números ni se reutilizan. Android y Google Play lo exigen monotónico.
- La fuente de verdad es `app/build.gradle.kts`:

  ```kotlin
  versionCode = 28
  versionName = "0.13.0"
  ```

- El `versionCode` **no** codifica el significado semántico de la versión; solo marca el orden de publicación.

## Etiquetas (tags) de git

- Cada release publicado lleva un **tag anotado** `v<versionName>`:

  ```bash
  git tag -a v0.13.0 -m "SunnyDay 0.13.0: <resumen>"
  ```

- Los puntos de guardado internos (para probar o para poder hacer rollback) pueden usar nombres descriptivos, por ejemplo `fase2-formas-estable`, pero **el release oficial siempre es `vX.Y.Z`**.

## Mensajes de commit

- Release: `SunnyDay X.Y.Z: <resumen en español, en minúsculas>`.
  - Ejemplo: `SunnyDay 0.13.0: pinceles, formas, rotación y emojis`.
- Trabajo en curso (sin release todavía): `SunnyDay: <descripción>`.

## Nombre del APK

- Release: `SunnyDay-v<version>.apk` (en la raíz del repositorio o en `dist/`).
- Debug para probar en el teléfono: `app/build/outputs/apk/debug/app-debug.apk`.

## Pre-releases

Si hace falta distribuir una prueba antes del release definitivo:

- Formato `X.Y.Z-alpha.N`, `-beta.N` o `-rc.N` (SemVer).
- También sube `versionCode` en +1, porque es un build distinto.
- Ejemplo: `0.13.0-beta.1` (versionCode 28) y luego `0.13.0` (versionCode 29).

## Compatibilidad de datos y sincronización (crítico)

SunnyDay guarda el dibujo como JSON local y lo sincroniza **entre dos teléfonos que pueden estar en versiones distintas**. Por eso:

1. **Todo campo nuevo** en `Stroke` / `Drawing` debe tener **valor por defecto**. Los decodificadores usan `ignoreUnknownKeys = true`: un teléfono con versión vieja ignora los campos nuevos y uno nuevo lee los datos viejos con sus valores por defecto.
2. **Nunca** renombrar ni eliminar campos existentes sin una **migración** en `data/DrawingRepository.load()` (como ya se hizo para `id`/`sender`).
3. Un cambio de esquema **no aditivo** requiere una migración probada y se marca como `(BREAKING)` (MINOR en `0.x`, MAJOR desde `1.0`).
4. Cambios de **UI o de render** son seguros: un teléfono con versión vieja simplemente muestra el trazo con la apariencia antigua.

## Checklist de release

1. Elegir el número según las reglas (MINOR si hay función nueva, PATCH si solo se corrige).
2. Actualizar `versionName` y `versionCode` en `app/build.gradle.kts`.
3. Actualizar la sección «Estado actual» del `README.md` y el `CHANGELOG.md`.
4. Validar:

   ```bash
   export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
   ./gradlew :app:testDebugUnitTest :app:assembleDebug
   ```

5. Instalar y probar en el teléfono:

   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

6. Commit: `SunnyDay X.Y.Z: <resumen>`.
7. Tag: `git tag -a vX.Y.Z -m "SunnyDay X.Y.Z: <resumen>"`.
8. Copiar el APK a `SunnyDay-vX.Y.Z.apk`.
9. (Opcional) Publicar: `git push && git push --tags`.

## Historial de versiones

Las entradas recientes están en [`CHANGELOG.md`](CHANGELOG.md); el histórico completo por tag vive en git (`git tag -l`).

| Versión | versionCode | Resumen |
|---|---|---|
| 0.16.2 | 34 | Reinicio diario global a medianoche de Colombia; nunca hacia atrás y conserva/reenvía los trazos del día nuevo si el otro teléfono estaba desconectado |
| 0.16.1 | 33 | Trazos reescalados entre tableros de distinto tamaño; intercambio de página al reconectar para recolocar los antiguos |
| 0.16.0 | 32 | Exportar time-lapse (MP4) del dibujo actual y de cada día del historial; sync más robusta (generaciones y lápidas acotadas) |
| 0.15.0 | 31 | Nombres editables sincronizados, cita editorial por persona (con subtítulo), fondo «Dibujo completo» ajustable y menos egress |
| 0.14.0 | 30 | Gestos universales (dos dedos = zoom/paneo), manilla ↻, encuadre de la pareja, colocación centrada y recorte nítido |
| 0.13.1 | 29 | Sincronización estable (orden por `seq` + lápidas), imágenes en Storage y copia del código de sala |
| 0.13.0 | 28 | Pinceles, 11 formas con relleno/contorno/rotación, media luna, emojis por categorías y colocación editable |
| 0.12.9 | 27 | Cola de trazos pendientes y reinicio diario atómico |
| 0.12.7 | — | Imagen encima del dibujo y dibujo visible al colocar fondo |
| 0.12.6 | — | Vista previa del inicio con el dibujo completo y zoom 0,25× |
| 0.12.5 | — | Mover y zoom en la vista previa del inicio |

> El `versionCode` exacto de cada versión puede consultarse en el historial de git o en el APK publicado; la regla es que siempre crezca de uno en uno por build publicado.

