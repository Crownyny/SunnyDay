package com.apppao.couplecanvas.sync

import java.time.LocalDate

/**
 * Decide si un teléfono debe cerrar el día del dibujo.
 *
 * El día es compartido, pero cada teléfono lo evalúa con su fecha local. Si la
 * marca del otro teléfono es de un día posterior (porque allí ya pasó la
 * medianoche), este teléfono **no** debe reiniciar hacia atrás: eso volvía a
 * limpiar la sala y borraba trazos recién dibujados. Solo se inicia un día
 * nuevo cuando la fecha local supera a la de la marca.
 */
object DayBoundaryPolicy {

    /**
     * `true` si la marca es de un día anterior a [today] y toca avanzar.
     *
     * Una marca corrupta también fuerza el avance para repararla; una marca
     * futura se deja intacta hasta que la fecha local la alcance.
     */
    fun shouldStartNewDay(markerDay: String?, today: String): Boolean {
        if (markerDay == null) return false
        if (!isIsoDay(markerDay) || !isIsoDay(today)) return true
        return markerDay < today
    }

    /**
     * `true` si un dibujo con marca [markerDay] debe archivarse antes del
     * reinicio. Nunca se archiva un día igual o futuro: con husos distintos el
     * otro teléfono puede ir un día por delante y ese dibujo es el actual.
     */
    fun shouldArchivePastDay(markerDay: String?, today: String): Boolean {
        if (markerDay == null || !isIsoDay(markerDay) || !isIsoDay(today)) return false
        return markerDay < today
    }

    /**
     * `true` si un marcador anuncia un día que el de la sala aún no alcanzó.
     * Una versión vieja con otra hora local puede mandar esa marca antes de
     * tiempo; se ignora para no cortar el día global.
     */
    fun isMarkerAhead(markerDay: String?, today: String): Boolean {
        if (markerDay == null || !isIsoDay(markerDay) || !isIsoDay(today)) return false
        return markerDay > today
    }

    private fun isIsoDay(value: String): Boolean =
        runCatching { LocalDate.parse(value) }.isSuccess
}
