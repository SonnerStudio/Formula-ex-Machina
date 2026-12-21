#!/usr/bin/env python3
"""Extrahiert Formelkatalog, Sprachen und UI-Texte aus den Swift-Quellen
des Repositories SonnerStudio/Formula-ex-Machina in JSON-Assets fuer Android.
Liest die Quellen nur als Text; es wird kein Swift-Code ausgefuehrt.
"""
import json
import os
import re
import sys

TOOLS = os.path.dirname(os.path.abspath(__file__))
ANDROID = os.path.dirname(TOOLS)
# Lokale Arbeitskopie: Repository liegt als ../repo daneben.
# Im Repository selbst liegt android/ direkt neben Sources/.
if os.path.isdir(os.path.join(ANDROID, "..", "repo", "Sources")):
    REPO = os.path.normpath(os.path.join(ANDROID, "..", "repo"))
else:
    REPO = os.path.normpath(os.path.join(ANDROID, ".."))
OUT = os.path.join(ANDROID, "app/src/main/assets")
os.makedirs(OUT, exist_ok=True)


def read(rel):
    with open(os.path.join(REPO, rel), encoding="utf-8") as f:
        return f.read()


def swift_string(text, start):
    """Liest einen Swift-String ab Position start (\"...\" oder #\"...\"#).
    Gibt (wert, ende) zurueck."""
    if text.startswith('#"', start):
        end = text.index('"#', start + 2)
        return text[start + 2:end], end + 2
    assert text[start] == '"', text[start:start + 40]
    out = []
    i = start + 1
    while i < len(text):
        c = text[i]
        if c == "\\":
            n = text[i + 1]
            out.append({"n": "\n", "t": "\t", '"': '"', "\\": "\\"}.get(n, n))
            i += 2
        elif c == '"':
            return "".join(out), i + 1
        else:
            out.append(c)
            i += 1
    raise ValueError("unterminierter String")


def field(block, name):
    m = re.search(r"\b" + name + r":\s*(#?\"|)", block)
    if not m:
        return None
    return swift_string(block, m.start(1))[0]


def split_blocks(text, marker):
    """Zerlegt Text an marker und schneidet jeden Block bis zum naechsten marker."""
    parts = text.split(marker)
    return parts[1:]


# ---------------------------------------------------------------- Katalog
catalog_src = read("Sources/FormulaExMachinaKit/FormulaCatalog.swift")

categories = []
for block in split_blocks(catalog_src.split("var list")[0], "FormulaCategoryItem("):
    subs_m = re.search(r"subcategories:\s*\[(.*?)\]", block, re.S)
    subs = re.findall(r'"([^"]*)"', subs_m.group(1)) if subs_m else []
    categories.append({
        "id": field(block, "id"),
        "name": field(block, "name"),
        "icon": field(block, "iconName"),
        "subcategories": subs,
    })

formulas = []
for block in split_blocks(catalog_src, "list.append(FormulaItem("):
    variables = []
    for vb in split_blocks(block, "FormulaVariable("):
        cat_m = re.search(r"unitCategory:\s*\.(\w+)", vb)
        variables.append({
            "symbol": field(vb, "symbol"),
            "name": field(vb, "name"),
            "defaultUnit": field(vb, "defaultUnit"),
            "unitCategory": cat_m.group(1) if cat_m else "dimensionless",
        })
        if len(variables) > 12:
            break
    formulas.append({
        "id": field(block, "id"),
        "name": field(block, "name"),
        "category": field(block, "category"),
        "subcategory": field(block, "subcategory"),
        "rawEquation": field(block, "rawEquation"),
        "latex": field(block, "latex"),
        "description": field(block, "description"),
        "variables": variables,
    })

# ------------------------------------------------------- Neue Formeln dazu
with open(os.path.join(TOOLS, "new_formulas.json"), encoding="utf-8") as f:
    additions = json.load(f)
for add in additions["categories_add"]:
    for cat in categories:
        if cat["name"] == add["category"] and add["subcategory"] not in cat["subcategories"]:
            cat["subcategories"].append(add["subcategory"])
existing_ids = {f["id"] for f in formulas}
# Seit 2026-12-21 stehen die neuen Formeln auch im Swift-Katalog;
# dann nur Beispielwerte und englische Texte aus der JSON ergaenzen.
by_id = {f["id"]: f for f in formulas}
for add_f in additions["formulas"]:
    if add_f["id"] in by_id:
        target = by_id[add_f["id"]]
        for key in ("examples", "name_en", "description_en"):
            if key in add_f and key not in target:
                target[key] = add_f[key]
formulas.extend(f for f in additions["formulas"] if f["id"] not in existing_ids)

