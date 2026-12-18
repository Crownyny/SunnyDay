# Registro de cambios (CHANGELOG)

Historial de versiones de SunnyDay. El formato se inspira en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el versionado sigue las reglas de [`VERSIONAMIENTO.md`](VERSIONAMIENTO.md).

## [0.16.3] — 2026-12-15 · versionCode 35

### Corregido
- **El dibujo de la pareja no aparecía al abrir la app:** el historial se pedía una sola vez al conectar y, si la red no estaba lista, el lienzo quedaba vacío. Ahora se reintenta con espera creciente, se vuelve a descargar tras un corte del WebSocket y el lienzo muestra «Cargando» y bloquea el dibujo hasta tener el estado remoto, para no dibujar encima de lo que no se había cargado. Cubierto por `HistoryLoaderTest`.
- **Bote de pintura en el fondo:** el relleno se hacía solo dentro del bitmap del contenido y fallaba en los bordes por redondeo; además, al rellenar el fondo, el margen visible alrededor quedaba con el color anterior. Ahora el relleno se pega al borde si hace falta y el color del fondo exterior se extiende a todo el área visible (también en inicio y fondo de pantalla). Cubierto por `FloodFillTest`.
- **Lápidas de undo que no llegaban al servidor:** si el borrado fallaba o se cortaba la app, el trazo seguía vivo en la pareja; ahora los deletes se reintentan y las lápidas locales pendientes se reenvían al cargar el historial. Cubierto por `MergeEngineTest`.
- **Primer trazo tras el reinicio diario:** conservaba la página del dibujo en vez de mezclar la página vieja del trazo con la del tablero. Cubierto por `StrokePageSpaceTest`.

### Cambiado
- **Credenciales de Supabase fuera del repositorio:** la URL y la publishable key se leen desde `local.properties` (o variables de entorno) en tiempo de compilación; el build se detiene con un mensaje claro si faltan. El repositorio no incluye credenciales y cada persona conecta su propia base de datos (ver README).

## [0.16.2] — 2026-12-14 · versionCode 34

### Corregido
- **Trazos que desaparecían al cambiar el día en husos distintos:** el reinicio diario usaba la medianoche local de cada teléfono. El que cambiaba primero archivaba y borraba lo que el otro aún estaba dibujando; además el teléfono atrasado podía reiniciar hacia atrás y limpiar la sala otra vez. Ahora el día de la sala cambia a una **hora global: medianoche de Colombia** (`America/Bogota`, UTC−5), tanto en el cliente como en `pao_start_day`.
- **Protección al reconectar:** si un teléfono estaba desconectado durante el reinicio, al volver conserva y reenvía sus trazos posteriores al corte; los anteriores se archivan. El servidor solo cierra lo anterior al corte y rechaza marcas de día retroactivas o con otra hora. Cubierto por `MergeEngineTest`, `DayBoundaryPolicyTest` y `RoomDayTest`.

### Requiere
- Ejecutar en Supabase el SQL actualizado de `pao_start_day` y la migración de marcas de día de [`supabase/schema.sql`](supabase/schema.sql) (idempotente).

### Notas
- El historial usa las fechas del día de Colombia. Los registros antiguos (fechas de España) se conservan; durante el cambio puede haber un día con etiqueta solapada, sin pérdida de trazos.

## [0.16.1] — 2026-12-14 · versionCode 33

### Corregido
- **Parte del tablero desaparecía en el otro teléfono:** cada trazo se guardaba en píxeles del tablero del teléfono que dibujaba y el otro lo interpretaba contra su propio tamaño. Ahora el trazo lleva el tamaño de página en el que se dibujó y el render lo reescala; también se intercambia la página al reconectar para recolocar los trazos antiguos. Cubierto por `StrokePageSpaceTest`, `CanvasPageSyncTest` y `MergeEngineTest`.

### Notas
- Sin cambios de esquema: los campos nuevos son aditivos y los clientes antiguos los ignoran.
- Compatible entre versiones: los trazos nuevos se ven bien con la versión nueva en ambos teléfonos; los antiguos se recolocan cuando ambos actualizan y coinciden en el canal.

## [0.16.0] — 2026-12-10 · versionCode 32

### Añadido
- **Exportar time-lapse:** convierte el dibujo (el actual o un día del historial) en un vídeo MP4 que reproduce los trazos en orden cronológico y lo guarda en Películas/SunnyDay. Accesible desde «Más» en el lienzo y desde el visor del historial.

### Cambiado
- **Sincronización más robusta:** generaciones de pendientes (un `redo` ya no se limpia con la confirmación de un envío anterior) y lápidas acotadas a dos días.
- **Código interno extraído a módulos puros con tests:** caché de imágenes fallidas, política de caché de mensajes, commit de la capa de foto, seguimiento de reintentos, política de historial en segundo plano y geometría del viewport.

