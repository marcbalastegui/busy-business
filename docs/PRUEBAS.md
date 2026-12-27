# Pruebas en el juego

Actualizado el 27 dic 2026. Solo está lo que falta por mirar a mano, en el orden más cómodo para hacerlo de una sentada.

**Cómo usarlo**: `[x]` si va bien. Si falla, déjala sin marcar y escribe debajo `FALLO:` con lo que has visto.

## Preparar el mundo

1. Mundo nuevo, **creativo**, con **trucos** activados y **semilla `1`**.
2. Ve a la aldea: `/tp @s -930 77 -608`. En otro mundo: `/busybusiness locate`, que ahora también dice la más cercana sin visitar. Pulsa las coordenadas para copiarlas.
3. Para que no molesten los monstruos: `/gamerule doMobSpawning false`
4. Para poner la mañana: `/time set day`

**Más rápido**: en tu juego hay un mundo llamado `Pruebas`, con las dos aldeas ya hechas. Escribe `/function pruebas:11` (y el número que toque) y te pone en el sitio, con la hora y el tiempo de esa prueba. Hazlas en orden. La 17 no tiene comando: se ve después de la 16, con `/time add 1d`. La 25 son dos: `25a` y `25b`.

Las pruebas 1 a 10 (paraguas y riadas) están pasadas.

## 1. El refugio de los golems (unos 10 minutos)

Sirve tu mundo de siempre. La aldea levanta el refugio sola en un par de días de juego, si le queda sitio. Para no esperar: `/busybusiness shops`, y el chat dice dónde está.

- [ ] **11. El edificio.** Ve al refugio y entra.
  Debes ver: una casa de piedra con tejado oscuro, escalones delante y el suelo más alto que la calle. **Dime si te gusta y si está en buen sitio.**
- [ ] **12. Se meten.** Con el refugio ya hecho, `/busybusiness storm flood 3 now` y quédate en la plaza.
  Debes ver: los golems y el comandante dejan lo que hacen y van corriendo al refugio antes de que suba el agua. Desde la plaza tardan menos de un minuto. Van más estrechos, para caber por los callejones, así que pueden rozar alguna esquina.
- [ ] **13. El rescate.** En la misma riada, cuando el agua cubre.
  Debes ver: los bomberos van a por los vecinos que están en el agua, los cogen en brazos y los llevan a su casa. Después, a por ovejas, cerdos, gallinas y gatos, que llevan al refugio. Cuando no queda nadie, entran ellos.
- [ ] **14. Cuando pasa.** `/time add 1d`
  Debes ver: salen todos y los animales van donde quieren. No queda nadie en brazos de un bombero.

## 2. Las aldeas del desierto (unos 15 minutos)

Solo salen en terreno que no hayas pisado: las aldeas del desierto que ya tienes se quedan como están.

- [ ] **15. Una nacida con el mundo.** En la semilla `1`: `/tp @s -11152 90 -2176`. Date un paseo por fuera y por dentro.
  Debes ver: casas de adobe con azotea y toldos, un zoco con sus vendedores, el ayuntamiento de la cúpula verde, el templo de la cúpula de cobre con su torre, la casa de té, la torre de la guardia y palmeras. Nada de tejados en triángulo. **Dime si algún edificio no te convence.**
- [ ] **16. No hay dos iguales.** Con `/busybusiness layout` y el nombre pones cualquiera donde estés (tapa lo que haya, así que hazlo en un llano vacío y lejos de otra aldea). Son seis:
  `desert_souk` (zoco), `desert_oasis` (lago, sin zoco), `desert_both` (zoco y lago), `desert_pool` (lago, sin zoco ni templo), `desert_well` (pozo, sin zoco ni casa de té) y `desert_road` (zoco pequeño, sin templo).
- [ ] **17. Lo que falta, falta.** En una sin zoco, espera un par de días de juego (`/time add 1d`).
  Debes ver: la aldea no levanta un mercado por su cuenta. Sí levanta ultramarinos, casa de comidas y refugio, con el estilo del desierto.
- [ ] **18. Que se viva bien.** Quédate una mañana y una noche.
  Debes ver: cada uno en su sitio, gente en las mesas de la casa de té, y que de noche suben a dormir a las casas de dos pisos.

## 3. Gente del desierto y tormentas de arena (unos 20 minutos)

En una aldea del desierto con zoco, la de la prueba 15 vale.

- [ ] **19. La ropa.** Mira a los vecinos de cerca.
  Debes ver: seis ropas distintas (turbante, índigo, cuadros, velo, sombrero de paja y fez), y que cada uno lleva siempre la misma. Quien tiene oficio lleva además lo de su oficio. **Dime si alguna no te convence.**
- [ ] **20. Los guardavientos.** Están junto a la torre de la guardia.
  Debes ver: dos, o cuatro si la aldea es grande, con turbante y capa. No hay golems bomberos. Prende fuego a algo: van corriendo y lo apagan con arena.
- [ ] **21. La víspera.** `/time set day` y luego `/busybusiness storm sand 3`
  Debes ver: uno toca el cuerno junto a la campana y lo anuncia en el chat. Hacia mediodía empiezan a recoger los toldos y después montan paravientos de lona junto a los puestos.
- [ ] **22. La peor.** `/busybusiness storm sand 3 now` y quédate en la calle.
  Debes ver: el cielo se pone marrón y casi no se ve, la arena sube y todos corren a casa. Los guardavientos salen con farol y vuelven con los que se pierden. **Dime si ves demasiado o demasiado poco, y si te va a tirones.**
- [ ] **23. Los remolinos.** En la misma tormenta, espera un par de minutos. Métete en uno.
  Debes ver: te levanta y te empuja, sin hacerte daño. Se lleva faroles y cosas ligeras. Algún guardavientos clava una estaca delante y el remolino se deshace al llegar.
- [ ] **24. La recogida.** `/time add 1d`
  Debes ver: vuelven a colgar los toldos, quitan los paravientos y se llevan la arena a paladas. Tardan casi todo el día. Al final no queda nada.
- [ ] **25. Las otras dos.** `/busybusiness storm sand 1 now` y, otro día, `2 now`.
  Debes ver: con la 1, una calima con la aldea abierta. Con la 2, mucho menos alcance de vista, todo cerrado y sin remolinos.

Que los vecinos compran pañuelos la víspera y se los ponen en la calima está comprobado con pruebas automáticas.

## Decisiones pendientes

- **D1. Cuenta de agresiones.** Ahora es por aldea, no caduca, y cada quinta vuelve a ser calabozo (5, 10, 15...).
- **D2. Adultos sin oficio.** Unos 30 de cada 100. Son los que se pueden contratar. ¿Menos?
- **D3. Cifras de los temporales.** Provisionales: 4 de cada 10 temporales traen riada y, de esas, 40 % de nivel 1, 40 % de nivel 2 y 20 % de nivel 3. Género perdido a ras de calle: 20, 35 y 60 %. Bloques rotos como mucho: 8, 60 y 160. El mozo, 3 esmeraldas.
- **D4. Cifras del camello.** Provisionales: a cuántos les sienta mal cada sustancia, la ronda nocturna del golem (una de cada dos noches) y los 25 segundos que tarda en huir.

## Sin repasar

Las pruebas 17 a 53 del archivo antiguo (banco, puesto, personal, terreno, productoras, quiosco y lupa) hay que revisarlas contra esta versión antes de hacerlas.
