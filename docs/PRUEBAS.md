# Pruebas en el juego (guía de Marc)

Todo lo que está hecho y aún no has probado, rehecha el 20 dic tras tu tercera prueba, ordenado para jugarlo seguido. Está dividido en **tandas**: cada una cabe en una sesión y no depende de las siguientes. Los detalles de cada cosa siguen en `docs/PROGRESO.md`. Esta guía es el orden y la lista de comprobación.

**Cómo apuntar lo que veas**: el número de la prueba y "bien", o lo que ha pasado. Por ejemplo: `6.5 el comandante no aparece`. Si algo falla, una captura y el archivo `neoforge/run/logs/latest.log` me ayudan mucho.

## Tanda A: lo arreglado el 20 dic (empieza por aquí)

A.1 a A.8, bien (21 dic). Sigue por **A.7b** y luego A.9.

A.7b **Fogata, dejar pasar**: con los vecinos reunidos al anochecer, mira a los que no se quedan (van a casa): cuando pasan junto a uno de pie, este se aparta un poco y luego vuelve. Nadie se queda atascado. Si alguno se atasca igual, hazme una captura del sitio: en la prueba automática no he conseguido reproducirlo.

En un **mundo nuevo** si puedes (los edificios del calabozo nuevo solo salen donde aún no hay calabozo). Cierra el juego y vuelve a lanzarlo antes. Ya están bien y no hace falta repetir: R.1, R.5, R.10, R.11, R.13, R.14, y de R.12 los bancos y la conversación.

A.1 **Puertas de día**: recién llegado a una aldea, las puertas de las casas no se abren ("Cerrada con llave"). El ayuntamiento, el templo y la taberna sí. Haz un par de encargos (fama 10) y las casas sin dueño ya se abren de día.
A.2 **Cerrar**: una puerta que está abierta se puede cerrar. Ya cerrada, no la vuelves a abrir.
A.3 **20 intentos**: con vecinos a menos de 24 bloques, intenta abrir una puerta cerrada una y otra vez (despacio, no doble clic). A los 4, 10 y 16 te avisan en el chat y te miran mal; a los 20, uno llama a un golem y salen las marcas de la mira.
A.4 **Calabozo nuevo** (`/busybusiness townhall` en una aldea sin calabozo): ventanucos con barrotes a los lados, puerta de hierro, catre, cubo de agua, paja, telarañas y calavera. Mira si algo queda raro.
A.5 **Detención**: haz que te lleve un golem (A.3, o pega a un niño sin dinero encima). Con F5: te lleva con **los dos brazos** levantados. Abre la puerta, te lanza dentro, pierdes **medio corazón** y la puerta se cierra. Si algo te deja atrapado: `/busybusiness pardon`.
A.6 **Golem del calabozo**: el comandante aparece delante de la celda sin daño y sin ahogarse. Si lo matas, a los 6 días vuelve uno, igual de bien colocado.
A.7 **Fogata**: al anochecer (`/time set 12500`) los vecinos se quedan junto al fuego mucho más rato (hasta las 16000, unos 3 minutos y medio reales). Rómpele el tronco a uno sentado: sacude la cabeza **una vez**, te mira mal un par de segundos y se va a casa.
A.8 **Encargos**: cumple uno: cobras al menos 1 esmeralda. El mismo día el tendero tiene otro, hasta 3. Agachado al gestor sin carta: tu fama y cuánta te falta.
A.9 **Éxodo** (`/busybusiness exodus` en una aldea con otra cerca; `/busybusiness locate` te dice cuáles hay y a cuántos bloques): suena la campana, se ponen en fila y esperan un momento a juntarse. Salen **todos con mochila a la espalda y sin mulas**, hacia la otra aldea, en línea más o menos recta, también de noche. Síguelos: la mochila no parpadea ni se pierde, y **llegan**: al entrar en la otra aldea van hacia la campana, se quitan la mochila y viven allí (`/busybusiness village` allí: salen en la lista). Pruébalo también en otra aldea distinta.
A.10 **Aldea tomada** (`/busybusiness raid big`, o `raid lost`): 10 guardias (6 en la pequeña), más duros. Lleva o deja que venga un golem: dime si pelea o se queda quieto, y si era de día o de noche.
A.11 **Gestor muerto**: mata al gestor de una aldea (o usa la que ya no tiene) y pasa al día siguiente (`/time add 24000` cerca de la campana): "Ha llegado un gestor nuevo a la oficina" y está junto a la mesa. Lo mismo con el banquero.
A.12 **Dos campanas**: en la aldea donde la alcaldesa cambió de nombre, acércate a las dos campanas: sale en el chat que eran la misma aldea. Desde entonces cada vecino tiene un solo nombre y hay un solo alcalde.
A.13 **Bebés**: en una aldea recién descubierta con bebés, míralos de cerca: tienen nombre.
A.14 **`/busybusiness locate`**: sin nombre, lista las aldeas (las más cercanas primero, "de oídas" las no visitadas). Con nombre (`/busybusiness locate fuen`, sin tildes ni mayúsculas, y con Tab para completar): sale esa. Clic en las coordenadas verdes: escribe el `/tp` para que lo envíes. Clic en [copiar]: copia las coordenadas.
A.15 **R.7 (sigue pendiente)** Dependiente: contrátalo, y de 1000 a 11000 (`/time set 1000`) va detrás del mostrador y se queda. Por la tarde-noche, vida normal.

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

