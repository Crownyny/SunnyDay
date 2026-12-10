package com.apppao.couplecanvas.worker

/**
 * Decide si el trabajo periódico debe consultar la nube del historial.
 *
 * Bug que previene: el worker corre cada 15 min y llamaba **siempre** a
 * `pao_get_history_days` (≈96 RPC al día por teléfono) aunque ya se hubiera
 * sincronizado ese día. El historial es por día: basta una consulta diaria.
 */
internal object HistorySyncPolicy {

    fun shouldSyncToday(lastSyncedDay: String?, today: String): Boolean =
        lastSyncedDay != today
}
