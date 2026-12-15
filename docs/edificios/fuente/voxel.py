"""Tiny design format + renderers for village buildings (layer plans with grid and legend, isometric view).
Coordinates as tools/office_building.py: x across the front, y up (0 = floor layer, walking on y=1), z from the street (0) to the back."""
from PIL import Image, ImageDraw, ImageFont
import math
class B:
    def __init__(s, name, W, H, D, ymin=0):
        s.name, s.W, s.H, s.D, s.ymin = name, W, H, D, ymin; s.blocks = {}; s.marks = []
    def put(s, x, y, z, name, **props):
        assert 0 <= x < s.W and s.ymin <= y < s.H and 0 <= z < s.D, (s.name, x, y, z, name)
        s.blocks[(x, y, z)] = (name, props)
    def box(s, x0, y0, z0, x1, y1, z1, name, **p):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1): s.put(x, y, z, name, **p)
    def clear(s, x0, y0, z0, x1, y1, z1):
        s.box(x0, y0, z0, x1, y1, z1, 'air')
    def mark(s, x, z, label): s.marks.append((x, z, label))

# colour (top) and shape for each block, for the drawings only
C = {
 'cobblestone':((122,122,122),'full'), 'stone_bricks':((138,138,136),'full'), 'stone':((125,125,125),'full'), 'andesite':((136,136,138),'full'),
 'mossy_cobblestone':((105,125,95),'full'), 'gravel':((130,124,120),'full'), 'coarse_dirt':((120,86,58),'full'), 'dirt':((134,96,67),'full'),
 'oak_planks':((180,145,90),'full'), 'spruce_planks':((115,85,50),'full'), 'dark_oak_planks':((70,46,22),'full'), 'birch_planks':((196,180,124),'full'),
 'oak_log':((110,85,50),'full'), 'spruce_log':((70,52,30),'full'), 'dark_oak_log':((60,44,26),'full'), 'stripped_oak_log':((176,140,86),'full'),
 'stripped_spruce_log':((116,90,52),'full'), 'stripped_dark_oak_log':((96,74,48),'full'),
 'bricks':((150,90,74),'full'), 'calcite':((222,222,214),'full'), 'smooth_stone':((160,160,160),'full'), 'polished_andesite':((132,136,134),'full'),
 'farmland':((96,60,32),'farm'), 'water':((60,100,200),'water'), 'hay_block':((206,170,40),'full'), 'barrel':((130,95,55),'full'),
 'chest':((160,115,50),'small'), 'furnace':((110,110,110),'full'), 'anvil':((70,70,74),'small'), 'coal_block':((24,24,26),'full'),
 'glass':((190,225,235),'glass'), 'glass_pane':((190,225,235),'pane'), 'oak_door':((160,120,70),'door'), 'spruce_door':((110,80,48),'door'),
 'oak_fence':((160,130,80),'post'), 'spruce_fence':((105,78,46),'post'), 'dark_oak_fence':((66,44,24),'post'), 'oak_fence_gate':((160,130,80),'pane'), 'spruce_fence_gate':((105,78,46),'pane'),
 'iron_bars':((150,150,150),'pane'), 'chain':((70,74,84),'post'), 'lantern':((250,200,90),'small'), 'torch':((250,200,90),'post'), 'campfire':((150,90,40),'slab'),
 'oak_stairs':((170,135,82),'stair'), 'spruce_stairs':((100,72,42),'stair'), 'dark_oak_stairs':((62,42,22),'stair'), 'cobblestone_stairs':((122,122,122),'stair'),
 'stone_brick_stairs':((138,138,136),'stair'), 'brick_stairs':((150,90,74),'stair'),
 'oak_slab':((170,135,82),'slab'), 'spruce_slab':((100,72,42),'slab'), 'dark_oak_slab':((62,42,22),'slab'), 'cobblestone_slab':((122,122,122),'slab'),
 'smooth_stone_slab':((160,160,160),'slab'), 'stone_brick_slab':((138,138,136),'slab'), 'brick_slab':((150,90,74),'slab'),
 'oak_trapdoor':((170,135,82),'flat'), 'spruce_trapdoor':((100,72,42),'flat'),
 'white_carpet':((235,235,235),'flat'), 'brown_carpet':((114,72,40),'flat'), 'red_carpet':((160,40,40),'flat'), 'green_carpet':((84,110,28),'flat'),
 'wheat':((200,180,60),'cross'), 'carrots':((230,130,30),'cross'), 'potatoes':((120,170,60),'cross'), 'flower_pot':((150,80,60),'small'),
 'potted_red_tulip':((200,60,60),'small'), 'white_banner':((240,240,240),'banner'), 'white_wall_banner':((240,240,240),'banner'),
 'oak_wall_sign':((180,145,90),'banner'), 'spruce_wall_sign':((115,85,50),'banner'), 'oak_sign':((180,145,90),'banner'),
 'item_frame':((150,110,70),'banner'), 'scaffolding':((196,170,100),'post'), 'grindstone':((140,140,140),'small'),
 'composter':((120,90,50),'full'), 'cauldron':((60,60,64),'full'), 'decorated_pot':((160,90,60),'small'),
 'jigsaw':((180,60,200),'full'), 'bookshelf':((150,100,60),'full'), 'crafting_table':((150,110,70),'full'),
 'farm_station':((60,140,60),'full'), 'bakery_station':((220,190,120),'full'), 'quarry_station':((120,140,170),'full'), 'forge_station':((200,70,40),'full'),
 'kiosk_desk':((180,40,60),'full'), 'storeroom':((150,110,70),'full'), 'white_wool':((235,235,235),'full'), 'red_wool':((160,40,40),'full'),
 'yellow_wool':((230,200,50),'full'), 'lime_wool':((112,185,26),'full'), 'brown_wool':((114,72,40),'full'), 'blue_wool':((53,57,157),'full'),
 'red_terracotta':((143,61,46),'full'), 'cyan_terracotta':((86,91,91),'full'), 'white_terracotta':((210,178,161),'full'),
 'oak_leaves':((60,110,40),'full'), 'azalea_leaves':((90,130,50),'full'), 'pointed_dripstone':((130,100,80),'post'),
 'cobblestone_wall':((122,122,122),'post'), 'stone_brick_wall':((138,138,136),'post'), 'lightning_rod':((200,110,80),'post'),
 'tripwire_hook':((150,150,150),'small'), 'lead_knot':((150,120,80),'small'), 'bell':((230,190,40),'small'),
 'stone_button':((125,125,125),'small'), 'smoker':((90,90,90),'full'), 'blast_furnace':((90,90,90),'full'), 'dried_kelp_block':((50,60,40),'full'),
 'end_rod':((240,240,230),'post'), 'candle':((230,220,180),'small'), 'loom':((180,150,110),'full'),
 'red_banner':((160,40,40),'banner'),
}
def col(name):
    n = name.split(':')[-1]
    for suffix in ('',):
        if n in C: return C[n]
    if n.endswith('_wall_banner') or n.endswith('_banner'): return ((240,240,240),'banner')
    return ((255,0,255),'full')

