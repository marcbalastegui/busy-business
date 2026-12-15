"""Busy Business: las cuatro productoras y el quiosco (diseño de Daemon, 15 dic 2026).
Mismas coordenadas que tools/office_building.py: x a lo ancho de la fachada, y hacia arriba (0 = capa del suelo,
se pisa en y=1), z desde la calle (0) hacia el fondo. +z = sur, la calle queda al norte (como la oficina).
Cada edificio: entrada centrada en la fachada (jigsaw en z=0), cuerpo de 11 de ancho x 9 de fondo y una zona de
carga de 2 de ancho a la derecha (x 11..12) con poste de amarre: 13 x 11 en total."""
from voxel import B, iso, plans
def stairs(b, x, y, z, name, facing, half='bottom'): b.put(x, y, z, name, facing=facing, half=half, shape='straight')
DOOR = lambda b, x, z, wood='spruce', facing='south': (b.put(x, 1, z, f'{wood}_door', facing=facing, half='lower', hinge='left'),
                                                      b.put(x, 2, z, f'{wood}_door', facing=facing, half='upper', hinge='left'))

def shell(b, M, wall_h=5, ridge='z', x0=0, x1=10, z0=1, z1=9):
    """walls, frame, floor and a gable roof. M: dict of materials."""
    cx = (x0 + x1) // 2
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            wall = x in (x0, x1) or z in (z0, z1)
            b.put(x, 0, z, M['found'] if wall else M['floor'])
            for y in range(1, wall_h + 1):
                if not wall: b.put(x, y, z, 'air'); continue
                corner = x in (x0, x1) and z in (z0, z1)
                post = (z in (z0, z1) and x in (cx - 1, cx + 1, x0 + 2 if x1 - x0 > 8 else -1, x1 - 2 if x1 - x0 > 8 else -1)) or (x in (x0, x1) and z == (z0 + z1) // 2)
                if corner or post: b.put(x, y, z, M['log'], axis='y')
                elif y == 1: b.put(x, y, z, M['base'])
                else: b.put(x, y, z, M['wall'])
            top = wall_h + 1
            if wall: b.put(x, top, z, M['log'], axis='x' if z in (z0, z1) else 'z')
            else: b.put(x, top, z, M['ceil']) if M.get('ceil') else b.put(x, top, z, 'air')
    # roof
    if ridge == 'x':
        n = (z1 - z0) // 2 + 1
        for x in range(x0, x1 + 1):
            for i in range(n + 1):
                y = wall_h + 1 + i
                if y >= b.H: break
                za, zb = z0 - 1 + i, z1 + 1 - i
                if za < zb:
                    stairs(b, x, y, za, M['stair'], 'south'); stairs(b, x, y, zb, M['stair'], 'north')
                    for z in range(za + 1, zb):
                        b.put(x, y, z, M['gable'] if x in (x0, x1) else 'air')
                elif za == zb: b.put(x, y, za, M['slab'], type='bottom')
    else:
        n = (x1 - x0) // 2 + 1
        for z in range(z0 - 1, z1 + 2):
            for i in range(n + 1):
                y = wall_h + 1 + i
                if y >= b.H: break
                xa, xb = x0 - 1 + i, x1 + 1 - i
                if xa < 0: xa = x0 - 0; 
                if xa < xb:
                    stairs(b, xa, y, z, M['stair'], 'east'); stairs(b, xb, y, z, M['stair'], 'west')
                    for x in range(xa + 1, xb):
                        b.put(x, y, z, M['gable'] if z in (z0, z1) else 'air')
                elif xa == xb: b.put(xa, y, z, M['slab'], type='bottom')
    b.put(cx, 0, 0, 'jigsaw', orientation='north_up')
    DOOR(b, cx, z0, M.get('door', 'spruce'))
    b.put(cx, 0, z0, M['floor'])

def windows(b, xs=(), zs=(), side_x=(0, 10), ys=(2, 3), front_z=1):
    for x in xs:
        for y in ys: b.put(x, y, front_z, 'glass_pane', axis='x')
    for sx in side_x:
        for z in zs:
            for y in ys: b.put(sx, y, z, 'glass_pane', axis='z')

def loading_bay(b, ground='coarse_dirt', roof='spruce_slab', post='spruce_fence', side_door_z=5, wall_x=10):
    """2-wide loading lane on the right (x 11..12): hitching post at the street end, a lean-to on fences,
    barrels and a hay bale where the cart stops, a side door from the building."""
    for x in (11, 12):
        for z in range(1, 10): b.put(x, 0, z, ground if (x + z) % 3 else 'gravel')
    b.put(12, 1, 1, post); b.put(12, 2, 1, 'lead_knot') if False else None      # hitching post (the mules are tied here)
    for z in (3, 8): b.put(12, 1, z, post); b.put(12, 2, z, post); b.put(12, 3, z, post)
    for z in range(2, 10):
        for x in (11, 12): b.put(x, 4, z, roof, type='bottom')
    b.put(12, 1, 9, 'barrel', facing='up'); b.put(11, 1, 9, 'barrel', facing='up'); b.put(12, 2, 9, 'hay_block', axis='y')
    b.put(wall_x, 1, side_door_z, 'spruce_door', facing='east', half='lower', hinge='left')
    b.put(wall_x, 2, side_door_z, 'spruce_door', facing='east', half='upper', hinge='left')
    b.mark(11, 5, 'carro')

def no_job_sites(b):
    """Barrels (fisherman) and cauldrons (leatherworker) are vanilla job sites: an unemployed villager would take them.
    Storage goes in chests and decorated pots instead; the forge's quench tub becomes a water trough in the floor."""
    i = 0
    for k, (n, p) in list(b.blocks.items()):
        if n == 'barrel':
            b.blocks[k] = ('chest', {'facing': 'north'}) if i % 2 == 0 else ('decorated_pot', {})
            i += 1
        elif n == 'cauldron':
            b.blocks[k] = ('air', {}); x, y, z = k; b.blocks[(x, y - 1, z)] = ('water', {})
    return b

def sign(b, x, y, z, logo_color='white'):
    """company banner over the door (wall banner facing the street) + a sign below it for the name"""
    b.put(x, y, z - 1 + 1, f'{logo_color}_wall_banner', facing='north') if False else b.put(x, y, z, f'{logo_color}_wall_banner', facing='north')

# =====================================================================================================
def farm():
    b = B('granja_interior', 13, 12, 11)
    M = dict(found='cobblestone', floor='coarse_dirt', base='stone_bricks', wall='spruce_planks', log='stripped_oak_log',
             stair='dark_oak_stairs', slab='dark_oak_slab', gable='spruce_planks', door='spruce')
    shell(b, M, wall_h=4, ridge='z')
    # big barn front: hayloft opening in the gable with a hay bale and a beam
    b.put(5, 7, 1, 'air'); b.put(5, 8, 1, 'air'); b.put(5, 7, 2, 'hay_block', axis='y'); b.put(5, 9, 0, 'oak_fence')
    b.put(5, 8, 0, 'chain'); b.put(5, 7, 0, 'chain')
    windows(b, xs=(), zs=(3, 7), ys=(2, 3))
    # interior beds: farmland with a water block in the middle of each, aisle in the centre (x 4..6)
    for (xa, xb, crop) in ((1, 3, 'wheat'), (7, 9, None)):
        for x in range(xa, xb + 1):
            for z in range(3, 8):
                if x == (xa + xb) // 2 and z == 5: b.put(x, 0, z, 'water'); b.put(x, 1, z, 'oak_trapdoor', facing='north', half='bottom', open='false'); continue
                b.put(x, 0, z, 'farmland', moisture='7')
                cr = crop or ('carrots' if z < 5 else 'potatoes')
                b.put(x, 1, z, cr, age='7')
    for x in (4, 6):
        for z in range(3, 8): b.put(x, 0, z, 'spruce_planks')
    for z in range(2, 9): b.put(5, 0, z, 'spruce_planks')
    # bed edging (planks curb)
    for z in range(2, 9):
        for x in (0,): pass
    # back row: stations, storage
    b.put(3, 1, 8, 'farm_station'); b.put(7, 1, 8, 'farm_station'); b.put(5, 1, 8, 'farm_station')
    b.put(1, 1, 8, 'hay_block', axis='y'); b.put(1, 2, 8, 'hay_block', axis='x'); b.put(2, 1, 8, 'hay_block', axis='y')
    b.put(9, 1, 8, 'barrel', facing='up'); b.put(8, 1, 8, 'barrel', facing='up'); b.put(9, 2, 8, 'barrel', facing='up')
    b.put(1, 1, 2, 'barrel', facing='up'); b.put(9, 1, 2, 'chest', facing='west')
    # lanterns from the tie beam, skylight
    for x in (3, 7):
        b.put(x, 5, 5, 'spruce_fence'); b.put(x, 4, 5, 'lantern', hanging='true')
    for z in range(2, 9): b.put(5, 5, z, 'stripped_oak_log', axis='z')     # tie beam along the ridge
    for z in (4, 6): b.put(4, 9, z, 'glass'); b.put(6, 9, z, 'glass') if False else None
    for (x, z) in ((4, 7), (6, 7), (4, 4), (6, 4)): b.mark(x, z, 'peón')
    b.put(5, 4, 0, 'white_wall_banner', facing='north')                    # company banner over the door
    loading_bay(b, side_door_z=4)
    return no_job_sites(b)

def bakery():
    b = B('horno_industrial', 13, 12, 11)
    M = dict(found='cobblestone', floor='spruce_planks', base='stone_bricks', wall='calcite', log='dark_oak_log',
             stair='spruce_stairs', slab='spruce_slab', gable='calcite', door='spruce')
    shell(b, M, wall_h=4, ridge='x')
    windows(b, xs=(2, 8), zs=(3, 7))
    # back wall of brick with three ovens (furnaces) and a chimney
    for x in range(1, 10):
        for y in range(1, 5): b.put(x, y, 8, 'bricks')
    for x in (2, 5, 8):
        b.put(x, 1, 8, 'furnace', facing='north', lit='true'); b.put(x, 2, 8, 'bricks')
        b.put(x, 1, 7, 'brick_slab', type='bottom') if False else None
    for y in range(5, 12): b.put(5, y, 8, 'bricks') if y < 11 else b.put(5, y, 8, 'brick_slab', type='bottom')
    for y in (9, 10): b.put(5, y, 8, 'bricks')
    b.put(5, 11, 8, 'campfire', lit='true', signal_fire='false') if False else None
    # kneading troughs in the middle, flour sacks and wheat in the corner
    b.put(3, 1, 5, 'bakery_station'); b.put(7, 1, 5, 'bakery_station')
    b.put(1, 1, 2, 'barrel', facing='up'); b.put(1, 1, 3, 'barrel', facing='up'); b.put(1, 2, 2, 'white_carpet')
    b.put(2, 1, 2, 'hay_block', axis='y'); b.put(1, 1, 4, 'white_wool'); b.put(1, 2, 3, 'white_wool') if False else None
    b.put(9, 1, 2, 'chest', facing='west'); b.put(9, 1, 3, 'barrel', facing='up'); b.put(9, 1, 4, 'barrel', facing='up')
    b.put(9, 2, 3, 'white_carpet')
    b.put(1, 1, 6, 'oak_slab', type='top'); b.put(1, 1, 7, 'oak_slab', type='top')   # cooling shelves
    b.put(9, 1, 6, 'oak_slab', type='top'); b.put(9, 1, 7, 'oak_slab', type='top')
    for x in (3, 7): b.put(x, 4, 4, 'lantern', hanging='true')
    for (x, z) in ((3, 6), (7, 6), (2, 7), (8, 7)): b.mark(x, z, 'panadero')
    b.put(5, 4, 0, 'white_wall_banner', facing='north')
    loading_bay(b, side_door_z=4)
    return no_job_sites(b)

def quarry():
    """open yard with a shallow pit (1 deep, layer y=-1), a wooden crane and a roofed mason's shed at the back."""
    b = B('cantera', 13, 12, 11, ymin=-1)
    cx = 5
    for x in range(0, 11):
        for z in range(1, 10):
            b.put(x, -1, z, 'stone')
            wall = x in (0, 10) or z in (1, 9)
            b.put(x, 0, z, 'cobblestone' if wall else 'gravel' if (x + z) % 4 else 'andesite')
            if wall:
                b.put(x, 1, z, 'cobblestone_wall' if z != 9 else 'cobblestone')
                if z == 9 or (x in (0, 10) and z >= 6): b.box(x, 1, z, x, 3, z, 'cobblestone')
    # the shed: back three rows (z 6..9), roof of spruce slabs on posts
    for x in range(0, 11):
        for z in range(6, 10): b.put(x, 4, z, 'spruce_slab', type='bottom') if z < 9 else b.put(x, 4, z, 'spruce_planks')
        b.put(x, 5, 9, 'spruce_slab', type='bottom') if False else None
    for x in (0, 4, 6, 10): b.put(x, 1, 6, 'spruce_fence'); b.put(x, 2, 6, 'spruce_fence'); b.put(x, 3, 6, 'spruce_fence')
    for x in range(0, 11): b.put(x, 4, 5, 'spruce_stairs', facing='south', half='bottom', shape='straight')
    b.put(2, 1, 8, 'quarry_station'); b.put(5, 1, 8, 'quarry_station'); b.put(8, 1, 8, 'quarry_station')
    b.put(1, 1, 8, 'stone_bricks'); b.put(1, 2, 8, 'stone_bricks'); b.put(1, 1, 7, 'smooth_stone'); b.put(9, 1, 8, 'cobblestone'); b.put(9, 2, 8, 'cobblestone_slab', type='bottom')
    b.put(9, 1, 7, 'barrel', facing='up')
    for x in (3, 7): b.put(x, 3, 7, 'lantern', hanging='true')
    # the pit: x 2..7, z 2..4, one deep, stepped edge
    for x in range(2, 8):
        for z in range(2, 5):
            b.put(x, 0, z, 'air'); b.put(x, -1, z, 'stone' if (x + z) % 3 else 'andesite')
    b.put(2, 0, 4, 'cobblestone_stairs', facing='east', half='bottom', shape='straight')
    b.put(7, -1, 3, 'cobblestone'); b.put(6, -1, 4, 'gravel')
    # crane: mast at (8,2), arm over the pit along -x, chain and a hanging block
    for y in range(1, 8): b.put(8, y, 2, 'spruce_log', axis='y')
    for x in range(3, 9): b.put(x, 7, 2, 'spruce_fence') if x < 8 else None
    b.put(4, 7, 2, 'spruce_fence'); b.put(3, 7, 2, 'spruce_fence'); b.put(8, 8, 2, 'spruce_fence'); b.put(9, 1, 2, 'barrel', facing='up')
    for y in (6, 5, 4, 3): b.put(4, y, 2, 'chain', axis='y')
    b.put(4, 2, 2, 'stone')
    b.put(9, 1, 3, 'scaffolding') if False else None
    # entrance: gap with a gate in the front wall
    b.put(cx, 1, 1, 'spruce_fence_gate', facing='north', open='false', axis='x')
    for x in (cx - 1, cx + 1): b.put(x, 1, 1, 'cobblestone'); b.put(x, 2, 1, 'cobblestone'); b.put(x, 3, 1, 'cobblestone_wall')
    b.put(cx - 1, 4, 1, 'lantern', hanging='false') if False else None
    b.put(cx, 0, 0, 'jigsaw', orientation='north_up'); b.put(cx, 0, 1, 'gravel')
    b.put(cx - 1, 2, 0, 'white_wall_banner', facing='north')
    for (x, z) in ((2, 7), (5, 7), (8, 7), (8, 4)): b.mark(x, z, 'cantero')
    loading_bay(b, ground='gravel', side_door_z=4)
    b.put(10, 1, 4, 'spruce_fence_gate', facing='east', open='false'); b.put(10, 2, 4, 'air')
    return no_job_sites(b)

def forge():
    b = B('herreria_grande', 13, 12, 11)
    M = dict(found='cobblestone', floor='polished_andesite', base='cobblestone', wall='stone_bricks', log='dark_oak_log',
             stair='dark_oak_stairs', slab='dark_oak_slab', gable='dark_oak_planks', door='spruce')
    shell(b, M, wall_h=4, ridge='x')
    windows(b, xs=(2, 8), zs=(3,))
    # two forges against the back wall: brick hearth, a lit furnace inside, anvil in front, chimney
    for fx in (2, 8):
        for x in (fx - 1, fx, fx + 1):
            for y in (1, 2): b.put(x, y, 8, 'bricks')
            b.put(x, 3, 8, 'brick_slab', type='bottom')
        b.put(fx, 1, 8, 'furnace', facing='north', lit='true'); b.put(fx, 2, 8, 'iron_bars', axis='x') if False else None
        for y in range(3, 11): b.put(fx, y, 8, 'bricks')
        b.put(fx, 1, 6, 'anvil', facing='east')
    b.put(4, 1, 7, 'forge_station'); b.put(6, 1, 7, 'forge_station'); b.put(5, 1, 4, 'forge_station')
    b.put(5, 1, 8, 'cauldron')        # quench tub
    # storage: coal and iron by the door
    b.put(1, 1, 2, 'coal_block'); b.put(1, 1, 3, 'barrel', facing='up'); b.put(2, 1, 2, 'barrel', facing='up')
    b.put(9, 1, 2, 'chest', facing='west'); b.put(9, 1, 3, 'barrel', facing='up')
    for z in (4, 5): b.put(9, 2, z, 'iron_bars', axis='z'); b.put(9, 1, z, 'smooth_stone_slab', type='top')   # tool rack
    for x in (3, 7): b.put(x, 4, 5, 'lantern', hanging='true')
    for (x, z) in ((3, 6), (7, 6), (2, 5), (8, 5)): b.mark(x, z, 'herrero')
    b.put(5, 4, 0, 'white_wall_banner', facing='north')
    loading_bay(b, side_door_z=4)
    b.put(10, 3, 3, 'glass_pane', axis='z') if False else None
    return no_job_sites(b)

def kiosk():
    """7x7, 6 high: a market stall. Open counter facing the street, striped awning, hanging goods."""
    b = B('quiosco', 7, 8, 7)
    for x in range(7):
        for z in range(1, 6): b.put(x, 0, z, 'spruce_planks' if 0 < x < 6 and 1 < z < 5 else 'cobblestone')
    for (x, z) in ((0, 1), (6, 1), (0, 5), (6, 5)):
        for y in range(1, 5): b.put(x, y, z, 'spruce_log', axis='y')
    for x in range(1, 6):                       # back wall with shelves
        for y in range(1, 5): b.put(x, y, 5, 'spruce_planks')
    for z in (2, 3, 4):                         # side walls, lower half closed
        for x in (0, 6):
            b.put(x, 1, z, 'spruce_planks'); b.put(x, 2, z, 'spruce_planks') if z == 4 else b.put(x, 2, z, 'spruce_fence')
    for x in (1, 3, 5): b.put(x, 2, 5, 'barrel', facing='north') if x != 3 else b.put(x, 2, 5, 'bookshelf')
    for x in (1, 5): b.put(x, 3, 5, 'spruce_slab', type='top')
    b.put(2, 3, 4, 'flower_pot'); b.put(4, 3, 4, 'decorated_pot') if False else None
    # counter across the front: the kiosk desk in the middle, trapdoor counters either side, a gap to go round on the right
    b.put(3, 1, 2, 'kiosk_desk'); b.put(2, 1, 2, 'spruce_trapdoor', facing='north', half='top', open='false')
    b.put(1, 1, 2, 'barrel', facing='up'); b.put(4, 1, 2, 'spruce_trapdoor', facing='north', half='top', open='false')
    b.put(5, 1, 2, 'air')                      # way in behind the counter
    b.put(1, 2, 2, 'flower_pot'); b.put(4, 2, 2, 'lantern', hanging='false')
    # roof: flat planks + striped awning out over the street (wool, red and white) and a ridge sign
    for x in range(7):
        for z in range(1, 6): b.put(x, 5, z, 'spruce_planks')
        b.put(x, 5, 0, 'red_wool' if x % 2 == 0 else 'white_wool')
        b.put(x, 4, 0, 'red_carpet' if False else 'air')
    for x in range(7):
        b.put(x, 6, 3, 'spruce_slab', type='bottom'); b.put(x, 6, 2, 'spruce_stairs', facing='south', half='bottom', shape='straight')
        b.put(x, 6, 4, 'spruce_stairs', facing='north', half='bottom', shape='straight'); b.put(x, 6, 1, 'spruce_slab', type='bottom'); b.put(x, 6, 5, 'spruce_slab', type='bottom')
    b.put(0, 3, 0, 'spruce_fence'); b.put(6, 3, 0, 'spruce_fence'); b.put(0, 4, 0, 'spruce_fence'); b.put(6, 4, 0, 'spruce_fence')
    # hanging goods under the awning: lanterns and chains with stuff
    b.put(1, 4, 1, 'lantern', hanging='true'); b.put(5, 4, 1, 'lantern', hanging='true')
    b.put(3, 4, 1, 'chain', axis='y'); b.put(2, 4, 3, 'chain', axis='y'); b.put(4, 4, 3, 'chain', axis='y')
    b.put(3, 7, 3, 'white_banner', rotation='0') if False else None
    b.put(6, 1, 0, 'barrel', facing='up'); b.put(0, 1, 0, 'decorated_pot'); b.put(6, 2, 0, 'flower_pot')
    b.put(3, 0, 0, 'jigsaw', orientation='north_up')
    b.mark(3, 3, 'viejo')
    return no_job_sites(b)

if __name__ == '__main__':
    import sys, os
    os.makedirs('out', exist_ok=True)
    for fn in (farm, bakery, quarry, forge, kiosk):
        b = fn(); iso(b, f'out/{b.name}_perspectiva.png'); plans(b, f'out/{b.name}_capas.png')
        print(b.name, len([1 for v in b.blocks.values() if v[0] != 'air']))
