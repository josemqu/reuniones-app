# Transcripción local en Android (Samsung S23 Ultra): motores y modelos con español

Fecha de la investigación: 2026-12-21. Solo se leyó documentación; no se instaló ni descargó nada. Cada dato lleva su fuente [n] (lista al final). Lo que no se pudo confirmar está marcado como **NO CONFIRMADO**.

## 1. Respuesta corta

- **Mejor candidato por calidad y velocidad: Parakeet TDT 0.6B v3 (NVIDIA) con sherpa-onnx, cuantizado int8, en CPU.** Español en la lista oficial de 25 idiomas [3]. WER FLEURS español 3,45 % según NVIDIA [3] y 4,55 % en la prueba propia del empaquetado sherpa-onnx [8]. Da timestamps por token [9]. Licencia del modelo CC-BY-4.0 [3]; código Apache-2.0 [5].
- **Velocidad:** no hay medición publicada en un S23 Ultra. El dato más cercano es un Snapdragon 8+ Gen 1 (Xiaomi Pad 6 Max): RTF 0,12 con el int8 de sherpa-onnx, 1,3 GB de memoria pico, en un audio de alemán de 119 s [10]. Con RTF 0,12, 1 h de audio tardaría unos 7 min (cuenta mía, no medida). Es una estimación; hay que medir en el teléfono.
- **Diarización local existe y es independiente del ASR:** sherpa-onnx trae diarización con pyannote segmentation-3.0 (ONNX) más modelos de embeddings (3D-Speaker/NeMo) [6]. Ningún modelo de ASR del informe separa Hablantes por sí solo (salvo tinydiarize en whisper.cpp, y solo para inglés [12]).
- **Alternativa de calidad/robustez: Whisper large-v3-turbo** (whisper.cpp q5_0 de 547 MiB [13], o sherpa-onnx). No hay RTF publicado en S23 para CPU. Un dato en un Galaxy S10 (viejo) da RTF 0,60 para Whisper Large v3 Turbo, pero el motor exacto no está claro en la fuente [11].
- **Cloud-free con NPU:** Qualcomm AI Hub publica Whisper-Large-V3-Turbo para Snapdragon 8 Gen 2 con latencias medidas en Galaxy S23: encoder ~790 ms por ventana de 30 s, decoder ~10,5 ms por token [14]. Requiere el Voice AI SDK de Qualcomm y trabaja en ventanas de 30 s. Muy rápido en teoría, pero integración más pesada y sin WER de español publicado.
- **No sirven para esta app:** SpeechRecognizer clásico (pensado para streaming a servidores y dictado corto [15]); ML Kit GenAI Speech (beta, sin diarización, timestamps por palabra solo con micrófono/streaming, no con archivo [16]); Canary-1b-v2 (sin Android confirmado, ~1 B de parámetros [4]).

## 2. Tabla comparativa

