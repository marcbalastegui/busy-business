# Encargo de diseño: el quiosco y las lupas

Para pegar en el chat de Claude Designer (o el que use la skill `pixelart-minecraft`). Adjunta como referencia: la ropa de nuestros aldeanos (`textures/entity/villager/profession/clerk.png`, `banker.png`, `mayor.png`), una mesa (`textures/block/agency_desk_*.png`), `docs/gui/Gestoria_GUI_v2.png` y `docs/GUI_OFICINAS.md` (lenguaje de las interfaces).

Lo decidido está en `DESIGN.md` 5, "La lupa del analista" (Marc, 15 dic 2026).

---

Necesito el diseño del **quiosco** y de las **lupas** del mod de Minecraft **Busy Business** (NeoForge 1.21.1, mod de empresa en las aldeas, estilo vanilla+ de época; nada moderno).

**Qué es:** el quiosco es un puesto nuevo que sale en **algunas aldeas** (no en todas). Lo lleva un **aldeano viejo que tiene de todo**, con **gafas y barba gris o blanca**. Vende dos lupas:
- la **lupa** normal, siempre, por 5 esmeraldas;
- la **lupa exclusiva**, solo el día de mercado, por 40 a 50 esmeraldas más la lupa normal.

**Con la lupa en la mano** se ve lo que normalmente está oculto:
- encima de cada aldeano: su oficio, su bolsa, lo que le falta en casa y lo que piensa de tu tienda;
- encima del mostrador: las ventas y los clientes de hoy, la presencia, el alcance y la reputación;
- encima del almacén: la caducidad de cada montón y lo que viene en el carro;
- encima de un productor: lo que produce y lo que le queda libre;
- el carretero: cuándo llega, qué trae y de quién.

Además:
- Con la lupa **en la otra mano y clic derecho** apuntando a un almacén, una **línea verde** lo une a su mostrador, y al revés.
- Con una **tecla** se abre un **resumen de la aldea**: tesorería, bolsa media, precios de la lonja y qué sobra y qué falta.
- El **modo seguir** marca un aldeano y apunta durante un día todo lo que hace con dinero.

La **exclusiva** enseña además la **fiabilidad** de los productores y sirve para **cazar** a morosos, proveedores tramposos y ladrones.

## 1. El quiosco

Un edificio pequeño de aldea, **como máximo 7 × 7 de planta y 8 de alto** (cuanto más pequeño, en más aldeas cabe). Es un puesto de feria o de mercadillo de época, abierto por delante, lleno de cosas colgadas y cajas: un poco de todo. Dentro está la **mesa del quiosco** (punto 2) y sitio para el aldeano detrás. Una sola versión para todos los tipos de aldea.

**Entrega:** un dibujo por capa con cuadrícula y leyenda de bloques vanilla (con su orientación), más una vista en perspectiva. La entrada, a nivel de calle y mirando a la calle.

## 2. La mesa del quiosco

El bloque de trabajo del aldeano viejo, entero, con tres caras de 16 × 16 (como las mesas de las oficinas): `textures/block/kiosk_desk_top.png`, `_side.png` y `_bottom.png`. Un mostrador de baratillo con cosas pequeñas encima (botones, lentes, una balanza, cajitas). Que no se confunda con ningún bloque de trabajo de vanilla.

## 3. El aldeano del quiosco

Ropa de oficio de aldeano, 64 × 64, misma plantilla que `clerk.png`: `textures/entity/villager/profession/peddler.png`, y su versión zombi en `textures/entity/zombie_villager/profession/peddler.png`. Tiene que llevar **gafas** y **barba gris o blanca** (dentro de la cara del aldeano, sin salirse del modelo), y ropa de viejo comerciante: chaleco de muchos bolsillos, bufanda, quizá una gorra.

## 4. Las lupas

Dos objetos de 16 × 16:
- `textures/item/magnifier.png`: la **lupa**. Mango de madera, aro de latón y cristal azulado.
- `textures/item/magnifier_exclusive.png`: la **lupa exclusiva**. Que se vea de lejos que es especial: aro dorado, una gema, mango oscuro tallado... pero que se reconozca como la misma familia.

## 5. Lo que enseña la lupa

Las piezas de interfaz que flotan sobre las cosas y el resumen de la aldea. Todo en `textures/gui/sprites/office/` (o una carpeta `magnifier/` si lo prefieres).

- **Recuadro flotante**: el fondo de las fichas que salen sobre un aldeano, el mostrador o el almacén. Nine-slice (di los bordes), de papel o de cristal de lupa, que se lea sobre cualquier fondo del mundo.
- **Iconos de 9 × 9** para cada dato: bolsa, lo que le falta en casa, opinión (habitual, desconfía, boicot: tres caras o tres colores), caducidad (fresco, pronto, hoy), carro, ventas, clientes, presencia, alcance, reputación, fiabilidad (solo la exclusiva).
- **El resumen de la aldea** (con una tecla): maqueta `docs/gui/Lupa_resumen_GUI.png` a escala de GUI 3. Ocupa la pantalla, así que puede ser un tablero o un plano de la aldea sobre una mesa, con tesorería, bolsa media, precios de la lonja y qué sobra o falta.
- **El modo seguir**: maqueta `docs/gui/Lupa_seguir_GUI.png`: una hoja de diario donde se lee lo que hizo el aldeano en el día (hora, dónde, qué, cuánto).
- Una maqueta `docs/gui/Lupa_mundo.png` de cómo se ven las fichas sobre un aldeano y sobre el mostrador, y la línea verde entre almacén y mostrador.

---

Entrega cada archivo con su nombre exacto y una línea por archivo con lo que has decidido. Si algo no cabe en los tamaños, dilo en lugar de cambiarlos.

---

**Para Claude Code, cuando lleguen:** estructura del quiosco con un script como `tools/office_building.py` y su sitio en algunas aldeas, bloque y oficio nuevos con su punto de interés, los dos objetos, los tratos del aldeano (la exclusiva solo el día de mercado, que hay que definir antes), y la interfaz de la lupa en el cliente. Nada de esto está programado todavía.
