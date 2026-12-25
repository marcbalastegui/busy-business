# Pruebas en el juego

Actualizado el 25 dic 2026. Solo está lo que falta por mirar a mano, en el orden más cómodo para hacerlo de una sentada.

**Cómo usarlo**: `[x]` si va bien. Si falla, déjala sin marcar y escribe debajo `FALLO:` con lo que has visto.

## Preparar el mundo

1. Mundo nuevo, **creativo**, con **trucos** activados y **semilla `1`**.
2. Ve a la aldea: `/tp @s -930 77 -608`. Si ahí no hubiera aldea: `/locate structure busybusiness:town`.
3. Para que no molesten los monstruos: `/gamerule doMobSpawning false`
4. Para poner la mañana: `/time set day`

## A. Pasear por el centro (de día)

- [ ] **1. Puesto del mercado.** Mira a alguien llegar a un mostrador a comprar.
  Debes ver: llega, se para y compra. Sin rebotar contra el mostrador.
- [ ] **2. Paseos.** Sigue a dos o tres vecinos.
  Debes ver: van a algo (mirar un puesto, leer el tablón, rezar), se paran un rato y se van.
- [ ] **3. Escoba.** Quédate junto a una tienda hasta que alguien barra.
  Debes ver: la escoba barre hacia el lado libre, sin atravesar el mostrador.
- [ ] **4. Martillo.** Mira a los que trabajan con martillo.
  Debes ver: golpean parados y delante de su bloque. Nunca encima ni andando.
- [ ] **5. Balcones.** Mira un rato una casa con balcón.
  Debes ver: salen al balcón y nadie salta la valla.
- [ ] **6. Lava.** Pon un cubo de lava en la plaza.
  Debes ver: los de cerca huyen, suena la campana y sale un aviso. Uno o dos golems con casco y cubo la apagan en menos de un minuto y vuelven junto a la campana.

## B. Taberna y noche

- [ ] **7. Pulso ganado.** Échale un pulso al beerman y gánale.
  Debes ver: los brazos juntos y, al acabar, desaparecen antes de que se levante.
- [ ] **8. Camello.** De noche (`/time set night`), escribe `/busybusiness dealer`, acércate a donde te diga y espera uno o dos minutos.
  Debes ver: algún vecino le compra, se va tambaleándose y acaba tirado en el suelo.

## C. Día de mercado

Mira qué día es con `/busybusiness calendar`. Para adelantar un día: `/time add 1d`.

- [ ] **9. Día de mercado.** Ve a la plaza ese día por la mañana.
  Debes ver: bastante más gente que un día normal, comprando y mirando puestos.
- [ ] **10. Vendedor de fuera.** Sigue a uno cuando se marcha.
  Debes ver: sale de la aldea sin quedarse atascado en la iglesia ni en otro edificio.
- [ ] **11. Farolillo.** Quédate en el mercado cuando se van los vendedores.
  Debes ver: el farolillo desaparece con el puesto. No queda ninguno flotando ni en el suelo.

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

## Sin repasar

Las pruebas 17 a 53 del archivo antiguo (banco, puesto, personal, terreno, productoras, quiosco y lupa) hay que revisarlas contra esta versión antes de hacerlas.