| Candidato | Integración Android | Descarga modelo | Memoria | Velocidad (RTF) | WER español | Timestamps | Diarización | GPU/NPU | Licencia (código / pesos) |
|---|---|---|---|---|---|---|---|---|---|
| **sherpa-onnx + Parakeet TDT 0.6B v3 int8** | Biblioteca nativa con API Kotlin/JNI; APKs de ejemplo [5][17] | encoder 622 MB + decoder 12 MB + joiner 6,1 MB (int8) [9]; Voiceping: ~671 MB [11] | pico 1,3–1,6 GB en teléfonos (clip de 119 s) [10] | 0,12 en SD 8+ Gen 1; 0,31 en Pixel 9 Pro Fold con throttling [10]. S23: **NO CONFIRMADO** | FLEURS es 3,45 % (NVIDIA) [3]; 4,55 % (prueba sherpa, 300 clips) [8] | Sí, por token [9] | No propio; sí vía sherpa-onnx diarization [6] | CPU. NPU QNN en sherpa solo para modelos chinos/SenseVoice [18] | Apache-2.0 / CC-BY-4.0 [5][3] |
| **sherpa-onnx + Whisper (large-v3-turbo, small, etc.)** | igual que arriba | turbo ~1,0 GB en Voiceping [11] | **NO CONFIRMADO** | Galaxy S10: small 0,41; turbo 0,60 [11] (motor del turbo no explícito) | ver Whisper abajo | Sí (segmentos; ver whisper) | vía sherpa-onnx [6] | CPU; hay sección "Run with GPU" para large-v3 [19] | Apache-2.0 / MIT o Apache-2.0 según la ficha [1][2][21] |
| **whisper.cpp** | Ejemplo Android con JNI (whisper.android) [20]; Java bindings [13] | tiny 75 MiB, base 142, small 466, medium 1,5 GiB, large-v3 2,9 GiB; q5_0: large-v3 1,1 GiB, turbo 547 MiB [13] | tiny ~273 MB, base ~388, small ~852, medium ~2,1 GB, large ~3,9 GB [20b] | Galaxy S10: tiny 3,52 (!) [11]; otro dato tiny.en q5_1 RTF 0,03 sin dispositivo [22]. S23: **NO CONFIRMADO** | Ver sección Whisper | Sí, por segmento y por palabra (`-ml 1`) [20b] | Solo tinydiarize, modelo inglés `small.en-tdrz` [12] | CPU; sin backend NPU Qualcomm oficial confirmado [23] | MIT / ver Whisper |
| **Whisper large-v3-turbo (modelo)** | vía whisper.cpp o sherpa-onnx | 809 M params; ggml q5_0 547 MiB [13] | **NO CONFIRMADO** en S23 | **NO CONFIRMADO** en S23 | Mean WER 7,83 en Open ASR (inglés) [2]; FLEURS es: sin cifra oficial leída (ver §4) | Sí [2] | No [2] | CPU/GPU PC; NPU solo vía Qualcomm AI Hub [14] | MIT (ficha del turbo) [2] |
| **Qualcomm AI Hub Whisper-Large-V3-Turbo (NPU)** | Voice AI SDK de Qualcomm + QNN; precompilado para "snapdragon-8gen2" [14][24] | **NO CONFIRMADO** | Encoder pico 0–1538 MB (ONNX) / decoder 33–37 MB (QNN) en S23 [14] | S23: encoder 790–798 ms por 30 s; decoder 10,5 ms/token [14]. Derivado mío: 1 h ≈ 120 ventanas ≈ 95 s de encoder más el decoder; no medido de punta a punta | Sin cifra publicada [24] | No indicado [24] | No | NPU Hexagon (QNN) [14] | Pesos Apache-2.0; código AI Hub no confirmado [24] |
| **Parakeet / Canary multilingüe (NeMo)** | Canary: sin soporte Android en la ficha; Linux/NVIDIA [4] | Canary 978 M params [4] | Canary: "al menos 6 GB RAM" para cargar [4] | Solo GPU NVIDIA (RTFx 749 Canary) [4] | Canary-1b-v2 FLEURS es 2,90 [4b] | Sí, palabra y segmento [4] | No [4] | GPU NVIDIA | CC-BY-4.0 [4] |
| **Moonshine (Useful Sensors / Moonshine AI)** | Android listado como plataforma, guía rápida [25] | Solo "tiny 1 MB" citado; tamaños para español **NO CONFIRMADO** | **NO CONFIRMADO** | Galaxy S10: Moonshine Tiny 0,05 (modelo inglés presumible) [11] | **NO CONFIRMADO** (sin cifras) | **NO CONFIRMADO** | Sí, listado en la API de alto nivel [25] | Sin GPU requerida; NPU no mencionada [25] | Código MIT; pesos MIT salvo modelos legacy de español Base (licencia comunitaria no comercial) [26] |
| **LiteRT / MediaPipe (Google AI Edge)** | Gradle con LiteRT SDK; app de ejemplo `speech_recognition` [27] | whisper-tiny int8 41,8 MB [28] | **NO CONFIRMADO** | **NO CONFIRMADO** | **NO CONFIRMADO** | Parakeet TDT/CTC sí; Whisper de litert-community usa `<|notimestamps|>` [27][28] | No | CPU y GPU; NPU para S23 (SM8550) con whisper-tiny [27][28] | Apache-2.0 [28] |
| **WhisperKit Android (Argmax)** | Maven `com.argmaxinc:whisperkit` + QNN [29] | **NO CONFIRMADO** | **NO CONFIRMADO** | **NO CONFIRMADO** | **NO CONFIRMADO** | **NO CONFIRMADO** | No | QNN (NPU) y GPU [29] | Código MIT; modelos AI Hub y QNN con licencia propietaria de Qualcomm [29] |
| **ML Kit GenAI Speech Recognition** | Gradle `com.google.mlkit:genai-speech-recognition:1.0.0-beta1`, minSdk 26 [16] | **NO CONFIRMADO** | **NO CONFIRMADO** | "más rápido que tiempo real" solo como nota, sin cifra [16] | Sin cifras; es-ES en beta (modo Basic) [16] | Palabra, solo con streaming; con archivo lanza excepción [16] | No [16] | **NO CONFIRMADO** | **NO CONFIRMADO** |
| **Android SpeechRecognizer** | API del sistema, sin dependencia [15] | n/d | n/d | n/d | n/d | n/d | No | n/d | Parte de Android |

