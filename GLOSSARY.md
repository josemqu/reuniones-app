# Reuniones

App personal para Android que graba reuniones presenciales, las transcribe y resume lo más importante.

## Language

**Reunión**:
Un encuentro presencial del que la app tiene el audio. El usuario la graba de principio a fin con el teléfono, o la carga desde un audio que ya estaba en el teléfono. Es la unidad principal de la app.
_Avoid_: Sesión, llamada, meeting

**Grabación**:
El audio de una Reunión. Sale del micrófono del teléfono, o de un audio que el usuario carga. Una Grabación cargada no tiene Pedazos.
_Avoid_: Audio, archivo, nota de voz

**Pedazo**:
Una parte de pocos minutos de una Grabación, guardada aparte mientras se graba. Si la app se cierra de golpe, solo se pierde el Pedazo que se estaba grabando. Al procesar, los Pedazos se unen en una sola Grabación.
_Avoid_: Parte, fragmento, chunk, segmento (Segmento es una parte de la Transcripción)

**Transcripción**:
El texto de todo lo que se dijo en una Grabación. En la nube sale separado por Hablante; en el teléfono sale sin Hablantes, como una sola voz.
_Avoid_: Texto, subtítulos, dictado

**Transcripción en el teléfono**:
La Transcripción hecha en el teléfono con un modelo que la app descarga una vez. No gasta Saldo, tarda más y sale sin Hablantes. El usuario la elige en la ventana «¿Transcribís la Reunión?». La app nunca pasa sola de una forma a la otra.
_Avoid_: Local, offline, on-device

**Modelo**:
Los archivos (unos 672 MB) que la app baja una vez para hacer la Transcripción en el teléfono. Se bajan solo con wifi y siguen donde quedaron si se cortan. Si falta, la Reunión espera mientras se baja; si la descarga falla, la Reunión muestra el error con su causa. El usuario puede borrarlo desde Ajustes: las Reuniones que lo esperaban o lo usaban vuelven a Sin transcribir. La app nunca lo borra sola.
_Avoid_: Paquete, motor, IA local

**Transcripción en la nube**:
La Transcripción hecha con ElevenLabs. Gasta Saldo y sale con Hablantes.
_Avoid_: Cloud, online

**Sin transcribir**:
Una Reunión que tiene su Grabación pero el usuario todavía no pidió transcribirla. No tiene Transcripción ni Resumen. La app nunca transcribe sin que el usuario lo pida.
_Avoid_: Pendiente (es una parte del Resumen), en espera, borrador

**Hablante**:
Una voz que la Transcripción distingue en una Reunión. Empieza como "Hablante 1" y el usuario puede ponerle un nombre. A veces la Transcripción separa a una misma persona en dos Hablantes: si el usuario les pone el mismo nombre, la app los muestra como una sola persona. Cada Hablante conserva siempre su número original.
_Avoid_: Participante, persona, orador

**Resumen**:
Los puntos más importantes de una Reunión, escritos a partir de su Transcripción.
_Avoid_: Minuta, acta, notas

**Costo**:
Lo que la app estima que se gastó en los servicios externos para procesar una Reunión, sumando todos los intentos. Un paso hecho en el teléfono no gasta en un servicio externo. Se muestra en uso (minutos de audio, tokens) y en dólares.
_Avoid_: Gasto, precio, consumo

**Saldo**:
Lo que le queda a una cuenta de un servicio externo para gastar. Cada servicio lo cuenta en su propia unidad (créditos o dólares).
_Avoid_: Créditos, cuota, uso, límite, fondos, presupuesto

### Partes del Resumen

**Tema**:
Un asunto del que se habló en la Reunión.
_Avoid_: Tópico, punto

**Decisión**:
Algo que se acordó en la Reunión.
_Avoid_: Acuerdo, conclusión

**Tarea**:
Algo que alguien tiene que hacer después de la Reunión. Puede tener un responsable y una fecha, si se dijeron. Está abierta hasta que el usuario la marca como hecha.
_Avoid_: Acción, to-do, compromiso

**Pendiente**:
Una pregunta que quedó sin respuesta en la Reunión.
_Avoid_: Duda, tema abierto

**Mención**:
El lugar de la Grabación donde se dijo una Tarea, una Decisión o un Pendiente. Cada una tiene como mucho una Mención. Al tocarla, la Grabación suena desde ahí. Si la Grabación se borró, se ve esa parte de la Transcripción.
_Avoid_: Momento, marca, timestamp, enlace
