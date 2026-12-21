# -*- coding: utf-8 -*-
"""
The guide book's texts (DESIGN.md 5) in es, ca and en, written once here and copied into the language files and
into docs/GUIA_TEXTOS.md for Marc to review. Run: python tools/guide_texts.py
Each %s is a figure the game fills in from the mod's settings (see client/GuideContent.java), in order.
"""
import collections
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LANG = os.path.join(ROOT, "neoforge", "src", "main", "resources", "assets", "busybusiness", "lang")

# key: (es, ca, en)
T = collections.OrderedDict()


def add(key, es, ca, en):
    T["busybusiness.guide." + key] = (es, ca, en)


T["item.busybusiness.guide_book"] = ("Guía del emprendedor", "Guia de l'emprenedor", "The Merchant's Guide")
add("given", "El gestor te da una guía nueva, sin cobrarte nada.",
    "El gestor et dona una guia nova, sense cobrar-te res.",
    "The clerk hands you a new guide, free of charge.")
add("index", "Índice", "Índex", "Contents")
add("how", "Cómo usar esta guía", "Com fer servir aquesta guia", "How to use this guide")
add("intro",
    "Esta guía explica cada trámite y cada palabra del oficio, en el orden en que se viven. Pulsa un capítulo del "
    "índice para ir a él, o busca una palabra en el glosario del final. Pasa las hojas con las flechas, la rueda o "
    "el teclado; el marcapáginas vuelve aquí. Las cifras son las de esta aldea hoy.",
    "Aquesta guia explica cada tràmit i cada paraula de l'ofici, en l'ordre en què es viuen. Prem un capítol de "
    "l'índex per anar-hi, o busca una paraula al glossari del final. Passa els fulls amb les fletxes, la roda o el "
    "teclat; el punt de llibre torna aquí. Les xifres són les d'aquest poble avui.",
    "This guide explains every procedure and every word of the trade, in the order you will meet them. Click a "
    "chapter in the contents to go to it, or look a word up in the glossary at the end. Turn the pages with the "
    "arrows, the mouse wheel or the keyboard; the bookmark brings you back here. The figures are this village's, "
    "as of today.")
add("glossary", "Glosario", "Glossari", "Glossary")

# ---- 1. Starting out
add("start.title", "Empezar", "Començar", "Starting out")
add("start.registry.title", "Darse de alta", "Donar-se d'alta", "Registering")
add("start.registry.text",
    "Todo empieza en la gestoría. El gestor apunta tu empresa con el nombre que elijas (de %s a %s letras, que no "
    "tenga otra) y el sector en que vas a trabajar. Desde ese momento la empresa existe y puede tener cuenta, "
    "tienda y empleados.",
    "Tot comença a la gestoria. El gestor apunta la teva empresa amb el nom que triïs (de %s a %s lletres, que no "
    "tingui cap altra) i el sector on treballaràs. Des d'aquell moment l'empresa existeix i pot tenir compte, "
    "botiga i empleats.",
    "Everything begins at the agency. The clerk writes your company down under the name you choose (%s to %s "
    "letters, not taken by another) and the sector you will trade in. From then on the company exists and may "
    "have an account, a shop and staff.")
add("start.sector.title", "Sector", "Sector", "Sector")
add("start.sector.text",
    "Lo que puedes vender: comida, herramientas o materiales. La tienda solo vende lo de los sectores con licencia. "
    "Añadir otro sector cuesta %s, que se pagan de la cuenta del banco.",
    "El que pots vendre: menjar, eines o materials. La botiga només ven el dels sectors amb llicència. Afegir un "
    "altre sector costa %s, que es paguen del compte del banc.",
    "What you may sell: food, tools or materials. The shop only sells goods from sectors you hold a licence for. "
    "Adding another sector costs %s, paid from your bank account.")
add("start.licence.title", "Licencia", "Llicència", "Licence")
add("start.licence.text",
    "El permiso para vender un sector. Cuesta %s a la semana y el banco la paga solo. Si un recibo queda sin pagar, "
    "la licencia se suspende y la tienda deja de vender ese sector hasta que se pague. El papel solo sirve para "
    "enseñarla: lo que vale está apuntado en la gestoría.",
    "El permís per vendre un sector. Costa %s a la setmana i el banc la paga sol. Si un rebut queda sense pagar, "
    "la llicència se suspèn i la botiga deixa de vendre aquell sector fins que es pagui. El paper només serveix "
    "per ensenyar-la: el que val és apuntat a la gestoria.",
    "Permission to sell a sector. It costs %s a week and the bank pays it for you. If a bill goes unpaid, the "
    "licence is suspended and the shop stops selling that sector until it is paid. The paper is only for showing: "
    "what counts is written down at the agency.")
add("start.grant.title", "Subvención", "Subvenció", "Grant")
add("start.grant.text",
    "Un regalo de la aldea a tu primera empresa: %s, que llegan a la cuenta al abrirla. A cambio, la tienda tiene "
    "que estar abierta al menos %s de los %s días siguientes. Si no, llega un recibo para devolverla.",
    "Un regal del poble a la teva primera empresa: %s, que arriben al compte quan l'obres. A canvi, la botiga ha "
    "d'estar oberta almenys %s dels %s dies següents. Si no, arriba un rebut per tornar-la.",
    "A gift from the village to your first company: %s, paid into the account when you open it. In return, the "
    "shop must stay open on at least %s of the next %s days. If not, a bill comes to pay it back.")
