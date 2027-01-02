"""Checks the committed art against the layout the app reads. Run: python3 assets/sprites/source/test_art.py"""
import pathlib
import re
import sys
import unittest

sys.dont_write_bytecode = True
HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parents[2]
sys.path.insert(0, str(HERE))
import make_art  # noqa: E402
import png  # noqa: E402

LAYOUT = (ROOT / "app/src/main/java/game/perpetual/app/map/AtlasLayout.kt").read_text()


def constant(name):
    value = re.search(rf"const val {name} = (.+)", LAYOUT).group(1)
    return eval(value, {}, {n: constant(n) for n in re.findall(r"[A-Z_]+", value)})


def row_of(function):
    return int(re.search(rf"fun {function}\(\w+: Int\): Int = (\d+) \* COLUMNS", LAYOUT).group(1))


def kotlin_enum(name):
    for file in (ROOT / "core/src/main/kotlin/game/perpetual/core/contracts").glob("*.kt"):
        found = re.search(rf"enum class {name} \{{([^}}]*)\}}", file.read_text())
        if found:
            return [e.strip() for e in found.group(1).split(",") if e.strip()]
    raise AssertionError(name)


CELL, COLUMNS = constant("CELL"), constant("COLUMNS")
SIZE = CELL * COLUMNS
SPECIES = 40
SITES = list(range(1, len(kotlin_enum("SiteType"))))
ANIMALS = [row_of("animal") * COLUMNS + i for i in range(SPECIES)]
ANIMAL_DOTS = [row_of("animalDot") * COLUMNS + i for i in range(SPECIES)]
PEOPLE = [row_of("person") * COLUMNS + i for i in range(16)]
PEOPLE_DOTS = [row_of("personDot") * COLUMNS + i for i in range(16)]
FLOOD, FIRE, DETAIL = constant("FLOOD"), constant("FIRE"), constant("DETAIL")

width, height, PIXELS = png.read(ROOT / "assets/sprites/atlas.png")


def cell(n):
    x, y = n % COLUMNS * CELL, n // COLUMNS * CELL
    return [PIXELS[(y + j) * width + x + i] for j in range(CELL) for i in range(CELL)]


