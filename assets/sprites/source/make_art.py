"""
Draws all the art of Perpetual: assets/sprites/atlas.png and the launcher icon. Nothing is read in but this file; there is
no outside art. Where each picture goes is in app/.../map/AtlasLayout.kt and the README beside it.

Run from anywhere: python3 assets/sprites/source/make_art.py
"""
import math
import pathlib
import sys

sys.dont_write_bytecode = True
HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parents[2]
sys.path.insert(0, str(HERE))
import png  # noqa: E402
from creatures import ANIMALS, GENERAL_COLOURS, general  # noqa: E402
from sites import SITES, PALETTE, fire, flood, ground  # noqa: E402

CELL = 16
COLUMNS = 64
SIZE = CELL * COLUMNS
INK = (22, 20, 28, 255)
WHITE = (255, 255, 255, 255)
GOLD = (255, 205, 40, 255)
SICK = (196, 255, 90, 255)
PERSON = (255, 96, 176, 255)
SKIN = (255, 220, 184, 255)


def blank():
    return {}


def box(picture, x0, y0, x1, y1, colour):
    """Fills columns x0 to x1 and rows y0 to y1, both ends included."""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            picture[x, y] = colour


def outline(picture, corners=False):
    """Ink around the picture, so that it shows on every ground."""
    steps = [(1, 0), (-1, 0), (0, 1), (0, -1)]
    if corners:
        steps += [(1, 1), (1, -1), (-1, 1), (-1, -1)]
    edge = {(x + dx, y + dy) for x, y in picture for dx, dy in steps} - set(picture)
    for x, y in edge:
        if 0 <= x < CELL and 0 <= y < CELL:
            picture[x, y] = INK
    return picture


def from_rows(rows, colours):
    assert len(rows) <= CELL and all(len(r) == len(rows[0]) <= CELL for r in rows), rows
    return {(x, y): colours[c] for y, row in enumerate(rows) for x, c in enumerate(row) if c != "."}


