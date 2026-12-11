# DESIGN.md: diseño de Busy Business

> Todo lo que hay aquí lo ha **decidido Marc** (10 y 11 dic 2026), salvo lo marcado como *propuesta*. Las **cifras** (subvención, alquiler, intereses, tamaños) están **todas por decidir**: se equilibrarán con el simulador.

## 1. Qué es

Un mod de Minecraft (**NeoForge 1.21.1**, port a 26.x más adelante) donde **las aldeas tienen vida económica** y el jugador monta una empresa dentro de ellas. Es para el público, con licencia **MIT**. Nombre provisional: **Busy Business**.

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
- **MCA Reborn** cubre la vida *social* de los aldeanos (familias, personalidades). Nosotros cubrimos la vida **económica y diaria**. Queremos ser compatibles con MCA (por ver).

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

## 4. Sistemas

### 4.1 Aldea y aldeanos
- La economía se simula **por aldea**, una vez por **día de juego**, con puesta al día al cargar la zona.
- **Cada aldeano tiene su bolsa**: gana con su oficio (el granjero vende su cosecha) y gasta en las tiendas, la tuya incluida. **Fase 1.**
- **Necesidades según la profesión**: todos comen; el granjero necesita azadas y semillas, el herrero carbón y hierro, el pastor tijeras, el bibliotecario papel y tinta. Lo que compra una aldea depende de quién vive en ella.
- La aldea tiene **tesorería** (la del ayuntamiento). Una aldea rica crece y tiene más clientes; una que empobreces se hunde contigo.

### 4.2 Demanda y precios
- Cuánto se compra depende de **cuántos lo necesitan**, de **su dinero** y de **tu precio**.
- **Saturación**: vender de más hunde la venta de ese producto unos días, aunque lo abarates. Así una granja automática no rompe la economía.
- **Lonja**: tabla de precios de referencia de la aldea, en el ayuntamiento o la plaza, actualizada cada día.
- *Propuesta*: el valor base de cualquier objeto se calcula a partir de su receta (para soportar objetos de otros mods), con valores en datapack para lo que no tiene receta.

### 4.2b Reputación y gasto de los aldeanos (decidido el 11 dic, tras el simulador)
- **Reputación en la fase 1**: el simulador demostró que cobrar precios abusivos daba más beneficio que vender a precio justo, aunque hubiera aldeanos con hambre. Si abusas con los precios, **los clientes dejan de venir** (y buscan otra tienda si la hay). Se adelanta a la fase 1 la idea aprobada de los clientes habituales. El detalle está por diseñar: Claude lo propone y Marc lo aprueba.
- **Los aldeanos tienen que gastar más**: su bolsa crecía sin parar (de 5 a 25-40 esmeraldas en 30 días) y eso acaba en inflación. Necesitan sumideros: impuestos al ayuntamiento, otras tiendas, día de mercado, etc. El detalle está por diseñar: Claude lo propone y Marc lo aprueba.

### 4.3 Compras de los aldeanos
**Híbridas**: las cuentas siempre se simulan en el servidor. Si el jugador está cerca, los aldeanos hacen cola, miran y compran de verdad; si está lejos, la tienda vende igual en segundo plano.

### 4.4 Tienda
- **Sector con licencia**: solo vendes lo de tu sector. Ampliar de sector cuesta dinero.
- **Puesto alquilado** en la plaza al principio; luego, **local propio** en terreno comprado.
- **Almacén**: donde llega el género. **Mostrador**: vende directamente de lo que hay en el almacén (sin reponer a mano).
- **Pizarra de precios**: apuntas el precio de cada producto y al lado sale el de la lonja ("Pan: 3 · Lonja: 2").
- **Caja**: los aldeanos pagan en esmeraldas que se quedan en la caja de la tienda. Hay que llevarlas al banco (o que las lleve el recaudador).
- **Cerrar por vacaciones**: los gastos fijos siguen, pero la reputación no cae por tener la tienda vacía.

