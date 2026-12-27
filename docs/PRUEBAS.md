# Pruebas en el juego

Actualizado el 27 dic 2026. Solo está lo que falta por mirar a mano, en el orden más cómodo para hacerlo de una sentada.

**Cómo usarlo**: `[x]` si va bien. Si falla, déjala sin marcar y escribe debajo `FALLO:` con lo que has visto.

## Preparar el mundo

1. Mundo nuevo, **creativo**, con **trucos** activados y **semilla `1`**.
2. Ve a la aldea: `/tp @s -930 77 -608`. En otro mundo: `/busybusiness locate`, que ahora también dice la más cercana sin visitar. Pulsa las coordenadas para copiarlas.
3. Para que no molesten los monstruos: `/gamerule doMobSpawning false`
4. Para poner la mañana: `/time set day`

La aldea del desierto está en esa misma semilla: `/tp @s -11152 90 -2176`. **Tiene que ser un mundo nuevo**: los ya creados conservan la puerta vieja de la iglesia y las telarañas.

Aquí están solo las que fallaron, ya arregladas, y la 26, que es nueva.

## 1. La riada (unos 5 minutos)

- [ ] **12. El agua.** `/busybusiness storm flood 3 now` y date una vuelta, también fuera de la aldea.
  Debes ver: el agua a la misma altura en toda la aldea, también en las terrazas, y hasta unos 110 bloques de la campana. En el borde baja poco a poco, sin cortarse de golpe. **Dime si te va a tirones cuando sube.**

## 2. La aldea del desierto (unos 5 minutos)

- [ ] **18. La fogata.** Quédate un rato mirando a los que están alrededor del fuego.
  Debes ver: sentados y tranquilos, y nadie dentro de las llamas.
- [ ] **26. Iglesia, casa del creepy y pillagers.**
  Debes ver: la iglesia con un arco abierto en lugar de puerta, y gente que entra y sale sin atascarse. En la casa del creepy, ninguna telaraña en el aire. El pillager bueno lleva la ropa del bioma. **Los pillagers enemigos siguen como siempre: dime si los quieres también cambiados.**

## 3. Guardavientos (unos 15 minutos)

- [ ] **20. Un día normal.** Mira qué hacen sin fuego, y luego pon la noche con `/time set 14000` y `/time set 16000`.
  Debes ver: pasean por la aldea, siguen con farol al anochecer y se acuestan en su cama más tarde que los vecinos. Si prendes fuego a algo, van a apagarlo.
- [ ] **21. La víspera.** `/time set day` y luego `/busybusiness storm sand 3`
  Debes ver: al recoger los toldos se llevan también los faroles que cuelgan. Ninguno en el aire.
- [ ] **22. La peor.** `/busybusiness storm sand 3 now` y quédate en la calle.
  Debes ver: van primero a por la gente, y dejan las estacas para después.
- [ ] **25. Que les hagan caso.** En la misma tormenta, sigue a un guardavientos con un vecino.
  Debes ver: el vecino va detrás de él hasta la puerta de su casa y entra. Si se queda atrás, el guardavientos vuelve a por él.
- [ ] **24. La recogida.** `/time add 1d`
  Debes ver: quitan antes los paravientos y después cuelgan los toldos, con sus faroles. Nadie se queda encerrado.

## Decisiones pendientes

- **D1. Cuenta de agresiones.** Ahora es por aldea, no caduca, y cada quinta vuelve a ser calabozo (5, 10, 15...).
- **D2. Adultos sin oficio.** Unos 30 de cada 100. Son los que se pueden contratar. ¿Menos?
- **D3. Cifras de los temporales.** Provisionales: 4 de cada 10 temporales traen riada y, de esas, 40 % de nivel 1, 40 % de nivel 2 y 20 % de nivel 3. Género perdido a ras de calle: 20, 35 y 60 %. Bloques rotos como mucho: 8, 60 y 160. El mozo, 3 esmeraldas.
- **D4. Cifras del camello.** Provisionales: a cuántos les sienta mal cada sustancia, la ronda nocturna del golem (una de cada dos noches) y los 25 segundos que tarda en huir.
