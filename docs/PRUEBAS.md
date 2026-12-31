# Pruebas en el juego

Actualizado el 28 dic 2026. Solo está lo que falta por mirar a mano, en el orden más cómodo para hacerlo de una sentada.

**Cómo usarlo**: `[x]` si va bien. Si falla, déjala sin marcar y escribe debajo `FALLO:` con lo que has visto.

## Preparar el mundo

1. Mundo nuevo, **creativo**, con **trucos** activados y **semilla `1`**.
2. Ve a la aldea: `/tp @s -930 77 -608`. En otro mundo: `/busybusiness locate`, que ahora también dice la más cercana sin visitar. Pulsa las coordenadas para copiarlas.
3. Para que no molesten los monstruos: `/gamerule doMobSpawning false`
4. Para poner la mañana: `/time set day`

La aldea del desierto está en esa misma semilla: `/tp @s -11152 90 -2176`. **Tiene que ser un mundo nuevo**: los ya creados conservan la puerta vieja de la iglesia y las telarañas.

Aquí están solo las que fallaron, ya arregladas, y de la 26 a la 31, que son nuevas.

## 1. La riada (unos 5 minutos)

- [ ] **12. El agua.** `/busybusiness storm flood 3 now` y date una vuelta, también fuera de la aldea.
  Debes ver: el agua a la misma altura en toda la aldea, también en las terrazas, y hasta unos 110 bloques de la campana. En el borde baja poco a poco, sin cortarse de golpe. **Dime si te va a tirones cuando sube.**
- [ ] **27. Los bomberos.** En la misma riada, sigue a un golem bombero.
  Debes ver: no entra a refugiarse. Lleva en brazos a su casa a los vecinos que pilla el agua, luego a los que siguen en la calle y luego a los animales. Si no queda nadie, da vueltas por las calles. Los golems policía sí esperan en el refugio. **Con el nivel 3 anda por el fondo y el agua lo tapa: dime si te parece bien.**
- [ ] **28. La lluvia no vuelve.** Después de esa riada: `/time add 1d` y `/time set noon`, varias veces.
  Debes ver: deja de llover y no vuelve. Puede quedar un poco de agua en la calle, que se va sola en menos de un minuto.

## Los sonidos nuevos (unos 5 minutos)

Activa los subtítulos en Opciones, Accesibilidad: así ves también el nombre de lo que suena.

- [ ] **29. De uno en uno.** `/busybusiness sound choir`, y luego `whistle`, `mill`, `forge` y `mortar`.
  Debes oír: el coro con eco de iglesia y sin aplausos, un solo silbido, engranajes de madera, martillazos y un mortero. **Dime cuál está alto, bajo o no te gusta, y si el coro tiene ya bastante eco.**
- [ ] **30. En su sitio.** Quédate cerca de una productora por la mañana, unos minutos, y luego entra en el templo.
  Debes oír: algún silbido suelto cuando sale un saco hacia el mercado, nunca dos seguidos. En la panadería, los engranajes. En el templo, el coro, que se apaga al salir.
- [ ] **31. Los temporales.** Durante la riada de la 12, sal a la calle y entra en una casa. Lo mismo en el desierto con `/busybusiness storm sand 3 now`.
  Debes oír: el agua corriendo y el viento con arena, más flojos bajo techo. Se apagan poco a poco cuando acaba.

## El comandante golem nuevo (unos 3 minutos)

- [ ] **32. En la comisaría.** Mira al golem de la puerta de la comisaría. Luego pégale dos o tres veces en creativo.
  Debes ver: hierro azulado, yelmo con cresta, enredaderas por el lado izquierdo, y media cabeza más alto que los demás golems. Al andar no se le separan las piezas. Al pegarle le salen grietas oscuras, y ninguna fuera de sitio. En una riada, al entrar en el refugio la cresta roza el dintel de la puerta: dime si molesta.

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

## 4. Personajes nuevos por fuera (unos 10 minutos)

