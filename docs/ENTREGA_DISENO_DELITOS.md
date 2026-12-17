# Entrega de diseño: los delitos (Daemon, 17 dic 2026)

Respuesta a `docs/PROMPT_DISENO_DELITOS.md`. Las texturas cuelgan de `neoforge/src/main/resources/assets/busybusiness/textures/`. Hoja de revisión: `docs/gui/Hoja_delitos.png`.

## 1. El aviso de que te han visto (`gui/sprites/crime/`)

Maqueta con los tres estados sobre el mundo, a escala de interfaz 3: `docs/gui/Delitos_HUD.png`.

| Archivo | Lo decidido |
|---|---|
| `eye_open.png` (16 × 16) | Ojo entero dibujado con tinta, de iris ámbar con brillo blanco. Sale mientras un testigo te está mirando. |
| `eye_half.png` (16 × 16) | El párpado tapa la mitad: el testigo te ha perdido de vista o se está alejando. Sirve de transición antes de cerrarse. |
| `eye_closed.png` (16 × 16) | Solo la línea del párpado con las pestañas. Es el estado "nadie mira"; si queréis, el aviso se puede quitar del todo al llegar aquí. |
| `seal_full.png` (9 × 9) | Sello de lacre rojo con la marca de oro en el centro, del mismo tipo que los sellos de las cartas. Uno por aviso de "en busca", hasta 3. |
| `seal_empty.png` (9 × 9) | El hueco del sello: un círculo marrón muy suave, como la marca que deja el lacre en el papel. |
| `fine.png` (16 × 16) | Propuesta: el icono de **multa pendiente**, una hoja de multa doblada con el sello rojo de la aldea y una esmeralda. Al lado, el código escribe lo que se debe (por ejemplo "11" y una esmeralda). |
| `frame.png` (16 × 16) | El fondo: una tarjeta de papel con borde de tinta, una línea clara arriba y una sombra de 1 px debajo. Así se lee sobre cielo, hierba o noche. **Nine-slice con bordes 3 (izquierda), 3 (arriba), 3 (derecha) y 4 (abajo)**. Medidas en la maqueta: 22 × 22 para el ojo solo, 44 × 22 para la multa y 52 × 22 para el ojo con los 3 sellos. Margen interior de 3 px. |

Cómo se combinan (arriba a la derecha, pequeño):
- **Te han visto**: tarjeta con `eye_open`. Si el testigo deja de mirar, pasa a `eye_half` y después a `eye_closed`, y desaparece a los pocos segundos.
- **Multa pendiente**: tarjeta con `fine` y lo que se debe en esmeraldas. Se queda hasta que pagas.
- **En busca**: tarjeta con el ojo y los 3 huecos de sello; se llenan de izquierda a derecha.

## 2. El calabozo

| Archivo | Lo decidido |
|---|---|
| `block/reinforced_bars.png` | Tres barrotes de 3 a 4 px de ancho, de hierro forjado viejo (un poco azulado en la sombra). Las separaciones son de 2 px, también entre bloques vecinos. Una pletina ancha cruza por en medio (filas 6 a 9) con un remache en cada barrote, y hay óxido debajo de la pletina, donde se acumula el agua. El barrote del centro coincide con el poste del modelo de panel (x 7 y 8). |
| `block/reinforced_bars_edge.png` | El canto visto de lado: 2 px de barrote con el extremo de la pletina y su remache. Si el modelo usa la misma textura para los cantos, como `iron_bars`, no hace falta. |
| `block/evidence_chest_top/front/side/bottom.png` | Propuesta: **arcón de decomisos** como bloque cúbico (`cube_bottom_top` con frente propio), no como cofre con tapa animada. Es de la familia del ayuntamiento: roble oscuro, flejes de hierro y detalles de oro y burdeos. Por delante, candado de hierro y un sello de lacre burdeos con oro colgando debajo. Arriba, los flejes siguen desde el frente y una placa de latón. A los lados, asa de hierro y remaches. He descartado el barril con candado: el barril es el punto de trabajo del pescador y se confundiría. |

## 3. El objeto para esconder cosas

| Archivo | Lo decidido |
|---|---|
| `item/lined_sash.png` | **Faja con forro**: la faja de lana roja de siempre, enrollada, con los flecos colgando y una moneda de oro asomando del rollo. |
| `gui/sprites/crime/pocket_slot.png` (18 × 18) | El hueco de la faja: un bolsillo de lana roja hundido con pespuntes alrededor. |
| `gui/sprites/crime/sash_lining.png` (16 × 16) | El forro: lana roja con bisel y un dobladillo cosido. **Nine-slice con bordes 3**. |
| `docs/gui/Faja_GUI.png` | Pantalla de contenedor. Arriba, el forro con 3 bolsillos (el título va en la cinta común de las pantallas). Debajo, el inventario vanilla y una línea de ayuda: "No te la pueden quitar". Es estilo contenedor y no estilo oficina, porque guarda objetos. |

## 4. La llave

| Archivo | Lo decidido |
|---|---|
| `item/house_key.png` | Llave de hierro viejo en diagonal: el anillo arriba a la derecha y el paletón con dos dientes abajo a la izquierda, con un poco de óxido en las uniones. Cuelga de un cordel una etiqueta de papel con dos líneas del tono del papel, donde iría el nombre. |

## Propuestas para que decida Marc

1. **Propuesta (aviso):** ojo que se abre y se cierra para "te han visto", sellos de lacre para "en busca" y una hoja de multa con la cantidad para "multa pendiente". Para no tapar el ojo, el aviso de "te han visto" iría en la misma tarjeta que el de "en busca".
2. **Propuesta (aviso):** cuando te ven, el ojo parpadea dos veces (abierto, medio, abierto) y suena un "¡eh!" bajito del aldeano. Así se nota sin mirar la esquina de la pantalla.
3. **Propuesta (esconder):** me quedo con la **faja con forro** y no con la baldosa suelta.
   - La llevas encima, así que sirve justo cuando te vacían el inventario lejos de casa. La baldosa solo protege lo que ya dejaste en casa.
   - Con **3 huecos**, que no se apilan más de 16, para que no se convierta en una segunda mochila.
   - Solo se lleva una a la vez.
   - Al morir sí se cae, como todo, para que no sea una trampa contra la muerte.
4. **Propuesta (esconder):** la baldosa suelta podría venir más adelante como mejora, para guardar más cosas en casa. Pero no es lo mismo que la faja.
5. **Propuesta (arcón):** el arcón de decomisos se abre solo con la multa pagada. Si el jugador intenta romperlo, cuenta como un delito grave.

## Lo flojo

- A tamaño 1x, `lined_sash.png` se puede confundir con un muslo de pollo o una llave roja. Si Marc lo ve así, puedo dibujar la faja estirada en diagonal con su hebilla.
- `eye_closed.png` es muy ligero y sobre el papel se ve poco. Si ese estado se queda en pantalla, habría que engordarlo.
