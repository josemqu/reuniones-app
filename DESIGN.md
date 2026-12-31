---
name: Reuniones
description: Pizarra de oficina. El Resumen es lo que queda escrito en la pizarra cuando todos se van.
colors:
  bg-light: "#F6F7F4"
  surface-light: "#FFFFFF"
  rail-light: "#ECEEE9"
  ink-light: "#1E2226"
  ink-2-light: "#4F565C"
  divider-light: "#E1E4DE"
  on-ink-light: "#F6F7F4"
  ink-temas-light: "#1E2226"
  ink-decisiones-light: "#17693F"
  ink-tareas-light: "#1F4FB8"
  ink-pendientes-light: "#B82A24"
  recording-light: "#BC2A22"
  error-container-light: "#FBE9E7"
  ok-container-light: "#E3F0E7"
  chip-light: "#ECEEE9"
  shade-light: "#E4E7E2"
  notification-light: "#FFFFFF"
  magnet-1-light: "#8A6508"
  magnet-2-light: "#6B4FA3"
  magnet-3-light: "#1A6F8C"
  magnet-4-light: "#A8336E"
  bg-dark: "#1C2622"
  surface-dark: "#222D29"
  rail-dark: "#27332E"
  ink-dark: "#E9ECE6"
  ink-2-dark: "#B4BEB8"
  divider-dark: "#33413B"
  on-ink-dark: "#1C2622"
  ink-temas-dark: "#E9ECE6"
  ink-decisiones-dark: "#8BD9A7"
  ink-tareas-dark: "#A6C0F7"
  ink-pendientes-dark: "#F7A095"
  recording-dark: "#F68A7F"
  error-container-dark: "#3A2925"
  ok-container-dark: "#25382D"
  chip-dark: "#2C3934"
  shade-dark: "#121917"
  notification-dark: "#26302C"
  magnet-1-dark: "#E2B84A"
  magnet-2-dark: "#B39AE6"
  magnet-3-dark: "#6CC3E0"
  magnet-4-dark: "#E07AAE"
typography:
  timer:
    fontFamily: "Roboto Flex, sans-serif"
    fontSize: "88px"
    fontWeight: 300
    lineHeight: 1
    letterSpacing: "-0.02em"
    fontVariation: "wdth 75"
  headline-large:
    fontFamily: "Roboto Flex, sans-serif"
    fontSize: "26px"
    fontWeight: 800
    lineHeight: 1.15
    letterSpacing: "-0.015em"
    fontVariation: "wdth 80"
  headline-medium:
    fontFamily: "Roboto Flex, sans-serif"
    fontSize: "24px"
    fontWeight: 800
    fontVariation: "wdth 82"
  title-large:
    fontFamily: "Roboto Flex, sans-serif"
    fontSize: "21px"
    fontWeight: 750
    letterSpacing: "-0.01em"
    fontVariation: "wdth 82"
  title-medium:
    fontFamily: "Roboto Flex, sans-serif"
    fontSize: "16px"
    fontWeight: 620
  body-large:
    fontFamily: "Roboto Flex, sans-serif"
    fontSize: "16px"
    fontWeight: 400
    lineHeight: 1.45
  body-medium:
    fontFamily: "Roboto Flex, sans-serif"
    fontSize: "14px"
    fontWeight: 400
    lineHeight: 1.45
  label-large:
    fontFamily: "Roboto Flex, sans-serif"
    fontSize: "16px"
    fontWeight: 650
  label-medium:
    fontFamily: "Roboto Flex, sans-serif"
    fontSize: "14px"
    fontWeight: 650
  label-small:
    fontFamily: "Roboto Flex, sans-serif"
    fontSize: "13px"
    fontWeight: 600
  section-label:
    fontFamily: "Roboto Flex, sans-serif"
    fontSize: "14px"
    fontWeight: 800
    letterSpacing: "0.07em"
    fontVariation: "wdth 80"
rounded:
  xs: "8px"
  sm: "12px"
  md: "16px"
  lg: "24px"
  xl: "28px"
  full: "999px"
spacing:
  unit: "4px"
  sm: "8px"
  md: "12px"
  lg: "16px"
  screen-edge: "20px"
  touch: "48px"