- [ ] **33. Beerman, creepy y gibberish.** Entra en la taberna, usa `/busybusiness gibberish` y luego `/busybusiness creepy`.
  Debes ver: los tres con su cuerpo. El beerman deja la jarra para echar un pulso o tirar un dardo y luego la recupera. El gibberish suelta el bastón al saludar. Fíjate en el pulso: que la mano del beerman llegue a la tuya y que la barriga no atraviese la mesa.
- [ ] **34. Ropa de los oficios.** Mira al alcalde, y a un oficio con gorro en una aldea del desierto y en una de nieve.
  Debes ver: el alcalde de burdeos y oro. Nadie con dos gorros a la vez.

## 5. Aldea del oeste (unos 10 minutos)

- [ ] **35. Pasear por ella.** Mundo nuevo con **semilla `3`**, creativo, y `/tp @s -5700 95 6474`. Para ver los otros trazados, en un llano grande: `/busybusiness layout west_main`, `west_cattle`, `west_camp` o `west_stop`.
  Debes ver: una calle mayor ancha de tierra con aceras de tablas y fachadas altas a los lados, el saloon y la oficina del sheriff. Entra en los edificios: que se pueda pasar por todas las puertas y que nadie se quede atascado. La gente lleva todavía ropa de la sabana.

- [ ] **53. El herrador.** En un mundo creativo nuevo, en un llano: `/busybusiness layout west_main`. Quédate cerca de la campana medio minuto (en espectador no funciona) y pon `/busybusiness farrier`: te dice dónde está. Ve a verlo de día.
  Debes ver: está en la cuadra, junto al yunque. A ratos martillea hierro al rojo con su martillo grande. Mientras no tenga textura, es de color arcilla.
- [ ] **54. Herrar el caballo.** En supervivencia, con 4 esmeraldas. Deja un caballo tuyo a la entrada de la cuadra, baja, habla con él y pulsa "Herrar el caballo". Corre antes y después para comparar. Luego `/time add 3d`.
  Debes ver: calienta el hierro, va hasta el caballo, le clava las herraduras y vuelve al yunque. El caballo corre un 20 % más. A los tres días se gastan y te avisa. Si te lo llevas a medias, te devuelve el dinero. **Dime si se nota la diferencia y si el precio te cuadra.**
- [ ] **55. Herrar las mulas.** Con una tienda tuya en esa aldea y 10 esmeraldas: "Herrar las mulas del reparto". Espera al reparto de la mañana.
  Debes ver: el transportista y las mulas van un 30 % más deprisa durante siete días, sin dejar atrás el carro.

## 5b. Caravana del desierto (unos 15 minutos)

En la aldea del desierto de la semilla 1: `/tp @s -11152 90 -2176`. Espera un minuto allí: la aldea tarda un poco en enterarse de qué otras hay cerca. En dificultad fácil o más, porque en pacífico no hay bandidos.

- [ ] **56. El encargo.** `/time set 10000` y `/busybusiness caravan`. Habla con el caravanero, junto a la campana, y pulsa "Voy delante". Luego `/time set 12600`.
  Debes ver: tres camellos sentados con cuatro fardos cada uno. Al anochecer se levantan y el caravanero monta en el primero.
- [ ] **57. El viaje.** Sigue la estrella que brilla más que las otras, a pie o a caballo. Aléjate una vez a propósito y otra vez camina un rato en dirección contraria.
  Debes ver: te siguen en fila por donde pisas. Si te alejas mucho, se paran y te avisan; si te desvías, el caravanero protesta. A mitad de camino salen tres bandidos: van a por los fardos y no a por ti. Pasa por encima de un fardo caído y vuelve al camello. Mata a uno que huya con un fardo y lo suelta. **Dime si la estrella se ve bien, si los camellos se atascan en algún sitio y si la emboscada es fácil o difícil.**
- [ ] **58. La llegada.** Llega a la otra aldea. En otro viaje, a medio camino: `/time set 23500`.
  Debes ver: cobras una esmeralda por fardo, y tres más si no falta ninguno. Si amanece antes de llegar, se van y cobras la mitad.

