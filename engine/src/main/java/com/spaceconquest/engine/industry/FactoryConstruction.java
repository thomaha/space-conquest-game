package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.economy.BusinessLedger;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;

/** Automatic local construction teams. Purchased tools are retained; current payroll supplies their labor. */
public final class FactoryConstruction {
    public static final String PAYROLL_APPLICATION = "construction_payroll";
    public enum StatusKind { NONE, WAITING_FOR_TEAM, WAITING_FOR_BLOCKER, SHARED_WORK }
    public record Status(StatusKind kind, int paidWorkers, int workers, double allocatedWork,
                         long lastWorkedTurn, String blocker) {}
    private record Request(FacilityExpansionProject project, IndustrialFacility facility, ConstructionCapability capability, String team) {}
    public record Allocation(GameState state, Map<String, Double> work) {
        public Allocation { work = Map.copyOf(work); }
    }
    private FactoryConstruction() {}

    public static boolean applies(GameState state, IndustrialFacility facility) {
        var definition = DevelopmentKnowledge.definition(facility.applicationId());
        return definition != null && definition.generations().stream().anyMatch(g -> g.facility())
                && state.orbitalStations().stream().noneMatch(s -> s.id().equals(facility.planetId()))
                && state.solarSystems().stream().flatMap(s -> s.asteroidBelts().stream()).noneMatch(b -> b.id().equals(facility.planetId()));
    }
    private static List<Request> requests(GameState state) {
        var result = new ArrayList<Request>();
        for (var project : state.expansionProjects().stream().sorted(Comparator.comparing(FacilityExpansionProject::projectId)).toList()) {
            var facility = state.industrialFacilities().stream().filter(f -> f.id().equals(project.facilityId())).findFirst().orElse(null);
            if (facility == null || !applies(state, facility) || !surface(state, facility.planetId()) || project.isComplete()) continue;
            var definition = DevelopmentKnowledge.definition(facility.applicationId());
            var installation = project.targetEquipment() == null ? DevelopedFactory.installation(facility) : project.targetEquipment().installation();
            var generation = installation == null ? definition.generations().stream().filter(g -> g.facility()).findFirst().orElse(null)
                    : definition.generation(installation.sophistication());
            if (generation == null || generation.construction() == null) continue;
            var cap = generation.construction();
            String team = "construction:" + facility.ownerEntityId() + ":" + facility.planetId() + ":" + cap.equipment().operatorProfession();
            result.add(new Request(project, facility, cap, team));
        }
        return List.copyOf(result);
    }
    private static boolean surface(GameState state, String body) {
        return state.solarSystems().stream().flatMap(s -> s.planets().stream())
                .anyMatch(p -> p.id().equals(body) || p.moons().stream().anyMatch(m -> m.id().equals(body)));
    }

    /** Buys reusable construction equipment with the project owner's money, once per team requirement. */
    public static GameState prepare(GameState state) {
        return prepare(state, null);
    }

    /** Buys reusable construction equipment through the active turn purchase queue. */
    public static GameState prepare(GameState state, MarketPurchaseQueue sharedPurchases) {
        var groups = new TreeMap<String, List<Request>>();
        requests(state).forEach(r -> groups.computeIfAbsent(r.team(), ignored -> new ArrayList<>()).add(r));
        if (groups.isEmpty()) return state;
        var teams = new TreeMap<>(state.businessLedger().constructionTeams()); var current = state;
        for (var entry : groups.entrySet()) {
            var first = entry.getValue().getFirst(); var old = teams.get(entry.getKey());
            var held = new TreeMap<>(old == null ? Map.<String, Double>of() : old.equipmentKg());
            var required = new TreeMap<String, Double>();
            entry.getValue().forEach(r -> r.capability().equipmentMaterialsKg().forEach((m, kg) -> required.merge(m, kg, Math::max)));
            var missing = new TreeMap<String, Double>();
            required.forEach((m, kg) -> { if (kg > held.getOrDefault(m, 0.0)) missing.put(m, kg - held.getOrDefault(m, 0.0)); });
            if (!missing.isEmpty()) {
                var purchase = ConstructionMaterials.buyUpTo(current, first.facility().planetId(),
                        first.facility().ownerEntityId(), missing, Double.POSITIVE_INFINITY, sharedPurchases);
                current = purchase.state(); purchase.acquiredKg().forEach((m, kg) -> held.merge(m, kg, Double::sum));
            }
            int workers = entry.getValue().stream().mapToInt(r -> r.capability().equipment().referenceOperators()).max().orElseThrow();
            String blocker = entry.getValue().stream().anyMatch(r -> equipped(held, r.capability())) ? "Waiting for paid construction workers" : "Construction equipment missing";
            teams.put(entry.getKey(), new ConstructionTeam(entry.getKey(), first.facility().ownerEntityId(), first.facility().planetId(),
                    first.facility().ownershipType(), first.capability().equipment().operatorProfession(), workers, held,
                    old == null ? -1 : old.lastWorkedTurn(), old == null ? 0 : old.paidWorkers(), old == null ? 0 : old.allocatedWork(), blocker));
        }
        return current.toBuilder().businessLedger(current.businessLedger().withConstructionTeams(teams)).build();
    }
    private static boolean equipped(Map<String, Double> held, ConstructionCapability cap) {
        return cap.equipmentMaterialsKg().entrySet().stream().allMatch(e -> held.getOrDefault(e.getKey(), 0.0) + 1e-8 >= e.getValue());
    }

