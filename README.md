<img src="design/logo.svg" alt="Logo de Reuniones" width="96" height="96">

# Reuniones

App para Android que graba reuniones presenciales, las transcribe y resume lo más importante.

Tocás un botón y dejás el teléfono en la mesa. Al terminar, la app pasa el audio a texto y escribe un Resumen en español con cuatro partes: **Temas**, **Decisiones**, **Tareas** y **Pendientes**.

Es una app personal: no tiene cuentas ni servidor propio, y no está en Play Store. Se compila y se instala a mano.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="design/pizarra-viva-oscuro.png">
  <img src="design/pizarra-viva-claro.png" alt="Tres pantallas de Reuniones: la Lista, una Grabación en curso y el Resumen de una Reunión">
</picture>

Las pantallas son de la [pizarra viva](design/pizarra-viva.html), una maqueta interactiva con datos inventados. Para usarla, descargá el repo y abrí `design/pizarra-viva.html` en el navegador.

## Qué hace

- **Graba con la pantalla apagada.** Una notificación fija permite pausar y terminar. Si entra una llamada, la Grabación se pausa y después sigue sola.
- **Cuida el audio.** Guarda la Grabación en partes de 5 minutos. Si la app se cierra de golpe, solo se pierde la última parte.
- **Acepta audios que ya tenés.** Podés cargar un archivo de audio del teléfono en lugar de grabar.
- **Transcribe solo si se lo pedís.** Elegís hacerlo en la nube o en el teléfono.
- **Resume siempre con la misma forma.** Cada Tarea muestra su responsable y su fecha, si se dijeron.
- **Te lleva al momento justo.** Desde una Tarea, una Decisión o un Pendiente podés escuchar la parte de la Grabación donde se dijo.
- **Junta las Tareas abiertas** de todas las Reuniones, y las marcás como hechas.
- **Muestra lo que gastás.** Estima el costo de cada Reunión y avisa si queda poco saldo en ElevenLabs.
- **Comparte el Resumen** como texto con cualquier app.

## Dos formas de transcribir

| | En la nube | En el teléfono |
|---|---|---|
| Quién lo hace | ElevenLabs (Scribe v3) | Parakeet TDT 0.6B v3, con sherpa-onnx |
| Separa quién habla | Sí | No |
| Costo | Gasta saldo de ElevenLabs | Gratis |
| Internet | Hace falta | No hace falta |
| Antes de usarla | Cargar la clave de ElevenLabs | Descargar el modelo una vez (unos 672 MB, solo con wifi) |

La app nunca cambia sola de una forma a la otra.

El Resumen lo escribe siempre Claude (Anthropic). Por eso necesita internet y una clave de Anthropic, también cuando la transcripción se hace en el teléfono.

## Instalar

Necesitás:

- Un teléfono con Android 10 o más nuevo y procesador `arm64-v8a`.
- [Android Studio](https://developer.android.com/studio), que trae el SDK de Android y un Java compatible. Gradle necesita Java 17 a 24.

Los comandos son para macOS, con Android Studio en su carpeta habitual:

```sh
git clone https://github.com/josemqu/reuniones-app.git
cd reuniones-app
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew assembleDebug
```

La primera vez, el build también descarga la librería sherpa-onnx y comprueba su suma SHA-256.

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. Podés pasarlo al teléfono y abrirlo, o instalarlo por USB:

```sh
~/Library/Android/sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> [!WARNING]
> El APK se firma con `~/.android/debug.keystore`, la clave de debug de tu computadora. Si esa clave cambia, tenés que desinstalar la app para poner la versión nueva, y se pierden las Reuniones guardadas.

## Primer uso

1. Abrí **Ajustes** y pegá tu clave de [Anthropic](https://console.anthropic.com/), para el Resumen.
2. Para transcribir en la nube, pegá también tu clave de [ElevenLabs](https://elevenlabs.io/app/settings/api-keys). Si le das el permiso `user_read`, la app puede mostrar tu saldo.
3. Para transcribir en el teléfono, descargá el modelo desde **Ajustes**.

Podés grabar sin ninguna clave y cargarlas después.

## Privacidad

- Las Reuniones se guardan en el teléfono.
- Si transcribís en la nube, el audio va a ElevenLabs. Si transcribís en el teléfono, el audio no sale de ahí.
- Para hacer el Resumen, el texto de la Transcripción va a Anthropic en los dos casos.
- Las claves se guardan cifradas con Android Keystore. Cada una se envía solo a su servicio.

Antes de grabar, pedí permiso a las personas que están en la reunión.

## Desarrollo

La app está hecha en Kotlin con Jetpack Compose y Material 3. Usa Room para los datos, WorkManager para el trabajo en segundo plano y OkHttp para la red.

```sh
./gradlew test   # corre en la computadora, sin emulador
```

La lógica vive en `app/src/main/java/app/reuniones/reuniones/` y no depende de Android. El resto del código la conecta con el micrófono, la base de datos, los servicios y las pantallas.

| Archivo | Qué tiene |
|---|---|
| [`GLOSSARY.md`](GLOSSARY.md) | Qué significa cada término: Reunión, Hablante, Mención y los demás |
| [`docs/adr/`](docs/adr/) | Las decisiones de arquitectura y sus motivos |
| [`DESIGN.md`](DESIGN.md) | Colores, letras y reglas de diseño |
| [`design/pantallas.html`](design/pantallas.html) | El diseño de todas las pantallas |
| [`design/pizarra-viva.html`](design/pizarra-viva.html) | Una maqueta interactiva de las pantallas principales |
| [`AGENTS.md`](AGENTS.md) | Guía para agentes de código |
| [`script-prueba/`](script-prueba/) | Un script para probar la transcripción y el Resumen sin la app |

Las tareas están en los [issues de GitHub](https://github.com/josemqu/reuniones-app/issues).

## Créditos

- Letra [Roboto Flex](licencias/RobotoFlex-OFL.txt), con licencia SIL Open Font 1.1.
- Transcripción en el teléfono con [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx).

Hecho por [jm.quintana](https://jmquintana.vercel.app/es/).
