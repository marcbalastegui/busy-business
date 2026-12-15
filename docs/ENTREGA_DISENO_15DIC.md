# Entrega de diseño del 15 dic 2026 (Daemon)

Respuesta a `PROMPT_DISENO_PRODUCTORAS.md`, `PROMPT_DISENO_QUIOSCO.md`, `PROMPT_DISENO_TRAMPOSOS.md` y al carretero de `PROMPT_TEXTURAS_GUIA.md`. Todas las rutas de texturas cuelgan de `neoforge/src/main/resources/assets/busybusiness/textures/`. Hoja de revisión con todo junto: `docs/gui/Hoja_diseno_15dic.png`.

## Aviso para todos los edificios

**Barriles y calderos son puntos de trabajo vanilla** (pescador y peletero): un aldeano sin oficio se los quedaría. En los cinco edificios no hay ninguno: el almacén va en cofres, jarrones decorados, balas de paja y sacos (lana). Tampoco hay compostador, ahumador, alto horno, cortapiedras ni mesa de herrería. El horno normal y el yunque no son puntos de trabajo, así que sí están.

## 1. Productoras

### Edificios (`docs/edificios/`)

Cada uno tiene `<nombre>_capas.png` (una planta por capa, con cuadrícula, letra por bloque, orientación y leyenda) y `<nombre>_perspectiva.png` (vista esquemática desde la calle y el lado derecho). La fuente es `docs/edificios/fuente/producers.py`, con el mismo sistema de coordenadas y la misma función `put(x, y, z, bloque, **propiedades)` que `tools/office_building.py`: se puede copiar casi tal cual al script de estructuras. Las propiedades que no se indican (`waterlogged` y similares) van con el valor por defecto.

Las cuatro comparten la misma planta: **13 de ancho × 11 de fondo**.
- El cuerpo ocupa 11 × 9, entre x 0..10 y z 1..9.
- A la derecha (x 11..12) hay una **zona de carga** de 2 de ancho, con suelo de tierra y grava, tejadillo de losas sobre postes, poste de amarre en la esquina de la calle (12, 1, 1) y una puerta lateral desde el edificio.
- El carro espera en (11, 5).
- Entrada centrada en x = 5, con el jigsaw en (5, 0, 0) como la oficina.
- El estandarte de la empresa va sobre la puerta, en (5, 4, 0), mirando a la calle.
- Los círculos rojos de la capa y = 1 marcan dónde se ponen los trabajadores.

No cabían en 11 × 11 con el carro dentro: sin la zona de carga serían 11 × 11. Si preferís que el carro espere en la calle, se quitan las columnas x 11..12 y quedan en 11 × 11.

| Archivo | Lo decidido |
|---|---|
| `granja_interior_*` | Granero de abeto con tejado a dos aguas de cara a la calle y portón del pajar con polea en el hastial. Dentro: dos bancales de tierra de cultivo (trigo a la izquierda; zanahorias y patatas a la derecha) con un bloque de agua tapado por una trampilla en el centro de cada uno, y un pasillo central de tablones. Al fondo, 3 `farm_station`, balas de paja y cofres. Farolillos colgados de la viga. 12 de alto. |
| `horno_industrial_*` | Tahona encalada (calcita sobre zócalo de piedra, entramado de roble oscuro). Pared del fondo de ladrillo con **tres hornos** encendidos y una chimenea. 2 `bakery_station` en el centro, baldas de enfriar a los lados y sacos de harina (lana blanca) en las esquinas. 12 de alto. |
| `cantera_*` | Patio de muro de piedra con un **foso de 1 de hondo** (x 2..7, z 2..4) y una escalera para bajar. Grúa de madera con cadena y un bloque colgando. Cobertizo de cantero al fondo con 3 `quarry_station` y pilas de piedra. **Usa una capa bajo el suelo (y = -1)** para el fondo del foso: hay que bajar la pieza 1 bloque o poner el jigsaw en y = 1. Si da problemas, el foso se puede rellenar y queda como una losa rehundida. |
| `herreria_grande_*` | Taller de ladrillo de piedra y roble oscuro con **dos forjas**: hogar de ladrillo con horno encendido, chimenea y un yunque delante de cada una. 3 `forge_station` y una pila de templar (agua en el suelo, (5, 0, 7)). Carbón, cofres y un estante de barras de hierro junto a la puerta. 11 de alto. |

### Bloques de trabajo (`block/*_station_*.png`)

Todos con `cube_bottom_top`, como las mesas de las oficinas.