## 6. Entregas y borrachera (unos 10 minutos)

- [ ] **36. El transportista.** En una aldea grande, por la mañana, sigue a un vecino que lleve un saco. Luego mira llegar un pedido a tu tienda, con dependiente y sin él.
  Debes ver: el saco se entrega pegado al mostrador, y el vendedor lo coge. En tu tienda, con dependiente se lo da a él; sin dependiente, va hasta el almacén y lo abre a un bloque.
- [ ] **37. Sin ceguera.** Bebe seis tragos seguidos.
  Debes ver: vas muy borracho y lento, pero la pantalla ya no se queda negra.

- [ ] **38. Las rayas en la cabeza.** Mira de cerca a los vecinos altos y a los adolescentes cuando rezan o agachan la cabeza.
  Debes ver: sin rayas negras parpadeando entre la cabeza y la chaqueta.

- [ ] **39. Luto.** Quédate un rato con los vecinos después de un entierro.
  Debes ver: nadie de los que han ido se ríe ni baila en todo el día; la familia, tampoco al día siguiente.

- [ ] **40. Dardos.** Juega con el beerman, tira con clic derecho y ponte luego delante de su tiro.
  Debes ver: un dardo por clic, la diana entera, el dardo en su mano en vez de la jarra, y un corazón menos si te da.
- [ ] **41. Contactos.** Pídele un contacto, ve a las coordenadas que te diga y vuelve a pedírselo antes de ir.
  Debes ver: la finca cerca de ese punto (hasta unos 40 bloques), y que la segunda vez no te cobra.
- [ ] **42. El ataúd.** `/busybusiness priest burial` y sigue el entierro hasta el cementerio.
  Debes ver: un vecino en cada punta todo el camino, también en las esquinas y en la puerta.
- [ ] **46. El botellazo.** Pega al beerman en la barra, en supervivencia y con una cama tuya. Si falla, sal corriendo. Repítelo en creativo, y escribe algo en el chat justo antes del golpe.
  Debes ver: en creativo no reacciona. En supervivencia sale de la barra, llega pegado a ti, levanta la botella y golpea; a dos bloques no te da. Con la pantalla en negro no se ve el chat. Si acierta, se cierran los ojos y despiertas junto a tu cama con todo. Si falla, te sigue hasta un minuto, también por la calle, y luego vuelve a su barra.
- [ ] **47. El trapo.** Quédate un rato mirando al beerman en la barra.
  Debes ver: se quita el pañuelo del cuello, limpia una botella y se lo pone otra vez. La jarra solo sale después de beber. La botella es verde lisa hasta que tenga su textura.

## 7. Trabajadores de las productoras (unos 15 minutos)

En una aldea grande con forja, panadería, cantera y granja abiertas.

- [ ] **48. Las rondas.** `/time set 2000` y quédate un par de minutos en cada una.
  Debes ver: nadie quieto frente a su puesto. Forja: carbón, hierro del horno con tenazas, yunque, enfriar en el caldero y guardar. Panadería: harina, amasar, hornear con la pala, sacar el pan y guardar. Cantera: picar, cortar, tallar y apilar. Granja: llenar el cubo, regar, segar, atar y guardar.
- [ ] **49. Entre dos.** En las mismas productoras, fíjate en las parejas.
  Debes ver: a ratos uno ayuda al otro, y a veces le pasa la carga en mano.
- [ ] **50. El descanso.** `/time set 5800`.
  Debes ver: los de cada productora se sientan juntos en el suelo y comen. Hacia las 6800 se levantan y siguen.
- [ ] **51. La avería.** `/busybusiness breakdown bakery` (también `forge`, `quarry` y `farm`). El mismo comando la arregla.
  Debes ver: humo, los hornos apagados, uno arreglando y los demás mirando o barriendo. Al repetir el comando, vuelven al trabajo.
