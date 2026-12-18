# Pruebas en el juego (guía de Marc)

Todo lo que está hecho y aún no has probado, del paso 2 al 8, ordenado para jugarlo seguido. Está dividido en **tandas**: cada una cabe en una sesión y no depende de las siguientes. Los detalles de cada cosa siguen en `docs/PROGRESO.md`. Esta guía es el orden y la lista de comprobación.

**Cómo apuntar lo que veas**: el número de la prueba y "bien", o lo que ha pasado. Por ejemplo: `6.5 el comandante no aparece`. Si algo falla, una captura y el archivo `neoforge/run/logs/latest.log` me ayudan mucho.

## Tanda R: repetir lo arreglado el 18 dic (empieza por aquí)

Tras tu primera prueba arreglé 9 fallos (lista en `docs/PROGRESO.md`, "Hecho el 18 dic"). Lo que hay que mirar otra vez, en un mundo nuevo:

R.1 `/busybusiness region` junto a una aldea: ya no da error, y lista las aldeas vecinas (también las "de oídas", que aún no has visitado). Si sale 0, dime a qué distancia está la otra aldea.
R.2 **(repetir)** En supervivencia, roba de un cofre delante de un aldeano: "¡Te han visto robando!" y marcas alrededor de la mira hacia quien te ha visto (naranja delante, rojo al lado o detrás). **A los 3,5 segundos desaparecen.**
R.3 Encargos: cumple uno. Cobras lo que dijo el tendero. Vuelve a hablarle agachado el mismo día: no tiene otro. Al día siguiente, uno distinto.
R.4 Agachado al gestor sin tener la carta: te dice tu fama y cuánta hace falta.
R.5 **(repetir)** Pega a un niño, o roba dos veces, en una aldea con calabozo (`/busybusiness townhall`) y sin dinero encima. Un golem viene andando, te coge con el brazo extendido y te lleva a la celda: mira con F5. Dentro, intenta romper la **piedra**: cuesta lo mismo que los barrotes. Prueba a morirte estando en busca: ya no debes nada. Si algo te deja atrapado, `/busybusiness pardon`.
R.6 **(repetir)** De noche, una puerta de casa: "Cerrada con llave" y **no se abre ni un instante**. Con un vecino mirando: las dos primeras veces te llama la atención, a la tercera te denuncia. Con la llave de un vecino en la mano, agachado y clic en puertas: suena distinto en la suya.
R.7 Dependiente: contrátalo, y de 1000 a 11000 (`/time set 1000`) va detrás del mostrador y se queda. Por la tarde-noche, vida normal.
R.8 `/busybusiness exodus` con otra aldea cerca: la fila sale hacia ella, nadie pierde la mochila y, si los sigues, siguen andando.
R.9 Aldea tomada (6.3): los guardias se mueven por la plaza, pelean contra el golem y contra ti, y no atacan a los aldeanos.
R.10 Tablón de elecciones: si vuelve a desaparecer, dime qué había pasado cerca (creeper, asalto, obras).
R.11 Ayuntamiento nuevo (mundo nuevo o aldea sin ayuntamiento): más grande, con una puerta al fondo del despacho que da al cuarto del alcalde. De noche (`/time set 13000`, espera un poco), el alcalde duerme en esa cama.
R.12 Fogata: hay bancos de troncos alrededor. Clic derecho con la mano vacía en uno: te sientas (dime si quedas a buena altura o flotando). Agáchate para levantarte. Al anochecer (`/time set 12500`), los aldeanos van llegando y **se sientan en las puntas de los bancos** con las piernas dobladas: dime si flotan o se hunden. **(repetir)** Quédate junto al fuego: hablan de uno en uno en el chat, se contestan y miran a sitios distintos. Rómpele el tronco a uno que esté sentado: se levanta, protesta y te mira enfadado, sin volver a sentarse.
R.13 Día de mercado (lo dice el calendario junto al ayuntamiento): a partir de las 7 (`/time set 1000`), los vendedores de fuera llegan andando, y en su parada aparecen toldo, mostrador y cartel. A las 5 de la tarde (`/time set 11000`) recogen y se van andando.

