# /// script
# requires-python = ">=3.11"
# dependencies = ["httpx>=0.27"]
# ///
"""PROTOTIPO (se tira): ¿Claude acierta la Mención de cada Tarea, Decisión y Pendiente?

Prueba dos formas de marcar la Mención con la misma Transcripción real:
  A) Claude copia la hora de la línea, por ejemplo "0:12:05".
  B) Claude da el número de la línea (las líneas van numeradas).
Arma .scratch/mencion/mencion.html para escuchar cada Mención.

Uso (desde la raíz del repo):
    uv run script-prueba/mencion/probar.py <carpeta-en-.scratch> <audio>
"""
import json, re, shutil, sys
from pathlib import Path
import httpx

RAIZ = Path(__file__).resolve().parents[2]
AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI.parent))
from procesar import leer_claves, MODELO_RESUMEN  # noqa: E402

def segundos(hora):
    h, m, s = (int(x) for x in hora.split(":"))
    return h * 3600 + m * 60 + s

def esquema(tipo_mencion):
    mencion = {"type": [tipo_mencion, "null"]}
    item = lambda campos: {"type": "object", "properties": campos, "required": list(campos), "additionalProperties": False}
    con_texto = {"type": "array", "items": item({"texto": {"type": "string"}, "mencion": mencion})}
    return {"type": "object", "additionalProperties": False,
            "required": ["titulo", "temas", "decisiones", "tareas", "pendientes"],
            "properties": {"titulo": {"type": "string"}, "temas": {"type": "array", "items": {"type": "string"}},
                           "decisiones": con_texto, "pendientes": con_texto,
                           "tareas": {"type": "array", "items": item({"descripcion": {"type": "string"},
                                       "responsable": {"type": ["string", "null"]}, "fecha": {"type": ["string", "null"]},
                                       "mencion": mencion})}}}

def pedir(prompt, schema, clave):
    r = httpx.post("https://api.anthropic.com/v1/messages",
        headers={"x-api-key": clave, "anthropic-version": "2026-10-21", "content-type": "application/json"},
        json={"model": MODELO_RESUMEN, "max_tokens": 8000, "messages": [{"role": "user", "content": prompt}],
              "output_config": {"format": {"type": "json_schema", "schema": schema}}}, timeout=600)
    if r.status_code != 200:
        sys.exit(f"Anthropic respondió {r.status_code}: {r.text[:300]}")
    j = r.json()
    return json.loads(next(b["text"] for b in j["content"] if b["type"] == "text")), j.get("usage", {})

def main():
    carpeta, audio = RAIZ / ".scratch" / sys.argv[1], Path(sys.argv[2]).expanduser()
    lineas = (carpeta / "transcripcion.txt").read_text().strip().splitlines()
    filas = []
    for l in lineas:
        m = re.match(r"\[(\d+:\d\d:\d\d)\] (Hablante \d+): (.*)", l)
        filas.append({"hora": m[1], "seg": segundos(m[1]), "hablante": m[2], "texto": m[3]})
    base = (AQUI.parent / "resumen-prompt.md").read_text()
    claves = leer_claves()
    salida = RAIZ / ".scratch" / "mencion"
    salida.mkdir(parents=True, exist_ok=True)

    extra_a = ("\n\nCada Tarea, Decisión y Pendiente lleva **mencion**: la hora de la línea donde se dijo o se acordó por primera vez, "
               "copiada tal cual está entre corchetes (por ejemplo \"0:12:05\"). Usá null si no la encontrás.")
    extra_b = ("\n\nCada línea de la Transcripción empieza con su número, por ejemplo [L37]. Cada Tarea, Decisión y Pendiente lleva "
               "**mencion**: el número de la línea donde se dijo o se acordó por primera vez (solo el número, por ejemplo 37). Usá null si no la encontrás.")
    texto_a = "\n".join(lineas)
    texto_b = "\n".join(f"[L{i}] {l}" for i, l in enumerate(lineas))
    prompt_a = base.replace("\n\nReglas:", extra_a + "\n\nReglas:").replace("{{TRANSCRIPCION}}", texto_a)
    prompt_b = base.replace("\n\nReglas:", extra_b + "\n\nReglas:").replace("{{TRANSCRIPCION}}", texto_b)

    res = {}
    for nombre, prompt, tipo in (("A", prompt_a, "string"), ("B", prompt_b, "integer")):
        cache = salida / f"resumen-{nombre}.json"
        if cache.exists():
            res[nombre] = json.loads(cache.read_text()); continue
        print(f"Pidiendo variante {nombre}...", file=sys.stderr)
        r, uso = pedir(prompt, esquema(tipo), claves["ANTHROPIC_API_KEY"])
        print(f"  tokens {uso}", file=sys.stderr)
        cache.write_text(json.dumps(r, ensure_ascii=False, indent=2)); res[nombre] = r

    def a_linea(nombre, m):
        if m is None: return None, "sin Mención"
        if nombre == "A":
            idx = [i for i, f in enumerate(filas) if f["hora"] == m]
            return (idx[0], "ok") if idx else (None, f"hora inexistente {m}")
        return (m, "ok") if 0 <= m < len(filas) else (None, f"línea inexistente {m}")

    items = []
    for nombre in ("A", "B"):
        r = res[nombre]
        for parte, lista, campo in (("Tarea", r["tareas"], "descripcion"), ("Decisión", r["decisiones"], "texto"), ("Pendiente", r["pendientes"], "texto")):
            for i, x in enumerate(lista):
                linea, estado = a_linea(nombre, x["mencion"])
                items.append({"variante": nombre, "parte": parte, "n": i, "texto": x[campo], "crudo": x["mencion"], "linea": linea, "estado": estado})

    destino = salida / ("audio" + audio.suffix)
    if not destino.exists(): shutil.copy(audio, destino)
    html = (AQUI / "plantilla.html").read_text().replace("__DATOS__", json.dumps({"filas": filas, "items": items, "audio": destino.name}, ensure_ascii=False))
    (salida / "mencion.html").write_text(html)
    for nombre in ("A", "B"):
        its = [x for x in items if x["variante"] == nombre]
        print(nombre, {e: sum(1 for x in its if x["estado"].startswith(e)) for e in ("ok", "sin", "hora", "línea")}, f"de {len(its)}")
    print(salida / "mencion.html")

if __name__ == "__main__":
    main()