- [ ] **52. Cargar el carro.** Al amanecer, delante de una productora que tenga reparto ese día.
  Debes ver: el carro espera en la puerta y los trabajadores le suben los sacos antes de salir. Si no llegan, sale igual, como mucho en 100 segundos.

## 8. Euforia (unos 5 minutos)

- [ ] **43. Me voy a caer.** En la aldea, en supervivencia: `/effect give @s busybusiness:euphoria 90`. Con auriculares si puedes. Anda, corre y quédate quieto.
  Debes ver y oír: el cuerpo se vence hacia un lado o hacia delante cada vez más rápido y se endereza de golpe; con la tecla contraria, a tiempo, lo evitas. Todo suena más alto y con eco, y tus pasos, muy cerca. Cada 15 o 20 segundos, un segundo de caída sin moverte. La imagen late y deja colores. En los últimos 10 segundos se queda gris y sorda, y después todo vuelve a la normalidad. **Dime si marea demasiado, si cuesta mucho corregir y si el eco se pasa o se queda corto.**

## 9. Borracho (unos 5 minutos)

- [ ] **44. En el suelo.** En la aldea, en supervivencia: `/effect give @s busybusiness:drunk 200 3` (el 3 es lo más borracho; con 0, un poco). Salta varias veces y luego corre un buen rato sin parar.
  Debes ver: al saltar acabas en el suelo cuatro de cada cinco veces (con 0, una de cada cinco) y te levantas despacio a los dos segundos. Correr tarda en arrancar y, si sigues mucho rato, tropiezas. Cada poco se te cierran los párpados a medias. Al máximo, a la quinta vez (un minuto, más o menos) te duermes: todo negro, sin que se vea el chat, y despiertas junto a tu cama con tus cosas y con resaca. Sin cama, en el calabozo o con un golem persiguiéndote, no te duermes. **Dime si te duermes demasiado pronto.**

## 10. Visiones (unos 5 minutos)

- [ ] **45. Me estoy volviendo loco.** En la aldea, de día y en supervivencia, con sonido: `/effect give @s busybusiness:visions 120`. Pasea, gírate a menudo y al final sal a un sitio despejado. Para ir directo a la segunda parte, dale 80 segundos en vez de 120; a la última, 45.
  El mundo entero cambia poco a poco: los colores se avivan y corren por las cosas, las casas y el suelo respiran y ondulan, salen dibujos en el suelo y las paredes, el cielo se vuelve una espiral de colores y todo lo que se mueve deja estela. Al acabar, se va en unos segundos.
  Además debes ver y oír, al principio: alguien te llama por detrás, pasos que se paran un momento después que tú, una campana lejos, y vecinos que te miran cuando no los miras y disimulan. Después: vecinos sin cara, vacas con la cabeza del revés, vecinos que se hacen polvo al acercarte, el aldeano morado y los tres golems. Al final: gente cabeza abajo por el cielo, tu doble, que te imita con retraso hasta que deja de hacerlo y viene andando, y una puerta que llama. Si la cruzas, se acaba todo. **Dime si da tiempo a dudar al principio, si el doble impresiona, si encuentras la puerta, y si la imagen marea o va a tirones.**

## 11. La partida del saloon (unos 10 minutos)

En una aldea del oeste con saloon. Si vas a uno recién creado, `/busybusiness neighbours` y `/busybusiness cards` abren la partida ya, con vecinos con dinero. Con `/busybusiness cards sit` además te sienta. Los tres pueden tardar medio minuto en llegar. Pasa a supervivencia, lleva unas 20 esmeraldas y la mano vacía.

- [ ] **90. La mesa.** Entra: es la mesa junto a la puerta, con cuatro taburetes. Clic derecho en el que quede libre.
  Debes ver: tres vecinos se sientan y, cuando están los tres, sale abajo «Jugar (1)» y «Dejarlo». La rueda elige y el clic derecho confirma.
