# La base se copia antes de actualizarla y nunca se borra sola

Las Reuniones viven solo en el teléfono: no hay servidor ni otra copia. Una actualización de la base que falle, o que Android encuentre dañada, podía dejar al usuario con una Lista vacía. Por eso la app abre la base al arrancar, antes de mostrar nada (`PreparacionDeLaBase`), y si la versión cambió primero copia los archivos con la base cerrada (`CopiaDeLaBase`). La copia vale recién cuando está completa, porque ahí cambia de nombre. Si la base nueva abre, la copia se descarta. Si no abre, vuelve la vieja y la app muestra el error con «Reintentar».

No usamos la migración destructiva de Room ni el borrado que hace Android con una base dañada (`AperturaSinBorrar`): preferimos que la app no abra, con los datos guardados, a que abra vacía.

## Consequences

- Nadie toca la base hasta que está lista: las pantallas, los trabajos en segundo plano y la vigilancia de la descarga del Modelo la esperan.
- Actualizar necesita, por un momento, lugar para otra base. Si no entra, no se actualiza y la app dice cuánto espacio falta.
- La copia guarda solo la base, no los audios, y dura lo que tarda en abrir la versión nueva: no es un respaldo.
