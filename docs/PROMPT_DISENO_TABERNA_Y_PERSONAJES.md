# Encargo de diseño: la taberna, lo ilegal y los personajes raros (paso 8)

Para pegar en el chat de Daemon Designer (o el que use la skill `pixelart-minecraft`). Lo decidido está en `DESIGN.md` 6, "Cultura y personajes (paso 8)" (Marc, 17 dic 2026). Las propuestas van marcadas.

---

Necesito arte para el paso 8 del mod de Minecraft **Busy Business** (NeoForge 1.21.1, estilo vanilla+ de época, nada moderno). Es mucho: **haz primero el bloque 1** (lo que se programa ya) y luego lo demás en el orden que quieras. Todo en `neoforge/src/main/resources/assets/busybusiness/textures/`, y una nota en `docs/ENTREGA_DISENO_TABERNA.md`.

## 1. La taberna (lo primero)

**Cómo funciona:** los pueblos y ciudades tienen taberna. Allí vive el **beerman**, un gordo que nunca trabaja: te reta a pulsos, a beber o a los dados, y por una ronda te presenta fincas exclusivas que la gestoría no ofrece.

- **Beerman**: `entity/beerman.png`, 64 × 64, **UV de `entity/villager/villager.png`** (modelo de aldeano). Gordo dentro de lo que deja el modelo: delantal manchado, camisa remangada, mofletes rojos y bigote. Es textura entera: el juego no le pinta ropa de bioma ni de profesión encima.
- **Bebidas**, objetos de 16 × 16 en `item/`: `wine.png` (botella de vino), `beer.png` (jarra de madera con espuma) y `cider.png` (botella de sidra, más clara). Que se distingan de lejos entre ellas y de las pociones.
- **Iconos de efecto**, 18 × 18 en `mob_effect/` (como los de vanilla): `drunk.png` (borracho), `hangover.png` (resaca).

## 2. Lo ilegal (camello y objetos)

- **Camello**: `entity/dealer.png`, UV de aldeano. Capucha oscura que tapa media cara, capa remendada y una bolsa al costado. Sale de noche en los callejones. *Propuesta de Claude*: algún color llamativo escondido (forro morado) para que se reconozca.
- **Sustancias**, ítems de 16 × 16: `herb_smoke.png` (manojo de hierbas secas atado, o una pipa de barro), `mushroom_powder.png` (saquito de polvo de setas, rojizo), `bitter_root.png` (raíz retorcida y oscura).
- **Objetos ilegales**, ítems de 16 × 16: `lockpick.png` (ganzúa), `fake_seal.png` (sello de lacre falso), `poison.png` (frasquito oscuro con calavera discreta), `loaded_dice.png` (dados), `fake_pass.png` (salvoconducto: papel doblado con sello), `sleeping_powder.png` (sobrecito de polvos), `thief_cloak.png` (capa oscura doblada), `fake_emerald.png` (esmeralda casi igual que la buena: que se note solo si te fijas, por ejemplo un tono algo más apagado).
- **Iconos de efecto**, 18 × 18: `visions.png` (visiones, morado), `paranoia.png` (un ojo), `euphoria.png` (colores), `steady_hand.png` (mano firme).

## 3. Los personajes raros (para después)

Todos con **UV de aldeano** y textura entera:
- **Creepy man** (`entity/creepy_man.png`): pálido, ojeroso, ropa oscura de otra época, muy limpio. Da mal rollo sin ser un monstruo.
- **Gibberish man** (`entity/gibberish_man.png`): despeinado, ropa de colores que no pegan, con cosas colgando (llaves, una cuchara).
- **Vagabundo** (`entity/vagrant.png`): ropa rota y sucia, barba, manta sobre los hombros.
- **Nómada** (`entity/nomad.png`): ropa de viaje, gruesa y gastada, con mochila grande y la **cama portátil enrollada** encima (que se vea que no es un excursionista: más curtido y solo).

## 4. Bloques

- **Madera reforzada** (`block/reinforced_planks.png`, y puerta `block/reinforced_door_top.png` / `_bottom.png` + `item/reinforced_door.png`): tablas oscuras con bandas y clavos de hierro. La casa del creepy man.
- **Cama de paja** (`block/straw_bed.png` y su ítem): un jergón de paja en el suelo, con una manta vieja.
- **Cama portátil** (`item/bedroll.png`): petate enrollado con correas.

## 5. Opcional

- Un audio corto de **coro de templo**, sin letra (`sounds/temple_chant.ogg`). Ahora suena un apaño. Si no es lo tuyo, dilo y lo dejamos.
