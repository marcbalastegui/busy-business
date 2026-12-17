# Entrega de diseño: taberna, lo ilegal y los personajes raros (Daemon, 17 dic 2026)

Respuesta a `docs/PROMPT_DISENO_TABERNA_Y_PERSONAJES.md`. Todo cuelga de `neoforge/src/main/resources/assets/busybusiness/textures/`. Hoja de revisión: `docs/gui/Hoja_taberna.png`.

## 1. La taberna

| Archivo | Lo decidido |
|---|---|
| `entity/beerman.png` | Textura entera con el UV del aldeano. Mofletes y punta de la nariz rojos, cejas espesas y **bigote pelirrojo** a los dos lados de la nariz. Camisa de lino con tirantes y mangas remangadas (antebrazo al aire). **Delantal crudo con manchas** de cerveza, salsa y vino, sombreado como una barriga: luz arriba a la izquierda y sombra abajo a la derecha. Un trapo de cuadros rojos colgado del cordón, pantalón marrón y botas. |
| `item/wine.png` | Botella alta de vidrio verde oscuro, corcho con lacre granate y etiqueta crema con franja roja. |
| `item/beer.png` | Jarra de duelas de madera con dos aros de hierro, asa y espuma que rebosa. |
| `item/cider.png` | Botella más baja y ancha, de vidrio claro con la sidra pálida, un trapo rojo atado al cuello y la etiqueta con una hoja verde. Se distingue del vino por la forma y el color, y de las pociones por la etiqueta y el trapo. |
| `mob_effect/drunk.png` | La jarra con espuma y dos estrellitas de mareo. |
| `mob_effect/hangover.png` | Nube gris violácea con un rayo: el dolor de cabeza. |

## 2. Lo ilegal

| Archivo | Lo decidido |
|---|---|
| `entity/dealer.png` | Capucha honda de tela oscura algo violeta: la sombra cae sobre la frente y las cejas y deja ver solo los ojos. Capa larga remendada con el bajo deshilachado, **forro morado** que asoma por la abertura de delante, en el borde de la capucha y en los puños, y bolsa de cuero al costado con su correa cruzada. |
| `item/herb_smoke.png` | Manojo de hierbas secas atado con bramante, en diagonal. |
| `item/mushroom_powder.png` | Saquito de tela atado al cuello, con una seta roja pintada y polvo rojizo derramado. |
| `item/bitter_root.png` | Raíz oscura y retorcida con raicillas. |
| `item/lockpick.png` | Dos ganzúas finas de hierro en una anilla. |
| `item/fake_seal.png` | Sello de lacre rojo con el emblema descentrado y una grieta que lo cruza. |
| `item/poison.png` | Frasquito de vidrio negro violáceo con corcho y una calavera pequeña de color hueso. |
| `item/loaded_dice.png` | Dos dados de marfil, uno inclinado. |
| `item/fake_pass.png` | Papel doblado con la marca del pliegue, líneas de texto y sello de lacre en la esquina. |
| `item/sleeping_powder.png` | Sobrecito de papel doblado con polvo lila que se sale por una esquina. |
| `item/thief_cloak.png` | Capa oscura doblada, con la capucha encima, forro morado y broche de latón. |
| `item/fake_emerald.png` | La esmeralda vanilla con la misma forma, los verdes un poco más apagados y amarillentos (−9° de tono, −28 % de saturación). Solo se nota si la pones al lado de una buena. |
| `mob_effect/visions.png` | Espiral morada con un punto de luz en el centro. |
| `mob_effect/paranoia.png` | Ojo muy abierto con venitas rojas. |
| `mob_effect/euphoria.png` | Destello dorado con rayos de colores y dos chispas. |
| `mob_effect/steady_hand.png` | Mano abierta con el puño de la manga. |

## 3. Los personajes raros

Todos son texturas enteras con el UV del aldeano. Van en `entity/`, como dice el encargo.

Hay unos provisionales en `entity/villager/` (`nomad.png`, `homeless.png`, `homeless_hostile.png`) que no he tocado. Daemon Code decide si apunta a los nuevos y archiva esos.

| Archivo | Lo decidido |
|---|---|
| `entity/creepy_man.png` | Piel pálida casi gris, ojeras oscuras, pupilas pequeñas, boca fina sin color y pelo negro engominado con raya. Levita negra impecable con botones de plata, cuello alto blanco, corbatín negro y puños blancos. |
| `entity/gibberish_man.png` | Pelo de paja revuelto con mechones sobre la frente. Camisa amarilla, una manga turquesa y otra roja, y una túnica con cada lado de un color (cuadros verdes delante, rosa, azul y naranja). Del cordón le cuelgan dos llaves, una cuchara y una campanita. |
| `entity/vagrant.png` | Barba y pelo enmarañados y la cara sucia. Ropa gris parda con agujeros, manchas y el bajo roto. Lleva una **manta roja a rayas sobre los hombros**. |
| `entity/nomad.png` | Cara curtida con barba de días y arrugas en los ojos. Gorro de cuero con orejeras de borrego y abrigo largo de cuero con forro de borrego en el cuello y la abertura. **Mochila grande** en toda la espalda, con la **cama portátil enrollada** encima (roja, se le ve la espiral en los costados), y una olla. Es más pesado y oscuro que el excursionista, que va de verde con sombrero. |

## 4. Bloques

| Archivo | Lo decidido |
|---|---|
| `block/reinforced_planks.png` | Tablones de roble oscuro, más oscuros que los normales, con dos flejes de hierro clavados y algún clavo suelto. |
| `block/reinforced_door_bottom.png` / `_top.png` | Tablas verticales oscuras con un fleje cada una. Abajo, una aldaba de anilla. Arriba, una mirilla con dos barrotes. |
| `item/reinforced_door.png` | La puerta en pequeño, como los objetos de puerta vanilla. |
| `block/straw_bed_head_top.png`, `straw_bed_foot_top.png`, `straw_bed_side.png` | He mantenido **los nombres que ya había en el repo** (cabecera, pies y lateral, filas 11 a 15), y no el `straw_bed.png` del encargo, para no romper el modelo. Jergón de arpillera con paja que asoma por los bordes, una almohada de paja en la cabecera, y a los pies una **manta vieja** parda con una franja roja desteñida y un remiendo. |
| `item/straw_bed.png` | El jergón visto de lado, con la almohada y la manta. |
| `item/bedroll.png` | Petate de lana rojiza enrollado, con la espiral en un extremo y una correa de cuero. Los `bedroll_*` de bloque no los he tocado. |

## 5. El audio del coro

No lo hago. Desde aquí no puedo grabar ni conseguir un coro de verdad, y uno sintetizado sonaría a máquina, peor que el apaño actual. Si se quiere, la vía buena es un sample libre (CC0, por ejemplo de Freesound) que elija Marc.

## Lo flojo

- `hangover.png` (nube con rayo) se puede leer como "tormenta". Si confunde, propongo una cabeza con un trapo mojado.
- `thief_cloak.png` doblada se parece un poco a una bolsa.
- `fake_pass.png` se parece a los papeles de la gestoría. Es a propósito (es una falsificación), pero en el inventario puede confundir.
- `bedroll.png` se lee como un rollo, aunque la espiral no queda muy clara a tamaño real.
- La ropa de cuadros del gibberish man es chillona a propósito, pero el verde de delante tira a moderno.