R.14 Puertas: el ayuntamiento, el templo y la taberna tienen puerta (antes quedaba el hueco). En un mundo ya empezado, aparecen solas al acercarte.

## Tanda 0: preparación

1. Arranca el juego desde la carpeta del repo:

```powershell
.\gradlew.bat :neoforge:runClient
```

2. Crea un **mundo nuevo** en supervivencia, con trucos activados. Los edificios nuevos (con los materiales del bioma) solo salen en aldeas que aún no tienen ayuntamiento.
3. Comandos que vas a usar mucho:
   - `/gamemode creative` y `/gamemode survival`. **Los delitos y los pagos solo cuentan en supervivencia.**
   - `/time add 24000`: pasa un día. `/time set day` y `/time set night`.
   - `/give @s emerald 64`.
   - `/busybusiness village`: la aldea más cercana y su estado.
   - `/busybusiness townhall`: levanta ya lo que le falte a la aldea más cercana (ayuntamiento, fogata, cementerio, calabozo). `/busybusiness townhall all` hace lo mismo y además **templo y taberna aunque la aldea sea pequeña**.
4. Las aldeas "despiertan" (el mod empieza a llevarlas) cuando te acercas a menos de 64 bloques de la campana.

## Tanda 1: la aldea viva y tú como vecino (pasos 2 y 3)

1.1 Quédate cerca de una aldea unos días (`/time add 24000` varias veces). Con camas libres y comida, nacen bebés con nombre (míralos de cerca).
1.2 Dale pan a dos aldeanos: **no** deben criar.
1.3 Si alguien se va (hambre), anda hacia fuera y desaparece lejos.
1.4 Mercado con tiendas: mesas con el faldón de rayas hacia el pasillo, cartel en la del centro y género encima.
1.5 Canas: en una aldea vieja, los ancianos llevan canas. Mira si algún gorro de oficio las tapa.
1.6 Agachado (mayúsculas + clic derecho) a un tendero: te dice su encargo. Otra vez agachado: aceptado. Cúmplelo (trae el género o entrega el paquete al vecino que dice el paquete): cobras esmeraldas.
1.7 Acepta un encargo y no lo hagas: a la noche siguiente, aviso de que se ha cansado de esperar.
1.8 Con la lupa en la mano, Tab: debajo del panel, tu nivel y cómo te ven.
1.9 Tras unos días de encargos, agachado al gestor: carta de vecindad. Antes de tenerla, comprar terreno en el ayuntamiento te dice que hace falta ser vecino.

## Tanda 2: el pueblo (paso 4)

2.1 `/busybusiness townhall` en una aldea: ayuntamiento de 7 × 7 con la mesa del alcalde, estanterías, atril y farol. Fuera, el cartel y el calendario. El alcalde se muda allí.
2.2 Clic derecho al atril: la crónica (libro con fechas en negrita).
2.3 `/busybusiness calendar`: fecha, día de mercado y próxima fiesta. Al amanecer, si es fiesta o mercado, te avisa el chat.
2.4 Al anochecer, los adultos se sientan alrededor de la fogata junto a la campana. Quédate a 8 bloques a medianoche: te cuentan las noticias.
2.5 Cementerio vallado lejos de la campana. Cuando alguien muera, aparece su lápida con el cartel.
2.6 Día de mercado, en una parada libre: un vendedor ambulante quieto. Clic derecho: su puesto.
2.7 Ese día, el quiosquero vende la **lupa exclusiva** por 45 esmeraldas y una lupa normal.

## Tanda 3: los delitos (paso 5, en supervivencia)

