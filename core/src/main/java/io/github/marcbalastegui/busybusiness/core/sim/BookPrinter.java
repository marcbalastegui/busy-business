package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.cashbook.BookLine;
import io.github.marcbalastegui.busybusiness.core.cashbook.DayPage;
import io.github.marcbalastegui.busybusiness.core.cashbook.ShopSection;
import io.github.marcbalastegui.busybusiness.core.cashbook.WeekSummary;
import io.github.marcbalastegui.busybusiness.core.econ.Money;

import java.util.Map;

/**
 * Prints cash book pages in Spanish for the simulator, so Marc can read them. Only a developer tool:
 * the game will show the book with its own translations (es, ca, en).
 */
final class BookPrinter {
    private BookPrinter() {}

    private static final Map<String, String> GOODS = Map.ofEntries(
            Map.entry("minecraft:bread", "pan"), Map.entry("minecraft:wheat_seeds", "semillas"),
            Map.entry("minecraft:iron_hoe", "azadas"), Map.entry("minecraft:shears", "tijeras"),
            Map.entry("minecraft:coal", "carbón"), Map.entry("minecraft:iron_ingot", "hierro"),
            Map.entry("minecraft:paper", "papel"), Map.entry("minecraft:ink_sac", "tinta"),
            Map.entry("minecraft:carrot", "zanahorias"), Map.entry("minecraft:potato", "patatas"),
            Map.entry("minecraft:wheat", "trigo"), Map.entry("minecraft:cobblestone", "piedra"));

    private static final Map<String, String> PROFESSIONS = Map.of(
            "minecraft:farmer", "granjero", "minecraft:toolsmith", "herrero", "minecraft:armorer", "armero",
            "minecraft:shepherd", "pastor", "minecraft:librarian", "bibliotecario", "minecraft:nitwit", "aldeano");

    static String good(String id) { return GOODS.getOrDefault(id, id); }

