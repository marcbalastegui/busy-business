# Encargo de diseño: el vendedor de fuera (día de mercado)

Para pegar en el chat de Daemon Designer (o el que use la skill `pixelart-minecraft`). Lo decidido está en `DESIGN.md` 6 (vendedores de fuera) y en la petición de Marc tras su primera prueba (18 dic 2026). Las propuestas van marcadas.

---

Necesito arte para los **vendedores de fuera** del mod de Minecraft **Busy Business** (NeoForge 1.21.1, estilo vanilla+ de época, nada moderno).

**Cómo funciona:** el día de mercado de cada aldea llegan andando desde fuera uno o dos vendedores que no viven allí. Cada uno va a una parada libre del mercado (las de toldo de rayas rojas y blancas), monta su mostrador y vende de 7 de la mañana a 5 de la tarde lo que la aldea necesita y nadie del pueblo vende. Al cerrar, recogen y se van andando por donde vinieron.

## 1. La ropa del vendedor (lo importante)

- Usan el **modelo del comerciante errante**. Textura `entity/vendor.png`, 64 × 64, con el **mismo mapa UV que `entity/wandering_trader.png`** de vanilla. En cuanto el archivo exista, el juego la usa sola; mientras no exista, se ven como comerciantes errantes.
- Mercader de feria de época: delantal de cuero o de lona sobre una túnica, una bolsa de monedas al cinto, y un gorro de fieltro o un pañuelo en la cabeza.
- Que no se confunda con el comerciante errante (azul), el carretero (`entity/carter.png`) ni el excursionista (`entity/hiker.png`, verde musgo y marrón). *Propuesta de Claude*: tonos granate y ocre, que casan con el toldo rojo y blanco.

## 2. Opcional

- Un fardo o un cesto a la espalda, como la mochila de viaje (`travel_pack.png`), para que se vea que vienen de lejos. Si lo dibujas, dime si va pintado en la misma textura o como capa aparte.

## Entrega

- `textures/entity/vendor.png`, y una nota corta en `docs/ENTREGA_DISENO_VENDEDOR.md` con lo que has hecho.
