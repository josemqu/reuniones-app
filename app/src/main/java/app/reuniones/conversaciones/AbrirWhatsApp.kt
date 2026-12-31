package app.reuniones.conversaciones

/** Los paquetes de WhatsApp que la app sabe abrir, en orden de preferencia. Van también en `<queries>` del manifiesto. */
val APPS_DE_WHATSAPP = listOf("com.whatsapp", "com.whatsapp.w4b")

/** El paquete de WhatsApp que está instalado, o null si no hay ninguno. [instalada] responde por un paquete. */
fun appDeWhatsAppInstalada(instalada: (String) -> Boolean): String? = APPS_DE_WHATSAPP.firstOrNull(instalada)
