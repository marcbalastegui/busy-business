"""
Builds the producers' buildings (DESIGN.md 5): indoor farm, bakery, quarry and forge, each with its work blocks and
its workers inside, and the kiosk with its peddler. The design is Daemon's (docs/edificios/fuente/producers.py, the source of truth: change it there);
this script turns it into structure templates and fixes what the game needs and a drawing does not show.

    python tools/producer_buildings.py       writes the five templates into the mod's resources (needs Pillow,
                                             because the design source also draws)

Same coordinates as office_building.py: x across the front, y up, z from the street (0) to the back.
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(ROOT, "docs", "edificios", "fuente"))
import nbt  # noqa: E402
import producers as design  # noqa: E402

OUT = os.path.join(ROOT, "neoforge", "src", "main", "resources", "data", "busybusiness", "structure", "village")
DATA_VERSION = 3955  # Minecraft 1.21.1
STATIONS = ("farm_station", "bakery_station", "quarry_station", "forge_station", "kiosk_desk")

# Daemon's banner for each guild: base colour, then (colour, pattern) in order.
BANNERS = {
    "farm": ("green", [("brown", "stripe_bottom"), ("yellow", "flower"), ("yellow", "border")]),
    "bakery": ("brown", [("yellow", "circle"), ("brown", "cross"), ("yellow", "border")]),
    "quarry": ("blue", [("light_gray", "bricks"), ("blue", "half_horizontal"), ("yellow", "border")]),
    "forge": ("red", [("black", "stripe_middle"), ("black", "stripe_center"), ("black", "stripe_bottom"),
                      ("orange", "triangle_top"), ("yellow", "border")]),
}
SIDES = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
# Blocks a fence, a pane or a wall does not join to.
NOT_FULL = ("_stairs", "_slab", "_door", "_trapdoor", "_fence", "_fence_gate", "_wall", "_pane", "_bars", "_carpet",
            "_banner", "_sign", "_pot")
NOT_FULL_NAMES = ("air", "water", "farmland", "chest", "anvil", "lantern", "chain", "wheat", "carrots", "potatoes",
                  "jigsaw", "glass_pane", "iron_bars")


def full(name):
    return name is not None and name not in NOT_FULL_NAMES and not name.endswith(NOT_FULL)


def adjust(kind, b):
    """What the drawing does not show but the game needs."""
    put = lambda x, y, z, name, **p: b.blocks.__setitem__((x, y, z), (name, p))
    if kind in ("bakery", "forge"):
        # The lanterns hung from nothing (there is no ceiling): a beam across the room for each.
        for x in (3, 7):
            for z in range(2, 9):
                put(x, 5, z, "stripped_dark_oak_log", axis="z")
    # The side door to the cart (10, 1..2, 4) had something standing in front of it: one block further in.
    if kind == "bakery":
        b.blocks[(9, 1, 5)] = b.blocks[(9, 1, 4)]
        put(9, 1, 4, "air")
    if kind == "forge":
        for y in (1, 2):
            b.blocks[(9, y, 6)] = b.blocks[(9, y, 4)]
            put(9, y, 4, "air")
    if kind == "quarry":
        # Villagers open doors but not gates: shut, the quarrymen could never leave the yard.
        for k, (name, p) in list(b.blocks.items()):
            if name == "spruce_fence_gate":
                b.blocks[k] = (name, {**p, "open": "true"})
        # The whole piece goes one block down so the pit is dug into the ground (decided by Marc, 16 Dec): the yard
        # is level with the street, so the entrance is the block above the floor.
        del b.blocks[(5, 0, 0)]
        put(5, 1, 0, "jigsaw", orientation="north_up")
    if kind == "kiosk":
        # The drawing has no step up from the street, and what stands there hung in the air.
        b.D = 6
        for x in range(7):
            if x in (0, 6):
                put(x, 0, 0, "cobblestone")
            elif x != 3:  # the middle one is the jigsaw's
                put(x, 0, 0, "cobblestone_stairs", facing="south", half="bottom", shape="straight")
        put(2, 2, 4, "spruce_slab", type="top")  # a shelf for the flower pot
        for x in range(7):
            for y in range(1, 5):
                for z in range(6):
                    b.blocks.setdefault((x, y, z), ("air", {}))
        return
    # Nothing of the hill may stay inside the plot: up to 3 high it is cleared (the yard, the loading bay).
    for x in range(b.W):
        for z in range(1, 10):
            for y in range(1, 4):
                b.blocks.setdefault((x, y, z), ("air", {}))


def state(b, pos):
    """Name and properties of a block, with its joints to its neighbours: a template is placed as it is written."""
    name, props = b.blocks[pos]
    props = dict(props)
    x, y, z = pos
    near = {s: b.blocks.get((x + dx, y, z + dz), (None, {})) for s, (dx, dz) in SIDES.items()}
    if name.endswith(("_pane", "iron_bars")):
        props.pop("axis", None)
        for s, (n, _) in near.items():
            joins = full(n) or (n is not None and n.endswith(("_pane", "iron_bars", "_wall")))
            props[s] = "true" if joins else "false"
    elif name.endswith("_fence"):
        for s, (n, p) in near.items():
            gate = n is not None and n.endswith("_fence_gate") and (p["facing"] in ("north", "south")) == (
                s in ("east", "west"))
            props[s] = "true" if full(n) or gate or (n is not None and n.endswith("_fence")) else "false"
    elif name == "cobblestone_wall":
        above = b.blocks.get((x, y + 1, z), (None, {}))[0]
        joined = []
        for s, (n, p) in near.items():
            gate = n is not None and n.endswith("_fence_gate") and (p["facing"] in ("north", "south")) == (
                s in ("east", "west"))
            join = full(n) or gate or n == "cobblestone_wall"
            props[s] = ("tall" if full(above) else "low") if join else "none"
            if join:
                joined.append(s)
        props["up"] = "false" if sorted(joined) in (["north", "south"], ["east", "west"]) else "true"
    elif name.endswith("_fence_gate"):
        props.pop("axis", None)
        sides = ("east", "west") if props["facing"] in ("north", "south") else ("north", "south")
        props["in_wall"] = "true" if any(near[s][0] == "cobblestone_wall" for s in sides) else "false"
    return name, props


def jigsaw(final_state):
    return nbt.compound(
        id=nbt.string("minecraft:jigsaw"), name=nbt.string("minecraft:building_entrance"),
        target=nbt.string("minecraft:building_entrance"), pool=nbt.string("minecraft:empty"),
        joint=nbt.string("aligned"), final_state=nbt.string(final_state),
        placement_priority=nbt.int_(0), selection_priority=nbt.int_(0))


def banner(patterns):
    return nbt.compound(id=nbt.string("minecraft:banner"), patterns=nbt.list_(nbt.COMPOUND, [
        nbt.compound(color=nbt.string(c), pattern=nbt.string("minecraft:" + p)) for c, p in patterns]))


def worker(x, y, z, profession, yaw=0.0):
    """A worker in its trade. The point of experience makes the trade stay (as in any villager who has traded):
    without it Minecraft takes it away before they reach their work block."""
    pos = nbt.list_(nbt.DOUBLE, [nbt.double(v) for v in (x + 0.5, float(y), z + 0.5)])
    data = nbt.compound(
        id=nbt.string("minecraft:villager"),
        VillagerData=nbt.compound(profession=nbt.string(profession), level=nbt.int_(1),
                                  type=nbt.string("minecraft:plains")),
        Xp=nbt.int_(1), Health=nbt.float_(20.0),
        Rotation=nbt.list_(nbt.FLOAT, [nbt.float_(yaw), nbt.float_(0.0)]),
        Motion=nbt.list_(nbt.DOUBLE, [nbt.double(0.0)] * 3), OnGround=nbt.byte(1), Pos=pos)
    return nbt.compound(pos=pos, blockPos=nbt.list_(nbt.INT, [nbt.int_(x), nbt.int_(y), nbt.int_(z)]), nbt=data)


def build(kind, b, profession):
    adjust(kind, b)
    down = -b.ymin  # a template starts at y = 0
    colour, patterns = BANNERS.get(kind, (None, None))
    palette, index, out = [], {}, []
    stations = 0
    for pos in sorted(b.blocks, key=lambda p: (p[1], p[2], p[0])):
        name, props = state(b, pos)
        be = None
        if name == "jigsaw":
            be = jigsaw("minecraft:air" if kind == "quarry" else
                        "minecraft:cobblestone_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]")
        elif name == "white_wall_banner":
            name, be = colour + "_wall_banner", banner(patterns)
        elif name in STATIONS:
            stations += 1
        name = ("busybusiness:" if name in STATIONS else "minecraft:") + name
        key = (name, tuple(sorted(props.items())))
        if key not in index:
            index[key] = len(palette)
            entry = {"Name": nbt.string(name)}
            if props:
                entry["Properties"] = nbt.compound_of({k: nbt.string(v) for k, v in props.items()})
            palette.append(nbt.compound_of(entry))
        x, y, z = pos
        block = {"pos": nbt.list_(nbt.INT, [nbt.int_(x), nbt.int_(y + down), nbt.int_(z)]),
                 "state": nbt.int_(index[key])}
        if be is not None:
            block["nbt"] = be
        out.append(nbt.compound_of(block))
    # One worker for each work block, where the design puts them.
    spots = [(x, z) for x, z, label in b.marks if label != "carro"][:stations]
    for x, z in spots:
        assert b.blocks[(x, 1, z)][0] == "air", (kind, x, z, b.blocks[(x, 1, z)])
    return nbt.compound(
        DataVersion=nbt.int_(DATA_VERSION),
        size=nbt.list_(nbt.INT, [nbt.int_(b.W), nbt.int_(b.H + down), nbt.int_(b.D)]),
        palette=nbt.list_(nbt.COMPOUND, palette), blocks=nbt.list_(nbt.COMPOUND, out),
        entities=nbt.list_(nbt.COMPOUND, [worker(x, 1 + down, z, profession, 180.0 if kind == "kiosk" else 0.0)
                                              for x, z in spots])), stations


if __name__ == "__main__":
    for kind, make, trade in (("farm", design.farm, "farm_hand"), ("bakery", design.bakery, "baker"),
                              ("quarry", design.quarry, "quarryman"), ("forge", design.forge, "foundry_hand"),
                              ("kiosk", design.kiosk, "peddler")):
        template, n = build(kind, make(), "busybusiness:" + trade)
        nbt.save(os.path.join(OUT, kind + ".nbt"), template)
        print(kind, "written with", n, "workers")
