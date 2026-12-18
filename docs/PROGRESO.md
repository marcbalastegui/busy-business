# Progreso

## Estado (11 dic 2026)
- Diseño de la fase 1 cerrado salvo las cifras (ver `DESIGN.md`).
- Repo `github.com/marcbalastegui/busy-business` creado (público, MIT).
- **Primer núcleo en `core/`** (Java 21 puro): catálogo de productos y profesiones, aldeanos con bolsa y despensa, demanda por profesión con saturación, lonja, tienda (almacén, mostrador, caja, vacaciones, página del día) y **simulador** con 5 escenarios. 11 pruebas automáticas, todas en verde.
- **Capa NeoForge mínima en `neoforge/`** (NeoForge 21.1.268 para Minecraft 1.21.1, ModDevGradle 2.0.150): el mod `busybusiness` carga, lleva el núcleo dentro de su jar (jar-in-jar) y tiene el comando de depuración `/busybusiness simulate`, que pasa el simulador y resume cada escenario en el chat (textos en es, ca y en).
- **Reputación y gasto de los aldeanos** (`DESIGN.md` 4.2b) en el núcleo: opinión de cada aldeano sobre cada tienda (habituales, desconfianza, boicot), impuesto vecinal con tesorería y obras, y colchón con caprichos. El simulador tiene ahora un **barrido de precios** (x0,8 a x3,0, 60 días, 5 semillas) y una tabla de estabilidad de la bolsa. 24 pruebas, todas en verde.
- **Banco en el núcleo** (`core/bank`, `DESIGN.md` 4.5): cuenta con libreta, recibos domiciliados con recargo y reintentos, préstamos con y sin garantía (interés plano, cuota semanal, devolución anticipada), impago en tres escalones hasta el embargo, historial por banco y registro de morosos compartido con retraso por distancia. El simulador tiene 3 escenarios de una panadería que vive del banco. 46 pruebas, todas en verde.
- **Proveedores de la aldea en el núcleo** (`core/supply`, `DESIGN.md` 4.8): tabla de producción por profesión, contratos con un aldeano concreto, entrega diaria con fiabilidad e indemnización, recibo semanal por el banco que paga al productor, suspensión por impago, rescisión y registro de morosos. La panadería de los escenarios con banco compra ya el pan a los granjeros con contratos. 60 pruebas, todas en verde.
- **Caducidad, cantidades con decimales y autoconsumo** (decididos el 11 dic): el pan caduca a los 4 días y el almacén vende primero lo más viejo; los contratos admiten cantidades como 0,5 al día; los productores se abastecen solos. Los escenarios entregan ahora 14 panes al día (la aldea compra unos 11). 67 pruebas, todas en verde.
- **Libro de caja en el núcleo** (`core/cashbook`, `DESIGN.md` 4.9): página diaria sin y con contable, comentarios de clientes agrupados, avisos del banco y de los proveedores, resumen semanal y límite de 28 páginas. El banco apunta ya los recargos en una línea aparte. El simulador imprime la semana 2 del libro de la panadería, con contable y sin él. 78 pruebas, todas en verde.
- **Empleados en el núcleo** (`core/staff`, `DESIGN.md` 4.10): contratación de aldeanos sin oficio, sueldos semanales por el banco, despido, el empleado que se va si no cobra, dependiente (asistencia al mostrador), recaudador con viajes y asaltos por distancia, y contable. Nueva profesión `minecraft:none` (aldeano sin trabajo). El simulador tiene 6 escenarios de empleados. 94 pruebas, todas en verde.
- **Terreno y ayuntamiento en el núcleo** (`core/land`, `DESIGN.md` 4.6 y 4.7): parcelas con zonas y precio por tamaño de aldea, puestos de alquiler en la plaza, impuesto semanal, impago por escalones, hipoteca con la parcela, embargo y reventa. Lo cobrado va a la tesorería. La panadería de los escenarios está ahora en un puesto alquilado al ayuntamiento. El simulador tiene 6 escenarios de terreno a 120 días. 112 pruebas, todas en verde.
- **Gestoría en el núcleo** (`core/company`, `DESIGN.md` 3): alta de empresas con nombre único, licencias por sector con tasa semanal y suspensión por impago, subvención desde la tesorería con su condición, trámites con comisión (al instante en la gestoría, 2 días en el ayuntamiento), carta de presentación y hoja de trámites. Las tiendas venden ahora todos los sectores con licencia de su empresa, y la tesorería empieza en 50. El simulador tiene 5 escenarios de gestoría. 125 pruebas, todas en verde.
- **La tienda en el juego** (`neoforge/`, `DESIGN.md` 4.4): mostrador, almacén, caja y pizarra de precios con receta y texturas de Minecraft prestadas; la aldea de la campana más cercana con sus aldeanos de verdad; el día al amanecer con hasta 7 días de recuperación; la presencia del dueño; la caja que lleva la cuenta por escrito; la página de ayer en el mostrador; todo guardado con el mundo. Comandos `/busybusiness day` y `/busybusiness village`. En el núcleo, guardar y cargar aldea y tienda (`core/save`). 129 pruebas del núcleo y 1 prueba de juego, todas en verde.
- **Todos los oficios de Minecraft** en el núcleo (`DESIGN.md` 4.1): carnicero, cartógrafo, clérigo, pescador, flechero, peletero, albañil y herrero de armas, con 5 productos nuevos de materiales. `/busybusiness village` enseña el oficio real de cada aldeano. Escenario nuevo del simulador con una aldea como las de Minecraft. 132 pruebas del núcleo y 1 de juego, todas en verde.
- **La gestoría en el juego** (`neoforge/`, `DESIGN.md` 3): mesa de gestoría con receta, oficio de gestor (textura provisional), pantalla de la gestoría con alta, licencias, subvención, hoja de trámites y añadir sector. Las tiendas pertenecen ahora a la empresa del jugador en esa aldea. Empresas y nombres se guardan con el mundo. Herreros recortados a carbón 2 y hierro 0,5. 133 pruebas del núcleo y 2 de juego, todas en verde.
- **El banco en el juego** (`neoforge/`, `DESIGN.md` 4.5): mesa del banquero con receta, oficio de banquero, cuenta de la empresa con libreta (objeto) y carta de presentación (objeto), ingresar, sacar, préstamo sin garantía y devolución, libreta nueva. La subvención y las licencias ya se cobran; añadir sector funciona. Banco, recibos, registro de morosos y lo que cobra el ayuntamiento se guardan con el mundo. 134 pruebas del núcleo y 3 de juego, todas en verde.
- **El ayuntamiento y el terreno en el juego** (`neoforge/`, `DESIGN.md` 4.6 y 4.7): mesa del ayuntamiento con receta y oficio de alcalde; mojones; puestos donde está el mostrador; compra de parcelas entre cuatro mojones (sin camas, bloques de trabajo ni campana dentro); dejar puesto y revender; el mostrador solo vende en suelo propio o alquilado; hipoteca en el banco; embargos al amanecer; el ayuntamiento como gestoría donde no hay gestor (trámites en 2 días, guardados con el mundo). En el núcleo, puesto en el sitio que se pide y guardado del terreno y de los trámites pendientes. 136 pruebas del núcleo y 5 de juego, todas en verde.
- **Los proveedores en el juego** (`neoforge/`, `DESIGN.md` 4.8): botón "Proveedores" en la gestoría (y en el alcalde que hace de gestoría); firmar con un aldeano para un mostrador; copia en papel del contrato; entrega al amanecer en los almacenes (lo que no cabe no se entrega ni se cobra); notas de los proveedores en la pantalla del mostrador; preaviso; recibos en la libreta; todo se guarda con el mundo. En el núcleo, guardado de los contratos, almacén lleno y proveedor que desaparece. 140 pruebas del núcleo y 6 de juego (cada una en su tanda, para que las aldeas de prueba no se cuenten los aldeanos entre sí), todas en verde.
- **Interfaces nuevas de las oficinas** (`docs/GUI_OFICINAS.md`, "la mesa es la interfaz"): banco, gestoría (con los proveedores como marcapáginas) y ayuntamiento con su plano, hechos con los sprites de `gui/sprites/office/`. Se han ampliado los paquetes de red con los datos que pide el documento; la lógica de los servicios no cambia. Decisiones de Marc del 13 dic sobre lo que no encajaba con los datos:
  - **Plano "fiel a los datos"**: las zonas son círculos alrededor de la campana (el núcleo mide la distancia en línea recta), camas y bloques de trabajo son puntos, y la sección Puestos enseña tus mostradores sin local y tus puestos alquilados.
  - **Marcapáginas** en la gestoría: Trámites y Proveedores; donde el ayuntamiento hace de gestoría, un tercero que vuelve al ayuntamiento (y el ayuntamiento tiene uno a la gestoría).
  - **Confianza en esmeraldas**: buena 5, normal 3, mala 1, moroso 0 (**cifras provisionales**, propuesta de Claude); el nombre de la calificación en el tooltip.
  - **Pistas de la hoja de trámites** (`checklist.how.*`): una frase por paso en es, ca y en. **Propuesta de Claude**: Marc puede cambiar los textos.
  - **Sin nombre de aldea**: las maquetas ponen "Villaverde", pero las aldeas no tienen nombre. El cartel pone "Banco", "Gestoría" o "Ayuntamiento" y la posición de la campana va en el tooltip. Si Marc quiere nombres de aldea, es una decisión nueva.
- **Vista previa de las interfaces** (`.\gradlew.bat :neoforge:runGuiPreview`): abre el juego sin mundo, enseña cada pantalla con datos de ejemplo en es, ca y en, a escala 2, 3 y 4, guarda las capturas en `neoforge/run-preview/screenshots/` y se cierra. Solo para desarrollo: el mod normal no la usa.
- **Empleados y libro de caja en el juego** (`neoforge/`, `DESIGN.md` 4.9 y 4.10, aprobado por Marc el 13 dic): marcapáginas "Personal" en la gestoría (y en el alcalde que hace de gestoría) con tus empleados (despedir, días del recaudador) y la hoja para contratar dependiente, recaudador o contable entre los aldeanos sin oficio, como trámite con comisión. El contratado lleva un nombre visible ("Dependiente · Empresa") y no coge oficio mientras trabaje. Con dependiente la tienda abre todo el día; el recaudador va del mostrador a la mesa del banquero (sin mesa no va); los sueldos se cobran cada semana de la cuenta y el empleado que no cobra se va. El libro de caja es un objeto (uno por empresa, guardado en el servidor) con dos páginas abiertas, flechas, rueda y teclas; el mostrador lo da al dueño si no lo lleva (**propuesta de Claude**). Personal y libros se guardan con el mundo. 147 pruebas del núcleo y 9 de juego, todas en verde.
  - **Arreglado al probarlo**: el día que el contable se iba, la página salía ya sin contable y el libro nunca decía por qué. Ahora esa noche la página sale completa (**propuesta de Claude**, `DESIGN.md` 4.10).
- **El día de la aldea sin trampas** (`DESIGN.md` 4.4, 13 dic): al volver se viven todos los días perdidos (antes, 7 como mucho), por tandas de 28; una aldea con tu empresa vive también con solo la campana cargada; los aldeanos solo se cuentan con la campana cargada; un mostrador descargado vende y recibe en sus cuentas y su almacén se pone al día al volver (antes se duplicaba el género). 147 pruebas del núcleo y 12 de juego, todas en verde.
- **La casa de las oficinas en las aldeas** (`DESIGN.md` 4.11, 13 dic): un edificio de 9×9 con las mesas de gestoría, ayuntamiento y banco, y un gestor, un alcalde y un banquero dentro. Sale una vez en cada aldea nueva (no en las zombi), cerca de la plaza. La plantilla la hace `tools/office_building.py` (Python sin dependencias; `--preview` dibuja cada capa en `art/borradores/office/`). Se mete en las aldeas con dos mixins (`neoforge/.../mixin/`), los primeros del mod. 147 pruebas del núcleo y 14 de juego, todas en verde.
- **Los mojones enseñan el terreno** (`DESIGN.md` 4.7, 13 dic): con un mojón en la mano, polvo verde o rojo en el borde de cada rectángulo y el motivo encima de la barra (`world/StoneMarks.java`). 15 pruebas de juego.
- Todas las cifras (`DefaultCatalog`, `Tuning`, `BankTuning`, `SupplyTuning`) son **provisionales**.

## Comandos (PowerShell, en la carpeta del repo)
- Pruebas: `.\gradlew.bat :core:test`
- Simulador: `.\gradlew.bat :core:simulate`
- Compilar el mod: `.\gradlew.bat :neoforge:build` (el jar sale en `neoforge/build/libs/`)
- Abrir el juego de desarrollo: `.\gradlew.bat :neoforge:runClient`
- Pruebas de juego sin abrir ventana: `.\gradlew.bat :neoforge:runGameTestServer`. Monta un mundo con campana, aldeanos, oficinas y tiendas y pasa días. Debe acabar con `All 32 required tests passed :)`. Si una falla, la de la panadería o la de la cola pueden fallar también (estorban los aldeanos que deja la otra): arregla primero la otra.
- Vista previa de las pantallas: `.\gradlew.bat :neoforge:runGuiPreview` (288 capturas en `neoforge/run-preview/screenshots/`).

## Entorno (comprobado el 11 dic)
- JDK 21 (Temurin 21.0.13.1) descomprimido en `D:\Marc Data\02 Programas\JDK\...\jdk-21.0.13.1+2`, en el `PATH` y en `JAVA_HOME` (variable de usuario). Gradle 8.14.3 por el wrapper.
- **Portátil** (comprobado el 15 dic): JDK 21 (Temurin 21.0.13.1) instalado con `winget` en `C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot`, con `JAVA_HOME` de sistema. Repo en `C:\Users\Propietario\Proyectos\busy-business`. Desde la sesión de Claude Code, Gradle falla con "Unable to establish loopback connection"; en la terminal del panel funciona.
- Si una terminal no ve `JAVA_HOME`, es que se abrió antes de configurarlo: ciérrala y abre otra.

## Lo que ha encontrado el simulador
1. **Arreglado (11 dic)**: con la lonja hundida por pan sin vender, los aldeanos morían de hambre con la bolsa llena porque el pan "les parecía caro". Ahora el precio máximo se ancla al mayor entre la lonja y el valor base, y el hambre sube lo que están dispuestos a pagar.
2. **Arreglado (11 dic): abusar del precio ya no sale rentable.** En 60 días, el precio más rentable es x1,25 (241 de beneficio, reputación +53). x1,5 da 177, x2,5 da 40 y x3,0 da 72, todos con la reputación hundida (-60) y aldeanos con hambre. En 30 días, x2,5 empata con el precio justo (60 contra 60,5): el castigo tarda unas dos semanas en notarse.
3. **Arreglado (11 dic): la bolsa se estabiliza.** Sube los primeros 20-25 días y se queda entre 11 y 14 esmeraldas (antes llegaba a 25-40 en 30 días). Entre el día 30 y el 60 casi no se mueve.
4. **Arreglado (11 dic): el simulador no daba siempre lo mismo.** La población se guardaba en un `Map.of`, que cambia de orden cada vez que arranca Java. Ahora se recorre en orden alfabético y los resultados son idénticos en cada ejecución.

