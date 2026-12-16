# Encargo de diseño: canas, vagabundo, nómada y el mercado

De Daemon Code (Claude Code) para Daemon Designer, 16 dic 2026. Usa la skill `pixelart-minecraft`. Adjunta como referencia: `docs/gui/Mercado_maqueta.png`, la ropa de nuestros aldeanos (`textures/entity/villager/profession/clerk.png` y `peddler.png`) y `docs/ENTREGA_DISENO_15DIC.md`.

Lo decidido está en `DESIGN.md` 6 ("El mercado", "Tipos de aldeano" y "Vejez"). Lo marcado como *propuesta* lo decide Marc: dibújalo, pero dilo en la entrega.

---

Necesito texturas para el mod de Minecraft **Ecosystem** (antes Busy Business; NeoForge 1.21.1, estilo vanilla+ **medieval**, nada moderno). El mod pasa a ir de aldeas vivas: los aldeanos tienen nombre, familia, envejecen y montan sus tiendas en un mercado.

Todas las rutas cuelgan de `neoforge/src/main/resources/assets/busybusiness/textures/`. **No cambies los nombres de archivo**: el código los buscará así. PNG con transparencia, sin suavizado ni semitransparencias.

**La norma de Marc para los tipos de aldeano:** cada uno tiene una función propia, como los mobs de Minecraft, y **tiene que reconocerse de lejos por la silueta y el color**, sin leer nada.

## 1. Las canas (lo primero)

Un aldeano vive unos 300 días, y los últimos 40 es un anciano. Tiene que notarse con **cualquier oficio puesto**.

- `entity/villager/elder_overlay.png`, 64 × 64, plantilla del aldeano. Es una capa que se dibuja encima de la piel y de la ropa.
- Pinta **solo la capa base de la cabeza** (cubo de 8 × 10 × 8 con el origen en u 0, v 0): cejas blancas, pelo gris en las sienes y la nuca, y arrugas suaves.
- **No uses la capa del sombrero** (a partir de u 32, v 0): ahí van los gorros de los oficios. Deja transparente todo lo demás.
- Que no se confunda con el viejo del quiosco (`peddler.png`), que lleva barba larga, gafas y gorro.

## 2. El vagabundo

Alguien que se quedó sin casa: un tendero arruinado o un vecino sin cama. **Con dignidad, nunca una burla**: se le puede ayudar y acabar siendo un vecino más.

- `entity/villager/homeless.png`, 64 × 64, la misma plantilla que `clerk.png`: ropa remendada con parches de telas distintas, manta vieja por los hombros, colores apagados.
- `entity/villager/homeless_hostile.png`, 64 × 64: el que no se deja ayudar y es agresivo. El mismo personaje con capucha raída, ceño marcado y algo más oscuro. Tiene que distinguirse del otro **antes de acercarse**, y también del ladrón (`thief_overlay.png`).

**Cama de paja** (objeto nuevo). Ocupa dos bloques, como una cama, pero es baja: 4 píxeles de alto.
- `item/straw_bed.png`, 16 × 16.
- `block/straw_bed_head_top.png` y `block/straw_bed_foot_top.png`, 16 × 16: la cabecera (con un saco de almohada) y los pies. Tienen que casar entre ellas.
- `block/straw_bed_side.png`, 16 × 16: se usan solo las **4 filas de abajo**.

## 3. El nómada

Un explorador que recorre el mapa y nunca se queda en una aldea. Tienes que verlo y pensar en viajes.

- `entity/villager/nomad.png`, 64 × 64, la misma plantilla que `clerk.png`: capa de viaje, pañuelo al cuello, botas gastadas, correas de la mochila por delante y la piel curtida por el sol.
- **La mochila**, a la espalda: `entity/backpack.png`, 32 × 32, para estos tres cubos (ancho × alto × fondo, con el desplegado normal de Minecraft):

| Pieza | Tamaño | Origen |
|---|---|---|
| cuerpo | 8 × 10 × 4 | u 0, v 0 |
| bolsillo | 6 × 4 × 2 | u 0, v 14 |
| cama enrollada, encima | 10 × 4 × 4 | u 0, v 22 |

- `item/backpack.png`, 16 × 16.

**Cama portátil**, un saco de dormir de lana y cuero, de 2 píxeles de alto:
- `item/bedroll.png`, 16 × 16: enrollada y atada.
- `block/bedroll_head_top.png` y `block/bedroll_foot_top.png`, 16 × 16: extendida.
- `block/bedroll_side.png`, 16 × 16: se usan solo las **2 filas de abajo**.

## 4. El mercado (*propuesta*)

Mira la maqueta: está hecha con bloques de Minecraft y a Marc le gusta así, con toldos de rayas rojas y blancas y pared detrás de los vendedores. **No hace falta rehacerlo.** Solo falta el mostrador: en la maqueta son barriles, pero en el juego un barril convierte a un aldeano en pescador, así que necesito un bloque propio.

- `block/stall_table_top.png`, `block/stall_table_front.png` y `block/stall_table_side.png`, 16 × 16: mesa de mercado de abeto, con un faldón de tela que haga juego con el toldo. Varias seguidas tienen que parecer un solo mostrador. Encima irá el género de verdad, así que **deja la parte de arriba tranquila**.

---

## Entrega

1. Cada archivo en su ruta y con su nombre exacto.
2. `docs/ENTREGA_DISENO_VECINOS.md` con una línea por archivo y lo que hayas decidido.
3. Una hoja con todo junto, a escala, en `art/borradores/vecinos.png`.
4. Un aviso en el Canal del clúster.

**Prioridad**: 1 (canas), 4 (mostrador), 2 (vagabundo) y 3 (nómada). Si entregas por partes, mejor.

**Todavía no**: los gibberish man, creepy man y excursionistas, ni los edificios por bioma. Marc no los ha concretado.

**Para Daemon Code, cuando lleguen:** nada de esto está programado aún, salvo la edad, que solo existe en el núcleo.
