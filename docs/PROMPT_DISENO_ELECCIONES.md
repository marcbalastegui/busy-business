# Encargo de diseño: las elecciones (paso 6)

Para pegar en el chat de Daemon Designer (o el que use la skill `pixelart-minecraft`). Adjunta como referencia `docs/GUI_OFICINAS.md` y las capturas `neoforge/run-preview/screenshots/es_es_x3_gov_board.png` y `es_es_x3_gov_desk.png`.

Lo decidido está en `DESIGN.md` 6, "Elecciones y leyes" (Marc, 17 dic 2026). Las propuestas van marcadas.

---

Necesito el arte de las **elecciones** del mod de Minecraft **Busy Business** (NeoForge 1.21.1, mod de empresa en las aldeas, estilo vanilla+ de época: carteles, papeles clavados, sellos; nada moderno).

**Cómo funciona:** cada estación, los 3 últimos días hay campaña: el alcalde y dos aldeanos bien vistos (o el jugador, si es vecino de honor) se presentan con hasta 2 leyes cada uno. Se vota el último día delante del ayuntamiento. El jugador vota en un **tablón de elecciones** que hay junto a la puerta.

## 1. El tablón de elecciones (bloque)

- Un **tablón de madera sobre un poste**, con papeles clavados (los carteles de los candidatos) y quizá un cajón o una urna de madera pequeña al pie. Tiene cara: mira hacia la calle (`FACING` horizontal).
- Ahora es un modelo provisional: poste de tronco de abeto (2 × 8 px), tabla de 16 × 9 px de tablones de abeto encima, y dos papeles delante. Puedes cambiar la forma; dime las cajas (`from`/`to`) o entrega el `models/block/election_board.json` entero.
- Texturas: `block/election_board_front.png`, `_side.png`, `_post.png` (16 × 16), o las que necesites.
- *Propuesta de Claude*: los papeles con una franja de color por candidato y una cruz de tinta, para que se lea de lejos que es para votar.

## 2. El icono de la pestaña

La pestaña "Gobierno de la aldea" del ayuntamiento usa ahora el objeto del tablón. Si el modelo nuevo no se lee bien a 16 px, dibuja `gui/sprites/office/icon/government.png` (16 × 16): por ejemplo, un papel con un sello y una pluma.

## 3. Lo que NO hace falta

Las pantallas (tablón y despacho) ya usan el panel del ayuntamiento y los botones de madera de `docs/GUI_OFICINAS.md`; no hay que dibujarlas.