add("start.commission.title", "Comisión", "Comissió", "Commission")
add("start.commission.text",
    "Lo que cobra el gestor por tramitar por ti: alquilar un puesto, %s; comprar una parcela, el %s %% del precio; "
    "un contrato con un proveedor, el %s %% de su primera semana; contratar a un empleado, %s. Si no hay dinero "
    "para el trámite y la comisión, no se hace y no cuesta nada.",
    "El que cobra el gestor per tramitar per tu: llogar una parada, %s; comprar una parcel·la, el %s %% del preu; "
    "un contracte amb un proveïdor, el %s %% de la primera setmana; contractar un empleat, %s. Si no hi ha diners "
    "per al tràmit i la comissió, no es fa i no costa res.",
    "What the clerk charges for doing the paperwork for you: renting a stall, %s; buying a plot, %s %% of the "
    "price; a contract with a supplier, %s %% of its first week; hiring a worker, %s. If there is not enough money "
    "for the procedure and the commission, nothing is done and nothing is charged.")
add("start.letter.title", "Carta de presentación", "Carta de presentació", "Letter of introduction")
add("start.letter.text",
    "El gestor te la da al darte de alta, para el banco. Llévala al banquero cuando abras la cuenta: sin ella, las "
    "primeras %2$s semanas el banco solo presta el %1$s %% de lo normal, porque no te conoce.",
    "El gestor te la dona quan et dones d'alta, per al banc. Porta-la al banquer quan obris el compte: sense ella, "
    "les primeres %2$s setmanes el banc només presta el %1$s %% del normal, perquè no et coneix.",
    "The clerk gives it to you when you register, for the bank. Bring it to the banker when you open the account: "
    "without it, for the first %2$s weeks the bank lends only %1$s %% of the usual, as it does not know you.")
add("start.steps.title", "Hoja de trámites", "Full de tràmits", "List of procedures")
add("start.steps.text",
    "En la gestoría, la hoja con los pasos del primer día: darse de alta, abrir cuenta, conseguir local, firmar con "
    "un proveedor. Cada paso hecho se tacha. Al lado de cada uno, una pista de cómo hacerlo.",
    "A la gestoria, el full amb els passos del primer dia: donar-se d'alta, obrir compte, aconseguir local, signar "
    "amb un proveïdor. Cada pas fet es ratlla. Al costat de cadascun, una pista de com fer-ho.",
    "At the agency, the sheet with the first day's steps: register, open an account, get premises, sign with a "
    "supplier. Each step done is struck out. Next to each, a hint on how to do it.")
add("start.town_hall.title", "Aldea sin gestoría", "Poble sense gestoria", "A village without an agency")
add("start.town_hall.text",
    "Donde no hay gestor, el alcalde hace los trámites. Es más lento y más caro: cada trámite tarda %s días y la "
    "comisión es un %s %% más alta. Tampoco da carta de presentación.",
    "On no hi ha gestor, l'alcalde fa els tràmits. És més lent i més car: cada tràmit triga %s dies i la comissió "
    "és un %s %% més alta. Tampoc dona carta de presentació.",
    "Where there is no clerk, the mayor does the paperwork. It is slower and dearer: each procedure takes %s days "
    "and the commission is %s %% higher. Nor does he write a letter of introduction.")

# ---- 2. The bank
add("bank.title", "El banco", "El banc", "The bank")
add("bank.account.title", "Cuenta", "Compte", "Account")
add("bank.account.text",
    "La cuenta es de la empresa, no tuya: hay que darse de alta antes. Al abrirla llega la subvención y empiezan "
    "los recibos de las licencias. El banco no paga intereses por ahorrar.",
    "El compte és de l'empresa, no teu: cal donar-se d'alta abans. Quan l'obres arriba la subvenció i comencen els "
    "rebuts de les llicències. El banc no paga interessos per estalviar.",
    "The account belongs to the company, not to you: register first. When it is opened the grant arrives and the "
    "licence bills begin. The bank pays no interest on savings.")
add("bank.bankbook.title", "Libreta", "Llibreta", "Bankbook")
add("bank.bankbook.text",
    "El banquero te la da al abrir la cuenta. Ábrela donde estés para ver el saldo, el préstamo, los recibos y los "
    "movimientos. Si la pierdes, te da otra por %s; la vieja queda anulada.",
    "El banquer te la dona quan obres el compte. Obre-la on siguis per veure el saldo, el préstec, els rebuts i "
    "els moviments. Si la perds, te'n dona una altra per %s; la vella queda anul·lada.",
    "The banker gives it to you when the account is opened. Open it anywhere to see the balance, the loan, the "
    "bills and the entries. If you lose it, he gives you another for %s; the old one is void.")
add("bank.deposit.title", "Ingresar y sacar", "Ingressar i treure", "Paying in and drawing out")
add("bank.deposit.text",
    "Las esmeraldas de la caja de la tienda no están en el banco: hay que llevarlas. En la mesa del banquero "
    "ingresas las de tu inventario y sacas esmeraldas enteras; los céntimos se quedan en la cuenta.",
    "Les maragdes de la caixa de la botiga no són al banc: cal portar-les. A la taula del banquer ingresses les "
    "del teu inventari i en treus de senceres; els cèntims es queden al compte.",
    "The emeralds in the shop's till are not in the bank: you must take them there. At the banker's desk you pay "
    "in those in your inventory and draw out whole emeralds; the cents stay in the account.")
