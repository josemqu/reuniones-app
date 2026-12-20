# El reproductor de la Grabación vive en un ViewModel, no en la pantalla

El audio de una Reunión lo maneja `Reproduccion` (`ui/reunion/Reproduccion.kt`), un ViewModel de la Activity. Antes el `MediaPlayer` vivía en un `remember` dentro de la pantalla de la Reunión: al abrir Ajustes (por ejemplo, para cambiar el tema) la pantalla salía de la composición, el reproductor se cerraba y el audio se cortaba (historia 21 de la spec #24). Para tapar el giro del teléfono, el manifest declaraba casi todos los `configChanges`, así Android no recreaba la Activity.

Con el ViewModel, el audio sigue sonando, en el mismo lugar, al ir a Ajustes y volver y al recrearse la Activity. Por eso el manifest ya no declara `configChanges`: Android recrea la Activity como siempre y la navegación vuelve sola con `rememberSaveable`.

## Consequences

- El audio se corta solo al salir de la Reunión (o si se borra su Grabación), no al cambiar de pantalla dentro de ella.
- Al girar el teléfono o cambiar el modo oscuro del sistema se pierde el estado que está en `remember` (por ejemplo, un diálogo abierto). Es el comportamiento normal de Android.