1.1 **(repetir así)** Casi todas las aldeas de Minecraft tienen más vecinos que camas, y sin cama libre no nace nadie (eso explica que veas pocos aldeanos; te lo pregunto aparte). Para probarlo: pon 6 camas en una casa de la aldea y pasa 15 días (`/time add 24000` varias veces, cerca de la campana). Deben nacer bebés con nombre.
1.2 Bien: no crían. Que cojan pan es de Minecraft: recogen pan, zanahorias, patatas, remolacha, trigo y semillas del suelo. En una aldea viva ya no les sirve para criar.

1.3 Si alguien se va (hambre), anda hacia fuera y desaparece lejos.
1.4 Mercado con tiendas: mesas con el faldón de rayas hacia el pasillo, cartel en la del centro y género encima.
1.5 Canas: en una aldea vieja, los ancianos llevan canas. Mira si algún gorro de oficio las tapa.
1.6 Agachado (mayúsculas + clic derecho) a un tendero: te dice su encargo. Otra vez agachado: aceptado. Cúmplelo (trae el género o entrega el paquete al vecino que dice el paquete): cobras esmeraldas.
1.7 Acepta un encargo y no lo hagas: a la noche siguiente, aviso de que se ha cansado de esperar.
1.8 Con la lupa en la mano, Tab: debajo del panel, tu nivel y cómo te ven.
1.9 Tras unos días de encargos, agachado al gestor: carta de vecindad. Antes de tenerla, comprar terreno en el ayuntamiento te dice que hace falta ser vecino.

## Tanda 2: el pueblo (paso 4)

Del 2.1 al 2.6, bien.

2.7 Ese día, el quiosquero vende la **lupa exclusiva** por 45 esmeraldas y una lupa normal.

## Tanda 3: los delitos (paso 5, en supervivencia)

3.1 Abre un cofre de una casa delante de un aldeano y saca algo: "¡Te han visto robando!", marcas en la mira hacia quien te ha visto, y multa.
3.2 Hazlo de noche a 10 bloques de un aldeano: no te ve.
3.3 Repite hasta ir al calabozo: barrotes reforzados (cuestan de romper), paja y cartel del fondo. Paga 20 en el cartel o espera 3 minutos.
3.4 Pega a un niño con cosas encima: te lo quitan todo. Rompe los barrotes y sal: los golems van a por ti. Haz clic a un golem con las esmeraldas que debes: se calman.
3.5 Sales o pagas: "Tus cosas te esperan en el arcón". Clic al arcón del ayuntamiento: te lo devuelve. Si aún debes algo, no te lo da.
3.6 Faja (cuero, lana, cuero): clic derecho la abre, 3 bolsillos de 16. Lleva dos y comete un delito grave: solo se salva una.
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
5.4 La crónica de las dos aldeas apunta el éxodo de A.9: en la que se vacía, que se va la gente; en la otra, que han llegado.
5.5 Haz un encargo o un delito en una aldea: días después, tu fama en la vecina se mueve la mitad.
5.6 Lejos de las aldeas (más de 250 bloques), `/busybusiness camp`: tienda de lana, fogata y 2 o 3 excursionistas con su ropa. Clic derecho: noticias de las aldeas. Si uno busca casa, pincha una aldea: días después llega allí. Con pan en la mano, te compran.
5.7 `/busybusiness estates`: las fincas con coordenadas. Ve a una: se construye al acercarte (campo, corral o huerto, y cobertizo). Clic al capataz: compra 64, entrega semanal, comprar la finca si está en venta. Los jornaleros te mandan al capataz.

## Tanda 6: raids, comandante y pillager bondadoso (pasos 7 y 8)

6.1, 6.2, 6.3 y 6.7, bien (6.3 se repite en A.10).

6.4 Una raid de verdad (con mal presagio): defiéndela y mira la crónica y tu fama al acabar.
6.5 Delante de la comisaría (el calabozo), un golem "Comandante" con banda roja e insignia. Estando en busca, el alcalde te manda a él; clic derecho y pagas.
6.6 Mata al comandante: 5 días sin otro; al sexto vuelve uno.
6.8 Con mal presagio (bebe una botella ominosa), acércate a su aldea: te avisa por el chat. Si muere en la raid, junto a su cama sale el cartel TRAITOR y un hacha colgada.
6.9 En una aldea con pillager bondadoso, `/busybusiness assault tomorrow`: te avisa de que mañana vienen y por qué camino. Al día siguiente por la mañana, cerca: cuerno, "¡Pillagers por el camino del ...!" y 3 a 5 pillagers por ese lado.
6.10 Mátalos: campana y defensa en la crónica. Con `/busybusiness assault now` y sin hacer nada: a los 4 minutos se van y la crónica dice que se llevaron género.

## Tanda 7: cultura (paso 8)

7.1, bien.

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