add("bank.debit.title", "Recibo domiciliado", "Rebut domiciliat", "Direct debit")
add("bank.debit.text",
    "Lo que el banco paga solo cada semana: alquiler, impuesto, licencias, proveedores, sueldos y la cuota del "
    "préstamo. Se cobran al amanecer, del más antiguo al más nuevo, enteros o nada. Nunca se cobran de la caja de "
    "la tienda.",
    "El que el banc paga sol cada setmana: lloguer, impost, llicències, proveïdors, sous i la quota del préstec. "
    "Es cobren a l'alba, del més antic al més nou, sencers o res. Mai no es cobren de la caixa de la botiga.",
    "What the bank pays by itself each week: rent, tax, licences, suppliers, wages and the loan instalment. They "
    "are taken at dawn, oldest first, in full or not at all. They are never taken from the shop's till.")
add("bank.late_fee.title", "Recargo", "Recàrrec", "Late fee")
add("bank.late_fee.text",
    "Si no hay saldo para un recibo, queda impagado y se le suma un %s %% (como poco, %s). El banco lo intenta "
    "cada mañana durante %s días; después falla, y quien cobraba decide qué hace.",
    "Si no hi ha saldo per a un rebut, queda impagat i se li suma un %s %% (com a mínim, %s). El banc ho intenta "
    "cada matí durant %s dies; després falla, i qui cobrava decideix què fa.",
    "If there is no money for a bill, it goes unpaid and %s %% is added (at least %s). The bank tries again every "
    "morning for %s days; then it fails, and whoever was owed decides what to do.")
add("bank.loan.title", "Préstamo", "Préstec", "Loan")
add("bank.loan.text",
    "Dinero que el banco te adelanta y se devuelve por semanas. Sin garantía presta poco (unos %s por aldeano de "
    "la aldea), con un %s %% de interés y como mucho a %s semanas. Se puede devolver antes, pagando lo que queda.",
    "Diners que el banc t'avança i es tornen per setmanes. Sense garantia presta poc (uns %s per vilatà del "
    "poble), amb un %s %% d'interès i com a molt a %s setmanes. Es pot tornar abans, pagant el que queda.",
    "Money the bank advances you, paid back week by week. Without security it lends little (about %s for each "
    "villager in the village), at %s %% interest and over %s weeks at most. You may pay it off early.")
add("bank.installment.title", "Cuota", "Quota", "Instalment")
add("bank.installment.text",
    "Lo que se paga cada semana de un préstamo: lo prestado más el interés, a partes iguales. Es un recibo "
    "domiciliado más.",
    "El que es paga cada setmana d'un préstec: el que s'ha prestat més l'interès, a parts iguals. És un rebut "
    "domiciliat més.",
    "What is paid each week on a loan: the sum lent plus interest, in equal parts. It is one more direct debit.")
add("bank.mortgage.title", "Hipoteca", "Hipoteca", "Mortgage")
add("bank.mortgage.text",
    "Un préstamo con tu parcela como garantía: presta hasta el %s %% de lo que vale, al %s %% y hasta %s semanas. "
    "Más y más barato, pero si no pagas, el banco se queda la parcela.",
    "Un préstec amb la teva parcel·la com a garantia: presta fins al %s %% del que val, al %s %% i fins a %s "
    "setmanes. Més i més barat, però si no pagues, el banc es queda la parcel·la.",
    "A loan secured on your plot: it lends up to %s %% of its value, at %s %% and over %s weeks at most. More and "
    "cheaper, but if you do not pay, the bank takes the plot.")
add("bank.rating.title", "Confianza", "Confiança", "Standing")
add("bank.rating.text",
    "Lo que el banco piensa de ti: buena, normal, mala o moroso, en esmeraldas en su mesa. Con buena presta más y "
    "más barato; con mala, menos y más caro. Sube un escalón cada %s cuotas seguidas pagadas el día que tocan.",
    "El que el banc pensa de tu: bona, normal, dolenta o morós, en maragdes a la seva taula. Amb bona presta més i "
    "més barat; amb dolenta, menys i més car. Puja un esglaó cada %s quotes seguides pagades el dia que toca.",
    "What the bank thinks of you: good, fair, poor or defaulter, shown in emeralds on its desk. Good standing "
    "borrows more and cheaper; poor, less and dearer. It goes up a step every %s instalments in a row paid on time.")
add("bank.defaulters.title", "Registro de morosos", "Registre de morosos", "Defaulters' register")
add("bank.defaulters.text",
    "Una lista que comparten todos los bancos. La noticia viaja por mensajero: cada banco se entera un día más "
    "tarde por cada %s bloques. Se sale %s días después de no deber nada atrasado.",
    "Una llista que comparteixen tots els bancs. La notícia viatja per missatger: cada banc se n'assabenta un dia "
    "més tard per cada %s blocs. Se'n surt %s dies després de no deure res endarrerit.",
    "A list shared by every bank. The news travels by messenger: each bank hears of it one day later for every %s "
    "blocks. You come off it %s days after owing nothing overdue.")