### 4.5 Banco
- **Cuenta**: ingresas y sacas esmeraldas en el mostrador del banquero; el saldo queda apuntado en tu libreta.
- **Domiciliaciones**: el banco paga solo los recibos (alquiler, impuesto del terreno, licencias, proveedores). Sin saldo: recibo impagado y recargo.
- **Sin intereses por ahorrar** (al menos en la v1).
- **Préstamo con y sin garantía**. Sin garantía: poco y caro. Con el terreno como garantía (hipoteca): más y más barato, pero el impago acaba en embargo. Lo prestado depende del historial, del tamaño de la aldea y de la garantía. **Cuota fija semanal** (7 días de juego).
- **Impago por escalones**: 1 cuota impagada, aviso y recargo; 2, baja el historial y los créditos encarecen; 3, embargo del local o del terreno hipotecado.
- **Registro de morosos compartido** entre todos los bancos. La información **viaja por mensajero con retraso según la distancia**: la aldea vecina se entera en días, una lejana en semanas.
- Aldeas pequeñas: un banco con malas condiciones. Aldeas grandes: varios bancos con condiciones distintas (fase 2).

### 4.6 Ayuntamiento
- **Vende el suelo** y cobra un **impuesto periódico** pequeño por él.
- Cobra impuestos y licencias a la **tesorería de la aldea** y la **reinvierte** en la aldea (murallas, farolas, festivales).
- Hace **encargos** (fase 2) y lleva el **tablón de noticias**.

### 4.7 Terreno
- **Compra más impuesto periódico** pequeño.
- Límites con **mojones**: un bloque en cada esquina.
- *Propuestas sin validar*: el mostrador solo funciona en suelo propio o alquilado; el suelo junto a la plaza es más caro (más clientes) y el de las afueras más barato (menos clientes); tamaño máximo de parcela; no se puede comprar suelo con casas de aldeanos.
- A revisar más adelante: que los aldeanos vendan sus parcelas (por ejemplo, en crisis o al mudarse).

### 4.8 Proveedores
- En la fase 1, **los productores de la propia aldea**. Lo que pueden vender depende de la aldea (cuántos productores, estación, malas cosechas). Comprarles da trabajo y dinero a la aldea.
- **Contrato** en papel y con sello (objeto): producto, cantidad diaria, duración. **Solo precio de mercado.** Se puede **rescindir con preaviso**.
- **Entrega** cada mañana en el almacén. Híbrida: si estás cerca ves llegar al carretero.
- **Pago** por domiciliación semanal. Sin saldo, deja de servir y entra en el registro de morosos.
- Cada productor tiene **fiabilidad**; el contrato lleva **indemnización** si falla.
- **Calidad** de los productos: más adelante.

### 4.9 Libro de caja
- Objeto: un libro de contabilidad con **una página por día** (al anochecer) y un **resumen semanal**.
- **Sin contable**: solo ingresos y gastos del día.
- **Con contable**: completo. Ventas por producto, gastos, género sobrante, dinero en caja y en banco, **lo que pidieron los clientes y no tenías**, **comentarios de clientes** ("se quejó del precio del pan") y el resumen semanal.
- Sin avisos en pantalla al anochecer: solo el libro.

### 4.10 Empleados
- **Fase 1, sencillos** (cumplen y ya): **dependiente** (atiende cuando no estás), **recaudador** (lleva la caja al banco cada pocos días; si el banco está lejos, lo pueden asaltar por el camino), **contable** (lleva el libro).
- **Fase 2, con carácter**: honrado, vago, ladrón (roba de la caja si le pagas poco; el contable puede maquillar cuentas).

### 4.11 En el mundo
- Banco, gestoría y ayuntamiento: **edificio pequeño generado** en las aldeas con su aldeano y su bloque de trabajo dentro, **y** el bloque de trabajo suelto para montarlo uno mismo (funciona en mundos ya empezados y en aldeas de otros mods).

## 5. Ideas aprobadas para más adelante

- **Encargos con plazo** de aldeanos y del ayuntamiento (fase 2).
- **Quiebra**: embargo del local, no del inventario; el banco recuerda (fase 2).
- **Rival NPC**: abre tienda si hay demanda sin cubrir (fase 3).
- **Marca con estandartes** (fase 3).
- **Tipos de negocio** con mecánica propia: panadería, herrería, taberna, mayorista (fase 4).
- **Vida de la aldea**: día de mercado semanal, rutinas con sentido (el granjero lleva el trigo al molino), la aldea mejora o se deteriora a la vista, migraciones de aldeas pobres a prósperas, oficios que nacen de la economía, clientes habituales.
- Calendario, estaciones, festivales y crisis que **avisan antes y se pueden superar**.

## 6. Preguntas abiertas
- Todas las **cifras**.
- Duración del año en días de juego.
- Interfaz de cada pantalla.
- Compatibilidad con otros mods: valor de objetos sin receta, recetas de máquinas.
- Qué hacer con el dinero cuando la empresa ya va bien.
- Otros loaders.
