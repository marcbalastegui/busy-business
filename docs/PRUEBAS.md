# Pruebas en el juego

Actualizado el 26 dic 2026. Solo está lo que falta por mirar a mano, en el orden más cómodo para hacerlo de una sentada.

**Cómo usarlo**: `[x]` si va bien. Si falla, déjala sin marcar y escribe debajo `FALLO:` con lo que has visto.

## Preparar el mundo

1. Mundo nuevo, **creativo**, con **trucos** activados y **semilla `1`**.
2. Ve a la aldea: `/tp @s -930 77 -608`. En otro mundo: `/busybusiness locate`, que ahora también dice la más cercana sin visitar. Pulsa las coordenadas para copiarlas.
3. Para que no molesten los monstruos: `/gamerule doMobSpawning false`
4. Para poner la mañana: `/time set day`

## A. Repetir lo arreglado (de día)

Ya pasadas y quitadas de la lista: escoba, golpes de martillo, balcones, lava en la plaza, pulso ganado, cruces en la calle, encima de los bloques, efectos del camello, camello de día, farolillo, beerman, día de mercado, forma del golem bombero, lava en la taberna y tonos de piel.

- [ ] **1. Pasar junto a un puesto.** Mira un rato los puestos con vendedor.
  Debes ver: nadie se mete detrás del mostrador ni se queda empujando al vendedor. Quien va al otro lado, lo rodea.
- [ ] **2. Guardar la compra.** Escribe `/busybusiness shopping` tres o cuatro veces y sigue a quien diga el chat.
  Debes ver: entra por la puerta de la calle de su casa, sube si vive arriba, abre el cofre, mete la zanahoria y lo cierra. El cofre está en su misma planta.
- [ ] **3. Productoras.** Entra en una entre las 7:00 y las 17:00 (`/time set 2000`).
  Debes ver: los trabajadores están dentro, casi siempre junto a su bloque. Solo sale uno, siempre el mismo. Con la lupa pone "Transportista: lleva los sacos".

## B. Nuevo de esta tanda

- [ ] **4. Sacos a los puestos.** De día, quédate cerca del mercado un par de minutos entre las 7:00 y las 11:00 (`/time set 1000`). Hace falta que hayas pasado una noche en la aldea.
  Debes ver: cada poco llega un transportista con el saco. Trae hasta 16 y puede pasar por tres puestos en el mismo viaje.
  Vacía un artículo entero de un puesto y espera el siguiente saco. Debes ver: sale en verde lo que deja ("+8 Pan") y, al abrir el puesto, ese artículo vuelve a estar a la venta.
- [ ] **5. Cuesta con hojas.** Mira la calle que sube junto a la casa de Elma Colmena, bajo el árbol.
  Debes ver: nadie se queda en fila contra el escalón. Suben por al lado.
- [ ] **6. Bomberos.** Vacía un cubo de lava en un dormitorio de un piso de arriba.
  Debes ver: acuden varios (dos en una aldea mediana, hasta cuatro en una grande) y ninguno se queda atascado en un escalón. De cerca, el cinturón, la manguera y el cubo ya no parpadean.
- [ ] **7. Vendedor de fuera.** Sigue a uno cuando cierra el mercado.
  Debes ver: sale andando de la aldea. No desaparece mientras lo miras de cerca.
- [ ] **8. Gestor, banquero y alcalde.** Vale tu mundo de siempre. Acércate al ayuntamiento y entra en las oficinas entre las 6:30 y las 17:30.
  Debes ver: si faltaba el gestor o el banquero, el chat dice que ha llegado uno nuevo al momento. Los tres están dentro, casi siempre sentados junto a su escritorio. No salen a mediodía.
- [ ] **9. Quién compra.** Mira las colas de los puestos por la mañana.
  Debes ver: sobre todo mayores, adolescentes y gente sin oficio. Nadie de las productoras.
