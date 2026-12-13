# Interfaces de la tienda y de los papeles

Diseño de Daemon (13 dic 2026). Sigue el lenguaje de `docs/GUI_OFICINAS.md`, que Marc aprobó: el bloque o el objeto es la interfaz. La información va en papel y hay un solo botón dorado para la acción principal. Las pantallas sin aldeano rompen el rectángulo con algo propio del bloque.

Maquetas a escala de GUI 3 en `docs/gui/`:
- tienda: `Mostrador_GUI.png`, `Caja_GUI.png`, `Pizarra_GUI.png`, `Almacen_GUI.png`;
- papeles: `Carta_GUI.png`, `Contrato_GUI.png`, `Licencia_GUI.png`, `Libreta_GUI.png`.

Se reutiliza todo lo que ya hay en `OfficeUi` y en los sprites de `office/`: `paper`, `book_cover_*`, `page`, `tab_*`, `button_*`, `banner` e iconos.

## Sprites nuevos (ya en el repo)

### `gui/sprites/shop/`

| Sprite | Tamaño | Nine-slice | Uso |
|---|---|---|---|
| `panel_counter` | 52×52 | 10 | mostrador: marco de abeto, tablero de roble |
| `panel_till` | 52×52 | 10 | caja: marco de roble, fieltro verde, filete dorado arriba e izquierda |
| `panel_board` | 52×52 | 10 | pizarra: marco de abeto, pizarra |
| `awning` | 48×22 | 6 / 4 / 6 / 4 | toldo de rayas con festón y postes; 12 px más ancho que el panel, en y = PY − 14 |
| `sign` + `chain` | 28×14 + 3×6 | 4 / 3 / 4 / 3 | cartel colgado bajo el toldo con el nombre de la tienda (texto `0x3A2412`, sin sombra); dos cadenas encima |
| `receipt` | 24×28 | 4 / 4 / 4 / 8 | ticket con el borde de abajo roto, con sombra |
| `compartment` | 16×16 | 3 | hueco hundido en el fieltro de la caja |
| `till_pull` | 34×7 | no | tirador de latón que asoma por debajo de la caja, centrado |
| `nail` | 5×5 | no | clavo del que cuelga la pizarra |
| `board_ledge` | 24×8 | 4 / 2 / 4 / 2 | repisa de la pizarra, 8 px más ancha |
| `chalk_box` + `chalk_box_focused` | 22×18 | 3 | caja de tiza del precio (discontinua; continua y clara al escribir) |
| `chalk_up`, `chalk_down`, `chalk_ok` | 5×5, 5×5, 5×3 | no | tu precio comparado con la lonja |
| `chalk_piece` | 10×3 | no | tiza sobre la repisa (decoración) |
| `crate_lid` | 48×15 | 5 / 4 / 5 / 4 | tapa de caja con herrajes encima del almacén, 8 px más ancha |
| `fresh_good`, `fresh_soon`, `fresh_today` | 4×4 | no | punto de frescura en la esquina de arriba a la izquierda de cada montón |
| `button_spruce` (+ `_highlighted`, `_disabled`) | 38×20 | 3 | botones de madera de la familia tienda |

Notas de dibujo:
- **Cordel de la pizarra:** dos líneas de 1 px desde PX + 60 y PX + W − 60 hasta el clavo, en `0x8A6A3A`, con un píxel `0xB08850` cada 3.
- **Colores de tiza:** blanco `0xE8EBE6`, apagado `0xA8AEA6`, verde `0x7CC884`, rojo `0xCF7D6C`.

### `gui/sprites/paper/`

| Sprite | Tamaño | Nine-slice | Uso |
|---|---|---|---|
| `sheet` | 26×26 | 4 / 4 / 6 / 6 | hoja suelta en la mano (carta, contrato), con sombra |
| `certificate` | 32×32 | 10 / 10 / 12 / 12 | pergamino con orla dorada (licencia) |
| `wax_seal`, `wax_seal_small` | 19×19, 13×13 | no | lacre rojo |
| `gold_seal` | 25×42 | no | sello de oro con dos cintas rojas (licencia); las cintas cuelgan |
| `mark_x` | 9×9 | no | la firma del aldeano (una X a tinta) |

**Firma de la empresa:** la dibuja el código como una línea ondulada de 1 px en `0x2C3A6A` sobre la raya de firmar, `0x8A7A5A`.

## Pantallas de la tienda