3.1 Abre un cofre de una casa delante de un aldeano y saca algo: "¡Te han visto robando!", marcas en la mira hacia quien te ha visto, y multa.
3.2 Hazlo de noche a 10 bloques de un aldeano: no te ve.
3.3 Repite hasta ir al calabozo: barrotes reforzados (cuestan de romper), paja y cartel del fondo. Paga 20 en el cartel o espera 3 minutos.
3.4 Pega a un niño con cosas encima: te lo quitan todo. Rompe los barrotes y sal: los golems van a por ti. Haz clic a un golem con las esmeraldas que debes: se calman.
3.5 Sales o pagas: "Tus cosas te esperan en el arcón". Clic al arcón del ayuntamiento: te lo devuelve. Si aún debes algo, no te lo da.
3.6 Faja (cuero, lana, cuero): clic derecho la abre, 3 bolsillos de 16. Lleva dos y comete un delito grave: solo se salva una.
3.7 De noche las puertas de las casas no se abren: "Cerrada con llave". Un tendero que te aprecia mucho te da la llave al hablarle.
3.8 De día, agachado y con la mano vacía, por la espalda de un aldeano lejos de su casa: le robas la llave, o se da cuenta.
3.9 Con la lupa exclusiva, de noche: un aldeano encapuchado es un ladrón. Clic con la lupa: devuelve lo robado.

## Tanda 4: las elecciones (paso 6)

4.1 A la izquierda de la puerta del ayuntamiento hay un tablón de elecciones con poste, tres carteles, tejadillo y urna. Clic: alcalde, leyes, tesorería y cuándo se vota.
4.2 Con `/time add` llega a los 3 últimos días de la estación: "Elecciones a la vista" y candidatos en el tablón. Siendo vecino, clic en uno: lo votas.
4.3 Siendo vecino de honor, en el ayuntamiento abre la pestaña del pliego con sello: marca 1 o 2 leyes y "Presentarme".
4.4 Agachado, con una esmeralda en la mano, clic a un aldeano en campaña: le compras el voto. Delante de otro, es delito.
4.5 Si ganas: el antiguo alcalde queda de secretario. Pon toque de queda y sal de noche delante de un aldeano: multa pequeña, una vez por noche.
4.6 Pon precio máximo y sube el pan en tu tablón: se queda en el tope, con aviso.
4.7 El día de la votación, por la mañana, los aldeanos van hacia la puerta del ayuntamiento.

## Tanda 5: la comarca (paso 7)

5.1 Visita dos aldeas a menos de 1.500 bloques. En cada una, `/busybusiness region`: su nombre, la otra como vecina y otras marcadas "(de oídas)". Ve a una de oídas: al llegar, conserva el mismo nombre.
5.2 Abre el mercado en una aldea con vecinas: los vendedores se llaman "Vendedor de (vecina)".
5.3 Encargos varios días: alguna vez, llevar un paquete a alguien de otra aldea. Entrégalo allí y cobra.
5.4 `/busybusiness exodus`: suena la campana y casi todos salen en fila, con mochila del bioma, bultos o cofres y mulas. La crónica dice que la aldea se vacía. En la vecina, días después, llegan andando.
5.5 Haz un encargo o un delito en una aldea: días después, tu fama en la vecina se mueve la mitad.
5.6 Lejos de las aldeas (más de 250 bloques), `/busybusiness camp`: tienda de lana, fogata y 2 o 3 excursionistas con su ropa. Clic derecho: noticias de las aldeas. Si uno busca casa, pincha una aldea: días después llega allí. Con pan en la mano, te compran.
5.7 `/busybusiness estates`: las fincas con coordenadas. Ve a una: se construye al acercarte (campo, corral o huerto, y cobertizo). Clic al capataz: compra 64, entrega semanal, comprar la finca si está en venta. Los jornaleros te mandan al capataz.

## Tanda 6: raids, comandante y pillager bondadoso (pasos 7 y 8)