Notas de la tabla: [20b] = ficha del README de whisper.cpp (sección Memory usage y timestamps). [4b] = metadatos del README de Canary.

## 3. Candidatos, uno por uno

### 3.1 sherpa-onnx + Parakeet TDT 0.6B v3
- **Qué es.** sherpa-onnx es el motor de inferencia de k2-fsa (código Apache-2.0 [5]). Plataformas: Android arm64, arm32, x86 y x64 [30]. Hay APKs prearmados y guía de compilación con NDK [17]. El README lista APIs en Kotlin y otros lenguajes [6].
- **Modelo.** Parakeet TDT 0.6B v3: 25 idiomas europeos, español incluido, con detección automática [3]. Empaquetado int8 para sherpa-onnx (encoder, decoder, joiner, tokens) [8]. Pesos CC-BY-4.0, "listo para uso comercial y no comercial" [3]; exige atribución (condición de CC-BY).
- **Tamaño.** Archivos int8: encoder 622 MB, decoder 12 MB, joiner 6,1 MB [9]. Variantes con bloques de 4 y 8 bits: encoder 0,68 y 0,95 GB; fp32 2,5 GB [10].
- **Memoria.** En teléfonos con CPU, clip de 119 s: pico 1,3 GB (SD 8+ Gen 1) y 1,6 GB (Pixel 9 Pro Fold) con int8 [10]. La memoria sube mucho con clips largos: un clip de 184,6 s decodificado entero dio 66,5 % de WER y +1645 MB; troceado en 15 s dio 14,91 % y +142 MB (prueba en inglés, en Linux) [8]. **Hay que trocear con VAD en tramos de 15–20 s** [8].
- **Velocidad.** Dispositivos medidos [10] (audio alemán, 119 s, CPU): Xiaomi Pad 6 Max (SD 8+ Gen 1, 4 hilos) int8 RTF 0,12; iPad Air 4 0,07; Pixel 9 Pro Fold 0,31 (con throttling). El S23 Ultra tiene un SoC más nuevo que el 8+ Gen 1 solo por una generación, pero su RTF real es **NO CONFIRMADO**. El mismo informe avisa de que el int8 de sherpa pierde calidad frente a fp32 (palabras erróneas 3,5–4,5 % vs 2,5–3,5 % en su clip FLEURS alemán) [10].
- **Calidad en español.** FLEURS 3,45 %, MLS 4,39 %, CoVoST 3,41 % (NVIDIA, sin puntuación ni mayúsculas, decodificación greedy) [3]. Prueba de sherpa-onnx (300 clips FLEURS, int8): 4,55 % [8]. Son WER sin puntuación ni mayúsculas, no WER de reuniones reales con ruido y solapamiento.
- **Timestamps.** Salida offline con timestamps por token; ejemplos con VAD imprimen inicio y fin de cada segmento [9]. Eso alcanza para ubicar Menciones por Segmento.
- **Diarización.** No viene en el modelo. Se combina con diarización de sherpa-onnx (§3.9).
- **Aceleración.** Todos los ejemplos del modelo usan CPU [9]. La NPU Qualcomm (QNN/HTP) en sherpa-onnx se documenta solo con modelos chinos/SenseVoice compilados para SM8850 [18]. Parakeet v3 en NPU del S23: **NO CONFIRMADO**.
- **Streaming.** El modelo es offline; no sirve para transcripción en vivo [31].

