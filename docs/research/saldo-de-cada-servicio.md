# Saldo de cada servicio (ElevenLabs y Anthropic)

Fecha de la investigación: 2026-12-21. Fuentes: documentación oficial. Lo que no se pudo confirmar en una fuente oficial está marcado **[SIN VERIFICAR]**. No se llamó a ninguna API con claves reales.

## Resumen

| Servicio | ¿La app puede mostrar el saldo con la clave que ya tiene? | Mejor alternativa |
|---|---|---|
| ElevenLabs | **PUEDE**, pero solo si la clave tiene el permiso `user_read` (la clave solo con Speech to Text probablemente NO alcanza) | Pedir al usuario que active `user_read` en la clave. Si no, estimar el gasto localmente con las horas de audio enviadas |
| Anthropic | **NO PUEDE** | Mostrar un gasto estimado local y un enlace a la Consola. Opcional: clave Admin para ver gasto (no saldo) |

## 1. ElevenLabs

### Endpoint

- `GET https://api.elevenlabs.io/v1/user/subscription`, cabecera `xi-api-key`. Fuente: https://elevenlabs.io/docs/api-reference/user/subscription/get
- `GET https://api.elevenlabs.io/v1/user` devuelve lo mismo dentro del objeto `subscription`, más datos personales (email, ids). Para la app conviene `/v1/user/subscription`, que no trae datos personales. Fuente: https://elevenlabs.io/docs/api-reference/user/get
- Hay URL regionales (`api.us.elevenlabs.io`, `api.eu.residency.elevenlabs.io`, etc.). Una cuenta con residencia de datos usa la URL de su región.

### Campos de la respuesta (200)

| Campo | Significado |
|---|---|
| `character_count` | Créditos usados en el período actual (el nombre dice "character", pero ElevenLabs lo documenta como uso de créditos) |
| `character_limit` | Créditos incluidos en el período |
| `next_character_count_reset_unix` | Fecha de reinicio, segundos Unix (opcional) |
| `tier`, `status` | Plan y estado (`trialing`, `active`, `incomplete`, `past_due`, `free`, `free_disabled`) |
| `character_refresh_period`, `billing_period` | `monthly_period`, `3_month_period`, `6_month_period`, `annual_period` (opcionales) |
| `can_extend_character_limit`, `max_credit_limit_extension` | Si se pueden gastar créditos extra (`0` = desactivado, `"unlimited"` = sin tope) |
| `current_overage` | `{amount (string), currency}` |

Saldo restante = `character_limit - character_count`. Campos obsoletos: `max_character_limit_extension`, `allowed_to_extend_character_limit`.

Nota: la página oficial no define la unidad de `character_count`; que sean "créditos" viene de la descripción del campo `max_credit_limit_extension` y de la práctica de terceros. **[SIN VERIFICAR en texto oficial]**

### Permiso de la clave

- Las claves de ElevenLabs pueden restringirse por alcance ("scope restriction"), cuota de créditos e IP. Fuente: https://elevenlabs.io/docs/api-reference/authentication
- Las páginas oficiales del endpoint **no listan** el permiso necesario. La documentación oficial leída no nombra los alcances.
- Fuentes de terceros (CodexBar, guías de permisos) coinciden en que el endpoint necesita el permiso **`user_read`** ("User: Read") y que el permiso de transcripción se llama `speech_to_text`. **[SIN VERIFICAR oficialmente]**
  - https://github.com/steipete/CodexBar/blob/main/docs/elevenlabs.md
  - https://apikeyhealth.com/guides/elevenlabs-permissions
- Error sin el permiso: terceros reportan **401** (o 403) con un código tipo `missing_permissions` / `missing_permission`; el mensaje citado: "The API key you used is missing the permission user_read to execute this operation". **[SIN VERIFICAR]** El cuerpo exacto y el estado no están en la documentación oficial. La app debe tratar 401 y 403 igual.
- Un 401 también ocurre con clave vencida o revocada, y un 403 con IP fuera de la lista permitida (oficial, página de autenticación y de claves).

### Costo de la llamada

La documentación no dice que consulte la suscripción gaste créditos. No hay cargo documentado. **[SIN VERIFICAR explícitamente]**

### Cómo se cobra Scribe (Speech to Text)