## Ojo con esto (visto en el simulador, sin decidir)
- **Oficios que el núcleo no conoce** (clérigo, flechero, pescador, carnicero, cartógrafo, peletero, albañil, armero de armas): de momento cuentan como aldeanos sin oficio (solo comen pan). Propuesta de Claude, pendiente de que Marc decida sus necesidades.
- **Probado por Marc en el juego el 12 dic**: mostrador, almacén, pizarra, caja, página del día con presencia y comentarios, y guardar y volver a entrar. Todo bien.
- En la aldea de prueba de Marc, 7 de 8 aldeanos salieron como `minecraft:none`. Ya están todos los oficios de Minecraft: hay que volver a mirarlo con `/busybusiness village`.
- **Aldea como las de Minecraft (12 aldeanos de 11 oficios), 60 días**: una tienda de materiales a precio base gana 141,45 (1.583 unidades, sobre todo carbón 608 y papel 370); a x1,25 gana 212,13. La bolsa media se queda en 9,50 con ella y en 14,36 sin ella: estable en los dos casos. Nadie pasa hambre.
- **Arreglado (12 dic): los herreros gastaban más de lo que ganaban.** Con carbón 2 y hierro 0,5 gastan 1,50 al día y ganan 1,80. En la aldea como las de Minecraft se venden ya 59 lingotes de 60. Los escenarios de la panadería no cambian.
- **Se guardan desde el 13 dic** el banco, el registro de morosos, los recibos, el terreno (parcelas y puestos con su tienda) y los trámites pendientes del ayuntamiento (como texto JSON dentro del guardado del mundo).
- **Arreglado (13 dic): una aldea solo vivía sus días con un mostrador cargado** y, al volver, como mucho 7. Ahora vive también con la campana cargada si tienes empresa, y se viven todos los días perdidos.
- Al ordenar un almacén que no tiene sitio para lo entregado, el género se junta en pilas llenas; un objeto con nombre propio pierde el nombre. Es raro (solo pasa si el almacén estaba casi lleno con pilas a medias).
- **La textura del gestor es provisional** (abrigo oscuro, cuello blanco y visera verde, hecha por Claude). Pendiente de que Marc la dibuje.
- Si al volver a una aldea los aldeanos tardan en cargar, el recuento puede no verlos ese día. Hacen falta 3 días seguidos sin verlos para olvidarlos.
- **El banco suele cobrar antes que el proveedor** (decidido el 11 dic: se cobra por orden de vencimiento, sin prioridades). Desde que existen los proveedores, no pagarles ya tiene castigo: dejan de servir, te apuntan en el registro y el banco deja de prestarte sin garantía (escenario "Banco 3").
- **Arreglado (11 dic): el género ya caduca.** Comprar de más cuesta: comprando el doble, la panadería acaba con 9,19 y apuntada en el registro, frente a 84,05 a precio justo. Con granjeros poco fiables acaba con 77,71. Si te pasas pidiendo, un proveedor que falla sigue ayudando algo (te recorta el exceso), pero nunca se gana más que pidiendo bien a uno fiable (hay una prueba para eso).
- **Arreglado (11 dic): herramientas contratables** con cantidades decimales.
- **Arreglado (11 dic): los granjeros comen su pan.** Sin tienda pasan hambre 11 de 16 aldeanos, no 16.
- **Arreglado (11 dic): el boca a boca protegía al que abusa.** Con el autoconsumo, los granjeros (que no compran pan) diluían la reputación y x1,5 volvía a ser lo más rentable. Ahora la reputación y el boca a boca solo cuentan a los clientes de la tienda (confirmado por Marc el 11 dic, `DESIGN.md` 4.2b). El barrido vuelve a dar x1,25 como precio más rentable.
- **La panadería del escenario justo compra más de lo que vende** (14 panes al día y vende 11): el libro lo muestra, el almacén crece 3 panes al día. Con el pan caducando, ese exceso acabará tirándose. Es una cifra del escenario, no de la economía.
- **Suelo al triple (decidido el 11 dic): ahora el puesto es el primer paso.** Un 8×8 en el centro cuesta 96 y no se puede pagar al empezar (subvención y préstamo suman 50). En 180 días: quedarse en el puesto, patrimonio 197,05; empezar en el puesto y comprar el centro en cuanto se puede (día 91, dejando 30 de colchón), 252,46. Incluso valorando la parcela a lo que pagaría el ayuntamiento (72), comprar gana. Antes, a 0,50 por bloque, comprar el primer día ganaba de calle.
- **Las afueras no compensan para una panadería**: 148,75 de patrimonio con 14 panes al día y 33,08 con 7, frente a 197,05 en el puesto.
- **Dejar de pagar sale caro**: quien vacía la cuenta desde el día 30 pierde la parcela de las afueras el día 49.
- **La gestoría cuesta unas 10,50 en 60 días** (8 de licencia, el resto comisiones). Neto al acabar (saldo menos lo que se debe): sin gestoría 67,25; con gestoría 56,77.
- **Cerrar pronto sale muy caro**: quien deja el puesto el día 15 devuelve la subvención y acaba en -0,94.
- **Sin gestoría (el ayuntamiento)**, neto 43,97. Con granjeros perfectamente fiables la diferencia con la gestoría es de 6,50 y se explica por los 2 días sin vender, la comisión más alta y el préstamo más pequeño (que ahorra intereses); el resto era suerte con las entregas.
- **Un segundo sector no compensa en 60 días** para una panadería que vende azadas: neto 39,18 frente a 56,77. El alta de 15 y la segunda tasa pesan más que el margen de unas pocas azadas.
- **Los empleados se comen buena parte del margen de la panadería.** En 60 días: con el jugador en el mostrador, saldo final 84,05; fuera y con los tres empleados, 27,70 (sueldos pagados: 54,00). Sale a cuenta, pero justo: con una tienda de un solo producto en una aldea de 16, contratar a los tres es casi el límite.
- **Sin recaudador no hay negocio sin el jugador.** Con solo dependiente, la caja acumula 92,50 que nunca llegan al banco, fallan los recibos, los granjeros dejan de servir y el banco embarga el día 35. Fuera y sin nadie, lo mismo sin vender un pan.
- **El banco lejos sale caro.** A 600 bloques (10 % de asalto por viaje), en 60 días asaltaron 3 veces al recaudador (49,50 perdidos), fallaron 9 recibos y el saldo acabó en 0,09.
- **Medio día en el mostrador** vende un 18 % menos (540 frente a 662 panes) y el saldo cae a 17,93: el pan que llega sin venderse se echa a perder.
- **En 30 días, abusar empata con el precio justo** (39 contra 40 en el escenario 2). A 60 días el abuso pierde con claridad (barrido) y a 120 días la panadería que abusa se queda sin dinero (escenario "Banco 2").
- Los conceptos de la libreta son claves de traducción (`bank.entry.rent`...): faltan los textos en es, ca y en cuando el banco llegue al juego.
- La tesorería llega a su reserva (50) en pocos días y a partir de ahí todo el impuesto se va en obras. Cuando las obras tengan efecto en el juego habrá que equilibrarlo.
- En el escenario 1 la tienda recibe 20 panes al día y vende 16: el almacén se llena y la lonja baja a 0,28. Es cosa del escenario (entrega fija), no de la economía.

## Texturas pendientes de conectar (13 dic, Daemon; actualizado por Claude Code)
Ya están en `assets/busybusiness/textures/`.
- **Conectadas (13 dic)**: mostrador, almacén y caja miran a quien los pone (frente con `orientable_with_bottom`, 4 giros). La pizarra es un panel de 2 píxeles de grueso pegado al fondo de su bloque, con la pizarra hacia delante. Ropa del gestor (la de Marc sustituye a la provisional). Los bloques puestos antes de este cambio miran al norte.
- **Conectadas con el banco (13 dic)**: mesa del banquero (`bank_desk_*`), ropa `banker.png`, objetos `bankbook` e `introduction_letter`.
- **Conectado con el terreno (13 dic)**: mojón (`boundary_stone_*`), como un poste de 8×12 píxeles.
- **Conectada (13 dic, Daemon)**: mesa del ayuntamiento. Su modelo usaba texturas de Minecraft (atril y roble oscuro); ahora usa `town_hall_desk_top`, `_side` y `_bottom`. La ropa del alcalde (`mayor.png`) ya es la definitiva.
- **Versión 2 de todas las texturas (13 dic, Daemon)**: rehechas siguiendo Farmer's Delight, Abnormals y los bloques nuevos de vanilla (marcos de la misma madera, biselado, materiales recoloreados de vanilla, sombras de lo que está encima). Hoja en `art/borradores/texturas_v2.png`. El mojón está dibujado para la ventana de su modelo (x 4..11, y 4..15).
- **Conectado con los proveedores (13 dic)**: `supply_contract`.
- **Con sus pasos**: `licence`, `cash_book`.
- Ropa de gestor y banquero: Marc tiene que comprobarla en el juego (se hizo sobre el mapa UV sin verla en 3D).
- Todas son **borradores**: Marc las retocará en Aseprite.

## Paso EN CURSO: pantallas de la tienda y de los papeles (13 y 14 dic), acabado, pendiente de prueba
Encargo de Marc: `docs/GUI_TIENDA_Y_PAPELES.md` con las maquetas de `docs/gui/`, por tandas, sin tocar la lógica de la tienda ni de los servicios. Textos en es, ca y en; cada pantalla en `GuiPreview`, capturas revisadas a escala 2, 3 y 4 en los tres idiomas; `:core:test`, `:neoforge:build` y pruebas de juego en verde.
1. **Hecho**: caja (`TillScreen`) y pizarra (`BoardScreen`), con los sprites de `shop/`. Botón de abeto nuevo en `OfficeUi.Wood.SPRUCE`. Capturas `till`, `till_empty`, `board`, `board_long`.
2. **Hecho**: mostrador (`CounterScreen`). `CounterPayload` lleva ya los datos (ventas, comentarios con la profesión, local, presencia, sectores, notas de proveedor como datos en `ShopEntry.supplyCards`) y las líneas de texto para los tooltips. Botón "Libro de caja" (acción `OPEN_BOOK`: lo entrega si no lo llevas y lo abre). Sin suelo propio, el ticket enseña el aviso con el mojón. La libreta usa de momento el modo de solo texto (`CounterPayload.text`) hasta el punto 4. "N clientes": Marc decidió el 13 dic contarlos; el núcleo apunta en `ShopDayLedger` cada aldeano distinto que pasa por la tienda (compre o no) y va en `PageData.customers`. Tampoco existe ya el estado "sin sector elegido" (la tienda coge el sector de la licencia), así que no se ha hecho.
3. **Hecho**: almacén con su propio menú (`StoreroomMenu`, `ModContent.STOREROOM_MENU`) y pantalla (`StoreroomScreen`, registrada en `client/ClientSetup`): tapa con etiqueta, "Sale primero lo más viejo", puntos de frescura y "Caduca en N días" en el tooltip. La caducidad vive en el núcleo por lotes (`Shop.batchesOf`): al abrir, el servidor manda los lotes de cada producto y cuántas unidades hay en los almacenes que se vacían antes; la pantalla reparte los lotes por los huecos en orden (los primeros huecos se venden antes) y cada punto es el de la unidad más vieja del montón. Lo metido desde la última cuenta sale como nuevo. Verde con más de la mitad de su vida; amarillo con 2 días o menos o con la mitad o menos; rojo si caduca esta noche.
4. **Hecho**: los tres papeles abren su pantalla al usarlos.
   - **Libreta** (`BankbookScreen`, datos en `BankbookPayload` desde `BankService.showBankbook`): libro verde de 240×160 con marcapáginas Cuenta (saldo, préstamo, recibos domiciliados con su icono: proveedores, licencias, puesto o parcela, sueldos) y Préstamo (lo que queda, cuota, semanas, hipotecas y recibos por pagar, con las líneas en el tooltip). A la derecha, los movimientos del más nuevo al más viejo, 7 por página, con flechas, rueda y teclas. **Libreta anulada**: cada libreta lleva un número (`serial`) y `ShopWorld.bankbooks` guarda el último de cada empresa; una más vieja sale apagada con el sello "Libreta anulada". Las libretas de antes no llevan número y valen hasta que se pida otra.
   - **Carta de presentación** (`LetterScreen`): se abre en el cliente con lo que lleva el papel. Al crearla se guardan ahora el día, la oficina (gestoría o ayuntamiento) y la campana; las cartas viejas salen sin membrete de día ni campana.
   - **Contrato de suministro** (`ContractScreen`, `ContractPayload` desde `SupplyService.showContract`): el servidor busca el contrato y manda el precio por semana (precio de lonja de hoy × unidades al día × 7, como orientación) y si sigue en vigor. Terminado, rescindido o con el proveedor desaparecido: papel apagado, línea roja de esquina a esquina y el motivo. Un contrato que ninguna aldea conoce enseña lo que dice el papel, como terminado.
   - Objeto nuevo en el código: `item/ReadablePaperItem` (carta y contrato). Capturas `letter`, `letter_town_hall`, `contract`, `contract_gone`, `bankbook`, `bankbook_loan`, `bankbook_void`.
5. **Hecho**: la licencia es un objeto (decidido por Marc el 14 dic). La gestoría la da al darse de alta (con la carta) y al añadir sector; lleva el sector y la campana. Al usarla, el servidor (`AgencyService.showLicence`, `LicencePayload`) dice si la empresa aún la tiene y si está suspendida; la pantalla `LicenceScreen` es el `certificate` de 240×170 con el objeto del sector, "a nombre de", la tasa por semana, el estado (al día en verde; suspendida o "ya no vale" en rojo y el papel apagado), el sello dorado y "Cerrar". Las empresas dadas de alta antes no tienen licencia en papel: solo se da al darse de alta o al añadir sector. En la libreta, el recibo de licencias usa ya su icono. Capturas `licence` y `licence_suspended`.
6. **Hecho**: `CashBookScreen` ya usaba `book_cover_leather_r` y los colores de `OfficeUi` (INK, FAINT, MONEY_IN, RULE). Sin cambios.

**El paso de las pantallas de la tienda y los papeles está acabado**: falta que Marc lo pruebe en el juego.

**Encargo original de este paso** (prompt de Daemon del 13 dic; Marc pide guardarlo el 14 dic. Lo que queda de él son los puntos 5 y 6). Las maquetas están en `docs/gui/`:
- tienda: `Mostrador_GUI.png`, `Caja_GUI.png`, `Pizarra_GUI.png`, `Almacen_GUI.png`;
- papeles: `Carta_GUI.png`, `Contrato_GUI.png`, `Licencia_GUI.png`, `Libreta_GUI.png`.

```
Lee docs/GUI_TIENDA_Y_PAPELES.md y mira las maquetas de docs/gui/ (Mostrador, Caja, Pizarra, Almacen, Carta, Contrato, Licencia, Libreta). Es el mismo lenguaje que docs/GUI_OFICINAS.md: reutiliza OfficeUi y los sprites de office/, y usa los nuevos de gui/sprites/shop/ y gui/sprites/paper/ (blitSprite, nine-slice).

Orden:
1. Caja y pizarra (ya tienen todos los datos).
2. Mostrador (amplía CounterPayload con los datos que pide el documento; las líneas de texto pueden quedar para los tooltips).
3. Almacén con su propio MenuType y pantalla: tapa, puntos de frescura y "Caduca en N días" en el tooltip.
4. Libreta en la mano, carta de presentación y contrato de suministro (los dos papeles abren pantalla al usarlos; guarda en el papel lo que falte al crearlo).
5. La licencia la dejas para el final y me preguntas antes: no existe como objeto y tengo que decidir si lo hay.
6. Revisa que CashBookScreen use los mismos colores de texto.

No cambies la lógica de la tienda ni de los servicios. Textos nuevos en es, ca y en. Añade las 8 pantallas a GuiPreview con datos de ejemplo, saca las capturas y revísalas a escala 2, 3 y 4 en los tres idiomas. Pasa :core:test, :neoforge:build y las pruebas de juego. Si algo del diseño no encaja con los datos reales, pregúntame antes de inventarlo. Al acabar, actualiza docs/PROGRESO.md y dame la lista de qué probar y el mensaje de commit.
```

## Hecho el 14 dic: el libro guía
Pedido por Marc el 13 dic; plan aprobado el 14 dic ("hazla así").
- Objeto **Guía del emprendedor** (`ModContent.GUIDE_BOOK`, `item/GuideBookItem`). El gestor la da gratis al darse de alta (con la carta y la licencia) y, si el dueño de una empresa habla con él sin llevarla encima, le da otra gratis y se lo dice (`AgencyService.guideIfMissing`). Si la guarda en un cofre, se lleva otra: es gratis y no vale nada.
- Pantalla `GuideScreen`: libro de 284×184 como el de caja, índice y "Cómo usar esta guía" en la primera doble página, 7 capítulos que empiezan en página izquierda (Empezar, El banco, La tienda, Proveedores, Ayuntamiento y terreno, Empleados, El libro de caja; 50 conceptos) y glosario de la A a la Z. El índice y el glosario se pulsan; el marcapáginas, Inicio, las flechas y la rueda navegan.
- **Las cifras salen de los ajustes** (`client/GuideContent`, con `CompanyTuning`, `BankTuning`, `LandTuning`, `StaffTuning`, `SupplyTuning`, `Tuning` y la vida del pan del catálogo): si se cambia una cifra, la guía la sigue.
- Textos en `tools/guide_texts.py` (es, ca y en); el script los copia a los idiomas y a `docs/GUIA_TEXTOS.md` para que Marc los revise.
- **Texturas provisionales**: el objeto es el libro de caja teñido de granate y la tapa es `book_cover_cloth_b`. El encargo para dibujarlas está en `docs/PROMPT_TEXTURAS_GUIA.md`.
- Capturas `guide`, `guide_chapter`, `guide_glossary`.

