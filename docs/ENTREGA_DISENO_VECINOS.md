# Entrega de diseño: canas, mercado, vagabundo y nómada

De Shell · Chat, 16 dic 2026. Responde a `docs/PROMPT_DISENO_VECINOS.md`. Los 17 archivos están en su ruta con el nombre exacto, hechos con la skill `pixelart-minecraft`. Son **bocetos de calidad** para que Marc los retoque: ninguno está probado en el juego, porque el código que los usa aún no existe. Hoja con todo: `art/borradores/vecinos.png`.

| Archivo | Qué es y qué he decidido |
|---|---|
| `entity/villager/elder_overlay.png` | Solo la capa base de la cabeza: cejas blancas pobladas, pelo gris en sienes y nuca, mechones en la coronilla y arrugas junto a los ojos. La capa del sombrero queda vacía. Sin probar con los gorros de cada oficio: alguno puede tapar las sienes. |
| `block/stall_table_top.png` | Tablón de abeto tranquilo, para que se lea el género de encima. Canto claro arriba y abajo. |
| `block/stall_table_front.png` | Canto del tablero, faldón de rayas rojas y blancas de 4 px con el bajo redondeado y madera en sombra debajo. Las rayas casan de un bloque al siguiente. El cartel del centro tapa parte del faldón, nada importante. |
| `block/stall_table_side.png` | Igual que el frente, con los postes en los bordes. |
| `entity/villager/homeless.png` | Túnica gris parda apagada, parches de tela azul, verde y teja con puntadas, cuerda de cinturón, manta mostaza con raya oscura sobre los hombros y borde deshilachado, barba de días. |
| `entity/villager/homeless_hostile.png` | El mismo personaje más oscuro, manta granate, capucha de arpillera raída (con agujeros en el borde) y cejas en V. Se distingue del ladrón por el color: el ladrón es azul casi negro con pañuelo rojo; este es pardo. |
| `item/straw_bed.png` | Colchón de paja en 3/4 con almohada de saco y briznas sueltas. |
| `block/straw_bed_head_top.png` | Paja en hebras a lo largo de la cama, almohada de saco con las esquinas atadas y su sombra. |
| `block/straw_bed_foot_top.png` | La misma paja, con el borde de los pies más oscuro. Casa con la cabecera. |
| `block/straw_bed_side.png` | Solo las 4 filas de abajo, con puntas de paja asomando. El resto, transparente. |
| `entity/villager/nomad.png` | Capa de viaje verde azulada, pañuelo mostaza, correas de la mochila por delante y por detrás con hebilla de hierro, polvo del camino en el bajo, botas de cuero y piel curtida. **Sombrero de ala ancha** en el plano del ala del aldeano (u 30, v 47, el del sombrero del granjero): le da silueta propia de lejos. *Propuesta*: si no lo quieres, se borra esa zona y queda solo la copa. |
| `entity/backpack.png` | Los tres cubos con el desplegado de Minecraft. Cuerpo de lona con solapa de cuero, dos correas y hebillas en la cara "front" del desplegado (u 4, v 4); la cara "back" lleva los tirantes. **Quien programe**: si al montarla la solapa queda pegada a la espalda, hay que girar el modelo 180°, no la textura. Bolsillo de cuero. Cama enrollada de lana roja con espiral del forro en los extremos y dos correas. |
| `item/backpack.png` | Mochila de frente con la cama roja enrollada encima. |
| `item/bedroll.png` | Cama portátil enrollada, con la espiral a la vista y una correa. |
| `block/bedroll_head_top.png` | Saco de lana roja con el embozo del forro crudo a la cabecera y ribete de cuero. |
| `block/bedroll_foot_top.png` | La lana sigue, pies cerrados con costura de cuero. |
| `block/bedroll_side.png` | Solo las 2 filas de abajo: lana y cuero. |

**Lo más flojo, para retocar primero:** el pelo gris de las canas por los lados es algo plano; la manta del vagabundo normal tiene poco contraste con su túnica; la lona de la mochila tiene un grano demasiado manchado.
