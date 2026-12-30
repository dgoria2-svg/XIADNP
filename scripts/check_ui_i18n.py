#!/usr/bin/env python3
"""Gate the release UI: localized resources, positional formats and hardcoded labels.

Deliberately does not scan protocol constants (OMA/FIL), numeric algorithms,
debug-only inspection renderers or logs; those are not app UI strings.
"""
from __future__ import annotations

import re
from pathlib import Path
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
ANDROID = "{http://schemas.android.com/apk/res/android}"
# 20 idiomas con tabla completa; pt-rBR es una variante regional adicional.
REQUIRED_LOCALES = (
    "", "-es", "-en", "-pt", "-pt-rBR", "-fr", "-hi", "-ar", "-zh-rCN",
    "-bn", "-in", "-ur", "-ru", "-de", "-ja", "-mr", "-vi", "-te",
    "-sw", "-ha", "-tr", "-ta",
)
UI_ATTRS = {"text", "hint", "title", "subtitle", "label", "summary",
            "contentDescription", "dialogTitle", "dialogMessage",
            "positiveButtonText", "negativeButtonText"}
FORMAT_ARG = re.compile(r"%([1-9]\d*)\$([-+# 0,(.\d]*)([a-zA-Z])")
HARD_CODE = [
    re.compile(r'Toast\.makeText\(\s*[^,]+\s*,\s*"', re.DOTALL),
    re.compile(r'\.text\s*=\s*"'),
    re.compile(r'\.contentDescription\s*=\s*"'),
    re.compile(r'\bsetText\(\s*"'),
    re.compile(r'\bdrawText\(\s*"'),
    re.compile(r'\bdrawText\(\s*listOf\(\s*"'),
    re.compile(r'\.text\s*=\s*if[^\n]*?\)\s*"'),
    re.compile(r'\bcontentDescription\s*=\s*"'),
    re.compile(r'\bmakeButton3250\(\s*"'),
]
USER_UI = (
    "app/src/main/java/com/dg/precaldnp/ui/StillCaptureActivity.kt",
    "app/src/main/java/com/dg/precaldnp/ui/PrecalLateralMotionGuide3250.kt",
    "app/src/main/java/com/dg/precaldnp/ui/share/DnpLabSinglePagePdf3250.kt",
    "app/src/main/java/com/dg/precaldnp/ui/DnpFaceCaptureActivity.kt",
    "app/src/main/java/com/dg/precaldnp/ui/ResultsPrecalActivity.kt",
    "app/src/main/java/com/dg/precaldnp/ui/ResultsActivity.kt",
    "app/src/main/java/com/dg/precaldnp/ui/ManualBoxActivity3250.kt",
    "app/src/main/java/com/dg/precaldnp/ui/WelcomeActivity.kt",
    "app/src/main/java/com/dg/precaldnp/ui/InstructionsActivity.kt",
    "app/src/main/java/com/dg/precaldnp/ui/WorkMaskMetricDiagramView3250.kt",
    "app/src/main/java/com/dg/precaldnp/overlay/DnpFilOverlayFrame3250.kt",
    "app/src/main/java/com/dg/precaldnp/ui/share/DnpPdfExporter3250.kt",
    "app/src/main/java/com/dg/precaldnp/billing/PlayBilling3250.kt",
)


def extract(path: Path) -> dict[str, str]:
    result: dict[str, str] = {}
    for item in ET.parse(path).getroot():
        if item.tag != "string":
            continue
        key = item.get("name")
        if not key or item.get("translatable") == "false":
            continue
        if key in result:
            raise ValueError(f"{path}: duplicate string resource {key}")
        result[key] = "".join(item.itertext())
    return result


def placeholders(value: str) -> tuple[str, ...]:
    return tuple(sorted(f"{m[1]}:{m[3].lower()}" for m in FORMAT_ARG.finditer(value)))


def check() -> list[str]:
    errors: list[str] = []
    values: dict[str, dict[str, str]] = {}
    for locale in REQUIRED_LOCALES:
        folder = RES / f"values{locale}"
        try:
            if not folder.is_dir():
                raise ValueError(f"Missing resource directory: {folder}")
            table: dict[str, str] = {}
            for path in sorted(folder.glob("*.xml")):
                entries = extract(path)
                duplicate = table.keys() & entries.keys()
                if duplicate:
                    raise ValueError(f"{folder}: duplicate keys across files: {sorted(duplicate)}")
                table.update(entries)
            values[locale] = table
        except (OSError, ValueError, ET.ParseError) as exc:
            errors.append(str(exc))
    if "" in values:
        base = values[""]
        for locale, table in values.items():
            missing = sorted(set(base) - set(table))
            extra = sorted(set(table) - set(base))
            if missing:
                errors.append(f"values{locale}: missing translations: {missing}")
            if extra:
                errors.append(f"values{locale}: extra keys: {extra}")
            for key in base.keys() & table.keys():
                if re.search(r"@TERM\d+@", table[key]):
                    errors.append(f"values{locale}/{key}: untranslated token")
                if placeholders(base[key]) != placeholders(table[key]):
                    errors.append(f"values{locale}/{key}: format argument mismatch")

    for path in (RES / "layout").glob("*.xml"):
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError as exc:
            errors.append(f"{path}: {exc}")
            continue
        for node in root.iter():
            for attr, value in node.attrib.items():
                if not attr.startswith(ANDROID):
                    continue
                if attr[len(ANDROID):] not in UI_ATTRS:
                    continue
                if value and not value.startswith(("@", "?")):
                    errors.append(f"{path}: literal UI attribute {attr}={value!r}")

    for relative in USER_UI:
        path = ROOT / relative
        if not path.is_file():
            errors.append(f"UI source missing: {relative}")
            continue
        source = path.read_text(encoding="utf-8")
        # Avoid matching explicit comments. This guard addresses direct
        # user-visible literals, not protocol constants nor logs.
        code = "\n".join(line if not line.lstrip().startswith(("//", "*"))
                         else "" for line in source.splitlines())
        for pattern in HARD_CODE:
            for match in pattern.finditer(code):
                line = code.count("\n", 0, match.start()) + 1
                errors.append(f"{relative}:{line}: literal UI text ({pattern.pattern})")
    return errors


if __name__ == "__main__":
    failures = check()
    if failures:
        for failure in failures:
            print(f"FAIL: {failure}")
        raise SystemExit(1)
    print("UI i18n gate passed: all 22 merged resource tables match, formats agree, "
          "XML labels and primary UI text have no direct literals.")
