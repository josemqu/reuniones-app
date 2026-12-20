# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Stack

Kotlin nativo con Jetpack Compose. Android 10 (API 29) o más nuevo. Un solo módulo de app. Ver el issue #1.

## Users

Un solo usuario: el dueño del teléfono. Va a reuniones presenciales. Hoy toma notas a mano y pierde cosas: quién dijo qué, qué se decidió y qué tiene que hacer cada uno. Nadie más ve la app; solo comparte el texto del Resumen.

## Product Purpose

Grabar una Reunión presencial con el teléfono y obtener, sin trabajo extra, la Transcripción separada por Hablante y un Resumen en español con Temas, Decisiones, Tareas y Pendientes. Éxito: al salir de la Reunión, el Resumen está listo en minutos y alcanza para saber qué se decidió y qué hay que hacer.

## Positioning

App personal, sin cuentas ni servidor. El Resumen siempre tiene la misma forma (Temas, Decisiones, Tareas con responsable y fecha, Pendientes), no texto libre. Los Hablantes se pueden nombrar y ese nombre aparece en todo.

## Operating Context

- Durante la Reunión el teléfono queda en la mesa, casi sin mirarlo. La pantalla puede estar apagada; la notificación fija controla Pausar y Terminar.
- El momento principal de uso es después: abrir la Reunión, leer el Resumen y, si hace falta, revisar la Transcripción o escuchar una parte.
- El Resumen se comparte como texto plano (WhatsApp, mail, notas).
- El APK se instala a mano, sin Play Store.

## Capabilities and Constraints

- Vocabulario fijo: ver `GLOSSARY.md` (Reunión, Grabación, Transcripción, Hablante, Resumen, Tema, Decisión, Tarea, Pendiente).
- Estados de una Reunión: grabando, pausada, esperando procesamiento (o internet), transcribiendo, resumiendo, lista, con error. Lista sin Resumen si la Transcripción salió vacía.
- Sin servidor (ADR 0001): claves de ElevenLabs y Anthropic pegadas en Ajustes, cifradas en el teléfono.
- Todos los textos en español. Tema claro u oscuro según el teléfono.
- Fuera de alcance: buscador, editar la Transcripción, regenerar el Resumen, reuniones online, nube.

## Evidence on Hand

- Una Grabación real procesada por `script-prueba/` (issue #2). No hay capturas, logos ni marca.
- No inventar Reuniones reales de otras personas; usar datos de ejemplo marcados como tales.

## Product Principles

1. Lo importante primero: el Resumen arriba, la Transcripción abajo.
2. Grabar es un gesto, no un trámite: un botón, y el teléfono se puede olvidar en la mesa.
3. El estado siempre a la vista: el usuario sabe qué está pasando con cada Reunión sin adivinar.
4. Nombres de personas, no números: los Hablantes se nombran una vez y se ven en todos lados.

## Accessibility & Inclusion

Sin necesidades especiales confirmadas. Seguir las reglas normales de Android (tamaño de letra del sistema, contraste, áreas táctiles).