- Se cobra **por hora de audio**, por segundo, sin mínimo. El silencio también cuenta. Fuentes: https://elevenlabs.io/docs/overview/capabilities/speech-to-text y https://elevenlabs.io/pricing/api?price.section=speech_to_text
- Precio de lista en dólares: Scribe por lotes (v3, v2) **0,20 USD por hora**; en tiempo real 0,22 USD por hora. Extras: `keyterms` +20 % (o 0,05 USD/h), edición de transcripción +30 %, `detect_speaker_roles` +10 %, multicanal se cobra por canal. Fuente: https://elevenlabs.io/docs/api-reference/speech-to-text/convert
- Los **créditos por hora de Scribe NO están publicados** en la documentación oficial. La página de precios dice que los planes descuentan créditos "a una tasa propia de cada plan" mientras el precio en dólares es igual. Una fuente de terceros menciona 330 créditos por minuto en la app web (≈ 19.800 por hora) **[SIN VERIFICAR; no usar]**.
- Consecuencia: **no se puede convertir créditos a minutos con certeza** desde la documentación. Opción robusta: medir en la app. Guardar `character_count` antes y después de cada transcripción, calcular créditos por minuto reales de esa cuenta y usar ese promedio para estimar los minutos restantes.

## 2. Anthropic

### ¿Hay un endpoint de saldo prepago?

