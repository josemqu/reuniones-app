# Separar voces por Hablante (diarización) sin internet en un Samsung S23 Ultra

Fecha de la investigación: 2026-12-21. Solo se leyó documentación; no se instaló ni descargó nada. No se midió nada en un teléfono real.

## Respuesta corta

- Sí hay una opción local y de código abierto: **sherpa-onnx** (Apache-2.0), con API Kotlin/JNI y APK de ejemplo para Android. Usa un modelo de segmentación pyannote-3.0 (MIT) y un modelo de embeddings, y agrupa las voces. [1][2][3]
- Velocidad: sherpa-onnx publica un factor tiempo real (RTF) de 0.11 a 0.45 en **una sola CPU** (sin dato de Android ni de Snapdragon). En un audio de 1 hora serían unos 7 a 27 minutos de proceso. Es un cálculo mío a partir de esa tabla, no una medición. [4]
- Calidad: pyannote-3.1 tiene 12 a 25 % de DER en benchmarks de reuniones, con micrófono lejano (AMI SDM) ~22 %. No hay medición en español en las fuentes primarias. El único estudio independiente multilingüe que encontré (incluye español) dice que el español fue el idioma más difícil. [5][6]
- Unión con la Transcripción: sherpa-onnx devuelve segmentos `start/end/speaker` en segundos. Hay que cruzarlos con los timestamps de ElevenLabs/Whisper por mayor solapamiento. Eso lo programamos nosotros. [7]
- Alternativas: Sortformer (NVIDIA) entra a sherpa-onnx en un PR **todavía abierto** (no hay release), y su calidad en español no está documentada. Falcon (Picovoice) exige AccessKey con validación en internet y es comercial. Los pesos de DiariZen son no comerciales. [8][9][10][11]
- **Veredicto: conviene probarla**, como experimento acotado, con sherpa-onnx + pyannote-segmentation-3-0 + embedding NeMo TitaNet small o 3D-Speaker. Hoy no hay una opción local "buena y verificada" para español con micrófono de teléfono. Hay una opción "razonable, a medir con audios propios".

## Candidatos

