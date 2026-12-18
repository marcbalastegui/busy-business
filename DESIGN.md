# DESIGN.md: diseño de Busy Business

> Todo lo que hay aquí lo ha **decidido Marc** (10 y 11 dic 2026), salvo lo marcado como *propuesta*. Las **cifras** (subvención, alquiler, intereses, tamaños) están **todas por decidir**: se equilibrarán con el simulador.

## 1. Qué es

Un mod de Minecraft (**NeoForge 1.21.1**, port a 26.x más adelante) donde **las aldeas tienen vida económica** y el jugador monta una empresa dentro de ellas. Es para el público, con licencia **MIT**. Nombre nuevo, decidido por Marc el 16 dic: **Ecosystem** (hasta que se cambie en el código, sigue siendo Busy Business).

- **El centro son las aldeas** y dar vida a sus aldeanos, que en vanilla no la tienen. La empresa es la forma de jugar con ese ecosistema.
- **Un jugador primero.** El multijugador, más adelante.
- **Moneda**: la esmeralda.
- **Genérico**: sin guiños a otros universos.

### Normas generales
1. **Época**: nada de tecnología moderna. Libretas, libros de cuentas, sellos, cartas, mensajeros. Nada de tarjetas, cajeros, ordenadores ni TPV.
2. **Delegar**: Minecraft es un juego muy completo y el negocio no puede comerse todas las horas. Toda tarea repetitiva se tiene que poder delegar contratando a alguien.
3. **Los costes fijos dan la presión** desde el principio (alquiler, impuestos, licencias), no la deuda.

### En qué se diferencia
- **Hex's Businesses** (el competidor más cercano) va de tiendas con estética moderna (tarjetas, cajeros, ordenador, bolsa). Nosotros: época y recorrido completo de emprendedor dentro de una aldea que reacciona.
- **MCA Reborn** cubre la vida *social* de los aldeanos (familias, personalidades). **Decidido por Marc el 12 dic: no buscamos compatibilidad con MCA, queremos ser su competencia** con un toque **vanilla+**: aldeas que se sienten vivas sin que los aldeanos dejen de ser aldeanos de Minecraft con sus oficios.

## 2. Fases

| Fase | Qué entra |
|---|---|
| **1** | Gestoría, ayuntamiento, un banco por aldea, tienda (mostrador, almacén, caja, pizarra), proveedores de la aldea, demanda con bolsa de cada aldeano y saturación, lonja, libro de caja, empleados sencillos (dependiente, recaudador, contable), terreno con mojones |
| **2** | Varios bancos con condiciones distintas, empleados con carácter (honrado, vago, ladrón), quiebra, encargos |
| **3** | Calendario, estaciones, festivales y crisis, rival NPC, marca con estandartes, vida visible de la aldea |
| **4** | Rutas entre aldeas, tipos de negocio con mecánica propia, integración con Create |
| **5** | Multijugador |

## 3. La partida en la fase 1

1. **Llegas a la aldea.** En la **gestoría** das de alta tu empresa (nombre que eliges tú), eliges **sector** y te dan la **licencia** sellada. Recibes una **subvención** (regalo) con condición ligera (*propuesta de cifra*: mantener el negocio abierto 30 días o devolverla). El gestor **tramita por ti** (alquiler, contratos) a cambio de una comisión, y te da una **carta de presentación** para el banco y una **hoja de trámites** con los pasos pendientes, que hace de tutorial.
2. **En el banco** abres cuenta (te dan la **libreta**), te ingresan la subvención y, si quieres, pides un préstamo.
3. **Alquilas un puesto** en la plaza. Más adelante puedes comprar terreno y construir tu local.
4. **Firmas con proveedores** de la aldea (opcional: también puedes producir tú).
5. **Contratas** dependiente, recaudador y contable, y te vas a jugar. El **libro de caja** te cuenta qué ha pasado.

Si la aldea no tiene gestoría, **el ayuntamiento hace de gestoría**, peor y más lento.

**Detalle de la gestoría** (aprobado por Marc el 11 dic; cifras provisionales, en `CompanyTuning`):
- **Alta**: nombre de 3 a 32 letras, único en el mundo (sin distinguir mayúsculas). Una empresa por jugador en cada aldea; en la fase 1, un solo dueño. El alta es gratis e incluye la licencia del primer sector, y se hace en el momento (también en el ayuntamiento).
- **Licencias**: 1 esmeralda a la semana por sector, como recibo del banco que va a la tesorería. Cada sector nuevo cuesta 15 de alta. Una tienda vende cualquier producto de los sectores con licencia de su empresa, y los contratos con proveedores siguen la misma regla. Si un recibo de la tasa falla del todo, ese sector queda suspendido (no se vende nada de él) hasta pagar la deuda.
- **Subvención**: 20 esmeraldas que salen de la tesorería; si tiene menos, se da lo que haya. Cada aldea empieza con la tesorería en su reserva (50). Se ingresa cuando la empresa tiene cuenta en el banco. Condición: tienda abierta (con local; las vacaciones cuentan) al menos 24 de los 30 días siguientes. Si no se cumple, llega un recibo para devolverla; si falla, es deuda con el ayuntamiento y no se puede comprar ni alquilar. Una subvención por jugador y aldea.
- **Trámites con comisión** (para el gestor, que es un aldeano: el dinero vuelve a la aldea): alquilar puesto, 1; comprar parcela, 2 % del precio; contrato con un proveedor, 5 % de su primera semana; contratar a un empleado, 1. Si no hay dinero para el trámite y la comisión, el trámite falla y no cuesta nada.
- **El ayuntamiento como gestoría**: cada trámite tarda 2 días, la comisión es un 50 % más alta (va a la tesorería) y no da carta de presentación.
- **Carta de presentación**: sin ella, durante las primeras 4 semanas el banco presta sin garantía la mitad.
- **Hoja de trámites**: alta, cuenta en el banco, local (puesto o parcela), tienda puesta en él, precios en la pizarra, género (contrato o producción propia) y empleados (opcional). Se marca sola según lo hecho.

**La gestoría en el juego** (plan propuesto por Claude y aprobado por Marc el 12 dic; cifras provisionales):
- **Mesa de gestoría**: bloque de trabajo con receta. Un aldeano sin oficio la coge y se hace **gestor** (oficio nuevo del mod; gana como un aldeano sin oficio y las comisiones van aparte). Hablar con el gestor abre la gestoría.
- En la gestoría: **alta** (nombre y sector), licencias, estado de la subvención, **hoja de trámites** y **añadir sector**.
- **El sector ya no se elige en el mostrador**: el mostrador de un jugador con empresa en esa aldea es una tienda de la empresa y vende lo que cubren sus licencias. Sin empresa, el mostrador pide darse de alta. Las tiendas de antes siguen vendiendo hasta que su dueño da de alta una empresa en esa aldea.
- Con el banco en el juego (13 dic): la subvención se ingresa al abrir la cuenta, las licencias se cobran como recibos y añadir sector cobra los 15 de la cuenta.
- Sin gestor en la aldea no hay alta hasta que llegue el ayuntamiento como gestoría (paso 3).

## 4. Sistemas

### 4.1 Aldea y aldeanos
- La economía se simula **por aldea**, una vez por **día de juego**, con puesta al día al cargar la zona.
- **Cada aldeano tiene su bolsa**: gana con su oficio (el granjero vende su cosecha) y gasta en las tiendas, la tuya incluida. **Fase 1.**
- **Autoconsumo** (decidido por Marc el 11 dic): quien produce un bien que también necesita se abastece solo. El granjero come su propio pan y siembra sus semillas, y no los compra. Lo que ofrece a los negocios es lo que le sobra. El resto de aldeanos sigue necesitando tiendas: sin tienda, pasan hambre (sigue sin haber mercado abstracto, 4.2b).
- **Necesidades según la profesión**: todos comen; el granjero necesita azadas y semillas, el herrero carbón y hierro, el pastor tijeras, el bibliotecario papel y tinta. Lo que compra una aldea depende de quién vive en ella.
- **Los demás oficios de Minecraft** (aprobado por Marc el 12 dic; cifras provisionales, en `DefaultCatalog`). Todos comen pan; además, al día:
  - Carnicero (gana 1,2): carbón 2. Produce **cuero** (2 al día) para el peletero.
  - Cartógrafo (1,5): papel 3, tinta 0,5.
  - Clérigo (1,5): papel 1, frascos de vidrio 1.
  - Pescador (1,2): hilo 1, carbón 1.
  - Flechero (1,5): hilo 1, pedernal 1.
  - Peletero (1,5): cuero 2.
  - Albañil (1,5): arcilla 4, carbón 1.
  - Herrero de armas (1,8): carbón 2, hierro 0,5.
  - **Herreros recortados** (aprobado por Marc el 12 dic): herrero de herramientas, armero y herrero de armas necesitan carbón 2 y hierro 0,5 al día. Con lo de antes gastaban 2,25 al día y ganaban 1,80.
  - Productos nuevos, todos de **Materiales** y sin caducidad: hilo 0,15, pedernal 0,10, cuero 0,60, arcilla 0,10, frasco de vidrio 0,20.
  - Los oficios de otros mods cuentan como aldeanos sin oficio.
  - Otras comidas (pescado, carne) como alternativa al pan: por decidir.
- La aldea tiene **tesorería** (la del ayuntamiento). Una aldea rica crece y tiene más clientes; una que empobreces se hunde contigo.

### 4.2 Demanda y precios
- Cuánto se compra depende de **cuántos lo necesitan**, de **su dinero** y de **tu precio**.
- **Saturación**: vender de más hunde la venta de ese producto unos días, aunque lo abarates. Así una granja automática no rompe la economía.
- **Lonja**: tabla de precios de referencia de la aldea, en el ayuntamiento o la plaza, actualizada cada día.
- *Propuesta*: el valor base de cualquier objeto se calcula a partir de su receta (para soportar objetos de otros mods), con valores en datapack para lo que no tiene receta.

### 4.2b Reputación y gasto de los aldeanos (decidido el 11 dic, tras el simulador)
Problemas que encontró el simulador: cobrar precios abusivos daba más beneficio que vender a precio justo, y la bolsa de los aldeanos crecía sin parar (de 5 a 25-40 esmeraldas en 30 días), lo que acaba en inflación. Diseño propuesto por Claude y **aprobado por Marc el 11 dic**. Todas las cifras son provisionales (están en `Tuning`).

**Reputación (fase 1, adelanta los clientes habituales)**
- Cada aldeano tiene una **opinión de cada tienda**, de -100 a +100, y empieza en 0. La reputación de la tienda es la media de **quienes la han tratado** (confirmado por Marc el 11 dic). Antes era la media de todos, pero con el autoconsumo los granjeros no compran pan, su opinión se quedaba en 0 y el boca a boca protegía al que abusa (x1,5 volvía a ser más rentable que el precio justo).
- Precio justo: el mayor entre la lonja y el valor base. Comprar hasta x1,25 de ese precio es trato justo (+2); hasta x1,5, caro (-3); por encima, abuso (-10). Si el aldeano tenía hambre y pagó por encima de lo justo, -5 más. Irse sin comprar por caro, -3. Que la pizarra tenga el producto y no haya género, -1.
- Cada día la opinión se olvida un 3 % hacia 0, y el boca a boca la acerca un 5 % a la media de los clientes de esa tienda.
- **+30 o más, cliente habitual**: acepta un 10 % más de precio y llena la despensa entera. **-30 o menos, desconfía**: si otra tienda tiene lo mismo, va a la otra. **-60 o menos, no vuelve**, ni con hambre.
- Con la tienda **cerrada por vacaciones**, la reputación queda congelada (ni olvido ni boca a boca).
- Sin "mercado de la aldea" abstracto: si boicotean tu única tienda, pasan hambre. La aldea sufre tu abuso.
- **Trato justo hasta x1,25** (confirmado por Marc el 11 dic): la propuesta inicial decía x1,1, pero con eso x1,25 era el precio más rentable y a la vez hundía la reputación. Se igualó a x1,25, que es lo que el aldeano acepta sin prisa.

**Gasto de los aldeanos (sumideros de dinero)**
- **Impuesto vecinal**: el 10 % del sueldo de cada día va a la tesorería del ayuntamiento. La tesorería guarda una reserva (50 esmeraldas) y gasta el resto en obras para la aldea.
- **Colchón y caprichos**: cada aldeano quiere tener ahorrado el sueldo de 7 días. Cada día gasta el 15 % de lo que pase de ese colchón en cosas que no son necesidades. Por ahora ese dinero sale de la economía; más adelante, la tienda del jugador podría vender caprichos y llevárselo (por decidir). El día de mercado semanal (fase 3) podrá sustituirlo.

### 4.3 Compras de los aldeanos
**Híbridas**: las cuentas siempre se simulan en el servidor. Si el jugador está cerca, los aldeanos hacen cola, miran y compran de verdad; si está lejos, la tienda vende igual en segundo plano.
- **Hecho el 14 dic** (cómo, propuesta de Claude aceptada por Marc): el cliente compra en el mostrador con las mismas reglas que el cálculo diario, y esa visita es su paso por esa tienda del día, así que por la noche no vuelve. Estar cerca no da más ventas; deja verlas.

### 4.4 Tienda
- **Sector con licencia**: solo vendes lo de tu sector. Ampliar de sector cuesta dinero.
- **Puesto alquilado** en la plaza al principio; luego, **local propio** en terreno comprado.
- **Almacén**: donde llega el género. **Mostrador**: vende directamente de lo que hay en el almacén (sin reponer a mano).
- **Pizarra de precios**: apuntas el precio de cada producto y al lado sale el de la lonja ("Pan: 3 · Lonja: 2").
- **Caja**: los aldeanos pagan en esmeraldas que se quedan en la caja de la tienda. Hay que llevarlas al banco (o que las lleve el recaudador).
- **Género que caduca** (decidido por Marc el 11 dic): cada producto tiene unos días de vida; el **pan, 4 días** (provisional). Las semillas, las herramientas, el carbón, el hierro, el papel y la tinta no caducan. El almacén guarda el género por lotes, el mostrador vende primero lo más viejo y lo caducado se tira al anochecer (el libro de caja lo apunta como "se echó a perder"). La despensa de los aldeanos no caduca.
- **Cerrar por vacaciones**: los gastos fijos siguen, pero la reputación no cae por tener la tienda vacía.

**La tienda en el juego, fase 1** (plan propuesto por Claude y aprobado por Marc el 12 dic; cifras provisionales):
- **Fracciones de esmeralda** (decisión de Marc): **la caja lleva la cuenta por escrito**, con céntimos. Se sacan esmeraldas enteras; lo que no llega a una esmeralda queda apuntado. No hay moneda pequeña.
- Cuatro bloques con receta: **mostrador** (al colocarlo nace la tienda; en él se elige el sector, que no se puede cambiar, y se lee la página de ayer), **almacén** (como un cofre: lo que hay dentro es el género), **caja** y **pizarra de precios**. Almacén, caja y pizarra pertenecen al mostrador más cercano a 8 bloques o menos. Solo el dueño los usa.
- **La aldea** es la de la campana más cercana a 64 bloques del mostrador. Cuenta a los aldeanos adultos cerca de esa campana (los que tienen otra campana como punto de reunión no). Un aldeano que no se ve 3 días seguidos se da por muerto o ido.
- **El día**: al amanecer se vive el día anterior de cada aldea con un mostrador cargado. Si la zona estuvo descargada, al volver se viven los días perdidos. El primero usa la presencia medida; en los demás no había nadie en el mostrador.
  - *Cambiado por Claude el 13 dic (Marc aprobó el paso)*: antes se vivían **7 días como mucho** y el resto se saltaba, así que irse lejos congelaba alquiler, sueldos y préstamos. Ahora se viven **todos**, de 28 en 28 cada segundo para no congelar el juego.
  - Una aldea también vive sus días con la **campana cargada** si tienes empresa en ella, aunque no haya mostrador (cuenta, préstamo, licencias).
  - Los aldeanos solo se cuentan con la campana cargada: lejos no se vería a nadie y se darían por muertos.
  - Un **mostrador descargado** en una aldea que vive (por ejemplo, el segundo mostrador, lejos de la campana) sigue vendiendo y recibiendo género en sus cuentas. Lo que cabe en el almacén se calcula con su tamaño de la última vez que se vio, y al volver a cargarse el almacén se pone al día con las cuentas. Antes, al volver, el almacén mandaba y lo vendido reaparecía.
- **Presencia**: el rato que el dueño pasa a 8 bloques del mostrador de día, sobre el total del día.
- Los aldeanos **compran "por detrás"**: no caminan al mostrador. Eso vendrá después, encima de esto.
- Provisional hasta llevar el resto al juego: no hay gestoría, terreno, proveedores, banco ni empleados en el juego. El mostrador funciona en cualquier sitio, no hay tasas ni alquiler y el género se mete a mano.

### 4.5 Banco
- **Cuenta**: ingresas y sacas esmeraldas en el mostrador del banquero; el saldo queda apuntado en tu libreta.
- **Domiciliaciones**: el banco paga solo los recibos (alquiler, impuesto del terreno, licencias, proveedores). Sin saldo: recibo impagado y recargo.
- **Sin intereses por ahorrar** (al menos en la v1).
- **Préstamo con y sin garantía**. Sin garantía: poco y caro. Con el terreno como garantía (hipoteca): más y más barato, pero el impago acaba en embargo. Lo prestado depende del historial, del tamaño de la aldea y de la garantía. **Cuota fija semanal** (7 días de juego).
- **Impago por escalones**: 1 cuota impagada, aviso y recargo; 2, baja el historial y los créditos encarecen; 3, embargo del local o del terreno hipotecado.
- **Registro de morosos compartido** entre todos los bancos. La información **viaja por mensajero con retraso según la distancia**: la aldea vecina se entera en días, una lejana en semanas.
- Aldeas pequeñas: un banco con malas condiciones. Aldeas grandes: varios bancos con condiciones distintas (fase 2).

