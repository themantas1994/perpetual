"""What is built on a tile, in the order of `SiteType`, and what lies over a tile: flood, fire and the ground pattern."""

PALETTE = {
    "o": (22, 20, 28, 255),
    "w": (244, 240, 230, 255),
    "n": (150, 98, 55, 255),   # wood
    "N": (105, 66, 38, 255),   # dark wood
    "y": (226, 190, 90, 255),  # straw and gold
    "r": (192, 70, 48, 255),   # red roof
    "s": (170, 172, 178, 255),  # stone
    "S": (106, 110, 120, 255),  # dark stone
    "c": (208, 206, 198, 255),  # concrete
    "b": (70, 150, 220, 255),  # water and glass
    "B": (40, 90, 165, 255),
    "g": (120, 190, 70, 255),  # crop
    "e": (112, 76, 48, 255),   # earth
    "d": (200, 176, 130, 255),  # road
    "R": (214, 40, 50, 255),
    "t": (0, 138, 132, 255),  # teal
}

HUT = [
    "................",
    "................",
    ".......oo.......",
    "......oyyo......",
    ".....oyyyyo.....",
    "....oyyNyyyo....",
    "...oyyyyyNyyo...",
    "..oyNyyyyyyyyo..",
    ".oyyyyyNyyyyNyo.",
    ".oooooooooooooo.",
    "..onnnoooonnno..",
    "..onnnoooonnno..",
    "..onnnoooonnno..",
    "..oooooooooooo..",
    "................",
    "................",
]

HOUSE = [
    "................",
    "..........ooo...",
    "......oo..oNo...",
    ".....orro.oNo...",
    "....orrrrooNo...",
    "...orrrrrrooo...",
    "..orrrrrrrrro...",
    ".orrrrrrrrrrro..",
    "orrrrrrrrrrrrro.",
    "oooooooooooooooo",
    ".onnnnnnnnnnnno.",
    ".onbbnnoonnbbno.",
    ".onbbnnoonnbbno.",
    ".onnnnnoonnnnno.",
    ".oooooooooooooo.",
    "................",
]

STONE_HOUSE = [
    "................",
    "................",
    "..oooooooooooo..",
    ".oSSSSSSSSSSSSo.",
    "oSSSSSSSSSSSSSSo",
    "oooooooooooooooo",
    ".ossSsssSsssSso.",
    ".oSSSSSSSSSSSSo.",
    ".osbbsSoosSbbso.",
    ".osbbsSoosSbbso.",
    ".oSSSSSooSSSSSo.",
    ".ossSssoossSsso.",
    ".ossSssoossSsso.",
    ".oooooooooooooo.",
    "................",
    "................",
]

CONCRETE_HOUSE = [
    "................",
    ".oooooooooooooo.",
    ".occcccccccccco.",
    ".oooooooooooooo.",
    "..occccccccccco.",
    "..ocbbcbbcbbcco.",
    "..ocbbcbbcbbcco.",
    "..occccccccccco.",
    "..ocbbcbbcbbcco.",
    "..ocbbcbbcbbcco.",
    "..occccccccccco.",
    "..ocbbcoocbbcco.",
    "..occccooccccco.",
    "..ooooooooooooo.",
    "................",
    "................",
]

TOWER = [
    ".......oo.......",
    ".......RR.......",
    "....oooooooo....",
    "....osososos....",
    "....osssssso....",
    ".....osssso.....",
    ".....osbbso.....",
    ".....osbbso.....",
    ".....osssso.....",
    ".....osbbso.....",
    ".....osssso.....",
    "....osssssso....",
    "....ossoosso....",
    "....ossoosso....",
    "...oooooooooo...",
    "................",
]

FIELD = [
    "................",
    ".g..g..g..g..g..",
    "ggggggggggggggg.",
    "eeeeeeeeeeeeeee.",
    "eeeeeeeeeeeeeee.",
    ".y..y..y..y..y..",
    "yyyyyyyyyyyyyyy.",
    "eeeeeeeeeeeeeee.",
    "eeeeeeeeeeeeeee.",
    ".g..g..g..g..g..",
    "ggggggggggggggg.",
    "eeeeeeeeeeeeeee.",
    "eeeeeeeeeeeeeee.",
    ".y..y..y..y..y..",
    "yyyyyyyyyyyyyyy.",
    "................",
]

