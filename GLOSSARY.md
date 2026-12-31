# Reuniones

App personal para Android que graba reuniones presenciales, las transcribe y resume lo más importante.

## Language

**Reunión**:
Un encuentro presencial del que la app tiene el audio. El usuario la graba de principio a fin con el teléfono, o la carga desde un audio que ya estaba en el teléfono. Es la unidad principal de la app.
_Avoid_: Sesión, llamada, meeting

**Conversación**:
Uno o más días seguidos de un chat de WhatsApp, con sus mensajes de texto y sus audios, que el usuario elige para tener su Resumen. El resto del chat no queda en la app. Está en la misma lista que las Reuniones, pero no es una Reunión: no es un encuentro presencial y cada mensaje ya tiene su autor.
_Avoid_: Chat (es lo que está en WhatsApp), hilo, charla

**Grabación**:
El audio de una Reunión. Sale del micrófono del teléfono, o de un audio que el usuario carga. Una Grabación cargada no tiene Pedazos.
_Avoid_: Audio, archivo, nota de voz

**Pedazo**:
Una parte de pocos minutos de una Grabación, guardada aparte mientras se graba. Si la app se cierra de golpe, solo se pierde el Pedazo que se estaba grabando. Al procesar, los Pedazos se unen en una sola Grabación.
_Avoid_: Parte, fragmento, chunk, segmento (Segmento es una parte de la Transcripción)

**Transcripción**:
El texto de todo lo que se dijo en una Grabación o en un audio de una Conversación. La de una Grabación sale separada por Hablante en la nube, y sin Hablantes, como una sola voz, en el teléfono. La de un audio de una Conversación es siempre una sola voz: la de quien lo mandó.
_Avoid_: Texto, subtítulos, dictado

**Transcripción en el teléfono**:
La Transcripción hecha en el teléfono con un modelo que la app descarga una vez. No gasta Saldo, tarda más y sale sin Hablantes. El usuario la elige en la ventana «¿Transcribís la Reunión?» o, para los audios de una Conversación nueva, en la hoja «Compartir». La app nunca pasa sola de una forma a la otra.
_Avoid_: Local, offline, on-device

**Modelo**:
Los archivos (unos 672 MB) que la app baja una vez para hacer la Transcripción en el teléfono. Se bajan solo con wifi y siguen donde quedaron si se cortan. Si falta, la Reunión espera mientras se baja; si la descarga falla, la Reunión muestra el error con su causa. El usuario puede borrarlo desde Ajustes: las Reuniones que lo esperaban o lo usaban vuelven a Sin transcribir. La app nunca lo borra sola.
_Avoid_: Paquete, motor, IA local

**Transcripción en la nube**:
La Transcripción hecha con ElevenLabs. Gasta Saldo y sale con Hablantes.
_Avoid_: Cloud, online

**Sin transcribir**:
Una Reunión que tiene su Grabación, o una Conversación que tiene audios, pero el usuario todavía no pidió transcribirla. Una Reunión Sin transcribir no tiene Transcripción ni Resumen. Una Conversación Sin transcribir puede tener un Resumen hecho solo con los textos, si el usuario lo pide. La app nunca transcribe sin que el usuario lo pida.
_Avoid_: Pendiente (es una parte del Resumen), en espera, borrador

**Hablante**:
Una voz que la Transcripción distingue en una Reunión. Empieza como "Hablante 1" y el usuario puede ponerle un nombre. A veces la Transcripción separa a una misma persona en dos Hablantes: si el usuario les pone el mismo nombre, la app los muestra como una sola persona. Cada Hablante conserva siempre su número original.
_Avoid_: Participante, persona, orador

**Autor**:
Quien mandó un mensaje de una Conversación, sea un texto o un audio. Ya viene con el nombre que tiene en WhatsApp, y el usuario puede cambiárselo en esa Conversación. Si el usuario borra el nombre que puso, vuelve el de WhatsApp. Si les pone el mismo nombre a dos Autores, la app los muestra como una sola persona. No es un Hablante: un Hablante es una voz que hay que distinguir, y un Autor puede no haber mandado ningún audio.
_Avoid_: Hablante (es de una Reunión), contacto, remitente, participante

**Resumen**:
Los puntos más importantes de una Reunión, escritos a partir de su Transcripción, o de una Conversación, escritos a partir de sus mensajes de texto y de la Transcripción de sus audios.
_Avoid_: Minuta, acta, notas

**Costo**:
Lo que la app estima que se gastó en los servicios externos para procesar una Reunión o una Conversación, sumando todos los intentos. Un paso hecho en el teléfono no gasta en un servicio externo. Se muestra en uso (minutos de audio, tokens) y en dólares.
_Avoid_: Gasto, precio, consumo

**Saldo**:
Lo que le queda a una cuenta de un servicio externo para gastar. Cada servicio lo cuenta en su propia unidad (créditos o dólares).
_Avoid_: Créditos, cuota, uso, límite, fondos, presupuesto

### Partes del Resumen

**Tema**:
Un asunto del que se habló en la Reunión o en la Conversación.
_Avoid_: Tópico, punto

**Decisión**:
Algo que se acordó en la Reunión o en la Conversación.
_Avoid_: Acuerdo, conclusión

**Tarea**:
Algo que alguien tiene que hacer después de la Reunión o de la Conversación. Puede tener un responsable y una fecha, si se dijeron. Está abierta hasta que el usuario la marca como hecha.
_Avoid_: Acción, to-do, compromiso

**Pendiente**:
Una pregunta que quedó sin respuesta en la Reunión o en la Conversación.
_Avoid_: Duda, tema abierto

**Mención**:
El lugar donde se dijo una Tarea, una Decisión o un Pendiente. Cada una tiene como mucho una Mención. En una Reunión es un lugar de la Grabación: al tocarla, la Grabación suena desde ahí, y si se borró, se ve esa parte de la Transcripción. En una Conversación es un mensaje entero: al tocarla se ve ese mensaje, y si es un audio, suena desde el principio; si se borraron los audios, se ve su Transcripción.
_Avoid_: Momento, marca, timestamp, enlace
