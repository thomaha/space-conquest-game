package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.industry.GeologicalDeposit;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtisanMiningPolicyTest {
    @Test
    void everyArtisanMiningRouteCanBeProspectedAsAMinorOccurrence() {
        var mining = ArtisanMiningPolicy.load();
        var minor = com.spaceconquest.engine.industry.ArtisanalMinorDepositPolicy.load();

        assertTrue(mining.routes().stream().allMatch(route ->
                minor.reserveKgByMaterial().containsKey(route.materialId())),
                "Every artisan mining route needs finite prospectable occurrence data");
    }

    @Test
    void miningDepletesOnlyDiscoveredUnclaimedLocalDepositsAndPreservesAssay() {
        var policy = ArtisanMiningPolicy.load();
        var assay = new com.spaceconquest.engine.industry.OreAssay(Map.of("tin", 2.0, "silicon", 98.0));
        var local = new GeologicalDeposit("local", "body", "tin_ore", 1000, 1000, 1,
                true, "", assay);
        var claimed = new GeologicalDeposit("claimed", "body", "tin_ore", 1000, 1000, 1,
                true, "empire", assay);
        var hidden = new GeologicalDeposit("hidden", "body", "tin_ore", 1000, 1000, 1,
                false, "", assay);
        var remote = new GeologicalDeposit("remote", "other", "tin_ore", 1000, 1000, 1,
                true, "", assay);
        var deposits = Map.of(local.id(), local, claimed.id(), claimed,
                hidden.id(), hidden, remote.id(), remote);

        var harvest = policy.harvest("body", 0, 1, deposits, Map.of(),
                Map.of("tin_ore", 1_000.0), ArtisanConsumerGoodsPolicy.load());

        assertEquals(1, harvest.ore().lots().size());
        assertEquals("local", harvest.ore().lots().getFirst().originId());
        assertEquals(assay, harvest.ore().lots().getFirst().assay());
        assertTrue(harvest.deposits().getFirst().remainingVolumeKg() < local.remainingVolumeKg());
        assertEquals(0, policy.viableWorkers("body", 100, 0, Map.of("claimed", claimed),
                Map.of("tin_ore", 100.0), Map.of(), ArtisanConsumerGoodsPolicy.load(), 1));
    }

    @Test
    void depositAvailabilityAloneDoesNotCreateMiningWorkWithoutDemandOrCraftReserve() {
        var policy = ArtisanMiningPolicy.load();
        var local = new GeologicalDeposit("local", "body", "tin_ore", 1000, 1000, 1,
                true, "", null);

        assertEquals(0, policy.viableWorkers("body", 100, 0, Map.of(local.id(), local),
                Map.of(), Map.of(), ArtisanConsumerGoodsPolicy.load(), 0));
        assertTrue(policy.viableWorkers("body", 100, 0, Map.of(local.id(), local),
                Map.of("tin_ore", 10.0), Map.of(), ArtisanConsumerGoodsPolicy.load(), 0) > 0);
    }

    @Test
    void miningReserveUsesTheWholeArtisanCohortNotOnlyTodayMiners() {
        var policy = ArtisanMiningPolicy.load();
        var local = new GeologicalDeposit("local", "body", "gold_ore", 100, 100, 1,
                true, "", null);
        var result = policy.harvest("body", 0, 1, 100, Map.of(local.id(), local), Map.of(),
                Map.of(), ArtisanConsumerGoodsPolicy.load());

        assertEquals(1, result.workers());
        assertEquals(3.0, result.ore().massKg("gold_ore"), 1e-9,
                "One active miner replenishes the craft reserve sized for all 100 artisans");
    }

    @Test
    void householdDemandLetsArtisansProspectMinorOccurrencesWithoutClaimingThem() {
        var policy = ArtisanMiningPolicy.load();
        var minor = new GeologicalDeposit("minor", "body", "gold_ore", 500, 500, 1,
                false, "", null, null, true);
        var nextMinor = new GeologicalDeposit("minor-next", "body", "gold_ore", 700, 700, 1,
                false, "", null, null, true);
        var industrial = new GeologicalDeposit("industrial", "body", "gold_ore", 5_000_000,
                5_000_000, 1, false, "", null);

        var found = policy.prospectMinorOccurrences("body", 5,
                Map.of(minor.id(), minor, nextMinor.id(), nextMinor, industrial.id(), industrial),
                Map.of("gold_ore", 10.0),
                Map.of(), ArtisanConsumerGoodsPolicy.load());

        assertEquals(1, found.size());
        assertEquals(minor.id(), found.getFirst().id());
        assertTrue(found.getFirst().isDiscovered());
        assertTrue(found.getFirst().ownerEntityId().isBlank());
        assertFalse(industrial.isDiscovered(), "Artisan prospecting must not reveal industrial veins");
        var withFound = new java.util.HashMap<String, GeologicalDeposit>();
        withFound.put(minor.id(), found.getFirst());
        withFound.put(nextMinor.id(), nextMinor);
        withFound.put(industrial.id(), industrial);
        assertTrue(policy.prospectMinorOccurrences("body", 5, withFound, Map.of("gold_ore", 10.0),
                Map.of(), ArtisanConsumerGoodsPolicy.load()).isEmpty(),
                "An undiscovered minor site waits until the currently known reserve is exhausted");
        withFound.put(minor.id(), found.getFirst().withRemainingVolumeKg(0));
        assertEquals(nextMinor.id(), policy.prospectMinorOccurrences("body", 5, withFound,
                Map.of("gold_ore", 10.0), Map.of(), ArtisanConsumerGoodsPolicy.load()).getFirst().id());
    }

    @Test
    void householdCraftReserveCanStartMiningWithoutAMarketOrIndustrialDeposit() {
        var policy = ArtisanMiningPolicy.load();
        var craftPolicy = ArtisanConsumerGoodsPolicy.load();
        var minor = new GeologicalDeposit("minor-gold", "frontier", "gold_ore", 500, 500, 1,
                false, "", null, null, true);
        var deposits = new java.util.HashMap<String, GeologicalDeposit>();
        deposits.put(minor.id(), minor);

        var discovered = policy.prospectMinorOccurrences("frontier", 5, deposits,
                Map.of(), Map.of(), craftPolicy);
        assertEquals(1, discovered.size(), "The gold craft reserve creates a real household use");
        deposits.put(discovered.getFirst().id(), discovered.getFirst());
        long miners = policy.viableWorkers("frontier", 5, 0, deposits, Map.of(),
                Map.of(), craftPolicy, 5);
        var harvest = policy.harvest("frontier", 0, miners, deposits, Map.of(), Map.of(), craftPolicy);

        assertTrue(miners > 0);
        assertTrue(harvest.ore().massKg("gold_ore") > 0);
        assertTrue(harvest.ore().massKg("gold_ore") <= craftPolicy.householdInputReserveKg("gold_ore", 5));
        assertEquals("minor-gold", harvest.ore().lots().getFirst().originId());
    }

    @Test
    void smallLocalOccurrenceSupportsArtisanalMiningWithoutIndustrialScaleReserve() {
        var policy = ArtisanMiningPolicy.load();
        var smallOccurrence = new GeologicalDeposit("surface-tin", "body", "tin_ore", 0.5, 0.5,
                1, true, "", null);

        long viable = policy.viableWorkers("body", 100, 0, Map.of(smallOccurrence.id(), smallOccurrence),
                Map.of("tin_ore", 10.0), Map.of(), ArtisanConsumerGoodsPolicy.load(), 1);
        var harvest = policy.harvest("body", 0, viable, Map.of(smallOccurrence.id(), smallOccurrence),
                Map.of(), Map.of("tin_ore", 10.0), ArtisanConsumerGoodsPolicy.load());

        assertTrue(viable > 0);
        assertEquals(0.5, harvest.ore().massKg("tin_ore"), 1e-9);
        assertEquals(0.0, harvest.deposits().getFirst().remainingVolumeKg(), 1e-9);
    }

    @Test
    void routeSeasonsAndWholeWorkerDaysBoundExtraction() {
        var policy = new ArtisanMiningPolicy(0.05,
                java.util.List.of(new ArtisanMiningPolicy.Route("tin_ore", 36_500, 0, 100)));
        var local = new GeologicalDeposit("local", "body", "tin_ore", 1000, 1000, 1,
                true, "", null);

        var closed = policy.harvest("body", 200, 1, Map.of(local.id(), local), Map.of(),
                Map.of("tin_ore", 1_000.0), ArtisanConsumerGoodsPolicy.load());
        var open = policy.harvest("body", 0, 1, Map.of(local.id(), local), Map.of(),
                Map.of("tin_ore", 1_000.0), ArtisanConsumerGoodsPolicy.load());

        assertTrue(closed.ore().lots().isEmpty());
        assertEquals(1, open.workers());
        assertEquals(1, open.workers());
    }

    @Test
    void reviewRecognizesMiningSeasonThatOpensLaterInThePeriod() {
        var policy = new ArtisanMiningPolicy(0.05,
                java.util.List.of(new ArtisanMiningPolicy.Route("tin_ore", 36_500, 20, 10)));
        var local = new GeologicalDeposit("local", "body", "tin_ore", 1_000, 1_000, 1,
                true, "", null);
        var workforce = new ArtisanWorkforcePolicy(30);
        var craft = ArtisanConsumerGoodsPolicy.load();

        assertEquals(0, policy.viableWorkers("body", 10, 0, Map.of(local.id(), local),
                Map.of("tin_ore", 100.0), Map.of(), craft, 0));
        assertTrue(policy.hasViableOpportunityInCurrentReviewPeriod("body", 10, 0, workforce,
                Map.of(local.id(), local), Map.of("tin_ore", 100.0), Map.of(), craft, 0));
    }

    @Test
    void oneMinerCannotSplitADayAcrossMiningRoutes() {
        var policy = new ArtisanMiningPolicy(0.05, java.util.List.of(
                new ArtisanMiningPolicy.Route("iron_ore", 150_000, 0, 365),
                new ArtisanMiningPolicy.Route("manganese_ore", 150_000, 0, 365)));
        var iron = new GeologicalDeposit("iron", "body", "iron_ore", 100_000, 100_000, 1,
                true, "", null);
        var manganese = new GeologicalDeposit("manganese", "body", "manganese_ore", 100_000, 100_000, 1,
                true, "", null);

        double halfDayOutput = 75_000.0 / 365;
        var harvest = policy.harvest("body", 0, 1, Map.of(iron.id(), iron, manganese.id(), manganese),
                Map.of(), Map.of("iron_ore", halfDayOutput, "manganese_ore", halfDayOutput),
                ArtisanConsumerGoodsPolicy.load());

        assertEquals(1, harvest.workers());
        assertEquals(halfDayOutput, harvest.ore().massKg("iron_ore"), 1e-6);
        assertEquals(0.0, harvest.ore().massKg("manganese_ore"), 1e-9,
                "One miner spends the day at one mine even when another route has demand");

        var cohortHarvest = policy.harvest("body", 0, 2,
                Map.of(iron.id(), iron, manganese.id(), manganese), Map.of(),
                Map.of("iron_ore", halfDayOutput, "manganese_ore", halfDayOutput),
                ArtisanConsumerGoodsPolicy.load());
        assertEquals(2, cohortHarvest.workers());
        assertEquals(halfDayOutput, cohortHarvest.ore().massKg("iron_ore"), 1e-6);
        assertEquals(halfDayOutput, cohortHarvest.ore().massKg("manganese_ore"), 1e-6,
                "Different miners in the same cohort can work different mines on the same day");
    }

    @Test
    void localDepositAvailabilityAndAssayDetermineArtisanOreOutput() {
        var policy = new ArtisanMiningPolicy(0.05, java.util.List.of(
                new ArtisanMiningPolicy.Route("copper_cobalt_ore", 365, 0, 365),
                new ArtisanMiningPolicy.Route("manganese_ore", 365, 0, 365)));
        var copperRich = new GeologicalDeposit("copper-rich", "body", "copper_cobalt_ore", 1, 1, 1,
                true, "", new com.spaceconquest.engine.industry.OreAssay(
                Map.of("copper", 90.0, "cobalt", 10.0)));
        var cobaltRich = new GeologicalDeposit("cobalt-rich", "body", "copper_cobalt_ore", 1, 1, 1,
                true, "", new com.spaceconquest.engine.industry.OreAssay(
                Map.of("copper", 50.0, "cobalt", 50.0)));
        var remoteManganese = new GeologicalDeposit("remote-manganese", "other", "manganese_ore", 10, 10, 1,
                true, "", null);

        var harvest = policy.harvest("body", 0, 2,
                Map.of(copperRich.id(), copperRich, cobaltRich.id(), cobaltRich,
                        remoteManganese.id(), remoteManganese), Map.of(),
                Map.of("copper_cobalt_ore", 2.0, "manganese_ore", 2.0),
                ArtisanConsumerGoodsPolicy.load());

        assertEquals(2.0, harvest.ore().massKg("copper_cobalt_ore"), 1e-9);
        assertEquals(0.0, harvest.ore().massKg("manganese_ore"), 1e-9,
                "A route cannot produce a mineral that has no accessible local deposit");
        assertEquals(0.6, harvest.ore().elementsKg("copper_cobalt_ore", 2.0).get("cobalt"), 1e-9,
                "The output blend must preserve the assays of the deposits actually mined");
        assertTrue(harvest.ore().lots().stream().allMatch(lot ->
                lot.originId().equals("copper-rich") || lot.originId().equals("cobalt-rich")));
    }

    @Test
    void harvestNeverExceedsDemandAndCraftReserve() {
        var policy = new ArtisanMiningPolicy(0.05,
                java.util.List.of(new ArtisanMiningPolicy.Route("tin_ore", 36_500, 0, 100)));
        var local = new GeologicalDeposit("local", "body", "tin_ore", 100_000, 100_000, 1,
                true, "", null);

        var harvest = policy.harvest("body", 0, 10, Map.of(local.id(), local), Map.of(),
                Map.of("tin_ore", 7.0), ArtisanConsumerGoodsPolicy.load());

        assertEquals(7.3, harvest.ore().massKg("tin_ore"), 1e-9);
    }
}