| Archivo | Lo decidido |
|---|---|
| `farm_station_top/side/bottom` | Mesa de roble con cuatro cajones de semillas (verde, zanahoria, patata y trigo) y una regadera de cobre. En el lateral, cajones de abeto con etiqueta de color. Se distingue del compostador (que es un cubo con tierra). |
| `bakery_station_top/side/bottom` | Artesa de roble hundida con la masa dentro, harina espolvoreada y un rodillo. En el lateral, un saco de harina entre las patas. |
| `quarry_station_top/side/bottom` | Banco de abeto con un bloque de piedra a medio tallar (un escalón hecho), cincel y mazo. Debajo, un bloque en bruto. No se parece al cortapiedras (que tiene sierra). |
| `forge_station_top/side/bottom` | Mesa de roble oscuro con chapa de hierro remachada, dos moldes, tenazas y una barra al rojo. En el lateral, una carbonera con brasas y flejes de hierro. Se distingue de la mesa de herrería por la barra al rojo y las brasas. |

### Ropa de los trabajadores (`entity/villager/profession/` y la misma en `entity/zombie_villager/profession/`)

**Detalle común de asalariado:** un **brazalete del color de la empresa** en los dos brazos (verde, ocre, azul y rojo, los mismos que el logo) y una **chapa de latón** en el pecho. El brazalete es fijo por tipo: si se quiere por empresa, habría que teñirlo en el código.

| Archivo | Lo decidido |
|---|---|
| `farm_hand.png` | Camisa de lino, peto de lona marrón con tirantes y hebillas, guantes de cuero y sombrero de paja de ala ancha (usa el ala `hat_rim`, como el granjero vanilla). |
| `baker.png` | Gorro bajo y delantal blancos con harina, camisa clara y mangas remangadas (antebrazo al aire). Para no confundirlo con el carnicero vanilla (también de delantal blanco) lleva gorro en vez de cinta roja, y el delantal enharinado en vez de manchado. |
| `quarryman.png` | Gorra de lana gris, chaleco de cuero sobre camisa gris, pantalón oscuro y polvo de piedra claro por encima. |
| `foundry_hand.png` | Blusón oscuro, delantal de cuero grueso con quemaduras, manguitos de cuero y hollín. |

### Logos (`gui/sprites/office/logo_*.png`, 32 × 32)

Escudo gremial con ribete de latón, campo del color de la empresa en dos zonas (luz arriba a la izquierda) y un símbolo claro. Se lee a 16 × 16 (en la lista se pinta a la mitad).

| Archivo | Lo decidido | Estandarte vanilla (base, y dibujos en orden) |
|---|---|---|
| `logo_farm.png` | Campo verde, gavilla de trigo atada con cinta roja. | Base `green`; `brown stripe_bottom`, `yellow flower`, `yellow border` |
| `logo_bakery.png` | Campo marrón tostado, **lazo de pan** (pretzel, el símbolo gremial de los panaderos). | Base `brown`; `yellow circle`, `brown cross`, `yellow border` |
| `logo_quarry.png` | Campo azul, pico y mazo cruzados sobre un sillar. | Base `blue`; `light_gray bricks`, `blue half_horizontal`, `yellow border` |
| `logo_forge.png` | Campo rojo, yunque con chispas. | Base `red`; `black stripe_middle`, `black stripe_center`, `black stripe_bottom`, `orange triangle_top`, `yellow border` |

`flower` y `bricks` necesitan su patrón de estandarte en el telar. Con el código, se ponen directamente en el bloque. El `border` amarillo es el ribete de latón común a los cuatro.

### Lista de contactos de la gestoría (`docs/gui/Contactos_GUI.png`)

- Marcapáginas de la gestoría arriba, con "Proveedores" elegido.
- Dentro, una libreta de contactos de cuero marrón: lista a la izquierda y ficha a la derecha.
- En el borde derecho, pestañas para filtrar: todo, empresas, comida, piedra, herramientas.
- **Productores sueltos**: cabeza 3D (la pinta el código), oficio, lo que vende y una barra de cuánto le queda libre, con el número.
- **Productoras**: logo a la mitad con una chapa de latón (para que se vea de un vistazo que es empresa), nombre en dos líneas y lo que produce. El volumen, los precios por tramo y el mínimo semanal van en la ficha: en la fila no caben con nombres tan largos.
- **Ficha**: logo a 32, nombre y tipo, producto con volumen semanal, tabla "Precio por unidad" por tramos (64+, 192+, 448+; el tramo que te toca, resaltado), "Mínimo" semanal en rojo y botón dorado "Contratar".

