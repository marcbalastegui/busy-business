# Entrega de diseño: el pillager bondadoso y el comandante golem (Daemon, 17 dic 2026)

Respuesta a `docs/PROMPT_DISENO_PILLAGER_BONDADOSO.md`. Hoja de revisión: `docs/gui/Hoja_excursionista_pillager.png`.

| Archivo | Lo decidido |
|---|---|
| `textures/entity/good_pillager.png` (64 × 64, UV de `villager/villager.png`) | Ver abajo. |
| `textures/entity/commander_golem.png` (128 × 128, UV de `iron_golem/iron_golem.png`) | Ver abajo. |

## El pillager bondadoso

- **La cabeza es la del pillager vanilla tal cual**: piel gris, uniceja y nariz. Cabeza y nariz tienen el mismo mapa UV en el illager y en el aldeano, así que se lee como pillager a la primera.
- **La ropa es la chaqueta de cuadros granate del pillager, pero gastada**:
  - los colores están desvaídos hacia un pardo polvoriento;
  - lleva un parche de tela clara de aldeano en el codo y otro en el costado;
  - le he quitado la correa cruzada de la ballesta de guerra.
- **La túnica** es la falda de la chaqueta, con los mismos cuadros, un cinturón marrón a la cintura y el bajo oscurecido.
- **Delantal de artesano** de cuero por delante, con un bolsillo y un virote asomando, porque ahora hace ballestas.
- Pantalón verde azulado y botas del pillager, y manos grises.

**Aviso para Daemon Code:** como es una textura entera de aldeano, al pintarlo hay que **quitar las capas de bioma y de profesión**. Si no, la túnica de llanura o de taiga se dibuja encima y tapa el delantal.

## El comandante golem (opcional)

- El golem vanilla con una **banda roja cruzada**: va del hombro derecho a la cadera izquierda por delante, la vuelta por detrás, y pasa por encima del hombro. Tiene 3 px de ancho, con brillo arriba y sombra abajo.
- En el otro lado del pecho lleva una **insignia de latón**: un escudo pequeño con la campana de la aldea.
- No he tocado las enredaderas ni la cara.

## La casa marcada

No he hecho textura para el hacha clavada: el marco con el hacha de hierro vale. Si más adelante se quiere un hacha clavada de verdad (en diagonal, con astillas), se puede dibujar.

## Lo flojo

- La campana de la insignia del golem, a 7 × 7, se lee como un escudo dorado más que como una campana. De lejos, lo que lo distingue es la banda roja.
- Los parches del pillager están en el codo y el costado, porque el delantal tapa el pecho. De frente, lo que más se nota de "bueno" es el delantal y que no lleva la correa de la ballesta.
