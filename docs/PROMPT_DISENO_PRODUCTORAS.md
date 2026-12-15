# Encargo de diseño: las productoras

Para pegar en el chat de Claude Designer (o el que use la skill `pixelart-minecraft`). Adjunta como referencia: `docs/gui/Gestoria_GUI_v2.png` (estilo de la gestoría), `docs/GUI_OFICINAS.md` (lenguaje de las oficinas), la ropa de nuestros aldeanos (`textures/entity/villager/profession/clerk.png`, `banker.png`, `mayor.png`) y una mesa (`textures/block/agency_desk_top.png`, `_side.png`, `_bottom.png`).

Lo decidido está en `DESIGN.md` 5, "Las productoras" (Marc, 15 dic 2026).

---

Necesito el diseño de las **productoras** del mod de Minecraft **Busy Business** (NeoForge 1.21.1, mod de empresa en las aldeas, estilo vanilla+ de época; nada moderno ni industrial de fábrica: talleres grandes de pueblo).

**Qué son:** edificios de las aldeas grandes donde varios aldeanos trabajan juntos y producen mucho. El jugador, que tiene una tienda en la aldea, puede contratarlas como proveedor en la gestoría: es caro, pero dan más cantidad, contratos mejores y más estabilidad que un productor suelto (un granjero, un herrero). Más adelante el jugador podrá comprar una. Cada mañana mandan su entrega en un carro con dos mulas.

Hay **cuatro tipos**:

| Tipo | Produce | Idea |
|---|---|---|
| Granja interior | trigo, zanahorias, patatas | un granero grande con bancales dentro, agua, luz de farolillos |
| Horno industrial | pan | una tahona grande con dos o tres hornos, sacos de harina, mesa de amasar |
| Cantera | piedra | un patio con un foso de extracción poco hondo, grúa de madera y taller de cantero |
| Herrería grande | herramientas | un taller con varias forjas, yunques y un almacén de hierro y carbón |

## 1. Los cuatro edificios

Uno por tipo, **una sola versión para todos los tipos de aldea** (como la casa de las oficinas).

- **Tamaño**: como máximo **13 de ancho × 13 de fondo × 12 de alto**. Si cabe en 11 × 11, mejor: salen en más aldeas. (La casa de las oficinas es de 9 × 9; con 11 × 11 no cabía en 6 aldeas de cada 100.)
- **Entrada**: centrada en la fachada, a nivel de calle, mirando a la calle.
- **Dentro tiene que haber**: el **bloque de trabajo** del tipo (ver punto 2), en 2 o 3 sitios; sitio para que estén de pie **3 o 4 trabajadores**; un rincón de **almacén** a la vista (sacos, barriles, cajas); y, fuera, junto a la puerta o en un lateral, un **sitio de carga** donde espera el carro.
- **Un sitio para el letrero** con el logo y el nombre de la empresa (un estandarte o un cartel sobre la puerta).
- Solo bloques de Minecraft vanilla, más los bloques de trabajo nuevos.

**Formato de entrega:** un dibujo por capa (planta 0 = suelo, 1, 2...), con una cuadrícula y una leyenda de bloques vanilla (con su orientación si la tienen: escaleras, troncos, puertas). Además, una imagen de cómo se ve por fuera en perspectiva. Claude Code lo pasa a estructura con un script, como `tools/office_building.py`.

## 2. Los bloques de trabajo

Uno por tipo. Son bloques enteros con tres caras, como las mesas de las oficinas (`cube_bottom_top`: arriba, lados y abajo), 16 × 16 cada cara.

| Archivos | Qué es (propuesta) |
|---|---|
| `textures/block/farm_station_top.png`, `_side.png`, `_bottom.png` | mesa de semillas: cajones con semillas y una regadera |
| `textures/block/bakery_station_top.png`, `_side.png`, `_bottom.png` | artesa de amasar de madera con harina por encima |
| `textures/block/quarry_station_top.png`, `_side.png`, `_bottom.png` | banco de cantero con cincel, mazo y un bloque a medio tallar |
| `textures/block/forge_station_top.png`, `_side.png`, `_bottom.png` | mesa de herrero con tenazas, moldes y una barra al rojo |

Que no se confundan con los bloques de trabajo de vanilla (compostador, ahumador, cortapiedras, mesa de herrería).

## 3. La ropa de los trabajadores

Son aldeanos sin oficio que pasan a trabajar en la productora: cuatro oficios nuevos, uno por tipo. Ropa de oficio de aldeano, 64 × 64, misma plantilla que `clerk.png` (una capa que va encima del aldeano):

- `textures/entity/villager/profession/farm_hand.png`: peón de granja (sombrero de paja, peto, guantes).
- `textures/entity/villager/profession/baker.png`: panadero (gorro y delantal blancos con harina, mangas remangadas).
- `textures/entity/villager/profession/quarryman.png`: cantero (gorra, chaleco de cuero, polvo de piedra).
- `textures/entity/villager/profession/foundry_hand.png`: herrero de taller (delantal de cuero grueso, manguitos, hollín).

Y la misma versión zombi de cada uno en `textures/entity/zombie_villager/profession/` (como ya tenemos para el gestor).

Que se distingan del granjero, el panadero... de vanilla: estos son **asalariados de una empresa**, así que propón un detalle común a los cuatro (por ejemplo un brazalete o un parche con el color de la empresa).

## 4. Los logos

Para la lista de contactos de la gestoría y el letrero del edificio. Un logo por tipo, **32 × 32**, en `textures/gui/sprites/office/logo_farm.png`, `logo_bakery.png`, `logo_quarry.png`, `logo_forge.png`. Estilo de sello o escudo gremial de época, que se lea en pequeño. Y para cada uno, la **receta de estandarte vanilla** (color de fondo y dibujos) que lo imite, para el letrero del edificio.

## 5. La lista de contactos de la gestoría

Una pantalla nueva en la gestoría: los proveedores de la aldea como una **libreta de contactos**.
- Los **productores sueltos** salen con **su cara** (la cabeza del aldeano en 3D, la dibuja el código), su oficio, lo que vende y cuánto le queda libre.
- Las **productoras** salen con **su logo y el nombre de la empresa**, lo que producen, el volumen, el precio por unidad según la cantidad (con descuento por volumen) y la **compra mínima semanal**.
- Al pulsar uno se abre su ficha, con el botón dorado de "Contratar".

**Entrega:** una maqueta `docs/gui/Contactos_GUI.png` a escala de GUI 3, con la misma presentación que las maquetas que ya hay en `docs/gui/`, y la lista de sprites nuevos que haga falta (con tamaños y, si se estiran, sus bordes de nine-slice). Reutiliza todo lo que puedas de `textures/gui/sprites/office/` (panel de la gestoría, papel, botones, marcapáginas).

## 6. Nombres (opcional)

Para cada tipo, unos **10 nombres de empresa** de época en castellano, catalán e inglés (por ejemplo "Tahona del Molino Viejo" / "Fleca del Molí Vell" / "Old Mill Bakehouse"), para que cada productora tenga el suyo.

---

Entrega cada archivo con su nombre exacto y una línea por archivo con lo que has decidido. Si algo no cabe en los tamaños, dilo en lugar de cambiarlos.

---

**Para Claude Code, cuando lleguen:** script de estructuras como `tools/office_building.py` (uno por tipo, o uno con los cuatro), modelos y estados de los cuatro bloques de trabajo, cuatro oficios nuevos con su punto de interés, los sprites de logos y la pantalla de contactos siguiendo la maqueta. Nada de esto está programado todavía.
