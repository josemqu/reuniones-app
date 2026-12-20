# AGENTS.md — reuniones-app

App para Android que graba reuniones, las transcribe y resume los puntos más importantes.

## Estado

Proyecto recién creado. Todavía no hay código ni stack elegido.

## Stack

_A definir._

## Comandos

_A definir cuando exista el proyecto Android._

## Cosas que un agente suele pasar por alto

- Las tareas viven en GitHub Issues de `josemqu/reuniones-app`, no en archivos locales.
- Las decisiones de arquitectura van en `docs/adr/` y los términos del dominio en `GLOSSARY.md` (se crean cuando hacen falta).

## Agent skills

### Issue tracker

Las tareas viven en GitHub Issues de `josemqu/reuniones-app` (CLI `gh`). See `docs/agents/issue-tracker.md`.

### Triage labels

Etiquetas por defecto: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: un `GLOSSARY.md` y `docs/adr/` en la raíz. See `docs/agents/domain.md`.
