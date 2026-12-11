# Progreso

## Estado (11 dic 2026)
- Diseño de la fase 1 cerrado salvo las cifras (ver `DESIGN.md`).
- Repo `github.com/marcbalastegui/busy-business` creado (público, MIT).
- **Primer núcleo en `core/`** (Java 21 puro): catálogo de productos y profesiones, aldeanos con bolsa y despensa, demanda por profesión con saturación, lonja, tienda (almacén, mostrador, caja, vacaciones, página del día) y **simulador** con 5 escenarios. 11 pruebas automáticas, todas en verde.
- **Capa NeoForge mínima en `neoforge/`** (NeoForge 21.1.268 para Minecraft 1.21.1, ModDevGradle 2.0.150): el mod `busybusiness` carga, lleva el núcleo dentro de su jar (jar-in-jar) y tiene el comando de depuración `/busybusiness simulate`, que pasa el simulador y resume cada escenario en el chat (textos en es, ca y en).
- **Reputación y gasto de los aldeanos** (`DESIGN.md` 4.2b) en el núcleo: opinión de cada aldeano sobre cada tienda (habituales, desconfianza, boicot), impuesto vecinal con tesorería y obras, y colchón con caprichos. El simulador tiene ahora un **barrido de precios** (x0,8 a x3,0, 60 días, 5 semillas) y una tabla de estabilidad de la bolsa. 24 pruebas, todas en verde.
- **Banco en el núcleo** (`core/bank`, `DESIGN.md` 4.5): cuenta con libreta, recibos domiciliados con recargo y reintentos, préstamos con y sin garantía (interés plano, cuota semanal, devolución anticipada), impago en tres escalones hasta el embargo, historial por banco y registro de morosos compartido con retraso por distancia. El simulador tiene 3 escenarios de una panadería que vive del banco. 46 pruebas, todas en verde.
- **Proveedores de la aldea en el núcleo** (`core/supply`, `DESIGN.md` 4.8): tabla de producción por profesión, contratos con un aldeano concreto, entrega diaria con fiabilidad e indemnización, recibo semanal por el banco que paga al productor, suspensión por impago, rescisión y registro de morosos. La panadería de los escenarios con banco compra ya el pan a los granjeros con contratos. 60 pruebas, todas en verde.
- Todas las cifras (`DefaultCatalog`, `Tuning`, `BankTuning`, `SupplyTuning`) son **provisionales**.

## Comandos (PowerShell, en la carpeta del repo)
- Pruebas: `.\gradlew.bat :core:test`
- Simulador: `.\gradlew.bat :core:simulate`
- Compilar el mod: `.\gradlew.bat :neoforge:build` (el jar sale en `neoforge/build/libs/`)
- Abrir el juego de desarrollo: `.\gradlew.bat :neoforge:runClient`
- Comprobar que el mod arranca sin abrir ventana: `.\gradlew.bat :neoforge:runGameTestServer`. Acaba con el error "No test functions were given!" porque todavía no hay pruebas de juego: es normal. Lo que importa es la línea `Busy Business loaded (core: ...)`.

## Entorno (comprobado el 11 dic)
- JDK 21 (Temurin 21.0.13.1) descomprimido en `D:\Marc Data\02 Programas\JDK\...\jdk-21.0.13.1+2`, en el `PATH` y en `JAVA_HOME` (variable de usuario). Gradle 8.14.3 por el wrapper.
- Si una terminal no ve `JAVA_HOME`, es que se abrió antes de configurarlo: ciérrala y abre otra.

## Lo que ha encontrado el simulador
1. **Arreglado (11 dic)**: con la lonja hundida por pan sin vender, los aldeanos morían de hambre con la bolsa llena porque el pan "les parecía caro". Ahora el precio máximo se ancla al mayor entre la lonja y el valor base, y el hambre sube lo que están dispuestos a pagar.
2. **Arreglado (11 dic): abusar del precio ya no sale rentable.** En 60 días, el precio más rentable es x1,25 (241 de beneficio, reputación +53). x1,5 da 177, x2,5 da 40 y x3,0 da 72, todos con la reputación hundida (-60) y aldeanos con hambre. En 30 días, x2,5 empata con el precio justo (60 contra 60,5): el castigo tarda unas dos semanas en notarse.
3. **Arreglado (11 dic): la bolsa se estabiliza.** Sube los primeros 20-25 días y se queda entre 11 y 14 esmeraldas (antes llegaba a 25-40 en 30 días). Entre el día 30 y el 60 casi no se mueve.
4. **Arreglado (11 dic): el simulador no daba siempre lo mismo.** La población se guardaba en un `Map.of`, que cambia de orden cada vez que arranca Java. Ahora se recorre en orden alfabético y los resultados son idénticos en cada ejecución.

## Ojo con esto (visto en el simulador, sin decidir)
- **El banco suele cobrar antes que el proveedor** (decidido el 11 dic: se cobra por orden de vencimiento, sin prioridades). Desde que existen los proveedores, no pagarles ya tiene castigo: dejan de servir, te apuntan en el registro y el banco deja de prestarte sin garantía (escenario "Banco 3").
- **El género nunca se estropea.** Comprar de más sale casi gratis y quedarse sin género cuesta ventas y reputación. Por eso, comprando de más, un proveedor poco fiable puede salir a cuenta (con 20 panes al día, fiabilidad 0,6 deja más saldo que 1,0). Comprando lo que se vende (16 al día), la fiabilidad sí cuesta: 183,70 con 1,0, 117,82 con 0,9 y 73,10 con 0,6. Hará falta que el género caduque o se estropee (por decidir).
- **Las herramientas no se pueden contratar**: un herrero hace 0,5 azadas al día y el contrato pide unidades enteras al día. Habrá que permitir cantidades por semana o cambiar la cifra (por decidir).
- **El pan de los granjeros no da de comer a los aldeanos**: solo comen lo que compran en las tiendas, así que sin tienda pasan hambre aunque haya granjeros (por decidir).
- Los conceptos de la libreta son claves de traducción (`bank.entry.rent`...): faltan los textos en es, ca y en cuando el banco llegue al juego.
- La tesorería llega a su reserva (50) en pocos días y a partir de ahí todo el impuesto se va en obras. Cuando las obras tengan efecto en el juego habrá que equilibrarlo.
- En el escenario 1 la tienda recibe 20 panes al día y vende 16: el almacén se llena y la lonja baja a 0,28. Es cosa del escenario (entrega fija), no de la economía.

## Siguiente paso
1. Marc decide los tres puntos abiertos de "Ojo con esto" (género que caduca, herramientas por semana, pan de los granjeros para la aldea).
2. Lo que falta del núcleo de la fase 1: libro de caja, empleados (dependiente, recaudador, contable), terreno, ayuntamiento y gestoría. O empezar a llevar la tienda, el banco y los proveedores al juego. Decide Marc.

## Pendiente de Marc
- Actualizar la nota de Obsidian con `DESIGN.md` 4.5 (banco) y 4.8 (proveedores).
- Actualizar la nota de Obsidian con `DESIGN.md` 4.2b (reputación y gasto, trato justo hasta x1,25).
- Probar Hex's Businesses una hora para ver qué hace y qué no repetir.

## Registro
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