| Opción | Integración en Android | Tamaño | Velocidad (RTF) | Calidad | Licencia | Veredicto |
|---|---|---|---|---|---|---|
| sherpa-onnx + pyannote-seg-3.0 + embedding (3D-Speaker / NeMo) | Kotlin + JNI (`OfflineSpeakerDiarization.kt`), APK de ejemplo | Segmentación 5.7 MB (int8 1.5 MB) | 0.11–0.30 en 1 CPU (PC, no Android) | Sin DER oficial en sherpa; pyannote 3.1: 12–25 % | Código Apache-2.0; segmentación MIT; embeddings: ver detalle | **Probar** |
| sherpa-onnx + Reverb diarization v1 | Igual | 9.1 MB (int8 2.3 MB) | 0.17–0.45 | WDER 4.7–7.7 % (inglés) | **No comercial** | Solo uso personal; no es el mejor |
| Sortformer / Nemotron-3-Diarization en sherpa-onnx | Mismo API, **PR abierto** (#4032) | ~100M parámetros (tamaño ONNX no declarado) | Sin dato en móvil | DER 6–13 % en benchmarks, entrenado con inglés, chino, hindi, etc.; español no mencionado | OpenMDW-1.1 (dice uso comercial y no comercial) | Esperar release; probar después |
| Sortformer 4spk v2 / v2.1 (NeMo) | Solo NeMo (Python) y NeMo-Speech.cpp (C++); sin Android declarado | 117M parámetros; GGUF Q8_0 147 MB | RTF 0.002–0.18 en **GPU RTX 6000** | DER 5–20 % (inglés); máx. 4 hablantes | v2: CC-BY-4.0; v2.1: NVIDIA Open Model License | No para Android hoy |
| pyannote.audio (Python/PyTorch) | No hay Android; habría que exportar a ONNX (sherpa ya lo hizo para la segmentación) | No declarado | No declarado | 3.1: 12–25 %; community-1: 11–21 % | MIT (3.1), CC-BY-4.0 (community-1); acceso con token de Hugging Face | Solo como origen de modelos |
| Picovoice Falcon | Maven `ai.picovoice:falcon-android` | No declarado (0.1 GiB de memoria por stream, según el fabricante) | Sin RTF; el fabricante dice 221x más eficiente que pyannote | DER 10.3 % en VoxConverse (dato del fabricante) | SDK Apache-2.0, pero requiere AccessKey; plan comercial | No recomendado (clave + internet) |
| WhisperX | Python + GPU; sin Android | — | — | — | — | No aplica (ver detalle) |
| whisper.cpp + tinydiarize | Android sí (ejemplo), pero tinydiarize solo marca cambios de turno | — | — | Solo inglés (`small.en-tdrz`) | MIT | No sirve para español |
| DiariZen | Solo Python | No declarado | No declarado | DER 9–17 % (AMI-SDM 13.9 %) | Código MIT; **pesos CC BY-NC 4.0** | Solo investigación |
| Silero VAD + embeddings propios | VAD con ONNX; clustering a mano | VAD ~2 MB (JIT) | 30 ms de audio en <1 ms | No es diarización completa | MIT (la página se contradice con un badge CC BY-NC; revisar LICENSE) | Pieza, no solución |

## Detalle

### 1. sherpa-onnx (la opción principal)

- **Qué es.** Motor de ASR, VAD, diarización, etc. con onnxruntime, sin internet, con soporte para Android. Licencia Apache-2.0. Proyecto activo: último push 2026-12-22, última versión estable v2.0.4 (2026-12-09). [2][12]
- **Cómo funciona.** Dos modelos más agrupamiento: la segmentación (pyannote-segmentation-3-0 o Reverb) detecta quién habla en ventanas; un modelo de embeddings (3D-Speaker o NeMo) describe cada voz; luego se agrupan las voces en Hablantes. Se puede fijar el número de Hablantes (`numClusters`) o usar un umbral (`threshold`, 0.5 por defecto). [4][7]
- **Integración en Kotlin.** La clase `OfflineSpeakerDiarization` carga la librería `sherpa-onnx-jni`, acepta un `AssetManager` y expone `process(samples: FloatArray)` con callback de progreso. Entrada: audio mono de 16 kHz. [7][4]
- **Salida.** Arreglo de segmentos con `start` y `end` (segundos, Float), `speaker` (Int desde 0) y `confidence` opcional. `minDurationOn` 0.2 s y `minDurationOff` 0.5 s por defecto. [7]
- **APK de ejemplo.** Hay APK de diarización para arm64-v8a (y otras arquitecturas) con 4 combinaciones: pyannote+3D-Speaker, pyannote+NeMo TitaNet small, Reverb+3D-Speaker, Reverb+NeMo TitaNet small. El código fuente está en `android/SherpaOnnxSpeakerDiarization`. La página no da tamaño de los APK. [3][13]
- **Tamaños de modelo (segmentación).** pyannote-segmentation-3-0: 5.7 MB (int8: 1.5 MB). Reverb: 9.1 MB (int8: 2.3 MB). El tamaño de los embeddings no se pudo confirmar en las páginas que pude abrir. [4]
- **Velocidad.** Medida en un audio de 56.861 s, CPU, 1 hilo (no es un teléfono): [4]

  | Combinación | fp32 | int8 |
  |---|---|---|
  | pyannote + 3D-Speaker | 0.297 | 0.241 |
  | pyannote + NeMo | 0.119 | 0.110 |
  | Reverb + 3D-Speaker | 0.452 | 0.393 |
  | Reverb + NeMo | 0.202 | 0.170 |

  No encontré RTF en un Snapdragon. La página de sherpa-onnx dice que hay backend Qualcomm QNN, pero no encontré que la diarización lo use. [14]
- **Idioma.** Los modelos de segmentación no declaran idioma; la prueba de sherpa usa un audio en chino. TitaNet de NeMo es un modelo en inglés (según la página de sherpa); 3D-Speaker se entrenó sobre todo con datos en mandarín (según su repo). No hay evaluación en español en las fuentes. [4][15]
- **Calidad con 2–6 personas.** sherpa-onnx no publica DER. Como referencia, el pipeline pyannote 3.1 (misma segmentación) tiene: AMI headset 18.8 %, AMI array (canal 1, micrófono lejano) 22.4 %, AliMeeting canal 1 24.4 %, AISHELL-4 12.2 %, VoxConverse 11.3 %. El pipeline de sherpa no es idéntico (otros embeddings, otro clustering), así que el DER real puede diferir. [5]
- **Riesgos.** Hay issues abiertos sobre exactitud sin número de clusters (#1466) y un crash en el último bloque con relleno de ceros (#4288). Hay 720 issues abiertos en total. [2][16]
- **Licencias de los modelos.** Segmentación: MIT (pyannote 3.0) con acceso condicionado en Hugging Face. 3D-Speaker: el repo es Apache-2.0, pero no pude confirmar la licencia de los pesos específicos. NeMo TitaNet small: no pude abrir la tarjeta (401), licencia **sin confirmar**. [1][15]

### 2. Reverb diarization v1 (Rev)

Versión alternativa de la segmentación en sherpa-onnx. La licencia de sherpa la llama "non-commercial". La tarjeta de Hugging Face dice "other / See LICENSE", con acceso condicionado. Reporta WDER 0.047 (earnings21) y 0.077 (rev16) y una mejora de 16.5 % relativo sobre pyannote 3.0. Es solo inglés en la evaluación. Para uso personal sirve; para uso comercial no. [4][17]

### 3. Sortformer / Nemotron-3-Diarization (NVIDIA)

- **Modelo antiguo (diar_streaming_sortformer_4spk-v2).** 117M parámetros, CC-BY-4.0, máximo 4 hablantes, entrenado principalmente en inglés y la tarjeta avisa que puede empeorar en otros idiomas. RTF 0.002–0.18 medido en **GPU** RTX 6000 Ada, no en teléfono. Sin Android declarado. Existe un runtime C++ (NeMo-Speech.cpp) con GGUF Q8_0 de 147 MB. [8]
- **Modelo nuevo (Nemotron-3-Diarization).** ~100M parámetros, hasta 8 hablantes, licencia OpenMDW-1.1 (la tarjeta dice "listo para uso comercial o no comercial"). DER offline: DIHARD III 12.73, CALLHOME 9.10, AMI SDM 11.14, AliMeeting far 10.47. Idiomas nombrados: inglés, mandarín, hindi, kannada, telugu, bengalí, más fuentes multilingües; **el español no se menciona**. Salida: tensor [T, 8] con probabilidades cada 10 ms. [9]
- **En sherpa-onnx.** PR #4032 "Add Nemotron-3-Diarization (Sortformer)": **abierto, no fusionado** al 2026-12-21 (creado 2026-10-10). Trae exportación ONNX fp32 e int8, API Kotlin/JNI y no necesita embeddings ni clustering. Los autores dicen que lo usaron en una app Android (arm64-v8a y x86_64) con una revisión anterior. Admiten que el int8 cambia predicciones (99.8–99.9 % de acuerdo por cuadro con fp32) y que no son benchmarks de DER. También declaran que el código fue escrito y revisado con ayuda de LLM sin revisar cada línea a mano. Los modelos aún no están publicados en releases. [11][18]
- **Estudio independiente.** Un benchmark de 5 sistemas en 196.6 horas (inglés, mandarín, alemán, japonés, español) dice que PyannoteAI (comercial) fue mejor (11.2 %), DiariZen el mejor abierto (13.3 %) y que Sortformer fue mejor en mandarín y japonés. El detalle por sistema en español no lo pude leer; el resumen de búsqueda indica 14.3 % para el modelo comercial en español y que el español fue el idioma más difícil. [6]

### 4. pyannote.audio

- Pipeline 3.1: MIT, solo PyTorch (sin onnxruntime), requiere token de Hugging Face y aceptar condiciones. Sin soporte Android. Sin RTF ni tamaño en la tarjeta. [5]
- Pipeline community-1: **CC-BY-4.0** (hay que dar atribución), DER algo mejor (AMI SDM 19.9, AliMeeting 20.3, CALLHOME 26.7). [19]
- Modelo `segmentation-3.0`: MIT; solo procesa chunks de 10 s a 16 kHz mono, 7 clases (no voz, 3 hablantes, 3 combinaciones de solape); no hace diarización completa solo. [1]
- Existe un modelo comercial (precision-2) por API de pyannoteAI: es en la nube, no sirve para este caso. [19]

### 5. Picovoice Falcon

- Android: sí, `ai.picovoice:falcon-android` desde Maven Central. Devuelve segmentos con etiqueta de hablante, inicio y fin en segundos. Código del repo en Apache-2.0. [10]
- Requiere **AccessKey** y, según el README, la clave se valida con los servidores de Picovoice, lo que necesita internet. Eso rompe el requisito "sin internet" al menos para la validación, y exige guardar una clave (en un repo público, no se puede). [10][20]
- Licencia comercial: el FAQ de Picovoice dice que es una empresa B2B, sin planes personales ni no comerciales, con una prueba gratuita única para empresas. Precios que vi en sitios de terceros (250 min/mes gratis, 6 000 USD/año) **no están confirmados** por fuente primaria y se contradicen entre ellos. [21][22]
- Calidad según el fabricante: 10.3 % DER en VoxConverse (pyannote 9.0 %), 0.1 GiB de memoria por stream. Sin RTF ni tamaño de modelo. Idioma: el fabricante dice "language-agnostic"; sin datos en español. [23]

### 6. WhisperX, whisper.cpp + tinydiarize

- **WhisperX:** no lo pude verificar con fuente primaria en esta ronda (no abrí su repo). Por diseño usa pyannote en Python, así que no corre en Android. Dato **sin confirmar**.
- **tinydiarize:** modelo `small.en-tdrz` solo en inglés, detecta cambios de turno (precisión 97.7 %, recall 70.8 %), no asigna identidad de Hablante entre turnos. Para reuniones en español no sirve. Licencia MIT. En whisper.cpp está marcado "experimental". [24][25]

### 7. DiariZen

Mejor DER abierto (AMI-SDM 13.9, AliMeeting far 10.8, DIHARD3 14.5), pero solo Python/PyTorch (WavLM grande) y **pesos CC BY-NC 4.0** (solo investigación). No es candidato para una app. [26]

### 8. Silero VAD y runtimes

- Silero VAD: ~2 MB (JIT), un chunk de 30 ms tarda <1 ms en 1 hilo, devuelve timestamps. Sirve para recortar silencios antes de la diarización, no separa Hablantes. [27]
- ONNX Runtime en Android: paquete `onnxruntime-android` con proveedores CPU, NNAPI y XNNPACK; AAR de 24.4 MB (7.5 MB en build personalizado, versión 1.18). Sherpa-onnx ya lo trae empaquetado. [28]
- LiteRT: no abrí documentación de diarización para LiteRT; no hay modelo de diarización LiteRT en las fuentes que revisé. **Sin confirmar**.

## Cómo se une con la Transcripción

1. Grabar/convertir a 16 kHz mono (los modelos lo exigen). [4][7]
2. Diarizar el audio completo (o por Pedazos de 5 min con cuidado: los números de Hablante se reinician por llamada). Salida: `[start, end, speaker]`. [7]
3. Obtener la Transcripción con timestamps por palabra o por segmento (ElevenLabs/Whisper).
4. Asignar a cada palabra o segmento el Hablante cuyo intervalo se solape más. En solapes, asignar el de mayor duración común. Es lógica propia (no la ofrece sherpa-onnx).
5. Los nombres de Hablante que pone el usuario se guardan sobre `speaker` 0…N.

Nota sobre Pedazos de 5 minutos: la diarización por Pedazo separados no mantiene la identidad entre Pedazos. Conviene diarizar el audio unido (el flujo ya une los Pedazos antes de transcribir). Esto es una inferencia mía; ninguna fuente lo prueba.

## Recomendación

**Probar sherpa-onnx**, en un spike acotado (1 ticket):

1. Instalar el APK de ejemplo (`pyannote_audio-nemo` y `pyannote_audio-3dspeaker`) en el S23 Ultra y pasar 3–5 grabaciones reales en español (2, 4 y 6 personas, mesa, teléfono en el centro).
2. Medir: RTF en el teléfono, batería, memoria, y errores a ojo (¿se mezclan voces? ¿cuántos Hablantes detecta sin fijar el número?). Probar con `numClusters` fijo y con umbral.
3. Si el resultado es aceptable: integrar como paso opcional "Separar Hablantes (local)", con el audio ya unido, y cruzar con los timestamps de la Transcripción.
4. Revisar de nuevo cuando el PR #4032 (Sortformer) se publique en un release: sería la segunda prueba, con la ventaja de no necesitar embeddings ni clustering.

No usar: Falcon (clave + internet + comercial), DiariZen y Reverb (no comercial), Sortformer 4spk en NeMo (sin Android).

## Dudas abiertas

- RTF real en el S23 Ultra (Snapdragon 8 Gen 2): ninguna fuente lo publica.
- Calidad en español con micrófono de teléfono y 4–6 personas: no hay medición primaria. Los modelos de embeddings se entrenaron sobre todo con inglés y mandarín.
- Licencia exacta de los pesos de 3D-Speaker y de NeMo TitaNet small (no confirmadas).
- Tamaño de los modelos de embeddings y de los APK.
- Si el PR #4032 se fusiona y cuándo salen los modelos ONNX.
- Si el pipeline de sherpa-onnx es estable con grabaciones largas (1–2 h) en memoria de teléfono.
- Quién cumple la atribución CC-BY-4.0 si se usa community-1 u otros modelos con esa licencia.
- WhisperX y LiteRT: sin verificar con fuente primaria.

## Preguntas nuevas para tickets

1. Spike: ¿sherpa-onnx diariza 5 grabaciones reales en español con DER aceptable (criterio: ≤ 25 % a ojo) y RTF < 0.5 en el S23 Ultra?
2. ¿Qué embedding rinde mejor en español: NeMo TitaNet small o 3D-Speaker ERes2Net?
3. ¿Fijar el número de Hablantes (el usuario lo elige al grabar) mejora el resultado frente al umbral automático?
4. ¿Cómo se cruzan Hablantes con las palabras de la Transcripción (regla de solape, solapes de voz, segmentos muy cortos)?
5. ¿La diarización corre como otro Worker de WorkManager, solo con audio local, y se puede cancelar?
6. ¿Cuánto crece el APK y el uso de memoria si se empaquetan los modelos (segmentación + embedding)?
7. ¿Se espera el release de Sortformer en sherpa-onnx o se prueba el PR a mano?
8. Decisión de producto: ¿la diarización local es opcional por Reunión o por defecto? (Relacionado con el toggle Local/Cloud de la ventana de confirmación.)
9. ¿La licencia de los modelos permite redistribuirlos dentro del APK o hay que descargarlos al primer uso?

## Fuentes

[1] https://huggingface.co/pyannote/segmentation-3.0 (MIT, 10 s, 7 clases)
[2] https://api.github.com/repos/k2-fsa/sherpa-onnx (Apache-2.0, Android, actividad)
[3] https://k2-fsa.github.io/sherpa/onnx/speaker-diarization/index.html
[4] https://k2-fsa.github.io/sherpa/onnx/speaker-diarization/models.html (tamaños, RTF, comando, formato de salida, Reverb no comercial)
[5] https://huggingface.co/pyannote/speaker-diarization-3.1 (MIT, DER)
[6] https://www.alphaxiv.org/abs/2509.26177 y https://arxiv.org/abs/2509.26177 (benchmark multilingüe; el detalle de español salió de un resumen de búsqueda web, no del texto completo)
[7] https://github.com/k2-fsa/sherpa-onnx/blob/master/sherpa-onnx/kotlin-api/OfflineSpeakerDiarization.kt
[8] https://huggingface.co/nvidia/diar_streaming_sortformer_4spk-v2 y https://huggingface.co/nvidia/diar_streaming_sortformer_4spk-v2.1
[9] https://huggingface.co/nvidia/Nemotron-3-Diarization
[10] https://github.com/Picovoice/falcon y https://raw.githubusercontent.com/Picovoice/falcon/master/README.md (Apache-2.0 en el repo, AccessKey)
[11] https://github.com/k2-fsa/sherpa-onnx/pull/4032 (estado: abierto)
[12] https://api.github.com/repos/k2-fsa/sherpa-onnx/releases
[13] https://k2-fsa.github.io/sherpa/onnx/speaker-diarization/apk.html y https://k2-fsa.github.io/sherpa/onnx/speaker-diarization/android.html
[14] https://k2-fsa.github.io/sherpa/onnx/android/index.html (procesamiento local; QNN mencionado)
[15] https://github.com/modelscope/3D-Speaker (Apache-2.0, ONNX runtime, modelos de Mandarín, DER)
[16] https://github.com/k2-fsa/sherpa-onnx/issues/1466 y https://github.com/k2-fsa/sherpa-onnx/issues/4288
[17] https://huggingface.co/Revai/reverb-diarization-v1
[18] https://github.com/k2-fsa/sherpa-onnx/pull/4032 (cuerpo del PR: int8, pruebas en Android)
[19] https://huggingface.co/pyannote/speaker-diarization-community-1 (CC-BY-4.0, DER)
[20] https://picovoice.ai/docs/falcon/ (AccessKey); la validación en internet salió de una página de Picovoice leída por la herramienta, ver nota en [21]
[21] https://picovoice.ai/docs/faq/general/ (B2B, sin plan personal; el FAQ visible no dice si la validación necesita internet)
[22] Resultados de búsqueda de terceros sobre precios (activepieces.com, saasworthy.com): **no son fuente primaria**, se contradicen
[23] https://picovoice.ai/blog/state-of-speaker-diarization/ (DER 10.3 %, memoria; datos del fabricante)
[24] https://github.com/akashmjn/tinydiarize
[25] https://github.com/ggml-org/whisper.cpp (MIT, tinydiarize experimental, timestamps por palabra con `-ml 1`)
[26] https://github.com/BUTSpeechFIT/DiariZen (MIT código, CC BY-NC 4.0 pesos)
[27] https://github.com/snakers4/silero-vad
[28] https://onnxruntime.ai/docs/tutorials/mobile/
