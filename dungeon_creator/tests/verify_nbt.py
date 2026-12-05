#!/usr/bin/env python3
"""Independent verifier for the Minecraft Java structure NBT emitted by Dungeon Creator."""
import gzip
import struct
import sys
from pathlib import Path

class NBTReader:
    def __init__(self, data: bytes):
        self.data = data
        self.offset = 0

    def take(self, count: int) -> bytes:
        end = self.offset + count
        if end > len(self.data):
            raise ValueError(f"Unexpected end of NBT at byte {self.offset}")
        value = self.data[self.offset:end]
        self.offset = end
        return value

    def u8(self) -> int:
        return self.take(1)[0]

    def u16(self) -> int:
        return struct.unpack(">H", self.take(2))[0]

    def i32(self) -> int:
        return struct.unpack(">i", self.take(4))[0]

    def i64(self) -> int:
        return struct.unpack(">q", self.take(8))[0]

    def string(self) -> str:
        return self.take(self.u16()).decode("utf-8")

    def payload(self, tag: int):
        if tag == 1:
            return struct.unpack(">b", self.take(1))[0]
        if tag == 2:
            return struct.unpack(">h", self.take(2))[0]
        if tag == 3:
            return self.i32()
        if tag == 4:
            return self.i64()
        if tag == 5:
            return struct.unpack(">f", self.take(4))[0]
        if tag == 6:
            return struct.unpack(">d", self.take(8))[0]
        if tag == 7:
            return self.take(self.i32())
        if tag == 8:
            return self.string()
        if tag == 9:
            element_type = self.u8()
            count = self.i32()
            if count < 0:
                raise ValueError("Negative NBT list length")
            return [self.payload(element_type) for _ in range(count)]
        if tag == 10:
            compound = {}
            while True:
                child_type = self.u8()
                if child_type == 0:
                    return compound
                child_name = self.string()
                compound[child_name] = self.payload(child_type)
        if tag == 11:
            return [self.i32() for _ in range(self.i32())]
        if tag == 12:
            return [self.i64() for _ in range(self.i32())]
        if tag == 0:
            return None
        raise ValueError(f"Unknown NBT tag type {tag}")

def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("usage: verify_nbt.py FILE.nbt")
    path = Path(sys.argv[1])
    raw = path.read_bytes()
    if raw[:2] != b"\x1f\x8b":
        raise SystemExit("FAIL: output is not a standard GZIP stream")
    data = gzip.decompress(raw)
    reader = NBTReader(data)
    root_type = reader.u8()
    root_name = reader.string()
    if root_type != 10 or root_name != "":
        raise SystemExit("FAIL: structure NBT must start with an unnamed compound root")
    root = reader.payload(root_type)
    if reader.offset != len(data):
        raise SystemExit("FAIL: unexpected bytes after root NBT compound")
    if root.get("DataVersion") != 3955:
        raise SystemExit(f"FAIL: expected DataVersion 3955, got {root.get('DataVersion')}")
    if root.get("size") != [3, 1, 1]:
        raise SystemExit(f"FAIL: unexpected structure dimensions {root.get('size')}")
    palette = root.get("palette")
    blocks = root.get("blocks")
    if not isinstance(palette, list) or len(palette) != 3:
        raise SystemExit(f"FAIL: expected three palette entries, got {palette!r}")
    if not isinstance(blocks, list) or len(blocks) != 3:
        raise SystemExit(f"FAIL: expected three blocks, got {blocks!r}")
    if [entry.get("Name") for entry in palette].count("minecraft:oak_slab") != 2:
        raise SystemExit("FAIL: slab palette states were not preserved")
    extra = root.get("mi_mod")
    if not isinstance(extra, dict) or extra.get("format_version") != 1:
        raise SystemExit("FAIL: custom Mi Mod metadata compound is missing")
    if len(extra.get("doors", [])) != 1:
        raise SystemExit("FAIL: custom entrance metadata was not preserved")
    print("PASS: standard GZIP, valid NBT root, DataVersion, dimensions, palette, blocks and Mi Mod entrance metadata.")

if __name__ == "__main__":
    main()