- [ ] **10. Cuerpos.** Mira a la gente de la plaza.
  Debes ver: gordos, bajitos, altos y delgados, anchos, bajitos rechonchos y normales. Cada vecino tiene siempre el mismo. Los píxeles son cuadrados en todos, con barriga, papada, pecho o pliegues según el cuerpo, y la gema del cinturón mide lo mismo en todos. La ropa les encaja, también sentados y al hacer gestos.
- [ ] **11. Adolescentes.** Busca a alguien más bajo y delgado que un adulto y míralo con la lupa.
  Debes ver: pone "Adolescente". No trabajan, no van a la taberna ni le compran al camello. En una aldea nueva hay más que en una que ya tenías.

## C. Ultramarinos y casa de comidas

`/busybusiness shops` dice dónde está la puerta de cada local. Si no caben junto a una calle, no se construyen.

- [ ] **C1. Los dos locales.** Quédate un minuto cerca de la campana, en una aldea nueva y en una que ya tuvieras.
  Debes ver: aparecen los dos edificios, con su puerta a la calle, mostrador, caja y almacén.
- [ ] **C2. Ultramarinos.** Entra por la mañana (`/time set 1500`) y quédate un par de minutos.
  Debes ver: el tendero está detrás del mostrador, con el género encima. La gente entra, espera su turno, compra y se va. Tú también puedes comprarle.
- [ ] **C3. Casa de comidas.** Entra a mediodía (`/time set 5500`) y quédate dos minutos.
  Debes ver: la gente pide en el mostrador, se sienta en una mesa libre, come con el plato delante y se va. Nadie se sube a las mesas.
- [ ] **C4. No son tuyos.** Haz clic en la caja y en el almacén de cualquiera de los dos.
  Debes ver: un mensaje dice cuánto dinero hay en la caja y qué queda en el almacén. No se abren.

## D. Temporales (hace falta una tienda tuya abierta)

Necesitas una empresa del sector de **herramientas** y del de **comida**, cuenta en el banco y un puesto alquilado. Pon un almacén a ras de calle con 64 panes y unos cuantos paraguas (`/give @s busybusiness:umbrella 16`), y ponlos a la venta.

- [ ] **12. Aviso de inundación.** Por la mañana escribe `/busybusiness storm flood` y quédate cerca de la campana. **No pagues al mozo todavía.**
  Debes ver: un vecino va a la campana, la toca y grita el aviso. En el chat sale un botón dorado para pagar a un mozo.
- [ ] **13. Vender paraguas.** Ese mismo día, atiende tu mostrador.
  Debes ver: algún vecino te compra paraguas.
- [ ] **14. El día de la inundación.** Pasa al día siguiente con `/time add 1d` y ponte en la calle.
  Debes ver: cielo oscuro y lluvia. Unos corren a casa y los que te compraron paraguas los llevan abiertos. A media mañana sube el agua por las calles, sin entrar en las casas, y un mensaje dice cuánto género has perdido. A mediodía del otro día no queda agua.
- [ ] **15. Mozo.** Repite `/busybusiness storm flood` y ahora pulsa el botón.
  Debes ver: cobra 3 esmeraldas y un vecino va a tu tienda. Al día siguiente, con el agua arriba, un mensaje dice que no se ha perdido nada.

## Decisiones pendientes

- **D1. Cuenta de agresiones.** Ahora es por aldea, no caduca, y cada quinta vuelve a ser calabozo (5, 10, 15...).
- **D2. Adultos sin oficio.** Unos 30 de cada 100. Son los que se pueden contratar. ¿Menos?
- **D3. Cifras de los temporales.** Provisionales: frecuencia, 35 % de género perdido y 3 esmeraldas del mozo. Ver `docs/CRISIS.md`.
- **D4. Cifras del camello.** Provisionales: a cuántos les sienta mal cada sustancia, la ronda nocturna del golem (una de cada dos noches) y los 25 segundos que tarda en huir.

## Sin repasar

Las pruebas 17 a 53 del archivo antiguo (banco, puesto, personal, terreno, productoras, quiosco y lupa) hay que revisarlas contra esta versión antes de hacerlas.
