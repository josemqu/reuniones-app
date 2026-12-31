# Qué entrega WhatsApp al compartir mensajes y al exportar un chat (Android)

Ticket: #97 (mapa #96). Fecha de la investigación: 2026-12-30. Solo se leyeron páginas y código; no se descargó ni ejecutó nada de terceros. Los ejemplos de chats de este documento son inventados.

Cada dato está marcado así:

- **[Documentado]**: lo dice una fuente primaria (WhatsApp, Android, ElevenLabs, Meta), con su enlace.
- **[Secundaria]**: lo muestra el código o la documentación de un proyecto abierto. No es oficial y puede cambiar sin aviso.
- **[Comprobar en el teléfono]**: no encontré una fuente confiable. Hay que probarlo en el Samsung S23 Ultra antes de decidir.

## 1. Respuesta corta

1. **«Exportar chat» es el camino que sí está documentado.** Se hace desde el menú de tres puntos del chat → Más → Exportar chat, con la opción «Sin archivos» o «Incluir archivos». WhatsApp lo entrega por el menú «Compartir» de Android, así que cualquier app puede aparecer como destino. [Documentado] ([ayuda de WhatsApp, Android](https://faq.whatsapp.com/1180414079177245/?cms_platform=android&lang=en))
2. **Compartir mensajes sueltos (elegir varios y tocar «Compartir») no está documentado.** No encontré ninguna página oficial que diga que se pueden elegir varios audios, ni textos y audios juntos, ni qué datos llegan. Lo único documentado para mensajes elegidos es «Reenviar», que es dentro de WhatsApp. [Comprobar en el teléfono]
3. **El archivo de texto no tiene un formato publicado.** Los proyectos abiertos que lo leen coinciden en que cada mensaje empieza con fecha, hora y autor, y que las líneas sin ese comienzo son la continuación del mensaje anterior. El orden día/mes depende de la región del teléfono y hay que deducirlo de los datos. [Secundaria]
4. **Los audios de WhatsApp son Opus dentro de un contenedor Ogg, normalmente con extensión `.opus`.** Android los lee desde la versión 5 y ElevenLabs acepta los formatos OGG y OPUS. Por el código, la app ya los puede transcribir, pero ningún test ni documentación lo prueba con un audio real de WhatsApp. [Documentado + Comprobar en el teléfono]
5. **El Samsung hay que usarlo para cerrar cuatro dudas grandes:** si «Incluir archivos» entrega un ZIP o varios archivos, con qué tipo MIME, cuántos audios entran, y qué pasa con la privacidad del chat. Ver la lista en la sección 8.

## 2. «Compartir» mensajes seleccionados

| Pregunta | Qué se sabe |
|---|---|
| ¿Se pueden elegir varios audios? | **No encontré fuente.** La ayuda oficial de «Reenviar mensajes» no se pudo leer completa: la página solo carga el título y los encabezados «Android» y «iOS». [Comprobar en el teléfono] |
| ¿Textos y audios juntos? | **No encontré fuente.** [Comprobar en el teléfono] |
| ¿Llegan fecha y autor? | **No encontré fuente.** [Comprobar en el teléfono] |
| ¿Con qué intent llega? | Android define `ACTION_SEND` para un dato y `ACTION_SEND_MULTIPLE` para varios, con los archivos como lista de `content:` URI en `EXTRA_STREAM` y el texto en `EXTRA_TEXT`. Qué usa WhatsApp en este caso, no está documentado. [Documentado para Android, Comprobar en el teléfono para WhatsApp] ([Intent](https://developer.android.com/reference/android/content/Intent), [recibir datos](https://developer.android.com/training/sharing/receive)) |

Una búsqueda general en la web devolvió guías de terceros que mencionan un botón «Compartir» arriba a la derecha al elegir un mensaje, pero no encontré una fuente que lo confirme, y otras guías solo hablan de reenviar. No lo tomo como dato.

**Consecuencia para el diseño:** no se puede depender de este camino hasta probarlo. Lo documentado es la exportación del chat.

## 3. «Exportar chat»

### Qué dice WhatsApp (documentado)

Fuente: [How to export your chat history, versión Android](https://faq.whatsapp.com/1180414079177245/?cms_platform=android&lang=en).

- Pasos: abrir el chat individual o de grupo → menú de tres puntos → Más → Exportar chat → elegir «Sin archivos» o «Incluir archivos» → elegir cómo compartir (por ejemplo Quick Share, Gmail u otra app).
- Con «Incluir archivos», la página dice que «los archivos más recientes» se agregan como adjuntos para enviarlos desde el menú de compartir. No dice cuántos.
- Llama al resultado «un archivo de texto» (no una copia de seguridad) y dice que no se puede volver a importar. **No menciona ZIP**, ni la extensión, ni el tipo MIME, ni un límite de mensajes o de tamaño, ni elegir fechas.
- Otra versión de la misma ayuda (sin plataforma marcada, la que parece ser la de computadora) habla de «Todos los mensajes» o «Intervalo de fechas personalizado», dice que el historial se exporta como ZIP sin archivos, y que no se exportan los mensajes temporales ni los de visualización única. No sé si eso aplica al teléfono. ([misma URL sin parámetros](https://faq.whatsapp.com/1180414079177245))

### Qué llega a la app: ¿un ZIP o varios archivos?

- La ayuda oficial habla de «adjuntos» en plural enviados desde el menú de compartir, lo que apunta a **un texto más varios archivos**, no a un ZIP. [Documentado, pero ambiguo]
- Los proyectos y guías de terceros se contradicen: un repositorio que documenta los formatos dice que en Android sale un `.txt` sin archivos y un `.zip` con ellos ([Amberword/whatsapp-export-format](https://github.com/Amberword/whatsapp-export-format)); una guía dice que en Android siempre sale un `.txt` y el ZIP es solo de iPhone; otra dice `.zip` con archivos. [Secundaria, contradictoria]
- El código de Telegram para Android, que sí importa chats de WhatsApp, acepta las dos cosas: tiene filtros para `SEND` y `SEND_MULTIPLE` con `*/*`, para el caso de un ZIP lee la primera entrada `.txt` (toma el nombre después de la última `/`) y reconoce un archivo exportado por una lista de patrones que baja de su servidor. Es decir, **no sabe de antemano cuál de los dos formatos llega**. [Secundaria] ([AndroidManifest.xml](https://github.com/DrKLO/Telegram/blob/master/TMessagesProj/src/main/AndroidManifest.xml), [LaunchActivity.java](https://github.com/DrKLO/Telegram/blob/master/TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java), funciones `readImport` y el manejo de `exportUri`)
- Intent y tipo MIME exactos: no están documentados. [Comprobar en el teléfono]

### ¿Puede recibirlo cualquier app?

Para Android, una app aparece en el menú «Compartir» si declara un `<intent-filter>` para `ACTION_SEND` o `ACTION_SEND_MULTIPLE` con el tipo MIME que corresponde. [Documentado] ([recibir datos de otras apps](https://developer.android.com/training/sharing/receive)) La propia guía avisa que recibir `*/*` solo conviene si la app sabe manejar cualquier cosa. Si WhatsApp filtra destinos para el export, no está documentado. [Comprobar en el teléfono]

Hoy la app **no** aparece en ese menú: su `AndroidManifest.xml` solo declara la acción `MAIN`.

### Qué bloquea la exportación

- **Chat restringido** (antes «Privacidad avanzada del chat»): quien está en el chat no puede exportarlo, no puede guardar automáticamente los archivos en la galería, no puede usar Meta AI en ese chat ni usar dispositivos vinculados. En grupos lo activa un administrador; en chats individuales, cualquiera de los dos. Se activa chat por chat. [Documentado] ([Acerca del chat restringido](https://faq.whatsapp.com/715385484388016/?cms_platform=android&lang=en), [anuncio de WhatsApp](https://blog.whatsapp.com/introducing-advanced-chat-privacy))
- Los chats que ya tenían «Privacidad avanzada» no pasan solos a «Chat restringido». [Documentado, mismo enlace]
- Si el chat restringido también bloquea el menú «Compartir» de mensajes sueltos, no lo encontré. [Comprobar en el teléfono]
- Mensajes temporales y de visualización única no se exportan. [Documentado, en la versión sin plataforma de la ayuda]

### Límites de cantidad y tamaño

- La ayuda oficial de Android **no da ningún número**. [Documentado: no hay límite publicado]
- Varias guías de terceros repiten «unos 40.000 mensajes sin archivos y 10.000 con archivos», pero un buscador también devolvió fuentes que dicen que esos números eran de textos de ayuda viejos y que hoy ya no figuran. No lo uso como dato. [Secundaria, dudosa]
- Cuántos archivos entran en «Incluir archivos» y cuánto pesa lo que se puede compartir: [Comprobar en el teléfono]

## 4. El archivo de texto

La fuente principal es el código abierto de dos lectores de chats. WhatsApp no publica una especificación (lo dice el repositorio Amberword) y los textos cambian según la versión y el idioma.

Fuentes: [Amberword/whatsapp-export-format](https://github.com/Amberword/whatsapp-export-format), [Pustur/whatsapp-chat-parser](https://github.com/Pustur/whatsapp-chat-parser) (archivos `src/parser.ts`, `src/date.ts`, `src/time.ts`) y [lucasrodes/whatstk](https://github.com/lucasrodes/whatstk) (archivo `whatstk/whatsapp/parser.py`). Todo lo de esta sección es **[Secundaria]**.

| Tema | Qué muestran |
|---|---|
| Formato de cada mensaje en Android | Fecha, hora y un guion antes del autor, sin segundos. Ejemplo inventado en español: `14/3/26, 9:41 a. m. - Ana: ¿lo vemos mañana?`. En iPhone va entre corchetes y con segundos. |
| Orden de día y mes | Lo decide la región del teléfono y **no se marca en el archivo**. Pustur lo deduce: si algún primer número pasa de 12 es el día; si no, mira cuál número baja dentro del mismo año; si nada sirve, supone día primero. |
| Año y separadores | Año de dos o cuatro dígitos; separadores `/`, `.` o `-`. |
| Hora | De 12 o de 24 horas. En 12 horas aparece «a. m.»/«p. m.» u otros marcadores según el idioma. |
| Caracteres invisibles | Hay marcas invisibles (U+200E y U+200F) antes de líneas del sistema y de adjuntos, sobre todo en iPhone. Pustur las salta con el comienzo de línea; whatstk las borra antes de leer. Si en el S23 aparece un espacio angosto (U+202F) antes de «a. m.», **no encontré fuente**: [Comprobar en el teléfono]. |
| Autor | El texto entre la hora y los dos puntos. Un autor puede ser un nombre guardado en los contactos o el número, según quien exporta (no encontré fuente que lo confirme: [Comprobar en el teléfono]). |
| Mensajes de varias líneas | Una línea que no empieza con fecha y hora se pega al mensaje anterior. Aviso del propio código de whatstk: un participante puede escribir una línea con forma de encabezado y se leerá como un mensaje distinto, porque el archivo no marca las continuaciones. |
| Mensajes del sistema | Tienen fecha y hora, pero no tienen «Autor:». El primero suele ser el aviso del cifrado de extremo a extremo (en Android, sin autor). Otras líneas: cambios del código de seguridad, mensajes temporales, llamadas, ubicaciones. Pustur los marca con autor vacío. Mi lectura del código: un mensaje del sistema que contenga «: » podría confundirse con un mensaje con autor; no lo vi probado. |
| Archivos sin incluir | Cada archivo se reemplaza por un texto como `<Multimedia omitido>` (español). A veces el texto dice el tipo, como «audio omitido» en inglés. |
| Archivos incluidos | En Android la línea es `nombre-del-archivo (archivo adjunto)` y la nota se traduce a cada idioma. Los audios de voz son normalmente `.opus`. Pustur reconoce el patrón «palabra-con-guiones, punto, extensión, espacio, paréntesis». |
| Mensajes borrados y editados | Aparecen con textos traducidos según el idioma de WhatsApp (Amberword da ejemplos en inglés, alemán y portugués). El texto exacto en español **no lo leí**: [Comprobar en el teléfono]. |

### Cómo se une cada audio con su mensaje

- Si el chat se exporta **con archivos**, la línea del mensaje trae el nombre del archivo, y ese mismo nombre es el del archivo adjunto. Con eso se unen. [Secundaria] (Amberword: «una entrada por adjunto»; Pustur: lee el nombre del archivo del texto del mensaje.)
- Si se exporta **sin archivos**, solo queda un marcador sin nombre, y no hay forma de saber qué archivo es cuál por el texto. [Secundaria]
- Nombre típico de un audio de voz: `PTT-AAAAMMDD-WA0001.opus` (PTT por «push to talk», la fecha y un contador). Solo lo encontré en guías de terceros, no en código ni en documentación oficial. [Secundaria, débil] Si el nombre lleva la fecha, sirve como respaldo cuando falte otro dato, pero no trae hora.
- Una limitación importante: si pasa lo que dice la ayuda («solo los archivos más recientes»), un chat largo tendrá más líneas de audio que archivos adjuntos. La app tendría que mostrar «audio que no llegó» en vez de fallar. [Comprobar en el teléfono]

## 5. Formato de los audios

- Android decodifica Opus desde la versión 5.0, y lo lee desde contenedores Ogg, MP4 y Matroska. La tabla oficial lista el contenedor Ogg con extensión `.ogg`. [Documentado] ([formatos de medios compatibles](https://developer.android.com/media/platform/supported-formats))
- El código de Android (AOSP) del lector Ogg reconoce el archivo por sus primeros cuatro bytes (`OggS`), **no por el nombre**, y declara las extensiones `oga`, `ogg` y `opus`; la cabecera `OpusHead` se comprueba después. Con eso, un `.opus` de WhatsApp, que es Ogg con Opus, debería abrirse. [Secundaria: código fuente de AOSP] ([OggExtractor.cpp](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/module/extractors/ogg/OggExtractor.cpp))
- Meta, para su API de empresas, dice que un mensaje de voz debe ser un archivo `.ogg` con códec OPUS, de un solo canal, y que otros formatos o códecs fallan. Es la documentación de la API de negocios, no de la app, pero muestra qué considera WhatsApp un mensaje de voz. [Documentado, con ese alcance] ([Audio messages](https://developers.facebook.com/documentation/business-messaging/whatsapp/messages/audio-messages))
- Extensión y MIME exactos de un audio de voz que sale del teléfono (`.opus` o `.ogg`; `audio/ogg` o `audio/ogg; codecs=opus`): hay guías que dicen `.opus`, pero no es oficial. El código de Telegram trata `audio/ogg` con `codecs=opus` como nota de voz, lo que sugiere que ese tipo puede aparecer. [Secundaria] [Comprobar en el teléfono]
- Otros audios de WhatsApp (los que se mandan como archivo, no como nota de voz) pueden tener otro formato (por ejemplo `.m4a` o `.mp3`). **No encontré fuente.** [Comprobar en el teléfono]

### ElevenLabs

- La página de Voz a texto lista como audio compatible: AAC, AIFF, OGG, MP3, OPUS, WAV, FLAC, M4A, WebM. Tamaño máximo 5 GB, duración máxima 15 horas en modo estándar. El español está en la lista de idiomas. [Documentado] ([Speech to Text](https://elevenlabs.io/docs/overview/capabilities/speech-to-text))
- En la referencia de la API: `file` acepta «todos los formatos principales de audio y video», mínimo 100 ms, y 5 GB por archivo (2 GB con URL). [Documentado] ([Convert](https://elevenlabs.io/docs/api-reference/speech-to-text/convert))
- Nota: el comentario de `Reuniones.LIMITE_AUDIO_BYTES` en el código dice 3 GB. La documentación actual dice 5 GB. No afecta a WhatsApp (los audios pesan poco), pero el comentario quedó viejo.

## 6. ¿Ya son compatibles los audios de WhatsApp con la app?

Resumen de lo que leí en el código. Nada de esto se ejecutó: son lecturas.

| Pieza | Qué hace | ¿Sirve para un `.opus` de WhatsApp? |
|---|---|---|
| `AudioDeUri.kt` | Lee nombre, tamaño y fecha de modificación de un URI, y lo abre. La fecha usa la columna `COLUMN_LAST_MODIFIED` de `DocumentsContract`. | El nombre y el tamaño se piden con `OpenableColumns`, que Android documenta como las dos columnas de un `FileProvider` ([guía](https://developer.android.com/training/secure-file-sharing/retrieve-info)). La fecha **probablemente no venga** en un URI recibido por compartir (no encontré fuente), y la app usaría la hora actual como inicio. Para una Conversación la fecha real de un audio tiene que salir del texto del chat. [Comprobar en el teléfono] |
| `GrabadorMediaRecorder.cargar` | Copia el audio a la carpeta de la Reunión y conserva la extensión del nombre (hasta 5 letras). | Sí: `.opus` tiene 4. Después lee la duración con `MediaMetadataRetriever`; si devuelve nada, **lanza un error** («No se pudo leer la duración del audio»). Que lea la duración de un `.opus`: [Comprobar en el teléfono]. |
| `TranscriptorElevenLabs.kt` | Sube el archivo y le pone tipo MIME según la extensión: `opus` → `audio/opus`, `ogg` → `audio/ogg`. | Sí en teoría: ElevenLabs lista OGG y OPUS. Falta una prueba real. [Documentado + Comprobar] |
| `DecodificadorDeAudio.kt` | Con `MediaExtractor` y `MediaCodec` pasa cualquier audio a PCM de 16 kHz, mono. Toma la frecuencia y los canales de lo que informa el decodificador. | Sí en teoría: Android decodifica Opus (sección 5). `Remuestreador` baja de la frecuencia del decodificador a 16 kHz, sea cual sea. Nota: este decodificador toma la pista que empieza con `audio/`. [Documentado + Comprobar] |
| Selector de audio | `OpenDocument` con `audio/*`. | Un `.opus` aparece si su tipo es `audio/*`. Si fuera `application/octet-stream`, no. |

En los tests del repositorio hay un audio inválido con extensión `.ogg` (`CargarTest`), pero **ninguno con un audio Opus real**.

**Conclusión:** por documentación y por código, debería funcionar sin cambios para transcribir en la nube y en el teléfono, pero sigue sin probarse con un audio real de WhatsApp. El riesgo concreto está en dos puntos: la lectura de la duración y la fecha.

## 7. Lo que esto cambia en la spec

Son consecuencias para el mapa, no decisiones:

- Recibir **ambas** formas de entrega (un ZIP y un texto con varios archivos), por `ACTION_SEND` y por `ACTION_SEND_MULTIPLE`, hasta saber cuál usa el S23.
- No contar con que el chat traiga un rango de fechas elegido ni con límites conocidos de cantidad: el diseño del mapa («el usuario elige qué fechas usar dentro de la app») es coherente con lo que se pudo confirmar.
- El orden día/mes se deduce de los datos; hace falta un caso para cuando no se pueda deducir.
- Los audios que falten en un chat exportado con «Incluir archivos» no deben impedir crear la Conversación.

## 8. Lista para comprobar en el Samsung S23 Ultra

Con un chat de prueba **inventado**, en español, sin datos de personas reales:

1. Al elegir varios mensajes y tocar «Compartir» (si existe): ¿qué botones aparecen? ¿Se pueden elegir varios audios? ¿Textos y audios juntos? ¿Qué intent y MIME llegan (`ACTION_SEND` o `ACTION_SEND_MULTIPLE`)? ¿Llegan fecha y autor?
2. «Exportar chat» → «Sin archivos»: ¿un solo `.txt`? Nombre, MIME e intent.
3. «Exportar chat» → «Incluir archivos»: ¿un ZIP o varios archivos? MIME de cada uno, nombre del texto, cuántos archivos entran (probar con más de 20 audios) y cuáles (los más recientes).
4. ¿Algún paso deja elegir un rango de fechas?
5. En el texto: orden día/mes con la región del teléfono en español; ¿hay un espacio especial antes de «a. m.»? ¿Marcas invisibles? ¿Con qué texto se marca un adjunto, un archivo omitido, un mensaje borrado, el aviso de cifrado y un mensaje del sistema de grupo?
6. Un mensaje de varias líneas y un mensaje cuyo texto tenga algo con forma de fecha y hora.
7. Nombre, extensión y MIME de una nota de voz y de un audio mandado como archivo. ¿Lleva fecha el nombre?
8. Si `AudioDeUri` obtiene nombre, tamaño y fecha de esos URI.
9. Cargar una nota de voz con el botón actual: ¿se lee la duración, se transcribe en la nube, se transcribe en el teléfono?
10. Un chat con «Chat restringido» activado: ¿desaparece «Exportar chat»? ¿Y el «Compartir» de mensajes?
11. ¿Cuánto tarda y cuánto pesa exportar un chat grande?
12. Cuánto dura el permiso de lectura de un URI recibido (si la app tiene que copiar todo al instante o puede leer más tarde). No lo busqué en la documentación.

## 9. Fuentes

Documentación oficial:

- WhatsApp, exportar el historial de un chat (Android): <https://faq.whatsapp.com/1180414079177245/?cms_platform=android&lang=en> y versión sin plataforma <https://faq.whatsapp.com/1180414079177245>
- WhatsApp, chat restringido: <https://faq.whatsapp.com/715385484388016/?cms_platform=android&lang=en>
- WhatsApp, anuncio de la privacidad avanzada del chat: <https://blog.whatsapp.com/introducing-advanced-chat-privacy>
- Android, recibir datos de otras apps: <https://developer.android.com/training/sharing/receive>
- Android, `Intent` (`ACTION_SEND_MULTIPLE`): <https://developer.android.com/reference/android/content/Intent>
- Android, nombre y tamaño de un archivo compartido: <https://developer.android.com/training/secure-file-sharing/retrieve-info>
- Android, formatos de medios compatibles: <https://developer.android.com/media/platform/supported-formats>
- ElevenLabs, voz a texto: <https://elevenlabs.io/docs/overview/capabilities/speech-to-text> y <https://elevenlabs.io/docs/api-reference/speech-to-text/convert>
- Meta, mensajes de audio de la API de WhatsApp Business: <https://developers.facebook.com/documentation/business-messaging/whatsapp/messages/audio-messages>

Fuentes secundarias (código y documentación de proyectos abiertos):

- <https://github.com/Amberword/whatsapp-export-format>
- <https://github.com/Pustur/whatsapp-chat-parser>
- <https://github.com/lucasrodes/whatstk>
- <https://github.com/DrKLO/Telegram>
- Código de Android: <https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/module/extractors/ogg/OggExtractor.cpp>
- Guías de terceros sobre exportar chats y nombres de audios (no se citan como dato; solo explican qué quedó sin confirmar).

Código del repositorio que se leyó: `app/src/main/java/app/reuniones/transcripcion/TranscriptorElevenLabs.kt`, `transcripcion/DecodificadorDeAudio.kt`, `transcripcion/Remuestreador.kt`, `grabacion/AudioDeUri.kt`, `grabacion/GrabadorMediaRecorder.kt`, `reuniones/Reuniones.kt` y `AndroidManifest.xml`.
