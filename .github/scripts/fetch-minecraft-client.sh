#!/usr/bin/env bash
# 指定した Minecraft の版の client jar を、Mojang の公開メタデータから取得する（JarCheck 用）。
# 使い方: fetch-minecraft-client.sh <版（例: 26.4）> <保存先>
set -euo pipefail

version="${1:?版を指定してください（例: 26.4）}"
out="${2:?保存先を指定してください}"

manifest_url="https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
version_url="$(curl -fsSL "$manifest_url" | python3 -c '
import json, sys
wanted = sys.argv[1]
for v in json.load(sys.stdin)["versions"]:
    if v["id"] == wanted:
        print(v["url"])
        break
else:
    sys.exit(f"Minecraft {wanted} が見つかりません")
' "$version")"
client_url="$(curl -fsSL "$version_url" | python3 -c 'import json, sys; print(json.load(sys.stdin)["downloads"]["client"]["url"])')"

mkdir -p "$(dirname "$out")"
curl -fsSL -o "$out" "$client_url"
echo "取得しました: Minecraft ${version} -> ${out}"
