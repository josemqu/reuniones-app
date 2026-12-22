# LLM local en Android (S23 Ultra) para el Resumen de una Reunión de 1 h

Fecha de la investigación: 2026-12-21. No se instaló ni descargó nada; solo se leyeron docs. Lo no confirmado con fuente primaria está marcado **[NO CONFIRMADO]**.

## Respuesta corta

- **Gemini Nano (AICore / ML Kit GenAI) no sirve para este caso en el S23 Ultra.** La lista oficial de dispositivos no incluye ningún Galaxy S23; lo más viejo de Samsung que aparece es el S25 (https://developers.google.com/ml-kit/genai).
- Aunque estuviera: la Summarization API solo soporta inglés, japonés y coreano (https://developers.google.com/ml-kit/genai/summarization/android) y la Prompt API tiene contexto típico de ~4.000 tokens entrada+salida (https://developers.google.com/ml-kit/genai/prompt/android/get-started). Una Reunión son 15k-30k tokens. No entra.
- **Camino viable: un modelo que la app descarga y corre con LiteRT-LM** (Apache-2.0, API Kotlin estable: https://github.com/google-ai-edge/LiteRT-LM).
- **Mejor candidato: Gemma 4 E2B (2,58 GB, Apache-2.0).** En un Galaxy S23 por CPU con LiteRT-LM: ~186 tok/s prefill y ~22,6 tok/s decode (https://pocketpal.dev/leaderboard/engines). Una Transcripción de 20k tokens tardaría ~2 min de prefill + ~30-60 s de salida, estimado por mí con esas cifras.
- **Segundo candidato: Gemma 4 E4B (3,66 GB, Apache-2.0)**: mejor español (MMMLU 76,6 vs 67,4) pero más lento y con ~3,3 GB de RAM medidos en un S26 Ultra por CPU. Sin medición en S23.
- Contexto: los archivos LiteRT-LM de Gemma 4 soportan hasta 32k de contexto (https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm). Una Reunión larga queda al límite: conviene map-reduce con trozos de ~8-12k tokens.
- Salida estructurada: LiteRT-LM tiene constrained decoding (LLGuidance, v0.21.0) pero no encontré doc Android que muestre cómo pedir un esquema JSON. llama.cpp sí lo documenta (GBNF / JSON Schema). **[NO CONFIRMADO en Android/Kotlin]** para LiteRT-LM.
- Todo es una estimación hasta probar en el teléfono real. Nadie publica benchmark de Gemma 4 en S23 Ultra exacto; la cifra viene de un S23 normal (mismo chip, Snapdragon 8 Gen 2 for Galaxy).

## Gemini Nano / AICore / ML Kit GenAI

- Gemini Nano corre en el servicio de sistema AICore; ML Kit GenAI son APIs encima (https://developer.android.com/ai/gemini-nano).
- **Dispositivos.** La página oficial lista tres versiones (Nano 2, 3, 4) y los Samsung nombrados: S25, S25+, S25 Edge, S25 Ultra, S26 (+, FE, Ultra), Tab S12+, Tab S12 Ultra, Z Flip7/8, Z Fold7/8/8 Ultra, Z TriFold. **Ningún S23 ni S24 aparece.** "La disponibilidad y versión del modelo varía según RAM, versión de OS y actualización de AICore" (https://developers.google.com/ml-kit/genai). Conclusión: S23 Ultra no soportado. (Un hilo de foro de usuarios dice lo mismo, pero es fuente débil: https://r1.community.samsung.com/t5/galaxy-s/please-enable-gemini-nano-on-supported-devices/m-p/32897076/highlight/true.)
- **Idiomas.**
  - Summarization: inglés, japonés, coreano (https://developers.google.com/ml-kit/genai/summarization/android). **Sin español.**
  - Rewriting: incluye español según búsqueda (https://developers.google.com/ml-kit/genai/rewriting/android), pero no sirve para resumir.
  - Prompt API: la doc oficial no da lista de idiomas; dice que el soporte "puede variar según el dispositivo y los modelos descargados" (https://developers.google.com/ml-kit/genai). **Español en Prompt API: [NO CONFIRMADO]**.
- **Límite de entrada.**
  - Summarization: entrada < 4000 tokens (~3000 palabras en inglés); la doc sugiere trocear en grupos de 4000 tokens, o usar la nube. Salida: 1, 2 o 3 viñetas (https://developers.google.com/ml-kit/genai/summarization/android).
  - Prompt API: entrada + salida deben caber en la ventana, "típicamente 4.000 tokens"; `getTokenLimit()` da el valor real; evitar salidas > 4K (https://developers.google.com/ml-kit/genai/prompt/android/get-started).
- **Salida estructurada.** Prompt API: sí, pero **experimental** (`@OptIn(ExperimentalGenAiApi)`), solo Kotlin, con KSP y `genai-schema` (https://developers.google.com/ml-kit/genai/prompt/android/structured-output). Beta/alpha, "sin SLA".
- Rendimiento: Google dice que la Prompt API rinde mejor en Pixel 10 (https://developer.android.com/blog/posts/ml-kit-s-prompt-api-unlock-custom-on-device-gemini-nano-experiences). Además la app debe estar en primer plano y hay cuota por app (fuente secundaria, **[NO CONFIRMADO con doc oficial]**).
- Uso futuro: si Jose cambia a un teléfono de la lista, Gemini Nano aún tendría solo ~4k tokens de contexto, así que sería map-reduce con ~10 trozos por Reunión.

## Modelos descargables

Motor recomendado: **LiteRT-LM** (Kotlin estable, GPU/NPU, Apache-2.0; https://github.com/google-ai-edge/LiteRT-LM; dependencia `com.google.ai.edge.litertlm:litertlm-android`, https://developers.google.com/edge/litert-lm/android). Alternativa: llama.cpp (binding Android de ejemplo: https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md).

Velocidades en **Galaxy S23** (Snapdragon 8 Gen 2 for Galaxy), CPU, medidas en laboratorio por PocketPal (https://pocketpal.dev/leaderboard/engines). Formato: decode tok/s / prefill tok/s. Otro modelo de teléfono = "no medido en S23".

| Modelo | Disco | RAM | Velocidad en S23 (decode / prefill) | Contexto | Español | Licencia |
|---|---|---|---|---|---|---|
| **Gemma 4 E2B** (LiteRT-LM) | 2.583 MB (https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm) | 1.733 MB CPU / 676 MB GPU, medido en S26 Ultra (misma fuente). Falta medir en S23 | LiteRT-LM CPU: **22,6 / 186**. llama.cpp CPU en Pixel 9: 11,9 / 93,5 (no S23) | 128K en el modelo (https://gemma.ai/models/gemma-4/model-card/); el archivo LiteRT-LM dice "hasta 32k" | 35+ idiomas "out of the box"; MMMLU multilingüe 67,4 (https://huggingface.co/google/gemma-4-E2B-it). Sin nota específica para español | Apache-2.0 |
| **Gemma 4 E4B** (LiteRT-LM) | 3.654 MB (https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm) | 3.283 MB CPU / 710 MB GPU en S26 Ultra (misma fuente) | S26 Ultra CPU 17,7 / 195; GPU 22,1 / 1.293. **No medido en S23** | igual que E2B (32k en archivo) | MMMLU 76,6 (fuente: E2B) | Apache-2.0 |
| **Gemma 3n E2B** (LiteRT-LM) | no indicado en la ficha; archivo `gemma-3n-E2B-it-int4.litertlm` (https://huggingface.co/google/gemma-3n-E2B-it-litert-lm) | no indicado | S24 Ultra CPU 16,1 / 110,5; GPU 15,6 / 816 (misma ficha). No medido en S23 | 32K (misma ficha) | "140+ idiomas" en entrenamiento | **Gemma Terms of Use** (no Apache): hay que dar copia de los términos y trasladar restricciones de uso (https://gemma.ai/resources/terms/) |
| **Gemma 3 1B** (LiteRT-LM) | no medido | no medido | **38,0 / 222** (LiteRT-LM); llama.cpp 22,6 / 272 | no verificado | débil (1B) **[NO CONFIRMADO]** | Gemma Terms (Gemma 3 está en el apéndice de https://gemma.ai/resources/terms/) |
| **Qwen3 1.7B** | no medido | no medido | LiteRT-LM 8,7 / 49,8; llama.cpp **20,2 / 137**; ExecuTorch 23,3 / 160 | 32.768 nativo en Qwen3-4B (https://huggingface.co/Qwen/Qwen3-4B) | "100+ idiomas", sin cifras para español | Apache-2.0 |
| **Qwen3.5 (0.8B/2B/4B/9B)**, marzo 2026 | no medido | no medido | **No encontré benchmark en S23** | 262.144 nativo (https://huggingface.co/Qwen/Qwen3.5-4B) | "201 idiomas y dialectos" (misma ficha) | Apache-2.0 |
| Llama 3.2, Phi, SmolLM | — | — | — | — | — | **[NO CONFIRMADO]**: no los investigué a fondo; no hay dato propio. Llama usa licencia propia de Meta, no Apache **[NO CONFIRMADO con fuente leída hoy]** |

Notas:
- La fila de Gemma 4 E2B en PocketPal usa un archivo "mixto 2/4/8 bit"; el archivo oficial puede rendir distinto. El mismo leaderboard avisa que las comparaciones entre motores son "indicativas".
- Con el prefill medido (186 tok/s), 20k tokens ≈ 108 s. Con GPU, en S26 Ultra E2B hace 3.808 tok/s de prefill (https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm); la GPU del S23 (Adreno 740) puede acercarse a esa mejora pero **no hay medición** **[NO CONFIRMADO]**.
- Hay un texto de LiteRT-LM v0.21.0 que menciona modelos mayores (Gemma 4 26B A4B, Qwen4-35B-A3B). No son viables en 8-12 GB de un teléfono: ficha del Qwen4 pide 16-32 GB (https://huggingface.co/litert-community).
- Calor: el decode baja con el uso sostenido (reporte de usuario en Snapdragon 7 Gen 1, fuente secundaria: https://urjalabs.in/blog/on-device-llm-benchmarks-mid-range-android). Una Reunión larga son varios minutos de carga continua.
- RAM: terceros dicen ~6 GB mínimo para E2B y ~8 GB para E4B. Google no publica mínimo de teléfono **[NO CONFIRMADO oficial]**. El S23 Ultra con 8 o 12 GB es razonable para E2B; E4B conviene probarlo en la versión de 12 GB.

## Contexto largo y salida estructurada

**Tamaño de una Reunión.** 9.000-15.000 palabras en español ≈ 15k-30k tokens (estimación del pedido, no la medí). Con el límite de 32k del archivo LiteRT-LM de Gemma 4, una Reunión larga no cabe con espacio para la salida. Además, el KV cache a 32k sube la RAM; no encontré cifra **[NO CONFIRMADO]**.

**Map-reduce sugerido** (patrón general, no sale de una fuente específica):
1. Partir la Transcripción por Hablante/pausas en trozos de ~6-10k tokens con ~500 tokens de solapamiento.
2. *Map*: por trozo, pedir JSON con Temas, Decisiones, Tareas, Pendientes y la Mención (cita corta o marca de tiempo) de cada ítem.
3. *Reduce*: unir y deduplicar los JSON (en código, no con el modelo, para no perder Menciones); luego una pasada final corta del modelo para redactar el Resumen. La entrada de la pasada final es el JSON, no la Transcripción: entra holgado.
4. Ventaja: cada trozo es un trabajo de WorkManager retomable; si la app se cierra no se pierde todo. Encaja con los Pedazos de 5 min que ya existen.
5. Opción: guardar el KV cache entre trozos (LiteRT-LM tiene "session save and restore", https://developers.googleblog.com/blazing-fast-on-device-genai-with-litert-lm/). Útil para el prompt de sistema fijo.

**Salida estructurada.**
- LiteRT-LM: el blog oficial dice que el constrained decoding "puede forzar esquemas JSON estrictos o gramáticas" (https://developers.googleblog.com/blazing-fast-on-device-genai-with-litert-lm/) y la v0.21.0 cambió el tool calling a LLGuidance (https://github.com/google-ai-edge/LiteRT-LM). La doc Android de getting-started solo muestra tools con esquema tipo OpenAPI, no un esquema de salida libre (https://developers.google.com/edge/litert-lm/android). **Cómo pedir un esquema JSON arbitrario desde Kotlin: [NO CONFIRMADO]**.
- llama.cpp: GBNF y conversión de un subconjunto de JSON Schema a gramática (https://raw.githubusercontent.com/ggerganov/llama.cpp/master/grammars/README.md). El esquema no se inyecta en el prompt, hay que describirlo en el prompt. Hay problemas de rendimiento conocidos con gramáticas (misma fuente). Hay que confirmar que el binding Android expone la gramática **[NO CONFIRMADO]**.
- Plan B sin constrained decoding: pedir JSON, validar, y reintentar o reparar. Más barato de probar primero.

## Licencias

- **Gemma 4: Apache-2.0** (https://gemma.ai/models/gemma-4/model-card/; el repo litert-community "no está gated" y es Apache-2.0: https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm). Se puede descargar desde la app sin aceptar términos propios. Texto: https://gemma.ai/resources/apache-2/. Pide conservar licencia y avisos.
- **Gemma 3 / 3n: Gemma Terms of Use.** Redistribución permitida si se entrega copia de los términos y se pasan al usuario las restricciones de la Prohibited Use Policy; Google no reclama derechos sobre las salidas (https://gemma.ai/resources/terms/). La ficha de Hugging Face de Gemma 3n exige aceptar la licencia para descargar (https://huggingface.co/google/gemma-3n-E2B-it-litert-lm). Más fricción que Gemma 4.
- **Qwen3 / Qwen3.5: Apache-2.0** según las etiquetas de las fichas (https://huggingface.co/Qwen/Qwen3-4B, https://huggingface.co/Qwen/Qwen3.5-4B). No leí términos adicionales.
- **LiteRT-LM:** Apache-2.0 (https://github.com/google-ai-edge/LiteRT-LM). **llama.cpp:** licencia **[NO CONFIRMADO]** (no la abrí).
- Gemini Nano: aplican los "ML Kit GenAI API Additional Terms of Service" (https://developers.google.com/ml-kit/genai-terms); el desarrollador es responsable de la seguridad de su app (https://developer.android.com/ai/gemini-nano).
- Hosting del modelo: **[NO CONFIRMADO]** si Hugging Face limita descargas masivas desde una app; para un uso personal de un teléfono no es un problema práctico. El repo del proyecto es público: nunca meter tokens de Hugging Face en el repo.

## Candidatos recomendados para probar en el teléfono

1. **Gemma 4 E2B, LiteRT-LM, backend CPU y luego GPU.** Es el único con (a) licencia Apache-2.0, (b) medición en un S23 real (22,6 decode / 186 prefill), (c) archivo oficial de 2,58 GB, (d) motor con API Kotlin estable. Medir: tiempo de prefill con 8k, 16k y 30k tokens reales de una Transcripción en español; RAM pico; temperatura; calidad del JSON.
2. **Gemma 4 E4B, mismo motor**, para comparar calidad en español contra E2B (MMMLU +9 puntos). Probar en la versión de 12 GB. Si el tiempo y el calor son aceptables, es la mejor calidad.
3. (Opcional, comparación de motor) **Qwen3.5-4B con llama.cpp** + GBNF si LiteRT-LM no ofrece salida estructurada. Sin medición en S23; riesgo mayor.

## Dudas abiertas

- ¿Gemini Nano en el S23 Ultra? Según la lista oficial, no. No existe una página oficial que diga "S23 no soportado"; es ausencia en la lista. La URL de la lista de dispositivos por API no la pude abrir (404 en https://developers.google.com/ml-kit/genai/prompt/android/devices); la lista que cité es la de https://developers.google.com/ml-kit/genai.
- Rendimiento real de Gemma 4 E2B/E4B en el S23 Ultra con 20k+ tokens (KV cache, calor, tiempo total).
- Si el S23 corre Gemma 4 por GPU (OpenCL) con las velocidades del S26 Ultra. Sin dato.
- Calidad real en español para resumen con Hablantes: ningún benchmark específico. Hay que evaluar con 3-5 Reuniones reales.
- Cómo pedir constrained decoding/esquema JSON en la API Kotlin de LiteRT-LM.
- Límite real de contexto: ¿"hasta 32k" es duro en el archivo `.litertlm` o configurable (ficha dice que el modelo web llega a 128k)?
- Llama 3.2, Phi-4, SmolLM: sin datos propios.
- Descarga: tamaño (2,6-3,7 GB) obliga a pedir Wi-Fi y a manejar descarga reanudable.

## Preguntas nuevas para tickets

1. Spike: correr Gemma 4 E2B con LiteRT-LM en el S23 Ultra con una Transcripción real de 1 h; reportar prefill, decode, RAM, temperatura.
2. Spike: comparar E2B vs E4B en calidad de Resumen en español (Temas, Decisiones, Tareas, Pendientes) con 3 Reuniones.
3. Decisión: ¿local reemplaza a Claude o es un modo alternativo? (interfaz de "Resumidor" con dos adaptadores; el toggle Local/Cloud del pedido de Jose).
4. Diseño: map-reduce con trabajos de WorkManager retomables; formato JSON intermedio con Menciones.
5. Diseño: pantalla de descarga del modelo (tamaño, Wi-Fi, reanudar, borrar), y qué pasa si el teléfono tiene poca RAM libre.
6. Verificar si se puede pedir JSON con esquema en LiteRT-LM Kotlin; si no, validar y reintentar.
7. Decisión: ¿mantener la transcripción en ElevenLabs (nube) y solo local el Resumen? Esta investigación solo cubre el Resumen; la transcripción local (ASR) no se investigó.

## Fuentes

- https://developers.google.com/ml-kit/genai (lista de dispositivos, versiones Nano)
- https://developers.google.com/ml-kit/genai/summarization/android
- https://developers.google.com/ml-kit/genai/prompt/android
- https://developers.google.com/ml-kit/genai/prompt/android/get-started
- https://developers.google.com/ml-kit/genai/prompt/android/structured-output
- https://developers.google.com/ml-kit/genai/rewriting/android
- https://developers.google.com/ml-kit/genai-terms
- https://developer.android.com/ai/gemini-nano
- https://developer.android.com/blog/posts/ml-kit-s-prompt-api-unlock-custom-on-device-gemini-nano-experiences
- https://github.com/google-ai-edge/LiteRT-LM
- https://developers.google.com/edge/litert-lm/android
- https://developers.googleblog.com/blazing-fast-on-device-genai-with-litert-lm/
- https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm
- https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm
- https://huggingface.co/litert-community
- https://huggingface.co/google/gemma-4-E2B-it
- https://gemma.ai/models/gemma-4/model-card/
- https://gemma.ai/resources/terms/
- https://gemma.ai/resources/apache-2/
- https://huggingface.co/google/gemma-3n-E2B-it-litert-lm
- https://pocketpal.dev/leaderboard/engines
- https://huggingface.co/Qwen/Qwen3-4B
- https://huggingface.co/Qwen/Qwen3.5-4B
- https://raw.githubusercontent.com/ggerganov/llama.cpp/master/grammars/README.md
- https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md
- https://urjalabs.in/blog/on-device-llm-benchmarks-mid-range-android (secundaria)
- https://r1.community.samsung.com/t5/galaxy-s/please-enable-gemini-nano-on-supported-devices/m-p/32897076/highlight/true (foro de usuarios, débil)