- [ ] **91. Una mano.** Juega y mira el reparto. Luego prueba a subir, igualar y retirarte.
  Debes ver: cuatro cartas en la mesa, la tuya con su número abajo a la izquierda, y las esmeraldas del bote en el centro, que crecen con cada subida. Con tres subidas ya no se puede subir más. Al final se dan la vuelta las cartas de los que siguen y la más alta se lleva el bote.
- [ ] **92. Los gestos.** Juega varias manos mirándoles a la cara.
  Debes ver: cada vecino tiene el suyo, siempre el mismo: mirar a la puerta, rascarse la nuca, dar un trago o tamborilear en la mesa. Suele hacerlo cuando va de farol, pero a veces lo hace sin motivo. **Dime si se notan demasiado o se te escapan.**
- [ ] **93. Levantarse.** A media mano, levántate con Mayús.
  Debes ver: pierdes solo lo que ya habías puesto. El chat dice cuánto has ganado o perdido en total.
- [ ] **94. Una vez al día.** Acaba las 8 manos o levántate, y vuelve a sentarte.
  Debes ver: «Por hoy ya se ha jugado». Otra vez `/busybusiness cards` y se puede volver a jugar.
- [ ] **95. Sin comandos.** Otro día, ve al saloon hacia el anochecer (`/time set 11000`).
  Debes ver: la partida se monta sola. Si no hay tres vecinos con 8 esmeraldas, al sentarte te dicen que esa noche nadie tiene dinero.

## 12. Mano firme (unos 4 minutos)

- [ ] **70. Pulso de cirujano.** En la aldea, en supervivencia y con sonido, con un arco y flechas: `/effect give @s busybusiness:steady_hand 60`. Anda un poco, quédate quieto mirando algo y dispara a un blanco lejano. Luego espera a que se acabe.
  Debes ver y oír: todo muy nítido y sin balanceo al andar. Si te quedas quieto un par de segundos, te concentras: lo que miras se acerca, lo de alrededor se borra y se oscurece, y late despacio el corazón. Las flechas van exactas adonde miras y la ganzúa no se rompe. En los últimos 10 segundos, los primeros tics; después, 20 segundos con las manos temblando de verdad: la mira se mueve, y la ganzúa abre la mitad y se rompe el doble. Agachado tiembla menos. **Dime si la concentración entra demasiado pronto y si el temblor molesta o se queda corto.**

## 13. Aldea rica (unos 20 minutos)

- [ ] **71. Monte de la Reina.** `/function pruebas:71` te deja delante de la puerta de una aldea rica que ha hecho el propio mundo. Entra por la avenida hasta el palacete, y métete en las cuatro tiendas, el teatro, una casa, los establos y la casa de la guardia.
  Debes ver: la finca rodeada de seto con una sola puerta, avenida con abedules, faroles y casas señoriales, pastelería, librería, galería y telas (sin mercado, y todavía sin vender), jardín con la fuente y la campana, y el palacete, que es el ayuntamiento: mesas abajo, salón de baile encima y dormitorios arriba. Al lado, teatro, establos, cementerio pequeño y pista de saltos. **Dime qué edificio no te gusta, si te parece grande o pequeña, y si sobra o falta algo.**

- [ ] **72. La subasta.** `/function pruebas:72` te deja delante del teatro de la aldea rica con 384 esmeraldas y dos discos. Entra, siéntate en una butaca libre (clic derecho con la mano vacía) y escribe `/busybusiness auction`. Espera a que lleguen los señores y puja con el clic izquierdo.
  Debes ver: vecinos que entran por el pasillo y se sientan, el subastador en el escenario, la pieza flotando a su lado, una barra arriba con el precio y quién va ganando, y señores que levantan la mano. Si ganas, pagas y te llevas la pieza.
  Después, tres vueltas más, con el mismo comando:
  - **Vender lo tuyo.** Con un disco en la mano, habla con el subastador y déjaselo. Se vende y cobras, menos lo que se queda la casa.
  - **La puja falsa.** Deja el otro disco y habla con el estafador, que está fuera, en una esquina de la fachada. Él puja para subir el precio.
  - **La copia o el escándalo.** Vuelve a hablar con él y prueba uno de los dos. A veces os pillan: te quedas varias subastas sin poder pujar ni vender, y se comenta por la aldea.
  **Dime si se entiende cómo se puja, si va lenta o rápida, si los precios te parecen bien y si el estafador compensa.**

