# Encargo de diseño: los tramposos (ladrones, proveedores tramposos y morosos)

Para pegar en el chat de Claude Designer (o el que use la skill `pixelart-minecraft`). Adjunta como referencia: la ropa de nuestros aldeanos (`textures/entity/villager/profession/clerk.png`), el encargo del quiosco y las lupas (`docs/PROMPT_DISENO_QUIOSCO.md`) y `docs/GUI_OFICINAS.md`.

Lo decidido está en `DESIGN.md` 5, "La lupa del analista" (Marc, 15 dic 2026). **La mecánica aún no está diseñada del todo**: este encargo es para que el aspecto ayude a decidirla. Propón, y marca lo que sea propuesta.

---

Necesito el diseño visual de los **tramposos** del mod de Minecraft **Busy Business** (NeoForge 1.21.1, mod de empresa en las aldeas, estilo vanilla+ de época; nada moderno).

**Qué son:** el jugador tiene una tienda en una aldea. Con la **lupa exclusiva** (un objeto raro que vende el aldeano del quiosco) puede **cazar** a tres tipos de tramposos:
- **Ladrones**: roban del **almacén** o de la **caja** de la tienda, **y se tiene que ver**. Si los cazas, recuperas lo robado.
- **Proveedores tramposos**: un productor con contrato que **se queda él parte de los productos**. Si lo cazas, el contrato se rompe sin indemnización.
- **Morosos**: un aldeano que no paga lo que debe (hoy los aldeanos pagan siempre al contado: cómo se endeuda está por decidir). Si lo cazas, ya no se le fía.

La idea es que **sin la lupa exclusiva no se distinguen** de un aldeano normal.

## 1. El ladrón en acción

Tiene que verse el robo. Propuesta: es un aldeano normal que, al robar, se pone una **capucha o un pañuelo** que le tapa media cara, se acerca agachado al almacén o a la caja, y se va corriendo con un **saco**.
- `textures/entity/villager/thief_overlay.png`, 64 × 64: una capa que va encima del aldeano (como la ropa de oficio) con la capucha o el pañuelo. Que se vea en la oscuridad (los robos serán sobre todo de noche).
- `textures/item/loot_sack.png`, 16 × 16: el saco que se lleva (también puede ser lo que se recupera al cazarlo).
- Propón **cómo se nota el robo** a quien esté cerca, sin lupa: un ruido, partículas, el cofre que se abre solo...

## 2. Lo que enseña la lupa exclusiva

Al mirar a un tramposo con la lupa exclusiva, una **marca** encima de su cabeza. Iconos de 9 × 9 (los mismos que en el encargo de la lupa, misma familia):
- `thief` (ladrón), `cheat` (proveedor tramposo), `debtor` (moroso);
- y la marca de **cazado**: lo que sale cuando lo atrapas (por ejemplo un sello rojo).

## 3. El castigo, a la vista

Propón **cómo se ve en la aldea que alguien ha sido cazado**, para que tenga gracia. Ideas para elegir:
- un **cartel de "Se busca"** o una lista de morosos en la plaza (bloque o cuadro);
- una nota en el **libro de caja** y en el **periódico** de la aldea (cuando exista);
- el aldeano cazado se queda un rato con la cabeza gacha, o lo saca de la aldea el alcalde.

Si propones un cartel: su textura (16 × 16 o 32 × 32) y cómo se coloca.

---

Entrega cada archivo con su nombre exacto y una línea por archivo con lo que has decidido, y aparte una lista corta con tus **propuestas de mecánica** (marcadas como propuesta) para que Marc decida.

---

**Para Claude Code, cuando lleguen:** nada de esto existe en el juego todavía. Antes de programarlo, Marc decide la mecánica: cuándo roba un ladrón, cuánto, cómo se caza (clic con la lupa, pillarlo en el acto...) y qué pasa después.