### 3.2 Whisper (large-v3, large-v3-turbo, small, medium) en whisper.cpp
- **Integración.** whisper.cpp tiene ejemplo Android y bindings Java [13]. Tiene un ejemplo que usa JNI [20]. El README del ejemplo recomienda modelos tiny o base para Android [20].
- **Tamaños.** tiny 75 MiB, base 142, small 466, medium 1,5 GiB, large-v3 2,9 GiB; cuantizados q5_0: large-v3 1,1 GiB y large-v3-turbo 547 MiB [13]. Memoria según README: small ~852 MB, medium ~2,1 GB, large ~3,9 GB [20b].
- **Modelo turbo.** 809 M de parámetros, decoder pasado de 32 a 4 capas [2]. Licencia MIT en su ficha [2]. La ficha de large-v3 dice Apache-2.0 [21]; las fichas no coinciden, hay que confirmar en el repo oficial antes de publicar.
- **Velocidad.** Sin cifras para S23. Datos indirectos: Galaxy S10, whisper.cpp tiny RTF 3,52, mientras sherpa-onnx tiny RTF 0,07 en el mismo teléfono [11]. La diferencia sugiere que la configuración/compilación importa mucho; no se puede concluir más. Un artículo da RTF 0,029 con tiny.en q5_1 sin nombrar el dispositivo [22]. Una discusión de whisper.cpp reporta que el modo en vivo en un teléfono ARM64 es unas 5 veces más lento que tiempo real, pero el modo por lotes es rápido (sin RTF numérico) [32]. En PC Intel i5 sin GPU, whisper.cpp large-v3-turbo RTF 8,44 [11], o sea mucho más lento que tiempo real; el S23 es otro caso pero indica que turbo en CPU móvil no es seguro que baje de 1.
- **Calidad en español.** No hay cifra oficial FLEURS español para large-v3 en las fichas que leí [2][21]. Un resumen de búsqueda atribuye al paper de NVIDIA [33] un valor ≈3,12 para whisper-large-v3 en FLEURS español, y una ficha de terceros 2,56; otro trabajo da 15,01 sin normalizar [34]. **NO CONFIRMADO** con fuente primaria leída; las cifras dependen de la normalización. Whisper alucina y repite texto en audio largo según su model card [35].
- **Timestamps.** Segmentos y palabras (`-ml 1`, experimental) [20b]. HF: `return_timestamps` por frase y por palabra [2].
- **Diarización.** Solo tinydiarize con `small.en-tdrz`, inglés [12]; no sirve para español.
- **Aceleración.** CPU. No encontré backend NPU Qualcomm oficial; un modelo ggml crudo no corre en la NPU Hexagon según una app de terceros y una búsqueda [23]. Un backend ggml-hexagon comunitario no está integrado [23].

### 3.3 Qualcomm AI Hub (QNN) – Whisper-Large-V3-Turbo en NPU
- **Medido en Galaxy S23 (Snapdragon 8 Gen 2)**, commit v0.33.0 de la ficha de Hugging Face: encoder float 790,3 ms (ONNX precompilado) o 798,0 ms (QNN context binary); decoder float 10,5 ms por paso [14]. La ficha actual ya no lista el S23 (lista 8 Gen 1 y 8 Elite) [24].
- **Cuenta mía (no medida):** 1 h = 120 ventanas de 30 s → unos 95 s de encoder. Más decoder (tokens × 10,5 ms) la transcripción cabría muy por debajo de tiempo real. Falta medir preprocesado, tokens por ventana y consumo de batería/calor.
- **Entrada.** Ventanas de 30 s (128x3000), secuencia máxima decodificada de 200 tokens [24]. Hay que cortar y ensamblar manualmente.
- **Integración.** Voice AI SDK de Qualcomm (Qualcomm Package Manager), QAIRT 2.51 [24]; carpeta precompilada `qualcomm-snapdragon-8gen2` [14]. Detalles Gradle/AAR: **NO CONFIRMADO**.
- **Licencia.** Pesos Apache-2.0 según la ficha [24]; licencia del SDK y de los binarios QNN: **NO CONFIRMADO** (en WhisperKit Android son "Qualcomm AI Model & Software License", propietaria [29]).
- **Español y WER.** La ficha no nombra idiomas ni WER [24]. Es el mismo Whisper, así que hereda su calidad (la cuantización w8a16 puede alterarla; no hay cifra).

