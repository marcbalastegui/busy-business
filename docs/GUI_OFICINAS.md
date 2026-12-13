# Interfaces de las oficinas (banco, ayuntamiento, gestoría)

Diseño de Daemon, aprobado por Marc el 13 dic 2026 ("me encanta esta dirección"). Encargo para Claude Code: sustituir `BankScreen`, `TownHallScreen` y `AgencyScreen` (ahora texto y botones sueltos) por estas pantallas. Las maquetas están en `docs/gui/`: `Banco_GUI_v2.png`, `Ayuntamiento_GUI_v2.png` y `Gestoria_GUI_v2.png`, a escala de GUI 3. Ahí se ven medidas y colores. La de solo sprites (`validacion_sprites.png`) demuestra que las piezas casan.

## Idea
**La mesa es la interfaz.**
- El panel es la mesa de trabajo del aldeano: el marco es su madera y la superficie su fieltro, tela o cuero.
- La información va en objetos de papel encima: la libreta del banco, el plano y la escritura del ayuntamiento, la hoja de trámites de la gestoría.
- Encima del panel van una cinta de pergamino con el nombre de la oficina y el **aldeano asomando por arriba**, en 3D y siguiendo el ratón.
- Hay un solo botón dorado para la acción principal. Los marcapáginas con icono cambian de sección.

## Sprites (ya en el repo)
Todos en `assets/busybusiness/textures/gui/sprites/office/`. Entran solos en el atlas de GUI de vanilla (1.21) y se dibujan con:
```java
g.blitSprite(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "office/panel_bank"), x, y, w, h);
```
Los que tienen `.mcmeta` son `nine_slice`: se estiran a cualquier tamaño (bordes y centro se repiten en mosaico). Los demás se dibujan a su tamaño.

| Sprite | Tamaño | Nine-slice | Uso |
|---|---|---|---|
| `panel_bank` | 52×52 | borde 10 | panel del banco: roble oscuro, fieltro verde, filete de oro |
| `panel_town_hall` | 52×52 | borde 10 | ayuntamiento: roble oscuro, paño burdeos, cenefa de oro |
| `panel_agency` | 52×52 | borde 10 | gestoría: roble, cuero |
| `banner` | 48×18 | 9 / 4 / 9 / 4 | cinta del título; el texto va centrado en y+3, color `0x4A3A22`, sin sombra |
| `paper` | 26×26 | 4 / 4 / 6 / 6 | hoja de papel; incluye su sombra (2 px a la derecha y abajo) |
| `book_cover_leather_g`, `_cloth_b`, `_leather_r` | 27×27 | 4 / 4 / 7 / 7 | tapas de libro (verde banco, burdeos ayuntamiento, cuero gestoría), con sombra |
| `page` | 24×24 | 4 | página; dos páginas dentro de la tapa (3 px de margen) y el lomo como línea de 1 px `0x8A7448` |
| `clipboard` | 24×24 | 4 / 4 / 7 / 7 | tablilla de abeto de la gestoría |
| `clip` | 30×20 | no | pinza metálica, centrada sobre el borde de arriba de la tablilla |
| `button_dark_oak` (+ `_highlighted`, `_disabled`) | 38×20 | 3 | botones normales del banco y el ayuntamiento |
| `button_oak` (+ `_highlighted`, `_disabled`) | 38×20 | 3 | botones normales de la gestoría |
| `button_gold` (+ `_highlighted`, `_disabled`) | 38×20 | 3 | la acción principal; texto `0x4A2502` sin sombra, icono a la izquierda |
| `tab_leather_g` (+ `_selected`), `tab_cloth_b`, `tab_leather_r` | 22×20 | no | marcapáginas; el seleccionado es 3 px más alto; icono de objeto en (3, 1) o (3, 4) |
| `icon/in`, `icon/out`, `icon/plus`, `icon/minus`, `icon/check` | 10×10 | no | glifos blancos de acción (meter, sacar, más, menos, hecho) |
| `icon/checkbox_empty`, `_done`, `_optional` | 10×10 | no | casillas de la hoja de trámites |
| `icon/seal` | 9×9 | no | sello de lacre de una licencia activa |
| `icon/pin` | 3×3 | no | chincheta dorada que sujeta un papel |
| `icon/marker` | 5×5 | no | mojón en el plano |
| `icon/bell` | 7×7 | no | campana en el plano |

Para que los botones de vanilla usen estos sprites: `Button` con `WidgetSprites` propios o un `AbstractButton` que pinte `blitSprite` según `isHoverOrFocused()` y `active`. Texto de botón de madera: `0xF6ECD0` con sombra; resaltado `0xFFF4A0`.