    /** Payroll-only adapters never enter production, generator or factory collections. */
    public static List<IndustrialFacility> payrollJobs(GameState state) {
        var requests = requests(state); var jobs = new ArrayList<IndustrialFacility>();
        for (var team : state.businessLedger().constructionTeams().values().stream().sorted(Comparator.comparing(ConstructionTeam::id)).toList()) {
            var request = requests.stream().filter(r -> r.team().equals(team.id()) && equipped(team.equipmentKg(), r.capability())).findFirst().orElse(null);
            if (request == null || IndustrialFacility.HIVE_GRID.equals(team.ownership())) continue;
            jobs.add(new IndustrialFacility(team.id(), team.body(), PAYROLL_APPLICATION, team.owner(), team.ownership(), 1,
                    team.workers(), team.profession(), false, 0, request.capability().equipment()));
        }
        return List.copyOf(jobs);
    }

    /** Persists today's paid crew so the next tick can advance work without an IndustryAccount adapter. */
    public static BusinessLedger recordPayroll(BusinessLedger ledger, Map<String, Integer> paidWorkers) {
        if (ledger.constructionTeams().isEmpty()) return ledger;
        var teams = new TreeMap<String, ConstructionTeam>();
        ledger.constructionTeams().forEach((id, team) -> teams.put(id, new ConstructionTeam(team.id(),
                team.owner(), team.body(), team.ownership(), team.profession(), team.workers(), team.equipmentKg(),
                team.lastWorkedTurn(), Math.min(team.workers(), Math.max(0, paidWorkers.getOrDefault(id, 0))),
                team.allocatedWork(), team.blocker())));
        return ledger.withConstructionTeams(teams);
    }

    /** Shares crew-days proportionally; equipment-starved projects do not consume another project's crew. */
    public static Allocation allocate(GameState state, Map<String, Integer> paidWorkers) {
        var requests = requests(state); var teams = new TreeMap<>(state.businessLedger().constructionTeams());
        var work = new TreeMap<String, Double>(); var hiveAvailable = new HashMap<String, Long>();
        for (var team : List.copyOf(teams.values())) {
            if (team.lastWorkedTurn() >= state.turn()) continue;
            var active = requests.stream().filter(r -> r.team().equals(team.id())).toList();
            if (active.isEmpty()) continue;
            int paid = Math.min(team.workers(), Math.max(0,
                    paidWorkers.getOrDefault(team.id(), team.paidWorkers())));
            if (IndustrialFacility.HIVE_GRID.equals(team.ownership())) {
                String key = team.owner() + "/" + team.body();
                long available = hiveAvailable.computeIfAbsent(key, ignored -> hiveWorkers(state, team));
                paid = (int) Math.min(team.workers(), available); hiveAvailable.put(key, available - paid);
            }
            var eligible = active.stream().filter(r -> equipped(team.equipmentKg(), r.capability())).toList();
            double demand = eligible.stream().mapToDouble(r -> r.capability().equipment().referenceOperators() * fraction(r)).sum();
            double share = demand <= 0 ? 0 : Math.min(1, paid / demand); double allocated = 0;
            for (var request : eligible) {
                double amount = request.capability().equipment().ratedWorkPerDay() * request.capability().equipment().operatorSkill() * fraction(request) * share;
                amount = Math.min(amount, request.project().requiredWorkHours() - request.project().accumulatedWorkHours());
                work.put(request.project().projectId(), amount); allocated += amount;
            }
            String blocker = eligible.isEmpty() ? "Construction equipment missing" : paid == 0
                    ? IndustrialFacility.HIVE_GRID.equals(team.ownership()) ? "Waiting for available construction workers" : "Waiting for paid construction workers" : "";
            teams.put(team.id(), new ConstructionTeam(team.id(), team.owner(), team.body(), team.ownership(), team.profession(), team.workers(),
                    team.equipmentKg(), state.turn(), paid, allocated, blocker));
        }
        return new Allocation(state.toBuilder().businessLedger(state.businessLedger().withConstructionTeams(teams)).build(), work);
    }
    private static double fraction(Request request) {
        return Math.min(1, Math.max(0, request.project().requiredWorkHours() - request.project().accumulatedWorkHours())
                / request.capability().equipment().ratedWorkPerDay());
    }
    private static long hiveWorkers(GameState state, ConstructionTeam team) {
        long adults = state.solarSystems().stream().flatMap(s -> s.planets().stream()).flatMap(p -> p.id().equals(team.body())
                ? p.populations().stream() : p.moons().stream().filter(m -> m.id().equals(team.body())).flatMap(m -> m.populations().stream()))
                .flatMap(p -> p.ageGroups().entrySet().stream()).filter(a -> a.getKey() >= 18 && a.getKey() < 65).mapToLong(Map.Entry::getValue).sum();
        long assigned = state.industrialFacilities().stream().filter(f -> f.planetId().equals(team.body()) && f.ownerEntityId().equals(team.owner()) && f.tier() > 0)
                .mapToLong(f -> Math.max(0, f.allocatedWorkers())).sum();
        return Math.max(0, adults - assigned);
    }
    public static Status status(GameState state, String facilityId) {
        var request = requests(state).stream().filter(r -> r.facility().id().equals(facilityId)).findFirst().orElse(null);
        if (request == null) return new Status(StatusKind.NONE, 0, 0, 0, -1, "");
        var team = state.businessLedger().constructionTeams().get(request.team());
        return team == null ? new Status(StatusKind.WAITING_FOR_TEAM, 0, 0, 0, -1, "")
                : team.lastWorkedTurn() < 0 ? new Status(StatusKind.WAITING_FOR_BLOCKER,
                team.paidWorkers(), team.workers(), team.allocatedWork(), team.lastWorkedTurn(), team.blocker())
                : new Status(StatusKind.SHARED_WORK, team.paidWorkers(), team.workers(), team.allocatedWork(),
                team.lastWorkedTurn(), team.blocker());
    }
}