**Detalle del banco** (propuesto por Claude y **aprobado por Marc el 11 dic**; cifras provisionales, en `BankTuning`):
- **Libreta** = extracto: cada movimiento con día, concepto, importe y saldo. Sin descubierto.
- **Recibos domiciliados**: se cobran al amanecer, del más antiguo al más nuevo, enteros o nada. Si no hay saldo para todos, **manda el orden de vencimiento**: no hay prioridad para el banco ni para los proveedores (decidido por Marc el 11 dic). Sin saldo: recargo del 10 % (mínimo 0,5) y se reintenta cada día 7 días; después falla y se avisa al cobrador, que decide qué hace (por ejemplo, el proveedor, 4.8).
- **Préstamo con interés plano** y cuota semanal fija (100 al 20 % en 8 semanas = 8 cuotas de 15). Cada cuota es un recibo más.
- **Sin garantía**: hasta 2 esmeraldas por aldeano, al 25 %, 8 semanas como mucho; lo que ya debes sin garantía resta del límite. **Con garantía**: hasta el 60 % de su valor, al 10 %, 26 semanas como mucho; una garantía no puede respaldar dos préstamos. Por ahora la garantía es "un id y un valor"; será el terreno cuando exista.
- **Devolver antes de tiempo**: lo que queda de principal más el interés de la semana en curso (y lo atrasado). Sin penalización.
- **Impago de cuotas** (cuenta las cuotas pendientes; pagarlas lo pone a 0): 1, aviso y recargo; 2, historial a "malo" y al registro de morosos; 3, embargo de la garantía, o del local si no había.
- **Historial con cada banco**: bueno (límite x1,5 e interés -5 puntos), normal, malo (x0,5 y +10), moroso (sin préstamos sin garantía; hipoteca x0,5 y +15). Se sube un nivel cada 8 cuotas seguidas pagadas el día que tocan.
- **Registro de morosos**: único, pero cada banco se entera con retraso, 1 día por cada 300 bloques (mínimo 1 día). Se sale 14 días después de no deber nada atrasado a quien te apuntó.
- En la fase 1 el banco presta sin límite de caja. El interés hace de sumidero de dinero.

**El banco en el juego** (plan propuesto por Claude y aprobado por Marc el 13 dic; cifras provisionales):
- **Mesa del banquero**: bloque de trabajo con receta. Un aldeano sin oficio la coge y se hace **banquero**. Hablar con él abre el banco. Un banco por aldea; sin banquero no hay banco.
- **La cuenta es de la empresa**: primero hay que darse de alta en la gestoría. Al abrirla se ingresa la subvención en el momento, empiezan los recibos de las licencias y se puede añadir sector.
- **Ingresar** esmeraldas del inventario y **sacar** esmeraldas enteras (los céntimos se quedan en la cuenta).
- **Libreta**: objeto que se da al abrir la cuenta. Usarla enseña el extracto (día, concepto, importe y saldo). Lo que vale está guardado en el banco, no en la libreta. **Si se pierde, el banquero da otra por 0,5** (decidido por Marc el 13 dic). Con la pantalla nueva (encargo de Marc, `docs/GUI_TIENDA_Y_PAPELES.md`, hecho el 14 dic), **la libreta vieja sale anulada**: vale solo la más nueva.
- **La licencia es un objeto** (decidido por Marc el 14 dic): la gestoría la da al darse de alta y al añadir sector. Solo sirve para enseñarla; lo que vale está en el servidor, como la libreta.
- **Carta de presentación** (decidido por Marc el 13 dic): el gestor la da como objeto al darse de alta y se entrega al banquero al abrir la cuenta. Si no se lleva, el banco presta la mitad las primeras 4 semanas, como sin carta.
- **Préstamo** solo sin garantía por ahora (la hipoteca llega con el terreno): oferta, cantidad y semanas, y devolución anticipada.
- **Los recibos se cobran de la cuenta, nunca de la caja** (confirmado por Marc el 13 dic): hasta que haya recaudador, el jugador lleva las esmeraldas al banco.
- **El día**: cada amanecer, primero el banco cobra los recibos, luego la gestoría (subvención, licencias) y luego el ayuntamiento (lo cobrado va a la tesorería). Lo que hace el jugador durante el día lleva la fecha del día que se está viviendo.

### 4.6 Ayuntamiento
- **Vende el suelo** y cobra un **impuesto periódico** pequeño por él.
- Cobra impuestos y licencias a la **tesorería de la aldea** y la **reinvierte** en la aldea (murallas, farolas, festivales).
- Hace **encargos** (fase 2) y lleva el **tablón de noticias**.

### 4.7 Terreno
- **Compra más impuesto periódico** pequeño.
- Límites con **mojones**: un bloque en cada esquina.
- **Desde el paso 3 de Ecosystem (decidido por Marc el 17 dic)**: para comprar terreno nuevo hay que ser vecino de esa aldea; el ya comprado se queda. Ver 6, "El jugador como vecino".
- **Aprobado por Marc el 11 dic** (antes eran propuestas): el mostrador solo funciona en suelo propio o alquilado; el suelo junto a la plaza es más caro (más clientes) y el de las afueras más barato (menos clientes); hay tamaño máximo de parcela; no se puede comprar suelo con casas ni bloques de trabajo de aldeanos.
- **Detalle** (aprobado por Marc el 11 dic; cifras provisionales, en `LandTuning`):
  - **Parcela**: rectángulo entre los cuatro mojones, de 5×5 a 16×16. Dos parcelas no se pisan. El núcleo guarda el rectángulo; la capa de Minecraft pone los mojones y avisa de casas y bloques de trabajo.
  - **Zonas** según la distancia del centro de la parcela a la plaza (la campana): centro hasta 24 bloques (1,50 por bloque, llegan todos los clientes), barrio hasta 64 (0,90, el 80 %), afueras (0,45, el 50 %). Los clientes que no se acercan ese día no pasan por la tienda y su opinión no cambia. El precio se multiplica por aldeanos/16, entre 0,5 y 3: un 8×8 en el centro de una aldea de 16 cuesta 96. **Precios triplicados por decisión de Marc el 11 dic**: a 0,50 por bloque, comprar el primer día ganaba de calle al puesto; ahora se empieza en el puesto y se compra cuando el negocio lo permite.
  - **Puestos en la plaza**: uno por cada 8 aldeanos, como mínimo 2; cuadrados de 3×3 en el centro. Alquiler de 5 a la semana. Se pueden dejar: se conservan hasta el final de la semana empezada. Si no hay puesto libre, toca comprar.
  - **Impuesto del terreno**: el 1 % del precio de compra a la semana. Alquiler e impuesto se cobran como recibos del banco y van a la tesorería. La compra también va a la tesorería.
  - **Impago** (recibos que fallan del todo, tras los reintentos del banco): el puesto se pierde al primer fallo. La parcela va por escalones: al primero, aviso; al segundo, registro de morosos; al tercero, el ayuntamiento se la queda. Con deudas pendientes con el ayuntamiento no se puede comprar ni alquilar. Al perder la tierra la deuda se da por saldada, y se sale del registro 14 días después.
  - **Hipoteca**: la parcela es la garantía, valorada a su precio de hoy. Si el banco embarga, la parcela vuelve al ayuntamiento para venderse otra vez y la tienda cierra. Un préstamo sin garantía embargado se lleva el local que tengas (puesto o parcela).
  - **Revender** al ayuntamiento: al 75 % del precio de hoy, si la parcela no respalda un préstamo y la tesorería tiene con qué pagar.
- **Los mojones enseñan el terreno** (pedido por Marc el 13 dic; hecho así por Claude el mismo día): mientras llevas un mojón en la mano, cada rectángulo de tus mojones se dibuja en el suelo con polvo **verde** si el alcalde lo vende y **rojo** si no. Las camas, bloques de trabajo o la campana que estorban se marcan con una columna roja. Encima de la barra de objetos sale el tamaño del más cercano y por qué no vale (tamaño, ya es de alguien, hay algo dentro, ninguna aldea cerca). Solo lo ve quien lleva el mojón. Las parcelas que ya son tuyas no se dibujan.
- A revisar más adelante: que los aldeanos vendan sus parcelas (por ejemplo, en crisis o al mudarse).

**El ayuntamiento y el terreno en el juego** (plan propuesto por Claude y aprobado por Marc el 13 dic; cifras provisionales):
- **Mesa del ayuntamiento**: bloque de trabajo con receta. Un aldeano sin oficio la coge y se hace **alcalde** (nombre decidido por Marc). Hablar con él enseña la tesorería, los precios del suelo, los puestos libres y el terreno de tu empresa, con botones para alquilar o dejar un puesto y comprar o revender una parcela.
- **El puesto se monta donde pones el mostrador** (decidido por Marc; **cambiado el 16 dic**: es una parada del mercado, ver 6; esto vale solo en aldeas sin mercado): un 3×3 con el mostrador en medio, a 24 bloques o menos de la campana y sin pisar terreno de nadie. Sigue habiendo un puesto por cada 8 aldeanos (mínimo 2).
- **Mojón**: bloque con receta. Uno en cada esquina; el alcalde encuentra el rectángulo y dice zona, precio e impuesto. No se puede comprar si un lado mide menos de 5 o más de 16, si pisa terreno de otro o si dentro hay una cama, un bloque de trabajo o la campana. Los mojones son solo marcas: romper uno no quita la parcela.
- **Sin protección en la fase 1** (decidido por Marc): cualquiera puede construir y romper en tu terreno.
- **El mostrador solo vende en suelo propio o alquilado**: fuera de él, la pantalla lo dice y no vende. Las tiendas de antes de la gestoría dejan de vender.
- **Los trámites del terreno van por la gestoría de la aldea** (propuesta de Claude, confirmada por Marc el 13 dic): se piden desde el alcalde, pero los hace el gestor (al momento y con su comisión) o, si no hay gestor, el propio ayuntamiento (2 días y comisión un 50 % más cara). Todo se paga desde la cuenta del banco.
- **El ayuntamiento como gestoría**: donde no hay gestor, el alcalde da de alta empresas y licencias, sin carta de presentación.
- **Hipoteca** en el banco sobre cada parcela comprada que no respalde ya un préstamo. Si el banco embarga, la parcela vuelve al ayuntamiento y la tienda cierra; un préstamo sin garantía embargado se lleva el terreno donde están tus tiendas.

### 4.8 Proveedores
- En la fase 1, **los productores de la propia aldea**. Lo que pueden vender depende de la aldea (cuántos productores, estación, malas cosechas). Comprarles da trabajo y dinero a la aldea.
- **Contrato** en papel y con sello (objeto): producto, cantidad diaria, duración. **Solo precio de mercado.** Se puede **rescindir con preaviso**.
- **Entrega** cada mañana en el almacén. Híbrida: si estás cerca ves llegar al carretero.
- **Pago** por domiciliación semanal. Sin saldo, deja de servir y entra en el registro de morosos.
- Cada productor tiene **fiabilidad**; el contrato lleva **indemnización** si falla.
- **Calidad** de los productos: más adelante.

**Detalle de los proveedores** (propuesto por Claude y **aprobado por Marc el 11 dic**; cifras provisionales, en `SupplyTuning` y `DefaultCatalog`):
- **Quién produce qué** (tabla de datos, pasará a JSON): granjero, 8 panes y 6 semillas al día; herrero de herramientas, 0,5 azadas y 0,5 tijeras al día. Carbón, hierro, papel y tinta no los produce nadie de la aldea por ahora.
- **Contrato con un aldeano concreto**: producto, cantidad diaria y semanas. La **cantidad diaria admite decimales** (como mínimo 0,1; decidido por Marc el 11 dic): "0,5 azadas al día" es una azada cada 2 días. El productor acumula y entrega cada unidad entera en cuanto la completa; si falla un día, ese trabajo se pierde y la indemnización se calcula sobre lo que tocaba ese día. Lo que puede ofrecer es lo que produce menos lo que se queda para él (autoconsumo, 4.1). No se puede pedir más de lo que le queda libre ni productos fuera del sector de la tienda.
- **Precio de mercado**: el 60 % del precio justo del día (el mayor entre la lonja y el valor base), confirmado por Marc el 11 dic. La propuesta inicial decía "el 60 % de la lonja", pero el género que la tienda no vende hunde la lonja, y entonces comprar de más abarataba las compras.
- **Entrega** cada mañana, después del cobro del banco. Cada productor tiene una fiabilidad fija entre el 85 % y el 99 %; si falla, ese día no entrega e **indemniza con el 50 %** de lo no entregado, descontado del siguiente recibo.
- **Pago** con un recibo domiciliado cada 7 días (y el último día). El dinero va a la bolsa del productor, menos el impuesto vecinal.
- **Impago**: recibo impagado, el productor deja de servir hasta que se pague. Recibo fallido, contrato rescindido, deuda apuntada y entrada en el registro de morosos (los bancos se enteran con el retraso por distancia). No firma otro contrato hasta cobrar. La deuda se paga desde el banco; se sale del registro 14 días después.
- **Rescindir**: el comprador, con 7 días de preaviso y sin coste. El productor, solo por impago.

**Los proveedores en el juego** (plan propuesto por Claude y aprobado por Marc el 13 dic; cifras provisionales):
- **Se firma en la gestoría** (botón "Proveedores"), o con el alcalde donde no hay gestor (2 días, comisión cara). Se ve cada aldeano que produce algo de tus sectores, lo que le sobra al día y el precio de hoy. Eliges producto, mostrador, cantidad diaria y semanas (de 1 a 52).
- **El contrato es para un mostrador concreto**: el género llega a sus almacenes.
- **Copia en papel**: un objeto "Contrato de suministro" con los términos. Solo es tu copia: perderlo no cambia nada. El preaviso se da en la gestoría.
- **Almacén lleno** (decidido por Marc): lo que no cabe no se entrega, ni se cobra, ni se indemniza. El mostrador lo avisa.
- **Proveedor que muere, se va o cambia de oficio** (decidido por Marc): el contrato termina sin coste; se cobra lo ya entregado y ese dinero va a la tesorería.
- **El carretero que se ve llegar**, con lo visual al final. De momento el género aparece en el almacén al amanecer y la pantalla del mostrador cuenta lo que hicieron los proveedores.
  - **Hecho el 15 dic**: si estás cerca al amanecer, la entrega llega en la mula de un carretero que la descarga en el almacén; si no, aparece como antes. Por ahora se ve como el comerciante ambulante (sin textura propia).

### 4.9 Libro de caja
- **Decidido por Marc el 13 dic**: la página del día cuenta los **clientes**, los aldeanos distintos que pasaron por la tienda, compraran o no. El mostrador lo enseña en el ticket de ayer ("23 clientes").
- Objeto: un libro de contabilidad con **una página por día** (al anochecer) y un **resumen semanal**.
- **Sin contable**: solo ingresos y gastos del día.
- **Con contable**: completo. Ventas por producto, gastos, género sobrante, dinero en caja y en banco, **lo que pidieron los clientes y no tenías**, **comentarios de clientes** ("se quejó del precio del pan") y el resumen semanal.
- Sin avisos en pantalla al anochecer: solo el libro.
- **Detalle** (aprobado por Marc el 11 dic; cifras provisionales):
  - **Un libro por empresa**, con un apartado por tienda. Los gastos del banco van en la página aunque no sean de una tienda.
  - **Libro de caja de verdad**: apunta el dinero el día que se mueve. El recibo semanal del proveedor sale el día que el banco lo cobra, así que ese día la página puede salir en negativo en una semana buena; para eso está el resumen. Ingresar en el banco no es un ingreso: va aparte como "movimiento".
  - **Sin contable**: ingresos (ventas), cada gasto con su concepto (alquiler, proveedor, cuota) y el resultado del día. Los **recargos por pagar tarde** salen en una línea aparte: el banco los apunta así en la libreta.
  - **Con contable**, además: ventas por producto con precio medio y lonja; género recibido y entregas fallidas; sobrante en el almacén; lo que se echó a perder con su valor a precio de coste; dinero en caja y en el banco; lo que pidieron y no se llevaron (agotado, caro, no se fían); los **3 comentarios más repetidos** del día, agrupados y con la profesión si todos comparten la misma; la reputación; y los avisos del banco y de los proveedores.
  - **Resumen cada 7 días**. Sin contable: ingresos, gastos y resultado. Con contable, además: ventas por producto, lo más y lo menos vendido, lo echado a perder, los pedidos sin atender, la reputación al empezar y al acabar la semana, y el resultado de la semana anterior.
  - Guarda las **últimas 28 páginas** y todos los resúmenes.
  - El contable es de momento un interruptor del libro; si se contrata a media semana, las páginas salen completas desde ese día.
  - Todo se guarda como claves de traducción con sus datos (es, ca, en).