## 14. La aldea de la tribu (unos 15 minutos)

- [ ] **110. Vivir en los árboles.** `/function pruebas:110` te deja en una aldea que nace sola en la selva. Sube por una rampa, da la vuelta entera por los puentes y quédate hasta que sea de noche.
  Debes ver: seis casas en árboles unidas por puentes, la plaza del fuego en medio con el poste tallado y la cucaña, y fuera el puesto de trueque, la curandera, el huerto, el embarcadero y el mirador. De noche los vecinos suben solos y duermen arriba. No hay golems, ayuntamiento ni tiendas. Dime si las casas te parecen altas, si te caes al subir y si te gusta el techo.
- [ ] **111. Trueque con la tribu.** `/function pruebas:111` te deja delante del puesto de trueque con hierro, carbón y pan. Espera un minuto a que alguien se ponga detrás del mostrador del puesto y haz clic en él. Prueba también a hacer clic en otro vecino, y en el puesto de noche.
  Debes ver: a la izquierda lo que quieren y a la derecha lo que tienen. Al elegir algo, con más, menos o la rueda cambias cuánto ofreces y salen los tratos; un clic y se hace el cambio. Si les traes mucho de lo mismo te dan cada vez menos, y al día siguiente se fían más de ti. Los demás vecinos y el puesto de noche te dicen que no. No hay ni una esmeralda. **Dime si se entiende sin explicación, si te parece justo lo que dan y si es fácil saber quién atiende.**

- [ ] **112. La cucaña.** `/function pruebas:112` te lleva a la aldea de la tribu. Espera un minuto y escribe `/busybusiness pole trust`: te deja delante del palo, con la confianza que hace falta y los intentos de un día nuevo. Toca el palo con el clic derecho. Mantén la tecla de avanzar para trepar y suéltala para agarrarte. Con agacharse bajas.
  Debes ver: una barra con la fuerza que te queda y la altura. Trepar la gasta y agarrarte la recupera, aunque cada vez menos. De vez en cuando la barra se pone roja y tiembla: suelta la tecla o resbalas. Si resbalas a poca altura, llegas al suelo y pierdes el intento. Nunca te haces daño. Hay tres intentos al día, y el tercero es más fácil porque ya hay menos grasa. Al llegar arriba, la aldea lo celebra y ya eres de los suyos. Mírate también con F5. **Dime si se entiende sin explicación, si es demasiado difícil y si la subida va suave o a tirones.**
- [ ] **113. La fiesta de la cucaña.** `/function pruebas:113` te lleva a la aldea. Espera un minuto, acércate al palo y escribe `/busybusiness pole feast`: la tribu se reúne y tú quedas apuntado. Espera a que digan tu nombre y toca el palo antes de 20 segundos.
  Debes ver: vecinos en semicírculo mirando el palo, que suben de uno en uno, y los demás riéndose cuando alguien resbala. Gana el primero que llega arriba. Si eres tú, te dan cacao y ungüento. Puede que no gane nadie. En una partida normal hay fiesta cada 28 días, a mediodía, y te apuntas tocando el palo esa mañana. **Dime si se hace larga y si el premio te parece bien.**

- [ ] **114. Sacos según la carga.** En una aldea con productoras, quédate por la mañana cerca de los puestos. Para ver los tres tamaños de golpe, ponte junto a tres vecinos y escribe `/busybusiness gesture carry`.
  Debes ver: sacos pequeños cuando llevan hasta 4 cosas, el de siempre de 5 a 9 y uno grande desde 10. Los que cargan el carro llevan el tamaño según el pedido. **Dime si se nota la diferencia y si el grande te parece bien.**