Sprites nuevos en `gui/sprites/office/`:

| Archivo | Tamaño | Nine-slice |
|---|---|---|
| `contact_tab.png` | 14 × 16 | no |
| `contact_tab_selected.png` | 17 × 16 (asoma 3 px más) | no |
| `capacity_bar.png` | 8 × 5 | sí, bordes 2 |
| `capacity_bar_fill.png` | 4 × 3 | sí, bordes 1 a izquierda y derecha (el relleno se repite a lo ancho) |
| `company_badge.png` | 9 × 9 | no |

Se reutilizan `desk_panel`, los marcapáginas, la hoja de la libreta (`page.png`), los botones de madera y el botón dorado.

### Nombres de empresa (castellano / català / English)

**Granja interior**
1. Granja del Molino Alto / Granja del Molí Alt / Upper Mill Farm
2. Graneros del Valle / Graners de la Vall / Valley Granaries
3. Huerta de los Tres Pozos / Horta dels Tres Pous / Three Wells Garden
4. Granja Espiga de Oro / Granja Espiga d'Or / Golden Ear Farm
5. Cosechas del Arroyo / Collites del Rierol / Brookside Harvests
6. El Granero Grande / El Graner Gran / The Great Barn
7. Labranzas del Sol / Conreus del Sol / Sunfield Tillage
8. Granja de la Encina / Granja de l'Alzina / Holm Oak Farm
9. Sembrados del Llano / Sembrats del Pla / Plainsown Fields
10. La Era Vieja / L'Era Vella / Old Threshing Floor

**Horno industrial**
1. Tahona del Molino Viejo / Fleca del Molí Vell / Old Mill Bakehouse
2. Horno de la Plaza / Forn de la Plaça / Square Oven
3. Panadería La Hogaza / Fleca La Fogassa / The Round Loaf Bakery
4. Hornos del Trigal / Forns del Blat / Wheatfield Ovens
5. Tahona La Masa Madre / Fleca La Massa Mare / Sourdough Bakehouse
6. Pan del Camino / Pa del Camí / Wayside Bread
7. Horno de Leña / Forn de Llenya / Woodfire Ovens
8. La Espiga Caliente / L'Espiga Calenta / The Warm Ear
9. Tahona del Puente / Fleca del Pont / Bridge Bakehouse
10. Pan de Cada Día / Pa de Cada Dia / Daily Bread Bakery

**Cantera**
1. Cantera de la Peña Gris / Pedrera de la Penya Grisa / Greycrag Quarry
2. Piedras del Cerro / Pedres del Turó / Hilltop Stoneworks
3. Canteros del Barranco / Picapedrers del Barranc / Ravine Stonecutters
4. Cantera Roca Firme / Pedrera Roca Ferma / Solid Rock Quarry
5. Sillares del Norte / Carreus del Nord / Northern Ashlar
6. La Losa / La Llosa / The Flagstone
7. Cantera del Pozo Hondo / Pedrera del Pou Fondo / Deepwell Quarry
8. Piedra del Valle / Pedra de la Vall / Valley Stone
9. Cantera Tres Mazos / Pedrera Tres Masses / Three Mallets Quarry
10. El Cincel / El Cisell / The Chisel Works

**Herrería grande**
1. Herrería del Yunque Mayor / Ferreria de l'Enclusa Major / Great Anvil Smithy
2. Forjas del Río / Fargues del Riu / Riverside Forges
3. Hierros del Valle / Ferros de la Vall / Valley Ironworks
4. La Fragua Vieja / La Farga Vella / The Old Forge
5. Martillo Fino / Martell Fi / Fine Hammer Tools
6. Fragua de las Tres Chispas / Farga de les Tres Espurnes / Three Sparks Forge
7. Herrería del Carbón / Ferreria del Carbó / Coalyard Smithy
8. Forja del Puerto / Farga del Port / Mountain Pass Forge
9. Yunque y Tenaza / Enclusa i Tenalla / Anvil and Tongs
10. Hierro Templado / Ferro Temperat / Tempered Iron Works

## 2. Quiosco y lupas