### 4.10 Empleados
- **Fase 1, sencillos** (cumplen y ya): **dependiente** (atiende cuando no estás), **recaudador** (lleva la caja al banco cada pocos días; si el banco está lejos, lo pueden asaltar por el camino), **contable** (lleva el libro).
- **Detalle de la fase 1** (aprobado por Marc el 11 dic; cifras provisionales):
  - Solo se contrata a **aldeanos sin oficio** (sin trabajo o "tontos"); si no hay ninguno, no se puede contratar. Cada aldeano tiene un solo empleo.
  - **Dependiente**: jornada completa, uno por tienda. Su sueldo sustituye lo que ganaba y no puede ser menor (0,6 al día). **Recaudador** (0,2 por viaje) y **contable** (0,3 al día): media jornada, uno por empresa; el sueldo se suma a lo que ya ganaban. Todos pagan el 10 % al ayuntamiento como cualquier ingreso.
  - Los sueldos se cobran **cada semana como recibo del banco** y van a la bolsa del empleado. Despedir se puede cualquier día: se paga lo trabajado. Si un recibo de sueldo falla del todo, el empleado se va.
  - **Sin dependiente, la tienda solo vende mientras estás**: la capa de Minecraft mide qué parte del día has estado junto al mostrador (0 a 1) y cada cliente encuentra la tienda abierta con esa probabilidad. Si la encuentra cerrada, no cambia su opinión (como en vacaciones) y el libro lo apunta como "estaba cerrado".
  - **Recaudador**: va al banco cada 1 a 7 días (lo eliges; por defecto, 3) a primera hora, antes de que el banco cobre los recibos. Si la caja está vacía, no va ni cobra. Asalto por viaje: 0 hasta 100 bloques, +2 % por cada 100 bloques más, como mucho un 15 %. La bolsa asaltada se pierde; el libro lo apunta. Sin recaudador, la caja se queda en la tienda hasta que la lleves tú, y el banco cobra los recibos de la cuenta, no de la caja.
  - **Contable**: hace que el libro salga completo.
  - En el libro, los sueldos salen como gastos ("Sueldo: dependiente").
- **Los empleados en el juego** (aprobado por Marc el 13 dic):
  - Se contrata en la gestoría (o en el alcalde que hace de gestoría), en un marcapáginas **"Personal"**: tus empleados a la izquierda (despedir, días del recaudador) y a la derecha el puesto, el aldeano y, para el dependiente, el mostrador. Es el trámite de contratar, con su comisión.
  - El contratado **no coge oficio** mientras trabaje para ti, y lleva encima un nombre visible ("Dependiente · Panadería Sol").
  - ~~Versión sencilla: el dependiente no va andando al mostrador~~. **Cambiado tras la prueba de Marc (17 dic)**: el dependiente se pone detrás de su mostrador en horario de tienda (de 1000 a 11000, como los tenderos del mercado) y, si se pierde un minuto, aparece allí. Fuera de ese horario hace vida normal. Con dependiente, la tienda sigue abierta todo el día.
  - **Sueldos fijos** en la fase 1 (los de la tabla, provisionales): pagar más no cambia nada hasta que haya carácter.
  - El riesgo de asalto del recaudador se mide del mostrador a la **mesa del banquero**. Sin mesa del banquero en la aldea, el recaudador no va ni cobra.
  - El **libro de caja** llega al juego en el mismo paso, como objeto.
  - *Propuesta de Claude (13 dic), pendiente de Marc*: **el mostrador da el libro** al dueño al abrirlo, si no lo lleva encima. El libro de verdad se guarda en el servidor; el objeto solo lo abre, como la libreta.
  - *Propuesta de Claude (13 dic), pendiente de Marc*: **el día que el contable se va** (sin cobrar, despedido o porque ya no está), esa noche la página aún sale completa, para que el libro cuente por qué; desde el día siguiente sale corta. Es lo simétrico a contratar a media semana. Sin esto, el libro nunca decía que el contable se había ido sin cobrar.
- **Fase 2, con carácter**: honrado, vago, ladrón (roba de la caja si le pagas poco; el contable puede maquillar cuentas).

### 4.11 En el mundo
- Banco, gestoría y ayuntamiento: **edificio pequeño generado** en las aldeas con su aldeano y su bloque de trabajo dentro, **y** el bloque de trabajo suelto para montarlo uno mismo (funciona en mundos ya empezados y en aldeas de otros mods).
- **Decidido por Marc el 13 dic**: **un solo edificio** con las tres mesas (gestoría, ayuntamiento y banco), **una sola versión** para todos los tipos de aldea y en **todas las aldeas**. *Marc lo cambia el 16 dic: ayuntamiento aparte y edificios por bioma (apartado 6), sin programar.*
  - Hecho así (13 dic): casa de 9×9 con cimientos de piedra, paredes de roble, tejado de abeto a dos aguas, las tres mesas al fondo con estanterías entre ellas y alfombra roja hasta la del ayuntamiento. Dentro hay un gestor, un alcalde y un banquero, ya con su oficio, que cogen su mesa.
  - Aparece **una vez en cada aldea**, cerca de la plaza: es lo primero que se intenta en cada parcela de casa hasta que se pone, y nunca dos veces.
  - **Las aldeas zombi (abandonadas) no lo tienen**: allí no trabaja nadie (propuesta de Claude, confirmada por Marc el 13 dic).
  - Solo sale en las aldeas que se generan a partir de ahora: en zonas ya exploradas hay que poner las mesas a mano.
  - Los tres aldeanos salen con la ropa de las llanuras en cualquier aldea (una sola versión).

## 5. Ideas aprobadas para más adelante

- **Encargos con plazo** de aldeanos y del ayuntamiento (fase 2).
- **Quiebra**: embargo del local, no del inventario; el banco recuerda (fase 2).
- **Rival NPC**: abre tienda si hay demanda sin cubrir (fase 3).
- **Marca con estandartes** (fase 3).
- **Tipos de negocio** con mecánica propia: panadería, herrería, taberna, mayorista (fase 4).
- **Vida de la aldea**: día de mercado semanal, rutinas con sentido (el granjero lleva el trigo al molino), la aldea mejora o se deteriora a la vista, migraciones de aldeas pobres a prósperas, oficios que nacen de la economía, clientes habituales.
- Calendario, estaciones, festivales y crisis que **avisan antes y se pueden superar**.
- **Aldea viva, ideas de Marc (12 dic)**, sin detallar todavía:
  - **Periódico** con las noticias que pasan en la aldea.
  - **Correo entre aldeanos y paquetería**, con tecnología antigua (o con Create, por ver).
  - **Fiestas en la plaza**: en época de fiestas se monta un escenario de época, tocan músicos y los aldeanos bailan y beben.

- **Pedidos por Marc el 13 dic para más adelante** (sin detallar):
  - **Un libro guía**: un objeto con la explicación completa de cada trámite y de cada concepto (licencia, recibo, recargo, hipoteca, preaviso...).
    - **Hecho el 14 dic** con el plan propuesto por Claude y aprobado por Marc: la **Guía del emprendedor**, que el gestor da **gratis** al darse de alta y otra vez si se pierde. Índice, capítulos en el orden en que se juega y glosario. Las cifras se leen de los ajustes del mod, no se escriben a mano.

- **La lupa del analista** (decidido por Marc el 15 dic, sobre una propuesta de Claude). Un objeto que enseña lo que normalmente no se ve:
  1. **Sobre cada aldeano**: oficio, bolsa, lo que le falta en casa y lo que piensa de tu tienda (habitual, desconfía, boicot).
  2. **Sobre el mostrador**: ventas y clientes de hoy, presencia, alcance de la zona y reputación.
  3. **Sobre el almacén**: caducidad por montón y lo que viene en el carro. Además, **con la lupa en la otra mano y clic derecho** apuntando al almacén, una **línea verde** lo une a su mostrador (o caja); apuntando al mostrador, a sus almacenes.
  4. **Sobre un productor**: lo que produce al día, lo que le queda libre y si tiene contrato contigo. Su **fiabilidad no**: es "premium" y solo la enseña la lupa exclusiva.
  5. **El carretero**: cuándo llega la próxima entrega, qué trae y de quién.
  6. **Resumen de la aldea** (tesorería, bolsa media, lonja, qué sobra y qué falta) **solo al pulsar una tecla**, porque ocupa la pantalla.
  7. **Modo seguir**: se marca un aldeano y durante un día se apunta todo lo que hace con dinero.
  - **Dos lupas** (Marc, 15 dic): la **normal**, con todo lo de arriba, y la **exclusiva**, que además enseña la **fiabilidad** de los productores y sirve para **cazar a aldeanos morosos, proveedores engañosos y ladrones**.
  - Las dos se compran en el **quiosco**, una estructura nueva **de algunas aldeas** (no de todas), a un **aldeano viejo que tiene de todo**, con gafas y barba gris o blanca. La normal la vende siempre, por **5 esmeraldas**; la exclusiva solo el **día de mercado**, por **40 a 50 esmeraldas más la lupa normal** (Marc, 15 dic; cifra exacta a equilibrar).
  - **Cazar con la lupa exclusiva** (Marc, 15 dic). Hay que inventar a los tramposos, que hoy no existen en el juego:
    - **Ladrones**: roban del almacén o de la caja, **y se tiene que ver**. Cazado, se recupera lo robado.
    - **Proveedores engañosos**: se quedan ellos parte de los productos del contrato. Cazado, se rompe el contrato sin indemnización.
    - **Aldeanos morosos**: cazado, no se le fía.
    - *Por detallar*: cómo se ve un robo, cómo se "caza" (clic con la lupa, pillar en el acto...) y qué pasa en la aldea.
  - *Ojo*: el **día de mercado** semanal está en las ideas de la fase 3 y aún no existe; la lupa exclusiva lo necesita.
  - *Propuestas de Claude del 16 dic, ya programadas y sin confirmar por Marc*: 1 de cada 3 aldeas nuevas intenta tener quiosco; se compra con la ventana de intercambio de Minecraft, siempre a 5 esmeraldas y sin agotarse; lo que se paga al viejo sale de la economía de la aldea; la mesa del quiosco no tiene receta, y las aldeas ya generadas no ganan quiosco.
  - *Más propuestas de Claude del 16 dic sobre lo que se ve, programadas y sin confirmar*: la lupa funciona en cualquiera de las dos manos; la ficha entera sale solo sobre lo que miras (hasta 20 bloques) y los aldeanos a menos de 12 que tienen opinión marcada de tu tienda llevan una carita; la opinión es la de tu tienda más cercana; de las tiendas de otros jugadores solo se ve la reputación; la línea verde dura 10 segundos y, con la lupa en la otra mano, el clic derecho ya no abre el almacén, el mostrador ni la caja.
  - *Propuestas de Claude del 16 dic sobre el resumen y el modo seguir, programadas y sin confirmar*:
    - El resumen se abre con **Tab** (se puede cambiar en Controles) solo con la lupa en la mano, en la aldea de la campana más cercana (64 bloques).
    - **Falta**: lo que no hay en las casas ni a la venta (la comida se cuenta en raciones, sea cual sea). **Sobra**: lo que hay a la venta y nadie necesita, y lo que los productores podrían hacer de más al día. La flecha de la lonja compara con el día anterior.
    - Se sigue a un aldeano **agachándose y usando la lupa sobre él**, o con un clic en su casa en el plano. Solo a uno a la vez: al marcar a otro se pierde el diario anterior.
    - El diario va **desde que lo marcas hasta que se cierra el día (al amanecer)**, no 24 horas justas. Las compras en un mostrador contigo delante llevan su hora; lo que el mod calcula al cerrar el día (oficio, jornales, entregas, compras sin ti, caprichos) sale como "Noche".
    - Se apunta también cuándo se va de **tus** tiendas sin comprar y por qué. De las tiendas de otros jugadores solo se ven las compras.
    - La maqueta enseñaba ventas en la lonja e ingresos en el banco: los aldeanos no hacen eso en el juego, así que no salen.
- **Las productoras** (decidido por Marc el 15 dic, con propuestas de Claude aceptadas): edificios de la aldea con aldeanos trabajadores que producen mucho, por ejemplo grandes granjas interiores. Se les puede contratar como proveedor; en la gestoría es caro, pero con más cantidad, mejores contratos y más estabilidad.
  1. **Contrato por volumen con descuento**: cuanto más compras, más barata la unidad, con una compra mínima semanal que se paga aunque no se llegue.
  2. **Muy fiables, pero con averías visibles** (plaga, incendio en el horno) que avisan días antes.
  3. **Necesitan cosas de la aldea**: trabajadores (aldeanos sin oficio que pasan a trabajar allí), materia prima (trigo para el horno) y una parcela.
  4. **Compiten con los productores sueltos**: si contratas con la productora, el productor de siempre vende menos y su bolsa baja.
  5. **Todos los tipos**: granja interior (trigo, zanahorias, patatas), horno industrial (pan), cantera (piedra) y herrería grande (herramientas), cada uno con su bloque de trabajo y su edificio.
  6. **El jugador puede llegar a tenerlas**: comprar una o construirla en su parcela, y pasar de comprador a proveedor de otras tiendas (enlaza con el mayorista de la fase 4).
  7. **Su carretero**: un carro más grande con dos mulas.
  - **Ya están en las aldeas, en las más grandes.** Dos caminos (Marc, 15 dic): las **aldeas nuevas** pueden traerlas al generarse, y en **cualquier aldea** el ayuntamiento **funda una cuando crece**, buscando un sitio libre. "Grande" se decide por **número de aldeanos** (cifra por equilibrar).
  - **En la gestoría**, los proveedores se ven como una **lista de contactos**: los productores sueltos con su cara y las productoras con su logo y el nombre de la empresa.
  - **Decidido por Marc el 15 dic** (al empezar a programarlas):
    - **Edificios de 13 × 11** con su zona de carga, donde espera el carro (los de Daemon, `docs/edificios/`).
    - **La granja interior vende trigo, zanahorias y patatas.** El trigo es la materia prima del horno industrial. Las zanahorias y las patatas pasan a ser **comida**: un aldeano come pan, zanahorias o patatas, y compiten entre sí.
    - **La cantera es también mina: piedra, carbón y hierro.** La piedra la compra el **ayuntamiento para sus obras**; el carbón y el hierro, los herreros (hoy nadie los produce).
    - **Orden**: 1) núcleo y simulador; 2) bloques de trabajo, oficios y edificios en las aldeas grandes; 3) contactos de la gestoría y contrato; 4) fundarlas cuando la aldea crece y el carro de dos mulas. Que el jugador tenga una, en la fase 4.
  - **Propuestas de Claude para el núcleo (15 dic), todas las cifras provisionales.** Programadas el 16 dic con el visto bueno de Marc para empezar con ellas (`ProducerTuning` y `DefaultCatalog`):
    - **Una de cada tipo por aldea**, con **2 a 4 trabajadores**, cada uno con su oficio nuevo (peón de granja, panadero, cantero y herrero de taller). Producen por trabajador y día: granja 16 trigo, 6 zanahorias y 6 patatas; horno 10 panes; cantera 32 piedra, 4 carbón y 1 hierro; herrería 0,5 azadas y 0,5 tijeras.
    - **El horno gasta 3 trigos por pan** (la receta de Minecraft) y se los compra a la granja de la aldea. Sin granja o sin trigo, hace menos pan: el 30 % de lo suyo con trigo de fuera, que paga a precio entero.
    - **Comida**: un pan vale una comida; una zanahoria o una patata, **media**. El aldeano compra lo que le salga más barato por comida; a igual precio, según el antojo del día. Zanahoria y patata: valor base 0,25 y caducan a los 8 días. Trigo 0,10 y piedra (adoquín) 0,05, de Materiales.
    - **Tramos de precio por lo que compras a la semana**, contado en "lotes" (8 de pan, zanahorias o patatas; 16 de trigo; 64 de piedra; 4 de carbón; 1 de hierro o de herramienta): desde 4 lotes, −5 %; desde 10, −10 %; desde 16, −15 %. Cuenta lo comprado de verdad esa semana, no lo que pone el contrato. *Cambiado el 16 dic*: con lotes de 16 y tramos de 12 y 28, el mínimo de hierro era más de lo que da la cantera y los descuentos altos del pan no se alcanzaban nunca. Sin descuento, el precio es el mismo que el del productor suelto.
    - **Mínimo semanal**: 2 lotes. Si una semana se entrega menos por culpa tuya (almacén lleno o recibo sin pagar), se cobra el mínimo igual. Si es culpa de la productora, no.
    - **Contratarla cuesta más**: la comisión de la gestoría es el triple que la de un productor suelto.
    - **Fiabilidad del 99 %**, pero con **averías** (plaga, horno roto, derrumbe, fragua apagada): de vez en cuando se anuncia una **3 días antes**, con un aviso en el libro de caja, y durante **3 días** no entrega (con la indemnización del contrato).
    - **El dinero**: lo que cobra la productora se reparte entre sus trabajadores, con el impuesto de la aldea, como el de un productor suelto.
    - **Obras con piedra**: la tesorería que pasa de la reserva compra primero piedra a la cantera, a precio de mercado, hasta lo que la cantera tenga libre. El resto se gasta como hasta ahora.
    - **Aldea grande**: 20 aldeanos o más. Para fundar una productora hacen falta al menos 2 aldeanos sin oficio.
    - **Al generarse la aldea, el umbral es 12 adultos** (y 16 para una segunda), sin contar a los trabajadores de la productora. *Cambiado el 16 dic tras medirlo*: las aldeas de Minecraft tienen unos 12 adultos y casi ninguna llega a 20. Así trae productora cerca de 1 de cada 4 aldeas nuevas (46 de 199, medido con terreno real). Las de sabana, que son pequeñas, casi nunca (1 de 30).
  - **El foso de la cantera va hundido** en el suelo (decidido por Marc el 16 dic).
  - **Contactos y contrato, hecho el 16 dic** sobre la maqueta de Daemon (`docs/gui/Contactos_GUI.png`). *Propuestas de Claude, pendientes de que Marc las vea en el juego*:
    - Con una productora se firma **por semanas** (en pasos de un lote); con un aldeano, por días, como antes.
    - La ficha enseña el precio **de cada lote** y no por unidad, porque una piedra vale 0,03 y el descuento no se vería.
    - Una **avería** anunciada se ve en la ficha de la productora, también antes de firmar.
    - Los **contratos firmados** están en la última pestaña de la libreta, y ahí se da el preaviso.
  - **Fundarlas cuando la aldea crece y el carro de dos mulas, hecho el 16 dic.** *Propuestas de Claude, pendientes de Marc*:
    - **Una cada 14 días como mucho**, contando desde que abrió la última. El tipo sale al azar entre los que faltan, pero el horno espera a que haya granja (sin trigo hace el 30 %).
    - **No le cuesta nada** a la tesorería. Hoy el ayuntamiento gasta cada noche todo lo que pasa de la reserva, así que no puede ahorrar para una obra.
    - **Sitio libre**: a menos de 48 bloques de la campana, lo más cerca posible, con la fachada hacia ella y terreno casi llano (allana hasta 1 bloque de más y 2 de menos). Tala árboles silvestres. **Nunca** encima de algo construido, de un sótano, de una parcela de empresa, de terreno marcado con mojones ni de casas y calles de la aldea. Si no hay sitio, lo vuelve a buscar cada día.
    - El edificio aparece entero al amanecer, y se avisa por el chat a quien esté cerca o tenga empresa allí.
    - **El carro** lo trae todo si esa mañana entrega alguna productora. Sale de la puerta de su edificio si está a menos de 40 bloques de la tienda, y vuelve vacío.