- [ ] **115. Cuerpos sin capas y píxeles iguales.** Pasea por una aldea con muchos vecinos y míralos de frente, de lado y sentados en la hoguera.
  Debes ver: los gordos son un tronco ancho, sin barriga pegada. Bajos, altos y adolescentes cambian en las piernas y el abrigo, y los píxeles son del mismo tamaño en todos. **Dime si los adolescentes te parecen cabezones: ahora la cabeza es la de un adulto.**

- [ ] **116. El creepy man y sus presos.** En una aldea grande, en dificultad normal, escribe `/busybusiness creepy` por si no tiene casa y después `/busybusiness assault now`.
  Debes ver: se abre su puerta, sale con un hacha en cada mano, cruza la aldea y va a por los pillagers uno a uno. Cuando no queda ninguno, vuelve a su ventana. Después entra en su casa en supervivencia (con ganzúa o rompiendo): grita y va a por ti, también si bajas al sótano por la trampilla de debajo de la alfombra. Si sales a la calle, te deja. Abajo hay tres pillagers en celdas. Mátale, rompe los barrotes y haz clic derecho en cada preso: te da las gracias y huye. Él no vuelve. **Dime si pega demasiado o poco.**

- [ ] **117. Una pesquería en la costa.** En creativo, ponte en una playa y escribe `/busybusiness fishery large` (o `small`). Habla con el patrón, que está delante de la puerta de la cabaña, y con algún pescador. Después saca la licencia de pesquerías en una gestoría donde ya tengas empresa y cuenta (cuesta lo mismo que añadir un sector) y vuelve.
  Debes ver: la grande es un pequeño puerto, con nave de salazón, dos cabañas, muelle de piedra, tres embarcaderos, grúa, redes y un barco de pesca con vela, y hasta 14 pescadores. La pequeña es una cabaña con su embarcadero y una barca, con 3 como mucho. Sin licencia, el patrón te dice que no vende. Con ella te ofrece 16 o 64 de pescado fresco o en salazón, más barato que en las tiendas. En una partida normal salen solas en la costa cerca de las aldeas: `/busybusiness fishery` te dice cuáles hay. **Dime si el sitio parece una pesquería, si el precio compensa el viaje y si en la gestoría se entiende para qué sirve la licencia.**
- [ ] **118. El arriero.** Con una pesquería ya hecha, ponte en la plaza de una aldea y escribe `/busybusiness muleteer`. Hazle clic derecho y luego, en supervivencia, pégale a él o a la mula.
  Debes ver: a primera hora de la tarde llega por el camino con una mula cargada, se para cerca de la campana y se va al anochecer. Al amanecer vende a las tiendas y a mediodía se marcha. A ti solo te dice dónde está la pesquería. Si le pegas, suelta todo el pescado y huye; no sufre daño, es un delito y esa pesquería no manda a nadie en una semana. **Dime si se ve venir, si se atasca en alguna calle y si el botín te parece mucho o poco.**
- [ ] **119. Los pillagers agradecidos.** Al soltar al tercer preso de la prueba 116.
  Debes ver: un mensaje que dice durante cuántos días vendrán mucho menos a esa aldea (10 por cada preso). **Dime si te parecen muchos días.**

## Decisiones pendientes

- **D1. Cuenta de agresiones.** Ahora es por aldea, no caduca, y cada quinta vuelve a ser calabozo (5, 10, 15...).
- **D2. Adultos sin oficio.** Unos 30 de cada 100. Son los que se pueden contratar. ¿Menos?
- **D3. Cifras de los temporales.** Provisionales: 4 de cada 10 temporales traen riada y, de esas, 40 % de nivel 1, 40 % de nivel 2 y 20 % de nivel 3. Género perdido a ras de calle: 20, 35 y 60 %. Bloques rotos como mucho: 8, 60 y 160. El mozo, 3 esmeraldas.
- **D4. Cifras del camello.** Provisionales: a cuántos les sienta mal cada sustancia, la ronda nocturna del golem (una de cada dos noches) y los 25 segundos que tarda en huir.