### 3.4 Google ML Kit GenAI Speech Recognition y Android SpeechRecognizer
- **ML Kit GenAI.** API beta sin SLA. Español es-ES: completo en modo Advanced, beta en modo Basic. Basic exige API 31+; Advanced exige Pixel 10/11 y chips con Gemini Nano (SM8750 y posteriores, Exynos 2600) [16]. El S23 Ultra (SM8550, API 34+) no figura en Advanced; en Basic cumple el requisito de API, pero el modelo que usa Basic no está descrito. Acepta archivos MP3/WAV/FLAC/M4A/OGG, pero el timestamp por palabra solo funciona con streaming y con archivo lanza excepción [16]. Sin diarización ni cifras de WER [16].
- **SpeechRecognizer.** La doc dice que la implementación probablemente envía audio a servidores y que no es para reconocimiento continuo [15]. `createOnDeviceSpeechRecognizer` existe desde API 31 y está marcado obsoleto a favor de `EXTRA_PREFER_OFFLINE` [15]. Si una reunión larga puede entrar como archivo: **NO CONFIRMADO**. No recomendado.

### 3.5 LiteRT / MediaPipe
- Google mantiene una app de ejemplo `speech_recognition` con LiteRT SDK: CPU y GPU para casi todos los modelos; Parakeet TDT/CTC con timestamps por token; Parakeet CTC corre en la NPU del Galaxy S23/24; Qwen3-ASR solo CPU [27]. El idioma del Parakeet CTC en NPU no se aclara (hay un modelo japonés listado) [27].
- `litert-community/whisper-tiny`: 41,8 MB (.litertlm int8), 41,1 MB (.tflite int8), archivos NPU para SM8550 (8 Gen 2) [28]. Idioma por defecto inglés; para español hay que cambiar los tokens de inicio del decoder, y no da el id [28]. Solo tiny: calidad en español probablemente baja (inferencia mía, sin cifra). Sin RTF ni WER [28].
- Conclusión: buen camino para NPU a futuro; hoy no hay modelo grande en español con cifras.

### 3.6 WhisperKit Android (Argmax)
- Repositorio archivado y de solo lectura desde 2026-01-24, "deprecated"; lo reemplaza `argmax-sdk-kotlin` sobre LiteRT [29]. No pude abrir ese repo (404) [36]. Estado y licencia del reemplazo: **NO CONFIRMADO**. No recomendado.

### 3.7 Moonshine
- Español de voz a texto soportado [25]. Código MIT; pesos MIT, salvo modelos legacy no streaming (entre ellos "Spanish Base"), bajo licencia comunitaria no comercial con tope de ingresos y registro [26]. Un artículo de terceros midió Moonshine Tiny RTF 0,05 en un Galaxy S10, pero no dice que fuera el modelo español [11]. Sin WER español ni timestamps documentados en lo leído. Candidato secundario por licencia y velocidad; calidad en español **NO CONFIRMADO**.