## 6. Nuevo rumbo: aldeas que son comunidades (ideas de Marc, 16 dic)

> Apuntadas tal como las ha pedido Marc, **sin detallar todavía**: antes de programar cada una hay que concretarla con él. Lo marcado como *nota de Claude* no está decidido.

**Nombre nuevo: Ecosystem**, con el lema **"Villages that feel like communities"**. El cambio en el código está pendiente (ver las preguntas abiertas).

**La idea que manda sobre las demás: descentralizar al jugador.** La aldea está viva y funciona sin él. No llega y ya es el jefe, ni puede explotar a los aldeanos sin repercusiones.

### Decidido por Marc el 16 dic
- **El jugador es un vecino más, igual que el resto.** La empresa es una forma de prosperar, no la única.
- **Puede llegar a alcalde** ganando las elecciones, si es honrado.
- **Una aldea entera puede morir**, pero despacio, con avisos y con tiempo para salvarla.
- **Siete piezas nuevas** (propuestas de Claude, aceptadas por Marc; sin detallar):
  1. **Reputación como vecino**, aparte de la de la tienda: forastero, conocido, vecino y vecino de honor. Comprar terreno o votar se gana.
  2. **Empezar desde abajo**: trabajar para una tienda de la aldea antes de abrir la tuya.
  3. **Rumores**: lo que haces lo cuenta quien lo vio, y llega a otras aldeas con los viajeros.
  4. **Familias y nacimientos**, para que llegue gente nueva si otra muere o se va.
  5. **Nombres propios** para aldeas y aldeanos.
  6. **Memoria de la aldea**: cementerio y crónica en el ayuntamiento (fundación, crisis, alcaldes).
  7. **Ayuda mutua**: en una crisis, los vecinos comparten comida o hacen una colecta.

- **Cómo es la aldea cuando llegas** (propuestas de Claude, aceptadas por Marc):
  - **Todos los aldeanos tienen nombre**, no solo los tenderos.
  - **Las tiendas por defecto son de aldeanos**, que ganan, pierden y pueden arruinarse. Si una cierra, el hueco lo ocupa el jugador u otro vecino.
  - **Cuántas hay depende del tamaño de la aldea**: una pequeña, solo una de comida; las grandes, dos o tres de cosas distintas. Siempre falta algo.
  - **Empiezas como forastero** y puedes trabajar para un tendero con encargos cortos. Es recomendable, no obligatorio: **quien quiera puede abrir su tienda desde el principio**, con clientes que aún no se fían.
  - **Lejos del jugador la aldea sigue viviendo, pero nadie muere**: las crisis se quedan en hambre y emigración.

- **La gente** (propuestas de Claude, aceptadas por Marc):
  - **Los intercambios de Minecraft usan dinero y género de verdad**: el granjero compra trigo si le hace falta y si tiene con qué pagar. Hoy el mod no los toca, y sacan esmeraldas de la nada.
  - **Nombre y apellido**, con estilo según el bioma. El apellido pasa a los hijos. Se ve al mirar al aldeano de cerca, no flota siempre.
  - **Familias**: parejas que viven juntas y tienen hijos si hay cama libre y comida de sobra. Los hijos heredan la casa, los ahorros y la tienda. Sin herederos, el ayuntamiento la subasta y el jugador puede pujar.
  - **Reputación como vecino**: cada aldeano tiene su opinión del jugador y la fama es la media. Sube al cumplir encargos, pagar bien a los empleados, ayudar en una crisis o ir a las fiestas. Baja si te ven cometer un delito, abusas de los precios o despides sin motivo.
  - **Lo que abre cada nivel**: forastero, alquilar un puesto; vecino, comprar terreno y votar; vecino de honor, presentarse a alcalde. *Cambia 4.7 y la fase 1, donde se compra terreno sin condiciones. Concretado el 17 dic: ver "El jugador como vecino (paso 3...)".*
  - **Lejos del jugador una aldea no se vacía del todo**: emigran, pero siempre resiste un puñado de vecinos. El final se decide con el jugador allí.

- **Gobierno y ley** (propuestas de Claude, aceptadas por Marc; cifras provisionales):
  - **Elecciones cada 28 días de juego**. Los 3 días antes hay carteles; el día de votar la gente va al ayuntamiento. Se presentan 2 o 3 vecinos y cada uno vota según su bolsa, su hambre y lo que opina del candidato.
  - **Leyes**: dos a la vez como mucho, de una lista corta: impuestos altos o bajos, precio máximo del pan, toque de queda, ayuda a los pobres (la paga la tesorería), más o menos festivos, licencias más caras para forasteros. Cada candidato anuncia las suyas en el cartel.
  - **El jugador alcalde** tiene las mismas leyes y límites. La tesorería no es su bolsillo: todo gasto queda en la crónica. Si la gente pasa hambre o le pillan en un delito, pueden echarle antes de tiempo.
  - **Delitos**: robar, romper una casa, entrar de noche o sin permiso y pegar a alguien. Solo cuentan si los ve un vecino o un golem. La primera vez, multa y devolver lo robado. Si se repite o es grave, el golem lleva al calabozo, y se elige: pagar la fianza, cumplir un rato corto o intentar escapar (y quedar en busca). A los aldeanos ladrones les pasa lo mismo.
  - **Llaves**: de noche las casas se cierran con llave; de día se puede entrar si el dueño tiene confianza. La llave se puede robar, o la dan los amigos. La del creepy man es la única casa cerrada siempre.

- **Cultura, fiestas y personajes** (propuestas de Claude, aceptadas por Marc; cifras provisionales):
  - **Una cultura por bioma**, con cuatro rasgos: qué comen, qué celebran, qué valoran y qué no perdonan. Ejemplos: el desierto valora la hospitalidad y no perdona negar comida o agua; la nieve lo comparte todo en invierno y no perdona el despilfarro; las llanuras valoran el campo y no perdonan pisar los cultivos. Además, **cada aldea tiene una tradición propia** al azar.
  - **Fiestas**: cada noche, fogata en la plaza, donde se oyen los rumores del día; cada semana, día de mercado con vendedores de fuera; una vez por estación, la fiesta grande de su cultura.
  - **La guerra de caballos es una justa**: dos jinetes con lanza, gradas y apuestas entre vecinos. El jugador puede participar.
  - **Gibberish man**: dice disparates, pero uno de cada pocos es una pista cierta (un robo, una crisis que viene, un tesoro). Sus misiones suenan absurdas y acaban teniendo sentido.
  - **Creepy man**: huele mal y todos sospechan lo peor. La respuesta cambia en cada partida: guarda lo robado en la aldea, cuida en secreto a un familiar zombi al que se puede curar, o es un quesero muy solitario. El jugador decide si le denuncia, le ayuda o le deja en paz.
  - **Excursionistas**: acampan en la montaña, comparten fuego y traen noticias de otras aldeas. Alguno busca dónde vivir y puede mudarse a la aldea que le recomiendes.
  - **Sin comer**: el día 2 trabajan peor, el 4 enferman, el 6 emigran si pueden y el 10 mueren, solo con el jugador por allí.

### La aldea funciona sola
- **Tiendas por defecto**: la economía ya existe cuando llegas, y tú puedes formar parte de ella. *Marc: esto es importante.*
  - *Nota de Claude*: cambia la regla de 4.1 y 4.2b (sin tu tienda, pasan hambre). Boicotearte pasa a ser irse a la competencia. Absorbe al "rival NPC" de la fase 3.
- **Necesidades básicas**: los aldeanos tienen que dormir y comer, o mueren.
  - *Nota de Claude*: necesita antes las tiendas por defecto. Con las reglas de hoy, una aldea sin jugador no tiene dónde comprar comida y se moriría entera.
- **Fincas**: grandes productoras sueltas por el mapa, fuera de las aldeas, por ejemplo grandes campos de trigo. También las llama "megaproductoras".
- **Migraciones**: si hay una crisis muy fuerte, los aldeanos se van a otra aldea. Se les ve llegar en fila con mulas o con animales del bioma (camellos en el desierto).

### Gobierno y ley
- **El ayuntamiento tiene su propio edificio**. Cambia lo decidido el 13 dic (un solo edificio con las tres mesas, 4.11).
- **Calendario de eventos** en el ayuntamiento: día de mercado, día de festival y día festivo. En los festivos se trabaja menos y alguna productora puede no servir ese día; las fincas sí.
- **Elecciones**: los días antes hay carteles en las casas, y la gente va a votar al ayuntamiento al nuevo alcalde.
- **Leyes**: cada alcalde puede imponer las suyas.
- **Delitos y calabozo**: los golems son la policía. Hay delitos nuevos, como romper una casa o entrar en ella. Los aldeanos tienen la llave de su casa.

### Cultura
- **Cada aldea tiene sus tradiciones y su cultura**, como tribus.
- **Edificios por bioma**: la gestoría de las llanuras no tiene la arquitectura de la del desierto. Cambia lo decidido el 13 dic (una sola versión, 4.11).
- **Eventos**: guerra de caballos, con la gente en las gradas, y fogata por las noches.

### Personajes y encuentros
- **Gibberish man**: dice tonterías, pero de vez en cuando te manda misiones.
- **Creepy man**: su casa está bloqueada; si consigues entrar, huele mal.
- **Excursionistas**: en la montaña te encuentras a aldeanos de ruta, haciendo camping.

### El mercado (idea de Marc, 16 dic)
Las tiendas de los vecinos son **paraditas pequeñas, todas juntas, como en un mercado medieval**, con toldos de rayas rojas y blancas y **una pared detrás de los vendedores**. Maqueta de Claude: `docs/gui/Mercado_maqueta.png`.
- **El puesto que alquila el jugador es una parada más del mercado**, al lado de los vecinos (decidido por Marc el 16 dic). Cambia lo de "el puesto se monta donde pones el mostrador" (4.7). Para elegir sitio, se compra terreno.
- **Ya en el juego** (programado el 16 dic; el detalle y las cifras son propuestas de Claude, sin confirmar):
  - Dos filas enfrentadas con un pasillo. **Crece con la aldea**: 4 paradas, 6 desde 16 vecinos y 8 desde 26, si el terreno de al lado está libre.
  - La parada libre es solo la estructura de madera, con un cartel de "Puesto libre" y el alquiler. Al alquilarla se ponen el toldo y el farol, y al dejarla se quitan. Lo que haya puesto el jugador se queda.
  - Se alquila al alcalde **sin necesitar antes un mostrador**. Cada parada tiene un hueco de 3 × 3 para el mostrador y el almacén. Cuesta lo mismo que antes y cuenta siempre como centro (pasan todos los clientes).
  - Se monta solo, en el terreno libre más cercano a la campana, cuando el jugador empieza a tratar con la aldea. Vale para aldeas ya hechas. Para probarlo: `/busybusiness market`.
  - **Si no hay sitio**, la aldea sigue como antes: el puesto se monta alrededor del mostrador. Los puestos ya alquilados se quedan donde están.
  - Medido en 10 aldeas reales de los cinco biomas: cabe en 9, con la entrada a entre 12 y 37 bloques de la campana en 8 de ellas y a 56 en la otra.
- **Los vecinos ya en el juego** (paso 2, primera parte, programado el 16 dic; todo son propuestas de Claude, sin confirmar):
  - **Cada aldeano tiene nombre** y se ve al mirarlo de cerca, como el de una etiqueta. Respeta las etiquetas que ponga el jugador. Los empleados siguen con su "Dependiente · Empresa".
  - Las aldeas de Minecraft **despiertan solas** cuando el jugador se acerca a 64 bloques de la campana, aunque no tenga tratos con ellas.
  - **El tendero se pone en su parada** de 1000 a 11000 (de mañana a media tarde), detrás del mostrador y mirando al cliente. Si se pierde un minuto, aparece allí. Si le asusta algo (zombis, asalto), huye como cualquiera.
  - **El género se ve encima del mostrador**: uno por producto y más a medida que hay más; si se agota, se vacía. El mostrador son tres mesas del mercado (bloque propio, con el faldón de rayas hacia el pasillo; antes eran escaleras de abeto al revés) con un cartel con el nombre del tendero y lo que vende.
  - **El jugador compra con la pantalla de intercambio de Minecraft**, con esmeraldas que van a la caja del tendero. Los lotes se ajustan a esmeraldas enteras (por ejemplo, 3 panes por 2 esmeraldas), sin redondear más de un 12 %. Sin mercado, el tendero vende donde esté.
  - El tendero se elige entre los vecinos con los que el jugador **no ha comerciado** nunca, para no quitarle a un aldeano con sus intercambios.
  - La primera compra de un producto llega al momento, sin esperar al carro, para que la tienda no abra vacía.
  - **Los vecinos del juego todavía no nacen, ni envejecen, ni mueren, ni se van**: eso es la segunda parte del paso 2. El hambre cuenta, pero sin pasar del escalón de irse.
- **Nacer, morir, irse y llegar en el juego** (paso 2, segunda parte; decidido por Marc el 16 dic):
  - **Se muere en la cama**: al amanecer no se levanta, desaparece con humo y suena la campana de la aldea. Sin cadáver. Cuando haya cementerio (paso 4), irá a una tumba.
  - **Se va y se llega andando**: el que se va camina hasta fuera de la aldea y desaparece al alejarse; el que llega aparece lejos y anda hasta la campana. Si la aldea no está cargada, pasa sin verse.
  - **En una aldea viva solo nacen bebés cuando lo decide el núcleo** (pareja, cama libre, comida). Dar pan a los aldeanos para que críen deja de funcionar allí; en las aldeas que aún no han despertado sigue como en Minecraft.
  - **De momento, gestor, banquero, alcalde, quiosquero y trabajadores de las productoras no envejecen, ni se van, ni mueren de hambre** (propuesta de Claude, aceptada por Marc el 16 dic): sin ellos se paran las oficinas. Cuando haya relevo en esos puestos, se quita.
- **Por hacer** (propuestas de Claude, sin confirmar):
  - Si una tienda de vecino quiebra, su parada pierde el toldo.
  - El día de mercado, los vendedores de fuera ocupan las paradas libres.
  - Que las aldeas nuevas se generen ya con el mercado.
  - Estilo distinto por bioma, con los edificios del paso 8.

### Tipos de aldeano (ideas de Marc, 16 dic, sin detallar)
**Idea central: cada tipo de aldeano tiene una función propia que lo distingue de los demás**, como los mobs de Minecraft: hasta el murciélago sirve para saber que hay una cueva cerca. Si un tipo no tiene propósito, no entra.
- **Vagabundo** ("homeless man"): no tiene casa. Vive en una aldea, en una **cama de paja** (objeto nuevo), o en un bosque. Se le puede ayudar, llevar a una aldea y convertir en aldeano trabajador. Hay varios tipos, por ejemplo uno agresivo que no se deja ayudar. Función extra por decidir: si le sigues te lleva a algún sitio, o te da objetos que encuentra.
- **Nómada**: un explorador. Imposible convencerle de que se quede en una aldea, pero puedes hacerte su amigo y acompañarle. Lo ideal es que tenga rutas (muy avanzado). Primer prototipo: se mueve por el mapa con una **cama portátil** y una **mochila**.
- Ya decididos antes: gibberish man, creepy man y excursionistas (más arriba).
- *Propuestas de Claude, sin confirmar*:
  - Una función por tipo: el **vagabundo** da manos y objetos (un trabajador nuevo, lo que encuentra); el **nómada** da lugares (te guía a aldeas, fincas y estructuras); el **gibberish man**, pistas; el **creepy man**, un secreto; los **excursionistas**, noticias de otras aldeas y vecinos nuevos.
  - Un vagabundo no aparece de la nada: es alguien que **se quedó sin cama o se arruinó** (un tendero que quebró). Así tiene nombre y pasado, y la aldea puede evitarlo.
  - El vagabundo agresivo enlaza con los delitos: de noche roba comida.
  - Ojo: nómada y excursionistas se parecen. Si no se distinguen jugando, mejor juntarlos.