## Hecho el 14 dic: clientes que hacen cola (fase 1, lo visual)
- `world/CustomerVisits`: con la tienda abierta (puesto o parcela, sin vacaciones, con el dueño a 8 bloques o con dependiente) y un jugador a menos de 48 bloques, aldeanos del pueblo (a 32 bloques del mostrador, no empleados) **a los que les falta algo de esa tienda** van andando al mostrador y hacen **cola de 3** delante, en la cara a la que mira.
- **Compran de verdad** (`DESIGN.md` 4.3, decidido por Marc): al llegar, el primero espera 4 s y compra con las mismas reglas que el cálculo diario, pero solo en esa tienda (`Village.visitCounter`). Sale el género del almacén (el bloque también), entra el dinero en la caja, cuenta en la página del día y cambia su opinión. Contento (chispas verdes, "sí" y campanilla) si compra; enfadado (nube y "no") si se va sin algo que quería (caro, sin existencias o tienda de la que desconfía); solo "no" si no le llega el dinero.
- **No compra dos veces**: esa visita es su paso por la tienda ese día, así que el cálculo de la noche ya no le lleva a ella, y lo que compró ya lo tiene en casa. Lo comprado en el mostrador cuenta como demanda para la lonja. Prueba del núcleo: con o sin compras en el mostrador, se vende el mismo pan y entra el mismo dinero.
- Un aldeano que el libro de la aldea aún no conocía (antes de su primer amanecer) entra en él al pasar cerca de la tienda.
- No se guarda a quién se ha atendido hoy: si el servidor se reinicia a mitad del día, un aldeano podría pasar dos veces por la tienda ese día.
- Una alfombra o una losa baja delante del mostrador cuenta como suelo. Si algo tapa el sitio, la cola se acorta.
- Prueba de juego: con la tienda abierta, un cliente llega al mostrador, otro espera detrás y se vende pan (dinero en la caja y pan fuera del almacén). 4 pruebas nuevas del núcleo (153 en total).
- **Arreglo del guardado**: los libros de caja y el banco se guardaban como un solo texto, y en una partida larga pasaban del límite de 64 KB de Minecraft y el mundo no se guardaba. Ahora un texto largo se guarda en trozos; los mundos viejos se leen igual.

## Hecho el 15 dic: el carretero con la mula (fase 1, lo visual)
- `world/Carters`: si hay un jugador a menos de 48 bloques de la tienda al amanecer, las entregas de ese día se quedan **en el carro** (`ShopEntry.onCart`, se guarda con el mundo): son de la tienda en sus libros, pero no están en el almacén. Llega un **carretero** (un comerciante ambulante sin tratos, llamado Carretero / Traginer / Carter) con una **mula de carga atada**, desde unos 18 bloques por el lado de la campana, a la altura de la tienda. Junto al almacén descarga 3 s (partículas del género y ruido de barril), el género entra en el almacén y él se va y desaparece.
- Antes de dejarse ver busca, invisible, un sitio de salida desde el que pueda llegar andando (18, 12, 8 o 5 bloques). Si no encuentra ninguno, si tarda más de 60 s, si se va el jugador, si cae la noche o si muere, el género entra igual, como antes. Nunca se pierde nada.
- Lo que se vende mientras viene se descuenta primero del carro. Hablar con él no hace nada. Si el servidor se reinicia a medio camino, el carretero y la mula no vuelven y el género entra al momento.
- **Sin textura propia**: se ve como el comerciante ambulante de Minecraft. Hacerle un aspecto de carretero es un encargo de texturas aparte.
- Prueba de juego nueva (18 en total): con alguien mirando, el carretero sale, llega al almacén, descarga y el pan está dentro.

## Hecho el 15 dic: arreglos tras la prueba de Marc
- **Vaivén de los clientes**: al llegar a su sitio, la rutina del aldeano lo mandaba a pasear y un segundo después volvía a la cola (dos pasos adelante, dos atrás). Ahora se le sujeta en su sitio cada tick (`CustomerVisits.steer`).
- **Se ve lo que pasa** (`world/Labels`): sobre el cliente que compra flota unos segundos "2 Pan · 1.00 esm." en verde; "Se va sin comprar" en rojo; "No le llega el dinero" en gris. Sobre el almacén, lo que descarga el carretero ("+10 Pan", en dorado). Textos en es, ca y en.
- **Pan nuevo mezclado con el que caduca**: los objetos no llevan fecha; la pantalla del almacén deduce la edad por el orden de los montones, y una entrega añadida a un montón viejo lo hacía parecer todo viejo. Ahora cada vez que se escribe el almacén (y al abrirlo) cada lote va en sus propios montones, del más viejo al más nuevo (`ShopService.layOut`). Las cuentas ya estaban bien: los libros solo tiraban el pan viejo.
- Prueba de juego del carretero ampliada: el pan de ayer y el de hoy quedan en montones separados.

## Hecho el 15 dic: texturas de la guía y encargos de diseño
- **Texturas de la guía** (Daemon): objeto, tapa y marcapáginas en tela ciruela con cantoneras de latón. Conectadas: `book_cover_guide.png.mcmeta` (nine-slice 27×27, bordes 4/4/7/7) y `GuideScreen` usa `book_cover_guide` y `tab_guide`. Capturas revisadas.
- **Encargos de diseño** para Claude Designer: `docs/PROMPT_DISENO_PRODUCTORAS.md` (cuatro edificios, bloques de trabajo, ropa de los trabajadores, logos, lista de contactos y nombres), `docs/PROMPT_DISENO_QUIOSCO.md` (quiosco, su mesa, el aldeano viejo, las dos lupas y su interfaz) y `docs/PROMPT_DISENO_TRAMPOSOS.md` (ladrón, marcas de la lupa exclusiva y castigo a la vista). El del carretero sigue en `docs/PROMPT_TEXTURAS_GUIA.md`.

## Hecho el 16 dic: las productoras en el núcleo (paso 1 de 4)
Sobre las decisiones de `DESIGN.md` 5. **En el juego aún no hay productoras**: no hay edificios, oficios ni contactos.
- `core/producer` (`Producers`, `ProducerCompany`, `ProducerTuning`) y los cuatro tipos en `DefaultCatalog`. Venden con los contratos de siempre (`Suppliers.setProducers`): tramos, mínimo semanal, comisión triple, averías anunciadas, entrega parcial si faltan trabajadores o trigo, y cierre tras 7 días sin nadie. El horno paga su trigo a la granja; lo demás se reparte entre los trabajadores.
- **Comida**: pan, zanahorias y patatas compiten por las mismas comidas (`Village.chooseOffer`). La despensa se guarda en comidas, con la clave del pan, así que los mundos guardados valen.
- **Obras con piedra**: la tesorería compra la piedra libre de la cantera.
- **Guardado** (`ProducersState`) hecho en el núcleo; **falta conectarlo al mundo** en el paso 2 (`ShopWorld`).
- Avisos nuevos con textos en es, ca y en para el mostrador y el libro de caja.
- Pruebas: 175 del núcleo y 18 de juego, en verde. Los escenarios antiguos del simulador dan las mismas cifras.
- **Lo que ya cambia en el juego**: zanahorias, patatas, trigo y adoquín son mercancía. Salen en la pizarra de su sector y un almacén los cuenta como género. A los aldeanos se les pueden vender zanahorias y patatas; trigo y adoquín no los compra ningún aldeano.

**Lo que ha visto el simulador** (28 aldeanos, 120 días, media de 5 semillas, sin alquiler ni sueldos):
- Pan del horno, margen 503,75; pan de los granjeros, 460,32. Sale a cuenta sin arrasar.
- El productor suelto lo nota: la bolsa del granjero acaba en 14,50 en vez de 28,75.
- La piedra devuelve a la aldea cerca del 85 % de lo que se va en obras.
- Carbón y hierro de la cantera suben el margen a 740,99.
- **Sin decidir: las averías benefician a la tienda que sube precios con la lonja** (margen 494,5 con averías y 446,4 sin ellas, 20 semillas). Con precios fijos no (441,4 y 445,3). La escasez sube la lonja, y cobrar ese precio cuenta como trato justo.

## Hecho el 16 dic: los edificios de las productoras (paso 2 de 4)
**Sin probar en el juego por Marc.** Solo salen en aldeas nuevas (las ya generadas no cambian).
- **Cuatro bloques de trabajo y cuatro oficios** (`ModContent`, `block/StationBlock`), con los nombres en es, ca y en. Están en la pestaña creativa y no tienen receta (no está decidida).
- **Los edificios**: `tools/producer_buildings.py` lee el diseño de Daemon (`docs/edificios/fuente/producers.py`, no se copia) y escribe `structure/village/{farm,bakery,quarry,forge}.nbt`, con un trabajador por bloque de trabajo (3; el horno, 2) y el estandarte de su gremio. Los trabajadores llevan 1 punto de experiencia para que Minecraft no les quite el oficio.
- **Arreglos al diseño** (en el script): puerta lateral del horno y de la herrería tapada por un jarrón y un estante (movidos); farolillos del horno y la herrería colgados del aire (ahora de una viga); portillos de la cantera abiertos, porque los aldeanos no saben abrirlos.
- **El foso hundido** (decidido por Marc) necesita una pieza propia, `world/SunkPoolElement`: las calles ocupan la capa del suelo de las parcelas y una pieza normal que baje de ahí no se coloca nunca.
- **En qué aldeas** (`world/ProducerBuildings`, llamado desde `JigsawPlacerMixin`): una con 12 adultos y la segunda con 16. Con 20 casi ninguna: la aldea normal tiene unos 12 adultos.
- **Arreglado el 16 dic: salían en 1 de cada 7 aldeas.** Marc no las veía. Los adultos se contaban a medio repartir las parcelas, cuando ya era tarde, y la medida de "1 de cada 4" era en terreno plano. Ahora (`ProducerBuildings.layOut`, desde `mixin/StructureMixin`) la aldea se reparte una vez para contar y, si es grande, se vuelve a repartir reservando parcela; si así se queda con menos adultos del mínimo, se prueba en otra parcela (4 intentos para una, 2 para dos). Medido con terreno real y la semilla de "Mundo nuevo (2)": 46 de 199 aldeas (antes 27) y de las 59 grandes, 13 se quedan sin ella.
- **Lo que cuesta**: calcular una aldea grande pasa a unos 1,7 s de mediana (6 s la peor), una sola vez y al generarla; una normal, 0,6 s. Para que no sea el doble, `mixin/NoiseHeightMixin` recuerda las alturas del terreno mientras se reparte. Medido con el juego abierto a la vez.
- **La empresa** se abre en las cuentas de la aldea en su primer día con la campana cargada, si alguien trabaja allí. Se guarda con el mundo (`ShopWorld`, clave `producers`).
- Para verlo: usar el bloque de trabajo dice la empresa y sus trabajadores; `/busybusiness village` también las enseña.
- Pruebas: 175 del núcleo y 22 de juego, en verde (6 veces seguidas). Las 4 nuevas construyen cada edificio dentro de su aldea y comparan bloque a bloque.
- Visto al medir: 2 de 192 aldeas se quedan sin casa de oficinas. Va antes que las productoras, así que no es por ellas.

## Hecho el 16 dic: contactos de la gestoría y contrato con productoras (paso 3 de 4)
**Sin probar en el juego por Marc.**
- **La pantalla de proveedores es una libreta de contactos** (`client/SupplyScreen`): productoras con logo y nombre, aldeanos con su cara y lo que les queda libre. A la derecha, la ficha (volumen semanal, precio por tramos, mínimo, avería) y, al pulsar "Contratar", el contrato con cantidad, semanas, mostrador, coste y comisión. Seis pestañas: todos, empresas, comida, materiales, herramientas y tus contratos.
- **El servidor** (`world/SupplyService`) ofrece y firma con productoras; la pantalla manda la cantidad por semana (`SupplyActionPayload.weeklyHundredths`). `SupplyPayload` es nuevo por dentro: contactos con sus ofertas y tramos.
- **El papel del contrato** con una productora lleva su logo, su nombre y la cantidad por semana.
- **Guía**: tres conceptos nuevos (productora, descuento y mínimo, avería).
- **Arreglos**: un contrato que esperaba en el ayuntamiento al guardar el mundo perdía decimales (32 a la semana pasaban a 31,99 y se perdía el descuento); deber dinero a un productor salía como deuda con el ayuntamiento.
- **Vista previa** de solo algunas pantallas: `gradlew :neoforge:runGuiPreview "-Ppreview=supply.*,contract_company"`.
- Los marcapáginas de la gestoría están arriba a la izquierda en esta pantalla (como en la maqueta) y arriba a la derecha en Trámites y Personal. Por decidir si se igualan.
- Pruebas: 177 del núcleo y 23 de juego, en verde.

## Hecho el 16 dic: fundar productoras y el carro de dos mulas (paso 4 de 4)
**Sin probar en el juego por Marc.** Visto por Claude en capturas de un mundo de verdad (semilla de "Mundo nuevo (2)").
- **Fundar** (`Producers.nextToFound` en el núcleo, `ProducerBuildings.foundIfGrown` en el juego): al amanecer, con 20 adultos o más, 2 sin oficio y 14 días desde la última. Los aldeanos cambian de oficio de verdad. Lo fundado se guarda con el mundo (`ShopWorld`, clave `founded`).
- **El sitio** lo busca `world/BuildingSite`, con mucha prudencia para no pisar nada del jugador. Medido en 12 aldeas reales: caben las cuatro en 7, al menos una en 10, unos 20 ms por búsqueda.
- **`/busybusiness found <farm|bakery|quarry|forge>`**: funda una ya en la aldea con empresa más cercana, sea grande o no. Para probar.
- **El carro** (`world/Cart`): Minecraft no tiene carros, así que está hecho con 21 bloques decorativos que se mueven juntos detrás de las mulas. No choca con nada ni se guarda.
- **Arreglos en el carretero**, también en el de una mula: si el primer sitio de salida no tenía camino, los demás fallaban siempre (se quedaba con el camino de su propio paseo) y el género entraba sin verlo. Ahora espera a las mulas y, si una se atasca, la trae.
- Pruebas: 178 del núcleo y 25 de juego. `customersQueueAtAnOpenCounterAndBuyThere` fallaba 1 de cada 10 veces por la propia prueba, no por la tienda: las despensas empiezan al azar (a veces solo 2 aldeanos necesitaban comprar) y el banquero y el alcalde nacían dentro del muro del borde. Arreglada.

## Hecho el 18 dic (noche, Daemon): arreglos de la segunda prueba de Marc (calabozo, puertas, fogata y mira)
51 de 51 pruebas de juego, tres pasadas. Además, visto por Claude en el juego de verdad, con una copia del mundo "Mundo nuevo (6)" de Marc y capturas.
- **Bucle del calabozo y deuda disparatada**: romper la piedra de la celda, pasar a creativo o morir contaban como fuga, y cada detención usaba la deuda ya doblada como multa nueva. Arreglado (`core/crime/Justice`, `world/Crimes`). Los mundos estropeados se reparan solos al entrar, también la tesorería, que se había llenado de esmeraldas falsas (la de Marc pasó de 294.944 a 32). Comando `/busybusiness pardon` por si hiciera falta.
- **Detención a pie** (`world/Custody`, `mixin/GolemArmsMixin`, `mixin/GolemFlowerMixin`): en la copia del mundo de Marc, el golem tarda unos 20 segundos en llegar y 18 en llevarte.
- **La celda, dura como los barrotes**, y se repara al encerrarte (`Town.mendCell`).
- **Mira**: las marcas se medían con el reloj del mundo, y al cambiar a un mundo con menos tiempo no se borraban nunca. Ahora duran 3,5 segundos siempre, y son algo más grandes.
- **Puertas** (`world/Keys`): la pantalla ya no abre la puerta antes de que el servidor lo diga. Los vecinos avisan dos veces y a la tercera denuncian.
- **Fogata** (`world/Fireside`): conversación, miradas variadas y enfado si les rompes el banco.
- **Sin comprobar**: cómo se siente todo jugando, y el golem que reaparece por detrás cuando no puede llegar (no se ha dado el caso en las capturas).