components:
  button-fill-ink:
    backgroundColor: "{colors.ink-light}"
    textColor: "{colors.on-ink-light}"
    typography: "{typography.label-large}"
    rounded: "{rounded.md}"
    height: "56px"
  button-fill-recording:
    backgroundColor: "{colors.recording-light}"
    textColor: "#FFFFFF"
    typography: "{typography.label-large}"
    rounded: "{rounded.md}"
    height: "56px"
  button-tonal:
    backgroundColor: "{colors.rail-light}"
    textColor: "{colors.ink-light}"
    typography: "{typography.label-large}"
    rounded: "{rounded.md}"
    height: "56px"
  fab-extended:
    backgroundColor: "{colors.ink-light}"
    textColor: "{colors.on-ink-light}"
    typography: "{typography.label-large}"
    rounded: "{rounded.md}"
    height: "56px"
  chip-state:
    backgroundColor: "{colors.chip-light}"
    textColor: "{colors.ink-2-light}"
    typography: "{typography.label-small}"
    rounded: "{rounded.xs}"
    height: "28px"
  chip-state-error:
    backgroundColor: "{colors.error-container-light}"
    textColor: "{colors.ink-pendientes-light}"
  field:
    backgroundColor: "{colors.surface-light}"
    textColor: "{colors.ink-light}"
    rounded: "{rounded.sm}"
    height: "56px"
  list-row:
    backgroundColor: "{colors.bg-light}"
    textColor: "{colors.ink-light}"
    padding: "12px 20px 12px 12px"
    height: "96px"
  speaker-magnet:
    backgroundColor: "{colors.magnet-1-light}"
    textColor: "#FFFFFF"
    rounded: "{rounded.full}"
    size: "30px"
  bottom-sheet:
    backgroundColor: "{colors.bg-light}"
    rounded: "{rounded.xl}"
  notification:
    backgroundColor: "{colors.notification-light}"
    rounded: "{rounded.lg}"
---

# Sistema de diseño: Reuniones

Fuente de verdad: `design/pantallas.html` (tablero de pantallas, claro y oscuro). La app Compose todavía no existe; cuando exista, este archivo se vuelve a derivar del código.

## Overview

**Creative North Star: "La pizarra de oficina"**

El Resumen es lo que queda escrito en la pizarra cuando todos se van. Claro: esmalte de pizarra blanca con tinta de fibrón. Oscuro: pizarrón verde con tiza. La interfaz es quieta y de lectura: se usa después de la Reunión, no durante. Sobre la pizarra hay papeles rasgados a mano, y los controles tienen un volumen suave.

Cada parte del Resumen tiene una tinta fija (Temas, Decisiones, Tareas, Pendientes). Los Hablantes son imanes redondos con su inicial, en una paleta aparte. No hay tarjetas genéricas con sombra: las filas se separan con divisores de 1 dp y las partes, con papeles rasgados. Roboto Flex da títulos angostos y pesados, cuerpo normal y números tabulares. Se rechaza la grabadora Material genérica de tarjetas tonales violetas.

**Key Characteristics:**
- Fondo plano de pizarra; la jerarquía sale de la tinta, el peso y los divisores. La profundidad sale de dos cosas: papeles rasgados y volumen en los controles.
- Una tinta por parte del Resumen, la misma en claro y oscuro (con su variante de tiza).
- Imanes de Hablante con inicial, en una paleta que no repite las tintas del Resumen.
- Rojo = pide atención (grabando, error, Pendientes), siempre con ícono o texto.
- Grilla de 4 dp; bordes de pantalla a 20 dp; áreas táctiles de 48 dp.

## Colors

Dos esquemas completos (claro y oscuro), ambos de primera clase. Neutros verde-grisáceos; la tinta de texto es casi negra (claro) o crema de tiza (oscuro).

### Primary
- **Tinta de fibrón** (claro `#1E2226` / oscuro `#E9ECE6`): texto principal, botones rellenos, FAB, botón de reproducir, indicador de pestaña, progreso. Es el único énfasis de la interfaz.

