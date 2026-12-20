# Revisión de UI: dónde la app se aleja de `pantallas.html` y qué UX falla

Responde el issue #18. Se compiló el APK debug de `main` (commit `1e9cf31`), se instaló en el emulador `Medium_Phone_API_36.1` (Android 16, API 36) y se recorrió cada pantalla en modo claro y oscuro (`adb shell cmd uimode night yes/no`). Se comparó cada captura con `design/pantallas.html` y `DESIGN.md`.

## Resumen

La app respeta la paleta, la letra y el tono del texto. Las diferencias grandes son de estructura, no de estilo:

1. **La Reunión no tiene pestañas.** Resumen y Transcripción van en una sola columna larga. El diseño tiene dos pestañas con trazo de fibrón.
2. **La Lista es plana.** No agrupa por fecha y la fila no muestra las cuentas del Resumen. Las filas con error son muy altas y repiten «Ir a Ajustes».
3. **El procesamiento no muestra el paso actual.** El paso en curso y el pendiente se ven iguales, y un paso terminado conserva el nombre en gerundio.
4. **Ajustes está incompleto.** Faltan Apariencia (Tema) y Acerca de (Versión), y los campos de clave no siguen el diseño.
5. **Grabando es pobre.** Falta el medidor de nivel y «Guardado hace N s».
6. **Los imanes de los Hablantes no son coherentes.** En Tareas son azules (tinta de Tareas) y en la Transcripción llevan número. El diseño usa el color del Hablante y la inicial en los dos lugares.

Severidad: **Alta** = el usuario no entiende el estado o falta una pieza clave del diseño. **Media** = se aleja del diseño de forma visible o molesta. **Baja** = detalle visual o de texto.

## Cómo se hicieron las capturas

- Las claves quedaron vacías. No se cargó ninguna clave real.
- Las Reuniones con Resumen y Transcripción se cargaron a mano en la base Room del emulador (`run-as` + `sqlite3`). Los textos son ficticios.
- Todas las Reuniones cargadas apuntan a la misma Grabación de prueba de 1:12. Por eso el reproductor dice «0:00 / 1:12» aunque la Reunión diga 47:12. No es un error de la app.
- Los estados «Transcribiendo», «Resumiendo» y «Esperando internet» se capturaron con el modo avión prendido. Sin modo avión, WorkManager corre enseguida y la Reunión pasa a «Con error» porque falta la clave.
- No hay captura de «Transcripción» como pantalla aparte porque la app no tiene esa pestaña (ver Reunión).

Capturas en `research/capturas-antes/`, con sufijo `-claro` y `-oscuro`.

## Lista

