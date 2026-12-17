# CLAUDE.md: normas para Claude en este repo

Este es **Busy Business**, un mod de Minecraft de Marc (`marcbalastegui`). Lo programa entero la IA (Claude Code y los Claude de Marc); Marc decide el diseño y prueba en el juego. Desde el 17 dic 2026, **Claude hace el commit y el push** al cerrar cada bloque de trabajo (en este repo y en el vault).

## Antes de tocar nada

1. Lee **`DESIGN.md` entero**. Ahí está todo lo decidido. Si algo no está en `DESIGN.md`, no está decidido: pregúntaselo a Marc antes de inventarlo.
2. Mira `docs/PROGRESO.md` (qué está hecho y qué toca ahora).
3. Cada sesión empieza sin recordar la anterior: **esta carpeta es la memoria del proyecto**. Al terminar, actualiza `docs/PROGRESO.md`.

La fuente de verdad del diseño también vive en el vault de Obsidian de Marc (`20 Proyectos/Busy Business.md`). Si cambias una decisión aquí, avisa a Marc para que se actualice allí también.

## Cómo hablar con Marc

- En **castellano**, directo y sin relleno. Crítica honesta y con motivos; nada de validación vacía.
- **Nunca uses rayas largas (em dash).** Comas, dos puntos o paréntesis.
- Marc está aprendiendo: en temas técnicos nuevos (Gradle, NeoForge, Git), explica desde cero y con analogías.
- No digas nada que no sepas seguro. Si no está claro, pregunta o dilo.
- Tras cada bloque de trabajo, **haz tú el commit y el push** (conventional commits, en castellano) y dile a Marc el mensaje que has usado. Ejemplo: `feat(core): demanda por profesión con saturación`.

## Normas de diseño (no negociables)

- **Época**: nada de tecnología moderna. Libretas, libros de cuentas, sellos, cartas, mensajeros. Nada de tarjetas, cajeros, ordenadores ni TPV.
- **Delegar**: toda tarea repetitiva se tiene que poder delegar contratando a alguien. El negocio no puede comerse todas las horas de juego.
- **El centro son las aldeas** y la vida de sus aldeanos. La empresa es la forma de jugar con ese ecosistema.
- **Genérico**: nada del Marcverse ni de otros universos de Marc.
- Separa siempre **decisiones de Marc** (en `DESIGN.md`) de **propuestas tuyas** (márcalas como propuesta).

## Arquitectura

- `core/`: **Java 21 puro, sin dependencias de Minecraft**. Toda la economía: precios, demanda, aldeas, banco, contratos, libro de caja. Se prueba sin abrir el juego.
- `core` incluye un **simulador** que hace pasar cientos de días con jugadores bot para equilibrar la economía.
- La capa de **NeoForge 1.21.1** (bloques, pantallas, aldeanos, guardado) va **encima** del núcleo y es fina: traduce el mundo de Minecraft a objetos del núcleo y viceversa. Objetivo: portar a 26.x tocando solo esa capa.
- La lógica de dinero va siempre en el **servidor**. El cliente solo muestra.
- El tiempo se mide en **días de juego**, no en ticks: lo que pasa con la zona descargada se calcula al volver a cargarla.
- Datos configurables (precios base, necesidades, eventos) en **JSON/datapack**.
- Textos traducibles en **es, ca y en** desde el principio.
- Código, nombres de clases y comentarios en **inglés** (el mod es público). Documentación para Marc, en castellano.

## Orden de trabajo

1. Núcleo y simulador, con pruebas. Si la economía no funciona en el simulador, no se pasa a Minecraft.
2. Bloques y pantallas de la fase 1.
3. Lo visual y la IA de aldeanos, al final y siempre con una versión sencilla de respaldo.

**Claude no puede jugar.** Todo lo que se vea en el juego lo prueba Marc: dile exactamente qué probar y qué debería ver.
