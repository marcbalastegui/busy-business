# Textos de la guía del emprendedor

Generado por `tools/guide_texts.py` (ahí se cambian, en es, ca y en). Cada `%s` es una cifra que el juego rellena con los ajustes del mod al abrir el libro. Para revisar: tono, exactitud y lo que falte.


## Empezar

**Darse de alta**
Todo empieza en la gestoría. El gestor apunta tu empresa con el nombre que elijas (de %s a %s letras, que no tenga otra) y el sector en que vas a trabajar. Desde ese momento la empresa existe y puede tener cuenta, tienda y empleados.

**Sector**
Lo que puedes vender: comida, herramientas o materiales. La tienda solo vende lo de los sectores con licencia. Añadir otro sector cuesta %s, que se pagan de la cuenta del banco.

**Licencia**
El permiso para vender un sector. Cuesta %s a la semana y el banco la paga solo. Si un recibo queda sin pagar, la licencia se suspende y la tienda deja de vender ese sector hasta que se pague. El papel solo sirve para enseñarla: lo que vale está apuntado en la gestoría.

**Subvención**
Un regalo de la aldea a tu primera empresa: %s, que llegan a la cuenta al abrirla. A cambio, la tienda tiene que estar abierta al menos %s de los %s días siguientes. Si no, llega un recibo para devolverla.

**Comisión**
Lo que cobra el gestor por tramitar por ti: alquilar un puesto, %s; comprar una parcela, el %s %% del precio; un contrato con un proveedor, el %s %% de su primera semana; contratar a un empleado, %s. Si no hay dinero para el trámite y la comisión, no se hace y no cuesta nada.

**Carta de presentación**
El gestor te la da al darte de alta, para el banco. Llévala al banquero cuando abras la cuenta: sin ella, las primeras %2$s semanas el banco solo presta el %1$s %% de lo normal, porque no te conoce.

**Hoja de trámites**
En la gestoría, la hoja con los pasos del primer día: darse de alta, abrir cuenta, conseguir local, firmar con un proveedor. Cada paso hecho se tacha. Al lado de cada uno, una pista de cómo hacerlo.

**Aldea sin gestoría**
Donde no hay gestor, el alcalde hace los trámites. Es más lento y más caro: cada trámite tarda %s días y la comisión es un %s %% más alta. Tampoco da carta de presentación.


## El banco

**Cuenta**
La cuenta es de la empresa, no tuya: hay que darse de alta antes. Al abrirla llega la subvención y empiezan los recibos de las licencias. El banco no paga intereses por ahorrar.

**Libreta**
El banquero te la da al abrir la cuenta. Ábrela donde estés para ver el saldo, el préstamo, los recibos y los movimientos. Si la pierdes, te da otra por %s; la vieja queda anulada.

**Ingresar y sacar**
Las esmeraldas de la caja de la tienda no están en el banco: hay que llevarlas. En la mesa del banquero ingresas las de tu inventario y sacas esmeraldas enteras; los céntimos se quedan en la cuenta.

**Recibo domiciliado**
Lo que el banco paga solo cada semana: alquiler, impuesto, licencias, proveedores, sueldos y la cuota del préstamo. Se cobran al amanecer, del más antiguo al más nuevo, enteros o nada. Nunca se cobran de la caja de la tienda.

**Recargo**
Si no hay saldo para un recibo, queda impagado y se le suma un %s %% (como poco, %s). El banco lo intenta cada mañana durante %s días; después falla, y quien cobraba decide qué hace.

**Préstamo**
Dinero que el banco te adelanta y se devuelve por semanas. Sin garantía presta poco (unos %s por aldeano de la aldea), con un %s %% de interés y como mucho a %s semanas. Se puede devolver antes, pagando lo que queda.

**Cuota**
Lo que se paga cada semana de un préstamo: lo prestado más el interés, a partes iguales. Es un recibo domiciliado más.

**Hipoteca**
Un préstamo con tu parcela como garantía: presta hasta el %s %% de lo que vale, al %s %% y hasta %s semanas. Más y más barato, pero si no pagas, el banco se queda la parcela.