STORE = [
    "................",
    "....oooooooo....",
    "...oNNNNNNNNo...",
    "..oyyyyyyyyyyo..",
    "..oNNNNNNNNNNo..",
    "..onnnnnnnnnno..",
    "..onNnnnnnnNno..",
    "..oooooooooooo..",
    "..onnnnnnnnnno..",
    "..onNnnnnnnNno..",
    "..onnnnnnnnnno..",
    "..oNNNNNNNNNNo..",
    "...oooooooooo...",
    "...oo......oo...",
    "................",
    "................",
]

WELL = [
    "................",
    "..oooooooooooo..",
    "..orrrrrrrrrro..",
    "..oooooooooooo..",
    "...oN......No...",
    "...oN..oo..No...",
    "...oN..oo..No...",
    "..oooooooooooo..",
    ".ossssssssssss o",
    ".osbbbbbbbbbbso.",
    ".osBBBBBBBBBBso.",
    ".ossssssssssss o",
    "..oSSSSSSSSSSo..",
    "...oooooooooo...",
    "................",
    "................",
]

CHANNEL = [
    ".....obbbbo.....",
    ".....obBbbo.....",
    ".....obbbbo.....",
    ".....obbBbo.....",
    ".....obbbbo.....",
    "oooooobbbboooooo",
    "bbbbbbbbbbbbbbbb",
    "bbBbbbbbBbbbbBbb",
    "bbbbBbbbbbbBbbbb",
    "bbbbbbbbbbbbbbbb",
    "oooooobbbboooooo",
    ".....obbbbo.....",
    ".....obBbbo.....",
    ".....obbbbo.....",
    ".....obbBbo.....",
    ".....obbbbo.....",
]

ROAD = [
    "....SddddddS....",
    "....SddddddS....",
    "....SddSddddS...",
    "....SddddddS....",
    "SSSSSddddddSSSSS",
    "ddddddddddddSddd",
    "dddSdddddddddddd",
    "dddddddddddddddd",
    "ddddddddSddddddd",
    "dddddddddddddSdd",
    "ddSddddddddddddd",
    "SSSSSddddddSSSSS",
    "....SddddddS....",
    "....SddddSdS....",
    "....SddddddS....",
    "....SddddddS....",
]

BRIDGE = [
    "................",
    "................",
    "oo....oooo....oo",
    "oNooooNNNNooooNo",
    "NNNNNNNNNNNNNNNN",
    "nnonnonnonnonnon",
    "nnonnonnonnonnon",
    "nnonnonnonnonnon",
    "nnonnonnonnonnon",
    "nnonnonnonnonnon",
    "NNNNNNNNNNNNNNNN",
    "oNooooNNNNooooNo",
    "oo....oooo....oo",
    "................",
    "................",
    "................",
]

WALL = [
    "................",
    "................",
    "................",
    "ooooo.oooo.ooooo",
    "sssso.osso.ossss",
    "SSSSo.oSSo.oSSSS",
    "sssssossssosssss",
    "ssssssssssssssss",
    "oooooooooooooooo",
    "sssossssssossssS",
    "sssossssssossssS",
    "oooooooooooooooo",
    "sssssssossssssos",
    "SSSSSSSoSSSSSSoS",
    "oooooooooooooooo",
    "................",
]

WORKSHOP = [
    "................",
    "...oooooooooo...",
    "..onnnnnnnnnno..",
    ".onnnnnnnnnnnno.",
    "onnnnnnnnnnnnnno",
    "oooooooooooooooo",
    ".oNssssssssssNo.",
    ".oNsooooooSssNo.",
    ".oNSooooooSSsNo.",
    ".oNSSSoooSSSSNo.",
    ".oNsssoooSsssNo.",
    ".oNsssoooSsssNo.",
    ".oNssoooooossNo.",
    ".oooooooooooooo.",
    "................",
    "................",
]

