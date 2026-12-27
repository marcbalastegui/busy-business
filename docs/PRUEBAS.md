# Pruebas en el juego

Actualizado el 27 dic 2026. Solo está lo que falta por mirar a mano, en el orden más cómodo para hacerlo de una sentada.

**Cómo usarlo**: `[x]` si va bien. Si falla, déjala sin marcar y escribe debajo `FALLO:` con lo que has visto.

## Preparar el mundo

1. Mundo nuevo, **creativo**, con **trucos** activados y **semilla `1`**.
2. Ve a la aldea: `/tp @s -930 77 -608`. En otro mundo: `/busybusiness locate`, que ahora también dice la más cercana sin visitar. Pulsa las coordenadas para copiarlas.
3. Para que no molesten los monstruos: `/gamerule doMobSpawning false`
4. Para poner la mañana: `/time set day`

## 1. Tu tienda (unos 10 minutos)

Sirve tu mundo de siempre. Las seis primeras de la lista anterior ya están pasadas.

- [ ] **1. La línea verde.** Con la lupa en la mano, mira un almacén tuyo sin hacer clic. Luego mira el mostrador.
  Debes ver: una línea verde de puntos entre los dos, mientras lo mires. Si tienes algo sin licencia, la ficha del almacén pone "Sin licencia: no se vende".
- [ ] **2. Por qué no compran.** Deja el estante sin pan y espera a que entre alguien. Luego pon pan a un precio muy alto.
  Debes ver: sobre su cabeza sale el motivo. "Quería Pan y no queda", "Pan: le parece caro", "No se fía de esta tienda" o "No le llega el dinero".
- [ ] **3. Los barriles.** Mira los del ultramarinos y la taberna, y a algún vecino sin oficio que pase por allí.
  Debes ver: siguen ahí, pero nadie se hace pescador con ellos. El que ya lo era por uno de esos barriles deja de serlo, salvo que ya le hayas comerciado.
- [ ] **4. Los paraguas.** Pide al gestor el sector **Herramientas**, pon 16 paraguas a la venta y escribe `/busybusiness storm flood 2` por la mañana.
  Debes ver: viene mucha más gente que otro día, se llevan más comida y algunos compran paraguas. Sin ese sector, el chat te avisa de que no se pueden vender.

## 2. El temporal (unos 15 minutos)

Los tres niveles: `/busybusiness storm flood 1`, `2` o `3`. Así llega al día siguiente. Con `now` detrás llega ya y pone la hora justo antes de que suba el agua.

- [ ] **5. Nivel 1.** `/busybusiness storm flood 1 now`
  Debes ver: un palmo de agua, lluvia fuerte y alguna hoja o farol que sale volando.
- [ ] **6. Nivel 2.** Otro día, `/busybusiness storm flood 2 now`
  Debes ver: agua a la cintura, olas, rayos y tejas que se rompen. Los puestos cierran y todos corren a casa, con paraguas o sin él.
- [ ] **7. Nivel 3.** Otro día, `/busybusiness storm flood 3 now`, y ponte en la plaza.
  Debes ver: agua por encima de un bloque, olas grandes que te empujan, niebla y rayos cada pocos segundos. **Dime si es bastante, demasiado, y si te va fluido.**
- [ ] **8. Después.** Pasa al día siguiente (`/time add 1d`) y quédate por la aldea.
  Debes ver: el agua baja a media mañana y los vecinos arreglan a martillazos lo que se rompió. Todo vuelve a su sitio. Lo que hayas construido tú cerca de tu tienda no se toca.
- [ ] **9. El mozo.** Con un almacén a ras de calle lleno, `/busybusiness storm flood 3` y pulsa el botón dorado del chat.
  Debes ver: cobra 3 esmeraldas y va a tu tienda. Al día siguiente no pierdes nada.

## Decisiones pendientes

- **D1. Cuenta de agresiones.** Ahora es por aldea, no caduca, y cada quinta vuelve a ser calabozo (5, 10, 15...).
- **D2. Adultos sin oficio.** Unos 30 de cada 100. Son los que se pueden contratar. ¿Menos?
- **D3. Cifras de los temporales.** Provisionales: 4 de cada 10 temporales traen riada y, de esas, 40 % de nivel 1, 40 % de nivel 2 y 20 % de nivel 3. Género perdido a ras de calle: 20, 35 y 60 %. Bloques rotos como mucho: 8, 60 y 160. El mozo, 3 esmeraldas.
- **D4. Cifras del camello.** Provisionales: a cuántos les sienta mal cada sustancia, la ronda nocturna del golem (una de cada dos noches) y los 25 segundos que tarda en huir.

## Sin repasar

Las pruebas 17 a 53 del archivo antiguo (banco, puesto, personal, terreno, productoras, quiosco y lupa) hay que revisarlas contra esta versión antes de hacerlas.