## Hecho el 18 dic (Daemon Code): arreglos de la primera prueba de Marc
Los 9 fallos de la prueba del 17 dic (sección 🧪 de la nota del vault). 43 de 43 pruebas de juego y el núcleo en verde.
1. **La causa de tres fallos a la vez** (comarca, delitos y llaves, y en parte el calabozo): en el juego de desarrollo (`runClient`) NeoForge carga la clase de las pruebas automáticas para listarlas, y su arranque apagaba la comarca, los delitos automáticos y los asaltos **en la partida de Marc**. Ahora solo se apagan en el servidor de pruebas (`GameTestHooks.isGametestServer()`). En el mod publicado no pasaba. Además, `/busybusiness region` ya no da "No value present" si la aldea no está en la comarca.
2. **Encargos**: al cumplir uno, la tienda volvía a "sortear" el del día con la misma semilla y salía el mismo. Ahora cada tienda da **un encargo al día** y, cumplido, no hay otro hasta mañana. El tendero **aparta el dinero al aceptarlo**: aunque la caja se vacíe, se cobra (antes salía 0). Si no se hace, el dinero vuelve a la caja. *Propuesta de Claude.*
3. **La carta de vecindad no era un fallo**: con 3 encargos no se llega a la fama 20 (el simulador dice 5 a 7 días de encargos). Ahora el gestor y el alcalde dicen cuánta fama tienes y cuánta hace falta ("Fama: 6 de 20").
4. **Golems**: a quien está en busca y un golem alcanza, lo **detiene** y lo lleva al calabozo de esa aldea, en vez de matarlo. Sin calabozo, el golpe va como siempre. Al entrar en el calabozo, los golems se calman. *Propuesta de Claude.*
5. **Llaves**: agachado con una llave en la mano, clic en una puerta: suena una cerradura que gira si es la suya ("La llave encaja") o una que no ("Esta llave no es de esta puerta"). Petición de Marc.
6. **Tablón de elecciones**: no he encontrado nada del mod que lo quite. Lo más probable es una explosión (un creeper): aguantaba como una tabla. Ahora aguanta explosiones y, si falta, se vuelve a poner aunque haya un agujero debajo (antes no volvía). **Sin confirmar la causa.**
7. **Éxodo**: Minecraft vacía la mano de los aldeanos de vez en cuando; ahora la mochila se les vuelve a poner. La fila sale **hacia la aldea a la que van** y sigue andando hacia ella mientras alguien la vea: solo desaparece donde nadie mira, o al llegar. Si la sigues hasta el final, desaparece al llegar y aparece el día que dice el núcleo, entrando a pie (eso no ha cambiado).
8. **Aldea tomada**: los guardias tenían la IA apagada a propósito (adorno) y un golem los mataba. Ahora pelean, atados a 12 bloques de la campana, y no atacan a los aldeanos.
9. **Dependientes**: estaba hecho así a propósito (versión sencilla, `DESIGN.md` 4.10: no iban al mostrador). Ahora van detrás de su mostrador de 1000 a 11000.

**Peticiones de Marc, hechas también el 18 dic** (detalle en `DESIGN.md` 6, "El ayuntamiento propio"):
- **Ayuntamiento grande** (9 × 11) con el cuarto del alcalde detrás de un tabique: cama, cofre y farol. El alcalde duerme allí (`Town.homeMayor`). Sin sitio, el pequeño de antes. Los ya construidos no cambian.
- **Fogata**: cuatro bancos de troncos; el jugador se sienta con clic derecho (un asiento invisible que se quita al levantarse). (Los aldeanos se sientan también desde la tarde del 18 dic, ver arriba.) Las **noticias** no te llegaban porque solo se contaban si estabas a 8 bloques justo a las 13000; ahora valen todos los segundos de la reunión.
- **Vendedores de fuera**: llegan andando, montan el puesto (toldo, mostrador y cartel) y se van andando. Ropa propia en cuanto Designer entregue `entity/vendor.png` (encargo en `docs/PROMPT_DISENO_VENDEDOR_DE_FUERA.md`).
- La prueba de juego del ayuntamiento comprueba ahora la cama del alcalde y los bancos. 43 de 43.

**Pendiente**: repetir en el juego lo de la tanda 3, la 5 y el 6.3, que no se pudo probar por el fallo de los interruptores.

## Hecho el 18 dic (tarde, Daemon): vagabundos en los bosques y la mochila (fin del paso 8), sin probar por Marc
Con esto está hecho todo lo aceptado del paso 8, el último del plan. Detalle y cifras (*propuestas de Claude*) en `DESIGN.md` 6 ("Los personajes raros").
- Núcleo: `VillageLife.takeIn` (un vagabundo que llega de fuera, con sus comidas contadas).
- Juego: `world/Woods`, `item/BackpackItem`, `client/BackpackLayer` (modelo a la espalda, con el dibujo de Daemon Designer), `client/BackpackKey` (tecla B).
- Comandos: `/busybusiness vagrant wild` y `/busybusiness vagrant wild surly`.
- **Arreglado de paso**: el nómada no se iba nunca si te alejabas antes de que acabara su estancia, y como solo hay uno en el mundo, no volvía a salir otro campamento. Y la faja admitía cajas de shulker.
- 2 pruebas de juego nuevas, 49 de 49. El cliente arranca (vista previa de pantallas completa). Arreglada una prueba del bloque anterior que fallaba según el azar.
- Sin comprobar: cómo se ve la mochila puesta (en el jugador, agachado y en el nómada) y si el vagabundo se atasca andando por un bosque de verdad.

## Hecho el 18 dic (tarde, Daemon): fiestas grandes, carrera de caballos y tradiciones (paso 8), sin probar por Marc
Detalle y cifras en `DESIGN.md` 6 ("Fiestas, carrera y tradiciones").
- Núcleo: `town/Tradition` (sorteo y cifras), fiesta en `VillageLife` (`isFeast`, `feastNight`), tres líneas nuevas de crónica. Las tradiciones se guardan con la aldea. 4 pruebas nuevas.
- Juego: `world/Feasts` (hoguera, baile, música, no dormir), `world/HorseRace` (pista, juez, carrera), `world/Traditions` (datapack) y el rezo de las aldeas devotas en `world/Temple`.
- Comandos: `/busybusiness feast` y `/busybusiness race`. `/busybusiness calendar` dice también las tradiciones.
- 47 de 47 pruebas de juego. El simulador no cambia en lo importante: mismas quiebras y misma hambre; los visitantes gastan entre un 17 y un 25 % más al año.
- Sin comprobar: todo lo que se ve y se oye (baile, música, caballos) y si la velocidad de los vecinos es justa contra un caballo de verdad.
- **Ojo con las pruebas de juego**: el mundo se guarda entre ejecuciones (`neoforge/run-gametest/world`). Si `aNeighbourKeepsAStoreInTheMarket` falla una vez, deja aldeanos y falla siempre: borra esa carpeta y repite.

**Siguiente del paso 8**: vagabundos en los bosques y la mochila como objeto (hechos, arriba).

## Hecho el 18 dic (mediodía, Daemon): el sello falso y los personajes raros (paso 8), sin probar por Marc
Detalle y cifras en `DESIGN.md` 6 ("Sello falso" y "Los personajes raros").
- Núcleo: pedidos falsos en `Justice` (`forge`, `forged`), noches sin robos (`quiet`), `life/Vagrants` (quién cae en la calle y vuelve), `VillageLife.comesBack`. Todo se guarda con el mundo. 4 pruebas nuevas.
- Juego: `world/Forgery` (sello), `world/Oddfolk` (lo común), `world/Vagabonds`, `world/Nomads`, `world/Gibberish`, `world/CreepyMan`. Bloques: cama de paja, petate (`block/MatBlock`), madera y puerta reforzadas. Objetos: sello falso y carpeta.
- Comandos para probar: `/busybusiness vagrant [surly]`, `nomad`, `gibberish`, `creepy [archive|lost|forger|garden]`.
- Pruebas de juego: 2 nuevas, 46 en total. Cubren el sello, el vagabundo, la campana, el cofre, los 4 secretos y al nómada andando. **No cubren**: la misión de la flor, el despertar con él en la puerta, cobrar por callar ni lo que se ve.
- Arreglada una prueba antigua que fallaba a veces: la del granjero que entrega pan elegía uno al azar, y un 15 % son tramposos.
- Ojo para quien escriba pruebas: dentro de `succeedWhen`, un `return` sin lanzar nada cuenta como prueba superada. Entre pasos hay que lanzar un fallo.
- Vagabundos en los bosques y mochila: hechos después (arriba). La carpeta usa el dibujo del libro de Minecraft.
- **Qué probar**: 8.15 y tanda 9 de `docs/PRUEBAS.md`.
- **Siguiente** en el plan: las fiestas grandes, la carrera de caballos y las tradiciones.

## Hecho el 18 dic (mañana, Daemon): el camello y lo ilegal (paso 8), sin probar por Marc
- **Aldeanos sentados en la fogata** con la postura de las barcas (`client/GuardianRenderers.SittingModel`, `Town.sit`). Ocupan las puntas de los bancos.
- **Dos fallos míos arreglados**, los dos en lo que ya estaba subido:
  - Levantarse de un banco podía colgar el juego (el asiento se borraba a mitad de levantarse). Ahora los asientos vacíos se recogen en el siguiente instante.
  - **Las puertas del ayuntamiento, el templo y la taberna no se ponían**: quedaba el hueco. Los edificios ya hechos las reciben solos, una vez, si el hueco sigue libre (`Town.hangMissing`).
- El beerman y el cura ya no cuentan como vecinos en el censo (`ShopService.isExtra`).
- Núcleo: `Crime.CONTRABAND` y las esmeraldas falsas en `Justice` (`passFakes`, se guardan con el mundo). 2 pruebas nuevas.
- Juego: `world/Dealer.java` (el camello), `world/Contraband.java` (objetos, sueño, salvoconducto, pago con falsas), `world/EmeraldOffer.java` (tiendas y quiosco), `item/SubstanceItem`, `item/ThiefCloakItem`, `world/EuphoriaEffect`, `client/Trip.java` (lo que se ve en pantalla). Detalle y cifras en `DESIGN.md` 6, "Hecho así el 18 dic".
- Conectados los dibujos de Designer: objetos, iconos de efectos, camello y las tres bebidas.
- Comando para probar: `/busybusiness dealer` trae al camello 5 minutos, a cualquier hora y en cualquier aldea.
- Prueba de juego nueva: 44 de 44. **Qué probar**: tanda 8 de `docs/PRUEBAS.md`.
- **Pendiente**: un dibujo de la capa puesta. (El sello falso y los personajes raros: hechos después, arriba.)

## Pruebas de Marc: guía única en `docs/PRUEBAS.md` (17 dic, noche)
Todo lo que falta por probar, del paso 2 al 8, en 8 tandas ordenadas para jugarlas seguidas. Comando nuevo para probar sin esperar: `/busybusiness townhall all` levanta también templo y taberna aunque la aldea sea pequeña.

## Hecho el 17 dic (noche, Daemon): paso 8, taberna y beerman, sin probar por Marc
- Núcleo: fincas **exclusivas** (1 de cada 3): solo tratan con quien les presenta el beerman y venden más barato (75 % del valor, frente al 90 %). `Estate.exclusive` / `knows` / `introduce`.
- Juego:
  - `Town` levanta la **taberna** en pueblos y ciudades: barra, barriles, dos mesas con taburetes y cartel. Usa los materiales del bioma.
  - `world/Tavern.java`: el **beerman** en su mesa junto a la puerta (no es un vecino más; se vuelve a poner si falta). Vende vino (2), cerveza (1) y sidra (1). Retos:
    - **pulso** (2): agáchate todas las veces que puedas en 4 segundos;
    - **a beber** (3): jarra a jarra hasta que uno se rinda o se caiga;
    - **dados** (1).
    - Si ganas, cobras el doble de lo apostado y algo de fama.
  - **Contactos** por una ronda (1): te presenta en la finca exclusiva más cercana y te dice dónde está.
  - Bebidas (`DrinkItem`) y efectos nuevos (`Drinks`, `DrunkEffect`, `client/DrunkCamera`):
    - desde la tercera bebida en 5 minutos estás **borracho**: la cámara se balancea y a veces das un paso de lado;
    - a la sexta te caes: ceguera y náusea un rato;
    - si estabas muy borracho, al pasársele viene la **resaca**: vas más lento y picas más despacio.
- Hasta que llegue el arte de Designer: las bebidas usan dibujos de Minecraft (miel y leche), los iconos de los efectos salen sin dibujo y el beerman se ve como un aldeano sin oficio. No he copiado texturas de Minecraft al mod, porque no se pueden redistribuir.
- Lo que quedaba pendiente (borracho en la calle, camello, sustancias y objetos ilegales), hecho el 18 dic.
- Prueba de juego nueva (43 de 43).
- **Qué probar (Marc)**:
  1. Un pueblo con ayuntamiento: al rato aparece la taberna. Dentro está el beerman en su mesa.
  2. Clic derecho: te ofrece bebidas, retos y contactos en el chat. Compra 3 cervezas y bébelas: la cámara se balancea y a veces das un paso de lado.
  3. Pulso: agáchate muy rápido durante 4 segundos. Si haces más que él, te paga el doble.
  4. A beber: pulsa "Otra jarra" hasta ganarle o caerte.
  5. Contactos: te dice el nombre de una finca y hacia dónde está. Ve allí: el capataz te atiende. Si vas a una finca exclusiva sin que te presenten, te dice que no trata con desconocidos.

## Hecho el 17 dic (noche, Daemon): paso 8, templo, cura y boda del jugador, sin probar por Marc
- Núcleo: `VillageLife.suitors` / `marry` / `spouseOf`. Se casa contigo quien sea adulto, sin pareja, no muy mayor y con opinión de ti de 70 o más. Desde entonces no se empareja con nadie más; se guarda y lo cuenta la crónica. Además, `size()` ahora se calcula siempre al momento.
- Juego: `Town` levanta el **templo** en los pueblos y ciudades: nave de 7 × 11 con los materiales del bioma, bancos, ventanales, altar con atril y velas, y cartel "Templo". `world/Temple.java` pone al **cura** ante el altar (no es un vecino más: se vuelve a poner si falta). Dentro suena un canto, que de momento es el del allay más grave, provisional. Prueba de juego nueva (42 de 42).
- **Qué probar (Marc)**:
  1. Un pueblo (16 adultos o más) con ayuntamiento: al rato aparece el templo. Entra: bancos mirando al altar, velas encendidas y un canto suave de vez en cuando.
  2. Habla con el cura sin que nadie te quiera mucho: te dice que vuelvas.
  3. Sube la opinión de un vecino soltero (encargos, compras) a 70 o más y vuelve: el cura te lo ofrece en el chat. Haz clic: pagas 5 esmeraldas, suenan las campanas y la crónica lo apunta.

## Hecho el 17 dic (noche, Daemon): paso 8, tamaños y materiales por bioma, sin probar por Marc
- Núcleo: `VillageLife.Size` (aldea hasta 15 adultos, pueblo de 16 a 39, ciudad desde 40) y `size()`. Por la mañana se mide; si cambia, lo pone la crónica. Se guarda. Prueba nueva en `RaidTest`.
- Juego: `Town.Palette`. El ayuntamiento y el calabozo se levantan con los materiales del bioma: roble y terracota blanca en las llanuras, arenisca en el desierto, acacia y terracota naranja en la sabana, abeto en la taiga, y abeto con tejado de nieve en la nieve. **Solo los que se construyan a partir de ahora**: los que ya están no cambian.
- Aún no: que el tamaño salga en el nombre ("pueblo de X") ni lo que abre cada tamaño (taberna, templo), que va con sus puntos.
- **Qué probar (Marc)**:
  1. Despierta una aldea del desierto, una de la sabana y una de la nieve que aún no tengan ayuntamiento: cada ayuntamiento y calabozo sale con sus materiales.
  2. En una aldea que llegue a 16 adultos, la crónica dice que ya es un pueblo.