    static String concept(Concept c) {
        var a = c.args();
        return switch (c.key()) {
            case "bank.entry.rent" -> "Alquiler";
            case "bank.entry.installment" -> "Cuota del préstamo " + a.get(0) + "/" + a.get(1);
            case "bank.entry.late_fee" -> "Recargo por pagar tarde (" + concept(Concept.of(a.get(0))) + ")";
            case "bank.entry.deposit" -> "Ingreso en el banco";
            case "bank.entry.withdrawal" -> "Retirada del banco";
            case "bank.entry.loan_granted" -> "Préstamo recibido";
            case "bank.entry.loan_repaid_early" -> "Devolución anticipada del préstamo";
            case "supply.entry.bill" -> "Proveedor (" + good(a.get(0)) + ")";
            case "staff.entry.wage" -> "Sueldo: " + switch (a.get(0)) {
                case "shop_assistant" -> "dependiente";
                case "collector" -> "recaudador";
                case "accountant" -> "contable";
                default -> a.get(0);
            };
            case "company.entry.licence" -> "Licencia (" + sector(a.get(0)) + ")";
            case "company.entry.new_sector" -> "Alta de un sector nuevo (" + sector(a.get(0)) + ")";
            case "company.entry.grant" -> "Subvención";
            case "company.entry.grant_return" -> "Devolución de la subvención";
            case "company.entry.commission" -> "Comisión de la gestoría (" + switch (a.get(0)) {
                case "stall" -> "puesto";
                case "plot" -> "parcela";
                case "contract" -> "contrato";
                case "hire" -> "contratación";
                default -> a.get(0);
            } + ")";
            case "book.notice.agency.grant_paid" -> "Gestoría: subvención ingresada (" + money(a.get(1)) + ")";
            case "book.notice.agency.grant_kept" -> "Gestoría: la subvención ya es tuya";
            case "book.notice.agency.grant_to_return" -> "Gestoría: hay que DEVOLVER la subvención (abierta " + a.get(0) + " días de 30)";
            case "book.notice.agency.licence_suspended" -> "Gestoría: licencia SUSPENDIDA por impago (" + sector(a.get(0)) + ")";
            case "book.notice.agency.licence_restored" -> "Gestoría: licencia en vigor otra vez (" + sector(a.get(0)) + ")";
            case "book.notice.agency.sector_added" -> "Gestoría: nuevo sector (" + sector(a.get(0)) + ")";
            case "book.notice.agency.paper_done" -> "Gestoría: trámite hecho (" + a.get(0) + ")";
            case "book.notice.agency.paper_failed" -> "Gestoría: trámite FALLIDO (" + a.get(0) + ")";
            case "land.entry.rent" -> "Alquiler del puesto";
            case "land.entry.tax" -> "Impuesto del terreno";
            case "land.entry.purchase" -> "Compra de terreno";
            case "land.entry.sale" -> "Venta de terreno al ayuntamiento";
            case "book.notice.land.tax_warning" -> "Ayuntamiento: impuesto del terreno impagado (aviso)";
            case "book.notice.land.registered" -> "Ayuntamiento: al registro de morosos por el impuesto";
            case "book.notice.land.reclaimed" -> "Ayuntamiento: SE QUEDA LA PARCELA por no pagar";
            case "book.notice.land.stall_lost" -> "Ayuntamiento: PIERDES EL PUESTO por no pagar el alquiler";
            case "book.notice.land.seized_by_bank" -> "Banco: EMBARGA LA PARCELA de la hipoteca";
            case "book.notice.land.stall_left" -> "Ayuntamiento: dejas el puesto";
            case "book.notice.land.register_cleared" -> "Ayuntamiento: fuera del registro de morosos";
            case "book.notice.staff.robbed" -> "Asaltaron al recaudador: se perdieron " + Money.format(Long.parseLong(a.get(0)));
            case "book.notice.staff.quit_unpaid" -> "Un empleado se ha ido: no le pagaste el sueldo";
            case "book.notice.staff.hired" -> "Empleado contratado";
            case "book.notice.staff.fired" -> "Empleado despedido";
            case "book.notice.bank.bill_late" -> "Banco: un recibo no se ha podido cobrar";
            case "book.notice.bank.bill_failed" -> "Banco: un recibo ha fallado del todo";
            case "book.notice.bank.installment_late" -> "Banco: cuota del préstamo impagada";
            case "book.notice.bank.downgraded_and_registered" -> "Banco: historial a malo y al registro de morosos";
            case "book.notice.bank.seizure" -> "Banco: EMBARGO";
            case "book.notice.bank.loan_repaid" -> "Banco: préstamo devuelto";
            case "book.notice.bank.register_cleared" -> "Banco: fuera del registro de morosos";
            case "book.notice.supply.suspended" -> "Proveedor: deja de servir hasta cobrar";
            case "book.notice.supply.resumed" -> "Proveedor: vuelve a servir";
            case "book.notice.supply.rescinded_unpaid" -> "Proveedor: rescinde el contrato por impago";
            case "book.notice.supply.register_cleared" -> "Proveedor: fuera del registro de morosos";
            case "book.notice.supply.ended" -> "Proveedor: contrato terminado";
            case "book.notice.supply.breakdown_ahead" -> "Proveedor: avería dentro de " + a.get(0) + " días";
            case "book.notice.supply.breakdown" -> "Proveedor: avería, " + a.get(0) + " días sin entregas";
            case "book.notice.supply.breakdown_over" -> "Proveedor: avería arreglada";
            case "book.notice.supply.minimum_charged" -> "Proveedor: cobra el mínimo semanal, "
                    + Money.format(Long.parseLong(a.get(0))) + " de más";
            default -> c.toString();
        };
    }

    static String comment(ShopSection.Comment c) {
        String who = c.customers() == 1
                ? "Un " + PROFESSIONS.getOrDefault(c.professionId(), "aldeano")
                : c.customers() + " " + (c.professionId().isEmpty() ? "aldeanos"
                : PROFESSIONS.getOrDefault(c.professionId(), "aldeano") + "s");
        String g = good(c.goodId());
        boolean one = c.customers() == 1;
        return who + switch (c.reaction()) {
            case FAIR_DEAL -> (one ? " compró " : " compraron ") + g + " a buen precio";
            case DEAR_DEAL -> (one ? " compró " : " compraron ") + g + " pero lo encontr" + (one ? "ó" : "aron") + " caro";
            case ABUSIVE_DEAL -> (one ? " se quejó" : " se quejaron") + " de que les cobraste un abuso por el " + g;
            case TOO_EXPENSIVE -> (one ? " se fue" : " se fueron") + " sin comprar " + g + " porque era caro";
            case OUT_OF_STOCK -> (one ? " no encontró " : " no encontraron ") + g;
            case FOUND_CLOSED -> (one ? " encontró" : " encontraron") + " cerrado cuando iba" + (one ? "" : "n") + " a por " + g;
            case WONT_COME_BACK -> (one ? " dice" : " dicen") + " que no volver" + (one ? "á" : "án") + " a comprarte " + g;
        };
    }

