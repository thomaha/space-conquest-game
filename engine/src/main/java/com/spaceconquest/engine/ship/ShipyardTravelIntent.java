package com.spaceconquest.engine.ship;

/** Saved destination and optional refit instruction for a ship travelling to a remote yard. */
public record ShipyardTravelIntent(String ownerId, String fleetId, String systemId,
        FleetLocation.Kind destinationKind, String yardId, String shipId, String targetDesignId,
        boolean wholeFleet, RefitPolicy refitPolicy, boolean arrivalAttempted) {
    public enum RefitPolicy { NONE, BEST_AVAILABLE, WAIT_FOR_REQUESTED }
    public ShipyardTravelIntent(String ownerId, String fleetId, String systemId,
            FleetLocation.Kind destinationKind, String yardId) {
        this(ownerId, fleetId, systemId, destinationKind, yardId, "", "", false, RefitPolicy.NONE, false);
    }
    public ShipyardTravelIntent(String ownerId, String fleetId, String systemId,
            FleetLocation.Kind destinationKind, String yardId, String shipId, String targetDesignId,
            boolean wholeFleet, RefitPolicy refitPolicy) {
        this(ownerId, fleetId, systemId, destinationKind, yardId, shipId, targetDesignId,
                wholeFleet, refitPolicy, false);
    }
    public ShipyardTravelIntent {
        if (ownerId == null || fleetId == null || systemId == null || destinationKind == null || yardId == null)
            throw new IllegalArgumentException("Invalid shipyard travel intent");
        shipId = shipId == null ? "" : shipId;
        targetDesignId = targetDesignId == null ? "" : targetDesignId;
        refitPolicy = refitPolicy == null ? RefitPolicy.NONE : refitPolicy;
        if ((refitPolicy == RefitPolicy.NONE) != (shipId.isBlank() || targetDesignId.isBlank()))
            throw new IllegalArgumentException("Incomplete remote refit instruction");
    }
    public boolean queuesRefit() { return refitPolicy != RefitPolicy.NONE; }
    public ShipyardTravelIntent attemptedAtArrival() {
        return arrivalAttempted ? this : new ShipyardTravelIntent(ownerId, fleetId, systemId,
                destinationKind, yardId, shipId, targetDesignId, wholeFleet, refitPolicy, true);
    }
    public boolean arrivedAt(Fleet fleet) {
        return fleet != null && systemId.equals(fleet.currentSystemId())
                && !fleet.hasInterstellarOrder() && !fleet.isInWarp()
                && !fleet.location().inTransit();
    }
}
