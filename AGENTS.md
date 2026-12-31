# AGENTS.md — reuniones-app

App para Android que graba reuniones, las transcribe y resume los puntos más importantes.

## Estado

App completa de la spec #1. Graba una Reunión con un servicio en primer plano (pantalla apagada, pausa sola durante las llamadas), en Pedazos de 5 minutos para no perder audio si la app se cierra de golpe. Al terminar (o al cargar un audio), la app pregunta si transcribir: nunca transcribe sin permiso, y si no, la Reunión queda Sin transcribir. Cuando el usuario lo pide, elige la forma: Transcripción en la nube (ElevenLabs, con Hablantes) o Transcripción en el teléfono (sherpa-onnx con el Modelo Parakeet, gratis, sin Hablantes y sin internet). El Modelo se descarga aparte, solo con wifi, y se borra desde Ajustes. WorkManager une los Pedazos, transcribe y resume con Claude; sin internet espera y reintenta solo. La app nunca cambia sola de una forma a la otra. El usuario puede ponerle nombre a los Hablantes, cambiar el título, compartir como texto el Resumen o la Transcripción (el ícono comparte la pestaña abierta; «Copiar transcripción» está en el menú) y borrar la Grabación o la Reunión. Las claves de ElevenLabs y Anthropic se cargan en Ajustes y se guardan cifradas. Ajustes es una lista de dos pasos: con qué transcribir (alcanza con la clave de ElevenLabs o el Modelo) y la clave de Anthropic; la regla está en `Configuracion.kt` y la comparte «Antes de grabar».

También recibe un chat exportado desde WhatsApp (menú «Compartir», un ZIP) y crea una Conversación con los días que elige el usuario (viene marcado el último): aparece en la misma Lista y se leen sus mensajes. Esa lógica está en el módulo Conversaciones (`app.reuniones.conversaciones`), al lado del módulo Reuniones y sin Android. Los audios quedan en `filesDir/conversaciones/<carpeta>/`; el ZIP pasa por `filesDir/chat-recibido/` y se borra al crear o cancelar. La hoja pregunta una sola vez si transcribir los audios (en el teléfono, en la nube o «Ahora no»). `ProcesadorDeConversaciones` los transcribe de a uno, en el orden del chat, y después pide el Resumen: cada Transcripción se guarda junto con su Costo, así un corte sigue por el audio que faltaba. Un audio que falla no frena a los demás y se puede reintentar solo; si falla el servicio (la clave, el Saldo), frena y muestra el error. Con «Ahora no» se puede pedir después «Transcribir los audios» o «Resumir solo los textos». Desde la Conversación se pueden compartir como texto el Resumen o los mensajes, según la pestaña abierta («Copiar mensajes» está en el menú), nombrar a los Autores, rehacer el Resumen, pasar a la nube y borrar solo los audios.

La base se abre al arrancar, antes de mostrar nada, y se copia antes de actualizarla (ADR 0003). Lo que tiene que correr una vez con la base lista va en `ReunionesApp.onCreate`, dentro de `cuandoEsteLista`.

Toda la lógica de las Reuniones está en el módulo Reuniones (`app.reuniones.reuniones`), probado por su interfaz pública con dobles falsos. Los adaptadores de Android (Room, MediaRecorder, WorkManager, HTTP, sherpa-onnx y la descarga del Modelo) son delgados. El diseño de todas las pantallas está en `design/pantallas.html`; los tokens, en `DESIGN.md`.

## Stack

- Kotlin nativo con Jetpack Compose y Material 3. Un solo módulo `app`.
- Android 10 (API 29) o más nuevo. `compileSdk` y `targetSdk` 36.
- Gradle 8.14.3 (wrapper), AGP 8.13, Kotlin 2.2. Versiones en `gradle/libs.versions.toml`.
- Paquete: `app.reuniones`. Núcleo sin Android en `app.reuniones.reuniones`. UI en `app.reuniones.ui`.

## Comandos

Gradle necesita Java 17 a 24. El Java del sistema es 25, así que usá el de Android Studio:

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew assembleDebug   # APK en app/build/outputs/apk/debug/app-debug.apk
./gradlew test            # tests del módulo Reuniones (JVM, sin emulador)
~/Library/Android/sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Para instalar en el teléfono: mandar `app-debug.apk` por Blip y abrirlo. Emulador disponible: `Medium_Phone_API_36.1`.

## Cosas que un agente suele pasar por alto

- Las tareas viven en GitHub Issues de `josemqu/reuniones-app`, no en archivos locales.
- El APK de debug se firma con `~/.android/debug.keystore` de la Mac. Si cambia esa clave, la versión nueva no se instala encima y hay que desinstalar (se pierden las Reuniones).
- `MainActivity` es `singleTask` para que un chat compartido llegue a la app ya abierta (`onNewIntent`) y no a una segunda copia dentro de WhatsApp. No la cambies a `singleTop`.
- Una Reunión y una Conversación pueden tener el mismo id: las claves de la Lista, la navegación, los trabajos y las notificaciones van separados.
- Los nombres de adentro del ZIP de un chat vienen de afuera: se comparan, nunca se usan para elegir dónde escribir (`ArchivosDeChatsEnDisco`).
- Antes de tocar la UI, leé `DESIGN.md`: colores por parte del Resumen (`Pizarra.colores`), sin sombras, sin Dynamic Color, áreas táctiles de 48 dp.
- La letra Roboto Flex está en `app/src/main/assets/fonts/` y se arma con `Typeface.Builder` en `ui/theme/Type.kt`. Desde `res/font` Android ignoraba el eje de ancho (`wdth`), y los títulos salían anchos.
- La base se abre solo por `PreparacionDeLaBase`, al arrancar: antes de actualizar hace una copia (`reuniones.db.copia`) y, si la versión nueva no abre, la vuelve a poner. Todo lo que pueda correr sin la pantalla (trabajos de WorkManager, servicios) espera `ReunionesApp.prepararBase()` antes de usar el núcleo.
- Las actualizaciones de la base se prueban en `./gradlew test` con Robolectric (`ActualizacionDeLaBaseTest`). La primera vez baja de Maven un Android de prueba, así que necesita internet. Al sumar una versión, subí `BaseDeDatos.VERSION`: la prueba desde la 12 pasa sola por la migración nueva.
- `local.properties` (ruta del SDK) no se commitea; Android Studio o `echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties` lo crean.
- La librería de sherpa-onnx (Transcripción en el teléfono) no está en el repo: va en `app/libs/sherpa-onnx-2.0.4.aar` (ignorada por git). Si falta, `assembleDebug` la baja de la release oficial de `k2-fsa/sherpa-onnx` y comprueba su SHA-256. Solo se empaqueta `arm64-v8a`.
- Las decisiones de arquitectura van en `docs/adr/` y los términos del dominio en `GLOSSARY.md` (se crean cuando hacen falta).

## Agent skills

### Issue tracker

Las tareas viven en GitHub Issues de `josemqu/reuniones-app` (CLI `gh`). See `docs/agents/issue-tracker.md`.

### Triage labels

Etiquetas por defecto: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: un `GLOSSARY.md` y `docs/adr/` en la raíz. See `docs/agents/domain.md`.
