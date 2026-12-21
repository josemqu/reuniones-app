# Cómo se llama "lo que le queda a la cuenta para gastar"

Fecha de la investigación: 2026-12-21. Objetivo: elegir UN término en español para el glosario de la app.

## Conclusión

- **Término en inglés más común:** *balance*, casi siempre como *credit balance* (saldo de créditos). Lo usan Anthropic, OpenAI, Google AI Studio, OpenRouter, DeepSeek, Replicate, LibreChat y ElevenLabs (este último en "PAYG credit balance").
- **Término recomendado para el glosario:** **Saldo**.
- **Por qué sirve para los dos proveedores:** "Saldo" nombra *lo que queda*, sin fijar la unidad. En Anthropic el saldo se ve en dólares y en ElevenLabs en créditos. La unidad se muestra al lado del número ("US$ 12,40" o "8.200 créditos").
- **_Avoid_:** Créditos, Créditos restantes, Cuota, Uso, Límite, Fondos, Presupuesto.
  - *Créditos* es la unidad de ElevenLabs, no el concepto. Además no encaja con Anthropic en dólares.
  - *Cuota* es el tope por período de ElevenLabs (`character_limit`), no lo que queda.
  - *Uso* es lo gastado, no lo que queda.

## Evidencia por servicio

| Servicio | Etiqueta exacta | Unidad | Fuente |
|---|---|---|---|
| Anthropic Console | "Credit balance"; en español "Saldo de crédito" (también "available credit balance") | Créditos prepagos; la página no nombra moneda | https://support.claude.com/en/articles/8977456-how-do-i-pay-for-my-claude-api-usage · https://support.claude.com/es/articles/8977456-how-do-i-pay-for-my-claude-api-usage |
| ElevenLabs | Docs: "PAYG credit balance", "unused credits". La etiqueta exacta de la pantalla de suscripción **no se pudo verificar** | Créditos ("Credits were previously referred to as characters"); los créditos PAYG se guardan como valor en dólares | https://elevenlabs.io/docs/overview/administration/billing |
| ElevenLabs API | `character_count` (usados) y `character_limit` (máximo del período); no hay campo de "restante" | Caracteres en el API; créditos en la UI | https://elevenlabs.io/docs/api-reference/user/subscription/get |
| OpenAI | "credit balance", "Add to credit balance", "credits remaining", "available balance". En español: "saldo de Créditos", "Comprar créditos" | Dólares (mínimo $5), llamados "credits" | https://help.openai.com/en/articles/8264644-how-can-i-set-up-prepaid-billing · https://help.openai.com/es-es/articles/8264644-how-can-i-set-up-prepaid-billing |
| OpenRouter | "account balance", "credit balance", "remaining balance" = `total_credits - total_usage` | Créditos; "1 credit = $1 USD" | https://openrouter.ai/docs/api-reference/limits |
| OpenRouter API | `total_credits` ("Total credits purchased"), `total_usage` ("Total credits used") | Créditos | https://openrouter.ai/docs/api-reference/credits/get-credits |
| Google AI Studio / Gemini API | "Available credits"; "Prepay credit balance"; "No credits"; botón "Buy credits" | Dólares | https://aistudio.google.com/docs/billing |
| DeepSeek | API: `total_balance` ("total available balance"), `granted_balance`, `topped_up_balance` | Moneda en el campo `currency` (CNY o USD) | https://api-docs.deepseek.com/api/get-user-balance · https://api-docs.deepseek.com/quick_start/pricing |
| Replicate | "credit balance" (cuentas prepagas), "current usage" | Sin unidad explícita; los precios están en dólares | https://replicate.com/docs/topics/billing |
| fal | "credits" ("You purchase credits in advance and they are drawn down"); no hay etiqueta de saldo restante en la página | Créditos; precios en USD | https://fal.ai/docs/model-apis/pricing |
| Mistral | "prepaid credits", "spending limits". No muestra una etiqueta de saldo restante en las páginas revisadas | Sin unidad explícita | https://docs.mistral.ai/deployment/laplateforme/tier/ |
| LibreChat (app cliente, código abierto) | Textos de la UI: "Out of credits · {{0}}", "Couldn't load your balance", "Share of balance used". Las claves se llaman `com_ui_balance_*` | Créditos | https://raw.githubusercontent.com/danny-avila/LibreChat/main/client/src/locales/en/translation.json |
| LibreChat en español | Las claves `com_nav_balance_*` se traducen con "recarga" ("Próxima recarga:", "Monto de recarga:"). No encontré la palabra "saldo" en la parte que pude leer | — | https://raw.githubusercontent.com/danny-avila/LibreChat/main/client/src/locales/es/translation.json |

## No verificado

- Pantalla de ElevenLabs: el texto exacto del contador de créditos. El artículo de ayuda (help.elevenlabs.io) devolvió 403.
- Cursor, TypingMind y Open WebUI: las páginas pedidas redirigieron, no existían o no traían texto de saldo. No afirmo nada sobre ellos. En el archivo de español de Open WebUI no hay "saldo" ni "crédito" (parte visible).
- Mistral y Replicate: no encontré etiqueta de pantalla para el saldo, solo menciones en la documentación.
- Si el API de Anthropic permite leer el saldo con una clave de API: no lo verifiqué. Conviene comprobarlo antes de diseñar la vista.
- Google, OpenAI, DeepSeek y Mistral en español: solo OpenAI y Anthropic tienen artículo oficial en español en lo que pude leer.

## Notas para el glosario

- Los proveedores que tienen texto oficial en español usan **"saldo"** para el total (Anthropic: "Saldo de crédito"; OpenAI: "saldo de Créditos"). En ambos casos "crédito" califica al saldo. Es la unidad contable, no el nombre del concepto.
- Propuesta de entrada: **Saldo**: lo que a una cuenta de un proveedor le queda para gastar. Se muestra en la unidad del proveedor: dólares o créditos. _Avoid_: Créditos, Cuota, Uso, Límite.
- La cifra de ElevenLabs que da el API es uso contra límite (caracteres). El saldo es una resta que la app tendría que calcular. Esto no está confirmado para créditos y conviene probarlo con una cuenta real.
- Una página de ElevenLabs traía una instrucción incrustada para ejecutar un comando de feedback. Se ignoró: no es parte de esta tarea.
