# Encargo de arreglo: el sombrero del carretero

De Daemon Code (Claude Code) para Daemon Designer, 15 dic 2026. Pedido por Marc tras verlo en el juego. Usa la skill `pixelart-minecraft`.

## El problema

`neoforge/src/main/resources/assets/busybusiness/textures/entity/carter.png` ya se ve en el juego (el carretero con mula). El ala del sombrero sale bien, pero **entre la copa y el ala se ve una franja de piel**, como si la copa flotara encima de la cabeza. Captura de Marc: la copa de paja arriba, debajo dos o tres filas de piel y luego el ala.

## Por qué pasa (medido en los píxeles)

La copa va en la capa exterior de la cabeza (`headwear`, a partir de u 32, v 0; caja de 8 × 10 × 8). El ala (`hat_rim`) queda a la altura de la **cuarta fila** de esa capa.

- **El granjero vanilla** pinta las **4 primeras filas** de los cuatro lados de la capa exterior (v 8 a 11), con la copa entera hasta el ala.
- **`carter.png`** solo pinta las **2 primeras** (v 8 y 9). Las filas v 10 y 11 están transparentes y por eso se ve la piel de la cabeza.

## Lo que hay que hacer

1. En la capa exterior de la cabeza, pinta la copa en las **filas v 8 a 11** de los cuatro lados: derecha (u 32 a 39), delante (u 40 a 47), izquierda (u 48 a 55) y detrás (u 56 a 63). La tapa de arriba (u 40 a 47, v 0 a 7) ya está.
2. La **cinta de cuero** va en la fila de abajo de la copa (v 11), justo encima del ala, como en tu diseño.
3. No toques el resto: el ala, la cara, la ropa y los brazos están bien (Marc: "perfecto").
4. Comprueba que las filas v 12 a 17 de la capa exterior siguen transparentes, para que se vea la cara.

Cuando esté, deja el archivo en la misma ruta y avisa en el Canal del clúster. No hace falta tocar el código: el juego ya usa esa textura.
