#!/usr/bin/env python3
"""Download the official Minecraft 1.21.1 block texture assets used by the editor."""
from __future__ import annotations
import concurrent.futures
import json
import pathlib
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
MAP_PATH = ROOT / "data" / "block_texture_map.json"
OUT = ROOT / "data" / "minecraft_textures"
VERSION = "1.21.1"
UA = "MiModDungeonCreator/0.6.3 (texture asset packer)"

def fetch_json(url: str) -> dict:
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)

def download_one(item: tuple[str, str]) -> tuple[str, bool]:
    name, digest = item
    destination = OUT / (name + ".png")
    if destination.exists() and destination.stat().st_size > 0:
        return name, True
    url = f"https://resources.download.minecraft.net/{digest[:2]}/{digest}"
    try:
        request = urllib.request.Request(url, headers={"User-Agent": UA})
        with urllib.request.urlopen(request, timeout=30) as response:
            payload = response.read()
        if not payload.startswith(b"\\x89PNG\\r\\n\\x1a\\n"):
            return name, False
        destination.write_bytes(payload)
        return name, True
    except Exception as error:
        print(f"WARNING: {name}: {error}")
        return name, False

def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    version_manifest = fetch_json("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
    version = next(entry for entry in version_manifest["versions"] if entry["id"] == VERSION)
    version_data = fetch_json(version["url"])
    asset_index = fetch_json(version_data["assetIndex"]["url"])
    texture_map = json.loads(MAP_PATH.read_text(encoding="utf-8"))
    names = sorted(set(str(value) for value in texture_map.values() if value))
    objects = asset_index["objects"]
    jobs = []
    for name in names:
        key = f"minecraft/textures/block/{name}.png"
        record = objects.get(key)
        if record:
            jobs.append((name, record["hash"]))
    print(f"Downloading {len(jobs)} original block textures from Minecraft {VERSION}...")
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
        results = list(pool.map(download_one, jobs))
    success = sum(1 for _, ok in results if ok)
    missing = [name for name, ok in results if not ok]
    if not (OUT / "stone.png").exists():
        raise SystemExit("Required minecraft:textures/block/stone.png was not downloaded.")
    print(f"Installed {success}/{len(jobs)} block textures in {OUT}")
    if missing:
        print("Unavailable textures: " + ", ".join(missing[:40]))

if __name__ == "__main__":
    main()