add("bank.seizure.title", "Embargo", "Embargament", "Seizure")
add("bank.seizure.text",
    "Lo que pasa si no pagas las cuotas. Con %s pendiente, aviso y recargo; con %s, la confianza baja a mala y "
    "entras en el registro de morosos; con %s, el banco se queda la garantía, o tu local si no había.",
    "El que passa si no pagues les quotes. Amb %s pendent, avís i recàrrec; amb %s, la confiança baixa a dolenta i "
    "entres al registre de morosos; amb %s, el banc es queda la garantia, o el teu local si no n'hi havia.",
    "What happens if you do not pay the instalments. With %s owing, a warning and a fee; with %s, your standing "
    "falls to poor and you go on the defaulters' register; with %s, the bank takes the security, or your premises "
    "if there was none.")

# ---- 3. The shop
add("shop.title", "La tienda", "La botiga", "The shop")
add("shop.counter.title", "Mostrador", "Taulell", "Counter")
add("shop.counter.text",
    "Donde nace la tienda: al colocarlo, es tuya. Vende sola de lo que hay en el almacén, sin reponer a mano. En él "
    "lees el ticket de ayer, cómo va el local y el libro de caja.",
    "On neix la botiga: quan el col·loques, és teva. Ven sol del que hi ha al magatzem, sense reposar a mà. Hi "
    "llegeixes el tiquet d'ahir, com va el local i el llibre de caixa.",
    "Where the shop is born: once placed, it is yours. It sells by itself from the storeroom, with no restocking "
    "by hand. There you read yesterday's receipt, how the premises are doing and the cash book.")
add("shop.storeroom.title", "Almacén", "Magatzem", "Storeroom")
add("shop.storeroom.text",
    "Un cofre de la tienda, a 8 bloques del mostrador como mucho. Lo que hay dentro es el género. Los proveedores "
    "entregan aquí por la mañana, y se vende primero lo de los primeros huecos.",
    "Un cofre de la botiga, a 8 blocs del taulell com a molt. El que hi ha dins és el gènere. Els proveïdors hi "
    "lliuren al matí, i es ven primer el dels primers forats.",
    "A chest belonging to the shop, at most 8 blocks from the counter. What is inside is the stock. Suppliers "
    "deliver here in the morning, and the first slots are sold first.")
add("shop.expiry.title", "Caducidad", "Caducitat", "Shelf life")
add("shop.expiry.text",
    "Hay género que se echa a perder: el pan dura %s días. Se vende primero lo más viejo y lo caducado se tira al "
    "anochecer. En el almacén, un punto verde, amarillo o rojo dice cuánto le queda a cada montón.",
    "Hi ha gènere que es fa malbé: el pa dura %s dies. Es ven primer el més vell i el caducat es llença al vespre. "
    "Al magatzem, un punt verd, groc o vermell diu quant li queda a cada pila.",
    "Some goods go bad: bread keeps %s days. The oldest is sold first and what has gone off is thrown out at "
    "nightfall. In the storeroom a green, yellow or red dot tells how long each stack has left.")
add("shop.till.title", "Caja", "Caixa", "Till")
add("shop.till.text",
    "Donde se quedan las esmeraldas de las ventas. No están en el banco: sácalas y llévalas tú, o contrata a un "
    "recaudador.",
    "On es queden les maragdes de les vendes. No són al banc: treu-les i porta-les tu, o contracta un recaptador. "
    "",
    "Where the emeralds from sales are kept. They are not in the bank: take them there yourself, or hire a "
    "collector.")
add("shop.board.title", "Pizarra de precios", "Pissarra de preus", "Price board")
add("shop.board.text",
    "Donde apuntas qué vendes y a qué precio. Al lado sale el precio de la lonja, con una flecha si el tuyo está "
    "por encima o por debajo. Los aldeanos también la miran.",
    "On apuntes què vens i a quin preu. Al costat surt el preu de la llotja, amb una fletxa si el teu és per sobre "
    "o per sota. Els vilatans també la miren.",
    "Where you write what you sell and at what price. Next to it is the exchange price, with an arrow if yours is "
    "above or below. Villagers read it too.")
add("shop.lonja.title", "Lonja", "Llotja", "Exchange price")
add("shop.lonja.text",
    "El precio de referencia de cada producto en la aldea, que cambia cada día con lo que se vende. Sirve para "
    "saber si tu precio es justo.",
    "El preu de referència de cada producte al poble, que canvia cada dia amb el que es ven. Serveix per saber si "
    "el teu preu és just.",
    "The village's reference price for each good, changing every day with what is sold. It tells you whether your "
    "price is fair.")
add("shop.fair_price.title", "Precio justo", "Preu just", "Fair price")
add("shop.fair_price.text",
    "El mayor entre la lonja y lo que vale el producto. Hasta %s de ese precio es un trato justo y el cliente se "
    "va contento; hasta %s, caro; por encima, un abuso que no olvida.",
    "El més alt entre la llotja i el que val el producte. Fins a %s d'aquest preu és un tracte just i el client "
    "se'n va content; fins a %s, car; per sobre, un abús que no oblida.",
    "The higher of the exchange price and what the good is worth. Up to %s of that price is a fair deal and the "
    "customer leaves happy; up to %s, dear; above, an abuse he will not forget.")
