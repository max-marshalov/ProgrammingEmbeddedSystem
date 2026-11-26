"""Minimal Doom WAD reader used by the Luch Doom asset pipeline.

No third-party dependencies. The reader validates the directory and exposes
typed views over the lumps that the converter needs. Names are ASCII and may
be shorter than eight bytes; the parser keeps them verbatim minus NUL padding.
"""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
import struct
from typing import Iterable

WAD_MAGIC = (b"IWAD", b"PWAD")


class WadError(ValueError):
    """Raised when a WAD file is malformed or a requested lump is absent."""


@dataclass(frozen=True)
class Lump:
    name: str
    offset: int
    size: int


class Wad:
    def __init__(self, data: bytes, path: Path | None = None) -> None:
        self.data = data
        self.path = path
        if len(data) < 12:
            raise WadError("WAD is shorter than its 12-byte header")
        magic, count, directory_offset = struct.unpack_from("<4sii", data, 0)
        if magic not in WAD_MAGIC:
            raise WadError(f"unsupported WAD magic {magic!r}")
        if count < 0 or directory_offset < 12:
            raise WadError("negative lump count or invalid directory offset")
        end = directory_offset + count * 16
        if end > len(data):
            raise WadError("WAD directory extends past end of file")
        self.magic = magic.decode("ascii")
        self.lumps: list[Lump] = []
        for index in range(count):
            offset, size, raw_name = struct.unpack_from(
                "<ii8s", data, directory_offset + index * 16
            )
            if offset < 0 or size < 0 or offset + size > len(data):
                raise WadError(f"lump {index} points outside the WAD")
            name = raw_name.split(b"\0", 1)[0].decode("ascii", "replace")
            self.lumps.append(Lump(name=name, offset=offset, size=size))
        self._by_name: dict[str, list[int]] = {}
        for index, lump in enumerate(self.lumps):
            self._by_name.setdefault(lump.name.upper(), []).append(index)

    @classmethod
    def from_path(cls, path: str | Path) -> "Wad":
        path = Path(path)
        return cls(path.read_bytes(), path)

    def index(self, name: str, occurrence: int = 0) -> int:
        indexes = self._by_name.get(name.upper(), [])
        if not indexes:
            raise WadError(f"lump {name!r} not found")
        if occurrence >= len(indexes):
            raise WadError(f"lump {name!r} occurrence {occurrence} not found")
        return indexes[occurrence]

    def lump(self, name: str, occurrence: int = 0) -> bytes:
        item = self.lumps[self.index(name, occurrence)]
        return self.data[item.offset : item.offset + item.size]

    def find_map(self, map_name: str) -> int:
        return self.index(map_name)

    def map_lumps(self, map_name: str) -> dict[str, bytes]:
        """Return the ten standard map lumps for a map marker."""
        names = (
            "THINGS",
            "LINEDEFS",
            "SIDEDEFS",
            "VERTEXES",
            "SEGS",
            "SSECTORS",
            "NODES",
            "SECTORS",
            "REJECT",
            "BLOCKMAP",
        )
        start = self.find_map(map_name)
        if start + len(names) >= len(self.lumps):
            raise WadError(f"map {map_name} is truncated")
        result: dict[str, bytes] = {}
        for offset, expected in enumerate(names, start=1):
            actual = self.lumps[start + offset].name.upper()
            if actual != expected:
                raise WadError(
                    f"map {map_name}: expected {expected} at +{offset}, got {actual}"
                )
            result[expected] = self.lump_at(start + offset)
        return result

    def lump_at(self, index: int) -> bytes:
        item = self.lumps[index]
        return self.data[item.offset : item.offset + item.size]

    def map_counts(self, map_name: str) -> dict[str, int]:
        lumps = self.map_lumps(map_name)
        sizes = {
            "things": (lumps["THINGS"], 10),
            "linedefs": (lumps["LINEDEFS"], 14),
            "sidedefs": (lumps["SIDEDEFS"], 30),
            "vertexes": (lumps["VERTEXES"], 4),
            "segs": (lumps["SEGS"], 12),
            "ssectors": (lumps["SSECTORS"], 4),
            "nodes": (lumps["NODES"], 28),
            "sectors": (lumps["SECTORS"], 26),
        }
        counts: dict[str, int] = {}
        for name, (data, width) in sizes.items():
            if len(data) % width:
                raise WadError(
                    f"map {map_name}: {name} size {len(data)} is not a multiple of {width}"
                )
            counts[name] = len(data) // width
        counts["reject_bytes"] = len(lumps["REJECT"])
        counts["blockmap_bytes"] = len(lumps["BLOCKMAP"])
        return counts

    def texture_names(self) -> list[str]:
        """Read the TEXTURE1/TEXTURE2 directory names without composing patches."""
        names: list[str] = []
        for texture_lump in ("TEXTURE1", "TEXTURE2"):
            try:
                data = self.lump(texture_lump)
            except WadError:
                continue
            if len(data) < 4:
                raise WadError(f"{texture_lump} is truncated")
            count = struct.unpack_from("<i", data, 0)[0]
            if count < 0 or 4 + count * 4 > len(data):
                raise WadError(f"{texture_lump} has an invalid texture count")
            for i in range(count):
                offset = struct.unpack_from("<i", data, 4 + i * 4)[0]
                if offset < 0 or offset + 8 > len(data):
                    raise WadError(f"{texture_lump} texture {i} has an invalid offset")
                raw = data[offset : offset + 8].split(b"\0", 1)[0]
                names.append(raw.decode("ascii", "replace"))
        return names


def read_uint16(data: bytes, offset: int) -> int:
    return struct.unpack_from("<H", data, offset)[0]


def read_int16(data: bytes, offset: int) -> int:
    return struct.unpack_from("<h", data, offset)[0]


def read_uint32(data: bytes, offset: int) -> int:
    return struct.unpack_from("<I", data, offset)[0]


def read_int32(data: bytes, offset: int) -> int:
    return struct.unpack_from("<i", data, offset)[0]


def iter_things(data: bytes) -> Iterable[tuple[int, int, int, int, int]]:
    if len(data) % 10:
        raise WadError("THINGS size is not a multiple of 10")
    for offset in range(0, len(data), 10):
        yield struct.unpack_from("<hhHHH", data, offset)


def main(argv: list[str] | None = None) -> int:
    import argparse

    parser = argparse.ArgumentParser(description="Inspect Doom WAD map counts")
    parser.add_argument("wad", type=Path)
    parser.add_argument("--map", action="append", default=[])
    args = parser.parse_args(argv)
    wad = Wad.from_path(args.wad)
    print(f"{args.wad}: {wad.magic}, {len(wad.lumps)} lumps")
    maps = args.map or ["E1M1", "E1M2"]
    for map_name in maps:
        print(f"\n{map_name}:")
        for name, count in wad.map_counts(map_name).items():
            print(f"  {name:14} {count}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
