#!/usr/bin/env python3
"""Extract === FILE: <path> === blocks (outside or inside code fences) from Astra / DeepSeek JSON outputs."""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

PROJ_ROOT = Path("D:/AI/Claude/MineMod/Silicon Age NeoForge 1.21.1").resolve()

# Format A: === FILE: path === followed by ```lang\n...\n```
PAT_OUTSIDE = re.compile(
    r"(?:^|\r?\n)\s*(?:#+\s*|//\s*|\*\*)?===\s*FILE:\s*([^\r\n=*`]+?)\s*===\**\s*\r?\n```[a-zA-Z0-9_-]*\r?\n(.*?)```",
    re.DOTALL,
)

# Format B: ```lang\n// === FILE: path ===\n...\n``` (can also contain multiple === FILE: === inside one fence)
FENCE_PAT = re.compile(r"```[a-zA-Z0-9_-]*\r?\n(.*?)```", re.DOTALL)
HEADER_IN_FENCE = re.compile(r"(?:^|\r?\n)\s*(?://\s*|#\s*)?===\s*FILE:\s*([^\r\n=`]+?)\s*===\s*\r?\n")


def write_extracted(rel_raw: str, body: str) -> bool:
    rel = rel_raw.strip().strip("`").lstrip("/\\")
    if not rel:
        return False
    dst = (PROJ_ROOT / rel).resolve()
    if not dst.is_relative_to(PROJ_ROOT):
        raise ValueError(f"Refusing path outside project: {dst}")
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_text(body.rstrip() + "\n", encoding="utf-8")
    print(f"  -> {rel} ({dst.stat().st_size} B)")
    return True


def extract_from_text(txt: str) -> int:
    written: set[str] = set()
    for m in PAT_OUTSIDE.finditer(txt):
        rel = m.group(1).strip()
        if write_extracted(rel, m.group(2)):
            written.add(rel)

    for fm in FENCE_PAT.finditer(txt):
        block = fm.group(1)
        headers = list(HEADER_IN_FENCE.finditer(block))
        if not headers:
            continue
        for idx, hm in enumerate(headers):
            rel = hm.group(1).strip()
            if rel in written:
                continue
            start = hm.end()
            end = headers[idx + 1].start() if idx + 1 < len(headers) else len(block)
            if write_extracted(rel, block[start:end]):
                written.add(rel)
    return len(written)


def extract_one(json_path: Path) -> int:
    data = json.loads(json_path.read_text(encoding="utf-8"))
    items = data["results"] if "results" in data else [data]
    count = 0
    for res in items:
        print(f"[{res.get('id')}] ok={res.get('ok')} dur={res.get('duration_seconds')}s err={res.get('error')}")
        txt = res.get("result") or res.get("partial_result") or ""
        count += extract_from_text(txt)
    return count


def main() -> int:
    total = 0
    for arg in sys.argv[1:]:
        total += extract_one(Path(arg))
    print(f"Total files written: {total}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
