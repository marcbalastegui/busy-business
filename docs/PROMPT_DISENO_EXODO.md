# Encargo de diseño: la fila del éxodo (paso 7)

Para pegar en el chat de Daemon Designer (o el que use la skill `pixelart-minecraft`). Lo decidido está en `DESIGN.md` 6, "Entre aldeas" (Marc, 17 dic 2026). Las propuestas van marcadas.

---

Necesito arte para el **éxodo** del mod de Minecraft **Busy Business** (NeoForge 1.21.1, aldeas que viven solas, estilo vanilla+ de época).

**Cómo funciona:** cuando a una aldea le pasa algo muy gordo (hambre larga, una ruina, una raid perdida), se marcha casi todo el mundo el mismo día, juntos. Marc lo quiere **cinematográfico**: "ver a todos en fila, con mochilas, bolsas, transportándose". Ahora salen en fila con un bulto o un cofre en las manos (los aldeanos enseñan en los brazos cruzados lo que llevan) y una mula cargada cada tres (un camello en el desierto).

## 1. La mochila de viaje (lo más importante)

- Una **capa** que se pinta encima del aldeano mientras va en la fila, como la ropa de los oficios: `entity/villager/travel_pack.png`, 64 × 64 con el mismo mapa UV que `entity/villager/villager.png` (solo lo que cambia; lo demás transparente).
- Un **petate o mochila de lona** a la espalda, atado con cuerdas, con algo colgando (una olla, una manta enrollada). Que se lea desde lejos y desde atrás.
- *Propuesta de Claude*: una versión por bioma (lona clara en llanura, tela de colores en sabana, piel en nieve y taiga, alforja en el desierto). Si es mucho, con una vale.

## 2. Opcional

- `item/travel_bundle.png`, 16 × 16: un hatillo de tela atado a un palo, para llevar en las manos en vez del saquito de vanilla.