| Archivo | Lo decidido |
|---|---|
| `docs/edificios/quiosco_*` | **7 × 6 × 7** (ancho × fondo × alto). Puesto de mercadillo de abeto, abierto por delante: toldo de lana a rayas rojas y blancas que sale sobre la calle, mostrador con la `kiosk_desk` en el centro y tableros de trampilla a los lados, y un hueco a la derecha para pasar detrás. Al fondo, estantes con cofres, librería y macetas. Farolillos y cadenas colgando bajo el toldo, y jarrones y cofres delante, a la calle. El aldeano se pone en (3, 3). |
| `block/kiosk_desk_top/side/bottom` | Mostrador de baratillo de abeto. Arriba: bandeja de fieltro con botones, una lente con aro de latón, una balanza pequeña y cajitas con cinta. En el lateral, faldón a rayas rojas y blancas (el mismo que el toldo) y cachivaches en la balda de abajo. No se parece a ningún punto de trabajo vanilla. |
| `entity/villager/profession/peddler.png` (y `zombie_villager/profession/peddler.png`) | Gafas redondas de latón, cejas pobladas, **barba y patillas grises** alrededor de la nariz (sin salirse de la cabeza), gorro de lana mostaza con borla, bufanda de punto granate con flecos, chaleco oliva con muchos bolsillos con botón de latón y levita marrón larga con más bolsillos. |
| `item/magnifier.png` | Aro de latón, cristal azulado con brillo arriba a la izquierda y mango de madera en diagonal. |
| `item/magnifier_exclusive.png` | La misma silueta, pero con aro de oro brillante, un **rubí** en la unión, mango de roble oscuro con anilla de oro y dos destellos fuera del aro. Se reconoce como la misma familia y se ve de lejos que es otra cosa. |
| `gui/sprites/magnifier/tag.png` | Recuadro flotante de papel, 14 × 15, **nine-slice con bordes 3 (izquierda), 3 (arriba), 3 (derecha) y 4 (abajo)**. Contorno marrón oscuro de 1 px (se lee sobre cielo, hierba o piedra), borde iluminado, tachuelas de latón en las esquinas y una sombra de 1 px debajo. |
| `gui/sprites/magnifier/tag_exclusive.png` | El mismo recuadro con el borde dorado, para los datos que solo da la exclusiva. |
| `gui/sprites/magnifier/tag_pointer.png` | Piquito de 7 × 5 que apunta a la cosa, centrado bajo el recuadro. |
| `gui/sprites/magnifier/link_dash.png` | Trozo de 8 × 3 de la línea verde entre almacén y mostrador: 5 px pintados y 3 vacíos, que se repite a lo largo de la línea. En los extremos, un cuadradito verde (está en la maqueta). |
| `gui/sprites/magnifier/icon_*.png` | 9 × 9, contorno marrón común: `purse`, `needs` (casa con tejado rojo), `opinion_regular` (cara verde contenta), `opinion_wary` (amarilla, boca recta), `opinion_boycott` (roja, enfadada), `fresh` (hoja), `soon` (reloj de arena), `today` (reloj rojo), `cart`, `sales` (monedas), `customers`, `presence` (banderín), `reach` (diana), `reputation` (estrella), `reliability` (escudo dorado con visto, solo la exclusiva). La opinión va por cara **y** por color, para que se distinga también en daltonismo. |
| `docs/gui/Lupa_mundo.png` | Fichas sobre un aldeano (oficio, bolsa, lo que le falta con los objetos y opinión), sobre el mostrador (vendidos, clientes, presencia, alcance y reputación de hoy) y sobre el almacén (montones frescos, pronto y hoy, y cuándo llega el carro), más la línea verde entre almacén y mostrador. |
| `docs/gui/Lupa_resumen_GUI.png` | Tablero de abeto con fieltro: a la izquierda el plano de la aldea (el mismo del ayuntamiento); a la derecha tesorería y bolsa media, la **lonja** (precio y flecha de tendencia por producto) y "Sobra / Falta" con objetos. Abajo, la ayuda: "clic en una casa: seguir a su aldeano". |
| `docs/gui/Lupa_seguir_GUI.png` | Hoja de diario rayada con margen rojo sobre una tablilla. Columnas hora, dónde y qué, cuánto (verde si cobra, rojo si paga), y la bolsa al empezar y al acabar el día. Debajo, el resumen de lo que importa al jugador: cuántas veces compró en tu tienda y cuántas se fue sin comprar. |

## 3. Tramposos