**Confianza**
Lo que el banco piensa de ti: buena, normal, mala o moroso, en esmeraldas en su mesa. Con buena presta más y más barato; con mala, menos y más caro. Sube un escalón cada %s cuotas seguidas pagadas el día que tocan.

**Registro de morosos**
Una lista que comparten todos los bancos. La noticia viaja por mensajero: cada banco se entera un día más tarde por cada %s bloques. Se sale %s días después de no deber nada atrasado.

**Embargo**
Lo que pasa si no pagas las cuotas. Con %s pendiente, aviso y recargo; con %s, la confianza baja a mala y entras en el registro de morosos; con %s, el banco se queda la garantía, o tu local si no había.


## La tienda

**Mostrador**
Donde nace la tienda: al colocarlo, es tuya. Vende sola de lo que hay en el almacén, sin reponer a mano. En él lees el ticket de ayer, cómo va el local y el libro de caja.

**Almacén**
Un cofre de la tienda, a 8 bloques del mostrador como mucho. Lo que hay dentro es el género. Los proveedores entregan aquí por la mañana, y se vende primero lo de los primeros huecos.

**Caducidad**
Hay género que se echa a perder: el pan dura %s días. Se vende primero lo más viejo y lo caducado se tira al anochecer. En el almacén, un punto verde, amarillo o rojo dice cuánto le queda a cada montón.

**Caja**
Donde se quedan las esmeraldas de las ventas. No están en el banco: sácalas y llévalas tú, o contrata a un recaudador.

**Pizarra de precios**
Donde apuntas qué vendes y a qué precio. Al lado sale el precio de la lonja, con una flecha si el tuyo está por encima o por debajo. Los aldeanos también la miran.

**Lonja**
El precio de referencia de cada producto en la aldea, que cambia cada día con lo que se vende. Sirve para saber si tu precio es justo.

**Precio justo**
El mayor entre la lonja y lo que vale el producto. Hasta %s de ese precio es un trato justo y el cliente se va contento; hasta %s, caro; por encima, un abuso que no olvida.

**Reputación**
Lo que la aldea piensa de tu tienda. Sube con los tratos justos y baja con los abusos, con el género agotado y con los clientes que se van sin comprar por caro. Con mala reputación, dejan de venir.

**Clientes**
Los aldeanos distintos que pasaron por la tienda en el día, compraran o no. Salen en el ticket de ayer y en el libro de caja.

**Presencia**
El rato del día que pasas junto al mostrador. Sin dependiente, la tienda solo vende mientras estás tú; con dependiente, abre todo el día.


## Proveedores

**Contrato de suministro**
Un trato con un aldeano que produce algo de tu sector: producto, cantidad al día y semanas, a precio de mercado. Se firma en la gestoría, que te da una copia en papel. Perder la copia no cambia nada.

**Entrega**
Cada mañana, después de que el banco cobre, el proveedor deja en el almacén lo de ese día. Se paga por semanas, con un recibo domiciliado.

**Almacén lleno**
Lo que no cabe no se entrega, no se cobra y no se indemniza. El mostrador te avisa.

**Fiabilidad e indemnización**
Cada proveedor cumple entre el %s y el %s %% de los días. El día que falla no entrega y te indemniza con el %s %% de lo que no trajo, descontado del siguiente recibo.

**Preaviso**
Para romper un contrato, se avisa en la gestoría con %s días de antelación y sin coste. Así una subida de precios es una decisión, no una trampa. El proveedor solo puede romperlo si no le pagas.

**Impago al proveedor**
Si su recibo queda impagado, deja de servir hasta cobrar. Si falla del todo, rompe el contrato, te apunta en el registro de morosos y no vuelve a firmar contigo hasta cobrar. Se sale del registro %s días después de pagar.


## Ayuntamiento y terreno

**Puesto**
Un hueco alquilado en la plaza, donde pones tu mostrador. Cuesta %s a la semana. Es la forma más barata de empezar. Si un recibo del alquiler falla, lo pierdes.