# ---------------- isometric renderer ----------------
def iso(b, path, s=18, sky=(196,222,240)):
    c = s * math.cos(math.radians(30)); h = s
    X = lambda x: x; Y = lambda z: b.D - 1 - z
    W, D, H = b.W, b.D, b.H
    w = int((W + D) * c + 40); ht = int((W + D) * c * 0.5 + (H - b.ymin) * h + 60)
    img = Image.new('RGBA', (w, ht), sky + (255,)); d = ImageDraw.Draw(img)
    ox = D * c + 20; oy = (H) * h + 30
    def P(X_, Y_, Z_): return (ox + (X_ - Y_) * c, oy + (X_ + Y_) * c * 0.5 - Z_ * h)
    # ground
    g = [P(-1, -1, b.ymin), P(W + 1, -1, b.ymin), P(W + 1, D + 1, b.ymin), P(-1, D + 1, b.ymin)]
    d.polygon(g, fill=(110, 140, 70))
    items = sorted([(k, v) for k, v in b.blocks.items() if v[0] != 'air'], key=lambda e: (X(e[0][0]) + Y(e[0][2]), e[0][1], X(e[0][0])))
    for (x, y, z), (name, p) in items:
        (r, g_, bb), shape = col(name)
        x0, y0 = X(x), Y(z); z0 = y
        def cube(xa, ya, za, xb, yb, zb, alpha=255, shade=1.0):
            top = [P(xa, ya, zb), P(xb, ya, zb), P(xb, yb, zb), P(xa, yb, zb)]
            right = [P(xb, ya, zb), P(xb, yb, zb), P(xb, yb, za), P(xb, ya, za)]
            front = [P(xa, yb, zb), P(xb, yb, zb), P(xb, yb, za), P(xa, yb, za)]
            f = lambda k: (int(min(255, r * k * shade)), int(min(255, g_ * k * shade)), int(min(255, bb * k * shade)), alpha)
            d.polygon(right, fill=f(0.62), outline=(0, 0, 0, 40)); d.polygon(front, fill=f(0.8), outline=(0, 0, 0, 40)); d.polygon(top, fill=f(1.0), outline=(0, 0, 0, 40))
        if shape in ('full', 'farm'): cube(x0, y0, z0, x0 + 1, y0 + 1, z0 + (0.94 if shape == 'farm' else 1))
        elif shape == 'water': cube(x0, y0, z0, x0 + 1, y0 + 1, z0 + 0.88, 220)
        elif shape == 'glass': cube(x0, y0, z0, x0 + 1, y0 + 1, z0 + 1, 120)
        elif shape == 'slab':
            top = p.get('type') == 'top'; cube(x0, y0, z0 + (0.5 if top else 0), x0 + 1, y0 + 1, z0 + (1 if top else 0.5))
        elif shape == 'stair':
            half = p.get('half', 'bottom'); fc = p.get('facing', 'north')
            if half == 'top': cube(x0, y0, z0 + 0.5, x0 + 1, y0 + 1, z0 + 1)
            else: cube(x0, y0, z0, x0 + 1, y0 + 1, z0 + 0.5)
            # the raised half is on the 'facing' side
            fx = {'east': (0.5, 1, 0, 1), 'west': (0, 0.5, 0, 1), 'north': (0, 1, 0, 0.5), 'south': (0, 1, 0.5, 1)}[fc]
            # convert world facing to our X/Y: +x = east = +X ; north = -z = +Y
            xa, xb = x0 + fx[0], x0 + fx[1]
            if fc in ('north', 'south'):
                ya, yb = (y0 + 0.5, y0 + 1) if fc == 'north' else (y0, y0 + 0.5)
            else: ya, yb = y0, y0 + 1
            if half == 'top': cube(xa, ya, z0, xb, yb, z0 + 0.5)
            else: cube(xa, ya, z0 + 0.5, xb, yb, z0 + 1)
        elif shape == 'post': cube(x0 + 0.38, y0 + 0.38, z0, x0 + 0.62, y0 + 0.62, z0 + 1)
        elif shape == 'pane':
            ax = p.get('axis', 'x')
            if ax == 'x': cube(x0, y0 + 0.44, z0, x0 + 1, y0 + 0.56, z0 + 1, 200)
            else: cube(x0 + 0.44, y0, z0, x0 + 0.56, y0 + 1, z0 + 1, 200)
        elif shape == 'door': cube(x0, y0 + 0.8, z0, x0 + 1, y0 + 1, z0 + 1) if p.get('facing', 'south') in ('south', 'north') else cube(x0 + 0.8, y0, z0, x0 + 1, y0 + 1, z0 + 1)
        elif shape == 'flat': cube(x0, y0, z0, x0 + 1, y0 + 1, z0 + 0.08)
        elif shape == 'small': cube(x0 + 0.25, y0 + 0.25, z0 + (0.3 if 'lantern' in name else 0), x0 + 0.75, y0 + 0.75, z0 + (0.8 if 'lantern' in name else 0.6))
        elif shape == 'cross': cube(x0 + 0.2, y0 + 0.2, z0, x0 + 0.8, y0 + 0.8, z0 + 0.6)
        elif shape == 'banner':
            fc = p.get('facing', 'north')
            if fc in ('north', 'south'): cube(x0 + 0.1, y0 + (0.9 if fc == 'north' else 0), z0 - 0.6, x0 + 0.9, y0 + (1 if fc == 'north' else 0.1), z0 + 1)
            else: cube(x0 + (0.9 if fc == 'east' else 0), y0 + 0.1, z0 - 0.6, x0 + (1 if fc == 'east' else 0.1), y0 + 0.9, z0 + 1)
    img.save(path); return img