### 3.8 NVIDIA Canary-1b-v2 y otros
- **Canary-1b-v2:** 25 idiomas, 978 M parámetros, CC-BY-4.0, FLEURS es 2,90 (metadatos) [4][4b]. Timestamps por palabra con NeMo Forced Aligner [37]. Solo Linux/NVIDIA según la ficha; no hay empaquetado Android confirmado [4]. Descartado para el teléfono.
- **Qwen3-ASR 0.6B:** aparece en sherpa-onnx y en Voiceping (~1,8–1,9 GB de descarga, RTF 0,53 en S10) [11]; idiomas y licencia no verificados aquí. **NO CONFIRMADO**.
- **faster-whisper:** solo referencia de escritorio; no aplica en Android.

### 3.9 Diarización local
- **sherpa-onnx diarization:** segmentación `sherpa-onnx-pyannote-segmentation-3-0` o `reverb-diarization-v1` más embeddings 3D-Speaker/NeMo, en fp32 e int8; hay APK de ejemplo [6]. Una app de terceros que usa sherpa-onnx cita un pipeline limitado a 2 horas de audio mono 16 kHz y de 1 a 32 Hablantes (dato de terceros, no del proyecto) [5].
- **pyannote:** segmentation-3.0 maneja ventanas de 10 s, hasta 3 Hablantes por ventana [38]. Los pesos son MIT pero están protegidos con aceptación de condiciones en Hugging Face [38]. La licencia del código pyannote-audio es MIT [39]. Si se usan las versiones ONNX de sherpa-onnx, hay que revisar la licencia de cada archivo (no la encontré en la página de diarización [6]).
- **Moonshine Voice** lista identificación de hablantes en su API [25]; calidad **NO CONFIRMADO**.
- Precisión en español (DER): no se encontró una cifra fuente. pyannote 3.1 reporta DER 21,7 % en DIHARD 3, 11,3 % en VoxConverse y 18,8 % en AMI (inglés/multi) [40].

## 4. Recomendados para probar en el teléfono

1. **sherpa-onnx + Parakeet TDT 0.6B v3 (int8) con VAD en tramos de 15–20 s, más diarización de sherpa-onnx.** Una sola biblioteca cubre ASR, VAD y diarización, con licencias permisivas. Mejor WER en español entre los candidatos locales confirmados. Medir: RTF con 1 h de audio real en español, memoria pico, WER sobre audio propio, y probar fp32 o las variantes de 4/8 bits si el int8 pierde calidad [10].
2. **Whisper large-v3-turbo como referencia y plan B** (sherpa-onnx o whisper.cpp q5_0 de 547 MiB). Medir RTF en el S23 Ultra y cuidar alucinaciones en audio largo. Si la CPU no baja de 1× tiempo real, probar la ruta NPU de Qualcomm AI Hub (790 ms por ventana de 30 s en S23 [14]) como experimento de velocidad, sabiendo que la integración es más pesada.

## 5. Dudas abiertas (no confirmables con una fuente leída)

- RTF y memoria reales en el S23 Ultra (Parakeet v3, Whisper turbo, Moonshine). Todo lo que hay es de otros dispositivos.
- WER oficial de Whisper large-v3/turbo en FLEURS español con fuente primaria leída. Las cifras de segunda mano (≈2,5–3,1 normalizado y 15,0 sin normalizar) no se verificaron en la fuente.
- WER en reuniones reales (varios Hablantes, ruido, solapamiento): ningún benchmark leído lo cubre.
- Calidad del int8 de sherpa-onnx para español (hay aviso de pérdida en audio lejano/cuantización [10] y [8]).
- Parakeet v3 en la NPU Hexagon del S23.
- Licencias: SDK y binarios QNN/Voice AI de Qualcomm; coherencia de licencia entre fichas de Whisper (MIT vs Apache-2.0); licencia de los modelos de diarización ONNX de sherpa-onnx.
- Estado y licencia de `argmax-sdk-kotlin`.
- Modelo y calidad real del modo Basic de ML Kit GenAI en un S23 Ultra.
- Tamaños, WER y timestamps de Moonshine en español.
- Qwen3-ASR: idiomas y licencia.
- Si SpeechRecognizer acepta archivos largos sin red.
- Precisión de la diarización en español.

## 6. Fuentes