### Mostrador (`CounterScreen`)
- Panel de 300×196 (`panel_counter`), con `awning` encima y `sign` con el nombre de la empresa o de la tienda.
- **Izquierda:** `receipt` de 138 de ancho con la página de ayer.
  - Cabecera: "Ayer", y el día a la derecha.
  - Una línea por producto vendido: icono del objeto, nombre, "xN" e importe en verde.
  - Línea de puntos y el total.
  - "N clientes".
  - Los comentarios de los clientes: cara del aldeano (8×10) y una etiqueta con la frase, verde si es buena y roja si es mala. Si no caben, se pasa con la rueda.
- **Derecha:** tarjetas `paper` de 22 de alto.
  - Local: icono de puesto o de parcela y "% que pasa".
  - Presencia de hoy: reloj y barra dorada.
  - "Vende": iconos de los sectores.
  - Las notas de los proveedores, clavadas con `pin`.
- **Abajo a la derecha:** botón "Libro de caja" en `button_spruce`. Abre `CashBookScreen` si el dueño tiene el libro; si no, lo entrega, como ya propone Claude Code en el mostrador.
- **Estados especiales:**
  - **Sin sector elegido:** el ticket pasa a ser la elección de sector, con las mismas tarjetas de sector que la gestoría y el botón dorado "Abrir tienda".
  - **Sin aldea, sin alta o fuera de suelo propio:** el ticket muestra un solo aviso grande con su icono (campana, licencia o mojón) y la frase que ya existe (`counter.no_village`, `register_first`, `no_premises`).
- **Datos:** hoy `CounterPayload` lleva líneas de texto montadas. Hacen falta como datos:
  - lista de vendidos (objeto, unidades, céntimos), total, clientes y comentarios (profesión del aldeano, clave del texto, bueno o malo);
  - local (tipo y %), presencia (0–100), sectores y notas de proveedor (objeto, unidades, entregado o fallado);
  - el estado especial.

  Las líneas actuales pueden seguir para los tooltips.

### Caja (`TillScreen`)
- Panel de 190×120 (`panel_till`) con `banner` "Caja" y `till_pull` asomando por debajo, centrado.
- **Izquierda:** un `compartment` de 56×40 con esmeraldas dibujadas como objetos: una por cada 10, hasta 6, colocadas a mano en posiciones fijas que no se tocan.
- **Derecha:**
  - "Tienes" y el total a doble tamaño en `0xAEF0B8` con sombra.
  - Una nota `paper` con "Apuntado: 0,NN", los céntimos que no llegan a una esmeralda.
- **Botón dorado:** "Sacar N", con la esmeralda; desactivado si N = 0.
- **Datos:** ya está todo en `TillPayload`.

### Pizarra (`BoardScreen`)
- Panel de 300×190 (`panel_board`) colgado de `nail` con el cordel, y `board_ledge` debajo con dos `chalk_piece`.
- Título "PRECIOS" a tiza con subrayado de puntos. Cabeceras apagadas: "lonja" y "almacén".
- Una fila de 26 de alto por producto:
  - icono y nombre en tiza blanca;
  - `chalk_box` de 44×18 con la esmeralda pequeña y el `EditBox` sin borde dentro (`setBordered(false)`), que pasa a `chalk_box_focused` mientras se escribe;
  - a su derecha, la flecha:
    - `chalk_up` si el precio supera la lonja en más del 20 %;
    - `chalk_down` si está por debajo de la lonja;
    - `chalk_ok` si está entre medias;
  - la lonja en tiza apagada;
  - el almacén con el icono del bloque y las unidades (0 en rojo).
- **Caja vacía:** ese producto no se vende. Tooltip con `board.empty_row` (nuevo: "No se vende").
- **Muchos productos:** se pasa con la rueda.
- **Botones sobre la repisa:** "Cancelar" (`button_spruce`) y "Guardar" (dorado).
- **Datos:** ya está todo en `BoardPayload`.

### Almacén (`StoreroomBlockEntity`, hoy `ChestMenu`)
- Sigue siendo un contenedor de 27 huecos con el inventario del jugador, en el gris de vanilla, como Farmer's Delight.
- Hace falta su propio `MenuType` y `AbstractContainerScreen`, para dibujar `crate_lid` encima (con una etiqueta `paper` con el nombre) y los puntos de frescura.
- Línea bajo la tapa: "Sale primero lo más viejo".
- **Punto de frescura** en la esquina de arriba a la izquierda de cada montón de algo que caduca:

  | Punto | Le quedan |
  |---|---|
  | verde | más de la mitad de su vida |
  | amarillo | 2 días o menos |
  | rojo | caduca hoy |

  Lo que no caduca no lleva punto.