### Matices propuestos por Claude (sin confirmar)
- La aldea funciona sola, pero **justita**: pocas tiendas, caras o con huecos que el jugador pueda cubrir.
- **Las fincas, después del comercio entre aldeas**, porque necesitan transporte.

### Paso 1, la aldea vive sola: propuestas de Claude (programadas el 16 dic, sin confirmar)
Cifras provisionales, en `LifeTuning`. Solo está en el núcleo: en el juego todavía no cambia nada, salvo lo marcado.
- **Qué tiendas hay**: con menos de 10 adultos, una de comida; desde 10, también un **almacén general** (materiales y herramientas); desde 26, una **segunda tienda de comida**, que compite con la primera. *Cambia lo hablado ("dos o tres de cosas distintas")*: una tienda solo de herramientas quebraba unas 15 veces al año, porque casi no se gastan.
- **El tendero** es un aldeano que deja su oficio (nunca un granjero). Compra primero a los productores de la aldea, al mismo precio que el jugador, y lo que falta llega de fuera: comida cada día (4 raciones más 0,2 por vecino) y lo demás en un carro cada 3 días. Cada uno cobra entre el precio justo y un 25 % más. Paga alquiler al ayuntamiento (5 a la semana, menos en aldeas de menos de 12 adultos).
- **Quiebra** con 7 días sin género ni dinero, o 2 semanas sin pagar el alquiler. A los 14 días puede abrir otro vecino con 6 esmeraldas ahorradas. Si nadie vende comida, a los 3 días, y **el ayuntamiento pone lo que le falte** (la colecta).
- **Herencia**: pareja, si no hijos. Sin herederos, la tienda cierra 3 días y la compra el vecino con más ahorros, desde 4 esmeraldas. La puja del jugador llega con el paso 2.
- **Hambre**: cada día sin comer suma uno y **cada día comiendo resta uno**, no se borra de golpe. Los escalones son los decididos (2, 4, 6 y 10). Se va **una familia por noche**, y siempre resisten 4 adultos. Un tendero enfermo abre a ratos.
- **Ayuda mutua**: cada noche, quien tiene comida de sobra da una ración a quien no ha comido, primero a su familia.
- **Si casi nadie cultiva**, al tercer día el vecino que menos gana se hace granjero. Los granjeros comen de lo suyo, salvo con la cosecha perdida.
- **Familias**: 6 de cada 10 empiezan emparejados. Un hijo nace si la pareja lleva 7 días comiendo y hay cama libre; come media ración y crece en 14 días. Sin cama se trabaja peor (80 %).
- **Vejez** (decidido por Marc: mueren de viejos, con vidas largas, más de 100 días). Cifras de Claude: de 240 a 360 días de adulto, unas 100 horas de juego, con canas los últimos 40, en los que ya no tienen hijos. **Solo envejecen los días que el jugador anda por allí**, para cumplir que lejos de él nadie muere.
- **Pareja de fuera**: quien no encuentra a nadie en la aldea que no sea de su familia trae pareja de otra aldea, si hay cama. Sin esto, las aldeas pequeñas se extinguían en unas generaciones.
- **Fidelidad a la tienda** (*afecta ya a las tiendas del jugador*): si dos tiendas tienen precios parecidos (hasta un 10 %), cada aldeano va a la que mejor opinión le merece, y no siempre a la más barata por un céntimo.
- **Sequía y caminos cortados**: el núcleo ya los admite, pero nada los provoca todavía.

**Lo medido** (365 días sin jugador, 20 aldeas de cada): de 7 a 28 adultos se mantienen y crecen hasta llenar las camas, con menos de un hambriento al día. Tras 40 días de sequía bajan hasta 4 vecinos y casi todas han vuelto a su tamaño al acabar el año. Con sequía, caminos cortados y el jugador allí sin hacer nada, la aldea muere. En 1500 días con el jugador cerca (unas 5 generaciones) no desaparece ninguna; la más pequeña llega a quedarse en 3 adultos y se repone.

### El jugador como vecino (paso 3, concretado con Marc el 17 dic)
**Decidido por Marc (17 dic):**
- **La fama es de cada aldea**: sale de la opinión que tienen de ti sus aldeanos. Puedes ser vecino de honor en una y forastero en la de al lado.
- **Para subir de nivel hace falta fama y la carta del alcalde**: con fama suficiente, el alcalde te da una **carta de vecindad** (un papel, como la licencia). Mientras no haya ayuntamiento propio (paso 4), la da el gestor. Igual para pasar de vecino a vecino de honor.
- **Encargos cortos de los tenderos**: **traerle género** ("tráeme 16 de trigo antes de mañana") y **llevar un pedido** suyo a un vecino con nombre **de la misma aldea**. Atender su parada, no. Los pedidos a otras aldeas, en el paso 7.
- **Rumores, solo dentro de la aldea**: quien te ve hacer algo lo cuenta y, en unos días, cambia la opinión de los demás. Entre aldeas, en el paso 7.
- **La fama y el nivel se ven con la lupa**, en el resumen de la aldea (Tab).
- **El terreno ya comprado se queda**: quien ya lo tiene lo conserva y cuenta como vecino en esa aldea. Hacer falta ser vecino para comprar solo vale para lo que se compre desde ahora.

**Propuestas de Claude (17 dic), sin confirmar; cifras provisionales hasta probarlas en el simulador:**
- **En el juego** (propuestas de Claude del 17 dic, programadas y sin confirmar): los encargos se piden **hablando agachado** con el tendero (la primera vez lo dice, la segunda se acepta) y se cobran en esmeraldas enteras (llevar un paquete, 1). El paquete es un objeto con el nombre del destinatario. La carta se pide hablando agachado con el gestor (o el alcalde donde no hay gestor). La fama sale en la lupa con palabras (te admiran, te aprecian, te van conociendo, casi nadie te conoce, no se fían de ti, no te quieren) y quién te tiene en mejor concepto. **La tienda del jugador mueve su fama**: cada noche, lo que cada cliente piensa de la tienda tira un 1 % de lo que piensa del jugador, y a la larga es lo mismo.
- **Medido en el simulador** (`:core:simulate`, tabla "EL JUGADOR COMO VECINO", 120 días, 20 semillas): con un encargo al día se es vecino a los 5 a 7 días; cada 3 días, a los 17; cada 7 días, a los 53. Solo comprando, nunca. **Vecino de honor no se llega solo con encargos** (fama de 29 a 34, salvo en aldeas de 7, a los 78 días): queda para lo que traigan los pasos siguientes (fiestas, ayudar en crisis) y la tienda justa del jugador. A decidir por Marc si le parece bien.
- **La fama es la media de la opinión de todos los adultos de la aldea**, contando 0 a quien no te conoce: el que acaba de llegar es forastero. Opinión de -100 a +100, como la de las tiendas, y se olvida un 1 % al día hacia 0 (las tiendas, un 3 %).
- **Niveles**: vecino desde fama 20; vecino de honor desde 50. Si la fama cae por debajo de la mitad (10 y 25), el alcalde retira la carta.
- **Encargos**: cada tendero ofrece como mucho uno al día, se le pide hablando con él (como la venta), con 1 o 2 días de plazo, y uno a la vez por jugador. Paga lo que vale el género a precio de lonja más un 25 %, o una propina fija por el pedido. Cumplir: +10 con el tendero (+5 con quien recibe el pedido). No cumplir: -10 con el tendero.
- **Qué más mueve la opinión en este paso**: comprar en las tiendas de los vecinos (+1 con el tendero); lo que ya hace tu tienda (trato justo o abuso); pagar bien o mal a tus empleados y despedir sin motivo (con ese empleado y su familia). Los delitos esperan al paso 5; las fiestas y las crisis, al 4.
- **Rumores**: lo ve quien está a menos de 16 bloques. Cada noche, cada aldeano que sabe algo se lo cuenta a 2 vecinos (familia primero), y al que lo oye le cambia la opinión **una cuarta parte** que al testigo. **De oídas, la opinión no pasa de 25 (ni de -25)**: más arriba hay que tratar con el jugador. Un rumor se apaga a los 7 días. Un encargo cumplido o fallado lo cuenta el tendero (y quien recibe el pedido), como un testigo.
- **Los encargos se deciden al preguntar al tendero**, con el azar fijo de esa tienda y ese día: así no cambian el resto de la vida de la aldea.

### El ayuntamiento propio (paso 4, concretado con Marc el 17 dic)
**Decidido por Marc (17 dic):**
- **Edificio aparte, en la plaza**: junto a la campana, con la mesa del alcalde, el calendario y la crónica. La casa de las oficinas se queda con gestoría y banco. En las aldeas ya hechas se levanta solo al cargarlas, como el mercado.
- **Calendario**: semanas de 7 días y **año de 4 estaciones de 28 días** (112 días, unas 37 horas de juego). Las estaciones tienen nombre y salen en el calendario; sus efectos (cosechas, fiesta grande) llegan con la cultura (paso 8). Las elecciones (cada 28 días, paso 6) caen una por estación.
- **Día de mercado, una vez por semana**:
  - **Descuentos y más oferta en general** (palabras de Marc).
  - **Vendedores de fuera** en las paradas libres, con género que la aldea no produce.
  - **Más clientes**: los vecinos gastan más ese día y viene gente de aldeas cercanas.
  - **La lupa exclusiva** se vende en el quiosco solo ese día (ya decidido el 15 dic). Los tramposos que caza siguen esperando al paso 5.
- **Fogata cada noche** en la plaza: al anochecer los vecinos se juntan un rato alrededor de una hoguera junto a la campana. **Ir sube la fama** (los que te ven te cogen algo de aprecio) y allí se oyen los rumores del día.

**Decidido por Marc (17 dic, segunda ronda; eran propuestas de Claude y Marc las aprueba tal cual):**
- **Cementerio**: una parcela pequeña junto a la aldea, generada con ella. Cada muerto del paso 2 tiene su lápida con nombre, fechas y oficio.
- **Crónica**: un libro que da el alcalde y que se pone al día al abrirlo (como el libro de caja). Apunta la fundación, las estaciones, nacimientos y muertes, crisis de hambre y lo que hace el jugador (hacerse vecino, abrir tienda).
- **Festivos**: uno por estación (cuatro al año), iguales en todas las aldeas por ahora. Ese día los vecinos no trabajan y las productoras no sirven. Festivos propios de cada aldea, con la cultura (paso 8).
- **La carta de vecindad la da el alcalde.** Donde aún no haya ayuntamiento propio, la sigue dando el gestor.
- **Día de mercado distinto en cada aldea**, sacado de la semilla (prepara que vendedores y clientes vayan de un mercado a otro, paso 7). **Descuento del 15 %** (cifra provisional).

**Hecho en el núcleo (17 dic, Daemon).** Las propuestas de Claude de este bloque las **aprobó Marc el 17 dic** tal cual:
- **Calendario** (`core/town/Calendar`): el día 0 del mundo es el primero de la primera primavera, así que todas las aldeas de un mundo van a la misma fecha. el festivo es el día 14 de cada estación.
- **Día de mercado**: cada aldea saca su día de la semana de un número propio (en el juego, la semilla del mundo y la posición de la campana). Ese día:
  - los tenderos bajan un 15 % lo que piden, pero **nunca por debajo de su margen mínimo** (sin ese tope, la tienda general de una aldea de 12 quebraba), y quieren 1,5 veces su género de siempre;
  - los vecinos llenan la despensa de **comida** 1,5 veces más (si también hacían acopio de herramientas y materiales, la tienda general se quedaba días sin vender);
  - viene **1 visitante por cada 4 adultos** con 3 esmeraldas cada uno. Compran de todo menos comida (el pan es para los de la aldea) y su dinero entra de fuera;
  - los **vendedores de fuera** (2 como mucho, y no más que paradas libres) traen solo lo que la aldea usa y **ni hace ni vende ya nadie del pueblo** (si competían con la tienda general, la hundían). Se van de noche con lo que ganaron.
- **Festivos**: paran los oficios y las productoras, y los contratos no entregan ese día sin indemnización. ese día se cobra igual y la comida sigue saliendo de campos y animales (sin eso, el simulador veía hambre y tiendas quebrando).
- **Fogata**: cada adulto que está piensa 1 punto mejor del jugador, una vez por noche y **hasta 30**. Con la mitad del pueblo cada noche y nada más, la carta de vecino llega hacia el día 59; la de honor nunca, hace falta hacer cosas. Allí se cuentan las líneas de la crónica de ese día y del anterior.
- **Cementerio**: una lápida por muerto (hambre o vejez) con nombre, día de nacimiento, día de muerte y oficio. Quien ya era adulto al llegar el jugador puede haber nacido "antes del año 1".
- **Crónica**: fundación (el primer día que la aldea vive con el mod), cada estación, nacimientos, mayorías de edad, parejas, llegadas, idas, muertes, tiendas (abre, quiebra, hereda, se vende, desaparece), **épocas de hambre** (cuando un tercio pasa hambre, y cuando baja de un décimo) y el jugador (carta de vecino, de honor, abre tienda). Guarda 400 líneas; la primera no se borra nunca. Mundos de antes: la crónica empieza el día que se cargan.
- **Arreglo de paso**: el coste de cada género de una tienda de vecino es ahora la media de lo que tiene en el almacén, no lo último que pagó (si no, el pan de fuera, más caro, impedía cualquier descuento).
- Cifras en `TownTuning`. En el simulador, tabla "El ayuntamiento propio" (las mismas aldeas sin y con mercado y festivos) y tabla "La fogata".

**En el juego (17 dic, Daemon; propuestas de Claude, sin probar por Marc):**
- El **calendario va por los días del mundo**: todas las aldeas de un mundo están en la misma fecha. El calendario es un cartel junto a la puerta del ayuntamiento.
- El **ayuntamiento** es una casa sencilla de 7 x 7 hecha con bloques (sin plantilla): mesa del alcalde, atril con la crónica, estanterías. El alcalde se muda a ella y su mesa de la casa de las oficinas se cambia por una estantería. La plantilla de la casa de las oficinas no cambia.
- La **crónica** la dan el atril y el alcalde (hablándole agachado); se reescribe al abrirla.
- La **fogata**: al anochecer, hasta 12 adultos se sientan alrededor un rato; cuenta estar a 8 bloques del fuego. Las noticias salen por el chat.
  - **Cambiado tras la prueba de Marc (18 dic)**: alrededor del fuego hay **cuatro bancos de troncos** (de la madera del bioma). El jugador se sienta con clic derecho y se levanta agachándose. Los **aldeanos también se sientan**, con la postura que tienen en las barcas (Marc, 18 dic): en las puntas de cada banco, y el hueco del medio queda para el jugador. Los que no caben se quedan de pie. Las noticias las oye quien esté junto al fuego en cualquier momento de la reunión, no solo en un instante concreto como antes, y una vez por noche.
  - **Conversación (Marc, 18 dic, tras la segunda prueba)**: los vecinos tienen que contarte cosas y no parecer robots mirando el fuego. Hablan de uno en uno, se contestan, miran a quien habla, al fuego, a ti, al cielo o al suelo. Si les rompes el tronco donde están sentados, se quedan **de pie y enfadados**. *Propuestas de Claude*: dos noticias seguidas como mucho y sin repetir ninguna esa noche, las frases sueltas, 15 segundos de enfado y **-2** de opinión.
- El **ayuntamiento**, **más grande tras la prueba de Marc (18 dic)**: 9 × 11 bloques. Delante, el despacho como antes (mesa del alcalde, atril con la crónica, estanterías, cofre de pruebas); detrás de un tabique con puerta, el **cuarto del alcalde** con su cama, un cofre y un farol. El alcalde duerme allí. Si en la aldea no cabe el grande, se levanta el pequeño de antes (7 × 7, sin cama). Los que ya estaban hechos no cambian.
- El **cementerio**, a 20 bloques o más de la campana, enseña las **16 últimas** lápidas.
- Los **vendedores de fuera** son vendedores ambulantes quietos en las paradas libres, de 7 de la mañana a 5 de la tarde del día de mercado. Se les compra como a un tendero vecino.
  - **Cambiado tras la prueba de Marc (18 dic)**: **llegan andando** desde 40 bloques (por el lado contrario al jugador, para no verlos aparecer) y, al llegar a su parada, **montan el puesto**: toldo, mostrador y un cartel con su nombre y lo que venden. Al cerrar lo recogen y se van andando; desaparecen donde nadie los ve. Si en minuto y medio no llegan (camino cortado), aparecen en su parada. Tendrán **ropa propia** (`entity/vendor.png`, encargada a Designer en `docs/PROMPT_DISENO_VENDEDOR_DE_FUERA.md`).
- La **lupa exclusiva** cuesta **45 esmeraldas más la lupa normal** y, por ahora, enseña qué parte de las entregas cumple cada productor.

### Delitos (paso 5, concretado con Marc el 17 dic)
**Decidido por Marc (17 dic; eran propuestas de Claude y Marc las aprueba, con sus añadidos):**
- **Testigos**: un vecino adulto despierto o un golem que te vea, a **16 bloques** de día y a **8** de noche o con poca luz. Quien te ve te tiene en peor concepto (**-10**) y el resto de la aldea un poco (**-3**) cuando se corre la voz.
- **Un aviso a la vista cuando te detectan**, como en GTA pero con el estilo del mod (añadido de Marc).
- **Qué cuenta como cada delito**:
  - **robar**: sacar algo de un cofre o barril de una casa de la aldea o del almacén de otra tienda;
  - **romper una casa**: romper bloques de un edificio generado con la aldea (lo tuyo y el campo libre no cuentan);
  - **entrar sin permiso**: cruzar la puerta de una casa ajena de noche;
  - **pegar**: hacer daño a un aldeano.