1. https://raw.githubusercontent.com/ggml-org/whisper.cpp/master/README.md
2. https://huggingface.co/openai/whisper-large-v3-turbo
3. https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3
4. https://huggingface.co/nvidia/canary-1b-v2
4b. https://huggingface.co/nvidia/canary-1b-v2/raw/main/README.md
5. https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/master/README.md (y licencia: https://github.com/k2-fsa/sherpa-onnx/blob/master/LICENSE)
6. https://k2-fsa.github.io/sherpa/onnx/speaker-diarization/index.html
7. (número sin uso)
8. https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8
9. https://k2-fsa.github.io/sherpa/onnx/pretrained_models/offline-transducer/nemo-transducer-models.html
10. https://huggingface.co/fyychs/parakeet-tdt-0.6b-v3-nbits-sherpa-onnx
11. https://voiceping.net/en/blog/research-offline-speech-transcription-benchmark/
12. https://github.com/ggml-org/whisper.cpp/blob/master/models/README.md
13. https://github.com/ggml-org/whisper.cpp/blob/master/models/README.md (tamaños) y README principal [1]
14. https://huggingface.co/qualcomm/Whisper-Large-V3-Turbo/blob/d704f25f374dee30c1b148a7f392a82c3717f6c9/README.md (filas Galaxy S23 / Snapdragon 8 Gen 2) y https://huggingface.co/qualcomm/Whisper-Large-V3-Turbo/commit/d704f25f374dee30c1b148a7f392a82c3717f6c9
15. https://developer.android.com/reference/android/speech/SpeechRecognizer
16. https://developers.google.com/ml-kit/genai/speech-recognition/android
17. https://k2-fsa.github.io/sherpa/onnx/android/index.html
18. https://k2-fsa.github.io/sherpa/onnx/qnn/index.html
19. https://k2-fsa.github.io/sherpa/onnx/pretrained_models/index.html
20. https://github.com/ggml-org/whisper.cpp/blob/master/examples/whisper.android/README.md
20b. README de whisper.cpp [1] (secciones "Memory usage" y timestamps)
21. https://huggingface.co/openai/whisper-large-v3
22. https://medium.com/@rwatson_86305/voice-whisperer-on-device-speech-to-text-for-android-with-whisper-cpp-f4c95006403d (solo aparece como resultado de búsqueda; cifra RTF 0,029 no verificada en la página)
23. Resultados de búsqueda sobre whisper.cpp + Hexagon: https://github.com/OpenWhispr/openwhispr/pull/3032 y https://github.com/dan-el-7/anywhere-transcript (solo snippets; **no verificados abriendo las páginas**)
24. https://huggingface.co/qualcomm/Whisper-Large-V3-Turbo y https://aihub.qualcomm.com/models/whisper_large_v3_turbo y https://huggingface.co/qualcomm/Whisper-Large-V3-Turbo-Quantized
25. https://moonshine-voice.readthedocs.io/en/latest/ y https://raw.githubusercontent.com/moonshine-ai/moonshine/main/README.md
26. https://github.com/moonshine-ai/moonshine/blob/main/LICENSE
27. https://github.com/google-ai-edge/litert-samples/tree/main/samples/litert/speech_recognition
28. https://huggingface.co/litert-community/whisper-tiny
29. https://github.com/argmaxinc/WhisperKitAndroid
30. README de sherpa-onnx [5] (tabla "Supported platforms")
31. https://github.com/k2-fsa/sherpa-onnx/issues/2918 (solo título y snippet de búsqueda)
32. https://github.com/ggml-org/whisper.cpp/discussions/3567
33. https://arxiv.org/pdf/2509.14128 (el PDF no se pudo leer como texto; la cifra ≈3,12 viene de un snippet de búsqueda)
34. https://arxiv.org/pdf/2503.23542 (snippet de búsqueda)
35. https://github.com/openai/whisper/blob/main/model-card.md
36. https://github.com/argmaxinc/argmax-sdk-kotlin (404)
37. https://arxiv.org/html/2509.14128
38. https://huggingface.co/pyannote/segmentation-3.0
39. https://github.com/pyannote/pyannote-audio/blob/develop/LICENSE
40. https://huggingface.co/pyannote/speaker-diarization-3.1
