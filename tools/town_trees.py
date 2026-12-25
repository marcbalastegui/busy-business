"""
Writes in each town_block file which logs of its template are trees ("trees": x, y, z in the template's own frame), so
that a village of another biome can give its trees one wood and its beams another. Run it after changing a template.
"""
import glob
import json
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
import nbt

ROOT = os.path.join(os.path.dirname(__file__), "..", "neoforge/src/main/resources/data/busybusiness/")
SOIL = {"grass_block", "dirt", "podzol", "coarse_dirt", "rooted_dirt", "moss_block", "farmland"}
NEAR = [(a, b, c) for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1) if (a, b, c) != (0, 0, 0)]
BUILT = ("planks", "calcite", "bricks", "glass", "cobble", "stripped", "door")


def trees(path):
    t = nbt.plain(nbt.load(path))
    names = [p["Name"].replace("minecraft:", "") for p in t["palette"]]
    at = {tuple(b["pos"]): names[b["state"]] for b in t["blocks"]}
    left, out = {p for p, n in at.items() if n in ("oak_log", "oak_wood")}, []
    while left:
        todo, part = [left.pop()], []
        while todo:
            p = todo.pop()
            part.append(p)
            for d in NEAR:
                q = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
                if q in left:
                    left.remove(q)
                    todo.append(q)
        around = [at.get((p[0] + a, p[1] + b, p[2] + c), "") for p in part for a, b, c in NEAR]
        leaves = sum("leaves" in n for n in around)
        built = sum(any(k in n for k in BUILT) for n in around)
        soil = any(at.get((p[0], p[1] - 1, p[2]), "") in SOIL for p in part)
        if leaves > 4 and leaves > built:
            out.append((part, leaves, built, soil))
        elif leaves:
            print("   not a tree:", os.path.basename(path), len(part), "logs", leaves, "leaves", built, "built", soil, min(part))
    return out


if __name__ == "__main__":
    for f in sorted(glob.glob(ROOT + "structure/town/*.nbt")):
        name = os.path.basename(f)[:-4]
        found = trees(f)
        print(name, [(len(p), l, b, s) for p, l, b, s in found])
        file = ROOT + "town_block/" + name + ".json"
        with open(file, encoding="utf8", newline="") as h: text = h.read()
        data = json.loads(text)
        data.pop("trees", None)
        logs = sorted(p for part, *_ in found for p in part)
        if logs: data["trees"] = [list(p) for p in logs]
        with open(file, "w", encoding="utf8", newline="") as h: h.write(json.dumps(data) + ("\n" if text.endswith("\n") else ""))