6.1 En una aldea con tiendas, `/busybusiness raid repelled`: dice cuánto se han llevado; la crónica dice que la defendiste y tu fama sube.
6.2 `/busybusiness raid lost`: arde una casa unos segundos, se llevan más y la aldea se vacía en fila.
6.3 En otra aldea, `/busybusiness raid big`: cuerno y 7 pillagers quietos alrededor de la campana, uno con estandarte. Las tiendas no abren. Mátalos a todos: campana y "liberada" en la crónica.
6.4 Una raid de verdad (con mal presagio): defiéndela y mira la crónica y tu fama al acabar.
6.5 Delante de la comisaría (el calabozo), un golem "Comandante" con banda roja e insignia. Estando en busca, el alcalde te manda a él; clic derecho y pagas.
6.6 Mata al comandante: 5 días sin otro; al sexto vuelve uno.
6.7 En una aldea grande puede vivir "X, el pillager", con cara de pillager y delantal. Clic derecho: ballesta (6) o 16 flechas (2).
6.8 Con mal presagio (bebe una botella ominosa), acércate a su aldea: te avisa por el chat. Si muere en la raid, junto a su cama sale el cartel TRAITOR y un hacha colgada.
6.9 En una aldea con pillager bondadoso, `/busybusiness assault tomorrow`: te avisa de que mañana vienen y por qué camino. Al día siguiente por la mañana, cerca: cuerno, "¡Pillagers por el camino del ...!" y 3 a 5 pillagers por ese lado.
6.10 Mátalos: campana y defensa en la crónica. Con `/busybusiness assault now` y sin hacer nada: a los 4 minutos se van y la crónica dice que se llevaron género.

## Tanda 7: cultura (paso 8)

7.1 Despierta una aldea del desierto, una de la sabana y una de la nieve sin ayuntamiento, y haz `/busybusiness townhall`: ayuntamiento y calabozo de arenisca, de acacia y terracota naranja, y de abeto con tejado de nieve.
7.2 Si una aldea llega a 16 adultos, la crónica dice que ya es un pueblo, y al rato salen templo y taberna solos. Para no esperar: `/busybusiness townhall all`.
7.3 **Templo**: bancos mirando al altar, velas encendidas y un canto suave de vez en cuando. El cura en el altar. Háblale sin que nadie te quiera mucho: te dice que vuelvas.
7.4 Si un vecino soltero te tiene en mucho aprecio (70 o más, con muchos encargos), el cura te lo ofrece en el chat. Clic: 5 esmeraldas, campanas y boda en la crónica. Esto cuesta llegar; si no llegas, sáltalo.
7.5 **Taberna**: barra, barriles, dos mesas con taburetes y cartel, con los materiales del bioma. El beerman en su mesa junto a la puerta.
7.6 Clic derecho al beerman: bebidas, retos y contactos en dorado. Compra 3 cervezas y bébelas: la cámara se balancea y a veces das un paso de lado. A la sexta bebida te caes.
7.7 Espera a que se pase la borrachera fuerte: resaca, vas más lento y picas más despacio.
7.8 Pulso: agáchate muy rápido durante 4 segundos. Si haces más que él, te paga el doble.
7.9 A beber: "Otra jarra" hasta ganarle o caerte. Dados: a ver qué sale.
7.10 Contactos: te dice el nombre de una finca, hacia dónde y a cuántos bloques. Ve allí: el capataz te atiende. En una finca exclusiva a la que nadie te ha presentado: "Aquí no tratamos con desconocidos".

## Tanda 8: el camello y lo ilegal (paso 8)

En supervivencia: en creativo no hay delitos. Los objetos también están en la pestaña del mod del inventario creativo.