add("shop.reputation.title", "Reputación", "Reputació", "Reputation")
add("shop.reputation.text",
    "Lo que la aldea piensa de tu tienda. Sube con los tratos justos y baja con los abusos, con el género agotado "
    "y con los clientes que se van sin comprar por caro. Con mala reputación, dejan de venir.",
    "El que el poble pensa de la teva botiga. Puja amb els tractes justos i baixa amb els abusos, amb el gènere "
    "esgotat i amb els clients que se'n van sense comprar perquè és car. Amb mala reputació, deixen de venir.",
    "What the village thinks of your shop. It rises with fair deals and falls with abuses, with empty shelves and "
    "with customers who leave without buying because it is too dear. With a bad name, they stop coming.")
add("shop.customers.title", "Clientes", "Clients", "Customers")
add("shop.customers.text",
    "Los aldeanos distintos que pasaron por la tienda en el día, compraran o no. Salen en el ticket de ayer y en "
    "el libro de caja.",
    "Els vilatans diferents que van passar per la botiga durant el dia, compressin o no. Surten al tiquet d'ahir i "
    "al llibre de caixa.",
    "The different villagers who came by the shop during the day, whether they bought or not. They appear on "
    "yesterday's receipt and in the cash book.")
add("shop.presence.title", "Presencia", "Presència", "Attendance")
add("shop.presence.text",
    "El rato del día que pasas junto al mostrador. Sin dependiente, la tienda solo vende mientras estás tú; con "
    "dependiente, abre todo el día.",
    "L'estona del dia que passes al costat del taulell. Sense dependent, la botiga només ven mentre hi ets tu; amb "
    "dependent, obre tot el dia.",
    "The share of the day you spend by the counter. Without a shop assistant, the shop only sells while you are "
    "there; with one, it is open all day.")

# ---- 4. Suppliers
add("supply.title", "Proveedores", "Proveïdors", "Suppliers")
add("supply.contract.title", "Contrato de suministro", "Contracte de subministrament", "Supply contract")
add("supply.contract.text",
    "Un trato con un aldeano que produce algo de tu sector: producto, cantidad al día y semanas, a precio de "
    "mercado. Se firma en la gestoría, que te da una copia en papel. Perder la copia no cambia nada.",
    "Un tracte amb un vilatà que produeix alguna cosa del teu sector: producte, quantitat al dia i setmanes, a "
    "preu de mercat. Se signa a la gestoria, que te'n dona una còpia en paper. Perdre la còpia no canvia res.",
    "An agreement with a villager who produces something in your sector: good, amount a day and weeks, at market "
    "price. It is signed at the agency, which gives you a paper copy. Losing the copy changes nothing.")
add("supply.delivery.title", "Entrega", "Lliurament", "Delivery")
add("supply.delivery.text",
    "Cada mañana, después de que el banco cobre, el proveedor deja en el almacén lo de ese día. Se paga por "
    "semanas, con un recibo domiciliado.",
    "Cada matí, després que el banc cobri, el proveïdor deixa al magatzem el d'aquell dia. Es paga per setmanes, "
    "amb un rebut domiciliat.",
    "Every morning, after the bank has taken its bills, the supplier leaves that day's goods in the storeroom. It "
    "is paid weekly by direct debit.")
add("supply.full_storeroom.title", "Almacén lleno", "Magatzem ple", "Full storeroom")
add("supply.full_storeroom.text",
    "Lo que no cabe no se entrega, no se cobra y no se indemniza. El mostrador te avisa.",
    "El que no hi cap no es lliura, no es cobra i no s'indemnitza. El taulell t'avisa.",
    "What does not fit is not delivered, not charged and not compensated. The counter tells you.")
add("supply.reliability.title", "Fiabilidad e indemnización", "Fiabilitat i indemnització",
    "Reliability and compensation")
add("supply.reliability.text",
    "Cada proveedor cumple entre el %s y el %s %% de los días. El día que falla no entrega y te indemniza con el "
    "%s %% de lo que no trajo, descontado del siguiente recibo.",
    "Cada proveïdor compleix entre el %s i el %s %% dels dies. El dia que falla no lliura i t'indemnitza amb el "
    "%s %% del que no ha portat, descomptat del rebut següent.",
    "Each supplier keeps his word on %s to %s %% of days. On a day he fails he delivers nothing and pays you %s %% "
    "of what he did not bring, taken off the next bill.")
add("supply.notice.title", "Preaviso", "Preavís", "Notice")
add("supply.notice.text",
    "Para romper un contrato, se avisa en la gestoría con %s días de antelación y sin coste. Así una subida de "
    "precios es una decisión, no una trampa. El proveedor solo puede romperlo si no le pagas.",
    "Per trencar un contracte, s'avisa a la gestoria amb %s dies d'antelació i sense cost. Així una pujada de "
    "preus és una decisió, no una trampa. El proveïdor només el pot trencar si no li pagues.",
    "To end a contract, give notice at the agency %s days ahead, at no cost. That way a rise in prices is a "
    "choice, not a trap. The supplier can only end it if you do not pay him.")
add("supply.default.title", "Impago al proveedor", "Impagament al proveïdor", "Not paying a supplier")
add("supply.default.text",
    "Si su recibo queda impagado, deja de servir hasta cobrar. Si falla del todo, rompe el contrato, te apunta en "
    "el registro de morosos y no vuelve a firmar contigo hasta cobrar. Se sale del registro %s días después de "
    "pagar.",
    "Si el seu rebut queda impagat, deixa de servir fins a cobrar. Si falla del tot, trenca el contracte, t'apunta "
    "al registre de morosos i no torna a signar amb tu fins a cobrar. Se'n surt %s dies després de pagar.",
    "If his bill goes unpaid, he stops delivering until he is paid. If it fails altogether, he ends the contract, "
    "puts you on the defaulters' register and will not sign with you again until paid. You come off the register "
    "%s days after paying.")

