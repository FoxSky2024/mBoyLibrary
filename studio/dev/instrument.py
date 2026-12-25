#!/usr/bin/env python3
"""Prepara la version Dev de GPokeSky: cambia los valores del codigo por llamadas a Lv (editables en vivo desde Studio).

Las claves son "ruta#posicion" con la posicion en unidades UTF-16 del archivo original, igual que en Studio.
Las expresiones regulares deben ser identicas a las de Studio.kt.
"""
import os, re, shutil, sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SRC = os.path.join(ROOT, "app", "src", "main", "java")
DEV = os.path.join(SRC, "app", "gbalibrary", "dev")

RX = [
    ("COLOR", re.compile(r"Color\(0x([0-9A-Fa-f]{8})\)")),
    ("SIZE", re.compile(r"(\d+(?:\.\d+)?)\.sp\b")),
    ("DIM", re.compile(r"(\d+(?:\.\d+)?)\.dp\b")),
    ("MS", re.compile(r"(?:tween\(\s*(?:durationMillis\s*=\s*)?|durationMillis\s*=\s*|delayMillis\s*=\s*)(\d+)")),
    ("TEXT", re.compile(r'\b(?:Text|MiniChip|AppButton|AppChip|Subtitle|Dim)\(\s*"([^"\\$\n]{2,80})"')),
    ("FLOAT", re.compile(r"(?:alpha\s*=\s*|\.alpha\(|\.weight\(|fillMax(?:Width|Height|Size)\(|dampingRatio\s*=\s*|stiffness\s*=\s*)(\d+(?:\.\d+)?)f\b")),
    ("FWEIGHT", re.compile(r"(?<![\w.])FontWeight\.(Thin|ExtraLight|Light|Normal|Medium|SemiBold|Bold|ExtraBold|Black)\b")),
]

def u16(s):
    return len(s.encode("utf-16-le")) // 2

def inside_string(line, col):
    n = 0; i = 0
    while i < col:
        c = line[i]
        if c == "\\": i += 2; continue
        if c == "'" and i + 2 < len(line) and line[i + 2] == "'": i += 3; continue
        if c == '"': n += 1
        i += 1
    return n % 2 == 1

def instrument(rel, text):
    lines = text.split("\n")
    out = []
    base = 0
    count = 0
    for line in lines:
        tr = line.strip()
        new = line
        if not (tr.startswith("//") or tr.startswith("*") or tr.startswith("/*") or tr.startswith("import ")):
            edits = []
            for kind, rx in RX:
                for m in rx.finditer(line):
                    g = m.group(1)
                    gs, ge = m.start(1), m.end(1)
                    if kind != "TEXT" and inside_string(line, gs):
                        continue
                    key = "%s#%d" % (rel, base + u16(line[:gs]))
                    if kind == "COLOR":
                        a, b, rep = m.start(0), m.end(0), 'Lv.color("%s", 0x%sL)' % (key, g)
                    elif kind == "SIZE":
                        a, b, rep = m.start(0), m.end(0), 'Lv.sp("%s", %sf)' % (key, g)
                    elif kind == "DIM":
                        a, b, rep = m.start(0), m.end(0), 'Lv.dp("%s", %sf)' % (key, g)
                    elif kind == "MS":
                        a, b, rep = gs, ge, 'Lv.ms("%s", %s)' % (key, g)
                    elif kind == "TEXT":
                        a, b, rep = gs - 1, ge + 1, 'Lv.t("%s", "%s")' % (key, g)
                    elif kind == "FLOAT":
                        a, b, rep = gs, ge + 1, 'Lv.f("%s", %sf)' % (key, g)
                    else:
                        a, b, rep = m.start(0), m.end(0), 'Lv.fw("%s", "%s")' % (key, g)
                    edits.append((a, b, rep))
            # sin solapes; de derecha a izquierda
            edits.sort()
            ok = []
            last = -1
            for e in edits:
                if e[0] >= last:
                    ok.append(e); last = e[1]
            for a, b, rep in reversed(ok):
                new = new[:a] + rep + new[b:]
            count += len(ok)
        out.append(new)
        base += u16(line) + 1
    return "\n".join(out), count

def main():
    shutil.rmtree(DEV, ignore_errors=True)
    os.makedirs(DEV)
    for f in ("Lv.kt", "DevServer.kt"):
        shutil.copy(os.path.join(ROOT, "studio", "dev", f), os.path.join(DEV, f))
    total = 0; files = 0
    for dp, dn, fn in os.walk(SRC):
        if os.path.abspath(dp).startswith(DEV):
            continue
        for f in fn:
            if not f.endswith(".kt"):
                continue
            p = os.path.join(dp, f)
            rel = os.path.relpath(p, ROOT).replace(os.sep, "/")
            with open(p, encoding="utf-8", newline="") as fh:
                text = fh.read()
            new, n = instrument(rel, text)
            if n:
                new = re.sub(r"^(package [^\n]+)", lambda m: m.group(1) + "\n\nimport app.gbalibrary.dev.Lv", new, count=1, flags=re.M)
                with open(p, "w", encoding="utf-8", newline="") as fh:
                    fh.write(new)
                total += n; files += 1
    print("Instrumentados %d valores en %d archivos" % (total, files))

    # arranque del servidor en la Application
    app = os.path.join(SRC, "app", "gbalibrary", "GbaApp.kt")
    t = open(app, encoding="utf-8").read()
    if "DevServer.start" not in t:
        t = t.replace("        super.onCreate()\n", "        super.onCreate()\n        app.gbalibrary.dev.DevServer.start(this)\n", 1)
        open(app, "w", encoding="utf-8").write(t)
    # otra identidad (convive con la app normal) y nombre
    g = os.path.join(ROOT, "app", "build.gradle.kts")
    t = open(g, encoding="utf-8").read()
    if 'applicationIdSuffix = ".dev"' not in t:
        t = t.replace("        release {\n", '        release {\n            applicationIdSuffix = ".dev"\n', 1)
        t = t.replace('archivesName.set("GPokeSky")', 'archivesName.set("GPokeSky-Live")')
        open(g, "w", encoding="utf-8").write(t)
    m = os.path.join(ROOT, "app", "src", "main", "AndroidManifest.xml")
    t = open(m, encoding="utf-8").read()
    t = t.replace('android:label="GPokeSky"', 'android:label="GPokeSky Live"')
    open(m, "w", encoding="utf-8").write(t)

if __name__ == "__main__":
    main()