- **Multa**: 5 esmeraldas más el doble de lo robado. Se cobra de lo que llevas encima y, si no llega, de tu cuenta del banco. Sin con qué pagar, calabozo.
- **Calabozo**: una celda pequeña junto al ayuntamiento, con **barrotes reforzados** que cuesta romper (añadido de Marc). El golem viene a por ti y te lleva andando (cambiado por Marc el 18 dic, ver abajo; antes era de golpe). Fianza de **20 esmeraldas**, cumplir **3 minutos reales** o escapar rompiendo los barrotes y quedar **en busca** en esa aldea: los golems te atacan hasta que pagues la multa doble en el ayuntamiento. Grave es pegar a un niño o matar a alguien.
- **Con un delito grave te vacían el inventario** y tienes que recuperarlo, para que escapar cueste más (añadido de Marc). Habrá **un objeto para esconder cosas que nunca te pueden quitar** (añadido de Marc; cómo es, por concretar).
- **Llaves**: de noche las puertas de las casas no se abren sin llave (los aldeanos sí pasan); de día entras si el dueño te tiene en buen concepto; quien te aprecia mucho te da la llave de su casa.
- **Aldeanos ladrones**: roba quien pasa hambre y algunos por carácter. De noche, de la caja o del almacén de las tiendas (la del jugador y las de los vecinos), con capucha y saco para que se vea. Si los ve un golem o un vecino, multa o calabozo como al jugador. Con la lupa exclusiva llevan una marca encima; hablarle con ella en la mano devuelve lo robado.
- **Proveedores tramposos**: un productor con contrato se queda a escondidas una parte (un **20 %**) y cobra como si lo entregara todo. La lupa exclusiva lo marca; cazarlo rompe el contrato sin indemnización y devuelve lo cobrado de más.
- **Morosos**: fuera del paso 5. Esperan a que la tienda del jugador pueda fiar.
- **Orden**: primero el núcleo con el simulador (delitos, multas, ladrones y si los robos hunden alguna tienda), luego el juego.

**En el núcleo (17 dic, Daemon; propuestas de Claude marcadas, a equilibrar):**
- Paquete `core/crime`: `Crime` (los cuatro delitos y el grave), `CrimeTuning` (todas las cifras) y `Justice` (una por aldea, se guarda con ella).
- Sin testigos no pasa nada. La primera vez es multa; la segunda, o si es grave, calabozo. Escapar deja una deuda del doble de la multa; pagarla en el ayuntamiento quita el "en busca". Multas y fianzas van a la caja del pueblo.
- *Propuesta*: ladrones por carácter, un **5 %** de los aldeanos (fijo para cada uno). Hambre a partir de **2 días**. Cada noche roba un hambriento con un **25 %** de probabilidad y un ladrón por carácter con un **8 %**. Se llevan un **30 %** de la caja (como mucho **10 esmeraldas**) o hasta **6 unidades** (comida si tienen hambre). Nunca roban de su propia tienda.
- *Propuesta*: en el núcleo, a un **30 %** de los robos los ve alguien en el momento (en el juego lo decidirán los ojos de verdad): devuelven lo robado y pagan multa o pasan **1 día** en el calabozo sin trabajar. Pillarlo con la lupa devuelve lo robado sin multa (que lo descubran delante del pueblo ya basta).
- *Propuesta*: un **15 %** de los aldeanos que suministran hacen trampa (las productoras de empresa nunca). Pillados, no vuelven a hacerla.
- Simulador (365 días, 20 semillas): los robos casi no hunden tiendas (aldea grande, de 4,7 a 5,4 quiebras al año; el resto igual). Una aldea normal sufre unos 26 robos al año (unas 186 esmeraldas de valor) y pilla en el momento a casi un tercio.

**En el juego (17 dic, Daemon; propuestas de Claude, sin probar por Marc):**
- Robar es sacar algo de un cofre o barril de una casa y cerrarlo con algo de menos. Romper una casa cuenta solo con bloques de construcción (ni tierra, ni caminos, ni cultivos, ni plantas). Matar es grave. En creativo no cuenta nada.
- La multa se cobra primero de las esmeraldas que llevas y luego de la cuenta de tu empresa en esa aldea.
- El calabozo es un edificio aparte de 5 x 5 junto al ayuntamiento propio. La fianza se paga en un cartel dentro de la celda. Al alcalde se le paga la deuda de quien está en busca con un clic. Si la aldea no tiene calabozo, quedas en busca directamente.
- Los barrotes reforzados son 8 veces más duros que los de hierro.
- El ladrón lleva la capucha la noche siguiente a robar. Pillarlo con la lupa exclusiva es un clic con ella en la mano principal.
- El aviso en pantalla es provisional (texto en una etiqueta de papel) hasta que llegue el dibujo.
- Las llaves y las puertas cerradas de noche esperan a que Marc diga cómo se roba una llave.

**Cambiado tras la segunda prueba de Marc (18 dic)**
- **La detención no es instantánea** (Marc): un golem viene andando, te coge delante con el brazo extendido (la animación de la rosa) y te lleva a pie hasta la celda. Agacharse no te suelta.
- **Morir lo resuelve** (Marc): ni deuda, ni busca, ni calabozo. Pasar a creativo también te libra.
- **La celda entera es tan dura como los barrotes** (Marc: "lo primero que hará es romper la piedra"). Al encerrarte, además, se reparan los agujeros.
- **Una puerta cerrada no se abre ni un instante** (Marc), y **los vecinos que te ven probarla reaccionan** (Marc).
- *Propuestas de Claude, sin confirmar*: la deuda tiene un tope de **1000 esmeraldas**; lo confiscado a quien muere se recupera del cofre de pruebas pagando la fianza; un delito grave no se puede pagar al golem para evitar la celda; de noche, un vecino te llama la atención las **dos primeras** veces que pruebas una puerta y a la **tercera** te denuncia por entrar en casa ajena; si un golem no consigue llegar a ti en 30 segundos, aparece otra vez por detrás, a 14 bloques o más; si cargando contigo se queda atascado 8 segundos, te deja en la celda directamente.

**Decidido por Marc (17 dic, segunda tanda):**
- **Robar una llave**: de día, agachado, con la mano vacía y por la espalda de un aldeano que está fuera de casa. Sale o no por suerte; si falla o te ven, es un robo. De noche no se puede.
- **El objeto para esconder es una faja con forro** de 9 huecos: va en el inventario y ni ella ni lo que guarda te lo quitan nunca.
- **Se le puede pagar la deuda a un golem**, que se la lleva al alcalde: con los golems pegándote no llegas al ayuntamiento (añadido de Marc). Al pagar, los golems se calman.
- Aprobadas las cifras propuestas: 5 % de ladrones por carácter, 15 % de proveedores tramposos, un 30 % pillados en el acto, sin multa al pillarlos con la lupa y pago al alcalde con un clic.

**Llaves y faja en el juego (17 dic, Daemon; propuestas de Claude, sin probar por Marc):**
- La puerta es del aldeano cuya cama está más cerca (a 8 bloques como mucho). Las puertas de las casas sin dueño también están cerradas de noche.
- De día te dejan pasar con **10** de opinión o más (un encargo hecho). Con **30** o más, la primera vez que le hablas te da la llave.
- Robar la llave sale un **30 %** de las veces, un intento por aldeano y día. "Fuera de casa" es a más de 8 bloques de su cama.
- Entrar de noche con una llave robada cuenta como entrar sin permiso (si alguien te ve), una vez por puerta y noche.
- La faja se hace con cuero, lana y cuero en fila.

**Decidido por Marc (17 dic, tercera tanda)**:
- **Faja de 3 huecos** (propuesta de Daemon Designer): 16 de cada cosa como mucho, solo se salva **una** faja en el calabozo y al morir se cae como todo lo demás.
- **Arcón de decomisos** en el ayuntamiento (propuesta de Daemon Designer): lo que te quitan por un delito grave espera ahí. Se abre con un clic cuando ya no debes nada (fianza o multa pagadas). Romperlo es delito grave.
- **Aviso al verte, rectificado**: en vez de la tarjeta con el ojo, marcas alrededor de la mira que apuntan hacia quien te ha visto (como los pasos en Fortnite): **naranja** si está delante, **rojo** si está al lado o detrás. Con un **golpe seco dramático**, como si se te parara el corazón, y a veces **un silbido** del que te ha visto. Lo del "¡eh!" queda sustituido por esto.
- *Propuestas de Claude, sin confirmar*: delante es a menos de 60 grados de donde miras; el silbido sale un 35 % de las veces (dos notas de flauta subiendo); las marcas duran 3,5 segundos; el golpe se hace con sonidos de Minecraft (explosión grave y muy baja más el latido del warden) hasta que haya uno propio. El arcón no suelta nada al romperlo.

### Ideas sueltas de Marc (17 dic, sin detallar)
1. **Fiestas**: durante las fiestas no se puede dormir por la música.
2. **Comandante golem**: en la comisaría hay un jefe, el comandante golem. Las aldeas pasan a estar protegidas.
3. **Beerman**: el gordo que vive en el bar o la taberna. Función por decidir.
4. **Aldeas grandes**: más distinción entre verdaderas civilizaciones y pueblos pequeños. Las grandes tienen grandes iglesias, más tipos de aldeanos, etc.
5. **Grandes iglesias**: con cura (función por decidir). Al entrar siempre se oyen cánticos.
6. **Raids**: no las habíamos tenido en cuenta.
7. **Pillagers bondadosos**: viven en paz con los aldeanos. En una raid, los pillagers van primero a por él porque lo ven como un traidor; después le ponen "TRAITOR" en su casa y dejan alguna marca o huella.
8. **Bares y drogas** (17 dic, tarde): hay que añadir bares con alcohol. Igual que hay alcohol, hay **camellos** que venden droga (efectos por decidir) u **objetos ilegales**, como una llave que abre todas las puertas. *Pendiente*: propuestas de Claude para Marc.

**Concretado con Marc (17 dic: "sí a todas" a las propuestas de Claude)**:
1. **Fiestas**: la música se oye a unos 48 bloques y no deja dormir. Paso 8 (fiestas grandes).
2. **Comandante golem**: vive en el calabozo, que pasa a llamarse **comisaría**, y cobra él las multas y deudas en lugar del alcalde. Si lo matan, la aldea queda sin protección unos días. *Pendiente*: qué más significa "aldeas protegidas" (¿contra las raids?).
3. **Beerman**: el de los **rumores**. Invitándole a una cerveza cuenta lo que pasa en la aldea y en las de al lado (quién roba, qué tienda va mal, quién se muda). Vive en la taberna y nunca trabaja.
4. **Aldeas grandes**: tamaño por número de vecinos (aldea, pueblo, ciudad); las ciudades tienen edificios y tipos de aldeano propios. Paso 8, con las culturas.
5. **Templo y cura**: al entrar se oyen cánticos. El cura **casa, bautiza y entierra**: lleva el registro de las familias (herencias) y la crónica del cementerio. Templo genérico, sin dogma.
6. **Raids**: un golpe a la economía: roban de los almacenes, queman algún edificio y dejan miedo unos días (menos gasto, más ahorro). Defenderla da mucha fama. Paso 7 u 8.
7. **Pillager bondadoso**: llega como vecino raro; vende ballestas y flechas o avisa de las raids un día antes. En una raid van a por él primero; si muere, su casa queda marcada con "TRAITOR" y un hacha clavada. Necesita arte de Daemon Designer.

### Elecciones y leyes (paso 6, concretado con Marc el 17 dic)
**Decidido por Marc (17 dic, "sí a todas" a las propuestas de Claude)**:
1. **Candidatos**: los dos vecinos con mejor fama más el alcalde actual, si no le odian. El jugador se presenta inscribiéndose en la mesa del alcalde, si es vecino de honor. Cada candidato lleva **2 leyes** que le convienen.
2. **Día de votar**: el último de cada estación. Los 3 días antes, un **tablón** junto al ayuntamiento con los candidatos y sus leyes. Ese día los aldeanos van a votar al ayuntamiento (respaldo: votan sin moverse).
3. **Voto de cada aldeano**: lo que opina del candidato más lo que le ayudan sus leyes. La crónica apunta quién gana.
4. **El jugador vota** si es vecino: un voto, con un clic en el tablón. **Comprar votos es delito**: si te ven dar esmeraldas a un aldeano en campaña, multa y te votan menos.
5. **Si gana un aldeano**, pasa a alcalde y el anterior se queda sin oficio. Su tienda pasa a su familia o se subasta.
6. **Si gana el jugador**, el antiguo alcalde se queda de **secretario** y sigue con los trámites. En la mesa: elegir sus 2 leyes, pagar obras y ver la tesorería. No puede coger dinero; todo gasto sale en la crónica. Con un tercio de la aldea con hambre más de 3 días, o pillado en un delito: **elecciones anticipadas**. Sin tareas obligatorias.
7. **Leyes**: impuestos altos (x1,5) o bajos (x0,5); precio máximo de la comida (1,2 veces el precio justo, también en la tienda del jugador); toque de queda (multa pequeña si te ven de noche en la calle; los ladrones salen la mitad); ayuda a los pobres (la tesorería compra comida a quien pasa hambre); más festivos o menos; licencias caras para forasteros (el doble).
8. **El alcalde paga por sus leyes**: lo que la gente piensa de él sube o baja con el hambre y con lo que le hacen las leyes, y eso decide la reelección.
9. **Simulador** con elecciones durante años antes de pasar al juego.

- *Propuestas de Claude, sin confirmar (hechas así en el núcleo el 17 dic)*:
  - **Un tendero solo se presenta si no hay nadie más**: perdería su tienda. Sin esto, el simulador vio tiendas subastadas que luego quebraban.
  - Fama de un aldeano como candidato: tener tienda (+10), vida tranquila (hasta +10), ser mayor (+5), estar enfermo (-10), haber sido pillado robando (-20), +3 por cada familiar, y un poco de azar de cada estación. A su familia le cae 20 puntos mejor. Cada uno se vota a sí mismo.
  - Lo que cada ley hace a cada aldeano depende de si tiene hambre, de si es pobre o rico (comparado con la bolsa del medio) y de si lleva tienda. Por ejemplo: un tendero odia el precio máximo (-15) y un hambriento lo quiere (+15).
  - Empate: gana el alcalde. Un alcalde no se presenta si la media de lo que piensan de él baja de -10.
  - Comprar un voto suma 30 a lo que ese aldeano piensa del jugador en esa votación. Es delito de multa normal.
  - Toque de queda: multa de 1 esmeralda y un poco menos de fama; no cuenta para el calabozo.
  - **Más festivos**: uno más cada semana, el día más lejano del mercado. **Menos festivos**: ninguno.
  - Elecciones anticipadas: un tercio con hambre 4 días seguidos, el alcalde pillado en un delito, o el alcalde que se va o muere.
  - La ayuda a los pobres solo sirve si hay comida a la venta: en una sequía con los caminos cortados no arregla nada.

### Entre aldeas (paso 7, concretado con Marc el 17 dic)
**Decidido por Marc (17 dic, "todas bien" a las propuestas de Claude, con sus cambios)**:
1. **Red de aldeas**: vecinas a menos de 1.500 bloques, como mucho 4 por aldea. Al despertar una aldea, el mod busca las aldeas de Minecraft cercanas y las apunta "de oídas": viven resumidas sin cargarlas.
2. **Migraciones**: quien emigra (hambre, sin cama, tienda quebrada) va a la vecina con más comida y camas libres; sin ninguna, se pierde. La familia viaja junta, en fila con mulas (camellos en el desierto). La crónica de las dos aldeas lo apunta.
   - **Marc**: cuando a la aldea le pasa algo gordo (una gran quiebra, una guerra, una raid, algo que la hunde), se ve **a todos en fila, con mochilas y bolsas, marchándose**. Tiene que quedar cinematográfico.
3. **Comercio**: la comida de fuera sale de lo que sobra a las vecinas (una sequía afecta a la zona; una aldea rica en trigo exporta). El día de mercado, vendedores de las vecinas ocupan las paradas libres. El jugador puede comprar en una y vender en otra.
4. **Rumores y encargos entre aldeas**: la fama del jugador llega a medias a las vecinas en unos días; un delito grave llega entero. Encargos de llevar pedidos a otra aldea, mejor pagados.
5. **Excursionistas**: grupos de 2 o 3 con tienda y fogata en el monte, lejos de las aldeas, unos días. Dan noticias, compran comida y alguno se muda a la aldea que le recomiendes.
   - **Marc**: el **nómada** tiene que tener **otra función, distinta** de la de los excursionistas (por concretar en el paso 8).
6. **Fincas**: trigo, ganado y huerto, fuera de las aldeas, con dueño y jornaleros; venden por carro a las aldeas cercanas. Se construyen solas al cargar la zona. Contrato de suministro con ellas, o comprarlas si salen a la venta.
7. **Raids, comandante golem y pillager bondadoso**, al final del paso 7. Raids: roban de los almacenes, queman algún edificio y dejan miedo unos días. "Aldeas protegidas": mientras viva el comandante golem, la aldea repone golems y él defiende; si muere, la comisaría queda vacía unos días. El pillager bondadoso avisa un día antes; si lo matan, "TRAITOR" y hacha clavada en su casa.
   - **Marc**: en una raid gorda que la aldea no consigue rechazar, si no han muerto todos, los pillagers **se quedan con la aldea** y pasa a ser un **régimen autoritario** suyo. No abren tiendas ni nada: es solo visual.
