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


def darker(rgb, factor=0.55):
    return tuple(max(0, int(c * factor)) for c in rgb)


def sharp_rows(rgb):
    """Two rows of a fine checkerboard: enough edges for a sharpness test."""
    light = bytes(rgb)
    dark = bytes(darker(rgb))
    row_a = b""
    row_b = b""
    for x in range(SIZE):
        cell = (x // 8) % 2 == 0
        row_a += light if cell else dark
        row_b += dark if cell else light
    return b"\x00" + row_a, b"\x00" + row_b


def smooth_rows(rgb):
    """One row of a soft horizontal gradient: nothing in focus, so it reads blurry."""
    row = b""
    for x in range(SIZE):
        t = x / (SIZE - 1)
        row += bytes(int(c * (0.35 + 0.65 * t)) for c in rgb)
    return b"\x00" + row


def write_png_rows(path: str, rows) -> None:
    """rows: (first_row, second_row_or_None, block_height)."""
    first, second, block = rows
    raw = (first * block + (second or first) * block) * (SIZE // (block * 2))
    ihdr = struct.pack(">IIBBBBB", SIZE, SIZE, 8, 2, 0, 0, 0)
    with open(path, "wb") as fh:
        fh.write(b"\x89PNG\r\n\x1a\n")
        fh.write(chunk(b"IHDR", ihdr))
        fh.write(chunk(b"IDAT", zlib.compress(raw, 9)))
        fh.write(chunk(b"IEND", b""))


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
        a, b = sharp_rows(rgb)
        write_png_rows("%s/%s.png" % (out, name), (a, b, 8))
    # Tres fotos desenfocadas, para que la pantalla "Fotos borrosas" tenga que encontrarlas.
    for i, rgb in enumerate(BASE[:3]):
        write_png_rows("%s/borrosa%02d.png" % (out, i + 1), (smooth_rows(rgb), None, 1))
    print("wrote %d photos to %s" % (len(COLORS) + 3, out))