## Hecho el 17 dic (noche, Daemon): paso 8, asaltos, sin probar por Marc
- Núcleo: `VillageLife.planAssault` / `assault` (en `RaidTuning`, las cifras de los asaltos). Prueba nueva en `RaidTest`.
- Juego: `world/Assaults.java`. Comando `/busybusiness assault now|tomorrow`. Prueba de juego nueva (41 de 41).
- **Qué probar (Marc)**:
  1. En una aldea con pillager bondadoso, `/busybusiness assault tomorrow`: en un momento te dice por el chat que mañana vienen los suyos y por qué camino.
  2. Duerme o haz `/time add 24000` y quédate cerca a partir de la mañana: suena un cuerno, sale "¡Pillagers por el camino del ...!" y llegan 3 a 5 pillagers por ese lado, a por los aldeanos.
  3. Mátalos a todos: suena la campana y la crónica dice que defendiste la aldea.
  4. `/busybusiness assault now` y no hagas nada: a los 4 minutos desaparecen y la crónica dice que se fueron con lo cogido (las tiendas tienen menos género).
- Arte de Daemon Designer conectado: el excursionista (`hiker.png`) ya sale solo; el comandante lleva su banda roja e insignia, y el pillager bondadoso su cara de pillager y su delantal, sin la ropa de profesión encima (`client/GuardianRenderers.java`, los reconoce por el nombre).
  5. Mira a un comandante y a un pillager bondadoso de cerca: deben verse con su textura. Si les pones otro nombre con una etiqueta, vuelven a verse normales (es como se les reconoce).

## Hecho el 17 dic (tarde, Daemon): paso 7, comandante golem y pillager bondadoso, sin probar por Marc
- `world/Guardians.java`: el comandante en la puerta del calabozo (ahora "comisaría" en los textos), que repone golems y cobra a quien esté en busca; si muere, 5 días sin él. El pillager bondadoso: vende ballestas y flechas, avisa del mal presagio y, si muere, le marcan la casa con TRAITOR y un hacha. Prueba de juego nueva (40 de 40).
- Arte pedido: `docs/PROMPT_DISENO_PILLAGER_BONDADOSO.md`.
- **Con esto el paso 7 está hecho** (falta que Marc lo pruebe).
- **Qué probar (Marc)**:
  1. Una aldea con ayuntamiento y calabozo: delante de la puerta del calabozo aparece un golem llamado "Comandante" y se queda por allí.
  2. Ponte en busca (escápate del calabozo) y habla con el alcalde: te dice que lo cobra el comandante. Haz clic derecho al comandante: pagas y se calman.
  3. Mata al comandante: la crónica lo cuenta, y durante 5 días no aparece otro (con `/time add 24000` lo puedes adelantar). Al sexto día llega uno nuevo.
  4. En una aldea grande puede vivir "X, el pillager". Haz clic derecho y compra una ballesta o flechas con esmeraldas.
  5. Bebe una botella ominosa o mata a un capitán pillager y acércate a esa aldea: él avisa por el chat.
  6. En la raid, mira que los pillagers van a por él. Si muere, junto a su cama aparece el cartel TRAITOR en rojo y un hacha colgada.

## Hecho el 17 dic (tarde, Daemon): paso 7, raids, sin probar por Marc
- Núcleo: `VillageLife.raid` / `liberate` y `RaidTuning`: lo que se llevan, el miedo (`Village.setThrift`), la fama de quien defiende, la aldea tomada y el éxodo. La aldea tomada sale de la comarca. `RaidTest`, 3 pruebas (256 del núcleo).
- Juego: `world/Pillagers.java`. Sigue las raids de Minecraft en las aldeas del mod; al acabar aplica lo de arriba, quema una casa si se pierde y pone los guardias si los pillagers se quedan la aldea. Prueba de juego nueva (39 de 39).
- Comando `/busybusiness raid repelled|lost|big`: lo que deja una raid en la aldea donde estás, sin tener que pasarla.
- **Falta del paso 7**: el **comandante golem** y el **pillager bondadoso** (necesita arte).
- **Qué probar (Marc)**:
  1. En una aldea con tiendas, `/busybusiness raid repelled`: dice cuánto se han llevado; la crónica pone que la defendiste y tu fama sube mucho.
  2. `/busybusiness raid lost`: arde una casa unos segundos (luego se apaga sola), se llevan más, y la aldea se vacía en fila.
  3. En otra aldea, `/busybusiness raid big`: suena el cuerno y aparecen 7 pillagers quietos alrededor de la campana, uno con el estandarte. Las tiendas no te atienden ("nadie se atreve a abrir"). Mátalos a todos: suena la campana y la crónica dice que la liberaste.
  4. Una raid de verdad (con presagio): defiéndela matando pillagers y mira la crónica y tu fama al acabar.

## Hecho el 17 dic (tarde, Daemon): paso 7, fincas, sin probar por Marc
- Núcleo: `core/region/Estate.java` (la finca: cosecha, jornales, el carro a las aldeas, venta al jugador, entregas semanales, compra de la finca y ganancias) y `Region.offerFood` / `Region.collect` (algo que no es aldea vende comida a las aldeas por la misma vía que las vecinas). Carne de vaca en el catálogo. Una prueba nueva en `RegionTest` (253 del núcleo). Tabla "ENTRE ALDEAS" del simulador sin cambios.
- Juego: `world/Estates.java`. Una finca por aldea despertada; se construye al acercarte (campo o corral vallado, cobertizo, capataz y jornaleros). Se habla con el capataz y se elige con un clic en el chat. Prueba de juego nueva (38 de 38).
- Comando `/busybusiness estates`: todas las fincas conocidas, con coordenadas, distancia, granero y si están en venta.
- **Qué probar (Marc)**:
  1. Despierta una aldea y escribe `/busybusiness estates`: sale su finca con coordenadas. Ve allí: al acercarte se construye (campo de trigo vallado con agua en el centro, o corral con vacas, o huerto de zanahorias) y un cobertizo al lado.
  2. Clic derecho al capataz (en la puerta del cobertizo): dice de quién es, cuántos jornaleros tiene y qué hay en el granero, y salen opciones en dorado.
  3. Con esmeraldas encima, pincha "Comprar 64": te da 64 de trigo (o lo que sea) y te cobra.
  4. Con una tienda tuya, pincha la entrega semanal: a los 7 días de juego te llegan 64 a la tienda, durante 4 semanas.
  5. Si alguna sale "¡En venta!", cómprala y vuelve días después: el capataz te deja cobrar las ganancias.
  6. Los jornaleros (clic derecho) te mandan al capataz.

## Hecho el 17 dic (tarde, Daemon): paso 7, excursionistas, sin probar por Marc
- Núcleo: `core/region/Camp.java` (el campamento: quiénes son, noticias, comida, quién busca casa y la recomendación) y `Region.send` (alguien de fuera de las aldeas llega a una). Una prueba nueva en `RegionTest` (252 del núcleo).
- Juego: `world/Hikers.java`. Campamentos que salen solos cuando andas lejos de las aldeas: tienda de lana, fogata encendida y 2 o 3 excursionistas alrededor del fuego. Se guardan con el mundo; al irse quitan la tienda y la fogata. Prueba de juego nueva (37 de 37).
- Comando `/busybusiness camp`: monta un campamento cerca ya, para verlo sin esperar.
- Ropa de excursionista: encargo a Daemon Designer (`docs/PROMPT_DISENO_EXCURSIONISTAS.md`). Hasta entonces, se ven como el comerciante errante.
- **Qué probar (Marc)**:
  1. Lejos de cualquier aldea (más de 250 bloques), `/busybusiness camp`: aparece una tienda de lana con una fogata y 2 o 3 "excursionistas" alrededor, mirando al fuego.
  2. Haz clic derecho a uno con la mano vacía: te cuenta cómo van las aldeas cercanas, con los días de camino.
  3. Si uno busca casa, te pregunta qué aldea le recomiendas y salen los nombres en dorado. Pincha uno: se despide y desaparece. Días después, la crónica de esa aldea dice "X llega de un campamento del monte para quedarse".
  4. Con pan en la mano, clic derecho: te compran unos cuantos y te pagan en esmeraldas. Si insistes, dicen que ya tienen bastante.
  5. Sin el comando: anda un buen rato lejos de las aldeas, y alguna vez debería salirte un campamento solo.
  6. Vuelve a los 6 días de juego: la tienda y la fogata ya no están.

## Hecho el 17 dic (tarde, Daemon): paso 7, segunda parte (aldeas de oídas, vendedores y encargos), sin probar por Marc
- **Aldeas de oídas** (`core/region/FarVillage.java`, `world/FarVillages.java`): cuando una aldea despierta, se calculan los sitios donde Minecraft pondría aldeas a su alrededor (con la semilla del mundo, sin cargar chunks ni generar nada) y se comprueba que el bioma admita aldea. Cada una vive en resumen, unos días cada 5 segundos hasta ponerse al día. Al llegar a una de verdad, se queda su nombre y recibe a quienes iban de camino. Las aldeas de mundos anteriores también miran a su alrededor una vez.
- **Vendedores del mercado** con el nombre de su aldea: "Vendedor de Fuenteclara".
- **Encargos a otras aldeas**: paquetes para alguien de una vecina que ya has visitado (las de oídas no, porque sus aldeanos aún no existen en el mundo). Paga una esmeralda por día de camino más una; se entrega en la otra aldea y paga el tendero de la primera.
- 2 pruebas nuevas en `RegionTest` (251 del núcleo en verde) y 36 de 36 en el juego.
- **Qué probar (Marc)**:
  1. En una aldea, `/busybusiness region`: además de las aldeas que conoces, salen otras marcadas "(de oídas)" con su nombre. Ve hacia una: al llegar, `/busybusiness region` allí da el mismo nombre que antes.
  2. Abre el mercado en una aldea con vecinas: los vendedores se llaman "Vendedor de (vecina)".
  3. Pide encargos a tenderos varios días: alguna vez te piden llevar un paquete a alguien "que vive en (otra aldea)". Llévalo allí y dáselo: el tendero te paga lo prometido.
- **Arte de Daemon Designer, ya puesto** (`docs/ENTREGA_DISENO_ELECCIONES_EXODO.md`): el tablón de elecciones nuevo (poste, tablón con tres carteles, tejadillo y urna), el icono de la pestaña de gobierno (pliego con sello y pluma) y la **mochila de viaje** en la espalda de los que se van en fila (una por bioma: llanura, sabana, taiga y nieve, desierto), con el hatillo en la mano.
  4. Pon un tablón de elecciones: se ve el poste, los tres carteles de colores con una cruz en el primero, el tejadillo y la urna al pie.
  5. En el ayuntamiento, la pestaña de gobierno lleva el pliego con sello.
  6. Con `/busybusiness exodus`, los de la fila llevan la mochila a la espalda (la del bioma de la aldea) y un hatillo o un cofre en las manos.
- **Falta del paso 7**: excursionistas, fincas y raids.

## Hecho el 17 dic (tarde, Daemon): paso 7, primera parte (la comarca), sin probar por Marc
- Núcleo: `core/region/Region.java` y `RegionTuning`: aldeas vecinas (a menos de 1.500 bloques, 4 como mucho), familias que se mudan a la vecina con sitio y comida, comida que sobra en una y compra otra (y se paga a sus productores), fama que viaja a medias (un delito grave, entera). Todo lo que viaja espera en el "buzón" de la otra aldea con su fecha, así funciona aunque una aldea esté descargada.
- **Éxodo** (`VillageLife.exodus`, `MoveTuning`): si un tercio de los adultos se va en una semana, se va de golpe todo el que puede; se queda un puñado. También se puede lanzar desde fuera (para las raids).
- **Nombres de aldea** por bioma (`Names.place`): salen en la crónica ("llega de Fuenteclara") y en el título del libro de crónica.
- Juego: la comarca se guarda con el mundo; cada mañana y noche de una aldea pasa por ella. La **fila del éxodo**: todos por el mismo camino, uno detrás de otro, despacio, con bultos o cofres en las manos y una mula cargada cada tres (camello en el desierto), y la campana al salir.
- Comandos: `/busybusiness region` (nombre de la aldea, vecinas, distancia y días de camino, gente que viene) y `/busybusiness exodus` (vacía la aldea ya, para verlo).
- Simulador, tabla "ENTRE ALDEAS" (5 aldeas en fila a 700 bloques, 2 años, 20 semillas): una sequía de 40 días con caminos abiertos ya no vacía la aldea (sola: se van 14 y hay éxodo; con vecinas: no se va nadie y el hambre de la aldea baja de 0,99 a 0,55). Aislada, el éxodo pasa igual, pero 6 de los 14 se mudan a las vecinas en vez de perderse. Las quiebras, iguales o menos. Las demás tablas no cambian.
- 6 pruebas nuevas en `RegionTest` (249 del núcleo) y una de juego para la fila (36 de 36).
- **Falta del paso 7**: las aldeas "de oídas" (hoy la comarca solo incluye las aldeas que ya has visitado), los vendedores de las vecinas en el mercado, los encargos a otras aldeas, excursionistas, fincas y raids. Mochilas de la fila: encargo a Daemon Designer (`docs/PROMPT_DISENO_EXODO.md`).
- **Qué probar (Marc)**:
  1. Visita dos aldeas a menos de 1.500 bloques. En cada una, `/busybusiness region`: sale su nombre y la otra como vecina, con los días de camino.
  2. En una, `/busybusiness exodus`: suena la campana y casi todos salen en fila hacia el mismo lado, con un bulto o un cofre en las manos y mulas atadas. Al alejarse desaparecen.
  3. Lee la crónica de esa aldea: "La aldea se vacía (hambre)" y "X se va a vivir a (la otra)".
  4. Ve a la otra aldea y espera los días de camino: aparecen andando desde las afueras; su crónica dice "X llega de (la primera) para quedarse".
  5. Haz un encargo o un delito en una aldea y mira tu fama en la otra unos días después (debe moverse la mitad).

## Hecho el 17 dic (tarde, Daemon): el paso 6 en el juego (elecciones y leyes), sin probar por Marc
- **Tablón de elecciones** (bloque nuevo, delante del ayuntamiento, a la izquierda de la puerta; los ayuntamientos ya hechos lo reciben solos). Clic: quién gobierna, las leyes, la tesorería, cuándo se vota y los candidatos con su programa. En campaña, clic en un candidato para votarle (hace falta ser vecino). Modelo provisional con texturas de Minecraft (poste de abeto y dos papeles) hasta que lo dibuje Daemon Designer (`docs/PROMPT_DISENO_ELECCIONES.md`).
- **Pestaña "Gobierno de la aldea"** en el ayuntamiento: el vecino de honor elige hasta 2 leyes y se presenta (o cambia su programa, o se retira). Si eres alcalde: pones las leyes y pagas obras (5 o 20 esmeraldas de la tesorería).
- **El despacho sigue al voto**: el elegido toma el oficio de alcalde y va al despacho; el anterior se queda sin oficio. Si gana el jugador, el antiguo alcalde se queda de **secretario** en el despacho y le atiende.
- **El día de la votación**, de mañana, los mayores van andando a la puerta del ayuntamiento.
- **Comprar un voto**: agachado, con una esmeralda en la mano, clic a un aldeano en campaña siendo candidato. Su voto cuenta más; si te ve otro, es delito (`BRIBERY`).
- **Toque de queda**: de noche, al aire libre y fuera de tu terreno, si te ven, multa pequeña una vez por noche. Sin dinero para una multa pequeña, regañina y nada de calabozo.
- **Precio máximo**: al guardar precios de comida en tu tablón por encima de 1,2 veces el precio justo, se quedan en el tope y te avisa.
- **Licencias caras**: alquilar un puesto sin ser vecino cuesta el doble; el recargo va a la tesorería. (Comprar terreno ya exige ser vecino, así que ahí no aplica.)
- Crónica: campaña, anticipadas, elegido (con votos y leyes), leyes cambiadas y obras.
- Prueba de juego nueva `aNeighbourOfHonourIsElectedAndGovernsFromTheDesk` (tablón, se presenta, vota en el tablón, gana, el alcalde queda de secretario, pone leyes en el despacho, guardado): 35 de 35 en verde. Capturas de las dos pantallas revisadas en es, ca y en.
- **Qué probar (Marc, en supervivencia)**:
  1. Ve a una aldea con ayuntamiento: delante, a la izquierda de la puerta, hay un tablón. Clic: alcalde, leyes, tesorería y "Próximas elecciones dentro de N días".
  2. Con `/time add` llega a los 3 últimos días de la estación: la crónica dice "Elecciones a la vista" y el tablón muestra candidatos. Siendo vecino, haz clic en uno: queda marcado.
  3. Siendo vecino de honor, en el ayuntamiento abre la pestaña nueva (icono del tablón), marca 1 o 2 leyes y "Presentarme": sales en el tablón en la siguiente campaña.
  4. Agachado con una esmeralda, clic a un aldeano en campaña: "Le das una esmeralda...". Hazlo delante de otro: delito.
  5. Si ganas: el antiguo alcalde sigue en el despacho de secretario; en la pestaña ves "Tus leyes" y obras. Pon toque de queda y sal de noche delante de un aldeano: multa pequeña una vez.
  6. Pon precio máximo y sube el pan en tu tablón muy por encima: se queda en el tope con aviso.
  7. El día de la votación, por la mañana, los aldeanos van hacia la puerta del ayuntamiento.