# ---- 5. Town hall and land
add("land.title", "Ayuntamiento y terreno", "Ajuntament i terreny", "Town hall and land")
add("land.stall.title", "Puesto", "Parada", "Stall")
add("land.stall.text",
    "Un hueco alquilado en la plaza, donde pones tu mostrador. Cuesta %s a la semana. Es la forma más barata de "
    "empezar. Si un recibo del alquiler falla, lo pierdes.",
    "Un espai llogat a la plaça, on poses el teu taulell. Costa %s a la setmana. És la manera més barata de "
    "començar. Si un rebut del lloguer falla, el perds.",
    "A rented spot in the square, where you put your counter. It costs %s a week. It is the cheapest way to start. "
    "If a rent bill fails, you lose it.")
add("land.plot.title", "Parcela", "Parcel·la", "Plot")
add("land.plot.text",
    "Terreno tuyo, comprado al ayuntamiento, para construir tu local. Cada lado mide de %s a %s bloques y se marca "
    "con mojones en las esquinas. Dentro no puede haber camas ni bloques de trabajo de los aldeanos.",
    "Terreny teu, comprat a l'ajuntament, per construir el teu local. Cada costat fa de %s a %s blocs i es marca "
    "amb fites a les cantonades. A dins no hi pot haver llits ni blocs de feina dels vilatans.",
    "Land of your own, bought from the town hall, to build your premises on. Each side is %s to %s blocks long, "
    "marked with boundary stones at the corners. No villager's bed or workstation may be inside.")
add("land.zones.title", "Zonas", "Zones", "Zones")
add("land.zones.text",
    "El precio depende de lo cerca que esté de la campana. Centro, hasta %s bloques: %s por bloque y llegan todos "
    "los clientes. Barrio, hasta %s: %s por bloque y el %s %%. Afueras: %s por bloque y el %s %%. En aldeas "
    "grandes todo es más caro.",
    "El preu depèn de com de prop és de la campana. Centre, fins a %s blocs: %s per bloc i hi arriben tots els "
    "clients. Barri, fins a %s: %s per bloc i el %s %%. Afores: %s per bloc i el %s %%. Als pobles grans tot és "
    "més car.",
    "The price depends on how near the bell it is. Centre, up to %s blocks: %s a block and every customer comes. "
    "Quarter, up to %s: %s a block and %s %% of them. Outskirts: %s a block and %s %%. In big villages everything "
    "costs more.")
add("land.stones.title", "Mojones", "Fites", "Boundary stones")
add("land.stones.text",
    "Las piedras que marcan las esquinas de una parcela. Con uno en la mano, el terreno se dibuja en el suelo: "
    "verde si el alcalde lo vende, rojo si no, con una columna roja sobre lo que estorba.",
    "Les pedres que marquen les cantonades d'una parcel·la. Amb una a la mà, el terreny es dibuixa a terra: verd "
    "si l'alcalde el ven, vermell si no, amb una columna vermella damunt del que fa nosa.",
    "The stones that mark a plot's corners. With one in your hand, the land is drawn on the ground: green if the "
    "mayor will sell it, red if not, with a red column over whatever is in the way.")
add("land.tax.title", "Impuesto del terreno", "Impost del terreny", "Land tax")
add("land.tax.text",
    "Lo que paga cada semana quien tiene una parcela: el %s %% de lo que costó. Lo cobra el ayuntamiento por el "
    "banco.",
    "El que paga cada setmana qui té una parcel·la: el %s %% del que va costar. El cobra l'ajuntament pel banc.",
    "What a plot's owner pays every week: %s %% of what it cost. The town hall collects it through the bank.")
add("land.treasury.title", "Tesorería", "Tresoreria", "Treasury")
add("land.treasury.text",
    "El dinero de la aldea, que guarda el alcalde. Ahí van los alquileres, los impuestos y las licencias, y de ahí "
    "sale la subvención.",
    "Els diners del poble, que guarda l'alcalde. Hi van els lloguers, els impostos i les llicències, i en surt la "
    "subvenció.",
    "The village's money, kept by the mayor. Rents, taxes and licences go into it, and the grant comes out of it. A "
    "")
add("land.default.title", "Impago al ayuntamiento", "Impagament a l'ajuntament", "Not paying the town hall")
add("land.default.text",
    "El puesto se pierde al primer recibo que falla. La parcela va por escalones: aviso, registro de morosos y, al "
    "tercero, el ayuntamiento se la queda. Con deudas con el ayuntamiento no se puede comprar ni alquilar.",
    "La parada es perd al primer rebut que falla. La parcel·la va per esglaons: avís, registre de morosos i, al "
    "tercer, l'ajuntament se la queda. Amb deutes amb l'ajuntament no es pot comprar ni llogar.",
    "A stall is lost at the first bill that fails. A plot goes step by step: a warning, the defaulters' register "
    "and, at the third, the town hall takes it back. While you owe the town hall you cannot buy or rent.")

