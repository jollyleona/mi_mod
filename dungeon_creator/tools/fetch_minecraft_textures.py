#!/usr/bin/env python3
"""Bundle official Minecraft 1.21.1 block textures into the Godot project."""
from __future__ import annotations
import concurrent.futures
import io
import json
import pathlib
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
MAP_PATH = ROOT / "data" / "block_texture_map.json"
OUT = ROOT / "data" / "minecraft_textures"
VERSION = "1.21.1"
UA = "MiModDungeonCreator/0.6.3 (texture asset packer)"

def fetch_json(url: str) -> dict:
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=45) as response:
        return json.load(response)

def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    manifest = fetch_json("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
    version_entry = next(item for item in manifest["versions"] if item["id"] == VERSION)
    version_data = fetch_json(version_entry["url"])
    client_url = version_data["downloads"]["client"]["url"]
    request = urllib.request.Request(client_url, headers={"User-Agent": UA})
    print(f"Downloading official Minecraft {VERSION} client archive...")
    with urllib.request.urlopen(request, timeout=90) as response:
        client_bytes = response.read()
    archive = zipfile.ZipFile(io.BytesIO(client_bytes))
    texture_map = json.loads(MAP_PATH.read_text(encoding="utf-8"))
    names = sorted(set(str(value) for value in texture_map.values() if value))
    installed = []
    missing = []
    for name in names:
        member = f"assets/minecraft/textures/block/{name}.png"
        try:
            payload = archive.read(member)
            if payload[:8] != bytes((137, 80, 78, 71, 13, 10, 26, 10)):
                missing.append(name)
                continue
            (OUT / f"{name}.png").write_bytes(payload)
            installed.append(name)
        except KeyError:
            missing.append(name)
    if "stone" not in installed:
        raise SystemExit("Required stone block texture was not found in the official client archive.")
    print(f"Installed {len(installed)} original block textures from Minecraft {VERSION}.")
    if missing:
        print(f"{len(missing)} map entries had no standalone texture (some blocks reuse model textures).")

if __name__ == "__main__":
    main()
