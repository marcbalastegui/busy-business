# Progreso

## Estado (11 dic 2026)
- Diseño de la fase 1 cerrado salvo las cifras (ver `DESIGN.md`).
- Repo `github.com/marcbalastegui/busy-business` creado (público, MIT).
- **Primer núcleo en `core/`** (Java 21 puro): catálogo de productos y profesiones, aldeanos con bolsa y despensa, demanda por profesión con saturación, lonja, tienda (almacén, mostrador, caja, vacaciones, página del día) y **simulador** con 5 escenarios. 11 pruebas automáticas, todas en verde.
- **Capa NeoForge mínima en `neoforge/`** (NeoForge 21.1.268 para Minecraft 1.21.1, ModDevGradle 2.0.150): el mod `busybusiness` carga, lleva el núcleo dentro de su jar (jar-in-jar) y tiene el comando de depuración `/busybusiness simulate`, que pasa el simulador y resume cada escenario en el chat (textos en es, ca y en).
- Todas las cifras (`DefaultCatalog`, `Tuning`) son **provisionales**.

## Comandos (PowerShell, en la carpeta del repo)
- Pruebas: `.\gradlew.bat :core:test`
- Simulador: `.\gradlew.bat :core:simulate`
- Compilar el mod: `.\gradlew.bat :neoforge:build` (el jar sale en `neoforge/build/libs/`)
- Abrir el juego de desarrollo: `.\gradlew.bat :neoforge:runClient`
- Comprobar que el mod arranca sin abrir ventana: `.\gradlew.bat :neoforge:runGameTestServer`. Acaba con el error "No test functions were given!" porque todavía no hay pruebas de juego: es normal. Lo que importa es la línea `Busy Business loaded (core: ...)`.

## Entorno (comprobado el 11 dic)
- JDK 21 (Temurin 21.0.13.1) descomprimido en `D:\Marc Data\02 Programas\JDK\...\jdk-21.0.13.1+2`, en el `PATH` y en `JAVA_HOME` (variable de usuario). Gradle 8.14.3 por el wrapper.
- Si una terminal no ve `JAVA_HOME`, es que se abrió antes de configurarlo: ciérrala y abre otra.

## Lo que ha encontrado el simulador (11 dic)
1. **Arreglado**: con la lonja hundida por pan sin vender, los aldeanos morían de hambre con la bolsa llena porque el pan "les parecía caro". Ahora el precio máximo se ancla al mayor entre la lonja y el valor base, y el hambre sube lo que están dispuestos a pagar.
2. **Decidido (11 dic): reputación en la fase 1** (ver `DESIGN.md` 4.2b). Era: **abusar del precio sale rentable**. Con el pan a x2,5 el beneficio es mayor que a precio justo, aunque haya aldeanos con hambre cada día. Hace falta un castigo en la fase 1 (reputación, clientes que dejan de venir).
3. **Decidido (11 dic): los aldeanos gastarán más** (ver `DESIGN.md` 4.2b). Era: **la bolsa de los aldeanos crece sin parar** (de 5 a 25-40 esmeraldas en 30 días): ganan más de lo que gastan. Sin sumideros habrá inflación.

## Siguiente paso
1. Reputación y gasto de los aldeanos en el núcleo (proponer diseño a Marc antes de programar).
2. Banco (cuenta, domiciliaciones, préstamo) y proveedores de la aldea en el núcleo.

## Pendiente de Marc
- Probar Hex's Businesses una hora para ver qué hace y qué no repetir.

## Registro
- **2026-12-11**: paso 1, capa NeoForge mínima (`neoforge/`, jar-in-jar del núcleo, comando `/busybusiness simulate`). Compila y arranca. Marc ha probado `/busybusiness simulate` en el cliente de desarrollo: sale el resumen con las mismas cifras que `:core:simulate`. Falta probar el jar en un Minecraft normal. Claude Code.
- **2026-12-11**: paso 0, entorno comprobado (Java 21, `JAVA_HOME`). `:core:test` 11/11 en verde y `:core:simulate` da los mismos resultados que antes. Claude Code.
- **2026-12-11**: primer núcleo y simulador en `core/`, 11 pruebas. Daemon.
- **2026-12-11**: repo creado en GitHub (público, MIT). Daemon.
- **2026-12-11**: creada la memoria del repo (`CLAUDE.md`, `DESIGN.md`, este archivo). Daemon.
