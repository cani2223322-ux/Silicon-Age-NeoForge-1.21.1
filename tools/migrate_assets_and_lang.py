#!/usr/bin/env python3
"""
migrate_assets_and_lang.py

Migrates and normalizes all legacy 1.7.10 SiliconAge assets into NeoForge 1.21.1 layout:
  * textures: blocks/ -> block/, items/ -> item/, camelCase -> snake_case,
              .png / .png.mcmeta kept paired, .mcmeta JSON & frame count validated
  * sounds  : .ogg paths and sounds.json event keys/names normalized to snake_case
  * lang    : ru_RU.lang / en_US.lang -> ru_ru.json / en_us.json (preserving exact
              whitespace in values, keeping all legacy keys + adding 1.21.1 block./item. keys,
              asserting 0 U+00D7 '×' and 0 guillemets '«»' in ru_ru.json)
  * writes tools/asset-rename-map.json with 1:1 texture and sound rename maps
"""

from __future__ import annotations

import json
import re
import shutil
import struct
from pathlib import Path
from typing import Any, Callable

LEGACY_DIR = Path("D:/AI/Claude/MineMod/SiliconAge/src/main/resources/assets/siliconage")
TARGET_DIR = Path("D:/AI/Claude/MineMod/Silicon Age NeoForge 1.21.1/src/main/resources/assets/siliconage")
MAP_FILE = Path("D:/AI/Claude/MineMod/Silicon Age NeoForge 1.21.1/tools/asset-rename-map.json")

_SNAKE_ALLOWED_RE = re.compile(r"^[a-z0-9._/-]+$")
_MULTI_UNDERSCORE_RE = re.compile(r"_+")


def camel_to_snake(s: str) -> str:
    s = re.sub(r"([A-Z]+)([A-Z][a-z])", r"\1_\2", s)
    s = re.sub(r"([a-z0-9])([A-Z])", r"\1_\2", s)
    s = s.lower()
    s = _MULTI_UNDERSCORE_RE.sub("_", s)
    return s.strip("_") if not s.startswith("_") else s


def png_dimensions(path: Path) -> tuple[int, int] | None:
    raw = path.read_bytes()
    if len(raw) >= 24 and raw[:8] == b"\x89PNG\r\n\x1a\n" and raw[12:16] == b"IHDR":
        w, h = struct.unpack(">II", raw[16:24])
        return w, h
    return None


def map_texture_rel(rel: Path) -> Path:
    parts = list(rel.parts)
    filename = parts[-1]
    dir_parts = parts[:-1]

    new_dirs: list[str] = []
    for idx, seg in enumerate(dir_parts):
        if idx == 0 and seg == "blocks":
            new_dirs.append("block")
        elif idx == 0 and seg == "items":
            new_dirs.append("item")
        else:
            new_dirs.append(camel_to_snake(seg))

    if filename.endswith(".png.mcmeta"):
        stem = filename[: -len(".png.mcmeta")]
        new_filename = camel_to_snake(stem) + ".png.mcmeta"
    elif filename.endswith(".png"):
        stem = filename[: -len(".png")]
        new_filename = camel_to_snake(stem) + ".png"
    else:
        new_filename = camel_to_snake(filename)

    return Path(*new_dirs, new_filename) if new_dirs else Path(new_filename)


def migrate_textures() -> tuple[dict[str, str], int, int]:
    tex_root = LEGACY_DIR / "textures"
    if not tex_root.is_dir():
        raise AssertionError(f"Missing legacy textures dir: {tex_root}")

    target_tex_root = TARGET_DIR / "textures"
    if target_tex_root.exists():
        shutil.rmtree(target_tex_root)

    mapping: dict[str, str] = {}
    seen_targets: dict[str, str] = {}
    png_count = 0
    mcmeta_count = 0

    for src in sorted(tex_root.rglob("*")):
        if not src.is_file():
            continue

        old_rel = src.relative_to(tex_root)
        new_rel = map_texture_rel(old_rel)
        old_rel_s = old_rel.as_posix()
        new_rel_s = new_rel.as_posix()

        if not _SNAKE_ALLOWED_RE.fullmatch(new_rel_s):
            raise AssertionError(f"Invalid texture path '{new_rel_s}' from '{old_rel_s}'")

        if new_rel_s in seen_targets:
            raise AssertionError(
                f"Target path collision: '{old_rel_s}' and '{seen_targets[new_rel_s]}' -> '{new_rel_s}'"
            )
        seen_targets[new_rel_s] = old_rel_s

        if old_rel_s.endswith(".png.mcmeta"):
            meta_obj = json.loads(src.read_text(encoding="utf-8"))
            paired_png = src.with_name(src.name[: -len(".mcmeta")])
            if paired_png.is_file():
                dims = png_dimensions(paired_png)
                if dims and dims[0] > 0:
                    max_frames = max(1, dims[1] // dims[0])
                    frames = (meta_obj.get("animation") or {}).get("frames")
                    if isinstance(frames, list):
                        for fr in frames:
                            idx = fr.get("index") if isinstance(fr, dict) else fr
                            if isinstance(idx, int) and (idx < 0 or idx >= max_frames):
                                raise AssertionError(
                                    f"Bad animation frame {idx} >= {max_frames} in {src}"
                                )
            mcmeta_count += 1
        elif old_rel_s.endswith(".png"):
            png_count += 1

        dst = target_tex_root / new_rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, dst)
        mapping[old_rel_s] = new_rel_s

    return mapping, png_count, mcmeta_count


