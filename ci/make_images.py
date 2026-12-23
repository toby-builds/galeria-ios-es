"""Writes the sample photos used by the CI screenshot job, standard library only.

Three kinds of photo, so the smart screens have something real to find:
  * foto01..foto40 - sharp, each with its own block pattern (all different).
  * borrosa01..03  - soft blobs, nothing in focus: these must show up in "Fotos borrosas".
  * repetida01..03 - exact copies of foto01: these must show up in "Fotos repetidas".
"""
import math
import random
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

SIZE = 900
CELLS = 16


def chunk(tag: bytes, data: bytes) -> bytes:
    return (
        struct.pack(">I", len(data))
        + tag
        + data
        + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    )


def write_rows(path: str, rows) -> None:
    raw = b"".join(rows)
    raw += rows[-1] * (SIZE - len(rows))
    ihdr = struct.pack(">IIBBBBB", SIZE, SIZE, 8, 2, 0, 0, 0)
    with open(path, "wb") as fh:
        fh.write(b"\x89PNG\r\n\x1a\n")
        fh.write(chunk(b"IHDR", ihdr))
        fh.write(chunk(b"IDAT", zlib.compress(raw, 9)))
        fh.write(chunk(b"IEND", b""))


def pattern_rows(base, seed):
    """A blocky, high-contrast pattern: sharp, and different for every seed."""
    rnd = random.Random(seed)
    grid = [[0.3 + 0.7 * rnd.random() for _ in range(CELLS)] for _ in range(CELLS)]
    height = SIZE // CELLS
    rows = []
    for r in range(CELLS):
        row = bytearray(b"\x00")
        for x in range(SIZE):
            c = min(CELLS - 1, x * CELLS // SIZE)
            f = grid[r][c]
            row += bytes((int(base[0] * f), int(base[1] * f), int(base[2] * f)))
        rows.extend([bytes(row)] * height)
    return rows


def blob_rows(base, cx, cy):
    """A single soft blob: nothing is in focus, so it reads as a blurry photo."""
    radius = 0.55
    rows = []
    for y in range(SIZE):
        row = bytearray(b"\x00")
        ny = y / (SIZE - 1)
        for x in range(SIZE):
            nx = x / (SIZE - 1)
            d = math.hypot(nx - cx, ny - cy)
            f = 0.32 + 0.55 * max(0.0, 1.0 - d / radius)
            row += bytes((int(base[0] * f), int(base[1] * f), int(base[2] * f)))
        rows.append(bytes(row))
    return rows


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "/tmp"
    total = 0
    for i in range(40):
        base = BASE[i % len(BASE)]
        write_rows("%s/foto%02d.png" % (out, i + 1), pattern_rows(base, 1000 + i))
        total += 1
    for i, (cx, cy) in enumerate([(0.3, 0.3), (0.7, 0.35), (0.5, 0.72)]):
        write_rows("%s/borrosa%02d.png" % (out, i + 1), blob_rows(BASE[i], cx, cy))
        total += 1
    # Copias exactas de la primera foto: tienen que salir en "Fotos repetidas".
    for i in range(3):
        write_rows("%s/repetida%02d.png" % (out, i + 1), pattern_rows(BASE[0], 1000))
        total += 1
    print("wrote %d photos to %s" % (total, out))