**Parcela**
Terreno tuyo, comprado al ayuntamiento, para construir tu local. Cada lado mide de %s a %s bloques y se marca con mojones en las esquinas. Dentro no puede haber camas ni bloques de trabajo de los aldeanos.

**Zonas**
El precio depende de lo cerca que esté de la campana. Centro, hasta %s bloques: %s por bloque y llegan todos los clientes. Barrio, hasta %s: %s por bloque y el %s %%. Afueras: %s por bloque y el %s %%. En aldeas grandes todo es más caro.

**Mojones**
Las piedras que marcan las esquinas de una parcela. Con uno en la mano, el terreno se dibuja en el suelo: verde si el alcalde lo vende, rojo si no, con una columna roja sobre lo que estorba.

**Impuesto del terreno**
Lo que paga cada semana quien tiene una parcela: el %s %% de lo que costó. Lo cobra el ayuntamiento por el banco.

**Tesorería**
El dinero de la aldea, que guarda el alcalde. Ahí van los alquileres, los impuestos y las licencias, y de ahí sale la subvención.

**Impago al ayuntamiento**
El puesto se pierde al primer recibo que falla. La parcela va por escalones: aviso, registro de morosos y, al tercero, el ayuntamiento se la queda. Con deudas con el ayuntamiento no se puede comprar ni alquilar.


## Empleados

**Contratar**
En la gestoría, marcapáginas Personal. Solo se contrata a aldeanos sin oficio, que no cogen uno mientras trabajan para ti y llevan su puesto encima de la cabeza. La comisión es de %s.

**Dependiente**
Atiende el mostrador por ti: con él, la tienda abre todo el día aunque no estés. Cobra %s al día.

**Recaudador**
Lleva la caja al banco por ti. Cobra %s por viaje y va cada %s días (puedes ponerle hasta %s). Si el banco está a más de %s bloques, lo pueden asaltar por el camino: como mucho, %s viajes de cada cien. Sin mesa del banquero en la aldea, no va.

**Contable**
Lleva el libro de caja completo: ventas por producto, lo que pidieron y no tenías, comentarios de los clientes y el resumen semanal. Cobra %s al día.

**Sueldos**
Se pagan cada %s días por el banco. Si el recibo falla, el empleado se va sin cobrar, y el libro lo apunta.


## El libro de caja

**Página del día**
Cada noche se escribe una página: lo que entró y lo que salió ese día, cada gasto con su concepto y el resultado. Apunta el dinero el día que se mueve, así que el día de un recibo semanal puede salir en negativo aunque la semana vaya bien. Llevar esmeraldas al banco no es un ingreso: va aparte.

**Con contable**
Sin contable, la página solo dice ingresos y gastos. Con contable sale entera: ventas por producto con la lonja, género recibido y echado a perder, lo que pidieron y no se llevaron, los comentarios de los clientes y los avisos.

**Resumen semanal**
Cada siete días, una página que suma la semana: lo ganado, lo gastado, la cuota, los impuestos y si la empresa gana o pierde. Es la página que hay que leer.


## La lupa

**Lupa**
La vende el viejo del quiosco, en las aldeas que tienen uno, por %s esmeraldas. Con ella en la mano, mira a un aldeano, tu mostrador, tu almacén, una productora o al carretero: sale una ficha con lo que normalmente no se ve. Los vecinos cercanos que son clientes habituales, desconfían o te boicotean llevan una carita.

**Línea verde**
Con la lupa en la otra mano, usa un almacén: una línea verde lo une a su mostrador durante unos segundos. Desde el mostrador, enseña todos sus almacenes.

**Resumen de la aldea**
Con la lupa en la mano, pulsa %s: el plano de la aldea, su tesorería, lo que lleva de media cada vecino, los precios de la lonja (y si ayer subieron o bajaron) y lo que sobra y falta. Lo que falta es lo primero que comprarían.

**Seguir a un aldeano**
Agáchate y usa la lupa sobre un aldeano, o haz clic en su casa en el plano. Hasta el amanecer se apunta en un diario todo lo que entra y sale de su bolsa, y cuándo se va de tu tienda sin comprar y por qué. Solo se sigue a uno a la vez.