def _normalize_sound_name(name: str, *, is_event: bool = False) -> str:
    sep = "." if is_event else "/"
    normalized = sep.join(camel_to_snake(part) for part in name.split(sep))
    if not _SNAKE_ALLOWED_RE.fullmatch(normalized):
        raise AssertionError(f"Invalid normalized sound name: '{normalized}' (from '{name}')")
    return normalized


def migrate_sounds() -> tuple[dict[str, str], int, int]:
    sounds_root = LEGACY_DIR / "sounds"
    target_sounds_root = TARGET_DIR / "sounds"
    if target_sounds_root.exists():
        shutil.rmtree(target_sounds_root)

    ogg_count = 0
    if sounds_root.is_dir():
        seen_targets: dict[str, str] = {}
        for src in sorted(sounds_root.rglob("*.ogg")):
            if not src.is_file():
                continue
            old_rel = src.relative_to(sounds_root)
            parts = list(old_rel.parts)
            stem = parts[-1][: -len(".ogg")]
            new_parts = [camel_to_snake(p) for p in parts[:-1]] + [camel_to_snake(stem) + ".ogg"]
            new_rel = Path(*new_parts)
            new_rel_s = new_rel.as_posix()
            if new_rel_s in seen_targets:
                raise AssertionError(f"Sound collision: {old_rel} vs {seen_targets[new_rel_s]}")
            seen_targets[new_rel_s] = old_rel.as_posix()
            dst = target_sounds_root / new_rel
            dst.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(src, dst)
            ogg_count += 1

    event_map: dict[str, str] = {}
    legacy_json = LEGACY_DIR / "sounds.json"
    if legacy_json.is_file():
        legacy_data = json.loads(legacy_json.read_text(encoding="utf-8"))
        new_data: dict[str, Any] = {}
        for old_key, event in legacy_data.items():
            new_key = _normalize_sound_name(old_key, is_event=True)
            if new_key in new_data:
                raise AssertionError(f"Duplicate sound event key: {new_key}")
            new_ev = dict(event)
            if "sounds" in new_ev and isinstance(new_ev["sounds"], list):
                ns = []
                for entry in new_ev["sounds"]:
                    if isinstance(entry, str):
                        ns.append(_normalize_sound_name(entry))
                    elif isinstance(entry, dict):
                        ne = dict(entry)
                        if isinstance(ne.get("name"), str):
                            ne["name"] = _normalize_sound_name(
                                ne["name"], is_event=(ne.get("type") == "event")
                            )
                        ns.append(ne)
                new_ev["sounds"] = ns
            new_data[new_key] = new_ev
            event_map[old_key] = new_key

        (TARGET_DIR / "sounds.json").write_text(
            json.dumps(new_data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )

    return event_map, ogg_count, len(event_map)


def parse_lang_file(path: Path) -> dict[str, str]:
    entries: dict[str, str] = {}
    with path.open("r", encoding="utf-8") as fh:
        for raw in fh:
            line = raw.rstrip("\r\n")
            if not line.strip() or line.lstrip().startswith("#") or "=" not in line:
                continue
            key, value = line.split("=", 1)
            key = key.strip().replace("\u00d7", "x")
            value = value.replace("\u00d7", "x")
            if key:
                entries[key] = value
    return entries


LangRule = tuple[re.Pattern[str], Callable[[re.Match[str]], str]]

_LANG_KEY_RULES: list[LangRule] = [
    (
        re.compile(r"^tile\.siliconage\.oreSC\.(.+)\.name$"),
        lambda m: f"block.siliconage.{camel_to_snake(m.group(1))}_ore",
    ),
    (
        re.compile(r"^tile\.siliconage\.cableSC\.(.+)\.name$"),
        lambda m: f"block.siliconage.cable_{camel_to_snake(m.group(1))}",
    ),
    (
        re.compile(r"^tile\.siliconage\.pipeSC\.(.+)\.name$"),
        lambda m: f"block.siliconage.pipe_{camel_to_snake(m.group(1))}",
    ),
    (
        re.compile(r"^tile\.siliconage\.(?:machineSC|machineSC2|machineSC3)\.(.+)\.name$"),
        lambda m: f"block.siliconage.{camel_to_snake(m.group(1))}",
    ),
    (
        re.compile(r"^tile\.siliconage\.(?:generatorSC|generatorSC2)\.(.+)\.name$"),
        lambda m: f"block.siliconage.{camel_to_snake(m.group(1))}",
    ),
    (
        re.compile(r"^tile\.siliconage\.(.+)\.name$"),
        lambda m: f"block.siliconage.{camel_to_snake(m.group(1).replace('.', '_'))}",
    ),
    (
        re.compile(r"^item\.siliconage\.(.+)\.name$"),
        lambda m: f"item.siliconage.{camel_to_snake(m.group(1).replace('.', '_'))}",
    ),
]


def build_lang_modern(entries: dict[str, str], *, is_ru: bool) -> tuple[dict[str, str], int, int]:
    out: dict[str, str] = dict(entries)
    orig_count = len(out)
    gen_count = 0

    for key, value in entries.items():
        for pat, builder in _LANG_KEY_RULES:
            m = pat.match(key)
            if m:
                mod_key = builder(m)
                if mod_key not in out:
                    out[mod_key] = value
                    gen_count += 1
                # Also add deepslate ore translation automatically for the 16 mineral ores
                if pat is _LANG_KEY_RULES[0][0]:
                    ore_id = camel_to_snake(m.group(1))
                    ds_key = f"block.siliconage.deepslate_{ore_id}_ore"
                    if ds_key not in out:
                        out[ds_key] = f"Глубинносланцевая {value[0].lower()}{value[1:]}" if is_ru else f"Deepslate {value}"
                        gen_count += 1
                break

    return out, orig_count, gen_count


def check_lang_output(name: str, data: dict[str, str], *, forbid_guillemets: bool) -> str:
    text = json.dumps(data, ensure_ascii=False, indent=2)
    if "\u00d7" in text:
        raise AssertionError(f"{name}: forbidden U+00D7 (×) found!")
    if forbid_guillemets:
        for bad in ("\u00ab", "\u00bb"):
            if bad in text:
                raise AssertionError(f"{name}: forbidden guillemet U+{ord(bad):04X} found!")
    return text


def main() -> None:
    TARGET_DIR.mkdir(parents=True, exist_ok=True)
    textures_map, png_files, mcmeta_files = migrate_textures()
    sounds_map, ogg_files, sound_events = migrate_sounds()

    ru_legacy = parse_lang_file(LEGACY_DIR / "lang" / "ru_RU.lang")
    en_legacy = parse_lang_file(LEGACY_DIR / "lang" / "en_US.lang")

    ru_data, ru_orig, ru_gen = build_lang_modern(ru_legacy, is_ru=True)
    en_data, en_orig, en_gen = build_lang_modern(en_legacy, is_ru=False)

    ru_text = check_lang_output("ru_ru.json", ru_data, forbid_guillemets=True)
    en_text = check_lang_output("en_us.json", en_data, forbid_guillemets=False)

    lang_dir = TARGET_DIR / "lang"
    lang_dir.mkdir(parents=True, exist_ok=True)
    (lang_dir / "ru_ru.json").write_text(ru_text + "\n", encoding="utf-8")
    (lang_dir / "en_us.json").write_text(en_text + "\n", encoding="utf-8")

    MAP_FILE.parent.mkdir(parents=True, exist_ok=True)
    MAP_FILE.write_text(
        json.dumps({"textures": textures_map, "sounds": sounds_map}, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    print("=== ASSET & LOCALIZATION MIGRATION COMPLETE ===")
    print(f"PNG textures copied : {png_files}")
    print(f".png.mcmeta copied  : {mcmeta_files}")
    print(f".ogg sounds copied  : {ogg_files}")
    print(f"Sound events mapped : {sound_events}")
    print(f"ru_ru.json keys     : {ru_orig} legacy + {ru_gen} modern = {len(ru_data)} total (U+00D7=0, guillemets=0)")
    print(f"en_us.json keys     : {en_orig} legacy + {en_gen} modern = {len(en_data)} total (U+00D7=0)")


if __name__ == "__main__":
    main()
