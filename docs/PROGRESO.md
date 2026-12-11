# Progreso

## Estado (11 dic 2026)
- Diseño de la fase 1 cerrado salvo las cifras (ver `DESIGN.md`).
- Repo `github.com/marcbalastegui/busy-business` creado (público, MIT).
- **Primer núcleo en `core/`** (Java 21 puro): catálogo de productos y profesiones, aldeanos con bolsa y despensa, demanda por profesión con saturación, lonja, tienda (almacén, mostrador, caja, vacaciones, página del día) y **simulador** con 5 escenarios. 11 pruebas automáticas, todas en verde.
- Todas las cifras (`DefaultCatalog`, `Tuning`) son **provisionales**.

## Comandos (PowerShell, en la carpeta del repo)
- Pruebas: `.\gradlew.bat :core:test`
- Simulador: `.\gradlew.bat :core:simulate`

## Lo que ha encontrado el simulador (11 dic)
1. **Arreglado**: con la lonja hundida por pan sin vender, los aldeanos morían de hambre con la bolsa llena porque el pan "les parecía caro". Ahora el precio máximo se ancla al mayor entre la lonja y el valor base, y el hambre sube lo que están dispuestos a pagar.
2. **Abierto, decide Marc**: **abusar del precio sale rentable**. Con el pan a x2,5 el beneficio es mayor que a precio justo, aunque haya aldeanos con hambre cada día. Hace falta un castigo en la fase 1 (reputación, clientes que dejan de venir).
3. **Abierto, decide Marc**: **la bolsa de los aldeanos crece sin parar** (de 5 a 25-40 esmeraldas en 30 días): ganan más de lo que gastan. Sin sumideros habrá inflación.

## Siguiente paso
1. Decidir los dos puntos abiertos de arriba.
2. Banco (cuenta, domiciliaciones, préstamo) y proveedores de la aldea en el núcleo.
3. Después, la capa NeoForge (Claude Code en el PC de Marc).

## Pendiente de Marc
- Instalar JDK 21 (Temurin) con "Set JAVA_HOME variable" activado.
- Conectar la carpeta local con el repo y hacer el primer push.
- Probar Hex's Businesses una hora para ver qué hace y qué no repetir.

## Registro
- **2026-12-11**: primer núcleo y simulador en `core/`, 11 pruebas. Daemon.
- **2026-12-11**: repo creado en GitHub (público, MIT). Daemon.
- **2026-12-11**: creada la memoria del repo (`CLAUDE.md`, `DESIGN.md`, este archivo). Daemon.