## Hecho el 17 dic (tarde, Daemon): el paso 6 en el núcleo (elecciones y leyes), sin el juego
- `core/life/Government.java` y `GovTuning`: alcalde, candidatos, campaña de 3 días, votación el último día de cada estación, jugador candidato (vecino de honor) y votante (vecino), compra de votos, jugador alcalde con secretario, leyes, obras y elecciones anticipadas. Guardado en `LifeState`.
- Leyes conectadas: impuesto (`Village.setTaxFactor`), precio máximo (`capFoodPrices`), ayuda (`relieve`), obras (`orderWorks`), toque de queda (ladrones y delito `CURFEW` de multa pequeña), festivos, licencias (`VillageLife.outsiderFactor`). Delito nuevo `BRIBERY`.
- Crónica: campaña, elecciones anticipadas, elegido, leyes cambiadas y obras.
- Simulador, tabla "LAS ELECCIONES" (2 años, 20 semillas): con votaciones, el hambre y las quiebras salen igual que sin ellas y la bolsa sube un poco (gana mucho "impuestos bajos" con "más festivos"). 8 votaciones en 2 años y 1,5 alcaldes distintos de media. Ninguna ley sola rompe la aldea; "impuestos altos" baja lo servido (94 % a 85 %).
- 6 pruebas nuevas en `GovernmentTest` (243 en total).

## Hecho el 17 dic (tarde, Daemon, cuarta parte): faja de 3 huecos, arcón de decomisos y aviso en la mira, sin probar por Marc
- **Faja de 3 huecos** con su pantalla propia (dibujo de Daemon Designer: forro rojo, tres bolsillos y "No te la pueden quitar"). 16 de cada cosa como mucho; no se puede meter una faja en otra. Solo se salva **una** faja en el calabozo; al morir se cae como todo.
- **Arcón de decomisos** (bloque nuevo, en la esquina delantera izquierda del ayuntamiento; los ayuntamientos ya hechos lo reciben solos): al salir del calabozo o pagar lo que debes, tus cosas te esperan ahí; clic y te las devuelve. Si aún debes algo: "Primero tienes que pagar lo que debes". Romperlo es delito grave y no suelta nada.
- **Aviso en la mira** (rectificación de Marc): al verte salen marcas alrededor de la mira que apuntan a cada aldeano o golem que te ha visto, naranja si está delante y rojo si está al lado o detrás; suena un golpe grave y un latido; a veces el que te ha visto silba (dos notas). La tarjeta de calabozo y de "en busca" sigue igual.
- Prueba de juego de delitos ampliada (dos fajas, arcón): 34 de 34 en verde.
- **Qué probar (Marc, en supervivencia)**:
  1. Haz una faja y ábrela con clic derecho: forro rojo con 3 bolsillos; no admite más de 16 por bolsillo.
  2. Lleva dos fajas y comete un delito grave: te quitan todo menos una faja.
  3. Paga o cumple el calabozo: "Tus cosas te esperan en el arcón". Ve al ayuntamiento y haz clic al arcón (dentro, a la izquierda de la puerta): te devuelve todo. Escápate antes y prueba el arcón: no te lo da hasta pagar.
  4. Roba delante de un aldeano que esté a tu espalda: marca roja en la mira hacia él, golpe y latido. Con uno delante, naranja. Repite hasta oír el silbido.

## Hecho el 17 dic (mediodía, Daemon, tercera parte): llaves, faja con forro y pagar al golem, sin probar por Marc
- `world/Keys.java`: de noche las puertas de las casas de la aldea no se abren sin la llave del dueño (el de la cama más cercana). De día, solo si el dueño te tiene en 10 de opinión o más. Con 30 o más te da la llave la primera vez que le hablas. Robarla: agachado, mano vacía, de día y por la espalda de un aldeano a más de 8 bloques de su cama; sale el 30 % de las veces, un intento al día por aldeano. Si falla, se da cuenta y es un robo; si sale, otros pueden verte. Entrar de noche con llave robada cuenta como entrar sin permiso.
- `item/LinedSashItem.java`: faja con forro de 9 huecos (clic derecho para abrirla). Ni ella ni lo de dentro se confisca. Receta: cuero, lana, cuero.
- Pagar la deuda a un golem con un clic (añadido de Marc): se la lleva al alcalde y los golems se calman. Al pagar al alcalde también se calman.
- La prueba de juego de delitos comprueba también la faja y el pago al golem: 34 de 34 en verde.
- **Arte de Daemon Designer conectado** (entrega en `docs/ENTREGA_DISENO_DELITOS.md`): barrotes reforzados con su textura, llave, faja y el aviso en pantalla (ojo que parpadea dos veces al verte; hoja de multa con el tiempo en el calabozo; ojo, tres sellos de lacre y lo que debes cuando te buscan). Sin usar todavía: el arcón de decomisos y la pantalla propia de la faja (`pocket_slot`, `sash_lining`), que esperan a Marc.
- **Qué probar (Marc, en supervivencia)**:
  1. De noche, intenta abrir la puerta de una casa: "Cerrada con llave". De día, en una casa cuyo dueño no te conoce: "Aquí no te conocen lo bastante".
  2. Haz encargos a un tendero hasta que te aprecie mucho y háblale: te da la llave de su casa; con ella entras de noche.
  3. De día, agáchate detrás de un aldeano lejos de su casa y haz clic con la mano vacía: o le quitas la llave o se da cuenta y te multan. Entra de noche con esa llave delante de alguien: "entrando en una casa ajena".
  4. Haz una faja (cuero, lana, cuero), mete cosas, comete un delito grave: te lo quitan todo menos la faja con lo suyo.
  5. Escápate del calabozo y, con los golems pegándote, haz clic a uno con las esmeraldas que debes: se calman.

## Hecho el 17 dic (mediodía, Daemon, segunda parte): los delitos en el juego, sin probar por Marc
- `world/Crimes.java`. **Delitos del jugador** (en supervivencia; en creativo no cuentan):
  - **robar**: abrir un cofre o barril de una casa de la aldea y cerrarlo con algo de menos (vale lo que valían los géneros del catálogo);
  - **romper una casa**: romper bloques de una pieza de la aldea generada o del ayuntamiento y el calabozo (ni tierra, ni caminos, ni cultivos, ni plantas);
  - **pegar** a un aldeano (a un niño es grave) y **matar** (grave).
  - En tu propio terreno o en el de tu empresa no cuenta nada.
- **Testigos**: adultos despiertos de la aldea y golems que te ven, a 16 bloques con luz y a 8 a oscuras. Sin testigos no pasa nada.
- **Multa**: se cobra en esmeraldas de lo que llevas y, si no llega, de la cuenta de tu empresa en el banco de esa aldea. Si no hay con qué, calabozo.
- **Calabozo**: edificio nuevo de 5 x 5 que levanta el ayuntamiento propio, con barrotes reforzados delante (bloque nuevo, 8 veces más duro que los de hierro, con el dibujo de los de hierro hasta que llegue el suyo), paja y un cartel de fianza al fondo. Te llevan dentro; sales a los 3 minutos, pagando 20 esmeraldas en el cartel o escapando.
- **Delito grave**: te quitan todo el inventario; lo recuperas al salir o al pagar al alcalde.
- **En busca**: si sales del calabozo antes de tiempo, los golems de la aldea van a por ti. Pagas el doble de la multa haciendo clic al alcalde. Sin calabozo en la aldea, quedas en busca directamente.
- **Aviso en pantalla**, arriba a la derecha: "¡Te han visto!" unos segundos, "Calabozo 2:31 · fianza 20.00" o "En busca · debes 20.00". Es una etiqueta de papel provisional; el dibujo está pedido.
- **Ladrones**: la noche después de robar, el ladrón lleva la capucha y los ojos le brillan (dibujos de Daemon Designer del 15 dic). Con la **lupa exclusiva** se ve la marca de ladrón o de tramposo sobre su cabeza y en su ficha; **clic derecho con la lupa exclusiva en la mano** lo pilla: el ladrón devuelve lo robado y el tramposo pierde el contrato y te devuelve lo cobrado de más (aviso en el mostrador y en el libro de caja a la mañana siguiente).
- Crónica: "acaba en el calabozo", "se escapa" y "pillado robando".
- Prueba de juego nueva `aThiefGoesToTheCellsAndPaysTheirWayOut`: 34 de 34 en verde.
- **Falta**: las llaves y las puertas cerradas de noche (y con ellas "entrar sin permiso"), el objeto para esconder cosas (esperan a Marc), el robo del almacén de la tienda de otro jugador (multijugador) y los dibujos pedidos.
- **Qué probar (Marc, en supervivencia)**:
  1. Abre un cofre de una casa de la aldea delante de un aldeano y saca algo: "¡Te han visto robando!" y te cobran la multa (5 esmeraldas más el doble de lo que vale lo que has sacado). Hazlo de noche a 10 bloques de un aldeano: no te ve.
  2. Repite: al calabozo. Mira el edificio, los barrotes (cuesta romperlos con pico de hierro) y el cartel del fondo. Paga la fianza con 20 esmeraldas en el inventario, o espera 3 minutos.
  3. Pega a un aldeano niño con cosas en el inventario: te lo quitan todo. Rompe los barrotes y sal: los golems van a por ti. Haz clic al alcalde con el doble de la multa: deja de buscarte y te devuelve tus cosas.
  4. Con la lupa exclusiva, de noche, busca un aldeano encapuchado (si algún ladrón ha robado la noche anterior); haz clic con la lupa en la mano: devuelve lo robado. Con un proveedor tramposo, igual: el contrato se rompe.

## Hecho el 17 dic (mediodía, Daemon): el paso 5 en el núcleo (delitos), sin el juego
- Nuevo paquete `core/crime`: `Crime`, `CrimeTuning` y `Justice` (en `VillageLife.justice()`, guardada en `LifeState`). Testigos y opinión, multa (5 + el doble de lo robado), calabozo la segunda vez o si es grave (con el inventario confiscado), fianza y "en busca" al escapar.
- Aldeanos ladrones de noche (hambre o carácter), de la caja o del almacén de cualquier tienda menos la suya. Unos pocos pillados en el momento (multa o un día de calabozo sin trabajar). El resto, con `isThief`/`catchThief` para la lupa exclusiva.
- Proveedores tramposos en `Suppliers`: se quedan un 20 % y cobran todo; `isCheating`/`catchCheat` rompe el contrato y devuelve lo cobrado de más (aviso `CHEAT_CAUGHT`, con textos).
- Crónica: `PLAYER_JAILED`, `PLAYER_ESCAPED`, `THIEF_CAUGHT` (textos en los tres idiomas).
- Simulador: tabla "LOS LADRONES". 9 pruebas nuevas en `CrimeTest` (237 en total).
- **Falta**: todo lo del juego (testigos de verdad, el aviso a la vista, el calabozo con barrotes reforzados, confiscar y recuperar, el objeto para esconder, llaves, capucha y saco del ladrón, la lupa con ladrones y tramposos). Arte pedido a Daemon Designer.

## Hecho el 17 dic (mañana, Daemon, segunda parte): el día de mercado en el juego, sin probar por Marc
- **Vendedores de fuera** (`world/Vendors.java`): el día de mercado, mientras las tiendas están abiertas (de 7 de la mañana a 5 de la tarde), en cada **parada libre** del mercado aparece un **vendedor ambulante** quieto, con el género que le dio el núcleo (lo que la aldea usa y nadie del pueblo hace ni vende). Clic derecho: su puesto, con la misma pantalla de compra que los tenderos vecinos. Se va al cerrar y no se guarda: si se reinicia el juego, vuelve con el día. Como son vendedores ambulantes y no aldeanos, no cuentan como vecinos.
- El juego ya le dice al núcleo cuántas paradas libres hay. Hasta ahora le decía 0 y no venía ningún vendedor, ni siquiera en las cuentas.
- **Lupa exclusiva**: objeto nuevo con la textura que ya había dibujado Daemon Designer (`magnifier_exclusive.png`) y el nombre en el color de los objetos raros. El quiosquero la vende **solo el día de mercado**, por **45 esmeraldas más una lupa normal** (Marc dijo de 40 a 50; 45 es propuesta de Claude). Hace todo lo que hace la normal y además enseña, en la tarjeta de un productor, **qué parte de las entregas cumple**. Cazar tramposos espera al paso 5.
- Pruebas: la del quiosco comprueba que la exclusiva sale el día de mercado, una sola vez, y que al día siguiente se guarda.

## Hecho el 17 dic (mañana, Daemon): el paso 4 en el juego, sin probar por Marc
Todo en `world/Town.java`, salvo el desfase del calendario (`VillageLife.setCalendarOffset`).
- **Calendario del mundo**: cada aldea cuenta sus propios días desde que vive con el mod, así que el núcleo guarda cuánto se separa de los días del mundo. Así **todas las aldeas van a la misma fecha** y el día 0 del mundo es el 1 de primavera del año 1. Al amanecer, a quien esté en la aldea le sale por el chat si empieza estación, si es fiesta o si es día de mercado. `/busybusiness calendar`: la fecha, el día de mercado de la aldea más cercana y su próxima fiesta. Las productoras ya no sirven en fiesta.
- **Ayuntamiento** (propuesta de Claude: la versión sencilla, hecha con bloques por el mod, sin plantilla): una casa de 7 x 7 cerca de la campana, con la **mesa del alcalde**, estanterías, un **atril** y un farol. Fuera, el cartel "Ayuntamiento" encima de la puerta y el **calendario** al lado (día de la semana, día y estación, año y día de mercado), que se pone al día solo. Se levanta solo, como el mercado, con un jugador a 64 bloques.
- **El alcalde se muda**: deja la mesa de la casa de las oficinas (en su sitio queda una estantería) y se queda con la del ayuntamiento. Si la aldea no tenía alcalde, aparece uno. Propuesta de Claude: la plantilla de la casa de las oficinas **no la he cambiado**; las aldeas nuevas también nacen con la mesa del alcalde ahí y el alcalde se muda en cuanto se levanta el ayuntamiento.
- **Carta de vecindad**: con ayuntamiento propio la da **solo el alcalde**; el gestor te manda allí. Sin ayuntamiento, la sigue dando el gestor.
- **Crónica**: un libro escrito. La da el **atril** del ayuntamiento (clic derecho) y el **alcalde** cuando le hablas agachado. Se reescribe cada vez que lo abres. Tres líneas por página, con la fecha en negrita; caben 300 (la fundación y las últimas).
- **Fogata** junto a la campana: encendida de noche, apagada de día. Al anochecer (de 12000 a 13600 ticks) los adultos de la aldea van a sentarse alrededor (hasta 12) y luego se van a dormir. Si estás a 8 bloques del fuego a las 13000, cuenta para la fama (una vez por noche) y te cuentan las noticias de la crónica por el chat.
- **Cementerio**: una parcela vallada de 7 x 10, a 20 bloques o más de la campana, con camino de grava, puerta y un farol al fondo. Una lápida por muerto, con su cartel: nombre, oficio, nacimiento y muerte. Los de vejez, en piedra musgosa. Caben **16**: si hay más, se ven los 16 últimos (todos siguen en la crónica).
- `/busybusiness townhall`: levanta ya lo que falte (ayuntamiento, fogata y cementerio) en la aldea más cercana.
- **Sin hacer todavía**: "Abre tienda el jugador" no se apunta en la crónica. Los vendedores de fuera y la lupa exclusiva, hechos después (arriba).
- Pruebas: 228 del núcleo (una nueva: el calendario va por el mundo) y una de juego nueva, `aVillageRaisesItsTownHallAndTheMayorMovesIn`.