def shades(colour):
    """The fill, a darker and a lighter one."""
    r, g, b = colour
    return {
        "#": (r, g, b, 255),
        "+": (r * 6 // 10, g * 6 // 10, b * 6 // 10, 255),
        "*": ((r + 255 * 2) // 3, (g + 255 * 2) // 3, (b + 255 * 2) // 3, 255),
        "o": INK,
        "w": WHITE,
    }


def animal(species):
    if species < len(ANIMALS):
        colour, rows, _ = ANIMALS[species]
    else:
        colour, rows = GENERAL_COLOURS[(species - len(ANIMALS)) % len(GENERAL_COLOURS)], general(species - len(ANIMALS))
    return outline(from_rows(rows, shades(colour)))


# Dots are drawn on a grid of 8 x 8 blocks of 2 x 2 pixels, which is the copy that the phone uses for tiles of 5 and 6 pixels
def blocks(picture, cells, colour):
    for x, y in cells:
        box(picture, 2 * x, 2 * y, 2 * x + 1, 2 * y + 1, colour)


def rectangle(x0, y0, x1, y1):
    return [(x, y) for y in range(y0, y1 + 1) for x in range(x0, x1 + 1)]


# Each holds a whole square of 2 x 2 blocks at even places, so that it keeps its colour in the copy at a quarter size
# By how an animal lives and how big it is: told apart by colour first, which is all that so few pixels allow
DOT_SHAPES = {
    "big": rectangle(1, 2, 6, 5),
    "middle": rectangle(2, 2, 5, 5),
    "small": rectangle(2, 2, 3, 3),
    "hunter": [(3, 1), (4, 1), *rectangle(2, 2, 5, 3), *rectangle(1, 4, 6, 5)],
    "flier": [(0, 2), (1, 2), (6, 2), (7, 2), (1, 3), (2, 3), (5, 3), (6, 3), *rectangle(2, 4, 5, 5)],
    "fish": [(1, 3), (1, 4), (1, 5), (2, 4), *rectangle(3, 3, 5, 5), (6, 4)],
    "shell": [(3, 3), (4, 3), *rectangle(2, 4, 5, 5)],
}


def dot_colour(species):
    if species < len(ANIMALS):
        return ANIMALS[species][0]
    return GENERAL_COLOURS[(species - len(ANIMALS)) % len(GENERAL_COLOURS)]


def animal_dot(species):
    colour = dot_colour(species)
    kind = ANIMALS[species][2] if species < len(ANIMALS) else "middle"
    picture = blank()
    blocks(picture, DOT_SHAPES[kind], (*colour, 255))
    return outline(picture)


def person(flags):
    """A crown and a long robe are a Perpetual, a cross at the side is sick, small is a child, corners are around someone followed."""
    perpetual, sick, child, followed = (flags & bit for bit in (1, 2, 4, 8))
    tunic = GOLD if perpetual else PERSON
    picture = blank()
    shift = -1 if sick else 0

    def part(x0, y0, x1, y1, colour):
        box(picture, x0 + shift, y0, x1 + shift, y1, colour)

    if child:
        part(7, 8, 8, 8, SKIN)
        part(6, 9, 9, 10, SKIN)
        part(7, 11, 8, 11, SKIN)
        part(5, 12, 10, 13, tunic)
        part(6, 14, 6, 14, tunic)
        part(9, 14, 9, 14, tunic)
        crown = 4
    else:
        part(7, 3, 8, 3, SKIN)
        part(6, 4, 9, 5, SKIN)
        part(7, 6, 8, 6, SKIN)
        part(5, 7, 10, 7, tunic)
        part(4, 8, 11, 10, tunic)
        part(5, 11, 10, 11, tunic)
        part(5, 12, 6, 14, tunic)
        part(9, 12, 10, 14, tunic)
        crown = 0
    if perpetual:
        # Narrow enough to stay clear of the corners of someone followed
        for x in (5, 7, 8, 10):
            part(x, crown, x, crown, GOLD)
        part(5, crown + 1, 10, crown + 2, GOLD)
        # And a long robe where the others show legs
        if child:
            part(6, 14, 9, 14, GOLD)
        else:
            part(5, 12, 10, 13, GOLD)
            part(4, 14, 11, 14, GOLD)
    outline(picture)
    if sick:
        cross = blank()
        top = 7 if child else 5
        box(cross, 12, top, 13, top + 5, SICK)
        box(cross, 10, top + 2, 15, top + 3, SICK)
        picture.update(outline(cross))
    if followed:
        frame = blank()
        for x, dx in ((0, 1), (15, -1)):
            for y, dy in ((0, 1), (15, -1)):
                # Shorter arms at the top leave room for the crown
                for i in range(2 if y == 0 else 4):
                    for j in range(2):
                        frame[x + dx * i, y + dy * j] = WHITE
                        frame[x + dx * j, y + dy * i] = WHITE
        # Ink on the inner side, so that the white shows on snow too
        picture.update(outline(frame))
    return picture


def person_dot(flags):
    """A spike on top is a Perpetual, an arm to the right is sick, small is a child, corners are around someone followed."""
    perpetual, sick, child, followed = (flags & bit for bit in (1, 2, 4, 8))
    colour = GOLD if perpetual else PERSON
    # The child's square is one whole pixel of the copy at a quarter size, so that it stays solid at 4 pixels a tile
    cells = rectangle(2, 4, 3, 5) if child else rectangle(2, 2, 5, 5)
    picture = blank()
    blocks(picture, cells, colour)
    if perpetual:
        blocks(picture, rectangle(2, 2, 3, 3) if child else rectangle(3, 0, 4, 1), GOLD)
    if sick:
        blocks(picture, rectangle(4, 4, 5, 5) if child else rectangle(6, 3, 7, 4), SICK)
    outline(picture)
    if followed:
        frame = blank()
        blocks(frame, [(0, 0), (7, 0), (0, 7), (7, 7)], WHITE)
        picture.update(outline(frame))
    return picture


def pictures():
    """Every picture of the sheet with its number, as in AtlasLayout."""
    for number, rows in enumerate(SITES, start=1):
        yield number, from_rows(rows, PALETTE)
    yield COLUMNS, flood()
    yield COLUMNS + 1, fire()
    yield COLUMNS + 2, ground()
    for species in range(40):
        yield 2 * COLUMNS + species, animal(species)
        yield 3 * COLUMNS + species, animal_dot(species)
    for flags in range(16):
        yield 4 * COLUMNS + flags, person(flags)
        yield 5 * COLUMNS + flags, person_dot(flags)


def atlas():
    pixels = [(0, 0, 0, 0)] * (SIZE * SIZE)
    for number, picture in pictures():
        left, top = number % COLUMNS * CELL, number // COLUMNS * CELL
        for (x, y), colour in picture.items():
            assert 0 <= x < CELL and 0 <= y < CELL
            pixels[(top + y) * SIZE + left + x] = colour
    return pixels


# The launcher icon: a ring that comes round again, as an arrow, with a young plant inside. Units of the 108 x 108 icon
def at(radius, degrees):
    """A place around the middle; degrees clockwise from the top."""
    a = math.radians(degrees)
    return 54 + radius * math.sin(a), 54 - radius * math.cos(a)


def arc(radius, start, end, steps=48):
    return [at(radius, start + (end - start) * i / steps) for i in range(steps + 1)]


def leaf(x0, y0, x1, y1, width, steps=16):
    """A pointed leaf from (x0, y0) to (x1, y1)."""
    dx, dy = x1 - x0, y1 - y0
    length = math.hypot(dx, dy)
    nx, ny = -dy / length, dx / length
    sides = []
    for sign, order in ((1, range(steps + 1)), (-1, range(steps - 1, 0, -1))):
        for i in order:
            t = i / steps
            w = sign * width * math.sin(math.pi * t)
            sides.append((x0 + dx * t + nx * w, y0 + dy * t + ny * w))
    return sides


CREAM = "#FFF4E9C8"
GREEN = "#FFB5D96A"
AMBER = "#FFFFC83C"


def icon_shapes():
    """(colour, points) of each shape."""
    ring = [*arc(29, 40, 328), *reversed(arc(21, 40, 328))]
    head = [at(33, 326), at(25, 358), at(17, 326)]
    stem = [(52.4, 70), (52.4, 54), (55.6, 54), (55.6, 70)]
    return [
        (CREAM, ring),
        (CREAM, head),
        (GREEN, stem),
        (GREEN, leaf(53, 57, 39, 45, 5.5)),
        (GREEN, leaf(55, 55, 69, 46, 5)),
        (AMBER, list(arc_about(54, 44, 5))),
    ]


def arc_about(cx, cy, radius, steps=32):
    for i in range(steps):
        a = 2 * math.pi * i / steps
        yield cx + radius * math.sin(a), cy - radius * math.cos(a)


def icon_files():
    paths = "".join(
        '    <path\n        android:fillColor="%s"\n        android:pathData="M%s z" />\n'
        % (colour, " L".join(f"{x:.2f},{y:.2f}" for x, y in points))
        for colour, points in icon_shapes()
    )
    foreground = f"""<?xml version="1.0" encoding="utf-8"?>
<!-- A life that comes round again. Made by assets/sprites/source/make_art.py. Launchers show only the middle 66 of the 108 units -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
{paths}</vector>
"""
    background = """<?xml version="1.0" encoding="utf-8"?>
<!-- Made by assets/sprites/source/make_art.py -->
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <gradient
        android:angle="270"
        android:startColor="#FF2E6E66"
        android:endColor="#FF12302F" />
</shape>
"""
    return {
        "app/src/main/res/drawable/ic_launcher_foreground.xml": foreground,
        "app/src/main/res/drawable/ic_launcher_background.xml": background,
    }


def main():
    png.write(ROOT / "assets/sprites/atlas.png", SIZE, SIZE, atlas())
    for path, text in icon_files().items():
        (ROOT / path).write_text(text)


if __name__ == "__main__":
    main()
