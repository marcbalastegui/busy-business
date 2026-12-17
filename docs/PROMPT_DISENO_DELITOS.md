# Encargo de diseño: los delitos (paso 5)

Para pegar en el chat de Daemon Designer (o el que use la skill `pixelart-minecraft`). Adjunta como referencia: la entrega del 15 dic (`docs/ENTREGA_DISENO_15DIC.md`, sección 3: el ladrón, las marcas de la lupa y el cartel de "Se busca", que **ya están hechos** y no hay que repetir), `docs/GUI_OFICINAS.md` y las capturas de `docs/gui/`.

Lo decidido está en `DESIGN.md` 6, "Delitos" (Marc, 17 dic 2026). Las propuestas van marcadas.

---

Necesito lo que falta para los **delitos** del mod de Minecraft **Busy Business** (NeoForge 1.21.1, mod de empresa en las aldeas, estilo vanilla+ de época: libretas, sellos, cartas; nada moderno).

**Cómo funciona:** si el jugador roba de una casa, rompe una casa de la aldea, entra de noche en una casa ajena o pega a un aldeano, y lo ve un vecino o un golem (a 16 bloques de día, a 8 de noche), la aldea lo multa (5 esmeraldas más el doble de lo robado). La segunda vez, o si es grave (pegar a un niño, matar), el golem lo lleva al **calabozo**, junto al ayuntamiento. Sale pagando 20 esmeraldas de fianza, esperando 3 minutos o rompiendo los barrotes; si escapa, queda **en busca** y los golems lo atacan hasta que paga el doble en el ayuntamiento. Con un delito grave **le vacían el inventario** y tiene que recuperarlo.

## 1. El aviso de que te han visto (lo más importante)

Marc lo quiere **como las estrellas de GTA, pero con el estilo del mod**. Va en la pantalla (HUD), arriba a la derecha, pequeño.
- Tres estados: **te han visto** (aviso que dura unos segundos), **multa pendiente** y **en busca**.
- *Propuesta de Claude*: un **ojo** que se abre cuando un testigo te ve (y se cierra si nadie mira), y para el "en busca" una fila de **sellos de lacre rojo** (uno por aviso, hasta 3), como los de las cartas. Si tienes una idea mejor, propónla.
- `gui/sprites/crime/eye_closed.png`, `eye_half.png`, `eye_open.png`: 16 × 16 cada uno.
- `gui/sprites/crime/seal_empty.png`, `seal_full.png`: 9 × 9.
- `gui/sprites/crime/frame.png`: el fondo donde van (nine-slice si lo ves útil; di los bordes).

## 2. El calabozo

- `block/reinforced_bars.png`, 16 × 16: **barrotes reforzados** (Marc: que no sea fácil romperlos). Más gruesos que los barrotes de hierro, con remaches y una pletina en medio. Se usa como un panel (igual que `iron_bars`), así que dibuja también `block/reinforced_bars_edge.png` si hace falta para los cantos.
- *Propuesta de Claude*: un **arcón de decomisos** dentro del ayuntamiento, donde van las cosas que te quitan. Se abre pagando la multa. `block/evidence_chest_*.png` como un cofre (o un barril cerrado con candado, lo que quede mejor).

## 3. El objeto para esconder cosas

Marc quiere **un objeto que esconda tus cosas para que nunca te las puedan quitar** cuando te vacían el inventario. Cómo es está por decidir: **propón tú**.
- *Ideas de Claude, para elegir*: una **faja con forro** (un cinturón con bolsillos interiores, guarda pocas cosas y va encima) o una **baldosa suelta** (un bloque que pones en tu casa y guarda cosas debajo del suelo).
- La textura del objeto, 16 × 16, y su pantalla si la necesita (con la misma presentación que las demás de `docs/GUI_OFICINAS.md`).

## 4. La llave

- `item/house_key.png`, 16 × 16: la **llave de la casa** de un aldeano. Te la da quien te aprecia mucho (o se la robas). Hierro viejo con una etiqueta de papel colgando, donde iría el nombre.

---

Entrega cada archivo con su nombre exacto y una línea por archivo con lo que has decidido. Aparte, una lista corta con tus **propuestas** (marcadas) sobre el aviso y el objeto para esconder, para que Marc decida.

---

**Para Claude Code, cuando lleguen:** el aviso va en un overlay del HUD (`RegisterGuiLayersEvent`), con el estado que manda el servidor. Los barrotes se registran como `IronBarsBlock` con más dureza. El arcón y el objeto para esconder, según lo que decida Marc.