8.1 En una aldea, `/busybusiness dealer`: te da unas coordenadas. Allí hay un encapuchado en un rincón. Clic derecho: 5 cosas en morado en el chat; al pasar el ratón dice qué hace cada una. Compra una.
8.2 Sin comando, en un pueblo o ciudad (o tras `/busybusiness townhall all`), de noche (`/time set 14000`): sale solo. De día se va.
8.3 Con un golem cerca de él: sale corriendo, desaparece con humo y esa noche no vuelve.
8.4 Humo de hierbas (mantén clic derecho): pantalla morada 2 minutos. Después, marcas falsas de "te han visto".
8.5 Polvo de setas: corres y saltas más, colores, todo ampliado y como si te cayeras. Dime si marea demasiado. Después, hambre.
8.6 Ganzúa, de noche, en la puerta de una casa: a veces abre, a veces no y a veces se rompe. Con raíz amarga tomada no se rompe nunca.
8.7 Compra o usa algo delante de un aldeano: te quitan todo lo ilegal y te multan. Repite con los objetos dentro de la faja: no los encuentran.
8.8 Polvos para dormir a un aldeano: se tumba 40 segundos. A un golem: se queda quieto. Róbale la llave al aldeano (agachado, mano vacía, apunta a los pies).
8.9 Veneno a un aldeano por la espalda, sin nadie más mirando: no pasa nada contigo. De frente: delito.
8.10 En busca, usa el salvoconducto falso: los golems te dejan en paz 10 minutos.
8.11 Capa de ladrón puesta, de noche: a 6 bloques de un aldeano no te ve (sin ella, a 8 sí).
8.12 Dados cargados encima, juega a los dados en la taberna: ganas más a menudo, hasta que te pilla.
8.13 Esmeraldas falsas: en una tienda, ponlas **a mano** en el hueco del pago; en la taberna, llévalas en la mano. A los 2 a 4 días (`/time add 24000`): "han descubierto que pagaste con esmeraldas falsas" y quedas en busca.
8.14 Borracho, pasea entre aldeanos fuera de la taberna: "Te han visto borracho".
8.15 Sello falso en la mano, clic en un granjero de una aldea con tiendas de vecinos: lista de pedidos, cada uno con la tienda que lo paga. Elige uno. Pasa un día (`/time add 24000`) y habla con él sin el sello: te da el género (o llega solo a tu almacén si tienes tienda allí). A los 4 a 6 días: "han descubierto tu sello falso" y quedas en busca.

## Tanda 9: los personajes raros (paso 8)

En supervivencia, cerca de la campana de una aldea.

9.1 **Vagabundo**: `/busybusiness vagrant`. Un vecino sin familia ni tienda lo pierde todo. Búscalo en un rincón sobre su cama de paja. De día está de pie y de noche duerme.
9.2 Háblale: te cuenta qué le pasó. Dale pan tres días seguidos (`/time add 24000`): a veces te da algo que ha encontrado. Con una cama libre en la aldea, al hablarle sale [Hay una cama para ti]. Clic: vuelve a ser vecino.
9.3 `/busybusiness vagrant surly`: este no acepta nada. Si no hay ningún vecino de ese tipo, el comando lo dice: prueba en otra aldea.
9.4 **Nómada**: `/busybusiness nomad` en campo llano y lejos de aldeas. Acampa a entre 20 y 36 bloques con petate y hoguera, y con el comando ya es tu amigo. Háblale y elige adónde ir. Síguele: anda, te espera si te alejas y de noche acampa. Dime si se atasca mucho en montañas o agua: es lo que menos seguro tengo.
9.5 Al llegar te regala un petate. Duerme en él lejos de casa: al morir sigues reapareciendo donde antes.
9.6 **El de los disparates**: `/busybusiness gibberish` dentro de una casa con la puerta cerrada. Oyes murmullos fuera. Abre: te da una misión absurda. Haz la que te toque (campana de noche, flor o cavar).
9.7 Con humo de hierbas tomado, vuelve a hablarle: lo dice claro.
9.8 Sin comando: duerme varias noches en una aldea. Una de cada cuatro mañanas debería estar en la puerta.
9.9 **El vecino de la ventana**: `/busybusiness creepy forger`. Mírale por la ventana: te sigue con la mirada. La puerta está cerrada de día y de noche.
9.10 Entra de noche con ganzúa, mientras duerme: huele mal. Quita la alfombra del fondo, abre la trampilla y baja. Comprueba que se puede bajar y subir bien por la escalera.
9.11 De día, dentro y a su vista: grita y es delito. Rompe una pared: también.
9.12 En otras aldeas (solo hay una casa por aldea), los otros secretos: `creepy archive` (coge una carpeta y clic en ese vecino), `creepy garden` (clic en el allay) y `creepy lost` (clic en el preso; si en esa aldea nunca se ha muerto ni ido nadie, saldrá otro secreto).