# ---- 6. Staff
add("staff.title", "Empleados", "Empleats", "Staff")
add("staff.hiring.title", "Contratar", "Contractar", "Hiring")
add("staff.hiring.text",
    "En la gestoría, marcapáginas Personal. Solo se contrata a aldeanos sin oficio, que no cogen uno mientras "
    "trabajan para ti y llevan su puesto encima de la cabeza. La comisión es de %s.",
    "A la gestoria, punt de llibre Personal. Només es contracta vilatans sense ofici, que no n'agafen cap mentre "
    "treballen per a tu i porten el càrrec damunt del cap. La comissió és de %s.",
    "At the agency, under the Staff bookmark. Only villagers without a trade can be hired; they take none while "
    "they work for you and wear their post above their head. The commission is %s.")
add("staff.assistant.title", "Dependiente", "Dependent", "Shop assistant")
add("staff.assistant.text",
    "Atiende el mostrador por ti: con él, la tienda abre todo el día aunque no estés. Cobra %s al día.",
    "Atén el taulell per tu: amb ell, la botiga obre tot el dia encara que no hi siguis. Cobra %s al dia.",
    "Minds the counter for you: with him, the shop is open all day even when you are away. Paid %s a day.")
add("staff.collector.title", "Recaudador", "Recaptador", "Collector")
add("staff.collector.text",
    "Lleva la caja al banco por ti. Cobra %s por viaje y va cada %s días (puedes ponerle hasta %s). Si el banco "
    "está a más de %s bloques, lo pueden asaltar por el camino: como mucho, %s viajes de cada cien. Sin mesa del "
    "banquero en la aldea, no va.",
    "Porta la caixa al banc per tu. Cobra %s per viatge i hi va cada %s dies (li pots posar fins a %s). Si el banc "
    "és a més de %s blocs, el poden assaltar pel camí: com a molt, %s viatges de cada cent. Sense taula del banquer "
    "al poble, no hi va.",
    "Takes the till to the bank for you. Paid %s a trip; goes every %s days (you may set up to %s). If the bank is "
    "more than %s blocks away he may be robbed on the way: at most %s trips in a hundred. With no "
    "banker's desk in the village, he does not go.")
add("staff.accountant.title", "Contable", "Comptable", "Accountant")
add("staff.accountant.text",
    "Lleva el libro de caja completo: ventas por producto, lo que pidieron y no tenías, comentarios de los "
    "clientes y el resumen semanal. Cobra %s al día.",
    "Porta el llibre de caixa complet: vendes per producte, el que van demanar i no tenies, comentaris dels "
    "clients i el resum setmanal. Cobra %s al dia.",
    "Keeps the full cash book: sales by good, what was asked for and you did not have, customers' remarks and the "
    "weekly summary. Paid %s a day.")
add("staff.wages.title", "Sueldos", "Sous", "Wages")
add("staff.wages.text",
    "Se pagan cada %s días por el banco. Si el recibo falla, el empleado se va sin cobrar, y el libro lo apunta.",
    "Es paguen cada %s dies pel banc. Si el rebut falla, l'empleat se'n va sense cobrar, i el llibre ho apunta.",
    "Paid every %s days through the bank. If the bill fails, the worker leaves unpaid, and the book notes it.")

# ---- 7. The cash book
add("book.title", "El libro de caja", "El llibre de caixa", "The cash book")
add("book.day.title", "Página del día", "Pàgina del dia", "The day's page")
add("book.day.text",
    "Cada noche se escribe una página: lo que entró y lo que salió ese día, cada gasto con su concepto y el "
    "resultado. Apunta el dinero el día que se mueve, así que el día de un recibo semanal puede salir en negativo "
    "aunque la semana vaya bien. Llevar esmeraldas al banco no es un ingreso: va aparte.",
    "Cada nit s'escriu una pàgina: el que va entrar i el que va sortir aquell dia, cada despesa amb el seu concepte "
    "i el resultat. Apunta els diners el dia que es mouen, així que el dia d'un rebut setmanal pot sortir en "
    "negatiu encara que la setmana vagi bé. Portar maragdes al banc no és un ingrés: va a part.",
    "Each night a page is written: what came in and what went out that day, every expense with its entry and the "
    "result. It writes money down on the day it moves, so the day of a weekly bill may show a loss in a good week. "
    "Taking emeralds to the bank is not income: it goes apart.")
add("book.accountant.title", "Con contable", "Amb comptable", "With an accountant")
add("book.accountant.text",
    "Sin contable, la página solo dice ingresos y gastos. Con contable sale entera: ventas por producto con la "
    "lonja, género recibido y echado a perder, lo que pidieron y no se llevaron, los comentarios de los clientes y "
    "los avisos.",
    "Sense comptable, la pàgina només diu ingressos i despeses. Amb comptable surt sencera: vendes per producte "
    "amb la llotja, gènere rebut i fet malbé, el que van demanar i no es van endur, els comentaris dels clients i "
    "els avisos.",
    "Without an accountant the page only gives income and expenses. With one it comes out whole: sales by good "
    "against the exchange price, goods received and gone bad, what was asked for and not taken, customers' "
    "remarks and notices.")