### Neutral
- **Esmalte de pizarra** (`#F6F7F4` / `#1C2622`): fondo de pantalla.
- **Superficie** (`#FFFFFF` / `#222D29`): campos de texto.
- **Riel** (`#ECEEE9` / `#27332E`): reproductor, barra de palabras guía, botones tonales, chips de estado.
- **Tinta secundaria** (`#4F565C` / `#B4BEB8`): metadatos, subtítulos, etiquetas, aviso de "guardado".
- **Divisor** (`#E1E4DE` / `#33413B`): líneas de 1 dp entre filas, contorno de campos.

### Tintas del Resumen (un código por dimensión)
- **Temas**: igual que la tinta principal (`#1E2226` / `#E9ECE6`).
- **Decisiones**: verde (`#17693F` / `#8BD9A7`). El verde está reservado para esta parte.
- **Tareas**: azul (`#1F4FB8` / `#A6C0F7`). También acciones de texto y "poner nombre".
- **Pendientes**: rojo (`#B82A24` / `#F7A095`). También error.
- **Grabando**: rojo de grabación (`#BC2A22` / `#F68A7F`), para el punto, el estado y el botón Terminar.
- **Sobre rojo** (`sobreGrabando`, `sobrePendientes`): blanco en claro y `#1C2622` en oscuro. Texto e ícono sobre un relleno rojo (botón Terminar, paso con fallo). En oscuro el rojo es claro y el blanco no se lee.

### Imanes de Hablante
Cuatro colores en el CSS: ámbar (`#8A6508` / `#E2B84A`), violeta (`#6B4FA3` / `#B39AE6`), turquesa (`#1A6F8C` / `#6CC3E0`), magenta (`#A8336E` / `#E07AAE`). La pantalla usa tres; el cuarto está definido sin uso. La inicial es blanca en claro y `#1C2622` en oscuro.

### Mapa a roles Material 3
| Rol M3 | Token |
|---|---|
| background / surface | esmalte de pizarra |
| surfaceContainerLowest (campos) | superficie |
| surfaceContainer (reproductor, tonal, chips) | riel |
| onSurface / onBackground | tinta |
| onSurfaceVariant | tinta secundaria |
| outlineVariant / outline | divisor |
| primary / onPrimary | tinta / on-ink |
| error / onError | tinta Pendientes / sobre Pendientes |
| errorContainer | error-container |
| secondary | tinta Decisiones |
| tertiary | tinta Tareas |
| scrim | `#0A0F0C` al 45 % |

Las tintas de las partes, la paleta de imanes, `recording`, `okContainer` y `shade` no existen en M3: van como extensión del tema (`ReunionesColors` por `CompositionLocal`). Dynamic Color no se usa: el mundo es fijo.

### Named Rules
**La regla de una tinta por parte.** Temas, Decisiones, Tareas y Pendientes tienen cada una su tinta, y no cambia entre pantallas. Una tinta nunca se reutiliza para otra cosa.

**La regla de la franja.** Cada parte tiene también un fondo suave, que llena un papel (o una franja, en la Lista) de borde a borde. Claro / oscuro: Temas `#F6E8A6` / `#4D4519`, Decisiones `#D3EEDC` / `#1F4A33`, Tareas `#D8E4FC` / `#263C68`, Pendientes `#FBDCD6` / `#5B2C28`. El texto va en tinta y el título en la tinta de la parte. El fondo de Temas también marca una Grabación en pausa y la frase que suena en la Transcripción; el de Pendientes, una Grabación en curso en la Lista.

**La regla del rojo.** Rojo significa atención (grabando, error, Pendientes) y siempre va con ícono o texto. No es decoración.

## Typography

**Familia:** Roboto Flex (variable, ejes de peso y ancho), con `system-ui` de respaldo. Íconos: Material Symbols Rounded, 24 dp, relleno 0, peso 400. Todos los números son tabulares (`tnum`).

**Carácter:** títulos angostos (ancho 75–82 %) y muy pesados (750–800), como letras de fibrón; cuerpo normal en 16 y metadatos en 14.