## Tanda 10: fiestas, carrera y tradiciones (paso 8)

En una aldea con fogata (si no tiene, `/busybusiness townhall`).

10.1 **Tradiciones**: `/busybusiness calendar` dice cómo es la aldea ("madrugadora y devota"). Lo mismo, en la primera página de la crónica. En una aldea devota, a las 11000, los vecinos van al templo o rodean la campana.
10.2 **Fiesta**: `/busybusiness feast` y después `/time set 11900`. Al anochecer: hoguera grande, tarima con dos juglares, unos vecinos sentados y otros bailando en corro a saltitos.
10.3 **Música**: dime si suena bien, si cansa y si se oye desde lejos (48 bloques).
10.4 Intenta dormir en la aldea: no te deja y dice por qué. Con `/time set 18000` se acaba la música, se quita todo lo montado y ya puedes dormir.
10.5 Quédate junto al fuego: cuentan las noticias, como cualquier noche.
10.6 **Carrera**: `/time set 1500` y `/busybusiness race`. Te da las coordenadas de la pista. Si dice que no hay sitio, prueba en otra aldea más llana.
10.7 Habla con el juez a pie: te pide un caballo. Vuelve montado en uno domado y con silla, y apúntate. Entra por las dos puertas de la valla y ponte detrás de la raya: 20 segundos.
10.8 Corre 3 vueltas. Arriba de la barra sale la vuelta y el puesto. Dime si los vecinos van demasiado lentos o rápidos y si sus caballos se ven raros en las curvas.
10.9 Si ganas: esmeraldas y aviso. El juez no te deja correr otra vez en esa fiesta.
10.10 Las gradas: se llenan desde las 4000. Dime si se quedan atascados al subir.
10.11 Sin comando: la fiesta es el día 14 de cada estación; la carrera, solo la de verano.

## Tanda 11: el vagabundo del bosque y la mochila (paso 8)

En supervivencia.

11.1 En un bosque, a unos 150 bloques de una aldea que ya hayas visitado: `/busybusiness vagrant wild`. Te da las coordenadas. Allí hay alguien sobre un jergón, junto a una hoguera pequeña.
11.2 Háblale: cuenta su historia. Dale pan y sale [Ven conmigo a una aldea]. Clic: recoge y te sigue.
11.3 Ve andando a la aldea. Dime si se atasca entre los árboles y si molesta cuando aparece de golpe a tu lado. Si le hablas por el camino, [Espera aquí] le deja acampado.
11.4 Al acercarte a la campana (40 bloques) se queda: lo encuentras en un rincón de la aldea, y sigue como en 9.2 con una comida ya contada.
11.5 `/busybusiness vagrant wild surly`, de noche y con pan encima: acércate. No quiere nada y te quita algo de comer.
11.6 **Mochila**: fabrícala (hilo, lana, hilo / cuero, cofre, cuero / tres de cuero) o cógela del inventario creativo. Clic derecho: 18 huecos. Mete cosas, ciérrala y ábrela otra vez.
11.7 Agachado y clic derecho: te la pones. Mírate con F5, de pie, agachado y corriendo: dime si flota, si se mete en el cuerpo y si la solapa queda hacia fuera.
11.8 Pulsa **B**: se abre puesta. Prueba también con la mochila guardada en el inventario.
11.9 Intenta meterla en otra mochila o en la faja: no te deja.
11.10 Con una ganzúa dentro de la mochila, haz que te pillen con algo ilegal: se la llevan también.
11.11 `/busybusiness nomad`: lleva la mochila a la espalda.

## Pendiente de arte (no es fallo)

- La capa de ladrón no se ve puesta.
- La carpeta del archivo usa el dibujo del libro escrito de Minecraft.
- El canto del templo es provisional (el del allay más grave).