- **Tooltip:** una línea más, "Caduca en N días" o "Caduca hoy".
- **Datos:** los días que le quedan a cada hueco. Si la caducidad vive en el núcleo por lotes y no en el `ItemStack`, se sincroniza con un `DataSlot` por hueco o con un paquete al abrir.

## Pantallas de los papeles
Se abren al usar el objeto (clic derecho). El papel sale centrado sobre el mundo oscurecido, sin mesa, como el libro de vanilla. Esc cierra. "Doblar" o "Cerrar" en `button_oak` debajo del papel.

### Carta de presentación (`introduction_letter`): nueva
- `sheet` de 220×196.
- **Membrete:** icono de licencia, "Gestoría" o "Ayuntamiento" y la posición de la campana en gris; el día a la derecha. Línea de puntos debajo.
- **Cuerpo corto,** en es, ca y en: "Al banco de la aldea:" / "Le presento a" / **nombre de la empresa en azul** `0x1D4A8A` / "empresa dada de alta en esta gestoría." / "Puede abrirle cuenta."
- "Atentamente,", firma, cara del gestor (o del alcalde) y su nombre de oficio.
- `wax_seal` abajo a la derecha.
- Dos pliegues: líneas de puntos de 1 px a 1/3 y 2/3 de la altura (la carta estuvo doblada en tres).
- **Datos:** nombre de la empresa (ya en el objeto), y además, al crearla, día, oficina (gestoría o ayuntamiento) y posición de la campana. Abrir no cambia nada.

### Contrato de suministro (`supply_contract`): nueva
- `sheet` de 220×196 con el título "Contrato de suministro" y `wax_seal_small` arriba a la derecha.
- **Franja dibujada del trato:** cara del aldeano proveedor (16×20) → objeto con "xN / día" → bloque mostrador.
- **Líneas con puntos de relleno:** Proveedor (oficio), Desde, Hasta, Precio / sem, Se paga (por el banco).
- **Dos firmas:** "La empresa" (línea ondulada) y "El granjero" (u otro oficio) con `mark_x`.
- **Contrato rescindido o con el proveedor desaparecido:** el papel se ve más apagado y lleva una línea diagonal roja de esquina a esquina.
- **Datos:** ya están casi todos en el objeto (`good`, `units`, `trade`, `from`, `to`). Falta el precio semanal; si no se guarda en el papel, se pide al servidor al abrir.

### Licencia: nueva
- **Ojo:** hoy no hay objeto licencia, solo la textura `item/licence.png`. **Propuesta de Daemon:** que la gestoría entregue el papel al dar de alta o al añadir un sector. Puede usarse para enseñarla, pero lo que vale está en el servidor, como los otros papeles.

  **Que Marc decida si existe como objeto.** Si no, esta pantalla se abre desde la sección Licencias de la gestoría.
- `certificate` de 240×170.
- "LICENCIA" en `0x6E3410`, el objeto del sector a 32×32 en el centro, "Sector: X", "a nombre de" y la empresa en azul.
- Tasa / sem. y Estado: "al día" en verde, "suspendida" en rojo.
- `gold_seal` abajo a la derecha, con las cintas colgando por fuera del borde inferior.
- Botón "Cerrar" abajo a la izquierda, dentro de la orla.

### Libreta (`bankbook`): rehacer
- **Hoy:** `BankService.showBankbook` abre la pantalla con el libro del banco.
- **Ahora:** la libreta sola en la mano, la misma libreta abierta que en el banco pero sin mesa ni hoja de ingreso, 240×160 con `book_cover_leather_g` y dos `page`.
  - **Marcapáginas:** Cuenta y Préstamo.
  - **Página izquierda:** empresa en azul, "Cuenta en el banco", saldo grande, préstamo activo y recibos domiciliados (icono y a quién).
  - **Página derecha:** movimientos con día, concepto corto e importe, y "1/3" arriba. Los botones de madera `<` `>` en la esquina de abajo pasan páginas; también la rueda y las flechas, como `CashBookScreen`.
- **Libreta antigua** (la cuenta ya tiene otra más nueva): las páginas se ven apagadas y la izquierda dice "Libreta anulada". La que vale es la más nueva.

### Libro de caja (`CashBookScreen`)
Ya existe y sigue el estilo. Solo hay que comprobar que usa `book_cover_leather_r` y los mismos colores de texto.

## Comprobar
- Añadir las 8 pantallas a `GuiPreview` con datos de ejemplo y revisar las capturas a escala 2, 3 y 4, en es, ca y en. Todo texto cabe o se recorta con "…".
- Las pruebas de juego siguen pasando, y no cambia la lógica de la tienda.
