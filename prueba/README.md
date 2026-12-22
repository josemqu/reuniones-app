# Prueba Local

App descartable para el ticket "Probar la Transcripción local en el S23 Ultra". Transcribe un audio en el teléfono con sherpa-onnx y Parakeet TDT 0.6B v3, y mide tiempo, batería, calor y memoria. No es parte de Reuniones y esta rama nunca se mergea.

## Armar

La librería no está en el repo. Bajala una vez:

```sh
curl -L -o prueba/libs/sherpa-onnx-2.0.4.aar https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :prueba:assembleDebug   # APK en prueba/build/outputs/apk/debug/prueba-debug.apk
```

## Usar

1. "Descargar modelos" (unos 710 MB, con wifi).
2. "Elegir audio".
3. "Empezar prueba". Se puede apagar la pantalla.
4. "Compartir medidas" manda el registro con los números. "Compartir Transcripción" manda el texto.