def halved(pixels):
    """As the phone makes its smaller copies: the mean of four, with the colours multiplied by their alpha."""
    side = int(len(pixels) ** 0.5)
    out = []
    for y in range(0, side, 2):
        for x in range(0, side, 2):
            four = [pixels[(y + j) * side + x + i] for j in (0, 1) for i in (0, 1)]
            a = sum(p[3] for p in four)
            rgb = tuple(sum(p[c] * p[3] for p in four) // a if a else 0 for c in range(3))
            out.append(rgb + (a // 4,))
    return out


def shape(pixels):
    """Dark, middle, light or clear: what every kind of colour blindness leaves."""
    return tuple(0 if p[3] < 96 else 1 + (p[0] * 3 + p[1] * 6 + p[2]) // 10 // 86 for p in pixels)


def outline_of(pixels):
    return tuple(p[3] >= 96 for p in pixels)


class Sheet(unittest.TestCase):
    def test_size_is_the_layouts(self):
        self.assertEqual((width, height), (SIZE, SIZE))

    def test_every_picture_of_the_layout_is_drawn_and_nothing_else(self):
        used = set(SITES + [FLOOD, FIRE, DETAIL] + ANIMALS + ANIMAL_DOTS + PEOPLE + PEOPLE_DOTS)
        self.assertEqual(len(used), len(SITES) + 3 + 2 * SPECIES + 32)
        for n in range(COLUMNS * 8):
            self.assertEqual(any(p[3] for p in cell(n)), n in used, f"cell {n}")
        self.assertFalse(any(p[3] for p in PIXELS[8 * CELL * width:]), "something below the used rows")

    def test_ground_pattern(self):
        tile = cell(DETAIL)
        inside = [tile[y * CELL + x] for y in range(8) for x in range(8)]
        self.assertTrue(all(p[0] == p[1] == p[2] and p[3] == 255 for p in inside))
        self.assertEqual(sum(p[1] for p in inside), 128 * 64)
        self.assertGreater(len(set(inside)), 1)
        self.assertEqual(sum(1 for p in tile if p[3]), 64)

    def test_flood_lets_the_ground_through_and_fire_does_not_fill_the_tile(self):
        self.assertTrue(any(0 < p[3] < 255 for p in cell(FLOOD)))
        self.assertTrue(any(p[3] == 0 for p in cell(FIRE)))

    def test_sites_differ(self):
        for size in (cell, lambda n: halved(cell(n))):
            self.assertEqual(len({shape(size(n)) for n in SITES}), len(SITES))

    def test_animals_differ_by_outline_alone(self):
        self.assertEqual(len({outline_of(cell(n)) for n in ANIMALS}), SPECIES)
        # The 14 of spec 3.4 must differ much, also in the half-size copy
        for size in (cell, lambda n: halved(cell(n))):
            shapes = [outline_of(size(n)) for n in ANIMALS[:14]]
            least = len(shapes[0]) // 12
            for i, a in enumerate(shapes):
                for j in range(i):
                    differ = sum(x != y for x, y in zip(a, shapes[j]))
                    self.assertGreaterEqual(differ, least, f"animals {j} and {i}")

    def test_animal_dots_keep_their_colour_in_the_smallest_copy(self):
        # Tiles of 3 and 4 pixels: a texel there is a square of 4 x 4, and only a whole one shows the animal's colour
        for species, n in enumerate(ANIMAL_DOTS):
            colour = make_art.dot_colour(species) + (255,)
            self.assertIn(colour, halved(halved(cell(n))), f"species {species}")

    def test_people_differ_by_outline_alone(self):
        # Sick, child, Perpetual and followed, in every mixture (spec 10.11), also in the copy at half size
        self.assertEqual(len({outline_of(cell(n)) for n in PEOPLE}), 16)
        self.assertEqual(len({outline_of(halved(cell(n))) for n in PEOPLE}), 16)
        self.assertEqual(len({outline_of(halved(cell(n))) for n in PEOPLE_DOTS}), 16)
        self.assertEqual(len({shape(halved(halved(cell(n)))) for n in PEOPLE_DOTS}), 16)

    def test_each_mark_is_big_enough_to_see(self):
        for bit in (1, 2, 4, 8):
            for flags in range(16):
                if flags & bit:
                    continue
                for n, least in ((PEOPLE, 6), (PEOPLE_DOTS, 2)):
                    a, b = (outline_of(halved(cell(n[f]))) for f in (flags, flags | bit))
                    self.assertGreaterEqual(sum(x != y for x, y in zip(a, b)), least, f"mark {bit} on {flags}")


class Source(unittest.TestCase):
    """No outside art: every committed pixel and icon line is what the script draws."""

    def test_the_sheet_is_what_the_script_draws(self):
        self.assertEqual(make_art.atlas(), PIXELS)

    def test_the_icon_is_what_the_script_draws(self):
        for path, text in make_art.icon_files().items():
            self.assertEqual((ROOT / path).read_text(), text, path)

    def test_the_icon_stays_inside_the_part_launchers_show(self):
        for _, points in make_art.icon_shapes():
            for x, y in points:
                self.assertLessEqual(((x - 54) ** 2 + (y - 54) ** 2) ** 0.5, 33)

    def test_no_other_pictures_and_a_small_download(self):
        pictures = {p.name for p in (ROOT / "assets/sprites").rglob("*") if p.suffix.lower() in {".png", ".jpg", ".webp", ".gif", ".svg"}}
        self.assertEqual(pictures, {"atlas.png"})
        self.assertLess((ROOT / "assets/sprites/atlas.png").stat().st_size, 60_000)


if __name__ == "__main__":
    unittest.main()