### Hierarchy (valores del CSS, a pasar a sp)
- **Timer** (300, 88, lh 1, ancho 75 %): cronómetro de Grabando. Escala propia.
- **Headline Large** (800, 26, lh 1.15, ancho 80 %): título de Reunión y primer uso.
- **Headline Medium** (800, 24, ancho 82 %): título de Ajustes y de «Antes de grabar». El estado vacío, las hojas y las preguntas usan Headline Small.
- **Title Large** (750, 21, ancho 82 %): título de la barra superior.
- **Title Medium** (620, 16): título de fila de la Lista.
- **Body Large** (400, 16, lh 1.4–1.5): Resumen y Transcripción.
- **Body Medium** (400, 14, lh 1.45, tinta secundaria): metadatos, subtítulos.
- **Label Large** (650, 16): botones y FAB.
- **Label Medium** (650, 14): botones pequeños y etiquetas de campo; pestañas a 15.
- **Label Small** (600, 13): chips, horas, palabras guía.
- **Section Label** (800, 14, ancho 80 %, mayúsculas, +0.07em): título de cada parte del Resumen, junto a su trazo.

### Named Rules
**La regla de los números tabulares.** Duración, fecha, hora y cuenta de Tareas usan cifras tabulares siempre.

## Layout

Pantalla móvil de referencia 390×844 dp. Borde horizontal de 20 dp; filas con padding 12 dp / 20 dp y alto mínimo de 72 dp. Barra superior de 56 dp. Unidad de 4 dp. Una sola columna de lectura; en pantallas anchas el contenido se limita a una columna centrada, porque no hay destinos de nivel superior.

Pantalla Reunión: barra superior; título; fila fecha · duración · chip de estado; pestañas Resumen / Transcripción; contenido; reproductor fijo abajo. La Lista tiene una barra de vidrio flotante, centrada abajo, con «Cargar audio» y «Grabar».

## Elevation & Depth

La base es plana: tres capas tonales (fondo, riel, superficie) y divisores de 1 dp. Encima hay tres recursos, y solo tres:

- **Papel rasgado** (`Papel.kt`): un borde irregular, con una fibra clara de unos 3 dp que asoma y una sombra suave. La misma semilla da siempre el mismo borde. Lo usan el final del header, las partes del Resumen, «Tareas abiertas», Grabando, los estados (vacía, procesando, sin transcribir, con error), el encabezado de Ajustes y de «Antes de grabar», las hojas inferiores y las preguntas. La sombra del header crece en los primeros 60 dp de desplazamiento.
- **Volumen** (`Volumen.kt`): luz desde arriba a la izquierda, filo claro y sombra corta. Lo usan las hojas de calendario, el botón de reproducir, los chips de hora, las casillas, «Volver al audio», los botones de tinta y de papel (`Botones.kt`), los discos de los pasos y de los permisos y el selector de tema. El disco de un paso con fallo es rojo plano. Al apretar, el control se hunde al 95 %.
- **Vidrio esmerilado** (`BarraDeVidrio.kt`): solo para controles que flotan sobre contenido. Desenfoque de 18 dp y fondo al 58 %. Necesita Android 12; antes, el fondo va al 96 % y no hay desenfoque.

Los imanes de los Hablantes son planos, con una sombra apenas visible. La hoja inferior se separa con scrim.

### Named Rules
**La regla del divisor.** Las filas se separan con una línea de 1 dp en el color de divisor, no con tarjetas ni sombras.

## Shapes

Escala corta: chips 8, campos y botones pequeños 12, opciones, selector de tema y campos de las hojas 14, botones 16, notificación 24. Botones de ícono, reproducir e imanes son círculos. Barras de progreso y de reproducción de 4 dp con puntas redondas. Marcador de pasos: disco con volumen de 40 dp al procesar, 36 dp en Ajustes; los permisos, 44 dp.

## Components

### Trazo de fibrón (firma)
Trazo cónico dibujado a mano de 28×8 dp, relleno con la tinta de la parte, antes del título de cada sección del Resumen (12 dp de espacio). También abre el primer uso, a 28×8.
- **Movimiento:** la primera vez que una sección aparece, el trazo se dibuja de izquierda a derecha en unos 250 ms con easing enfatizado de desaceleración. Con "Quitar animaciones" activado, aparece de golpe. No se repite al volver a la pestaña.