    static String sector(String id) {
        return switch (id) {
            case "food" -> "comida";
            case "tools" -> "herramientas";
            case "materials" -> "materiales";
            default -> id;
        };
    }

    static String money(String cents) {
        return Money.format(Long.parseLong(cents));
    }

    static void printPage(DayPage p) {
        System.out.printf("-- Día %d %s--%n", p.day(), p.detailed() ? "" : "(sin contable) ");
        System.out.printf("   Ingresos (ventas): %s%n", Money.format(p.income()));
        for (BookLine l : p.expenses()) {
            System.out.printf("   Gasto: %-45s %s%n", concept(l.concept()), Money.format(l.amount()));
        }
        System.out.printf("   Resultado del día: %s%n", Money.format(p.result()));
        if (!p.detailed()) return;
        for (BookLine l : p.otherMovements()) {
            System.out.printf("   Movimiento: %-40s %s%n", concept(l.concept()), Money.format(l.amount()));
        }
        System.out.printf("   En caja: %s · En el banco: %s%n", Money.format(p.tillCash()), Money.format(p.bankBalance()));
        for (ShopSection s : p.shops()) {
            for (var sale : s.sales()) {
                System.out.printf("   Vendido: %s, %d a %s · Lonja: %s%n", good(sale.goodId()), sale.units(),
                        Money.format(sale.averagePrice()), Money.format(sale.lonjaPrice()));
            }
            for (var r : s.received()) {
                System.out.printf("   Recibido: %s, %d%s%n", good(r.goodId()), r.units(),
                        r.missedUnits() > 0 ? String.format(java.util.Locale.ROOT, " (faltaron %.1f)", r.missedUnits()) : "");
            }
            s.leftover().forEach((g, u) -> System.out.printf("   Queda en el almacén: %s, %d%n", good(g), u));
            for (var x : s.spoiled()) {
                System.out.printf("   Se echó a perder: %s, %d (%s a precio de coste)%n", good(x.goodId()), x.units(),
                        Money.format(x.valueAtCost()));
            }
            for (var u : s.unmet()) {
                String why = switch (u.reason()) {
                    case OUT_OF_STOCK -> "no lo tenías";
                    case TOO_EXPENSIVE -> "caro";
                    case DISTRUST -> "no se fían";
                    case CLOSED -> "estaba cerrado";
                };
                System.out.printf("   Pidieron y no se llevaron: %s, %d (%s)%n", good(u.goodId()), u.customers(), why);
            }
            for (var c : s.comments()) System.out.println("   Comentario: " + comment(c));
            System.out.printf(java.util.Locale.ROOT, "   Reputación: %.1f%n", s.reputation());
        }
        for (Concept n : p.notices()) System.out.println("   AVISO: " + concept(n));
    }

    static void printSummary(WeekSummary w) {
        System.out.printf("== Resumen de la semana %d (días %d a %d)%s ==%n", w.week(), w.firstDay(), w.lastDay(),
                w.detailed() ? "" : ", sin contable");
        System.out.printf("   Ingresos %s · Gastos %s · Resultado %s%n", Money.format(w.income()),
                Money.format(w.expenses()), Money.format(w.result()));
        if (!w.detailed()) return;
        w.unitsSold().forEach((g, u) -> System.out.printf("   Vendido: %s, %d%n", good(g), u));
        if (w.unitsSold().size() > 1) {
            System.out.printf("   Lo más vendido: %s · Lo menos: %s%n", good(w.bestSeller()), good(w.worstSeller()));
        }
        System.out.printf("   Se echaron a perder %d · Pedidos sin atender %d%n", w.spoiledUnits(), w.unmetCustomers());
        System.out.printf(java.util.Locale.ROOT, "   Reputación: de %.1f a %.1f%n", w.reputationStart(), w.reputationEnd());
        if (w.previousResult() != null) {
            System.out.printf("   Semana anterior: %s%n", Money.format(w.previousResult()));
        }
    }
}
