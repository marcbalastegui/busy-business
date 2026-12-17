# Encargo de diseño: el pillager bondadoso y el comandante golem (paso 7)

Para pegar en el chat de Daemon Designer (o el que use la skill `pixelart-minecraft`). Lo decidido está en `DESIGN.md` 6, "Entre aldeas", puntos 2 y 7 (Marc, 17 dic 2026). Las propuestas van marcadas.

---

Necesito arte para dos personajes nuevos de las aldeas del mod de Minecraft **Busy Business** (NeoForge 1.21.1, estilo vanilla+ de época, nada moderno).

## 1. El pillager bondadoso (lo importante)

**Cómo funciona:** en algunas aldeas vive un pillager que dejó a los suyos. Vende ballestas y flechas y avisa cuando alguien trae el mal presagio de una raid. En una raid, los pillagers van a por él primero; si lo matan, le marcan la casa con un cartel "TRAITOR" y un hacha clavada en la pared.

- En el juego es un **aldeano** (modelo de aldeano vanilla, con nariz y brazos cruzados), no un pillager. Textura `entity/good_pillager.png`, 64 × 64, con el **mismo mapa UV que `entity/villager/villager.png`** de vanilla.
- Tiene que leerse como pillager a primera vista: **piel gris** de illager, cejas pobladas, y la ropa oscura de pillager (gris y marrón oscuro), pero **gastada y remendada**, sin el aire amenazador. *Propuesta de Claude*: un parche de tela clara de aldeano en la chaqueta y un delantal de artesano, porque ahora hace ballestas.
- Aviso: el juego aún no lo pinta. Cuando llegue la textura, Daemon Code la conecta (hace falta decirle al cliente cuál de los aldeanos es él). Mientras tanto se ve como un aldeano sin profesión con el nombre "X, el pillager".

## 2. El comandante golem (opcional)

**Cómo funciona:** un golem de hierro que vive en la puerta de la comisaría (el calabozo), cobra las multas y repone los golems de la aldea.

- Textura `entity/commander_golem.png`, 128 × 128, con el **mismo mapa UV que `entity/iron_golem/iron_golem.png`**.
- *Propuesta de Claude*: el mismo golem con una **banda roja cruzada** al pecho y una **insignia de latón** (escudo con una campana). Que se distinga de lejos de los golems normales.

## 3. La casa marcada

No hace falta arte: el cartel es de madera oscura con "TRAITOR" en rojo brillante, y el hacha es un marco con un hacha de hierro. Si queréis una textura propia para el hacha clavada, decidlo y lo cambiamos.

## Entrega

PNG en `neoforge/src/main/resources/assets/busybusiness/textures/entity/`, y una nota en `docs/ENTREGA_DISENO_PILLAGER.md` con lo que hayáis hecho.