| # | Diferencia o problema | Severidad | Diseño | App |
|---|---|---|---|---|
| L1 | No agrupa por fecha. El diseño tiene «Hoy», «Esta semana» y el mes. La decisión del mapa (#17) es Hoy, Esta semana, Antes. | Alta | `pantallas.html` L133-L144 | `14-lista-con-datos-*` |
| L2 | La fila de una Reunión lista no muestra las cuentas por parte del Resumen (barritas de 14×5 dp con «2 Decisiones · 3 Tareas · 1 Pendientes»). Solo hay título, fecha y duración. | Alta | L139; `DESIGN.md` L299 | `14-lista-con-datos-*` |
| L3 | La fila con error ocupa el doble de alto: texto de error, chip, y una fila de botones «Ir a Ajustes» y «Reintentar». El diseño solo muestra «Reintentar». Con varias Reuniones con error, la Lista es casi toda rojo y botones. | Media | L140 | `08-lista-con-error-*`, `14b-lista-con-datos-fin-claro` |
| L4 | «Ir a Ajustes» aparece hasta tres veces en la misma pantalla (aviso de arriba y cada fila con error). | Media | — | `14-lista-con-datos-claro` |
| L5 | El aviso «Faltan las claves…» queda fijo arriba y no se va al hacer scroll. Come ~90 dp en todas las visitas. El diseño pone las claves en la pantalla de primer uso, no en un aviso permanente. | Media | L125-L129 | `01-lista-vacia-*` |
| L6 | La barra de progreso es la misma en «Transcribiendo», «Resumiendo» y «Esperando internet», y se anima en los tres. Con «Esperando internet» no pasa nada, pero la barra sugiere que sí. El diseño muestra barra solo en «Transcribiendo». | Media | L137, L141 | `23-lista-procesando-*` |
| L7 | «Transcribiendo» y «Resumiendo» usan el mismo ícono (`graphic_eq`). | Baja | L137 | `23-lista-procesando-claro` |
| L8 | La Reunión sin voz (Lista, sin Resumen) se ve igual que una Reunión con Resumen. El diseño dice «Sin Resumen: no se detectó voz.» en la fila. | Media | L143 | `14-lista-con-datos-*` («jue 10 dic · 0:45») |
| L9 | La fila de la Reunión que se está grabando no tiene el chip rojo con el tiempo («12:04»). Solo un punto rojo. | Media | L136 | `06-lista-grabando-*` |
| L10 | La fila no muestra la hora de inicio. El diseño usa «10:05 · grabando» y «hoy · 08:30». La app solo pone el día. | Baja | L136-L137 | `14-lista-con-datos-*` |
| L11 | El botón «Grabar» tapa el final de la última fila al llegar al fondo. Falta espacio abajo de la lista. | Baja | `DESIGN.md` L268, L293 | `14b-lista-con-datos-fin-*` |
| L12 | El diseño tiene un ícono de menú a la izquierda de «Reuniones». La app no. No está claro a dónde lleva en el diseño. | Baja | barra superior de la Lista | `01-lista-vacia-claro` |
| L13 | No hay sección de Tareas abiertas ni búsqueda. Ya están decididas en #17; se anotan para que la spec las incluya. | — | #17 | — |

## Primer uso y permisos

| # | Diferencia o problema | Severidad | Diseño | App |
|---|---|---|---|---|
| P1 | El diseño tiene una pantalla «Antes de grabar» con tres filas (Micrófono, Notificaciones, Claves), cada una con su botón. La app muestra un diálogo con dos filas al tocar «Grabar», y las claves van en el aviso de la Lista. | Media | L125-L129 | `02-dialogo-permisos-*` |
| P2 | Si el usuario niega el micrófono, solo aparece un snackbar. No hay camino a los ajustes del sistema (según `MainActivity.kt`, launcher de permisos). | Media | — | código |

## Grabando y Pausada

| # | Diferencia o problema | Severidad | Diseño | App |
|---|---|---|---|---|
| G1 | Falta el medidor de nivel (las barras bajo el tiempo). Sin él, el usuario no sabe si el micrófono capta algo. | Alta | L145-L151 | `04-grabando-*` |
| G2 | Falta «Guardado hace 8 s». Es la señal de que los Pedazos se guardan y que no se pierde audio. | Media | L148-L149 | `04-grabando-*` |
| G3 | Los botones van apilados a lo ancho (Pausar contorneado arriba, Terminar abajo). El diseño los pone lado a lado, con Pausar tonal. | Baja | L150 | `04-grabando-*` |
| G4 | En oscuro, «Terminar» lleva texto blanco sobre `#F2675B`. El contraste es bajo (≈3:1). | Media | `DESIGN.md` L37, L289 | `04-grabando-oscuro` |
| G5 | La pantalla Pausada muestra el mismo texto de «Podés apagar la pantalla…». El diseño muestra «Se pausó por una llamada. Sigue sola al cortar.» cuando la pausa es por llamada (no se pudo probar una llamada en el emulador; la pausa manual no tiene texto propio). | Baja | L152-L158 | `05-pausada-*` |
| G6 | Una vez el cronómetro mostró 0:19 cuando la Grabación terminó con 1:12. No se pudo repetir: en una segunda prueba con pausa, el cronómetro y la duración guardada coincidieron. Vale vigilarlo. | Baja | — | — |

## Notificación

| # | Diferencia o problema | Severidad | Diseño | App |
|---|---|---|---|---|
| N1 | El título es «Grabando» con el cronómetro del sistema al costado. El diseño dice «Grabando · 12:04». Plegada no muestra acciones (es lo normal en Android). | Baja | L197-L199 | `07-notificacion-claro` |

## Reunión: Resumen y Transcripción

| # | Diferencia o problema | Severidad | Diseño | App |
|---|---|---|---|---|
| R1 | No hay pestañas Resumen / Transcripción. Todo va en una columna. Para llegar a un Segmento hay que pasar todo el Resumen, y no hay forma de volver rápido arriba. | Alta | L159-L173; `DESIGN.md` L284 (indicador 64×7 dp) | `15-reunion-resumen-*`, `15b-…-abajo-*` |
| R2 | Falta la cabecera de la Transcripción sobre el riel («12:40 – 15:10 · Marta, Juan, Hablante 3»). | Media | L167; `DESIGN.md` L305 | `15b-reunion-resumen-abajo-*` |
| R3 | Los imanes de Tareas usan la tinta de Tareas (azul) para todos. El diseño usa el color del Hablante (`--h1`, `--h2`, `--h3`). Marta es azul en Tareas y ámbar en la Transcripción. | Media | L162 (`class="mag" style="--m:var(--h1)"`) | `15-reunion-resumen-claro` |
| R4 | Los imanes de la Transcripción muestran el número del Hablante («1», «2»). El diseño muestra la inicial («M», «J», «H»). | Baja | L168-L171 | `15b-reunion-resumen-abajo-*` |
| R5 | La Tarea sin responsable lleva un círculo gris vacío. Parece una casilla para marcar como hecha. | Media | L162 (usa «Hablante 3») | `15-reunion-resumen-claro` |
| R6 | Cada Segmento repite «Cambiar nombre» con lápiz, aunque el Hablante ya tenga nombre. Mucho ruido visual. El diseño muestra «Ponerle nombre» solo en el Hablante sin nombre, en tinta de Tareas. | Media | L171; `DESIGN.md` L305 | `15b-reunion-resumen-abajo-*` |
| R7 | Los ítems de Decisiones, Pendientes y Temas llevan una viñeta de color. El diseño no usa viñetas: el color está solo en el trazo de la sección. | Baja | L161-L164 | `15-reunion-resumen-*` |
| R8 | El texto compartido ordena Temas, Decisiones, Tareas, Pendientes. La pantalla ordena Decisiones, Tareas, Pendientes, Temas. | Baja | — | `20-compartir-oscuro` |
| R9 | Una Reunión sin voz solo dice «No se detectó voz en la Grabación. La Transcripción quedó vacía.» en texto gris, sin ícono ni acción. | Baja | L143 | `27-reunion-sin-voz-*` |
| R10 | Si se borró la Grabación, el reproductor desaparece sin aviso. No queda dicho que la Grabación se borró. | Baja | — | `22-reunion-sin-grabacion-*` |
| R11 | Al abrir «Ajustes» desde una Reunión con error, «Volver» lleva a la Lista y no a la Reunión (según `MainActivity.kt`, `onAjustes`). | Media | — | código |
| R12 | No hay sección de estadísticas (Costo y tiempo por Hablante). Es la spec #16; se anota para el diseño. | — | #16 | — |

## Reproductor

| # | Diferencia o problema | Severidad | Diseño | App |
|---|---|---|---|---|
| A1 | El botón de reproducir es un ícono suelto. El diseño usa un círculo relleno de 48 dp. | Media | L165; `DESIGN.md` L311 | `18-reproductor-*` |
| A2 | La barra es el Slider de Material 3 Expressive: pulgar vertical grueso y un punto al final. El diseño pide barra de 4 dp con pulgar redondo de 16 dp. | Media | `DESIGN.md` L311 | `18-reproductor-*` |
| A3 | El Segmento que suena no se marca en la Transcripción. | Media | L167 (franja) | `18-reproductor-claro` |
| A4 | Al cambiar el tema del sistema, la reproducción se corta y vuelve a 0:00, y el scroll vuelve arriba. Pasa con cualquier cambio de configuración (también al girar). | Media | — | `18-reproductor-oscuro` |

## Procesamiento y error

| # | Diferencia o problema | Severidad | Diseño | App |
|---|---|---|---|---|
| E1 | El paso en curso se ve igual que el pendiente (círculo vacío). El diseño marca el actual con un anillo de progreso. | Alta | L184 | `26-reunion-transcribiendo-*` |
| E2 | Un paso terminado conserva el nombre y la descripción del paso en curso: «Transcribiendo · Separando lo que dijo cada Hablante» con tilde. El diseño dice «Transcripción lista · 4 Hablantes». | Media | L187 | `25-reunion-resumiendo-*`, `21-reunion-error-resumen-*` |
| E3 | Los pasos hechos usan tilde contorneada en tinta. El diseño usa círculo relleno (verde, ver la deriva anotada en `DESIGN.md` L335). | Baja | L184, L187 | `24-…`, `25-…` |
| E4 | La nota «Podés cerrar la app…» está cortada («…se procesa igual.»). Falta «y te avisamos cuando esté lista», y el ícono de info. | Baja | L185 | `24-reunion-esperando-internet-*` |
| E5 | En «Esperando internet» solo hay dos pasos; «Resumiendo» desaparece. | Baja | — | `24-reunion-esperando-internet-*` |
| E6 | «Reintentar» se ofrece aunque falte la clave. Al tocarlo vuelve a fallar igual. Con la clave faltante, lo útil es solo «Ir a Ajustes». | Media | L188 | `09-reunion-con-error-*`, `08-lista-con-error-*` |
| E7 | La caja de error no lleva el ícono `key_off` del diseño. | Baja | L188 | `09-reunion-con-error-*` |

## Ajustes

| # | Diferencia o problema | Severidad | Diseño | App |
|---|---|---|---|---|
| S1 | Falta la sección «Apariencia» con el selector de Tema (Sistema, Claro, Oscuro). Ya decidido en #17. | Alta | L189-L196 | `13-ajustes-*` |
| S2 | Falta «Acerca de» con la versión. | Baja | L189-L196 | `13-ajustes-*` |
| S3 | No hay etiquetas de sección (CLAVES, APARIENCIA, ACERCA DE) con el trazo. | Baja | L189-L196; `DESIGN.md` L259 | `13-ajustes-*` |
| S4 | Cada clave tiene un campo más dos botones «Guardar» y «Probar» deshabilitados. El diseño usa un campo con ícono de llave y una acción dentro («Pegar» o «Cambiar»). Con la clave guardada muestra «••••3f9a» y «Guardada». | Media | L190-L193 | `13-ajustes-*` |
| S5 | «Falta la clave» va como texto rojo arriba del campo, sin borde rojo en el campo. El diseño pone borde rojo de 2 dp y el texto abajo: «Falta la clave. Sin ella no se hace el Resumen.» | Baja | L193; `DESIGN.md` L308 | `13-ajustes-*` |
| S6 | El texto de arriba no dice que las claves no salen del teléfono («No se mandan a ningún otro lado»). | Baja | L190 | `13-ajustes-*` |

## Diálogos

| # | Diferencia o problema | Severidad | Diseño | App |
|---|---|---|---|---|
| D1 | «Ponerle nombre» es un diálogo centrado. El diseño es una hoja inferior con asa, imán del Hablante y «Guardar» relleno. | Media | L181-L182; `DESIGN.md` L314 | `17-hoja-nombre-hablante-*` |
| D2 | En «Ponerle nombre» y «Cambiar título», el campo no toma el foco ni abre el teclado. Hay que tocar el campo. | Media | L182 (campo con foco) | `11-dialogo-titulo-*`, `17-…` |
| D3 | «Cambiar título» abre vacío cuando la Reunión no tiene título. Podría proponer el título sugerido o la fecha. | Baja | — | `11-dialogo-titulo-*` |
| D4 | En oscuro, el menú «Más opciones» casi no se distingue del fondo y queda encima del chip «Con error». | Baja | — | `10-menu-reunion-oscuro` |
| D5 | El diálogo «¿Descartás la Grabación?» aparece sobre la Lista, y la fila nueva ya está en la Lista (con «Esperando internet») antes de que el usuario elija. | Baja | — | `28-dialogo-descartar-*` |
| D6 | «Borrar Reunión» y «Descartar» usan rojo con texto, como pide `DESIGN.md` L240. Sin problemas. | — | — | `12-dialogo-borrar-*` |

## Lo que está bien

- Paleta clara y oscura, tintas por parte del Resumen y trazos de sección coinciden con `DESIGN.md` L5-L46.
- Sin sombras en filas ni tarjetas, sin Dynamic Color.
- Estado vacío de la Lista igual al diseño (texto y trazo).
- Caja de error de la Reunión con texto y acciones como el diseño (L186-L188).
- Textos en español rioplatense y vocabulario del glosario (Reunión, Grabación, Hablante, Resumen).

## Fuentes

- `design/pantallas.html` (líneas citadas como L…) y `DESIGN.md` (líneas citadas como `DESIGN.md` L…), en el commit `1e9cf31`.
- Código: `app/src/main/java/app/reuniones/MainActivity.kt`, `ui/lista/ListaScreen.kt`, `ui/reunion/ReunionScreen.kt`, `ui/ajustes/AjustesScreen.kt`, `reuniones/Reuniones.kt` (`DURACION_MINIMA` = 30 s, `tiempoGrabado()`).
- Capturas: `research/capturas-antes/`, emulador `Medium_Phone_API_36.1`, 1080×2400.
- Decisiones previas: issue #17 (selector de tema, agrupar por fecha, Tareas abiertas, fila con más info, búsqueda) e issue #16 (estadísticas).