## Medidas comunes
- **Panel:** 300×196 de GUI, centrado, con su esquina en (PX, PY).
- **Espacio de arriba:** deja 46 px por encima para la cinta (y = PY − 6) y el aldeano. A escala 4 en 1080p cabe justo (196 + 46 < 270). Si no cabe, se esconde el aldeano.
- **Aldeano asomado:**
  - `InventoryScreen.renderEntityInInventoryFollowsMouse` con la entidad real (`level.getEntity(id)`, el id ya viene en el payload), tamaño unos 30.
  - Va recortado con `g.enableScissor` para que solo se vea por encima del borde del panel: cabeza y hombros, como si estuviera detrás de la mesa.
  - Posición: banco y gestoría arriba a la derecha (PX + 238); ayuntamiento arriba a la izquierda (PX + 18).
  - Si la entidad no está cargada, no se dibuja.
- **Textos:**
  - Sobre papel: oscuro `0x4A3A22`, etiquetas `0x6C5A36`, secundario `0x8A7A5A`.
  - Dinero a favor `0x1D6B2D`, en contra `0x8A2020`.
  - Sobre fieltro o tela: `0xF6D9C0` con sombra.
- **Cifras importantes** (saldo, cantidad): a doble tamaño con `pose().scale(2,2,1)`.
- **Frases largas** (explicaciones, errores): fuera de los papeles. Van en tooltip al pasar el ratón, o en la línea de mensaje sobre el botón dorado. Nada de párrafos en la pantalla.
- **Mensaje de respuesta** (`message` del payload): una línea en `0xFFE070` con sombra, justo encima del botón dorado, que se recorta con "…" si no cabe.

## Banco (`panel_bank`, tapas `leather_g`)
Medidas desde (PX, PY):
- **Marcapáginas** en (PX + 18 + 24·i, PY + 18). Son las secciones:
  1. Cuenta (icono: libreta).
  2. Préstamos (lingote de oro).
  3. Hipotecas (licencia o escritura).
- **Libreta abierta:** tapa en (PX + 12, PY + 36), 172×150.
  - **Página izquierda:**
    - "Saldo" con la esmeralda.
    - El saldo a doble tamaño.
    - Una línea.
    - Préstamo activo (importe en rojo y semanas que quedan) e hipotecas.
    - "Confianza": 5 esmeraldas, las que no se tienen en gris al 30 %. Esto se queda **solo si ya existe la reputación**; si no, el hueco queda vacío.
  - **Página derecha:** "Movimientos" con las 6 últimas líneas de la libreta. Cada línea lleva el concepto corto a la izquierda y el importe a la derecha, en verde o rojo, con una línea `0xC9B9A0` debajo. La rueda del ratón pasa páginas.
- **Hoja de la derecha** (sección Cuenta): `paper` en (PX + 188, PY + 18), 100 de ancho, con `pin` arriba en el centro.
  - Dos botones: **Meter** (`icon/in`) y **Sacar** (`icon/out`). Funcionan como interruptor y el elegido sale resaltado.
  - "Cantidad": caja blanca con la esmeralda y el número a doble tamaño.
  - Fila de 4 botones de 20×17: −10, −1, +1, +10.
  - "Llevas N" y un botón "Todo".
  - "Quedará: X" en gris.
  - **Nada de escribir números con el teclado** para meter o sacar.
- **Botón dorado** abajo a la derecha (PX + 188, PY + 162, 101×21): "Ingresar N" o "Retirar N", con la esmeralda.
- **Sección Préstamos:** la hoja muestra la oferta.
  - Importe con los mismos botones −10…+10 (con un tope en `offerMax`).
  - Semanas con − / + (tope en `offerWeeks`).
  - La cuota que sale.
  - Botón dorado "Pedir préstamo".
  - Si hay préstamo activo: "Devolver X" en el botón dorado.
- **Sección Hipotecas:** lista de parcelas que pueden respaldar una, una por línea con `icon/marker`. Al elegir una, la hoja muestra importe y semanas como en Préstamos, y el botón dorado dice "Hipotecar".
- **Sin empresa o sin cuenta:**
  - El libro sale cerrado: solo la tapa verde, con la libreta en grande en el centro.
  - En la hoja va una frase corta: "Primero, alta en la gestoría", o el botón dorado "Abrir cuenta".
  - "Libreta nueva (coste)" pasa a ser un botón de madera pequeño en la sección Cuenta.

## Ayuntamiento (`panel_town_hall`, tapas `cloth_b`)
- **Marcapáginas:**
  1. Puestos (mostrador).
  2. Suelo (mojón).
  3. Mis parcelas (licencia).