### Movimiento
Solo en momentos clave, con llegada rápida y frenada larga (`Llegada`, sin rebote). Con "Quitar animaciones", todo aparece de golpe.
- **Papeles apilados:** al desplazar el Resumen, cada papel frena arriba con su título a la vista y el siguiente se desliza por encima. Un papel más alto que la pantalla corre bajo su título hasta que se ve su final. Si quedan menos de 240 dp libres bajo los títulos (teléfono acostado, letra muy grande), no se apilan.
- **Desplegables** (`Desplegable.kt`): los pasos y el Costo total de Ajustes, Estadísticas y los grupos de la Lista se abren y se cierran igual: la altura, la opacidad y la flecha se mueven a la vez, en menos de medio segundo.
- **Franjas y papeles:** el color se pinta de izquierda a derecha en 550 ms, 90 ms después de la anterior. El texto se lee desde el principio.
- **Tarea hecha:** el tilde se dibuja en 260 ms y, cuando está por terminar, una raya de fibrón tacha el texto en 450 ms, renglón por renglón. En la Lista, la Tarea espera 900 ms antes de irse.
- **Casilla:** cuadrado de fibrón de 20 dp, línea de 2,2 dp, con el tilde de 3 dp que se pasa del borde. El interior es claro (`casilla`), con una sombra corta. Hay cuatro cuadrados y tres tildes casi iguales. En las filas, su centro va en la misma vertical que los puntitos y el texto empieza a 8 dp, como el de ellos.
- **Grabando:** el nivel de sonido son 50 barras de 3 dp en rojo de grabación, la más nueva a la derecha, en 300×60 dp; hacia la izquierda se apagan. Van con el cronómetro en un papel rasgado rojo claro, con una luz suave detrás que crece con el sonido. En pausa, el papel pasa a amarillo, las barras quedan en tinta al 30 % y la luz se apaga. El punto rojo late.
- **Cambio de pantalla:** 350 ms de costado; Grabando sube desde abajo.

### Pestañas
Áreas de 52 dp, sin fondo ni divisor. La activa va en tinta, con el trazo ahusado de 64×7 dp debajo, centrado. La otra va en tinta secundaria. El trazo acompaña al dedo al deslizar la página.

### Botones
- **Relleno tinta:** 56 dp, radio 16, fondo tinta, texto on-ink. Acción principal.
- **Barra de vidrio de Grabando:** a lo ancho. Pausar o Seguir va sin relleno; Terminar, en rojo de grabación. Los dos de 56 dp, radio 28.
- **Texto:** color tinta Tareas.
- **Pequeño:** 40 dp de alto, radio 12.
- **Barra de vidrio de la Lista:** radio 32, 8 dp de aire. «Cargar audio» va sin relleno y «Grabar», con fondo tinta; los dos de 52 dp. El punto rojo de 16 dp es plano. Un reflejo cruza «Grabar» cada 5 s; con «Quitar animaciones», no.

### Chips de estado
28 dp, radio 8, fondo chip, texto de 13 dp, ícono de 16 dp. Error: fondo error-container con texto Pendientes. Grabando: error-container con rojo de grabación y punto.

