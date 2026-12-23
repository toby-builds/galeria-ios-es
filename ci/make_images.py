"""Writes a few solid-colour PNG photos, using only the Python standard library.

Used by the CI screenshot job to fill the emulator's gallery so the grid is not
empty. No external tools needed.
"""
import struct
import sys
import zlib

BASE = [
    (214, 69, 65),
    (46, 139, 87),
    (52, 120, 206),
    (232, 145, 42),
    (128, 90, 190),
    (32, 160, 160),
]

# 40 photos, so the grid scrolls and the selection bar has room.
COLORS = [
    ("foto%02d" % (i + 1), tuple(min(255, c + (i % 6) * 18) for c in BASE[i % len(BASE)]))
    for i in range(40)
]

SIZE = 900


def chunk(tag: bytes, data: bytes) -> bytes:
    return (
        struct.pack(">I", len(data))
        + tag
        + data
        + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    )


def write_png(path: str, rgb) -> None:
    row = b"\x00" + bytes(rgb) * SIZE
    raw = row * SIZE
    ihdr = struct.pack(">IIBBBBB", SIZE, SIZE, 8, 2, 0, 0, 0)
    with open(path, "wb") as fh:
        fh.write(b"\x89PNG\r\n\x1a\n")
        fh.write(chunk(b"IHDR", ihdr))
        fh.write(chunk(b"IDAT", zlib.compress(raw, 9)))
        fh.write(chunk(b"IEND", b""))


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "/tmp"
    for name, rgb in COLORS:
        write_png("%s/%s.png" % (out, name), rgb)
    print("wrote %d photos to %s" % (len(COLORS), out))
