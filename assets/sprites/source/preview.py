"""
Draws the sheet and the icon enlarged, to look at. Not part of the app.
Run: python3 assets/sprites/source/preview.py preview.png
"""
import pathlib
import sys

sys.dont_write_bytecode = True
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import make_art  # noqa: E402
import png  # noqa: E402

GROUNDS = [(122, 92, 58), (62, 48, 38), (227, 207, 148), (127, 166, 80), (236, 240, 245), (40, 90, 160)]


def main(out):
    sheet = make_art.atlas()
    size = make_art.SIZE
    width, height = 16 * 72 + 8, 1900
    canvas = [(60, 60, 66, 255)] * (width * height)

    def cell(n, shrink=1):
        left, top = n % 64 * 16, n // 64 * 16
        full = [[sheet[(top + y) * size + left + x] for x in range(16)] for y in range(16)]
        while shrink > 1:
            full = [[mean([full[2 * y + j][2 * x + i] for j in (0, 1) for i in (0, 1)]) for x in range(len(full) // 2)]
                    for y in range(len(full) // 2)]
            shrink //= 2
        return full

    def mean(four):
        a = sum(p[3] for p in four)
        return tuple(sum(p[c] * p[3] for p in four) // a if a else 0 for c in range(3)) + (a // 4,)

    def draw(picture, x0, y0, zoom, ground):
        for y, row in enumerate(picture):
            for x, p in enumerate(row):
                a = p[3] / 255
                colour = tuple(int(p[c] * a + ground[c] * (1 - a)) for c in range(3)) + (255,)
                for j in range(zoom):
                    for i in range(zoom):
                        canvas[(y0 + y * zoom + j) * width + x0 + x * zoom + i] = colour

    y = 8
    # Each set in rows of 16, on a ground that changes along the row
    sets = [
        range(0, 17), [64, 65, 66], range(128, 142), range(142, 168), range(192, 206), range(256, 272), range(320, 336),
    ]
    for numbers in sets:
        for i, n in enumerate(numbers):
            draw(cell(n), 8 + i % 16 * 72, y + i // 16 * 72, 4, GROUNDS[(i // 2) % len(GROUNDS)])
        y += ((len(numbers) - 1) // 16 + 1) * 72 + 8
    # The copies that the phone makes, shown at the size of the full picture, then at the size they have on a phone
    for shrink, numbers in ((2, range(128, 142)), (2, range(256, 272)), (2, range(320, 336)), (4, range(320, 336)),
                            (4, range(192, 206)), (2, range(1, 17))):
        for i, n in enumerate(numbers):
            draw(cell(n, shrink), 8 + i * 72, y, 4 * shrink, GROUNDS[(i // 2) % len(GROUNDS)])
        y += 72
    for ground in GROUNDS[:4]:
        for i, n in enumerate([*range(128, 142), *range(256, 272), *range(1, 17)]):
            draw(cell(n), 8 + i * 22, y, 1, ground)
        y += 20
    icon(canvas, width, 8, y + 8)
    png.write(out, width, y + 8 + 230, canvas[:width * (y + 8 + 230)])


def icon(canvas, width, left, top):
    """The icon as a launcher shows it: cut to a circle, large and small; then the shapes alone, as a themed icon."""
    shapes = [(tuple(int(c[i:i + 2], 16) for i in (3, 5, 7)), points) for c, points in make_art.icon_shapes()]

    def inside(x, y, points):
        hit = False
        for (x0, y0), (x1, y1) in zip(points, points[1:] + points[:1]):
            if (y0 > y) != (y1 > y) and x < x0 + (y - y0) * (x1 - x0) / (y1 - y0):
                hit = not hit
        return hit

    for at_x, size, themed in ((0, 216, False), (240, 96, False), (360, 48, False), (440, 216, True)):
        for j in range(size):
            for i in range(size):
                x, y = 18 + 72 * (i + 0.5) / size, 18 + 72 * (j + 0.5) / size
                if (x - 54) ** 2 + (y - 54) ** 2 > 36 ** 2:
                    continue
                t = (y / 108)
                colour = tuple(int(a + (b - a) * t) for a, b in zip((46, 110, 102), (18, 48, 47)))
                if themed:
                    colour = (225, 228, 240)
                for fill, points in shapes:
                    if inside(x, y, points):
                        colour = (40, 60, 110) if themed else fill
                canvas[(top + j) * width + left + at_x + i] = colour + (255,)


if __name__ == "__main__":
    main(sys.argv[1])