8. **Simulador primero**: una comarca de 5 aldeas durante años.
9. **Orden**: núcleo y simulador (red, migraciones, comercio, rumores), lo mismo en el juego, excursionistas, fincas y raids.

- *Propuestas de Claude, sin confirmar*:
  - **Éxodo** (la fila cinematográfica): se dispara si en una semana se va un tercio de la aldea, o tras una raid perdida o la quiebra de la última tienda de comida. Se van todos los que pueden, juntos, el mismo día; se queda un puñado (lo ya decidido: una aldea no se vacía lejos del jugador).
  - **Aldea tomada por los pillagers**: los aldeanos que quedan viven encerrados (no comercian ni votan) y la aldea no cuenta en la red. El jugador la libera derrotando a los pillagers que la ocupan; entonces vuelve a vivir con los que quedaron.
  - *Hechas así en el núcleo el 17 dic (cifras en `RegionTuning` y `MoveTuning`)*:
    - **Acogida**: una aldea acoge a quien llega aunque no tenga cama libre, hasta un 15 % más de gente que camas (mínimo 2). Sin esto nadie podría mudarse nunca: los nacimientos llenan todas las camas.
    - Los que llegan van a la vecina con sitio y más comida en casa, nunca a una en época de hambre. Tardan un día por cada 500 bloques.
    - **Comercio**: de lejos llega el 75 % de la comida de antes; lo que a cada aldea le sobra se reparte entre sus vecinas. Lo que pagan va a los que hacen comida en la aldea que vende.
    - **Rumores**: la mitad de lo que cambia tu fama llega a las vecinas en los días de camino; los cambios pequeños esperan a sumar medio punto. Un delito grave llega entero.
    - **Nombres de aldea** por bioma (Fuenteclara, Almazar, Nevheim...), siempre el mismo para la misma campana.
    - **Aldeas de oídas**: al despertar una aldea se buscan los sitios donde Minecraft pondría aldeas a menos de 1.500 bloques (sin cargar nada). Cada una vive en resumen, solo con el núcleo: comercia, acoge y despide gente. Cuando llegas, la aldea de verdad hereda su nombre y lo que iba de camino hacia ella. Los que vivían en resumen no son los mismos aldeanos que encuentras.
    - **Vendedores de las vecinas**: los vendedores del mercado vienen de las aldeas vecinas y lo dicen en su nombre ("Vendedor de Fuenteclara").
    - **Encargos a otras aldeas**: uno de cada tres encargos de paquete, si hay una vecina que ya has visitado, es para alguien de allí. Paga una esmeralda por día de camino y una más, y da los días de ida y vuelta para hacerlo.
    - **Excursionistas** (hechos así el 17 dic): cada 30 segundos, a un jugador que anda a más de 250 bloques de cualquier aldea le sale un campamento con una probabilidad de 1 entre 40 (uno cada 20 minutos de caminata, más o menos), a 24 o 40 bloques, en sitio llano. Ningún campamento a menos de 400 bloques de otro. Se quedan de 3 a 6 días.
      - **Noticias**: de las 4 aldeas más cercanas (a menos de 1.500 bloques), lo que destaca: hambre, que se vacía, que le sobra comida, que hay sitio o que todo está tranquilo, con los días de camino.
      - **Comida**: la compran a 1,5 veces su valor (lejos de las tiendas vale más), solo la que necesitan para los días que les quedan y mientras les llegue el dinero (llevan de 4 a 12 esmeraldas). Se paga en esmeraldas enteras.
      - **Mudanza**: la mitad de los campamentos tienen a alguien que busca casa. Le recomiendas una aldea con un clic en el chat; si allí hay sitio y no pasan hambre, va (con su parte del dinero) y llega tras los días de camino. Si no, se niega. La crónica dice "llega de un campamento del monte".
      - Hasta que Daemon Designer dibuje su ropa, se ven como el comerciante errante (encargo en `docs/PROMPT_DISENO_EXCURSIONISTAS.md`).
    - **Fincas** (hechas así el 17 dic):
      - Una por cada aldea que el mod despierta, a 220 o 420 bloques, nunca en mar, río, playa ni montaña, ni a menos de 200 bloques de una aldea o 400 de otra finca. Llanura y desierto, trigo; sabana, taiga y nieve, ganado (carne de vaca); una de cada tres, huerto (zanahorias).
      - Viven en el núcleo aunque nadie esté cerca: de 2 a 4 jornaleros, cada uno trae 8 de trigo o de zanahoria al día, o 3 de carne. Cobran 0,4 esmeraldas al día. El granero guarda 640.
      - **El carro**: cada día lleva la mitad del granero a las 2 aldeas más cercanas (a menos de 1.500 bloques), que la pagan como la comida de las vecinas. Tres de trigo hacen una comida.
      - **Se construyen** la primera vez que un jugador pasa a menos de 96 bloques, en suelo llano cerca de su sitio: campo vallado de 9 × 9 con agua en el centro (o corral con vacas, caldero y paja), cobertizo de tablones con tejado de losas, el capataz en la puerta y los jornaleros con azada.
      - **El capataz**: comprar 64 del granero a 0,9 veces su valor; entrega semanal de 64 a tu tienda durante 4 semanas, pagada por adelantado (lo que no cabe en el almacén se devuelve en esmeraldas); comprar la finca si está en venta (100 esmeraldas más 40 por jornalero); y, si es tuya, cobrar las ganancias (todo lo que pase de dos semanas de jornales).
      - **En venta**: una de cada cinco al encontrarla; después, si pasa 14 días sin poder pagar a los jornaleros, o una vez al año de media (el dueño se hace mayor).
      - La carne de vaca entra en el catálogo como comida (0,6 esmeraldas, una comida, se estropea en 3 días). El simulador no cambia: ninguna aldea la produce.
    - **Raids** (hechas así el 17 dic; la raid es la de Minecraft, el mod pone las consecuencias al acabar):
      - **Rechazada**: se llevan el 15 % de cada almacén de la aldea y hay 3 días de miedo (se gasta en caprichos la quinta parte de lo normal). Cada jugador que mató algún pillager gana 20 puntos de fama con toda la aldea. La crónica dice quién la defendió.
      - **Perdida** (Minecraft la da por perdida, o se acabó sin vencerla): se llevan la mitad de cada almacén y la mitad de la tesorería, 10 días de miedo, y **arde una casa**: unos fuegos junto a una cama, que se apagan solos a los 15 segundos (lo que se haya quemado, quemado está).
      - **Raid gorda** = presagio de nivel 3 o más. Si se pierde y queda algún adulto, **los pillagers se quedan la aldea** (lo de Marc): 7 guardias alrededor de la campana (4 si no es gorda), el capitán con el estandarte. **Cambiado tras la prueba de Marc (17 dic)**: ya no están quietos de adorno, porque un golem los mataba a todos sin que se defendieran. No se alejan más de 12 bloques de la campana y atacan a golems y jugadores, pero no a los aldeanos que quedan (*propuesta de Claude*). Mientras tanto no hay mercado, las tiendas no abren y no se vota; la aldea sale de la comarca. Matando al último guardia, la aldea queda libre y quien lo hizo gana el doble de fama.
      - Si se pierde y no es gorda, éxodo en fila (los que quedan se marchan).
    - **Comandante golem** (hecho así el 17 dic): un golem de hierro llamado "Comandante" en la puerta del calabozo, que en los textos pasa a llamarse **comisaría**. Mientras vive, la aldea repone **un golem al día** hasta tener uno por cada 8 vecinos, y quien esté en busca le paga a él (el alcalde te manda allí). Si lo matan, **5 días** sin comandante ni golems nuevos; luego llega otro. *Propuesta de Claude*, pendiente de Marc: si "aldeas protegidas" quiere decir algo más contra las raids.
    - **Pillager bondadoso** (hecho así el 17 dic): llega a **1 de cada 4 aldeas** de 8 vecinos o más, una sola vez. Vende una ballesta por 6 esmeraldas y 16 flechas por 2. Avisa por el chat cuando se acerca alguien con el **mal presagio** (a 160 bloques), una vez al día: eso hace de "aviso un día antes", porque Minecraft no sabe cuándo empezará la raid. **Marc (17 dic)**: le vale, y quiere además **ataques sin mal presagio** (que no tienen por qué llamarse raids) de los que el pillager bondadoso pueda avisar antes. Propuesta en el paso 8, punto 1. En una raid los pillagers van a por él primero; si muere, cartel "TRAITOR" en rojo junto a su cama y un hacha en un marco en la pared, y no vuelve. Arte pedido a Daemon Designer (`docs/PROMPT_DISENO_PILLAGER_BONDADOSO.md`).
    - En la fila del éxodo llevan **bultos y cofres en las manos** (mientras no haya mochilas dibujadas) y **una mula cargada cada tres** (camello en el desierto); suena la campana al salir.

### Cultura y personajes (paso 8): propuestas de Claude para Marc (17 dic, sin confirmar)
1. **Asaltos** (lo pedido por Marc): bandas de 3 a 5 pillagers que llegan sin mal presagio y sin oleadas, más o menos una vez por estación en cada aldea, y más a menudo en las aldeas ricas o sin golems. El pillager bondadoso avisa **el día antes** ("mañana vienen por el camino del norte") y el beerman lo cuenta si le invitas. Se rechaza o se pierde como una raid pequeña: roban y asustan, pero **no se quedan la aldea**.
2. **Tamaños**: **aldea** hasta 15 adultos, **pueblo** de 16 a 39, **ciudad** desde 40. Se ve en la crónica y en el nombre ("pueblo de X"). El pueblo tiene taberna y templo; la ciudad, templo grande, más paradas de mercado y los personajes raros.
3. **Edificios por bioma**: el ayuntamiento, la comisaría, la taberna y el templo cambian de materiales según el bioma: roble en las llanuras, arenisca en el desierto, acacia en la sabana, abeto en la taiga y abeto con nieve en la nieve. Primero se cambian los materiales; las formas distintas por cultura pueden llegar después con Daemon Designer.
4. **Taberna y beerman**: la taberna se levanta sola cuando la aldea llega a pueblo. Allí vive el beerman, que no trabaja nunca. Le invitas a una cerveza por 1 esmeralda y te cuenta 3 rumores (quién roba, qué tienda va mal, quién se muda, si vienen asaltantes). El alcohol y los camellos esperan a tu respuesta sobre los bares.
5. **Templo y cura**: el templo es genérico, sin dogma, y se oyen cánticos al entrar. El cura casa a las parejas (sale en la crónica y suenan las campanas), bautiza a los recién nacidos (les pone el nombre) y entierra en el cementerio. Para el jugador: puede casarse con una vecina o un vecino con mucha opinión de él (*duda*: ¿lo quieres?).
6. **Fiestas grandes**: el festivo de cada estación pasa a ser la fiesta de la aldea, con nombre propio según la cultura. Hay fogata grande, vecinos en la plaza, música que se oye a 48 bloques y no deja dormir (ya decidido), y ese día se gasta el doble en caprichos. Es buen día para vender.
7. **Carrera de caballos**: en la fiesta de verano, una pista junto a la aldea con gradas llenas de vecinos. El jugador puede correr con su caballo contra 3 vecinos; si gana, cobra esmeraldas y fama. Las apuestas de los vecinos solo se verían de adorno.
8. **Tradiciones**: cada aldea saca 2 rasgos de una lista: madrugadora, ahorradora, fiestera, desconfiada, devota, hospitalaria... Cambian sus cifras: ahorra más, recibe peor a los de fuera, llena el templo... Van en datos (JSON), como pide la arquitectura.
9. **Personajes**, una función cada uno:
   - **Vagabundo**: alguien que se quedó sin cama o se arruinó, y duerme en una cama de paja (objeto nuevo). Si le das de comer unos días y le buscas cama, vuelve a ser vecino y trabaja. El agresivo no se deja ayudar y de noche roba comida.
   - **Nómada**: tu función de "otra cosa distinta" de los excursionistas. Te da **lugares**: si te haces su amigo (comida y charla), te deja acompañarle y te lleva a una aldea de oídas, a una finca o a una estructura (templo del desierto, mansión...), con su cama portátil y su mochila. No se queda nunca.
   - **Gibberish man**: casi todo lo que dice son tonterías, pero a veces suelta una pista verdadera (un cofre enterrado cerca, un ladrón) que se puede comprobar.
   - **Creepy man**: su casa está siempre cerrada. Si entras (con ganzúa o rompiendo, que es delito), huele mal y dentro hay un secreto: un cofre con lo robado en la aldea, o una trampilla a un sótano. *Duda*: ¿qué secreto prefieres?
10. **Orden**: asaltos, tamaños y edificios por bioma, taberna, templo, fiestas y carrera, personajes, tradiciones.

**Respuesta de Marc (17 dic)**: "vamos con eso". Cambia o concreta:
- **Beerman**: no le acaba de gustar la utilidad de los rumores; pide otras propuestas (abajo).
- **El jugador puede casarse** (punto 5): sí.
- **Gibberish man**: te manda misiones. Cuando duermes, al despertar oyes gibberish en la puerta; si le abres, te da una misión.
- El resto de puntos no los ha comentado: se siguen como están, y si algo no le gusta al probarlo, se cambia.
- *Sin respuesta todavía*: qué secreto guarda el creepy man.

**Asaltos, hechos así el 17 dic**: la probabilidad es de 1 cada 28 días por aldea, el doble sin golems y 1,5 veces más con más de 50 esmeraldas en la tesorería. Se decide un día antes, y ese día el pillager bondadoso avisa por dónde vienen. Llegan entre las 7 y las 18 si hay un jugador a menos de 128 bloques: 3 a 5 pillagers (el quinto, un vindicator), con el capitán y su estandarte, a 48 bloques por el lado que dijo. Si los matas a todos, se rechaza: se llevan el 5 % de los almacenes, hay 1 día de miedo y quien los mató gana 10 de fama. Si a los 4 minutos queda alguno, se van con lo cogido: el 25 % de los almacenes y 3 días de miedo. Nunca tocan la tesorería ni se quedan la aldea. Si nadie estaba cerca ese día, se decide a cara o cruz.

**Tamaños y materiales por bioma, hechos el 17 dic**: tal cual los puntos 2 y 3. Los edificios ya levantados no se rehacen.

**Templo y boda, hechos el 17 dic** (las cifras son propuesta de Claude): el templo aparece en pueblos y ciudades. La boda cuesta 5 esmeraldas, que van a la tesorería, y se casa contigo quien tenga opinión de ti de 70 o más, sea adulto, esté soltero y no sea mayor. **Marc (17 dic)**: sí a las cuatro cosas al estar casado (vive contigo, te ayuda en la tienda, hereda, su familia te quiere más), **pero no sabe si quiere bodas en el mod**: no quiere que sean algo importante. Pide propuestas de esos efectos **sin añadirlos todavía**. Propuestas de Claude, en versión pequeña:
  1. **Vive contigo**: duerme en una cama de tu casa y pasa allí la noche. Nada más: no hay que cuidarle ni darle de comer.
  2. **Te ayuda en la tienda**: solo cuando tú no estás y no tienes dependiente, atiende media jornada, gratis y vendiendo un poco menos que un empleado.
  3. **Hereda**: si mueres, las esmeraldas que llevabas no se caen al suelo: las guarda y te las devuelve al hablarle.
  4. **Su familia**: una sola vez, sus padres, hermanos e hijos suben 10 su opinión de ti.
  - Para que no pese: sin hijos con el jugador, sin barras de cariño, sin misiones de pareja y sin enfado si no le haces caso. El cura solo lo ofrece si le preguntas.
  - Si al final no las quieres, se quita la boda del jugador y el cura solo casa a los vecinos entre ellos (sale en la crónica). El canto del templo es provisional: el sonido del allay más grave, hasta tener un audio de coro de verdad.

**Beerman: propuestas nuevas de Claude** (sin confirmar):
1. **El que conoce a todo el mundo**: en la taberna sabe quién busca trabajo, en esa aldea y en las vecinas. Por una ronda te presenta a un trabajador (con su oficio y lo que pide) y lo contratas allí mismo. Encaja con la norma de delegar: es la oficina de empleo de la época. *La que recomiendo.*
2. **El posadero**: la taberna es posada. Por unas esmeraldas duermes allí y la cama queda como punto de reaparición en ese pueblo. Sirve para viajar entre aldeas sin casa propia.
3. **El retador**: te reta a pulsos o a beber, y quien gana se lleva esmeraldas y fama en la taberna. Es diversión, sin peso en el negocio.
4. **El de las cuentas viejas**: presta dinero a los vecinos y te vende sus deudas con descuento (si cobras, ganas). Se mete en el terreno del banco, así que lo veo peor.

**Beerman, decidido por Marc (17 dic)**: hace **dos cosas**:
- **Retador**: te reta a pulsos o a beber, y os jugáis esmeraldas y fama.
- **Contactos exclusivos**: te presenta **fincas que no puedes contratar solo con el gestor**. Es la puerta a proveedores que la gestoría no ofrece.