### Fila de Reunión
Abre con una hoja de calendario de 72 dp (radio 12): banda de 20 dp con el mes y el día en 38 sp. La banda es `mesActual` (#1A6F8C claro, #6CC3E0 oscuro) en las Reuniones del mes actual, tinta en las demás y rojo de grabación al grabar. La hoja lleva 12 dp a la izquierda, arriba, abajo y hasta el texto; el borde derecho de la fila es de 20 dp. Hoja y texto van centrados en el alto. Tres líneas: título (un renglón, cortado con «…»); ícono de origen, hora y duración, con los imanes a la derecha (24 dp, superpuestos 6 dp, con un borde del color del fondo); y una línea de 24 dp con el estado o las cuentas. Procesando, la barra de 4 dp va al lado del chip. Divisor inferior. Cuentas en una tira partida en los colores de cada parte: el tramo crece con la cantidad y lleva su número. Grabando o en pausa, la fila entera toma color.

### Fila de Conversación
La misma fila que una Reunión. La hoja de 72 dp tiene forma de globo de chat, con una cola de 8 dp abajo a la izquierda, y su banda es siempre `conversacion` (#6B4FA3 claro, #B39AE6 oscuro). La segunda línea lleva el ícono de chat, «14 mensajes · 4 audios» y los imanes de los Autores. Al transcribir, el chip dice «Transcribiendo audio 3 de 6» y la barra muestra lo que va de todos los audios juntos.

### Mensajes de una Conversación
Sin globos, separados por día («mié 30 dic», en Label Medium). Cada mensaje: imán de 26 dp, Autor, hora a la derecha y texto de 16 dp. Lo que no es texto se lee como una marca entre corchetes: «[foto]», «[audio]», «[audio sin voz]», «[mensaje eliminado]». La Transcripción de un audio va debajo de su marca, con el mismo texto de 16 dp.

### Resumen
Cuatro papeles rasgados y apilados, en el orden Temas, Decisiones, Tareas, Pendientes. Cada uno: trazo de 34×10 dp, título en Title Large con la tinta de la parte, cuenta a la derecha y su lista, sin divisores. Temas, Decisiones y Pendientes: cada ítem abre con un puntito de fibrón (unos 5,6 dp, en una caja de 12 dp) con la tinta de la parte; hay seis variantes casi iguales y dos seguidas nunca se repiten. Va a 8 dp del texto y centrado con su primer renglón. Entre ítems hay 16 dp, con o sin chip de hora (24 dp de alto). Tareas: imán del responsable de 26–30 dp; a su lado, "quién · fecha" en tinta secundaria y, debajo, el texto con su chip.

### Transcripción
Arriba, un chip por persona para filtrar (36 dp, radio 14, con volumen), de borde a borde. Si habla una sola persona no hay chips y va la cabecera sobre el riel, con las horas y el nombre. La frase que suena, o a la que llevó una Mención, va sobre el amarillo de Temas, de borde a borde. Cada segmento: imán de 26 dp, nombre del Hablante, hora a la derecha, texto de 16 dp. "Poner nombre" es una acción de texto en tinta Tareas dentro de 48 dp de alto táctil.

### Campos
56 dp, radio 12, borde de divisor de 1 dp sobre superficie. Foco: borde de 2 dp en tinta. Error: borde de 2 dp en tinta Pendientes y mensaje con ícono.

### Reproductor
Fijo abajo, fondo riel, borde superior de 1 dp. Botón de reproducir de 48 dp en tinta; barra de 4 dp con pulgar de 16 dp.

### Hoja inferior, preguntas y notificación
Hoja (`HojaRasgada`): sube desde abajo, rasgada arriba, sin asa; se baja al deslizarla. La usan «¿Transcribís la Reunión?», «Ponerle nombre» y «Compartir», que lee un chat de WhatsApp. Pregunta corta (`DialogoDePapel`): papel rasgado en el centro, con «Cancelar» plano y la acción en tinta, o en rojo si borra. Notificación fija: radio 24, acciones de 40 dp de alto.

## Do's and Don'ts

### Do:
- **Do** usar la tinta de la parte para su trazo y su título.
- **Do** separar filas con divisores de 1 dp.
- **Do** acompañar el rojo con ícono o texto.
- **Do** definir claro y oscuro con los mismos roles; el oscuro es un pizarrón verde, no una inversión.
- **Do** dar 48 dp de área táctil mínima.
- **Do** escribir tipos en sp y números tabulares.

### Don't:
- **Don't** usar tarjetas genéricas con sombra ni superficies tonales violetas. La sombra es solo para papeles, controles con volumen e imanes.
- **Don't** usar Dynamic Color; rompería las tintas fijas.
- **Don't** usar el trazo para otra cosa que marcar una parte escrita o la pestaña activa.
- **Don't** reutilizar la tinta de una parte para decorar.

## Defectos y deriva no canonizados
- Botones pequeños y acciones de notificación miden 40 dp, bajo los 48 dp de Android: en Compose, área táctil de 48 aunque el dibujo mida 40.
- Verde fuera de Decisiones: el paso "hecho" de procesamiento y el mensaje de clave válida lo usan; contradice "verde reservado" y no se canoniza.
- El cuarto imán (magenta) no tiene uso en pantalla.
- El tablero carga Roboto Flex y Material Symbols desde Google Fonts; la app debe empaquetarlos.
- El tablero no contiene animación; el movimiento del trazo viene del encargo, no del código construido.
