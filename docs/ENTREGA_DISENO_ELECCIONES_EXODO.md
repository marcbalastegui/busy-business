# Entrega de diseño: elecciones y éxodo (Daemon, 17 dic 2026)

Respuesta a `docs/PROMPT_DISENO_ELECCIONES.md` y `docs/PROMPT_DISENO_EXODO.md`. Las texturas cuelgan de `neoforge/src/main/resources/assets/busybusiness/textures/`. Hoja de revisión: `docs/gui/Hoja_elecciones_exodo.png` (el tablón en 3D, la mochila vista por detrás y de lado, y los dos objetos).

## 1. El tablón de elecciones

He cambiado la forma y entrego `models/block/election_board.json` entero. El frente sigue mirando al norte, como el provisional, así que el blockstate con `FACING` vale tal cual.

| Pieza | Cajas (`from` → `to`) | Lo decidido |
|---|---|---|
| Poste | [7, 0, 8] → [9, 8, 10] | Tronco de abeto descortezado, igual que antes. |
| Tablón | [0, 7, 8] → [16, 15, 9.5] | Los carteles van **pintados en la textura** y no como cajas de papel aparte: se leen mejor y no hay que cuidar que el papel no se meta en la madera. |
| Tejadillo | [-0.5, 15, 7] → [16.5, 16.5, 10.5] | Una tabla que sobresale medio píxel por cada lado, como los tablones de anuncios de pueblo. Le da silueta de "tablón oficial" y no de cartel de tienda. |
| Urna | [10, 0, 2] → [16, 6, 8] | Urna de roble al pie, delante del poste, con ranura arriba, un voto asomando y el sello burdeos y oro del ayuntamiento por delante. |

| Archivo | Lo decidido |
|---|---|
| `block/election_board_front.png` | Filas 0 a 7, el frente: tres carteles de candidato, cada uno con una **franja de color arriba (rojo, azul y verde)**, una línea de texto en tono de papel y un clavo. El primero lleva una **cruz de tinta** (una X de 5 px): así se ve de lejos que es para votar. Entre dos carteles asoma la esquina rota de un aviso viejo. Filas 8 a 15, la trasera: tablones con un travesaño y dos clavos. |
| `block/election_board_side.png` | Tablón de abeto con bisel, para los cantos, el tejadillo y la parte de abajo. |
| `block/election_board_post.png` | Abeto descortezado en vertical. |
| `block/election_urn.png` | Frente de la urna con el sello en [0, 0, 6, 6], tapa con la ranura y el voto en [6, 0, 12, 6], y laterales con esquinas de hierro en [0, 6, 6, 12]. |
| `gui/sprites/office/icon/government.png` | Por si el modelo no se lee a 16 px en la pestaña: un pliego de papel con una línea de texto, el sello rojo con oro y una pluma de ave en diagonal. A tamaño real, el tablón en 3D se ve pequeño y con mucho hueco, así que propongo usar este icono. |

El color de cada candidato está fijo en la textura (rojo, azul y verde). *Propuesta*: si queréis que la franja sea el color del candidato de verdad, habría que pintar los carteles con un renderizador de bloque, como los estandartes. Para esta fase no merece la pena.

## 2. La mochila de viaje

**Importante**: va pintada sobre la **túnica** (`jacket`, uv 0,38), no sobre el cuerpo. La túnica es la caja de fuera y se dibuja encima del cuerpo, así que lo pintado en el cuerpo no se vería.

| Archivo | Lo decidido |
|---|---|
| `entity/villager/travel_pack.png` | Llanura (la de por defecto): un petate de lona clara en la espalda de la túnica (filas 44 a 55), con solapa, un pasador, un cordel atado de lado a lado y el fondo oscuro. Arriba lleva una **manta enrollada a rayas** (granate y crudo), que se ve también desde arriba. Debajo cuelga una **olla de hierro** de un cordel, y por el otro lado asoma el cabo de una cuerda. Las columnas de detrás de los costados repiten la lona, para que tenga fondo visto de lado. Las correas pasan por los hombros y bajan por delante. |
| `entity/villager/travel_pack_savanna.png` | Sabana: tela teñida de naranja con la manta en turquesa y rojo. |
| `entity/villager/travel_pack_taiga.png` | Taiga y nieve: piel marrón oscura con una manta de lana blanca y marrón. |
| `entity/villager/travel_pack_desert.png` | Desierto: cuero de alforja con la manta mostaza y morada. |
| `item/travel_bundle.png` | Hatillo de tela de cuadros rojos y crudos atado a un palo: el palo en diagonal y el hatillo arriba a la derecha, con el nudo de cuerda. |

Las demás biomas (pantano, jungla) usan la de llanura.

*Propuesta* para que se lea mejor desde lejos: una caja de verdad para el petate (6 × 7 × 3 px) en la espalda, solo mientras van en la fila, con la misma textura de lona. Pintada sobre la túnica se lee bien de cerca y por detrás, pero no tiene bulto de lado.

## Lo flojo

- Las cuatro mochilas son la misma forma recoloreada. La de piel no parece peluda y la alforja del desierto no tiene las dos bolsas a los lados. Si se quiere que se distingan de verdad, hay que redibujar la de nieve y la del desierto.
- En pequeño, el tablón se lee sobre todo por las tres franjas de color. La cruz solo se ve de cerca.
