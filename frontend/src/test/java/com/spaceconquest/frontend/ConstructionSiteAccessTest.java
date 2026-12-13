package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.governance.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ConstructionSiteAccessTest {
    @Test void factoryBrowserIncludesSitesAvailableByLicenseOrWar() throws Exception {
        var owner = new Empire("builder", "Builder", "human", "Individualist", 1e6, 0,
                List.of(), List.of(), Map.of(), List.of(), List.of());
        var sovereign = new Empire("sovereign", "Sovereign", "human", "Individualist", 1e6, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var base = GameState.builder().empires(List.of(owner, sovereign))
                .solarSystems(DataModelLoader.loadSolarSystems()).build();

        assertFalse(FactoryBuildBrowser.controlledSite(base, owner.id(), "earth"));
        var license = new DiplomaticProposal("license", DiplomaticParticipant.empire(owner.id()),
                DiplomaticParticipant.empire(sovereign.id()), DiplomaticPact.CONSTRUCTION_LICENSE, 100,
                DiplomaticProposal.STATUS_ACCEPTED);
        var licensed = base.toBuilder().diplomaticProposals(List.of(license)).build();
        assertTrue(FactoryBuildBrowser.controlledSite(licensed, owner.id(), "earth"));

        var atWar = base.toBuilder().diplomaticRelations(List.of(new DiplomaticRelation(owner.id(),
                sovereign.id(), DiplomacyProcessor.TOTAL_WAR, 0))).build();
        assertTrue(FactoryBuildBrowser.controlledSite(atWar, owner.id(), "earth"));
    }
}
