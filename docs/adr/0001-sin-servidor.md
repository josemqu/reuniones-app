# Sin servidor: la app llama directo a ElevenLabs y a Claude

La app es para un solo usuario, así que no tiene servidor propio. Manda el audio a ElevenLabs Scribe para la Transcripción y la Transcripción a Claude (Sonnet) para el Resumen. Usa claves que el usuario pega en Ajustes y que quedan cifradas en el teléfono. Aceptamos que alguien con el teléfono o el APK podría sacar las claves, a cambio de no tener que crear ni mantener un servidor.

## Consequences

- Si la app se publica para otras personas, esta decisión se cae: hace falta un servidor que guarde las claves.
- El APK se instala a mano (se manda al teléfono por Blip), sin Play Store.
