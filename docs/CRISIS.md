# Crisis en la aldea

Todo lo de este archivo está programado (25 dic 2026). Las cifras son provisionales.

## Ya hecho

- Los vecinos huyen de la lava, a cielo abierto y dentro de los edificios, suena la campana y sale un aviso.
- No se generan lagos dentro de la aldea.

## Golems bomberos (hecho)

- **Aspecto**: golem nuevo, aparte de los policías, con casco de cuero y un cubo de madera.
- **Cuántos**: uno por aldea y dos desde 80 adultos. El 80 es provisional.
- **Qué hacen**: van al fuego o a la lava más cercanos, los apagan a cubos y vuelven junto a la campana. Al fuego, cada cubo apaga también las llamas pegadas. Desde el suelo llegan a los tejados.
- **Dentro de un edificio**: no caben por la puerta. Se ponen en la calle, la abren y echan el agua desde ahí. Si arde la taberna, el beerman y los clientes salen, y él vuelve a la barra al apagarse. Lo que se queme antes (la barra es de madera) no se reconstruye.
- **Qué no tocan**: hogueras, fuego sobre netherrack, la lava quieta de la forja ni la lava de una parcela con dueño. El fuego sí lo apagan también en una parcela, lo haya puesto quien lo haya puesto. Tampoco van a lo que quede fuera de la aldea o muy por debajo.
- **No son policías**: no detienen, no ven delitos y no cobran multas. Sí se defienden de los monstruos.
- **Si matan a uno**: viene otro al día siguiente. También es provisional.

## Lluvia fuerte e inundaciones (hecho)

- **Cuándo**: como mucho una por estación, y no en todas: 70 % en primavera, 30 % en verano, 80 % en otoño y 50 % en invierno. De ellas, 4 de cada 10 son inundación. Nunca en festivo ni la víspera. No hay donde no llueve (desierto, nieve) ni si se apaga la regla del tiempo del juego (`doWeatherCycle`).
- **Aviso**: el día antes, por la mañana, un vecino libre hace de pregonero: toca la campana y lo anuncia en el chat a quien esté cerca. No es un oficio nuevo. Al dueño de una tienda le llega además un aviso propio, esté donde esté.
- **Lluvia fuerte**: llueve de amanecer a amanecer, con el cielo oscuro y truenos lejanos, sin rayos. Quien no tiene paraguas corre a casa. Compra menos gente y vienen la mitad de visitantes.
- **Qué se vende más**: la víspera, comida (llenan la despensa vez y media) y paraguas. El día después, roca para los tejados.
- **Inundación**: el agua sube a media mañana en las calles bajas, en tres pasos y hasta casi un bloque, y se va a mediodía del día siguiente. Frena un poco al andar. No corre, no rompe nada y no entra en las casas de los vecinos.
- **Género**: se estropea un 35 % de lo que haya en almacenes que estén a la altura de la calle o más abajo. Un bloque más arriba está a salvo. Roca, carbón, hierro, herramientas y paraguas no se estropean. Los tenderos de la aldea pierden un 15 %.
- **Subir el género**: basta con un almacén más alto. Lo que caduca pasa solo al de arriba por la noche, si cabe.
- **Mozo**: el aviso de inundación trae un botón para pagar 3 esmeraldas (de la caja o, si no llega, del bolsillo) y no perder nada. Hay que pagarlo antes de que suba el agua.
- **Paraguas**: tres lanas, dos panales y dos palos dan dos. Vale unas 2 esmeraldas y va en el sector de herramientas. Lo vende el jugador, no los tenderos. Los peleteros lo hacen por encargo y tienen el suyo. En cada temporal se rompe un tercio.
- **Para probar**: `/busybusiness storm rain` o `flood` lo pone para mañana, y con `now` detrás, para hoy. `/busybusiness storm` solo dice cómo está.

## Lo que no hay

- **Ropa**: la idea era que subiera su venta, pero la ropa no existe como género en el mod. El paraguas ocupa su sitio.
- **Tejados rotos**: los vecinos compran roca para arreglarlos, pero en el mundo no se ve ningún tejado dañado.
