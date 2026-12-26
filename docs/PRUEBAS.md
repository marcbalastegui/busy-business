# Pruebas en el juego

Actualizado el 26 dic 2026. Solo está lo que falta por mirar a mano, en el orden más cómodo para hacerlo de una sentada.

**Cómo usarlo**: `[x]` si va bien. Si falla, déjala sin marcar y escribe debajo `FALLO:` con lo que has visto.

## Preparar el mundo

1. Mundo nuevo, **creativo**, con **trucos** activados y **semilla `1`**.
2. Ve a la aldea: `/tp @s -930 77 -608`. Si ahí no hubiera aldea: `/locate structure busybusiness:town`.
3. Para que no molesten los monstruos: `/gamerule doMobSpawning false`
4. Para poner la mañana: `/time set day`

## A. Repetir lo arreglado (de día)

Ya pasadas y quitadas de la lista: escoba, golpes de martillo, balcones, lava en la plaza y pulso ganado.

- [ ] **1. Puesto del mercado.** Mira a varios comprar en el mismo puesto.
  Debes ver: cada uno se pone en su hueco del mostrador. Nadie se mete dentro de otro ni salta contra el puesto; quien va al otro lado lo rodea.
- [ ] **2. Cruces.** Mira a los vecinos cruzarse por la calle.
  Debes ver: se esquivan. Pueden rozarse un momento en una puerta estrecha, pero no atravesarse.
- [ ] **3. Guardar la compra.** Escribe `/busybusiness shopping` y sigue a quien diga el chat.
  Debes ver: va a su casa, abre el cofre, mete la zanahoria y lo cierra. Si abres tú el cofre, la zanahoria está dentro.
- [ ] **4. Encima de los bloques.** Mira a los herreros y al resto de oficios.
  Debes ver: trabajan de pie en el suelo, al lado del bloque. Si alguno se sube, baja en un par de segundos.

## B. Repetir lo arreglado (taberna y noche)

- [ ] **5. Beerman.** De noche escribe `/busybusiness tavern`, entra y pide una cerveza.
  Debes ver: está de pie detrás de la barra, llena la jarra de espaldas y te la pone. Para jugar a los dados o echar un pulso va andando a su mesa, y al acabar vuelve a la barra.
- [ ] **6. Lava en la taberna.** Pon un cubo de lava dentro.
  Debes ver: el beerman y los clientes salen a la calle. Un golem abre la puerta y la apaga desde fuera. Después el beerman vuelve a la barra. La madera que se haya quemado no se repone.
- [ ] **7. Camello, los efectos.** De noche (`/time set night`), escribe `/busybusiness dealer` y quédate cerca unos minutos.
  Debes ver: a unos no les hace nada y otros se ríen, vomitan, se marean o caen al suelo. A cada vecino la misma sustancia le sienta siempre igual.
- [ ] **8. Camello, se hace de día.** Con el camello allí, escribe `/time set day`.
  Debes ver: echa a correr, un golem va a por él y desaparece en menos de medio minuto. Los que estaban en el suelo se levantan.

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
- **D4. Cifras del camello.** Provisionales: a cuántos les sienta mal cada sustancia, la ronda nocturna del golem (una de cada dos noches) y los 25 segundos que tarda en huir.

## Sin repasar

Las pruebas 17 a 53 del archivo antiguo (banco, puesto, personal, terreno, productoras, quiosco y lupa) hay que revisarlas contra esta versión antes de hacerlas.
