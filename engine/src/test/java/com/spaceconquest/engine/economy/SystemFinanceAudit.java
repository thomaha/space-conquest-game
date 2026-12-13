package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SolarSystem;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Summarizes local financial sheets at system level without treating them as empire treasury cash. */
final class SystemFinanceAudit {
    private record Totals(int bodies, double revenue, double expenditure, double net,
                          double localReserves, double municipalDebt, double empireTransfers) {
        private Totals add(PlanetaryBalanceSheet sheet) {
            return new Totals(bodies + 1, revenue + sheet.totalRevenueCredits(),
                    expenditure + sheet.totalExpenditureCredits(), net + sheet.netBalanceCredits(),
                    localReserves + sheet.uncollectedLocalCredits(), municipalDebt + sheet.outstandingDebtCredits(),
                    empireTransfers + sheet.empireTransferCredits());
        }
    }

    private SystemFinanceAudit() {}

    static String render(GameState state) {
        Map<String, Totals> totals = new TreeMap<>();
        for (PlanetaryBalanceSheet sheet : state.planetaryBalanceSheets())
            totals.compute(sheet.systemId(), (id, current) -> (current == null ? empty() : current).add(sheet));
        var economies = new TreeMap<String, SystemEconomy>();
        state.systemEconomies().forEach(economy -> economies.put(economy.systemId(), economy));
        StringBuilder report = new StringBuilder("\n## System-level public balance\n\n")
                .append("Closing-day public revenue and expenditure are aggregated from each system's body balance sheets. ")
                .append("Local reserves remain with the system; empire treasury cash is accounted separately. ")
                .append("For multi-body systems, reserves are an aggregate and may not be freely transferable between bodies.\n\n")
                .append("| System | Bodies | Daily revenue | Daily expenditure | Daily net | Local reserves | Municipal debt | Empire contribution setting | Actual empire transfer |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (SolarSystem system : state.solarSystems()) {
            Totals value = totals.getOrDefault(system.id(), empty());
            SystemEconomy economy = economies.get(system.id());
            report.append(String.format(Locale.ROOT,
                    "| %s | %d | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f%% | %.2f |%n",
                    system.name(), value.bodies(), value.revenue(), value.expenditure(), value.net(),
                    value.localReserves(), value.municipalDebt(),
                    economy == null ? 0.0 : economy.empireContributionRate() * 100.0,
                    value.empireTransfers()));
        }
        return report.toString();
    }

    private static Totals empty() {
        return new Totals(0, 0, 0, 0, 0, 0, 0);
    }
}
