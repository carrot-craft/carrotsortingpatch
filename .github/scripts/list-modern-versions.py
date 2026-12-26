#!/usr/bin/env python3
"""versions/ にある modern（1.21.11 以外）の版を、古い順の JSON 配列で標準出力に出す。

使い方:
  list-modern-versions.py          -> versions=<JSON>（GITHUB_OUTPUT に追記する形）
  list-modern-versions.py --lines  -> 1 行に 1 つの版（シェルのループで使う形）
"""
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
LEGACY = "1.21.11"


def read_minecraft_version(path: pathlib.Path) -> str:
    for raw in path.read_text(encoding="utf-8").splitlines():
        if raw.startswith("minecraft_version="):
            return raw.split("=", 1)[1].strip()
    raise SystemExit(f"{path.name} に minecraft_version がありません")


def version_key(text: str) -> tuple:
    return tuple(int("".join(ch for ch in part if ch.isdigit()) or 0) for part in text.split("."))


versions = []
for path in (ROOT / "versions").glob("*.properties"):
    if path.stem == LEGACY:
        continue
    mc = read_minecraft_version(path)
    if mc != path.stem:
        raise SystemExit(f"versions/{path.name} の minecraft_version ({mc}) がファイル名と違います")
    versions.append(mc)

if not versions:
    raise SystemExit("modern の版が versions/ にありません")

ordered = sorted(versions, key=version_key)
if "--lines" in sys.argv[1:]:
    print("\n".join(ordered))
else:
    print("versions=" + json.dumps(ordered))
sys.exit(0)