### Corregido
- El vídeo time-lapse publicaba un solo frame por trazo en vez de la duración del plan; ahora drena tras cada frame (sin bloqueo por backpressure). Cubierto por `TimeLapsePlanTest.expandedFramesRepiteCadaTrazoSegunSuDuracion`.

### Notas
- Sin cambios de esquema; la sincronización sigue siendo compatible entre versiones.

## [0.15.0] — 2026-12-06 · versionCode 31

### Añadido
- **Nombres editables:** cada uno cambia solo el suyo (por defecto «Juli» y «Pao»); la identidad se asigna automáticamente y el nombre se sincroniza con la pareja. Se elimina el selector Yo/Pareja.
- **Cita editorial:** alternativa al título con frases. Cada persona escribe su **cita** y su **subtítulo**, y la otra los ve en su inicio. Se elige en «Mensajes» y el estilo también se sincroniza por persona.
- **Fondo «Dibujo completo»:** el fondo usa todo el contenido del dibujo (como la vista del inicio), con zoom y desplazamiento libre y botón «Ver todo».
- **Encuadre de la pareja persistente:** se mantiene el último encuadre recibido (con su nombre) aunque deje de enviarse.

### Cambiado
- **Menos tráfico (egress):** el encuadre se envía solo cuando cambia (con intervalo mínimo) y la reconexión usa backoff (3–60 s).
- **Recorte del fondo** con vista previa de alta resolución y rejilla de tercios.

### Corregido
- **OutOfMemoryError** al renderizar el contenido (inicio/fondo): se limita a 2048 px.
- El nombre de la pareja se actualiza por sincronización, sin tener que editarlo en los dos teléfonos.

### Notas
- Compatible entre versiones: los mensajes de perfil nuevos se ignoran en versiones antiguas.

## [0.14.0] — 2026-12-06 · versionCode 30

### Añadido
- **Gestos universales:** con **dos dedos** haces zoom y paneo del lienzo en **cualquier herramienta**; con un dedo dibujas. Al colocar un emoji/forma, un dedo sobre el objeto lo mueve y sobre el fondo mueve la vista.
- **Manilla de giro ↻** para rotar el objeto colocado; las esquinas siguen redimensionando.
- **Encuadre de la pareja:** rectángulo azul con la zona que ve la otra persona y botón en la barra superior para centrar tu vista en su encuadre.
- **Colocación centrada:** emojis y formas aparecen centrados en el área visible, sin resetear el zoom ni el paneo.
- **Recorte del fondo más nítido:** vista previa a alta resolución con rejilla de regla de tercios.
- **Barra de colocación compacta** (solo Cancelar/Colocar).

### Cambiado
- **Lienzo estable:** el tablero queda anclado y la barra inferior flota; ya no se redimensiona ni se recentra al abrir paneles.

### Corregido
- La vista ya no se mueve sola al **apoyar o levantar un dedo** durante un pellizco.
- El emoji/forma colocado ya no salta de posición al confirmar con el lienzo ampliado o reducido.

### Notas
- Compatible entre versiones: los mensajes de encuadre nuevos se ignoran en versiones antiguas.
- El encuadre de la pareja se comparte desde la pantalla de dibujo, con ambos teléfonos en la misma sala.

## [0.13.1] — 2026-12-06 · versionCode 29

### Corregido
- **Solapamiento y sobrescritura de trazos**: el orden de dibujo usa la secuencia del servidor (`seq`) en vez del reloj del cliente, y se elimina la sincronización de estado-completo entre pares que podía «resucitar» trazos borrados.
- **Borrado durable**: `undo`, `clear` y el reinicio diario marcan el trazo como eliminado (lápida) en el servidor en lugar de borrarlo físicamente.
- **«Limpiar» no resucita el lienzo**: el fetch del historial espera a que se procesen las escrituras pendientes (por ejemplo, un `clear`) para no leer un estado anterior y volver a mostrar los trazos viejos. El `clear` además se reintenta si falla.
- **Egress**: las fotos se suben a Supabase Storage y el trazo viaja solo con la URL; el historial se descarga de forma incremental.

### Añadido
- Botón para **copiar el código de sala** (Pareja), para guardarlo antes de reinstalar.
- Reglas de respaldo que excluyen los archivos grandes para que el `room_code` se respalde de forma fiable.

### Notas
- Compatible entre versiones: un teléfono con la versión anterior y otro con la nueva pueden convivir.
- Requiere ejecutar el SQL de [`FASE2-SYNC.md`](FASE2-SYNC.md) (§4.2 y §4.4) en Supabase.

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