## Hecho el 17 dic (mañana, segunda parte): el paso 3 en el juego, sin probar por Marc
Cómo se juega (propuestas de Claude del 17 dic, en `DESIGN.md` 6, "En el juego"). Todo en `world/Reputation.java`.
1. **Encargos**: hablar **agachado** (mayúsculas + clic derecho) con un tendero de aldea dice su encargo del día; hablarle otra vez agachado lo acepta. Para traer género: volver con él en el inventario y hablarle agachado. Para llevar un paquete: te da un **paquete** con el nombre del destinatario; clic derecho con el paquete en la mano sobre ese vecino. Se cobra en esmeraldas. Si se pasa el plazo, aviso por el chat y el tendero se enfada.
2. **Carta de vecindad**: hablar agachado con el **gestor** (o el alcalde donde no hay gestor). Si la fama llega, te da la carta (objeto); si no, te dice que aún no te conocen bastante. Si te la retiran, aviso por el chat.
3. **Terreno**: comprar terreno en el ayuntamiento pide ser vecino. Quien ya tenía terreno en esa aldea antes de esta versión cuenta como vecino para siempre (se mira la primera noche, `VillageEntry.standingSettled`).
4. **Fama con la lupa**: en el resumen de la aldea (Tab), una línea debajo del panel: "Aquí eres vecino: te aprecian. Te tienen en mejor concepto: Alba Trigal, ...". Con palabras, sin números.
5. **Lo que mueve la opinión**: comprar a un tendero (+1 con él); cada noche, lo que cada cliente piensa de tu tienda tira un poco de lo que piensa de ti (a la larga, lo mismo: una tienda justa sube tu fama y una abusona la baja).
- **Sin hacer todavía**: los empleados (pagar bien o mal, despedir) no mueven la fama; ningún acto del jugador tiene testigos a 16 bloques (llegan con los delitos, paso 5).
- **Texturas provisionales**: el paquete usa la del saco de Minecraft y la carta la de la carta de presentación. Hace falta encargar `item/parcel.png` y `item/neighbour_letter.png`.
- Pruebas: 213 del núcleo y 32 de juego en verde. La prueba del mercado hace ahora un encargo entero (hablar, aceptar, traer o entregar, cobrar).

**Qué probar en el juego** (Marc):
1. En una aldea con mercado, agáchate y habla con un tendero: te dice su encargo. Otra vez agachado: aceptado.
2. Cúmplelo (trae el género o entrega el paquete al vecino que dice el paquete). Deberías cobrar esmeraldas.
3. Acepta otro y no lo hagas: a la noche siguiente, aviso de que se ha cansado de esperar.
4. Tab con la lupa en la mano: debajo del panel, tu nivel y cómo te ven.
5. Haz encargos unos días y habla agachado con el gestor: carta de vecindad. Antes de tenerla, comprar terreno en el ayuntamiento debería decir que hace falta ser vecino.

## Hecho el 17 dic (mañana, Shell desde el portátil): el paso 3 en el núcleo, sin el juego
Lo decidido por Marc el 17 dic y las cifras propuestas están en `DESIGN.md` 6, "El jugador como vecino".
1. **`core/life/Standing`** (una por aldea, `VillageLife.standing()`): la opinión de cada aldeano de cada jugador, la fama (media de los adultos), la carta de vecindad (`askForLetter`, se retira si la fama cae a la mitad), los que ya tenían terreno (`hadLandBefore`, vecinos para siempre), los rumores y los encargos.
2. **Encargos**: `offerOf(día, tienda)` da el encargo del día de esa tienda (traer género que vende y tiene poco, o llevar un paquete a un vecino); `take`, `done` (el género entra en la tienda y el tendero paga de la caja) y `giveUp`. Si no se hace a tiempo, se enfada el tendero.
3. **Rumores**: `deed(día, jugador, testigos, cambio)` para lo que alguien ve; `touch` para lo que solo nota uno (`bought` al comprar). Lo oído no pasa de 25.
4. **Cifras** en `StandingTuning`. **Guardado** en `LifeState.standing` (`save/StandingState`); los mundos de antes lo cargan vacío.
5. **Simulador**: tabla nueva "EL JUGADOR COMO VECINO" (`sim/NeighbourScenario`). Con un encargo al día, vecino en una semana; el honor no llega solo con encargos (lo comento en `DESIGN.md`, a decidir por Marc).
- Pruebas: 11 nuevas del núcleo (`StandingTest`), 211 en total, en verde.
- **El juego**: hecho en la segunda parte (arriba), salvo testigos y empleados.

## Hecho el 17 dic (madrugada, Shell desde el portátil): canas y mesa del mercado, sin probar por Marc
Conectadas dos de las texturas de Shell · Chat (`docs/ENTREGA_DISENO_VECINOS.md`).
1. **Canas**: `client/ElderLayer` pinta `elder_overlay.png` sobre los aldeanos que el núcleo cuenta como ancianos (los últimos 40 días de unos 300). Encima de la ropa de cualquier oficio; los gorros quedan por encima. El servidor dice al jugador quién es anciano (`network/EldersPayload`, desde `Neighbours.refresh`, a menos de 128 bloques de la campana).
2. **Mesa del mercado**: bloque nuevo `stall_table` (Mesa del mercado), con el faldón de rayas hacia el pasillo. Sustituye a las tres escaleras de abeto: las paradas ya montadas cambian las escaleras por mesas solas al cargar la aldea. Está en la pestaña de bloques funcionales y se puede poner a mano. No es bloque de trabajo: no da oficio.
- Pruebas: 200 del núcleo (entonces) y 32 de juego en verde. La de juego del mercado ahora comprueba la mesa y hacia dónde mira. Las canas no las cubre ninguna prueba (son solo dibujo).
- **Sin conectar todavía**: la mochila. (Vagabundo, nómada, cama de paja y petate: conectados el 18 dic.)

**Qué probar en el juego** (Marc):
1. Un mercado con tiendas: las mesas con el faldón hacia el pasillo, el cartel delante de la del centro y el género encima. En un mundo de antes, las escaleras se cambian solas.
2. Canas: hace falta un anciano. Lo rápido es una aldea vieja; si no, `/time add 24000` muchas veces cerca de una aldea. Mirar si algún gorro de oficio tapa las sienes (Shell · Chat avisó que puede pasar).

## Hecho el 16 dic (noche, Shell desde el portátil): el paso 2 entero, sin probar por Marc
La vida del núcleo ya mueve a los aldeanos del juego (`world/Lives.java`). Cómo se ve lo decidió Marc el 16 dic (`DESIGN.md` 6, "Nacer, morir, irse y llegar en el juego").
1. **La población ya no está congelada**: `Neighbours.peopleChange` (encendido; las pruebas de juego antiguas lo apagan en `freshVillage`).
2. **Nacimientos**: el núcleo decide y `Lives` crea el bebé junto a uno de sus padres, con el UUID de la persona del núcleo, su nombre y apellido, y tan pequeño como los días que le quedan (cada amanecer se le ajusta la edad; Minecraft lo hace crecer un día por día). **La crianza de Minecraft está cortada** en las aldeas vivas: un bebé que no sea del núcleo no entra en el mundo (`Lives.onEntityJoin`). Ojo: también corta los bebés de huevo de aldeano dentro de una aldea viva.
3. **Muertes**: al amanecer, humo donde estaba y la campana suena; se quita del mundo devolviendo cama y bloque de trabajo. **Marchas**: anda hacia fuera de la aldea y desaparece a 72 bloques de la campana (o a los 150 s si se atasca). **Llegadas** (pareja de fuera): aparece a 48 bloques y anda hasta la campana. Si la aldea no está cargada, pasa al cargarla: el que se fue no vuelve a entrar en el mundo. Lo pendiente se guarda con el mundo (`VillageEntry.moves`).
4. **El jugador cerca** (a 64 bloques de la campana) cuenta solo para el día que se vive ahora; los días perdidos se viven sin él, así que nadie se muere de viejo ni de hambre mientras no está.
5. **Al que se hace granjero** (cuando faltan manos en el campo) se le pone el oficio en el juego, con 1 de experiencia para que Minecraft no se lo quite.
6. **Gestor, banquero, alcalde, quiosquero y los trabajadores de las productoras no envejecen, ni se van, ni se mueren de hambre** (`VillageLife.setSteady`). Aceptado por Marc el 16 dic, de momento: sin ellos se paran las oficinas; cuando haya relevo (alguien que ocupe su puesto) se quita.
7. **Papeles con el nombre**: lista para contratar, contratos de suministro (en pantalla, en el papel y en su tooltip), recibos de la libreta y lupa dicen "Alba Trigal, Granjero". Los contratos en papel de antes siguen con el oficio.
8. Un niño muerto en el juego sale de las cuentas (`VillageLife.forgetChild`); los bebés del mod cuyos padres se fueron se van también.
- **No hecho**: si una tienda de vecino quiebra, la parada no pierde el toldo (sigue en "Por hacer" de `DESIGN.md` 6). La herencia cambia el tendero en el núcleo y el cartel de la parada lo pone al día `Market.furnish`; no lo he visto en el juego. Las canas: hechas el 17 dic, arriba.
- Pruebas: 2 nuevas del núcleo (200 en total) y 1 de juego, `peopleAreBornLeaveAndDieInTheWorld` (32 en total), todas en verde en el portátil. La llegada andando no la cubre ninguna prueba.

**Qué probar en el juego** (Marc):
1. Un mundo nuevo, acércate a una aldea y quédate cerca unos días (o `/time add 24000` varias veces). Con camas libres y comida acaban naciendo bebés con nombre al mirarlos de cerca.
2. Dale pan a dos aldeanos de una aldea viva: no deberían criar.
3. `/kill` a un bebé del mod: el `/busybusiness neighbours` del día siguiente no lo cuenta.
4. Si ves que alguien se va (hambre), debería andar hacia fuera y desaparecer lejos.
5. En la gestoría, "Personal" y "Proveedores": nombres en vez de solo el oficio.

**Dónde está cada cosa** (`neoforge/.../world/`): `Lives` (nacer, morir, irse, llegar), `Neighbours` (nombres, tenderos, horario, género a la vista), `StoreTrade` (la venta con la pantalla de intercambio), `Market` (paradas y mostrador), `ShopService` (el día de la aldea), `StaffService` (empleados). En el núcleo, `core/life`.

**Trampas ya pisadas**:
- No quitar a nadie del mundo desde dentro del recorrido de `Lives.WALKS` (se colgaba el servidor con `ConcurrentModificationException`).
- `finalizeSpawn` sin datos de grupo puede hacer bebé a un aldeano adulto por azar: pasar `AgeableMobGroupData(false)`.
- Un bloque de trabajo (barril, telar...) cerca de un aldeano sin oficio le da oficio. No usarlos de decoración en las paradas.
- Al quitarle el oficio a un aldeano hay que rehacerle también el "cerebro" (`refreshBrain`), o sigue buscando trabajo.
- Las pruebas de juego nuevas van en su propia tanda (`batch`), en pacífico y con el suelo liso; si no, se estorban con las otras.
- Construir encima de un aldeano lo asfixia: pasar siempre por `BuildingSite.freeTrapped`.

**Texturas**: el encargo `docs/PROMPT_DISENO_VECINOS.md` está entregado (`docs/ENTREGA_DISENO_VECINOS.md`). Conectadas canas y mesa del mercado (17 dic); el resto espera a que se programe lo suyo.

## Siguiente paso
**Nuevo rumbo (Marc, 16 dic)**: el mod pasará a llamarse **Ecosystem** y las aldeas tienen que funcionar sin el jugador. Sus ideas, los choques con lo ya hecho y un orden propuesto están en `DESIGN.md` 6. Marc ha cerrado las cuatro rondas de ideas y aprobado el orden de 8 pasos.
1. **Hecho en el núcleo**: la aldea vive sola (`core/life`: `VillageLife`, `Stores`, `Person`, `Names`, `LifeTuning`; `save/LifeState`; `sim/LifeScenario` y la última tabla de `:core:simulate`). 10 pruebas. Incluye la vejez (unos 300 días de vida) y las parejas que llegan de fuera. En el juego no está conectado.
2. **En el juego, primera parte (16 dic, sin probar por Marc)**: el mercado con paradas (`world/Market`), nombres de todos los aldeanos y tenderos en sus paradas con el género a la vista y venta con esmeraldas (`world/Neighbours`, `world/StoreTrade`). Detalle en `DESIGN.md` 6, "Los vecinos ya en el juego". `/busybusiness neighbours` lista las tiendas. 31 pruebas de juego. Vistas en aldeas reales de llanura, desierto, sabana y nieve (en la taiga no cabe el mercado y el tendero vende donde está).
   - **Arreglado: el dependiente cambiaba de oficio** sin parar si tenía un bloque de trabajo al lado. Al contratarlo se le quitaba el oficio, pero seguía buscando trabajo y reservaba el bloque. Ahora deja de buscar mientras trabaja y, al despedirlo, vuelve a buscar. Prueba de juego `anAssistantDoesNotTakeTheJobNextToThem`.
   - **Visto en la aldea nevada, sin aclarar**: un aldeano aparece ya metido en un bloque de nieve antes de que se monte nada y se asfixia. No es el mercado; puede ser de Minecraft o de otro edificio del mod.
3. **Hecha la segunda parte (16 dic, noche, sin probar por Marc)**: nacen, envejecen, mueren, heredan y se van en el juego. Detalle arriba, "Hecho el 16 dic (noche, Shell...)".
4. **Siguiente: paso 3, el jugador como vecino.** Concretado con Marc el 17 dic (`DESIGN.md` 6, "El jugador como vecino"): fama por aldea, carta de vecindad del alcalde (o del gestor), encargos de traer género y llevar pedidos dentro de la aldea, rumores dentro de la aldea, fama a la vista con la lupa, terreno ya comprado se queda. Las cifras son propuestas de Claude. **Hecho en el núcleo y en el juego el 17 dic** (arriba), sin probar por Marc.

5. **Paso 4, el ayuntamiento propio**: concretado con Marc el 17 dic y **hecho en el núcleo y el simulador** (`core/town`: `Calendar`, `Chronicle`, `Grave`, `TownTuning`; mercado, fogata, cementerio, crónica y festivos en `VillageLife`, `Stores`, `Village`, `Standing`, `Producers` y `Suppliers`). Detalle y propuestas de Claude en `DESIGN.md` 6, "Hecho en el núcleo". 13 pruebas nuevas (227 del núcleo) y las 32 de juego en verde. En el simulador, con mercado y festivos la aldea está igual o mejor (más servido, más bolsa, menos quiebras en las grandes). **Hecho en el juego el 17 dic** (arriba), con los vendedores de fuera y la lupa exclusiva. Sin probar por Marc.

**Las productoras están enteras en código.** Toca que Marc pruebe los pasos 2, 3 y 4 en el juego.

**El quiosco y las lupas** (empezado el 16 dic), en tres pasos:
1. **Hecho en código, sin probar por Marc**: el quiosco en 1 de cada 3 aldeas nuevas (`world/Kiosk`, plantilla de `tools/producer_buildings.py`), su mesa, el oficio de quiosquero y la lupa a la venta por 5 esmeraldas. `/busybusiness kiosk` levanta uno en una aldea ya hecha. Visto en un mundo real con la semilla de Marc: 18 de 51 aldeas lo tienen.
2. **Hecho en código, sin probar por Marc**: las fichas de la lupa (aldeano, mostrador, almacén, productor, carretero) y la línea verde. `world/Magnifier` decide en el servidor qué se ve y `client/MagnifierView` lo dibuja sobre la pantalla. Visto en un mundo real, menos la ficha del carretero y la lupa en la mano izquierda.
3. **Hecho en código, sin probar por Marc**: el resumen de la aldea (Tab con la lupa en la mano, `client/OverviewScreen`), el modo seguir (`core/village/Diary`, `client/DiaryScreen`) y el capítulo "La lupa" de la guía. `world/Analyst` prepara los datos en el servidor; el plano del ayuntamiento y el del resumen comparten `client/VillageMap`. Vistos en una aldea real, salvo el clic en una casa y las fichas de ayuda al pasar el ratón.

La lupa exclusiva espera al día de mercado, que no existe. Los tramposos esperan a que Marc decida su mecánica.