- **No hay ninguno documentado**, ni con clave normal (`x-api-key` de desarrollador) ni con clave Admin. La documentación oficial de la API Admin, de Uso y Costo, de Límites de gasto y de Límites de tasa no incluye saldo de créditos.
- Un hilo público (https://github.com/anthropics/anthropic-sdk-python/issues/1942) reporta que probar con una clave Admin `/v1/organizations/{balance,credit_balance,credits,billing,credit_grants}` devolvió 404, y que Anthropic no respondió. Es evidencia de terceros. **[SIN VERIFICAR oficialmente]**
- Existe un endpoint no documentado de la Consola que usa cookie de sesión. No usarlo: no es API pública y no hay clave que lo autorice.

### Qué devuelven los informes de uso y costo (Admin API)

- Clave necesaria: **clave Admin** (`sk-ant-admin...`), solo la puede crear un miembro con rol admin, en una organización de Consola. **Una cuenta individual de Consola no puede crear una clave Admin** y la API Admin no existe en el plan Team de claude.ai. Una clave Admin **no puede llamar a Claude**. Fuentes: https://platform.claude.com/docs/en/manage-claude/admin-api y https://platform.claude.com/docs/en/manage-claude/admin-api-keys
- API nueva (beta, cabecera `anthropic-beta: analytics-usage-cost-2026-08-24`): `GET /v1/organizations/analytics/usage` (tokens y solicitudes) y `GET /v1/organizations/analytics/cost` (costo en USD). El campo `cost.amount` es un string decimal **en centavos** con seis decimales (`"41280.000000"` = 412,80 USD); también `list_amount`, `currency`, `requests`. Fuente: https://platform.claude.com/docs/en/manage-claude/usage-cost-analytics-api
- API antigua ("legacy"): `GET /v1/organizations/usage_report/messages` y `GET /v1/organizations/cost_report` (buckets diarios; `amount` en la unidad menor de la moneda como string decimal). Fuentes: https://platform.claude.com/docs/en/api/admin-api/usage-cost/get-cost-report y .../get-messages-usage-report
- Estos informes dicen **cuánto se gastó**, no cuánto queda.

### Cabeceras de respuesta de llamadas normales

- Cabeceras `anthropic-ratelimit-requests-*`, `-tokens-*`, `-input-tokens-*`, `-output-tokens-*` (`limit`, `remaining`, `reset`) y `anthropic-priority-*`. También `retry-after` y `anthropic-workspace-id`. Son límites de **tasa**, no de crédito ni de gasto. Fuente: https://platform.claude.com/docs/en/api/rate-limits
- Ninguna cabecera documentada trae saldo o límite de gasto restante.

### Error cuando se acaba el crédito

- La página de errores documenta: **402 `billing_error`** ("hay un problema con tu información de facturación o pago") y **400 `invalid_request_error`** cuando se llega a un límite de gasto que el usuario fijó. Fuente: https://platform.claude.com/docs/en/api/errors
- Tope mensual del nivel (Start 500 USD, Build 1.000 USD, Scale 200.000 USD): **429 `rate_limit_error`**, sin `retry-after`, con `error.details.error_code = "enforced_spend_limit_reached"` y mensaje "You have reached your API usage limits: ...". Fuente: https://platform.claude.com/docs/en/api/rate-limits
- Crédito prepago agotado: la ayuda oficial solo dice que no se puede llamar a la API hasta agregar créditos (https://support.claude.com/en/articles/8977456-how-do-i-pay-for-my-api-usage). **El estado, el tipo y el mensaje exactos no aparecen en la documentación que pude leer.** Reportes de la comunidad hablan de un 400 `invalid_request_error` con el texto "Your credit balance is too low to access the Anthropic API" (el hilo de GitHub cita un código `credit_balance_too_low` sin saldo restante en el cuerpo). **[SIN VERIFICAR]** La app debe tratar 400 con "credit balance", 402 y el 429 `enforced_spend_limit_reached` como "sin crédito o sin cupo".

### Dónde ve el usuario el saldo

- Página de **Billing** de la Consola Claude (https://platform.claude.com). La ayuda oficial solo nombra la página "Billing", sin URL; la ruta exacta **[SIN VERIFICAR]** (probable `https://platform.claude.com/settings/billing`).
- URL oficiales confirmadas relacionadas: gasto y límites https://platform.claude.com/spending/spend-limits , costo https://platform.claude.com/spending/cost , uso https://platform.claude.com/spending/api-usage , límites de tasa https://platform.claude.com/spending/rate-limits
- Datos de facturación: créditos comprados vencen al año; recarga automática configurable; comprar requiere rol Admin o Billing.

## 3. Veredictos y alternativas

### ElevenLabs: PUEDE (con condición)

- Con la clave actual solo con Speech to Text: **probablemente NO** (falta `user_read`; error 401/403). **[SIN VERIFICAR]**
- Cómo: agregar el permiso `user_read` a la clave (o crear una clave con Speech to Text + User: Read) y llamar a `GET /v1/user/subscription`. Mostrar `character_limit - character_count` y la fecha `next_character_count_reset_unix`.
- Si la app recibe 401/403: mostrar "Activá el permiso Usuario: lectura en tu clave" y pasar al respaldo.
- Respaldo: estimar localmente horas de audio enviadas × 0,20 USD/h contra un presupuesto que el usuario escribe. Marcarlo como estimación.
- Conversión a minutos: calibrar con la diferencia real de `character_count` en cada transcripción (ver arriba), porque los créditos por hora no son públicos.

### Anthropic: NO PUEDE

- Ni la clave normal ni la Admin devuelven el saldo prepago, y la clave Admin ni siquiera existe para una cuenta individual.
- Respaldo recomendado, en orden:
  1. Mostrar un enlace "Ver saldo" a la página Billing de la Consola.
  2. Calcular un gasto estimado local con los tokens de cada respuesta (`usage.input_tokens` / `usage.output_tokens`) y los precios por modelo, contra un saldo inicial que el usuario escribe. Es una estimación y se desvía si usa la misma clave en otros sitios.
  3. Detectar el agotamiento: ante 402, 400 "credit balance" o 429 `enforced_spend_limit_reached`, mostrar "Sin crédito en Anthropic" y el enlace.
  4. Solo si el usuario tiene una organización con clave Admin: mostrar el **gasto del mes** con `/v1/organizations/analytics/cost` (no el saldo). Pedir otra clave en Ajustes aumenta el riesgo; no recomendado para una app personal.

## Dudas abiertas

1. Nombre oficial del permiso de ElevenLabs para `/v1/user/subscription` y cuerpo/estado exacto del error sin él (terceros dicen `user_read`, 401).
2. Unidad exacta de `character_count` para Scribe y créditos por hora de Scribe (no publicados).
3. Si la llamada de suscripción de ElevenLabs tiene costo (no documentado; en la práctica no se espera).
4. Estado, tipo y mensaje exactos del error de crédito prepago agotado en Anthropic.
5. Ruta exacta de la página Billing de la Consola.
6. Los artículos de ayuda de ElevenLabs y la página de errores devolvieron 403 al lector automático y no se pudieron leer.
