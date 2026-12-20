---
version: 1
slug: "design-pantallas-html"
primary_target: "design/pantallas.html"
related_targets: ["app"]
---

# Superficie: app Reuniones (todas las pantallas)

Modo: Operate. Usuario único; usa la app sobre todo después de la Reunión para leer el Resumen. Durante la Reunión el teléfono queda en la mesa.

Pantallas: Lista de Reuniones (vacía y con estados), Grabando, Reunión (Resumen / Transcripción, incluido procesando y con error), Ajustes, notificación fija.

## Direction contract

THESIS: El Resumen es lo que queda escrito en la pizarra cuando todos se van. Rechaza la grabadora Material genérica de tarjetas tonales violetas.

OWN-WORLD: Claro = esmalte de pizarra blanca (#F6F7F4) con tinta de fibrón; oscuro = pizarrón verde (#1C2622) con tiza. Cuatro tintas fijas, una por parte del Resumen: Temas negro, Decisiones verde, Tareas azul, Pendientes rojo. Hablantes como imanes redondos con inicial, en una paleta aparte. Divisores de 1 dp, nada de tarjetas con sombra. Roboto Flex: títulos angostos y pesados, cuerpo normal, números tabulares.

STORY: Abro la app, veo cada Reunión con su estado; toco una lista y leo primero Decisiones y Tareas con nombre y fecha; si dudo, paso a la Transcripción o escucho.

FIRST VIEWPORT: Pantalla de Reunión: barra superior (volver, título, compartir); fila fecha · duración · chip de estado; pestañas Resumen / Transcripción con indicador de trazo; secciones que abren con un trazo de fibrón de 28×8 dp en su tinta; FAB extendido «Grabar» abajo a la derecha solo en la Lista.

FORM: Pizarra de oficina, candidato 6 de 7 de la lista propia. seed:34bc8df82b2e1849. Raises: palabras guía en la Transcripción (léxico), números tabulares (Ikeda), un código por dimensión (atlas), divisores de 1 dp (anuario), grilla de 4 dp (Crouwel).

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