**Creepy man, decidido por Marc (17 dic)**: vive en una casa de **madera reforzada** para que nadie entre. **Nunca sale**: solo se le ve mirando por la ventana. Entrar es difícil, porque si rompes se enteran. Dentro **esconde un sótano**. Qué hay en el sótano está *pendiente*: Marc piensa en pociones, cadáveres o aldeanos zombi, pero quiere algo original. Propuestas de Claude:
1. **El archivo**: lleva años mirando por la ventana y lo ha apuntado todo. Un fichero con una carpeta por vecino: quién robó y no lo pillaron, quién debe, quién engaña a quién (sale de lo que de verdad ha pasado en la aldea). Llevarte una carpeta resuelve un robo o te da algo con lo que presionar a alguien. *La que recomiendo*: es original y está atada al juego.
2. **El que la aldea dio por muerto**: abajo vive alguien que la crónica da por muerto o por ido (el viejo alcalde, un tendero quebrado). Si lo sacas, la aldea se entera de la mentira.
3. **El falsificador**: sellos, cartas y monedas falsas. Es de donde salen los objetos ilegales de los camellos.
4. **El jardín de la noche**: setas que brillan, una fuente oscura y un allay en una jaula que le trae cosas de las casas. Si liberas al allay, devuelve lo robado.

**Creepy man, Marc (17 dic)**: le parecen bien **las 4**: "las añadiremos todas". *Propuesta de Claude*: cada creepy man esconde una de las cuatro, al azar, así no se sabe qué hay hasta entrar.

**Bares y camellos: Marc dice sí a los 7 puntos (17 dic)**, y añade: **efectos nuevos** (no solo los de Minecraft) y **más objetos ilegales**. Propuestas de Claude para eso, más abajo. Los 7 puntos, aprobados:
1. **Taberna**: el bar es la taberna de los pueblos, la del beerman. Se vende vino, cerveza y sidra (objetos nuevos).
2. **Sustancias inventadas de época**, nada real: polvo de setas, raíz amarga, humo de hierbas.
3. **Efectos con pago**: cada cosa da algo bueno un rato (velocidad, fuerza, ver de noche) y algo malo después (náusea, hambre, lentitud). Con el alcohol, beber mucho emborracha.
4. **El camello sale de noche**, en un callejón de los pueblos y ciudades, con capucha. Si lo ve un golem, lo persigue.
5. **Objetos ilegales**: una **ganzúa** en vez de la llave universal (abre una puerta y se puede romper), un **sello falso** para firmar contratos a nombre de otro, y **veneno**.
6. **Si te pillan** con algo ilegal, te lo quitan y cuenta como delito, como robar.
7. **Cuándo**: con la taberna, dentro del paso 8.

**Efectos y objetos ilegales, decidido por Marc (17 dic)**:
- **Efectos que entran**: borracho, resaca, **visiones** ("muy buena": entiendes al gibberish man), **paranoia** como efecto secundario ("muy buena"), **euforia** (y además ves en colores, todo ampliado, como si te fueras a caer todo el rato) y mano firme. **No entra la labia.**
- **Objetos ilegales que entran**: ganzúa, sello falso y veneno (ya aprobados), **dados cargados**, **salvoconducto falso**, **polvos para dormir**, **capa de ladrón** y **esmeraldas falsas** (para pagar; vienen bien para comprar cosas exclusivas). **No entran** la balanza trucada, el libro de cuentas doble ni el contrabando: "demasiado trámite".
- **Bodas**: se quedan "de momento", con los cuatro efectos pequeños.
- *Propuesta de Claude*: qué da cada sustancia. El **humo de hierbas** da visiones y deja paranoia al acabar; el **polvo de setas**, euforia, y después hambre; la **raíz amarga** (ya no sirve para la labia), mano firme, y después náusea.

**Hecho así el 18 dic** (todas las cifras son *propuestas de Claude*):
- **El camello**: en pueblos y ciudades, de noche (13000 a 23000), en el rincón con más paredes y menos luz entre 12 y 44 bloques de la campana. Cada noche lleva 5 cosas: una sustancia seguro y otras cuatro al azar. Solo acepta esmeraldas buenas. Si un golem lo ve a 10 bloques, sale corriendo y esa noche no vuelve.
- **Precios** (esmeraldas): humo de hierbas 4, polvo de setas 4, raíz amarga 5, ganzúa 6, polvos para dormir 8, veneno 10, dados cargados 12, salvoconducto falso 15, capa de ladrón 25, y 4 esmeraldas falsas por 2.
- **Sustancias**: humo de hierbas, 2 minutos de visiones y 90 segundos de paranoia; polvo de setas, 90 segundos de euforia y 45 de hambre; raíz amarga, 2 minutos de mano firme y 12 segundos de náusea.
- **Si te ven** comprando o usando algo ilegal: te quitan todo lo ilegal que lleves y multa como por robar (5 la primera vez). En el calabozo te registran y lo ilegal no se devuelve. Lo que va en la faja no lo encuentran.
- **Ganzúa**: abre el 60 % de las veces y se rompe el 35 % (nunca con mano firme).
- **Veneno**: 20 segundos. El veneno de Minecraft no mata, deja al aldeano a medio corazón. Por la espalda, la víctima no sabe quién ha sido.
- **Polvos para dormir**: 40 segundos, a un vecino o a un golem. Dormido no ve nada y se le puede quitar la llave. Un golpe lo despierta.
- **Salvoconducto falso**: 10 minutos sin que los golems te persigan. Se gasta al usarlo.
- **Capa de ladrón**: va en el hueco del peto y de noche te ven a la mitad de distancia. Puesta no se ve (falta dibujo).
- **Dados cargados**: tiras dos veces más y te quedas la mejor. En cada partida hay un 15 % de que el beerman los vea: pierdes los dados, la apuesta y fama, multa, y ese día no juega más contigo.
- **Esmeraldas falsas**: las aceptan las tiendas, el quiosco (lupa exclusiva), la taberna y las fincas. El gestor, el banco y el camello no pican. Entre 2 y 4 noches después lo descubren: desaparecen de la caja de la tienda, quien cobró te tiene 10 de opinión menos y quedas **en busca**, con una deuda de 5 esmeraldas más el doble de lo pagado.
- **Borracho en la calle**: cada vecino que te ve te tiene 1 punto menos de opinión, una vez al día. En la taberna no cuenta.
- **Sello falso (Marc, 18 dic: "haz el sello así")**: firmas un contrato de entrega a nombre de otra tienda. Tú recibes el género y ella lo paga, hasta que a los pocos días se descubre y quedas en busca.
  - Cómo se usa: sello en la mano y clic en un aldeano que produzca algo. Sale una lista: cuánto al día, de qué y qué tienda lo paga. El sello se gasta al firmar.
  - El género va solo a tu almacén si tienes tienda en esa aldea; si no, se recoge hablando con el productor.
  - *Cifras propuestas por Claude*: cuesta 20 esmeraldas al camello, hasta 8 unidades al día, se descubre entre 4 y 6 noches después. Multa como las esmeraldas falsas: 5 más el doble de lo que pagó la otra tienda. Su tendero te tiene 10 de opinión menos.

**Los personajes raros, hechos así el 18 dic** (funciones decididas por Marc el 17 dic; todas las cifras y las misiones concretas son *propuestas de Claude*):
- **Vagabundo**: un tendero que quiebra (la mitad de las veces, en vez de marcharse) o alguien que pasa 5 noches sin cama (10 % cada noche). Uno por aldea, dos en un pueblo, tres en una ciudad. Duerme en una cama de paja en un rincón. Si le das de comer 3 días y hay una cama libre, se lo ofreces en el chat y vuelve a ser vecino (+25 de opinión). La mitad de las veces que come te da algo que ha encontrado. Uno de cada cuatro es **agresivo**: no acepta nada y algunas noches roba comida. La lupa exclusiva lo echa si ha robado.
  - **En los bosques** (bosque o taiga, lejos de toda aldea): uno solo, con su jergón y una hoguera pequeña; dos a la vez en el mundo como mucho. Si come contigo una vez, en el chat puedes pedirle que te siga. Te sigue a pie, te alcanza si te alejas y te pierde a más de 160 bloques. A 40 bloques de la campana de una aldea que conozcas se queda allí como vagabundo de esa aldea, con esa comida ya contada; desde ahí, lo de siempre (3 días de comida y una cama libre). Si nadie le da nada, a los 6 días se va.
  - El **agresivo del bosque** no acepta nada y no te sigue. De noche, si pasas a menos de 5 bloques, te quita algo de comer (una vez por noche).
- **Nómada**: uno en todo el mundo, siempre el mismo. Acampa lejos de las aldeas con su petate y una hoguera, 4 días. Una charla y una comida al día cuentan; a los 3 puntos es tu amigo y te ofrece llevarte a una aldea de oídas, a una finca o a algo antiguo (templo, mansión, iglú, cabaña de bruja, puesto de saqueadores). Va andando, te espera si te quedas atrás y de noche acampa. La primera vez que llegáis te regala un **petate**.
  - El petate y la cama de paja sirven para dormir, pero no cambian dónde reapareces.
  - Lleva la **mochila** a la espalda y el hatillo en la mano.
- **Mochila** (objeto): 18 huecos, dos filas. Receta: 5 de cuero, 2 de hilo, 1 de lana y 1 cofre. Clic derecho la abre; agachado, te la pones en el hueco de la pechera (o armadura o mochila) y se ve a la espalda. La tecla B abre la que llevas puesta o guardada.
  - No esconde nada: si te registran, miran dentro, y en el calabozo te la quitan con todo. Para esconder está la faja.
  - No cabe en otra mochila, en una caja de shulker ni en la faja. De paso, la faja tampoco admite ya cajas de shulker: era un truco para no perder nada en el calabozo.
- **El de los disparates** (gibberish man): un día de cada tres anda por la aldea. Una de cada cuatro charlas es verdad, en acertijo: un cofre enterrado (existe) o las iniciales de un ladrón. Con las **visiones** del humo de hierbas habla claro. Al despertar, una de cada cuatro mañanas murmura en tu puerta y te da una misión:
  1. Tocar 3 veces la campana de noche: nadie roba en 3 noches y, si hay un ladrón sin descubrir, lo pillan.
  2. Llevar una flor a un vecino: era su cumpleaños. +15 de opinión y te dice dónde está el cofre.
  3. Cavar donde dice.
- **El vecino de la ventana** (creepy man): en pueblos y ciudades, después de la taberna. Casa de madera reforzada, cerrada siempre, y él mirando por la ventana. Trampilla bajo la alfombra y sótano con uno de los 4 secretos, al azar. De día, si te ve dentro, es delito; de noche duerme. Romper la casa siempre se oye.
  1. **Archivo**: un barril con carpetas de vecinos, los ladrones primero. Con la carpeta en la mano, clic en su dueño: denunciar, o cobrar por callar (hasta 10 esmeraldas y 20 de opinión menos).
  2. **El que dieron por muerto**: solo si la crónica ha dado a alguien por muerto o ido. Si le hablas, vuelve a casa y toda la aldea te aprecia más (+10).
  3. **Falsificador**: 2 sellos falsos, un salvoconducto y 16 esmeraldas falsas. Se repone cada semana si está vacío.
  4. **Jardín**: un allay enjaulado que roba cosas de las tiendas. Si lo sueltas, todo vuelve a su dueño.
  - Con el 2 y el 4, el de la ventana desaparece y la casa se queda abierta.

**Fiestas, carrera y tradiciones, hechas así el 18 dic** (puntos 6, 7 y 8 de las propuestas aceptadas el 17 dic; todas las cifras y los nombres son *propuestas de Claude*):
- **Fiesta grande**: el día 14 de cada estación. 20 nombres propios, uno por cultura y estación ("la Noche de las Hogueras", "la Fiesta del Deshielo"...). Sale en el aviso del amanecer y en la crónica. Con la ley "sin festivos" no hay fiesta.
  - **De noche**, de 12000 a 18000 (medianoche): cuatro fuegos más alrededor de la fogata, una tarima con dos juglares, un tercio de los vecinos sentados y el resto bailando en corro. Los bloques se quitan solos al acabar.
  - **Música**: una melodía propia hecha con sonidos de bloque de notas. Cambia de escala e instrumento según la cultura. Se oye a 48 bloques y a esa distancia no se puede dormir. A medianoche acaba y ya se puede.
  - **Dinero**: gastan el doble en caprichos. En el núcleo ese gasto no pasa por las tiendas, así que para que sea buen día para vender vienen además compradores de fuera, como en el mercado, pero sin rebajas. Los tenderos hacen más acopio.
  - Estar junto a la hoguera cuenta el triple que una noche normal, una vez y con el mismo tope.
  - Mientras dura, no aparecen monstruos a menos de 48 bloques: los vecinos están fuera de casa.
- **Carrera de caballos**: el día de la fiesta de verano. La pista (25x15, con valla y dos filas de gradas) se monta sola desde el día 7 del verano si hay un sitio llano y libre a 48 bloques de la campana, y se queda puesta. Sin sitio no hay carrera.
  - Te apuntas con el juez, montado en tu caballo, entre las 1000 y las 10500. Son 3 vueltas contra 3 vecinos. Una carrera por jugador y fiesta. Salirse de la pista o atajar por el centro no cuenta.
  - Premio: 10 esmeraldas de la tesorería (menos si no tiene) y +5 de opinión de quienes lo ven, que lo cuentan. Si nadie se apunta, a las 9000 corren los vecinos solos.
  - Las apuestas son solo una frase. *Versión sencilla*: los caballos de los vecinos los mueve el mod por la pista.
- **Tradiciones**: 2 por aldea, sorteadas una vez y para siempre; nunca dos opuestas. Están en `data/busybusiness/tradition/*.json` y un datapack puede cambiarlas o añadir otras. Se leen en la primera página de la crónica.
  - **Madrugadora**: trabaja un 10 % más y las tiendas abren y cierran 1 hora antes.
  - **Ahorradora**: gasta un 40 % menos en caprichos. Opuesta a **fiestera**: un 20 % más, y en la fiesta otro 50 %.
  - **Desconfiada**: tardan un 40 % más en apreciar a un forastero y hay un 20 % menos de robos. Opuesta a **hospitalaria**: le aprecian un 40 % más deprisa. Dejan de contar cuando tienes la carta de vecino.
  - **Devota**: la mitad de robos y, cada tarde de 11000 a 12000, los vecinos llenan el templo (o rodean la campana si no hay templo).

**Efectos nuevos: propuestas de Claude** (las que entran están arriba):
1. **Borracho**: la cámara se balancea y de vez en cuando das un paso de lado. Los vecinos te tienen un poco menos de respeto si te ven así.
2. **Resaca**: a la mañana siguiente de beber mucho, lentitud y cansancio al picar.
3. **Labia** (raíz amarga): durante un rato los vecinos te venden más barato y te compran más caro. Si alguno lo nota, baja su opinión de ti.
4. **Visiones** (humo de hierbas): la pantalla tira a morado y **entiendes lo que dice el gibberish man**. Sus tonterías pasan a ser pistas.
5. **Paranoia** (efecto malo): ves marcas falsas de "te han visto" en la mira, como si te vigilaran.
6. **Euforia** (polvo de setas): corres y saltas más, pero el hambre baja el doble.
7. **Mano firme**: la ganzúa no se rompe mientras dura.

**Más objetos ilegales: propuestas de Claude** (sin confirmar):
1. **Dados cargados**: para ganar al beerman en sus retos. Si te pillan, multa y fama de tramposo en la taberna.
2. **Balanza trucada**: en tu tienda, vendes menos género por el mismo precio. Si un vecino lo descubre, es fraude y se corre la voz.
3. **Libro de cuentas doble**: escondes ingresos y pagas menos impuestos. Una inspección del alcalde lo puede pillar.
4. **Salvoconducto falso**: entras en una aldea donde estás en busca sin que los golems te ataquen, un tiempo.
5. **Polvos para dormir**: duermes a un vecino o a un golem un rato, para entrar o robar sin testigos.
6. **Capa de ladrón**: de noche te ven a la mitad de distancia.
7. **Moneda falsa**: pagas con esmeraldas falsas; días después el tendero lo descubre y es delito.
8. **Contrabando**: género sin pasar por la lonja ni pagar el impuesto, más barato. Si te pillan, se pierde.

### Orden de trabajo (aprobado por Marc el 16 dic)
1. **La aldea vive sola** (núcleo y simulador; hecho): tiendas de aldeanos, hambre por escalones, familias y herencia. Aldeas sin jugador durante cientos de días.
2. **Eso mismo en el juego**: nombres, tiendas que se ven e intercambios con dinero de verdad.
3. **El jugador como vecino**: opinión y fama, encargos para un tendero, rumores, y lo que abre cada nivel. Concretado con Marc el 17 dic (arriba).
4. **Ayuntamiento propio**: edificio, calendario, día de mercado, fogata, cementerio y crónica. Desbloquea la lupa exclusiva. Concretado con Marc el 17 dic (arriba).
5. **Delitos**: llaves, golems, multa y calabozo. Aquí entran los ladrones. Concretado con Marc el 17 dic (arriba).
6. **Elecciones y leyes**.
7. **Entre aldeas**: migraciones, excursionistas, comercio y fincas.
8. **Cultura completa**: edificios por bioma, fiestas grandes, justa y personajes.

Los rasgos de cada cultura se guardan como datos desde el paso 1, aunque se noten del todo en el 8. Los personajes se pueden adelantar.

## 7. Preguntas abiertas
- **Cambio de nombre**: mirar si "Ecosystem" está libre en CurseForge y Modrinth. Decidir si cambia también el identificador interno (`busybusiness`): los mundos de ahora perderían los bloques y datos del mod.
- Todas las **cifras**.
- ~~Duración del año en días de juego~~: decidido el 17 dic, 112 días (4 estaciones de 28).
- Interfaz de cada pantalla.
- Compatibilidad con otros mods: valor de objetos sin receta, recetas de máquinas. ¿Create como dependencia opcional (correo y paquetería)?
- Qué hacer con el dinero cuando la empresa ya va bien.
- Otros loaders.
