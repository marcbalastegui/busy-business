# Prompt para las texturas de la guía del emprendedor y del carretero

Son dos encargos independientes: se pueden pegar juntos o por separado. El del carretero está al final.

> **La guía ya está hecha** (Daemon, 15 dic: tela ciruela con cantoneras de latón y cinta roja) y conectada en el juego. El carretero también está hecho (15 dic). **No queda nada pendiente aquí**: el encargo vivo es `docs/PROMPT_DISENO_VECINOS.md`.

Para pegar en el chat de Claude que dibuja las texturas (Daemon o el que use la skill `pixelart-minecraft`). Adjunta también las capturas `neoforge/run-preview/screenshots/es_es_x3_guide.png` y `es_es_x3_guide_chapter.png`, y `docs/gui/Libreta_GUI.png` como referencia de estilo.

---

Necesito las texturas de la **Guía del emprendedor** del mod de Minecraft **Busy Business** (NeoForge 1.21.1, mod de empresa en las aldeas, estilo vanilla+ de época: libretas, sellos, cartas; nada moderno).

**Qué es:** un libro-manual que el gestor de la aldea regala al darte de alta. Explica cada trámite y cada concepto (banco, tienda, proveedores, terreno, empleados, libro de caja) y tiene un índice y un glosario. Se abre como un libro de dos páginas, igual que el libro de caja y la libreta del banco, que ya existen. Te adjunto capturas de cómo se ve ahora con texturas provisionales.

**Lo que hay que dibujar** (PNG con transparencia, píxel a píxel, sin antialias, paleta vanilla):

| Archivo | Tamaño | Qué es |
|---|---|---|
| `textures/item/guide_book.png` | 16×16 | El objeto en el inventario. Un libro gordo de manual, de tela, con algo que lo distinga del libro de caja (`item/cash_book.png`, azul) y de la libreta (`item/bankbook.png`, verde): por ejemplo cantoneras de latón y un cierre o un marcapáginas de cinta asomando. Que se lea a 16×16. |
| `textures/gui/sprites/office/book_cover_guide.png` | 27×27 | La tapa del libro abierto, en **nine-slice**: bordes de 4 px arriba e izquierda y de 7 px abajo y derecha (la sombra va en esos 3 px de más, negra al 43 % como en `book_cover_leather_r.png`). El centro se estira, así que tiene que ser liso. Mismo color de tela que el objeto. |
| `textures/gui/sprites/office/tab_guide.png` | 22×20 | Marcapáginas de tela para volver al índice, pestaña sin elegir (como `tab_cloth_b.png`). |
| `textures/gui/sprites/office/tab_guide_selected.png` | 22×20 | La misma pestaña elegida (como `tab_cloth_b_selected.png`). |

Archivos de referencia en el repo, para copiar proporciones y sombras: `book_cover_leather_r.png` (libro de caja), `book_cover_leather_g.png` (libreta), `book_cover_cloth_b.png` (la tapa provisional de la guía, granate), `page.png` (la hoja, nine-slice de 4 px, se dibuja encima de la tapa), `tab_cloth_b*.png`.

**Color:** que la guía no se confunda con los otros libros. Ya están cogidos el rojo cuero (libro de caja), el verde cuero (libreta) y el granate tela. Propuesta: **tela azul marino con cantoneras de latón**, o lo que te parezca mejor si lo justificas.

**Opcional, si queda bien:** una maqueta `docs/gui/Guia_GUI.png` a escala de GUI 3 (libro de 284×184, índice a la izquierda y un capítulo a la derecha), con la misma presentación que las otras maquetas de `docs/gui/`.

Entrega los PNG con esos nombres exactos y una línea por archivo con lo que has decidido. No cambies tamaños ni bordes del nine-slice: el código ya cuenta con ellos.

---

**Para Claude Code, cuando lleguen:** copiarlos a `neoforge/src/main/resources/assets/busybusiness/textures/...`, añadir `book_cover_guide.png.mcmeta` (nine-slice 27×27, bordes 4/4/7/7, como `book_cover_cloth_b.png.mcmeta`) y en `client/GuideScreen.java` cambiar `"book_cover_cloth_b"` por `"book_cover_guide"` y `"tab_cloth_b"` por `"tab_guide"`. Luego `runGuiPreview` y revisar las capturas `guide*`.

---
---

# El carretero

Para pegar en el mismo chat. Adjunta como referencia de estilo la ropa de nuestros aldeanos (`neoforge/src/main/resources/assets/busybusiness/textures/entity/villager/profession/clerk.png`, `banker.png`, `mayor.png`) y, si la tienes a mano, la textura de Minecraft `textures/entity/wandering_trader.png` (está dentro del jar del juego).

---

Necesito la textura del **carretero** del mod de Minecraft **Busy Business** (NeoForge 1.21.1, mod de empresa en las aldeas, estilo vanilla+ de época; nada moderno).

**Qué es:** cada mañana los productores de la aldea mandan sus entregas a la tienda del jugador. Si el jugador está cerca, las trae un carretero andando y llevando de la cuerda una **mula de carga** (la mula de Minecraft con cofres, que no se toca). Llega al almacén, descarga unos segundos y se va. Es un trabajador humilde de la aldea, no un mercader: ropa de faena, nada de túnica azul ni capa.

**Lo que hay que dibujar** (PNG con transparencia, píxel a píxel, sin antialias, paleta vanilla):

| Archivo | Tamaño | Qué es |
|---|---|---|
| `textures/entity/carter.png` | 64×64 | El carretero entero, con la **misma plantilla UV que el comerciante ambulante de Minecraft** (`wandering_trader.png`: el modelo de aldeano, con cabeza, nariz, cuerpo, brazos cruzados, piernas y la capa de ropa encima). Es una textura completa, no una capa de oficio: lleva la piel, la cara y la ropa juntas. |

**Idea de aspecto (propuesta, cámbiala si se te ocurre algo mejor y lo justificas):**
- Piel y cara de aldeano normal, con la nariz grande de siempre.
- **Sombrero de paja de ala ancha** o gorra de lana.
- **Camisa de lino** clara con las mangas remangadas, **chaleco o delantal de cuero** marrón con un bolsillo, y un **pañuelo** al cuello (rojo apagado o verde).
- **Pantalones de tela basta** y botas oscuras.
- Opcional: una **cuerda enrollada** colgando del cinturón o una **fusta** pequeña. Nada que pase de la silueta del modelo.
- Colores terrosos (marrones, ocres, lino), para que se distinga del gestor (abrigo oscuro), del banquero y del alcalde, y del comerciante ambulante (azul).

Entrega el PNG con ese nombre exacto y unas líneas con lo que has decidido. Si puedes, una imagen de cómo se ve de frente y de espaldas en el modelo.

---

**Para Claude Code, cuando llegue:** el carretero es un comerciante ambulante (`WanderingTrader`) con el nombre traducible `busybusiness.carter.name`, que el cliente ya recibe. Hay que registrar en el cliente un renderizador que, para un comerciante con ese nombre, use `busybusiness:textures/entity/carter.png` en lugar de la textura normal, sin tocar a los comerciantes de verdad. Luego probar en el juego que el carretero sale con su ropa y el comerciante normal sigue igual.

