# Pruebas en el juego

Actualizado el 27 dic 2026. Solo está lo que falta por mirar a mano, en el orden más cómodo para hacerlo de una sentada.

**Cómo usarlo**: `[x]` si va bien. Si falla, déjala sin marcar y escribe debajo `FALLO:` con lo que has visto.

## Preparar el mundo

1. Mundo nuevo, **creativo**, con **trucos** activados y **semilla `1`**.
2. Ve a la aldea: `/tp @s -930 77 -608`. En otro mundo: `/busybusiness locate`, que ahora también dice la más cercana sin visitar. Pulsa las coordenadas para copiarlas.
3. Para que no molesten los monstruos: `/gamerule doMobSpawning false`
4. Para poner la mañana: `/time set day`

## 1. Los paraguas (unos 5 minutos)

Sirve tu mundo de siempre. La línea verde, el motivo de no comprar y los barriles ya están pasados.

- [ ] **4. Los paraguas.** Con el sector **Herramientas**, mira tu almacén con la lupa. Después escribe `/busybusiness storm flood 2` por la mañana.
  Debes ver: en la ficha, "Sin precio: no se vende" junto al paraguas, y en el chat un aviso si sigue sin precio. **Ponles 2 esmeraldas en el mostrador** y quédate al lado: en un par de minutos, alguien compra. Se lo queda la mitad de la aldea, como mucho uno por vecino.
  El mensaje del comando dice ahora: "Riada de nivel 2 (casi un bloque de agua): llega mañana. La aldea ya está avisada."

## 2. El temporal (unos 15 minutos)

Los tres niveles: `/busybusiness storm flood 1`, `2` o `3`. Así llega al día siguiente. Con `now` detrás llega ya y pone la hora justo antes de que suba el agua. Funciona en cualquier aldea, también donde no llueve nunca.

- [ ] **5. Nivel 1.** `/busybusiness storm flood 1 now`
  Debes ver: un palmo de agua, lluvia fuerte y alguna hoja o farol que sale volando.
- [ ] **6. Nivel 2.** Otro día, `/busybusiness storm flood 2 now`
  Debes ver: agua a la cintura, también en escaleras, losas y hoyos, una corriente que arrastra, olas, rayos y tejas que se rompen. Los puestos cierran y todos corren o nadan a casa, con paraguas o sin él, sin que la corriente se los lleve.
- [ ] **7. Nivel 3.** Otro día, `/busybusiness storm flood 3 now`, y ponte en la plaza.
  Debes ver: agua que te cubre, en la que nadas, buceas y te ahogas (pruébalo en supervivencia), olas grandes que te arrastran, niebla y rayos cada pocos segundos. Los animales nadan; se ahoga el que se queda debajo. **Dime si es bastante, demasiado, y si te va fluido.**
- [ ] **8. Después.** Pasa al día siguiente (`/time add 1d`) y quédate por la aldea.
  Debes ver: el agua baja a media mañana y los vecinos arreglan a martillazos lo que se rompió. Todo vuelve a su sitio. Lo que hayas construido tú cerca de tu tienda no se toca.
- [ ] **9. El mozo.** Con un almacén a ras de calle lleno, `/busybusiness storm flood 3` y pulsa el botón dorado del chat.
  Debes ver: cobra 3 esmeraldas y va a tu tienda. Al día siguiente no pierdes nada.
- [ ] **10. Paraguas con lluvia normal.** En una aldea donde llueva y con vecinos que ya tengan paraguas, `/weather rain` y luego `/weather clear`.
  Debes ver: lo abren al empezar y lo guardan al parar. Los demás siguen con lo suyo.

## Decisiones pendientes

- **D1. Cuenta de agresiones.** Ahora es por aldea, no caduca, y cada quinta vuelve a ser calabozo (5, 10, 15...).
- **D2. Adultos sin oficio.** Unos 30 de cada 100. Son los que se pueden contratar. ¿Menos?
- **D3. Cifras de los temporales.** Provisionales: 4 de cada 10 temporales traen riada y, de esas, 40 % de nivel 1, 40 % de nivel 2 y 20 % de nivel 3. Género perdido a ras de calle: 20, 35 y 60 %. Bloques rotos como mucho: 8, 60 y 160. El mozo, 3 esmeraldas.
- **D4. Cifras del camello.** Provisionales: a cuántos les sienta mal cada sustancia, la ronda nocturna del golem (una de cada dos noches) y los 25 segundos que tarda en huir.

## Sin repasar

Las pruebas 17 a 53 del archivo antiguo (banco, puesto, personal, terreno, productoras, quiosco y lupa) hay que revisarlas contra esta versión antes de hacerlas.
