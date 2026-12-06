# Instrucciones para agentes (SunnyDay)

Estas reglas aplican a **cada sesión de trabajo** en este repositorio.

## Regla principal: todo error se convierte en un test

Cada vez que aparezca un error, hay que dejarlo cubierto por un test de regresión antes de dar la tarea por terminada. Esto incluye, entre otros:

- Errores de compilación o de tipos (que el build o el lint detecten).
- Fallos de tests existentes.
- Bugs de lógica reproducibles (matemáticas del recorte, transformaciones de coordenadas, sincronización, serialización, reinicio diario, etc.).
- Comportamientos inesperados detectados durante la validación.

Procedimiento:

1. Reproducir o aislar el error con el menor caso posible.
2. Añadir un test que **falle con el código actual** y **pase con la corrección**.
3. Ubicar el test en la suite que corresponda (normalmente `app/src/test/java/com/apppao/couplecanvas/`).
4. Ejecutar la validación completa (ver abajo) y confirmar que el nuevo test pasa.
5. En el mensaje de commit, mencionar el test añadido y el bug que previene.

Si un error no es testeable de forma razonable (por ejemplo, un fallo puramente visual de Compose sin lógica extraíble), hay que:

- Extraer la lógica a una función pura testeable y cubrirla, o
- Documentar en el propio código y en la descripción de la tarea por qué no se cubre con test.

Un error sin test (o sin justificación explícita) cuenta como trabajo incompleto.

## Validación del proyecto

- JDK: **17 o 21**. El JDK 27 (default del sistema) rompe Gradle 8.11 con el Kotlin DSL.
- Comando de validación:

  ```bash
  export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
  export ANDROID_HOME=$HOME/Android/Sdk
  ./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
  ```

- El APK de debug queda en `app/build/outputs/apk/debug/app-debug.apk`.

## Prueba en el dispositivo (obligatoria al cerrar una versión)

Al terminar una versión (o una tanda de cambios que se vaya a dar por buena), hay que **instalarla y probarla en el celular conectado** si hay uno disponible:

```bash
export ANDROID_HOME=$HOME/Android/Sdk
$ANDROID_HOME/platform-tools/adb devices          # ¿hay dispositivo?
$ANDROID_HOME/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
```

- Si hay dispositivo, la versión **no se da por terminada** hasta instalarla y probar el flujo afectado en el teléfono.
- Si no hay dispositivo conectado, hay que dejarlo escrito explícitamente en el resumen de la tarea (no asumir que se probó).
- No se considera válida una validación que solo ejecute Gradle si el cambio es de UI o de comportamiento en el dispositivo.

## Versionamiento

La fuente de verdad completa es [`VERSIONAMIENTO.md`](VERSIONAMIENTO.md); esto es el resumen operativo.

- **Esquema:** SemVer adaptado `MAJOR.MINOR.PATCH` (p. ej. `0.13.1`).
- **Serie 0.x:**
  - **MINOR** → funcionalidad nueva compatible (pinceles, formas, emojis, historial…). Al subir MINOR, PATCH vuelve a `0`. Ejemplo: `0.12.x → 0.13.0`.
  - **PATCH** → correcciones y ajustes sin función nueva (bugs, textos, rendimiento, refactors). Ejemplo: `0.13.0 → 0.13.1`.
  - **Regla de oro:** si el usuario **nota algo nuevo**, es MINOR; si solo se **arregla o pule** algo existente, es PATCH.
  - **MAJOR** queda reservado a `0` hasta la primera versión estable (`1.0.0`).
- **Cambios incompatibles (0.x):** aunque `0.x` no promete estabilidad, un cambio no retrocompatible (esquema de datos que ya no lea lo guardado, protocolo de sync que rompa entre versiones) se publica como **MINOR** y se marca con `(BREAKING)` en el changelog y en el commit.
- **versionCode:** entero positivo, estrictamente creciente, único y **+1 en cada build publicado** (también en PATCH y en pre-releases). Vive en `app/build.gradle.kts` (`versionCode` / `versionName`).
- **Tags:** cada release lleva tag anotado `vX.Y.Z`:
  `git tag -a v0.13.0 -m "SunnyDay 0.13.0: <resumen>"`.
  Los guardados internos pueden usar nombres descriptivos (p. ej. `fase2-formas-estable`).
- **Pre-releases:** `X.Y.Z-alpha.N`, `-beta.N` o `-rc.N`; también suben `versionCode`.
- **APK de release:** `SunnyDay-v<version>.apk` (raíz o `dist/`). Debug: `app/build/outputs/apk/debug/app-debug.apk`.
- **Compatibilidad de datos/sync (crítico):**
  1. Todo campo nuevo en `Stroke`/`Drawing` debe tener **valor por defecto** (los decodificadores usan `ignoreUnknownKeys = true`).
  2. **Nunca** renombrar ni eliminar campos sin **migración** en `data/DrawingRepository.load()`.
  3. Un cambio de esquema no aditivo requiere migración probada y marca `(BREAKING)`.
  4. Cambios de UI/render son seguros entre versiones.

### Checklist de release

1. Elegir MINOR o PATCH según la regla de oro.
2. Actualizar `versionName` y `versionCode` en `app/build.gradle.kts`.
3. Actualizar «Estado actual» del `README.md` y el `CHANGELOG.md`.
4. Validar con el comando de la sección «Validación del proyecto».
5. Probar en el teléfono (`adb devices` + `adb install -r …/app-debug.apk`), si hay uno conectado. Si no lo hay, anotarlo en el resumen.
6. Commit de release: `SunnyDay X.Y.Z: <resumen>`.
7. Tag anotado: `git tag -a vX.Y.Z -m "SunnyDay X.Y.Z: <resumen>"`.
8. Copiar el APK a `SunnyDay-vX.Y.Z.apk`.
9. (Opcional) `git push && git push --tags`.

## Commits

- **Release:** `SunnyDay X.Y.Z: <resumen en español, en minúsculas>`.
  - Ejemplo: `SunnyDay 0.13.0: pinceles, formas, rotación y emojis`.
- **Trabajo en curso (sin release):** `SunnyDay: <descripción>`.
- **Cambio incompatible:** añadir `(BREAKING)` al final del asunto.
- Si un error queda cubierto por un test (ver regla principal), mencionarlo en el cuerpo del commit: test añadido y bug que previene.
- Commits de checkpoint (para poder revertir una tanda de cambios): mensaje neutro y explícito, p. ej. `chore: checkpoint antes de <hito>`.

## Otras convenciones

- No commitear cambios ajenos sin separarlos: si el árbol de trabajo ya tiene cambios sin commitear, identificar y preservar lo que no sea parte de la tarea.
- Nunca incluir claves secretas de Supabase en la app; la publishable key es pública por diseño.
- El historial de cambios se documenta en `CHANGELOG.md` (estilo Keep a Changelog).