# ---------------- layer plans ----------------
def plans(b, path, s=26, cols=4):
    used = sorted({v[0] for v in b.blocks.values() if v[0] != 'air'})
    letters = {}
    pool = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789'
    for i, n in enumerate(used): letters[n] = pool[i]
    layers = list(range(b.ymin, b.H))
    layers = [y for y in layers if any(k[1] == y and v[0] != 'air' for k, v in b.blocks.items())]
    tw, th = b.W * s + 40, b.D * s + 50
    rows = (len(layers) + cols - 1) // cols
    leg_h = ((len(used) + 2) // 3) * 16 + 40
    img = Image.new('RGB', (cols * tw + 20, rows * th + leg_h + 20), (245, 242, 232)); d = ImageDraw.Draw(img)
    for i, y in enumerate(layers):
        ox = 10 + (i % cols) * tw + 20; oy = 10 + (i // cols) * th + 22
        d.text((ox, oy - 18), f'capa y={y}' + ('  (suelo)' if y == 0 else '') + ('  (bajo el suelo)' if y < 0 else ''), fill=(0, 0, 0))
        for x in range(b.W):
            for z in range(b.D):
                px, py = ox + x * s, oy + (b.D - 1 - z) * s   # street (z=0) at the bottom
                e = b.blocks.get((x, y, z))
                if e and e[0] != 'air':
                    (r, g, bb), shape = col(e[0])
                    d.rectangle([px, py, px + s - 1, py + s - 1], fill=(r, g, bb), outline=(60, 60, 60))
                    lum = 0.3 * r + 0.6 * g + 0.1 * bb
                    t = letters[e[0]]
                    fc = e[1].get('facing')
                    if fc: t += {'north': '^', 'south': 'v', 'east': '>', 'west': '<', 'up': '', 'down': ''}.get(fc, '')
                    elif e[1].get('axis') in ('x', 'z'): t += '-' if e[1]['axis'] == 'x' else '|'
                    if e[1].get('half') == 'top' or e[1].get('type') == 'top': t += "'"
                    d.text((px + 4, py + 7), t, fill=(0, 0, 0) if lum > 110 else (255, 255, 255))
                else:
                    d.rectangle([px, py, px + s - 1, py + s - 1], outline=(215, 210, 198))
        for (mx, mz, lab) in (b.marks if y == 1 else []):
            px, py = ox + mx * s, oy + (b.D - 1 - mz) * s
            d.ellipse([px + 7, py + 7, px + s - 7, py + s - 7], outline=(200, 0, 0), width=2)
        d.text((ox, oy + b.D * s + 2), 'calle', fill=(120, 120, 120))
        for x in range(0, b.W, 2): d.text((ox + x * s + 9, oy - 9), str(x), fill=(150, 150, 150))
    ly = 10 + rows * th + 10
    d.text((20, ly), "Leyenda: letra = bloque; ^ v < > = facing (^ = norte, hacia la calle esta abajo); - | = eje del tronco; ' = mitad de arriba. Circulo rojo = sitio de un trabajador.", fill=(0, 0, 0))
    for i, n in enumerate(used):
        x = 20 + (i % 3) * ((cols * tw) // 3); yy = ly + 20 + (i // 3) * 16
        d.rectangle([x, yy, x + 12, yy + 12], fill=col(n)[0], outline=(0, 0, 0)); d.text((x + 18, yy), f'{letters[n]}  {n}', fill=(0, 0, 0))
    img.save(path)
