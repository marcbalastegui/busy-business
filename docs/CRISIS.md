# Crisis en la aldea

Todo lo de este archivo está programado (25 dic 2026). Las cifras son provisionales.

## Ya hecho

- Los vecinos huyen de la lava, a cielo abierto y dentro de los edificios, suena la campana y sale un aviso.
- No se generan lagos dentro de la aldea.

## Golems bomberos (hecho)

- **Aspecto**: golem nuevo, aparte de los policías, con casco de cuero y un cubo de madera.
- **Cuántos**: uno por aldea, dos desde 12 adultos, tres desde 40 y cuatro desde 80. Las cifras son provisionales.
- **Qué hacen**: van al fuego o a la lava más cercanos, los apagan a cubos y vuelven junto a la campana. Al fuego, cada cubo apaga también las llamas pegadas. Desde el suelo llegan a los tejados.
- **Dentro de un edificio**: entran por la puerta y suben las escaleras. Solo si no hay manera de entrar echan el agua desde la calle. Si arde la taberna, el beerman y los clientes salen, y él vuelve a la barra al apagarse. Lo que se queme antes (la barra es de madera) no se reconstruye.
- **Qué no tocan**: hogueras, fuego sobre netherrack, la lava quieta de la forja ni la lava de una parcela con dueño. El fuego sí lo apagan también en una parcela, lo haya puesto quien lo haya puesto. Tampoco van a lo que quede fuera de la aldea o muy por debajo.
- **No son policías**: no detienen, no ven delitos y no cobran multas. Sí se defienden de los monstruos.
- **Si matan a uno**: viene otro al día siguiente. También es provisional.

## Lluvia fuerte e inundaciones (hecho)

- **Cuándo**: como mucho una por estación, y no en todas: 70 % en primavera, 30 % en verano, 80 % en otoño y 50 % en invierno. De ellas, 4 de cada 10 son inundación. Nunca en festivo ni la víspera. No hay donde no llueve (desierto, sabana, nieve), salvo que se pida por comando, ni si se apaga la regla del tiempo del juego (`doWeatherCycle`).
- **Aviso**: el día antes, por la mañana, un vecino libre hace de pregonero: toca la campana y lo anuncia en el chat a quien esté cerca. No es un oficio nuevo. Al dueño de una tienda le llega además un aviso propio, esté donde esté.
- **Lluvia fuerte**: llueve de amanecer a amanecer, con el cielo oscuro y truenos lejanos, sin rayos. Quien no tiene paraguas corre a casa. Compra menos gente y vienen la mitad de visitantes.
- **Qué se vende más**: la víspera, comida (llenan la despensa vez y media) y paraguas, y pasan por las tiendas cuatro veces más a menudo. El día después, roca para los tejados.
- **Inundación**: el agua sube a media mañana en las calles y se va a mediodía del día siguiente. Hay tres niveles (40, 40 y 20 % de las veces). **1**: un palmo. **2**: casi un bloque, con olas y rayos. **3**: casi dos bloques, que cubren a una persona, con olas que empujan, niebla y rayos cada pocos segundos. No entra en las casas de los vecinos.
- **El agua**: a partir del nivel 2 es agua de Minecraft: se nada, se bucea y ahoga a quien cubre. Llena también escaleras, losas, vallas, pizarras y los hoyos de la calle, y al irse lo deja todo como estaba. La corriente arrastra siempre y las olas dan el tirón fuerte. No se desparrama fuera de la aldea.
- **Todos a casa**: con nivel 2 o 3 los puestos, los talleres y la taberna cierran, la víspera ya a las 15:00, y el que está en la calle corre a casa con paraguas o sin él. Quien no tiene casa va al templo o al ayuntamiento.
- **Refugio de los golems**: una casa de piedra con el suelo dos bloques por encima de la calle, abierta por delante. La aldea la levanta sola, como los ultramarinos, si le queda sitio y tiene ayuntamiento. Con nivel 2 o 3, los golems y el comandante van allí en cuanto cierra la aldea, y no salen hasta que baja el agua, salvo que un monstruo llegue a la puerta. De camino se estrechan para caber por los callejones. Si la aldea no tiene sitio, se quedan donde estén.
- **Rescate**: los bomberos sacan primero a los vecinos que están en el agua, a la intemperie, y los llevan en brazos a su casa. Después recogen animales pequeños (ovejas, cerdos, gallinas, gatos), hasta ocho, y los dejan en el refugio. Cuando no queda nadie, entran ellos.
- **Destrozos**: el viento y los rayos se llevan tejas, cristales, faroles, toldos y hojas de la aldea: 8, 60 o 160 bloques como mucho según el nivel. Nunca prenden fuego ni tocan lo que haya a menos de 9 bloques de una tienda. Cuando se va el agua, los vecinos lo arreglan y queda como estaba.
- **Género**: se estropea un 20, 35 o 60 % (según el nivel) de lo que haya en almacenes a la altura de la calle o más abajo. Un bloque más arriba está a salvo, o dos en el nivel 3. Roca, carbón, hierro, herramientas y paraguas no se estropean. Los tenderos de la aldea pierden un 8, 15 o 30 %.
- **Subir el género**: basta con un almacén más alto. Lo que caduca pasa solo al de arriba por la noche, si cabe.
- **Mozo**: el aviso de inundación trae un botón para pagar 3 esmeraldas (de la caja o, si no llega, del bolsillo) y no perder nada. Hay que pagarlo antes de que suba el agua.
- **Paraguas**: quien tiene uno lo abre con cualquier lluvia, también la normal de Minecraft. Tres lanas, dos panales y dos palos dan dos. Vale unas 2 esmeraldas y va en el sector de herramientas. Lo vende el jugador, si tiene ese sector, no los tenderos. Los peleteros lo hacen por encargo y tienen el suyo. En cada temporal se rompe un tercio.
- **Para probar**: `/busybusiness storm rain` o `flood 1`, `2` o `3` lo pone para mañana, y con `now` detrás, para hoy (la riada pone además la hora justo antes de que suba el agua). `/busybusiness storm` solo dice qué temporal viene, y `storm debug`, los datos por dentro.

## Lo que no hay

- **Ropa**: la idea era que subiera su venta, pero la ropa no existe como género en el mod. El paraguas ocupa su sitio.
- **Tejados rotos**: los vecinos compran roca para arreglarlos, pero en el mundo no se ve ningún tejado dañado.