Orden de Marc (14 dic): **libro guía (hecho) → lo visual de la fase 1 (hecho el 14 y 15 dic: clientes que hacen cola y compran, carretero con mula) → la aldea viva** (por detallar con Marc antes de programar).
Nuevo (Marc, 15 dic): **las productoras** van después de los arreglos, y la **lupa del analista** (normal y exclusiva, del quiosco) está aprobada (`DESIGN.md` 5). La fiabilidad de los productores solo la enseña la lupa exclusiva.
0. **Entrega de diseño de Daemon (15 dic)**: está en `docs/ENTREGA_DISENO_15DIC.md`, sin commit. Trae productoras (4 edificios en `docs/edificios/fuente/producers.py`, bloques de trabajo, ropa, logos y nombres), el quiosco con las lupas, los tramposos y la textura del carretero. Nada está conectado al código todavía. El carretero ya lleva su ropa (`entity/carter.png`, 15 dic): `client/CarterRenderer` sustituye el dibujo del comerciante ambulante y elige la textura del carretero cuando el nombre es la clave `busybusiness.carter.name`; los demás comerciantes se ven como siempre. Falta que Marc lo vea en el juego. Las productoras son de 13×11 con zona de carga (decidido el 15 dic). El foso de la cantera va hundido (16 dic). Pendientes de Marc: las 5 propuestas de mecánica de los tramposos (sección 3 de la entrega).
0. Marc prueba la casa de las oficinas en un mundo nuevo (lista en el mensaje del 13 dic, noche). Las aldeas zombi se quedan sin ella (confirmado).
0. Marc prueba el día de la aldea (lista en el mensaje del 13 dic, noche: irse lejos 10 días y volver).
0. Marc prueba los empleados y el libro de caja en el juego (lista en el mensaje del 13 dic, noche) y decide las dos propuestas de `DESIGN.md` 4.10 (el mostrador da el libro; página completa el día que se va el contable).
1. Marc prueba las interfaces nuevas en el juego (lista en el mensaje del 13 dic) y decide si las aldeas tienen nombre.
Decidido por Marc el 12 dic: **primero se acaba la fase 1 en el juego**; la aldea viva (registro de noticias, ficha del aldeano, pregonero, periódico...) va después.
1. Marc prueba los proveedores en el juego (lista en el mensaje del 13 dic).
0. Marc prueba los mojones en verde y rojo (lista en el mensaje del 13 dic, noche).
0. Marc prueba las pantallas de la tienda y los papeles (listas en los mensajes del 14 dic: almacén, libreta, carta, contrato). Los commits están todos en GitHub salvo el del carretero.
0. Marc revisa los textos de la guía (`docs/GUIA_TEXTOS.md`) y encarga las texturas (`docs/PROMPT_TEXTURAS_GUIA.md`).
3. La fase 1 está entera en el juego, también lo visual. Propuesta: una partida entera en el simulador (sección 3 de punta a punta) cuando Marc haya probado lo de ahora. Decide Marc.

## Pendiente de Marc
- La nota de Obsidian ya recoge (14 dic, Claude Code) la casa de las oficinas, los mojones, el día de la aldea, los clientes, el trato justo hasta x1,25, el libro guía, las pantallas de la tienda y los papeles, y las preguntas de la licencia y del nombre de las aldeas. Las interfaces de las oficinas y los empleados ya estaban.
- Actualizar la nota de Obsidian con `DESIGN.md` 4.1 (autoconsumo), 4.2b, 4.4 (caducidad), 4.5 (banco), 4.8 (proveedores), 4.9 (libro de caja), 4.10 (empleados), 4.6 y 4.7 (ayuntamiento y terreno), 3 (gestoría) 4.4 (la tienda en el juego, caja por escrito), 4.1 (los demás oficios), 1 (sin compatibilidad con MCA: competencia, vanilla+) y 5 (ideas de aldea viva), 3 (la gestoría en el juego) y 4.1 (herreros recortados), 4.5 (el banco en el juego: carta, libreta nueva, recibos solo de la cuenta), 4.6 y 4.7 (el ayuntamiento y el terreno en el juego: alcalde, puesto donde el mostrador, sin protección; los trámites del terreno por la gestoría), 4.8 (los proveedores en el juego: almacén lleno, proveedor que desaparece).
- Probar Hex's Businesses una hora para ver qué hace y qué no repetir.

## Registro
- **2026-12-17**: paso 4 en el núcleo y el simulador: calendario, día de mercado por aldea (descuento, visitantes, vendedores de fuera), festivos, fogata, cementerio y crónica. 227 pruebas del núcleo y 32 de juego en verde. Daemon (Claude Code).
- **2026-12-17**: paso 4 concretado del todo con Marc (cementerio, crónica, festivos, carta de vecindad del alcalde, día de mercado por aldea con 15 %). Sin código. Daemon (Claude Code).
- **2026-12-17**: paso 4 (ayuntamiento propio) a medio concretar con Marc en `DESIGN.md` 6. Sin código. Shell (Claude Code, portátil).
- **2026-12-17**: paso 3 en el juego: encargos hablando agachado con los tenderos, paquete, carta de vecindad del gestor, terreno solo para vecinos, fama en la lupa, la tienda y las compras mueven la fama. Shell (Claude Code, portátil).
- **2026-12-17**: paso 3 en el núcleo: opinión de cada aldeano del jugador, fama, carta de vecindad, encargos de los tenderos y rumores, con tabla en el simulador. 11 pruebas nuevas (211). Shell (Claude Code, portátil).
- **2026-12-17**: paso 3 (el jugador como vecino) concretado con Marc en `DESIGN.md` 6. Shell (Claude Code, portátil).
- **2026-12-17**: canas en los ancianos y mesa del mercado propia en las paradas (adiós a las escaleras). Shell (Claude Code, portátil).
- **2026-12-16**: paso 2, segunda parte: los aldeanos del juego nacen, mueren en la cama, se van y llegan andando como decide el núcleo; crianza de Minecraft cortada en las aldeas vivas; papeles con el nombre. 2 pruebas del núcleo y 1 de juego nuevas. Shell (Claude Code, portátil).
- **2026-12-16**: paso 2, primera parte: vecinos con nombre y tiendas en el mercado con dinero de verdad; arreglado el dependiente que cambiaba de oficio. 2 pruebas del núcleo y 2 de juego nuevas. Claude Code.
- **2026-12-16**: paso 2 empezado, el **mercado** en el juego (`world/Market.java`): se monta solo, crece con la aldea y el puesto del jugador es una de sus paradas. Pendiente de que Marc lo pruebe. Faltan las tiendas de los vecinos. 1 prueba del núcleo y 1 de juego nuevas. Encargo de diseño en `docs/PROMPT_DISENO_VECINOS.md`. Claude Code.
- **2026-12-16**: nuevo rumbo (Ecosystem) decidido con Marc en cuatro rondas, y paso 1 en el núcleo: tiendas de vecinos, hambre por escalones, emigración, familias, nombres y herencia. Claude Code.
- **2026-12-16**: tercer paso del quiosco, resumen de la aldea y modo seguir; capítulo de la lupa en la guía; 6 pruebas del núcleo y 1 de juego nuevas. Claude Code.
- **2026-12-16**: segundo paso del quiosco, lo que se ve con la lupa y la línea verde; 1 prueba del núcleo y 1 de juego nuevas. Claude Code.
- **2026-12-16**: primer paso del quiosco (edificio, quiosquero, lupa a la venta) y pruebas de juego sin restos de jugadores de otras pruebas. Claude Code.
- **2026-12-16**: el ayuntamiento funda productoras cuando la aldea crece y su carro de dos mulas; 1 prueba del núcleo y 2 de juego nuevas (178 y 25). Claude Code.
- **2026-12-16**: libreta de contactos de la gestoría y contratos con productoras; 2 pruebas del núcleo y 1 de juego nuevas (177 y 23 en total). Claude Code.
- **2026-12-16**: arreglo: las aldeas grandes reservan parcela a su productora (antes 27 de 199 aldeas, ahora 46). Claude Code.
- **2026-12-16**: los edificios de las productoras en las aldeas nuevas, con sus bloques de trabajo, oficios y empresas; 4 pruebas de juego nuevas (22 en total). Claude Code.
- **2026-12-16**: las productoras en el núcleo y en el simulador, comida por raciones y obras con piedra; 22 pruebas nuevas (175 en total). Claude Code.
- **2026-12-15**: texturas de la guía conectadas; encargos de diseño de productoras, quiosco y lupas, y tramposos. Claude Code.
- **2026-12-15**: decisiones de Marc en `DESIGN.md` 5: lupa del analista (normal y exclusiva, del quiosco) y productoras. Claude Code.
- **2026-12-15**: arreglos: vaivén de los clientes, letreros de compra y descarga, lotes del almacén en montones propios. Claude Code.
- **2026-12-15**: el carretero con la mula que trae las entregas si estás cerca. Claude Code.
- **2026-12-14**: los clientes de la cola compran de verdad (DESIGN 4.3) sin comprar dos veces el mismo día. Claude Code.
- **2026-12-14**: arreglo: no se podía hablar con el gestor de una aldea sin gestoría abierta (fallo de la guía, `guideIfMissing`); prueba de juego nueva, 17 en total. Claude Code.
- **2026-12-14**: clientes que andan al mostrador y hacen cola; arreglo del guardado de textos largos. Claude Code.
- **2026-12-14**: libro guía (Guía del emprendedor) con índice, 7 capítulos, glosario y cifras sacadas de los ajustes; el gestor la da gratis. Claude Code.
- **2026-12-14**: licencia como objeto de la gestoría, con su pantalla; libro de caja comprobado. Acaba el paso de las pantallas de la tienda y los papeles. Claude Code.
- **2026-12-14**: libreta, carta de presentación y contrato de suministro con su pantalla al usarlos (cuarta tanda de las pantallas); la libreta antigua sale anulada. Claude Code.
- **2026-12-14**: almacén con su propio menú y pantalla, puntos de frescura y días hasta caducar (tercera tanda de las pantallas de la tienda y los papeles); 1 prueba del núcleo nueva. Claude Code.
- **2026-12-14**: el núcleo cuenta los clientes de cada día (aldeanos distintos que pasan por la tienda) y el mostrador lo enseña; 1 prueba del núcleo nueva. Claude Code.
- **2026-12-13**: mostrador con el diseño nuevo (segunda tanda de las pantallas de la tienda y los papeles). Claude Code.
- **2026-12-13**: caja y pizarra con el diseño nuevo (primera tanda de las pantallas de la tienda y los papeles). Claude Code.
- **2026-12-13**: los mojones enseñan el terreno en verde o rojo con el motivo; 1 prueba de juego nueva (15). Claude Code.
- **2026-12-13**: la casa de las oficinas en las aldeas (una por aldea, no en las zombi), plantilla generada por `tools/office_building.py`, primeros mixins del mod; 2 pruebas de juego nuevas (14 en total). Claude Code.
- **2026-12-13**: el día de la aldea sin el tope de 7 días, con la campana cargada si hay empresa, y almacenes de mostradores descargados al día al volver; 3 pruebas de juego nuevas (12 en total). Claude Code.
- **2026-12-13**: empleados y libro de caja en el juego (personal en la gestoría, sueldos, recaudador hasta la mesa del banquero, contable, libro como objeto); 3 pruebas de juego nuevas y una del núcleo; el libro cuenta el día que se va el contable. 147 pruebas del núcleo y 9 de juego en verde. Claude Code.
- **2026-12-13**: interfaces nuevas de banco, gestoría con proveedores y ayuntamiento con plano; vista previa con capturas en 3 idiomas y 3 escalas. 140 pruebas del núcleo y 6 de juego en verde. Claude Code.
- **2026-12-13**: diseño y sprites de las interfaces de las oficinas (`docs/GUI_OFICINAS.md`, 38 sprites en `gui/sprites/office/`). Falta el código. Daemon.
- **2026-12-13**: los proveedores en el juego (firma en la gestoría, entrega en el almacén, copia del contrato, preaviso); 6 pruebas de juego. Claude Code.
- **2026-12-13**: el ayuntamiento y el terreno en el juego (alcalde, mojones, puestos, parcelas, hipoteca, embargos, ayuntamiento como gestoría); 5 pruebas de juego. Claude Code.
- **2026-12-13**: el banco en el juego (banquero, cuenta, libreta, carta de presentación, préstamos); guardado del banco, del registro de morosos y de los recibos en el núcleo; prueba de juego del banco. Claude Code.
- **2026-12-13**: conectadas las texturas de mostrador, almacén, caja (con frente orientado) y pizarra (panel fino). Claude Code.
- **2026-12-12**: la gestoría en el juego (mesa, gestor, alta, licencias, hoja de trámites); herreros recortados; dos pruebas de juego. Claude Code.
- **2026-12-12**: los 8 oficios de Minecraft que faltaban y 5 productos nuevos; escenario de aldea como las de Minecraft; el comando de la aldea enseña el oficio real. Ideas de aldea viva de Marc apuntadas. Claude Code.
- **2026-12-12**: la tienda en el juego: cuatro bloques, aldea por campana, día al amanecer, pantallas, guardado y una prueba de juego. Claude Code.
- **2026-12-13**: versión 2 de todas las texturas (22 caras, 5 objetos, ropa de gestor y banquero) y el modelo de la mesa del ayuntamiento ya usa las suyas. Daemon.
- **2026-12-13**: texturas propias de bloques, objetos y ropa de gestor y banquero (Daemon, skill `pixelart-minecraft`). Mostrador, almacén, caja y mesa de gestoría ya las usan en sus modelos. Pendiente para Claude Code en "Texturas pendientes de conectar". Daemon.
- **2026-12-12**: 8 texturas de ítems en borrador (`art/borradores/`) hechas con el skill `pixelart-minecraft`. Marc las retocará en Aseprite antes de pasarlas al mod. Daemon.
- **2026-12-12**: gestoría en el núcleo (`core/company`), tiendas con varios sectores, tesorería inicial en 50, límite del banco sin carta, 13 pruebas nuevas (125 en total). Claude Code.
- **2026-12-11**: Marc decide triplicar el precio del suelo. Escenario nuevo: empezar en el puesto y comprar el centro cuando se puede. 112 pruebas. Claude Code.
- **2026-12-11**: terreno y ayuntamiento en el núcleo (`core/land`), alcance de la tienda por zona, local perdido, la panadería en un puesto alquilado, 16 pruebas nuevas (110 en total). Claude Code.
- **2026-12-11**: empleados en el núcleo (`core/staff`), asistencia al mostrador, recaudador con asaltos, 16 pruebas nuevas (94 en total). Claude Code.
- **2026-12-11**: libro de caja en el núcleo (`core/cashbook`), recargos aparte en la libreta, reacciones de los clientes en la página del día, 11 pruebas nuevas (78 en total). Claude Code.
- **2026-12-11**: Marc confirma que la reputación cuenta solo a los clientes de la tienda. Claude Code.
- **2026-12-11**: caducidad del género por lotes, contratos con cantidades decimales y autoconsumo de los productores. La reputación pasa a contar solo a los clientes. Escenarios a 14 panes al día. 67 pruebas. Claude Code.
- **2026-12-11**: Marc confirma que los proveedores cobran el 60 % del precio justo. Claude Code.
- **2026-12-11**: proveedores de la aldea en el núcleo (`core/supply`), 12 pruebas de proveedores y 2 más de escenarios (60 en total). Claude Code.
- **2026-12-11**: Marc decide que, sin saldo para todo, los recibos se cobran por orden de vencimiento. Claude Code.
- **2026-12-11**: banco en el núcleo (`core/bank`), 19 pruebas del banco y 3 del escenario con banco (46 en total). Claude Code.
- **2026-12-11**: Marc confirma el trato justo hasta x1,25. Claude Code.
- **2026-12-11**: paso 2, reputación y gasto de los aldeanos en el núcleo, barrido de precios en el simulador, 13 pruebas nuevas (24 en total). Arreglado el orden aleatorio de la población. Claude Code.
- **2026-12-11**: paso 1, capa NeoForge mínima (`neoforge/`, jar-in-jar del núcleo, comando `/busybusiness simulate`). Compila y arranca. Marc ha probado `/busybusiness simulate` en el cliente de desarrollo: sale el resumen con las mismas cifras que `:core:simulate`. Falta probar el jar en un Minecraft normal. Claude Code.
- **2026-12-11**: paso 0, entorno comprobado (Java 21, `JAVA_HOME`). `:core:test` 11/11 en verde y `:core:simulate` da los mismos resultados que antes. Claude Code.
- **2026-12-11**: primer núcleo y simulador en `core/`, 11 pruebas. Daemon.
- **2026-12-11**: repo creado en GitHub (público, MIT). Daemon.
- **2026-12-11**: creada la memoria del repo (`CLAUDE.md`, `DESIGN.md`, este archivo). Daemon.