# ---------------------------------------------------------------- Sprachen
lang_src = read("Sources/FormulaExMachinaKit/Languages.swift")
languages = []
for block in split_blocks(lang_src, "LanguageItem("):
    if "public" in block[:40]:
        continue
    code = field(block, "code")
    if not code:
        continue
    languages.append({
        "code": code,
        "name": field(block, "name"),
        "nativeName": field(block, "nativeName"),
        "flag": field(block, "flag"),
    })

# ------------------------------------------------------------- UI-Texte
l10n_src = read("Sources/FormulaExMachinaKit/LocalizationService.swift")
key_map = dict(re.findall(r'case (\w+) = "([^"]+)"', l10n_src))
ui = {}
for m in re.finditer(r'dict\["(\w+)"\] = \[(.*?)\n        \]', l10n_src, re.S):
    code, body = m.group(1), m.group(2)
    entries = {}
    for km in re.finditer(r"\.(\w+):\s*(#?\"|)", body):
        key = key_map.get(km.group(1), km.group(1))
        entries[key] = swift_string(body, km.start(2))[0]
    ui[code] = entries


def parse_switch(func_name):
    """Parst localizedX-Switches: case "id": if lang == "zh" { return ".." } return ".." """
    start = l10n_src.index("func " + func_name)
    rest = l10n_src[start:]
    nxt = rest.find("\n    public func", 10)
    body = rest[:nxt if nxt > 0 else len(rest)]
    result = {}
    for cm in re.finditer(r'case "([^"]+)":(.*?)(?=\n        case |\n        default:)', body, re.S):
        cid, cbody = cm.group(1), cm.group(2)
        per_lang = {}
        for lm in re.finditer(r'if languageCode == "(\w+)" \{ return (#?")', cbody):
            per_lang[lm.group(1)] = swift_string(cbody, lm.start(2))[0]
        # letzter return ohne Bedingung = Englisch/Fallback
        returns = list(re.finditer(r'return (#?")', cbody))
        if returns:
            last = returns[-1]
            # nur wenn dieser return nicht zu einem if gehoert
            prefix = cbody[max(0, last.start() - 40):last.start()]
            if "if languageCode" not in prefix:
                per_lang["en"] = swift_string(cbody, last.start(1))[0]
        # Ternärform: return languageCode == "zh" ? "x" : "y"
        tm = re.search(r'return languageCode == "(\w+)" \? (#?")', cbody)
        if tm:
            val, end = swift_string(cbody, tm.start(2))
            per_lang[tm.group(1)] = val
            colon = cbody.index(":", end)
            q = cbody.index('"', colon)
            per_lang["en"] = swift_string(cbody, q)[0]
        if per_lang:
            result[cid] = per_lang
    return result


formula_names = parse_switch("localizedFormulaName")
formula_descs = parse_switch("localizedFormulaDesc")
subcategories_l10n = parse_switch("localizedSubcategory")
variable_names = parse_switch("localizedVariableName")

for f in formulas:
    if f["id"] in formula_names:
        f["name_i18n"] = formula_names[f["id"]]
    elif f.get("name_en"):
        f["name_i18n"] = {"en": f["name_en"]}
    if f["id"] in formula_descs:
        f["description_i18n"] = formula_descs[f["id"]]
    elif f.get("description_en"):
        f["description_i18n"] = {"en": f["description_en"]}
    f.pop("name_en", None)
    f.pop("description_en", None)

catalog = {
    "version": "0.1.0",
    "sourceVersion": read("VERSION").strip(),
    "categories": categories,
    "formulas": formulas,
}
i18n = {
    "languages": languages,
    "ui": ui,
    "subcategories": subcategories_l10n,
    "variableNames": variable_names,
}

with open(os.path.join(OUT, "catalog.json"), "w", encoding="utf-8") as f:
    json.dump(catalog, f, ensure_ascii=False, separators=(",", ":"))
with open(os.path.join(OUT, "i18n.json"), "w", encoding="utf-8") as f:
    json.dump(i18n, f, ensure_ascii=False, separators=(",", ":"))

print(f"Kategorien: {len(categories)}")
print(f"Formeln: {len(formulas)}")
print(f"Sprachen: {len(languages)}")
print(f"UI-Sprachen: {len(ui)}, Keys de: {len(ui.get('de', {}))}")
print(f"Formelnamen lokalisiert: {len(formula_names)}, Beschreibungen: {len(formula_descs)}")
bad = [f["id"] for f in formulas if not f["rawEquation"] or not f["variables"]]
print("Formeln ohne Gleichung/Variablen:", bad)
ids = [f["id"] for f in formulas]
print("Doppelte IDs:", [i for i in set(ids) if ids.count(i) > 1])
for name in ("catalog.json", "i18n.json"):
    print(name, os.path.getsize(os.path.join(OUT, name)), "Bytes")