add("book.week.title", "Resumen semanal", "Resum setmanal", "Weekly summary")
add("book.week.text",
    "Cada siete días, una página que suma la semana: lo ganado, lo gastado, la cuota, los impuestos y si la "
    "empresa gana o pierde. Es la página que hay que leer.",
    "Cada set dies, una pàgina que suma la setmana: el que s'ha guanyat, el que s'ha gastat, la quota, els "
    "impostos i si l'empresa guanya o perd. És la pàgina que cal llegir.",
    "Every seven days, a page adding up the week: earnings, spending, the instalment, taxes and whether the "
    "company is making or losing money. It is the page to read.")


# ---- 8. The magnifier
add("lens.title", "La lupa", "La lupa", "The magnifier")
add("lens.magnifier.title", "Lupa", "Lupa", "Magnifier")
add("lens.magnifier.text",
    "La vende el viejo del quiosco, en las aldeas que tienen uno, por %s esmeraldas. Con ella en la mano, mira a un "
    "aldeano, tu mostrador, tu almacén, una productora o al carretero: sale una ficha con lo que normalmente no se "
    "ve. Los vecinos cercanos que son clientes habituales, desconfían o te boicotean llevan una carita.",
    "La ven el vell del quiosc, als pobles que en tenen un, per %s maragdes. Amb ella a la mà, mira un vilatà, el "
    "teu taulell, el teu magatzem, una productora o el carreter: surt una fitxa amb el que normalment no es veu. Els "
    "veïns propers que són clients habituals, desconfien o et boicotegen porten una careta.",
    "The old man at the kiosk sells it, in villages that have one, for %s emeralds. With it in your hand, look at a "
    "villager, your counter, your storeroom, a producer or the carter: a card shows what is normally hidden. "
    "Villagers near by who are regulars, wary of you or boycotting you wear a little face.")
add("lens.link.title", "Línea verde", "Línia verda", "Green line")
add("lens.link.text",
    "Con la lupa en la otra mano, usa un almacén: una línea verde lo une a su mostrador durante unos segundos. Desde "
    "el mostrador, enseña todos sus almacenes.",
    "Amb la lupa a l'altra mà, fes servir un magatzem: una línia verda l'uneix al seu taulell durant uns segons. Des "
    "del taulell, ensenya tots els seus magatzems.",
    "With the magnifier in your other hand, use a storeroom: a green line joins it to its counter for a few seconds. "
    "From the counter, it shows all its storerooms.")
add("lens.overview.title", "Resumen de la aldea", "Resum del poble", "Village at a glance")
add("lens.overview.text",
    "Con la lupa en la mano, pulsa %s: el plano de la aldea, su tesorería, lo que lleva de media cada vecino, los "
    "precios de la lonja (y si ayer subieron o bajaron) y lo que sobra y falta. Lo que falta es lo primero que "
    "comprarían.",
    "Amb la lupa a la mà, prem %s: el plànol del poble, la seva tresoreria, el que porta de mitjana cada veí, els "
    "preus de la llotja (i si ahir van pujar o baixar) i el que sobra i falta. El que falta és el primer que comprarien.",
    "With the magnifier in your hand, press %s: the village's map, its treasury, what a villager carries on average, "
    "the exchange prices (and whether they rose or fell yesterday) and what there is too much or too little of. "
    "What is lacking is what they would buy first.")
add("lens.diary.title", "Seguir a un aldeano", "Seguir un vilatà", "Following a villager")
add("lens.diary.text",
    "Agáchate y usa la lupa sobre un aldeano, o haz clic en su casa en el plano. Hasta el amanecer se apunta en un "
    "diario todo lo que entra y sale de su bolsa, y cuándo se va de tu tienda sin comprar y por qué. Solo se sigue a "
    "uno a la vez.",
    "Ajup-te i fes servir la lupa sobre un vilatà, o fes clic a casa seva al plànol. Fins a l'alba s'apunta en un "
    "diari tot el que entra i surt de la seva bossa, i quan se'n va de la teva botiga sense comprar i per què. "
    "Només se'n segueix un alhora.",
    "Crouch and use the magnifier on a villager, or click their house on the map. Until dawn, a diary writes down "
    "everything that enters and leaves their purse, and when they leave your shop without buying and why. You can "
    "only follow one at a time.")


def main():
    for i, f in enumerate(["es_es", "ca_es", "en_us"]):
        p = os.path.join(LANG, f + ".json")
        with open(p, encoding="utf-8") as fh:
            d = json.load(fh, object_pairs_hook=collections.OrderedDict)
        for k, v in T.items():
            d[k] = v[i]
        with open(p, "w", encoding="utf-8") as fh:
            fh.write(json.dumps(d, ensure_ascii=False, indent=2) + "\n")
        print(f, len(d))
    # The texts for Marc to review, in Spanish, with the figures as the game fills them in today.
    out = ["# Textos de la guía del emprendedor", "",
           "Generado por `tools/guide_texts.py` (ahí se cambian, en es, ca y en). Cada `%s` es una cifra que el "
           "juego rellena con los ajustes del mod al abrir el libro. Para revisar: tono, exactitud y lo que falte.",
           ""]
    for k, v in T.items():
        if k.endswith(".title") and k.count(".") == 3:
            out += ["", "## " + v[0], ""]
        elif k.endswith(".title"):
            out += ["**" + v[0] + "**"]
        elif k.endswith(".text"):
            out += [v[0], ""]
    with open(os.path.join(ROOT, "docs", "GUIA_TEXTOS.md"), "w", encoding="utf-8") as fh:
        fh.write("\n".join(out) + "\n")


if __name__ == "__main__":
    main()
