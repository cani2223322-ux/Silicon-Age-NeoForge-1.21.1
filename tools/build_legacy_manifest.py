#!/usr/bin/env python3
"""
build_legacy_manifest.py

Extracts 100% of legacy 1.7.10 Silicon Age content registrations (all 16 internal registries,
all metadata/enum variants, fluids, tile entities, and mod entities, excluding SiliconAgeAE2 hooks)
and produces tools/legacy-content-manifest.json with collision-free 1.21.1 snake_case IDs.
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

SRC_ROOT = Path("D:/AI/Claude/MineMod/SiliconAge/src/main/java/com/sc")
OUT_PATH = Path("D:/AI/Claude/MineMod/Silicon Age NeoForge 1.21.1/tools/legacy-content-manifest.json")

VALID_121_ID = re.compile(r"^[a-z0-9_]+$")
_MULTI_UNDERSCORE = re.compile(r"_+")


def camel_to_snake(s: str) -> str:
    s = re.sub(r"([A-Z]+)([A-Z][a-z])", r"\1_\2", s)
    s = re.sub(r"([a-z0-9])([A-Z])", r"\1_\2", s)
    s = _MULTI_UNDERSCORE.sub("_", s.lower()).strip("_")
    return s


def _skip_quoted(src: str, i: int, quote: str) -> int:
    n = len(src)
    i += 1
    while i < n:
        ch = src[i]
        if ch == "\\":
            i += 2
            continue
        if ch == quote:
            return i + 1
        i += 1
    return n


def strip_comments(src: str) -> str:
    out: list[str] = []
    i, n = 0, len(src)
    while i < n:
        ch = src[i]
        if ch in ('"', "'"):
            j = _skip_quoted(src, i, ch)
            out.append(src[i:j])
            i = j
            continue
        if ch == "/" and i + 1 < n and src[i + 1] == "/":
            j = src.find("\n", i)
            out.append("\n")
            i = n if j == -1 else j
            continue
        if ch == "/" and i + 1 < n and src[i + 1] == "*":
            j = src.find("*/", i + 2)
            out.append(" ")
            i = n if j == -1 else j + 2
            continue
        out.append(ch)
        i += 1
    return "".join(out)


def find_call_args(source: str, call_name: str) -> list[str]:
    results: list[str] = []
    pattern = re.compile(r"\b" + re.escape(call_name) + r"\s*\(")
    for m in pattern.finditer(source):
        i = m.end()
        start, depth, n = i, 1, len(source)
        while i < n and depth > 0:
            ch = source[i]
            if ch in ('"', "'"):
                i = _skip_quoted(source, i, ch)
                continue
            if ch == "(":
                depth += 1
            elif ch == ")":
                depth -= 1
                if depth == 0:
                    results.append(source[start:i])
                    break
            i += 1
    return results


def split_top_level(text: str, sep: str = ",") -> list[str]:
    parts: list[str] = []
    buf: list[str] = []
    depth, i, n = 0, 0, len(text)
    while i < n:
        ch = text[i]
        if ch in ('"', "'"):
            j = _skip_quoted(text, i, ch)
            buf.append(text[i:j])
            i = j
            continue
        if ch in "([{":
            depth += 1
        elif ch in ")]}":
            depth -= 1
        if ch == sep and depth == 0:
            parts.append("".join(buf))
            buf = []
            i += 1
            continue
        buf.append(ch)
        i += 1
    if buf:
        parts.append("".join(buf))
    return parts


def extract_enum_body(source: str, enum_name: str) -> str | None:
    m = re.search(rf"\benum\s+{re.escape(enum_name)}\b[^{{;]*\{{", source)
    if not m:
        return None
    i = m.end()
    start, depth, n = i, 1, len(source)
    while i < n and depth > 0:
        ch = source[i]
        if ch in ('"', "'"):
            i = _skip_quoted(source, i, ch)
            continue
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth == 0:
                break
        elif ch == ";" and depth == 1:
            break
        i += 1
    return source[start:i]


def parse_enum_constants(source: str, enum_name: str) -> list[tuple[str, str]]:
    body = extract_enum_body(source, enum_name)
    if body is None:
        return []
    out: list[tuple[str, str]] = []
    for raw in split_top_level(body, ","):
        chunk = raw.strip()
        if not chunk:
            continue
        chunk = re.sub(r"^(?:@[\w.]+(?:\s*\([^)]*\))?\s*)+", "", chunk).lstrip()
        m = re.match(r"([A-Za-z_][A-Za-z0-9_]*)", chunk)
        if not m:
            continue
        name = m.group(1)
        if not re.match(r"^[A-Z][A-Z0-9_]*$", name):
            continue
        rest = chunk[m.end():].lstrip()
        args = ""
        if rest.startswith("("):
            depth, j, mn = 0, 0, len(rest)
            while j < mn:
                c = rest[j]
                if c in ('"', "'"):
                    j = _skip_quoted(rest, j, c)
                    continue
                if c == "(":
                    depth += 1
                elif c == ")":
                    depth -= 1
                    if depth == 0:
                        j += 1
                        break
                j += 1
            args = rest[1 : j - 1]
        out.append((name, args))
    return out


def last_string_literal(args_list: list[str]) -> str | None:
    for part in reversed(args_list):
        m = re.fullmatch(r'"((?:[^"\\]|\\.)*)"', part.strip())
        if m:
            return m.group(1)
    return None


def main() -> int:
    if not SRC_ROOT.is_dir():
        print(f"Missing {SRC_ROOT}", file=sys.stderr)
        return 1

    texts: dict[str, str] = {}
    for p in sorted(SRC_ROOT.rglob("*.java")):
        rel = p.relative_to(SRC_ROOT).as_posix()
        if "MeConduitBridgeSC" in rel:
            continue
        texts[rel] = strip_comments(p.read_text(encoding="utf-8", errors="replace"))

    legacy_blocks: list[dict[str, str]] = []
    legacy_items: list[dict[str, str]] = []
    legacy_tiles: list[dict[str, str]] = []
    legacy_entities: list[dict[str, str]] = []

    for rel, text in texts.items():
        for args in find_call_args(text, "GameRegistry.registerBlock"):
            parts = split_top_level(args)
            lit = last_string_literal(parts)
            if lit:
                legacy_blocks.append({"file": rel, "legacy_id": lit})
        for args in find_call_args(text, "GameRegistry.registerItem"):
            parts = split_top_level(args)
            lit = last_string_literal(parts)
            if lit:
                legacy_items.append({"file": rel, "legacy_id": lit})
        for args in find_call_args(text, "GameRegistry.registerTileEntity"):
            parts = split_top_level(args)
            cls = parts[0].strip().replace(".class", "") if parts else ""
            lit = last_string_literal(parts)
            legacy_tiles.append({"file": rel, "tile_class": cls, "legacy_id": lit or cls})
        for args in find_call_args(text, "EntityRegistry.registerModEntity"):
            parts = split_top_level(args)
            cls = parts[0].strip().replace(".class", "") if parts else ""
            lit = parts[1].strip().strip('"') if len(parts) > 1 else ""
            legacy_entities.append({"file": rel, "entity_class": cls, "legacy_name": lit})

    flattened_blocks: list[dict[str, str]] = []
    flattened_items: list[dict[str, str]] = []
    fluids: list[dict[str, str]] = []

    def add_block(new_id: str, category: str, legacy_ref: str) -> None:
        flattened_blocks.append({"id": new_id, "category": category, "legacy": legacy_ref})

    def add_item(new_id: str, category: str, legacy_ref: str) -> None:
        flattened_items.append({"id": new_id, "category": category, "legacy": legacy_ref})

    # 1. Ores (16 stone + 16 deepslate = 32)
    for name, _ in parse_enum_constants(texts["util/OreEntry.java"], "OreEntry"):
        ore = camel_to_snake(name)
        add_block(f"{ore}_ore", "ore", f"oreSC:{name}")
        add_block(f"deepslate_{ore}_ore", "ore_deepslate", f"oreSC:{name}")

    # 2. Cables (9) & Pipes (4)
    for name, _ in parse_enum_constants(texts["energy/CableType.java"], "CableType"):
        add_block(f"cable_{camel_to_snake(name)}", "cable", f"cableSC:{name}")
    for name, _ in parse_enum_constants(texts["util/PipeType.java"], "PipeType"):
        add_block(f"pipe_{camel_to_snake(name)}", "pipe", f"pipeSC:{name}")

    # 3. Machines (35) & Generators (22)
    for name, _ in parse_enum_constants(texts["machine/MachineType.java"], "MachineType"):
        add_block(camel_to_snake(name), "machine", f"MachineType.{name}")
    for name, _ in parse_enum_constants(texts["energy/GeneratorType.java"], "GeneratorType"):
        add_block(f"gen_{camel_to_snake(name)}" if camel_to_snake(name) in {"tokamak"} else camel_to_snake(name), "generator", f"GeneratorType.{name}")

    # 4. Tiered energy blocks & 5 Portable Tanks
    for tier_name, _ in parse_enum_constants(texts["energy/Tier.java"], "Tier"):
        t = tier_name.lower()
        add_block(f"energy_storage_{t}", "energy_storage", f"energyStorageSC:{tier_name}")
        add_block(f"charge_pad_{t}", "charge_pad", f"chargePadSC:{tier_name}")
        add_block(f"wireless_tx_{t}", "wireless", f"wirelessTx:{tier_name}")
        add_block(f"wireless_rx_{t}", "wireless", f"wirelessRx:{tier_name}")
        add_item(f"battery_{t}", "battery", f"batterySC:{tier_name}")

    for idx, tank_tier in enumerate(("basic", "steel", "titanium", "superconducting", "singular")):
        add_block(f"tank_{tank_tier}", "tank", f"tankSC:{idx}")

    # 5. Materials (26 x 5 stages) & Silicon chain & Simple Components & Upgrades
    for cname, args in parse_enum_constants(texts["util/Material.java"], "Material"):
        parts = [p.strip() for p in split_top_level(args, ",")]
        mat = camel_to_snake(parts[0].strip('"'))
        flags = [idx < len(parts) and parts[idx] == "true" for idx in range(1, 6)]
        ov = parts[6].strip('"') if len(parts) > 6 and parts[6] != "null" else None
        dust_stem = camel_to_snake(ov) if ov else mat
        if flags[0]:
            add_item(f"crushed_{mat}_ore", "material_crushed", f"crushedOreSC:{cname}")
        if flags[1]:
            add_item(f"purified_{mat}_ore", "material_purified", f"purifiedCrushedOreSC:{cname}")
        if flags[2]:
            add_item(f"{dust_stem}_dust", "material_dust", f"dustSC:{cname}")
        if flags[3]:
            add_item(f"tiny_{mat}_dust", "material_tiny_dust", f"dustTinySC:{cname}")
        if flags[4]:
            add_item(f"{mat}_ingot", "material_ingot", f"ingotSC:{cname}")
            if mat not in ("iron", "gold", "lead"):
                add_block(f"{mat}_block", "metal_block", f"metalBlock:{cname}")

    for name, _ in parse_enum_constants(texts["util/SiliconMaterial.java"], "SiliconMaterial"):
        add_item(f"si_{camel_to_snake(name)}", "silicon_chain", f"SiliconMaterial.{name}")

    for name, _ in parse_enum_constants(texts["machine/UpgradeType.java"], "UpgradeType"):
        add_item(f"upgrade_{camel_to_snake(name)}", "upgrade", f"UpgradeType.{name}")

    # 6. Tools, Armor Suits, Weapons, Blades, Drills, Saws, Wrenches, Drill Heads
    for name, _ in parse_enum_constants(texts["util/SCToolType.java"], "SCToolType"):
        add_item(f"tool_{camel_to_snake(name)}", "tool_part", f"SCToolType.{name}")
    for suit, _ in parse_enum_constants(texts["util/ArmorSuit.java"], "ArmorSuit"):
        for piece in ("helmet", "chestplate", "leggings", "boots"):
            add_item(f"armor_{suit.lower()}_{piece}", "armor_suit", f"ArmorSuit.{suit}.{piece}")
    for name, _ in parse_enum_constants(texts["util/WeaponType.java"], "WeaponType"):
        add_item(f"weapon_{camel_to_snake(name)}", "weapon", f"WeaponType.{name}")
    for name, _ in parse_enum_constants(texts["util/BladeType.java"], "BladeType"):
        add_item(f"blade_{camel_to_snake(name)}", "blade", f"BladeType.{name}")
    for name, _ in parse_enum_constants(texts["util/DrillType.java"], "DrillType"):
        add_item(f"drill_{camel_to_snake(name)}", "drill", f"DrillType.{name}")
    for name, _ in parse_enum_constants(texts["util/SawType.java"], "SawType"):
        add_item(f"saw_{camel_to_snake(name)}", "saw", f"SawType.{name}")
    for name, _ in parse_enum_constants(texts["item/ItemWrenchSC.java"], "Tier"):
        add_item(f"wrench_{camel_to_snake(name)}", "wrench", f"ItemWrenchSC.Tier.{name}")
    for name, _ in parse_enum_constants(texts["item/ItemDrillHeadSC.java"], "Kind"):
        add_item(f"drill_head_{camel_to_snake(name)}", "drill_head", f"ItemDrillHeadSC.Kind.{name}")

    # 7. Simple components array from ModItems.java
    m_comp = re.search(r"String\[\]\s+simpleComponents\s*=\s*\{([^}]+)\}", texts["init/ModItems.java"])
    if m_comp:
        for lit in re.findall(r'"([^"]+)"', m_comp.group(1)):
            add_item(camel_to_snake(lit), "component", f"ModItems.COMPONENTS:{lit}")

    # 8. Remaining direct literal items & blocks
    skip_legacy_blocks = {"oreSC", "cableSC", "pipeSC", "machineSC", "machineSC2", "machineSC3", "generatorSC", "generatorSC2", "metalBlock", "metalBlock2", "energyStorageSC", "chargePadSC", "wirelessTx", "wirelessRx", "tankSC"}
    for entry in legacy_blocks:
        lid = entry["legacy_id"]
        if lid in skip_legacy_blocks:
            continue
        clean = re.sub(r"SC$", "", lid)
        add_block(camel_to_snake(clean), "singleton_or_multiblock", f"{entry['file']}:{lid}")

    skip_legacy_items = {"crushedOreSC", "purifiedCrushedOreSC", "dustSC", "dustTinySC", "ingotSC", "siliconMaterialSC", "machineUpgrade", "batterySC"}
    for entry in legacy_items:
        lid = entry["legacy_id"]
        if lid in skip_legacy_items:
            continue
        clean = re.sub(r"SC$", "", lid)
        nid = camel_to_snake(clean)
        if not any(x["id"] == nid for x in flattened_items):
            add_item(nid, "item", f"{entry['file']}:{lid}")

    # 9. Fluids (25)
    for args in find_call_args(texts["init/ModFluids.java"], "COLORS.put"):
        m = re.search(r'"([^"]+)"', args)
        if m:
            raw_f = m.group(1)
            fluids.append({"id": camel_to_snake(raw_f), "legacy": raw_f})

    # Validate 1.21.1 IDs and collisions
    errors: list[str] = []
    for section_name, rows in (("flattened_blocks", flattened_blocks), ("flattened_items", flattened_items), ("fluids", fluids)):
        seen: set[str] = set()
        for r in rows:
            rid = r["id"]
            if not VALID_121_ID.fullmatch(rid):
                errors.append(f"{section_name}: invalid 1.21.1 id '{rid}'")
            if rid in seen:
                errors.append(f"{section_name}: duplicate collision '{rid}'")
            seen.add(rid)

    if errors:
        for e in errors:
            print("ERROR:", e, file=sys.stderr)
        return 1

    counts = {
        "legacy_registerBlock_calls": len(legacy_blocks),
        "legacy_registerItem_calls": len(legacy_items),
        "legacy_registerTileEntity_calls": len(legacy_tiles),
        "legacy_registerModEntity_calls": len(legacy_entities),
        "target_1_21_1_blocks": len(flattened_blocks),
        "target_1_21_1_items": len(flattened_items),
        "target_1_21_1_fluids": len(fluids),
    }

    manifest = {
        "counts": counts,
        "fluids": fluids,
        "flattened_blocks": flattened_blocks,
        "flattened_items": flattened_items,
        "legacy_blocks": legacy_blocks,
        "legacy_items": legacy_items,
        "legacy_tile_entities": legacy_tiles,
        "legacy_entities": legacy_entities,
    }
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("=== LEGACY CONTENT MANIFEST GENERATED ===")
    print(json.dumps(counts, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