| Archivo | Lo decidido |
|---|---|
| `entity/villager/thief_overlay.png` | Capucha de carbón algo azulada (se distingue de noche sobre fondo negro), con el borde de encima de los ojos iluminado, un **pañuelo granate** que tapa boca y nariz (pinta también la nariz, que el modelo de oficio dibuja), una capa corta sobre los hombros y un broche de latón barato. |
| `entity/villager/thief_eyes.png` | Propuesta: solo los ojos, para pintarlos con una capa emisiva (como los ojos de la araña) **mientras roba**. De noche se ve la capucha negra con dos ojos claros: se nota que pasa algo sin necesidad de lupa. |
| `item/loot_sack.png` | Saco de arpillera atado con cuerda, con una esmeralda asomando. Sirve para el robo y para lo que se recupera. |
| `gui/sprites/magnifier/icon_thief.png` | Cabeza encapuchada con pañuelo, sobre el saco. |
| `gui/sprites/magnifier/icon_cheat.png` | Caja de proveedor con una flecha roja que sale (se queda parte). |
| `gui/sprites/magnifier/icon_debtor.png` | Monedas con un signo de exclamación rojo. |
| `gui/sprites/magnifier/icon_caught.png` | Sello de lacre rojo con una X. |
| `block/wanted_poster.png` | 16 × 16, para un bloque fino de pared como un cartel colgado: papel con marco de madera, la cara encapuchada del aldeano cazado, una esmeralda de recompensa y el sello rojo de "cazado". Sin texto, así sirve en los tres idiomas. He elegido 16 en vez de 32 para que tenga la misma escala de píxel que los bloques. |

### Propuestas de mecánica (propuesta, para que decida Marc)

1. **Propuesta: cuándo roba.** Solo de noche, solo si la tienda tiene género y no hay ningún empleado ni el jugador a menos de 8 bloques. Como mucho un robo cada 3 o 4 noches por aldea. Se lleva un montón (o una parte) del almacén, o el dinero de la caja del día.
2. **Propuesta: cómo se nota sin lupa.** Al robar se pone la capucha y los ojos brillan. Además: se abre la tapa del almacén y suena su sonido aunque no haya nadie, hay un par de partículas de humo junto al almacén, y el libro de caja apunta a la mañana "Faltan 12 de pan", sin decir quién. Con eso el jugador sabe que hay un ladrón, pero no cuál.
3. **Propuesta: cómo se caza.**
   - **Ladrón**: si llevas la exclusiva en la mano, ves la marca `thief` sobre él durante el día siguiente al robo. Le das clic derecho con la lupa y queda cazado.
   - **Proveedor tramposo**: con la exclusiva, cada entrega muestra "pedido / entregado" en la ficha del carro. Si falta más de un 10 % dos veces seguidas, sale la marca `cheat` sobre el productor y se le caza igual.
   - **Moroso**: depende de que exista el fiado. Si llega, la marca `debtor` sale sobre quien lleve más de una semana sin pagar.
4. **Propuesta: qué pasa al cazarlo.** Sale el sello `caught` sobre su cabeza y suena un golpe de sello.
   - **Ladrón**: suelta el `loot_sack` con lo robado.
   - **Tramposo**: se rompe el contrato sin indemnización y su ficha de contactos lleva el sello rojo un mes.
   - **Moroso**: deja de tener fiado.
5. **Propuesta: el castigo a la vista** (de más barato a más caro de programar):
   - una nota en el libro de caja ("Cazado: el granjero que se quedaba parte del trigo");
   - el aldeano cazado se queda un día con la cabeza gacha, el mismo gesto que cuando un aldeano dice que no, y anda más despacio;
   - aparece un cartel `wanted_poster` en el tablón de la campana de la aldea durante 7 días, y al quitarse vuelve a ser un aldeano normal;
   - más adelante, sale en el periódico de la aldea.

   Que el alcalde lo eche de la aldea me parece demasiado duro, porque se pierde un aldeano para siempre. Como mucho, lo dejaría para el que reincida tres veces.

## 4. El carretero

| Archivo | Lo decidido |
|---|---|
| `entity/carter.png` | Textura completa con la plantilla del comerciante ambulante: piel y cara de aldeano, sombrero de paja de ala ancha con cinta de cuero, camisa de lino con las mangas remangadas, chaleco de cuero con bolsillo y botones de asta, pañuelo verde apagado al cuello, delantal corto de cuero, pantalón de tela basta, botas oscuras y una cuerda enrollada al costado. Ni túnica azul ni capa. **Ojo**: he usado el ala del sombrero (`hat_rim`) del modelo de aldeano. Si el comerciante ambulante no la pinta en vuestra versión, el sombrero se queda en una gorra de paja y no pasa nada. |
