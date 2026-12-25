# Pruebas en el juego

Actualizado el 25 dic 2026, sobre la versión de GitHub (`3798166`) más los golems bomberos y los temporales. **Sustituye al PRUEBAS.md anterior**, que se hizo sobre una copia del 16 de diciembre.

**Cómo usarlo**: `[x]` si va bien. Si falla, déjala sin marcar y escribe debajo `FALLO:` con lo que has visto.

**Usa un mundo nuevo.** Los bordes, los lagos, los árboles ante la iglesia, la cama partida y la ausencia de aldeas normales solo cambian en terreno que se genere ahora.

1. Abre el juego: `.\gradlew.bat :neoforge:runClient`
2. Mundo nuevo, creativo y con trucos.
3. Busca una aldea: `/locate structure busybusiness:town`

## 1. Te tocan a ti (no las he podido ver bien)

- [ ] **1. Puesto del mercado.** Mira a alguien llegar a un mostrador a comprar.
  Debes ver: llega, se para y compra. Sin rebotar contra el mostrador.
- [ ] **2. Día de mercado.** Mira la fecha con `/busybusiness calendar` y ve a la plaza ese día por la mañana.
  Debes ver: bastante más gente que un día normal, comprando y mirando puestos.
- [ ] **3. Paseos.** Sigue a dos o tres vecinos por el centro.
  Debes ver: van a algo (mirar un puesto, leer el tablón, rezar), se paran un rato y se van.
- [ ] **4. Escoba.** Quédate junto a una tienda hasta que alguien barra.
  Debes ver: la escoba barre hacia el lado libre, sin atravesar el mostrador.
- [ ] **5. Martillo.** Mira a los que trabajan con martillo.
  Debes ver: golpean parados y delante de su bloque. Nunca encima ni andando.
- [ ] **6. Camello.** De noche, `/busybusiness dealer`, acércate a donde te diga y espera uno o dos minutos.
  Debes ver: algún vecino le compra, se va tambaleándose y acaba tirado en el suelo.
- [ ] **7. Farolillo.** Quédate en el mercado cuando se van los vendedores de fuera.
  Debes ver: el farolillo desaparece con el puesto. No queda ninguno flotando ni en el suelo.
- [ ] **8. Balcones.** Mira un rato una casa con balcón.
  Debes ver: salen al balcón y nadie salta la valla.
- [ ] **9. Vendedor de fuera.** Sigue a uno cuando se marcha.
  Debes ver: sale de la aldea sin quedarse atascado en la iglesia ni en otro edificio. **Esto no tiene prueba automática.**
- [ ] **10. Lava.** Pon un cubo de lava en la plaza.
  Debes ver: los de cerca huyen, suena la campana y sale un aviso encima del inventario. Uno o dos golems con casco y cubo van, la apagan y vuelven junto a la campana. A mí me tardaron unos 18 segundos.
  Con `/busybusiness fire` ves qué arde y a dónde va cada bombero.
- [ ] **11. Pulso ganado.** Échale un pulso al beerman y gánale.
  Debes ver: los brazos juntos, y al acabar desaparecen antes de que se levante. (Yo solo he visto perderlo.)
- [ ] **12. Aviso de inundación.** Con tu tienda abierta y un almacén a ras de calle, por la mañana escribe `/busybusiness storm flood` y quédate cerca de la campana.
  Debes ver: un vecino va a la campana, la toca y grita el aviso. En el chat sale un botón dorado para pagar a un mozo. Si lo pulsas, un vecino va a tu tienda.
- [ ] **13. El día de la inundación.** Al día siguiente, espera a media mañana en la calle.
  Debes ver: cielo oscuro y lluvia, gente que corre a casa y el agua subiendo por las calles, sin entrar en las casas. Si no pagaste al mozo, un mensaje dice cuánto género has perdido. A mediodía del otro día no queda agua.
- [ ] **14. Vender paraguas.** Pon paraguas a la venta en una tienda del sector de herramientas y repite el aviso con `/busybusiness storm rain`.
  Debes ver: la víspera te compran, y el día de la lluvia los llevan abiertos. **La compra en tu tienda no la he visto en el juego.**

## 2. Ya las he visto yo en el juego

- [x] Bordes de la aldea desde el aire: sin forma cuadrada.
- [x] El beerman se levanta y sirve por las mesas.
- [x] Pulso perdido: un brazo cada uno, manos juntas, nada flotando al acabar.
- [x] Entierro: ataúd del tamaño de un aldeano, el de delante va de espaldas mirando la caja, camino al cementerio sin árboles.
- [x] Multas: con 64 esmeraldas, cuatro agresiones cobradas (59, 54, 49, 44) y a la quinta viene el golem sin cobrar.
- [x] Escondido dentro de la taberna, el golem me saca a los 30 segundos y me lleva en brazos hasta la puerta del calabozo.
- [x] Bomberos: dos en una aldea de 100. Apagan la lava de la plaza y el puesto que ardía, vuelven a su sitio y la forja sigue encendida.
- [x] Temporales: el pregonero en la campana, el cielo oscuro, el agua por la plaza y las calles, y seco al día siguiente.
- [x] Paraguas: en la mano del jugador y abierto sobre la cabeza de un vecino.
- [x] Gestor y banquero dentro de su edificio. Sentarse solo lo ha comprobado la prueba automática.

## 3. Ya las probaste tú (versión anterior del archivo, 1 a 16)

- [x] Nombres, mercado, tenderos, género a la vista, comprar, agotar, compras entre vecinos, muerte de un tendero, etiquetas y guardado.
- [x] Oficinas, alta, papeles y guía.

Las 17 a 53 del archivo anterior (banco, puesto, personal, terreno, productoras, quiosco y lupa) siguen sin respuesta tuya. No las he revisado contra esta versión, así que las repaso antes de pasártelas.

## 4. Decisiones pendientes

- **D1. La cuenta de agresiones.** Ahora es por aldea, no caduca, y cada quinta vuelve a ser calabozo (5, 10, 15...).
- **D2. Adultos sin oficio.** En mi mundo nuevo: 72 de 100 al empezar, 30 a los pocos minutos y 29 de 102 al tercer día. Tus 35 de 101 entran en lo normal. Son los que puedes contratar. ¿Quieres menos?
- **D3. Cifras de los temporales.** Son mías: frecuencia, 35 % de género perdido y 3 esmeraldas del mozo. Ver `docs/CRISIS.md`.
