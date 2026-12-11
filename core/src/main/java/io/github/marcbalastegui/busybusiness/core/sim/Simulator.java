package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;

import java.util.List;

/**
 * Runs a handful of scenarios and prints a readable report.
 * Run it with: gradlew :core:simulate
 */
public final class Simulator {
    private Simulator() {}

    public static List<Scenario> standardScenarios() {
        return List.of(
                new Scenario("1. Precio de lonja, 20 panes al día"),
                new Scenario("2. Caro (x2.5)").priceFactor(2.5),
                new Scenario("3. Inundar el mercado (200 al día, x0.8)").dailyDelivery(200).priceFactor(0.8),
                new Scenario("4. Sin tienda").noShop(),
                new Scenario("5. Vacaciones del día 10 al 16").closedOnDay(d -> d >= 10 && d <= 16));
    }

    public static void main(String[] args) {
        Catalog catalog = DefaultCatalog.create();
        Tuning tuning = Tuning.defaults();
        System.out.println("BUSY BUSINESS: simulador de economía (cifras provisionales)");
        System.out.println("Aldea de 16 aldeanos, una panadería, 30 días.\n");
        for (Scenario scenario : standardScenarios()) {
            print(scenario.run(catalog, tuning));
        }
    }

    static void print(Scenario.Result r) {
        System.out.println("== " + r.name() + " ==");
        System.out.printf("%4s %6s %9s %7s %9s %8s %7s %9s %9s%n",
                "día", "vende", "ingresos", "stock", "lonja", "bolsa", "hambre", "agotado", "caro");
        for (Scenario.DayResult d : r.days()) {
            if (d.day() == 1 || d.day() % 5 == 0 || d.day() == 10 || d.day() == 16) {
                System.out.printf("%4d %6d %9s %7d %9s %8s %7d %9d %9d%n",
                        d.day(), d.sold(), Money.format(d.revenue()), d.stockLeft(), Money.format(d.lonjaPrice()),
                        Money.format(d.averagePurse()), d.hungry(), d.missedOutOfStock(), d.missedTooExpensive());
            }
        }
        System.out.printf("Total: %d panes, ingresos %s, coste %s, beneficio %s%n%n",
                r.totalSold(), Money.format(r.totalRevenue()), Money.format(r.totalCost()), Money.format(r.profit()));
    }
}
