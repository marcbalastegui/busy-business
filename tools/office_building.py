"""
Builds the village office (DESIGN.md 4.11): one building with the three desks, the agency's, the town hall's and
the bank's, and a clerk, a mayor and a banker inside. One version for every village (decided by Marc, 13 Dec).

    python tools/office_building.py           writes the template into the mod's resources
    python tools/office_building.py --preview also writes one picture per layer into art/borradores/office/

Coordinates: x across the front (0..8), y up (0 = floor, at street level), z from the street (0) to the back.
The entrance jigsaw at (4, 0, 0) faces the street (north), like the "building_entrance" of the vanilla houses.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
import nbt  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "neoforge", "src", "main", "resources", "data", "busybusiness", "structure", "village",
                   "office.nbt")
DATA_VERSION = 3955  # Minecraft 1.21.1

W, H, D = 9, 10, 9  # x, y, z: a vanilla medium house; 11 x 11 did not fit in 6 villages out of 100
CX = W // 2  # the door and the town hall's desk
BACK = D - 2  # the back wall (the front wall is z = 1; z = 0 and z = D - 1 are the eaves)
blocks = {}  # (x, y, z) -> (name, {properties}, block entity nbt or None)


def put(x, y, z, name, props=None, be=None):
    blocks[(x, y, z)] = ("minecraft:" + name if ":" not in name else name, props or {}, be)


def stairs(name, facing, half="bottom"):
    return name, {"facing": facing, "half": half, "shape": "straight", "waterlogged": "false"}


# ---- floor and walls (front wall z = 1, back wall z = BACK, sides x = 0 and x = W - 1)
for x in range(W):
    for z in range(1, BACK + 1):
        wall = x in (0, W - 1) or z in (1, BACK)
        put(x, 0, z, "cobblestone" if wall else "spruce_planks")
        for y in range(1, 5):
            if not wall:
                put(x, y, z, "air")
                continue
            corner = x in (0, W - 1) and z in (1, BACK)
            frame = z == 1 and x in (CX - 1, CX + 1)  # logs on each side of the door
            if corner or frame:
                put(x, y, z, "oak_log", {"axis": "y"})
            elif y == 1:
                put(x, y, z, "stone_bricks")
            else:
                put(x, y, z, "oak_planks")
        if wall:
            put(x, 5, z, "oak_log", {"axis": "x"} if z in (1, BACK) else {"axis": "z"})
        else:
            put(x, 5, z, "spruce_planks")

# Windows: two on each side wall, and on each side of the door if the front is wide enough.
for x in ((2, W - 3) if W >= 9 else ()):
    for y in (2, 3):
        put(x, y, 1, "glass_pane", {"north": "false", "south": "false", "east": "true", "west": "true",
                                    "waterlogged": "false"})
for x in (0, W - 1):
    for z in (3, BACK - 2):
        for y in (2, 3):
            put(x, y, z, "glass_pane", {"north": "true", "south": "true", "east": "false", "west": "false",
                                        "waterlogged": "false"})

# The door, facing the street.
put(CX, 1, 1, "oak_door", {"facing": "south", "half": "lower", "hinge": "left", "open": "false", "powered": "false"})
put(CX, 2, 1, "oak_door", {"facing": "south", "half": "upper", "hinge": "left", "open": "false", "powered": "false"})

# ---- roof: spruce stairs from both eaves up to a ridge along x, gables of oak planks.
RIDGE = D // 2
for x in range(W):
    for i in range(RIDGE):  # eave at z = 0 / D - 1, one step in and up each layer
        put(x, 5 + i, i, *stairs("spruce_stairs", "south"))
        put(x, 5 + i, D - 1 - i, *stairs("spruce_stairs", "north"))
    put(x, 5 + RIDGE, RIDGE, "spruce_slab", {"type": "bottom", "waterlogged": "false"})
for x in range(W):
    for i in range(1, RIDGE + 1):
        for z in range(i + 1, D - 1 - i) if i < RIDGE else [RIDGE]:
            if i == RIDGE:
                continue
            # gables at the ends, and the attic cleared inside so a hillside does not show through
            put(x, 5 + i, z, "oak_planks" if x in (0, W - 1) else "air")
    put(x, 5 + RIDGE - 1, RIDGE, "oak_planks" if x in (0, W - 1) else "air")
for x in (0, W - 1):
    put(x, 6, RIDGE, "oak_log", {"axis": "x"})  # a beam end in each gable

# ---- inside: the three desks along the back wall, from left to right as you come in.
DESKS = [(CX + 2, "busybusiness:agency_desk", "busybusiness:clerk"),
         (CX, "busybusiness:town_hall_desk", "busybusiness:mayor"),
         (CX - 2, "busybusiness:bank_desk", "busybusiness:banker")]
ROW = BACK - 1  # the desks' row
for x, desk, _ in DESKS:
    put(x, 1, ROW, desk)
# Between the desks, bookshelves; in the back corners, a plant and a table; by the door, a flower and a barrel.
for x in (CX - 1, CX + 1):
    put(x, 1, ROW, "bookshelf")
    put(x, 2, ROW, "bookshelf")
put(1, 1, 2, "potted_red_tulip")
put(1, 1, ROW, "potted_azalea_bush")
put(W - 2, 1, ROW, "crafting_table")
put(W - 2, 1, 2, "barrel", {"facing": "up", "open": "false"}, nbt.compound(id=nbt.string("minecraft:barrel"),
                                                                           Items=nbt.list_(nbt.COMPOUND, [])))
# A runner from the door to the town hall's desk, and two lanterns.
# It starts one block in: a carpet right behind the door kept the villagers from walking out (seen by Marc, 13 Dec).
for z in range(3, ROW):
    put(CX, 1, z, "red_carpet")
for x in (CX - 1, CX + 1):
    put(x, 4, RIDGE, "lantern", {"hanging": "true", "waterlogged": "false"})

# ---- the step to the street: the entrance jigsaw becomes a cobblestone step.
JIGSAW = nbt.compound(
    id=nbt.string("minecraft:jigsaw"),
    name=nbt.string("minecraft:building_entrance"),
    target=nbt.string("minecraft:building_entrance"),
    pool=nbt.string("minecraft:empty"),
    joint=nbt.string("aligned"),
    final_state=nbt.string("minecraft:cobblestone_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]"),
    placement_priority=nbt.int_(0),
    selection_priority=nbt.int_(0),
)
put(CX, 0, 0, "jigsaw", {"orientation": "north_up"}, JIGSAW)


def villager(x, z, profession):
    """A villager in front of its desk, already in its trade: it takes the desk as its job site."""
    data = nbt.compound(
        id=nbt.string("minecraft:villager"),
        VillagerData=nbt.compound(profession=nbt.string(profession), level=nbt.int_(1),
                                  type=nbt.string("minecraft:plains")),
        Xp=nbt.int_(0),
        Health=nbt.float_(20.0),
        Rotation=nbt.list_(nbt.FLOAT, [nbt.float_(0.0), nbt.float_(0.0)]),
        Motion=nbt.list_(nbt.DOUBLE, [nbt.double(0.0)] * 3),
        OnGround=nbt.byte(1),
    )
    pos = [x + 0.5, 1.0, z + 0.5]
    data.value["Pos"] = nbt.list_(nbt.DOUBLE, [nbt.double(v) for v in pos])
    return nbt.compound(pos=nbt.list_(nbt.DOUBLE, [nbt.double(v) for v in pos]),
                        blockPos=nbt.list_(nbt.INT, [nbt.int_(x), nbt.int_(1), nbt.int_(z)]),
                        nbt=data)


def build():
    palette = []
    index = {}
    out_blocks = []
    for (x, y, z), (name, props, be) in sorted(blocks.items(), key=lambda e: (e[0][1], e[0][2], e[0][0])):
        key = (name, tuple(sorted(props.items())))
        if key not in index:
            index[key] = len(palette)
            entry = {"Name": nbt.string(name)}
            if props:
                entry["Properties"] = nbt.compound_of({k: nbt.string(v) for k, v in props.items()})
            palette.append(nbt.compound_of(entry))
        b = {"pos": nbt.list_(nbt.INT, [nbt.int_(x), nbt.int_(y), nbt.int_(z)]), "state": nbt.int_(index[key])}
        if be is not None:
            b["nbt"] = be
        out_blocks.append(nbt.compound_of(b))
    return nbt.compound(
        DataVersion=nbt.int_(DATA_VERSION),
        size=nbt.list_(nbt.INT, [nbt.int_(W), nbt.int_(H), nbt.int_(D)]),
        palette=nbt.list_(nbt.COMPOUND, palette),
        blocks=nbt.list_(nbt.COMPOUND, out_blocks),
        entities=nbt.list_(nbt.COMPOUND, [villager(x, ROW - 2, prof) for x, _, prof in DESKS]),
    )


COLOURS = {  # for the preview pictures only
    "cobblestone": (120, 120, 120), "stone_bricks": (140, 140, 140), "oak_log": (110, 85, 50),
    "oak_planks": (180, 145, 90), "spruce_planks": (115, 85, 50), "spruce_stairs": (90, 65, 40),
    "spruce_slab": (90, 65, 40), "glass_pane": (190, 225, 235), "oak_door": (160, 120, 70),
    "bookshelf": (150, 100, 60), "red_carpet": (170, 40, 40), "lantern": (250, 200, 90), "barrel": (130, 95, 55),
    "crafting_table": (150, 110, 70), "potted_red_tulip": (200, 60, 60), "potted_azalea_bush": (80, 140, 60),
    "jigsaw": (180, 60, 200), "cobblestone_stairs": (120, 120, 120),
    "agency_desk": (40, 120, 60), "town_hall_desk": (40, 70, 160), "bank_desk": (200, 170, 40),
}


def preview(folder):
    """One picture per layer (seen from above, the street at the bottom) and the front, scaled up."""
    from PIL import Image, ImageDraw
    os.makedirs(folder, exist_ok=True)
    s = 24

    def colour(name):
        return COLOURS.get(name.split(":")[1], (255, 0, 255))

    for y in range(H):
        img = Image.new("RGB", (W * s, D * s), (235, 235, 225))
        d = ImageDraw.Draw(img)
        for (x, by, z), (name, _, _) in blocks.items():
            if by != y or name.endswith(":air"):
                continue
            d.rectangle([x * s, (D - 1 - z) * s, x * s + s - 1, (D - 1 - z) * s + s - 1], fill=colour(name),
                        outline=(40, 40, 40))
        if y == 1:
            for x, _, _ in DESKS:
                z = ROW - 2
                d.ellipse([x * s + 6, (D - 1 - z) * s + 6, x * s + s - 6, (D - 1 - z) * s + s - 6], fill=(30, 30, 30))
        img.save(os.path.join(folder, f"layer_{y:02d}.png"))
    # The front: for each (x, y), the first block seen from the street.
    img = Image.new("RGB", (W * s, H * s), (200, 225, 245))
    d = ImageDraw.Draw(img)
    for x in range(W):
        for y in range(H):
            for z in range(D):
                b = blocks.get((x, y, z))
                if b and not b[0].endswith(":air"):
                    d.rectangle([x * s, (H - 1 - y) * s, x * s + s - 1, (H - 1 - y) * s + s - 1], fill=colour(b[0]),
                                outline=(40, 40, 40))
                    break
    img.save(os.path.join(folder, "front.png"))


if __name__ == "__main__":
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    nbt.save(OUT, build())
    print("wrote", OUT, len(blocks), "blocks")
    if "--preview" in sys.argv:
        folder = os.path.join(ROOT, "art", "borradores", "office")
        preview(folder)
        print("previews in", folder)
