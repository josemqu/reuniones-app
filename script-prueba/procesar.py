# /// script
# requires-python = ">=3.11"
# dependencies = ["httpx>=0.27"]
# ///
"""Script de prueba: transcribe una Grabación con ElevenLabs y la resume con Claude.

Uso (desde la raíz del repo):
    uv run script-prueba/procesar.py <ruta-del-audio>

Lee las claves de .env. Guarda los resultados en .scratch/<nombre-del-audio>/,
que git ignora. Si la Transcripción ya existe ahí, no la vuelve a pedir.
"""

import json
import sys
from pathlib import Path

import httpx

RAIZ = Path(__file__).resolve().parent.parent
AQUI = Path(__file__).resolve().parent

MODELO_TRANSCRIPCION = "scribe_v3"
MODELO_RESUMEN = "claude-sonnet-5-5"


def leer_claves() -> dict[str, str]:
    claves = {}
    for linea in (RAIZ / ".env").read_text().splitlines():
        linea = linea.strip()
        if linea and not linea.startswith("#") and "=" in linea:
            nombre, valor = linea.split("=", 1)
            claves[nombre.strip()] = valor.strip()
    for nombre in ("ELEVENLABS_API_KEY", "ANTHROPIC_API_KEY"):
        if not claves.get(nombre):
            sys.exit(f"Falta {nombre} en .env")
    return claves


def transcribir(audio: Path, clave: str) -> dict:
    with audio.open("rb") as f:
        r = httpx.post(
            "https://api.elevenlabs.io/v1/speech-to-text",
            headers={"xi-api-key": clave},
            data={
                "model_id": MODELO_TRANSCRIPCION,
                "language_code": "spa",
                "diarize": "true",
                "tag_audio_events": "false",
                "timestamps_granularity": "word",
            },
            files={"file": (audio.name, f)},
            timeout=1800,
        )
    if r.status_code != 200:
        sys.exit(f"ElevenLabs respondió {r.status_code}: {r.text[:500]}")
    return r.json()


def segmentos(respuesta: dict) -> list[dict]:
    """Agrupa las palabras seguidas del mismo Hablante en un segmento."""
    numeros: dict[str, int] = {}
    salida: list[dict] = []
    for p in respuesta.get("words", []):
        if p.get("type") not in ("word", "spacing"):
            continue
        sid = p.get("speaker_id") or "desconocido"
        if sid not in numeros:
            numeros[sid] = len(numeros) + 1
        hablante = f"Hablante {numeros[sid]}"
        if salida and salida[-1]["hablante"] == hablante:
            salida[-1]["texto"] += p["text"]
            salida[-1]["fin"] = p.get("end", salida[-1]["fin"])
        elif p.get("type") == "word":
            salida.append({"hablante": hablante, "inicio": p.get("start", 0),
                           "fin": p.get("end", 0), "texto": p["text"]})
    for s in salida:
        s["texto"] = s["texto"].strip()
    return salida


def como_texto(segs: list[dict]) -> str:
    def hora(seg: float) -> str:
        seg = int(seg)
        return f"{seg // 3600:01d}:{seg % 3600 // 60:02d}:{seg % 60:02d}"
    return "\n".join(f"[{hora(s['inicio'])}] {s['hablante']}: {s['texto']}" for s in segs)


def resumir(transcripcion: str, clave: str) -> tuple[dict, dict]:
    prompt = (AQUI / "resumen-prompt.md").read_text().replace("{{TRANSCRIPCION}}", transcripcion)
    esquema = json.loads((AQUI / "resumen-schema.json").read_text())
    r = httpx.post(
        "https://api.anthropic.com/v1/messages",
        headers={"x-api-key": clave, "anthropic-version": "2026-10-21",
                 "content-type": "application/json"},
        json={
            "model": MODELO_RESUMEN,
            "max_tokens": 8000,
            "messages": [{"role": "user", "content": prompt}],
            "output_config": {"format": {"type": "json_schema", "schema": esquema}},
        },
        timeout=600,
    )
    if r.status_code != 200:
        sys.exit(f"Anthropic respondió {r.status_code}: {r.text[:500]}")
    respuesta = r.json()
    texto = next(b["text"] for b in respuesta["content"] if b["type"] == "text")
    return json.loads(texto), respuesta


def imprimir_resumen(res: dict) -> None:
    print(f"\n# {res['titulo']}\n")
    for nombre, clave in (("Temas", "temas"), ("Decisiones", "decisiones"), ("Pendientes", "pendientes")):
        print(f"## {nombre}")
        for item in res[clave] or ["(nada)"]:
            print(f"- {item}")
        print()
    print("## Tareas")
    for t in res["tareas"] or [{"descripcion": "(nada)", "responsable": None, "fecha": None}]:
        extra = ", ".join(x for x in (t["responsable"], t["fecha"]) if x)
        print(f"- {t['descripcion']}" + (f" ({extra})" if extra else ""))


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit("Uso: uv run script-prueba/procesar.py <ruta-del-audio>")
    audio = Path(sys.argv[1]).expanduser()
    claves = leer_claves()
    salida = RAIZ / ".scratch" / audio.stem
    salida.mkdir(parents=True, exist_ok=True)

    crudo = salida / "elevenlabs.json"
    if crudo.exists():
        print("Uso la Transcripción guardada.", file=sys.stderr)
        respuesta = json.loads(crudo.read_text())
    else:
        print("Transcribiendo con ElevenLabs...", file=sys.stderr)
        respuesta = transcribir(audio, claves["ELEVENLABS_API_KEY"])
        crudo.write_text(json.dumps(respuesta, ensure_ascii=False, indent=2))

    segs = segmentos(respuesta)
    texto = como_texto(segs)
    (salida / "transcripcion.txt").write_text(texto + "\n")
    if not segs:
        sys.exit("La Transcripción salió vacía: no hago el Resumen.")

    print("Resumiendo con Claude...", file=sys.stderr)
    resumen, crudo_claude = resumir(texto, claves["ANTHROPIC_API_KEY"])
    (salida / "claude.json").write_text(json.dumps(crudo_claude, ensure_ascii=False, indent=2))
    (salida / "resumen.json").write_text(json.dumps(resumen, ensure_ascii=False, indent=2))

    imprimir_resumen(resumen)
    uso = crudo_claude.get("usage", {})
    print(f"\nResultados en {salida}", file=sys.stderr)
    print(f"Tokens de Claude: entrada {uso.get('input_tokens')}, salida {uso.get('output_tokens')}", file=sys.stderr)


if __name__ == "__main__":
    main()
