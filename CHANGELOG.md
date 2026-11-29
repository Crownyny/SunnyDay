# Registro de cambios (CHANGELOG)

Historial de versiones de SunnyDay. El formato se inspira en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el versionado sigue las reglas de [`VERSIONAMIENTO.md`](VERSIONAMIENTO.md).

## [0.13.0] — 2026-11-29 · versionCode 28

### Añadido
- **Pinceles**: bolígrafo, lápiz, marcador, resaltador, punteado y neón. Se aplican tanto al trazo libre como al borde de las formas.
- **Formas geométricas**: línea, rectángulo, rectángulo redondeado, círculo, triángulo, rombo, flecha, polígono, estrella, corazón y media luna.
- **Relleno o contorno** por forma, y número de lados/puntas configurable para polígono y estrella.
- **Colocación editable**: la forma o el emoji se coloca, se mueve, se redimensiona por esquinas y se gira antes de confirmarlo.
- **Rotación** con dos dedos y **redimensionado por esquinas** no uniforme (la esquina opuesta queda fija, como en Paint).
- **Emojis**: selector por categorías (Amor, Caritas, Animales, Naturaleza, Comida, Fiesta, Símbolos) con ~400 emojis.

### Cambiado
- La barra de herramientas pasa a herramientas primarias: **Dibujar, Formas, Emoji, Rellenar, Borrar, Mover y Pipeta**.
- La vista previa y el rasterizado comparten una única especificación de dibujo (`BrushSpec` / geometría pura de `Shape`).

### Notas
- El modelo `Stroke` se amplió de forma **aditiva** (`brush`, `shape`, `filled`, `segments`, `rotation`, `emoji`) con valores por defecto: sigue siendo compatible con los dibujos guardados y con la sincronización entre teléfonos.

## [0.12.9] — versionCode 27

- Cola de trazos pendientes y reinicio diario atómico; los trazos dibujados después de medianoche se conservan.

## [0.12.7]

- Imagen encima del dibujo y dibujo visible mientras se coloca el fondo.

## [0.12.6]

- Vista previa del inicio con el dibujo completo y zoom 0,25×.

## [0.12.5]

- Mover y zoom en la vista previa del inicio.

## [0.12.3]

- Recuadro fijo y zoom/movimiento del tablero para el fondo.

## [0.12.2]

- Recuadro movible sobre el dibujo completo para elegir el fondo.

## [0.12.1]

- Zoom con alejamiento hasta 0,25×.

## [0.12.0]

- Historial en Supabase y servicio en segundo plano persistente.

## [0.11.4]

- Recorte del fondo animado con la proporción real de la pantalla.

---

El histórico completo, con un commit por versión, está disponible con `git log --oneline` y `git tag -l`.
