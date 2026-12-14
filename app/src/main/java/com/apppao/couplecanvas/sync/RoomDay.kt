package com.apppao.couplecanvas.sync

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Zona horaria única de la sala. La medianoche de Colombia (UTC−5, sin cambio
 * de horario) separa el día viejo del nuevo en los dos teléfonos, sin importar
 * en qué país esté cada uno. Cambiar este valor cambia la hora global de
 * reinicio para toda la app.
 */
val ROOM_DAY_ZONE: ZoneId = ZoneId.of("America/Bogota")

/** Fecha del día de la sala para un instante dado (por defecto, ahora). */
fun currentRoomDay(now: Instant = Instant.now()): String =
    now.atZone(ROOM_DAY_ZONE).toLocalDate().toString()

/** Instante en milisegundos del inicio del día de sala [day]. */
fun startOfRoomDay(day: String): Long =
    LocalDate.parse(day).atStartOfDay(ROOM_DAY_ZONE).toInstant().toEpochMilli()