POWER_WORKS = [
    ".ww..ww.........",
    "wwww.www........",
    "..www...........",
    "..oo..oo........",
    "..oSo.oSo.......",
    "..oRo.oRo.......",
    "..oSo.oSo.......",
    "..oSoooSoooooooo",
    "..oSSSSSSSSSSSSo",
    "..oSSSSSSyySSSSo",
    "..oSbbSSyySSbbSo",
    "..oSbbSyyyySbbSo",
    "..oSSSSSSyySSSSo",
    "..oSSSSSyySSSSSo",
    "..oooooooooooooo",
    "................",
]

SCHOOL = [
    ".......oyyy.....",
    ".......oyyy.....",
    ".......oo.......",
    "......oooo......",
    ".....obyybo.....",
    "..oooobyybooo...",
    ".obbbboooobbbbo.",
    "obbbbbbbbbbbbbbo",
    "oooooooooooooooo",
    ".owwwwwwwwwwwwo.",
    ".owbwbwoowbwbwo.",
    ".owbwbwoowbwbwo.",
    ".owwwwwoowwwwwo.",
    ".oooooooooooooo.",
    "................",
    "................",
]

# A white heart on a teal house. No cross: a red one on white, and white on red, are protected emblems
HOSPITAL = [
    "................",
    ".......oo.......",
    ".....ootto......",
    "...ootttttto....",
    ".oottttttttttoo.",
    "otttttttttttttto",
    ".otwwtttttwwtto.",
    ".owwwwtttwwwwto.",
    ".owwwwwwwwwwwto.",
    ".otwwwwwwwwwtto.",
    ".ottwwwwwwwttto.",
    ".otttwwwwwtttto.",
    ".ottttwwwttttto.",
    ".otttttwtttttto.",
    ".oooooooooooooo.",
    "................",
]

SITES = [
    [row.replace(" ", "s") for row in site]
    for site in (HUT, HOUSE, STONE_HOUSE, CONCRETE_HOUSE, TOWER, FIELD, STORE, WELL, CHANNEL, ROAD, BRIDGE, WALL, WORKSHOP,
                 POWER_WORKS, SCHOOL, HOSPITAL)
]


def flood():
    """Blue that lets the ground and the site through, with lighter waves."""
    wave = (0, 1, 1, 0, 0, -1, -1, 0)
    picture = {(x, y): (40, 120, 220, 140) for y in range(16) for x in range(16)}
    for row in (3, 8, 13):
        for x in range(16):
            picture[x, row + wave[x % 8]] = (190, 225, 255, 215)
    return picture


FIRE = [
    "................",
    "........R.......",
    ".......RR.......",
    ".......RRR...R..",
    "...R..RRRR...R..",
    "...RR.RRRRR.RR..",
    "..RRR.RRfRRRRR..",
    "..RRRRRffRRRRR..",
    ".RRfRRRfffRRfRR.",
    ".RRffRfffffRfRR.",
    ".RRfffffyyfffRR.",
    ".RRffyyyyyyffRR.",
    "..RfffyyyyfffR..",
    "...RfffyyfffR...",
    ".....RRRRRR.....",
    "................",
]


def fire():
    colours = {"R": (214, 48, 20, 255), "f": (255, 140, 20, 255), "y": (255, 232, 90, 255)}
    return {(x, y): colours[c] for y, row in enumerate(FIRE) for x, c in enumerate(row) if c != "."}


def ground():
    """8 x 8 grey dots around 128: 1 is darker, 2 lighter, and there are as many of each."""
    rows = ["20100201", "01021020", "10200102", "02010210", "21001020", "00212001", "12000210", "01120002"]
    ones = sum(row.count("1") for row in rows)
    twos = sum(row.count("2") for row in rows)
    assert ones == twos, (ones, twos)
    grey = {"0": 128, "1": 114, "2": 142}
    return {(x, y): (grey[c],) * 3 + (255,) for y, row in enumerate(rows) for x, c in enumerate(row)}
