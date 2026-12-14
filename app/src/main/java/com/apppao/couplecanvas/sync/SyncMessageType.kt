package com.apppao.couplecanvas.sync

/**
 * Tipos de mensaje del canal Realtime.
 *
 * La clave (`key`) es el valor serializado en `SyncMessage.type` (String), que
 * se mantiene como String para no romper la compatibilidad de protocolo entre
 * dos teléfonos con versiones distintas durante el despliegue.
 */
enum class SyncMessageType(val key: String) {
    Stroke("stroke"),
    Undo("undo"),
    Clear("clear"),
    Viewport("viewport"),
    Profile("profile"),
    /** Tamaño de la página local, para reescalar trazos de pantallas distintas. */
    Canvas("canvas"),
    /** Saludo al conectar: el otro responde con perfil y página. */
    Hello("hello"),
    Ping("ping");

    companion object {
        fun fromKey(key: String?): SyncMessageType? = entries.firstOrNull { it.key == key }
    }
}