- **Plano** (sección Suelo): `paper` en (PX + 12, PY + 36), 150×146, con el título "Plano de la aldea". Se dibuja por código:
  - **Zonas:** cuadrados alrededor de la campana con los radios de centro y barrio que ya usa `TownHallService`. Colores de aguada:
    - Centro `0xE9CF96`
    - Barrio `0xD6DCA0`
    - Afueras `0xB9C98C`

    Llevan un punteado de 1 px en el límite (`0xA08048` y `0x7A8A50`).
  - Cada parcela de otra empresa y cada casa es un rectángulo `0xC9A87A` con borde `0x5A4630` y una diagonal.
  - La campana es `icon/bell`.
  - Tus mojones: el rectángulo rayado en `0xC0503C`, con borde discontinuo `0xA8301F` y `icon/marker` en las esquinas.
  - Escala: la que haga caber el barrio entero con margen. Abajo, la leyenda con el precio por bloque de cada zona.
  - Con el ratón encima de una parcela, tooltip con su dueño y tamaño.
- **Escritura** (derecha): `paper` en (PX + 172, PY + 18), 116×128, con `pin`.
  - Título "Escritura" y medidas.
  - Zona.
  - Líneas con puntos de relleno: Bloques, Precio, Impuesto/sem., Comisión.
  - "Lista el día N" si el trámite tarda.
  - "Firma: ____".
  - Si los mojones no valen, la escritura dice por qué (`candidate_bad`) en rojo y el botón dorado sale desactivado.
- **Botón dorado:** "Comprar X".
- **Sección Puestos:** el plano con los puestos libres marcados, y en la escritura el precio semanal con el botón "Alquilar". Si ya tienes uno: "Dejar el puesto" en botón de madera.
- **Sección Mis parcelas:** la lista de tus parcelas (tamaño, zona, impuesto e impagos) y, para la elegida, el botón de madera "Revender por X". Las parcelas hipotecadas salen con `icon/seal` y sin botón.
- **Arriba a la izquierda,** sobre el aldeano: el alcalde lleva su "Tesorería: N" en una placa pequeña dentro de la cinta, o como tooltip sobre él.

## Gestoría (`panel_agency`)
- **Tablilla** (`clipboard`) en (PX + 12, PY + 18), 164×168, con `clip` arriba en el centro, y dentro `paper`.
- **Hoja de trámites:**
  - Título y "3/6" en verde.
  - Una línea por paso de `checklist`. Cada línea lleva casilla (`checkbox_done`, `_empty` u `_optional`), el objeto o bloque del paso y el texto corto.
  - Lo hecho va tachado en `0x8A7A5A`. El primer paso pendiente lleva un subrayado dorado.
  - Al pasar el ratón por un paso pendiente, el tooltip dice qué hacer (los textos `how_to` que ya existen).

  | Paso | Icono |
  |---|---|
  | Alta | licencia |
  | Cuenta | libreta |
  | Local | mojón |
  | Mostrador | bloque counter |
  | Precios | pizarra |
  | Género | almacén |
  | Empleados (opcional) | etiqueta |

- **Derecha:** "Licencias" sobre el cuero, y una tarjeta `paper` de 25 de alto por sector, con el objeto del sector.

  | Sector | Objeto |
  |---|---|
  | Comida | pan |
  | Herramientas | espada de hierro |
  | Materiales | ladrillo |

  - Licencia activa: "activa" en verde y `icon/seal`.
  - Si no: el precio. Al pulsar la tarjeta queda elegida.
- **Botón dorado:** "Añadir" (el sector elegido).
- **Sin empresa (alta):**
  - La hoja pasa a ser el formulario: "Nombre de la empresa" (el único campo de texto) y las tarjetas de sector para elegir uno.
  - Botón dorado "Darse de alta".
  - La subvención va en una línea corta bajo el título.

## Datos que hacen falta en los payloads
Hoy llegan casi todo como líneas de texto ya montadas. Para dibujar hacen falta como datos:
- **Banco:** saldo en céntimos, préstamo activo (importe y semanas), las últimas líneas de la libreta (concepto corto e importe con signo) y las esmeraldas que lleva el jugador. Opcional: la confianza 0–5.
- **Ayuntamiento:**
  - centro de la aldea y radios;
  - lista de rectángulos ocupados;
  - candidatos de mojones (rectángulo, válido o motivo, precio, impuesto, comisión, días);
  - puestos (libres, precio);
  - mis parcelas;
  - tesorería.
- **Gestoría:** pasos de la hoja como pares (clave, estado), licencias (sector, activa) y precio de un sector nuevo.

Las líneas de texto actuales pueden seguir llegando para los tooltips.

## Qué no cambia
- La lógica de los servicios y los paquetes de acción (`BankActionPayload`, etc.) siguen igual: solo cambia cómo se elige el importe (botones en vez de escribir).
- Mostrador, caja y pizarra se quedan como están de momento. Cuando toque, irán con estilo vanilla y siluetas en los huecos, como Farmer's Delight.

## Comprobar
- Probar a escala de GUI 2, 3 y 4, y con el idioma en catalán e inglés: todo texto tiene que caber o recortarse con "…".
- Las pruebas de juego siguen pasando.
