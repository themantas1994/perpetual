"""The little of PNG that the art needs: 8-bit RGBA, no interlace. Only the standard library."""
import struct
import zlib

MAGIC = b"\x89PNG\r\n\x1a\n"


def write(path, width, height, pixels):
    """[pixels] is a list of (r, g, b, a), row by row."""
    raw = b"".join(b"\0" + bytes(v for p in pixels[y * width:(y + 1) * width] for v in p) for y in range(height))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    with open(path, "wb") as out:
        out.write(MAGIC + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def read(path):
    """Reads what [write] wrote: the width, the height and the pixels."""
    with open(path, "rb") as file:
        data = file.read()
    assert data.startswith(MAGIC), "not a PNG"
    at, body = len(MAGIC), b""
    while at < len(data):
        length, kind = struct.unpack(">I4s", data[at:at + 8])
        part = data[at + 8:at + 8 + length]
        if kind == b"IHDR":
            width, height, depth, colour, *_ = struct.unpack(">IIBBBBB", part)
            assert (depth, colour) == (8, 6), "not 8-bit RGBA"
        elif kind == b"IDAT":
            body += part
        at += 12 + length
    raw = zlib.decompress(body)
    line = width * 4 + 1
    pixels = []
    for y in range(height):
        assert raw[y * line] == 0, "a filtered line: this sheet was not written by make_art.py"
        row = raw[y * line + 1:(y + 1) * line]
        pixels.extend(tuple(row[x:x + 4]) for x in range(0, len(row), 4))
    return width, height, pixels
