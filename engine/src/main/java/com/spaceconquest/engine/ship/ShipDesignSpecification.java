package com.spaceconquest.engine.ship;

import java.util.List;

/** Player choices including freely selected hull capacity. Contains no calculated blueprint values. */
public record ShipDesignSpecification(String id, String name, String ownerEntityId, String role,
                                      String hullMaterialId, List<String> moduleIds,
                                      String armorMaterialId, double armorThicknessCm, Integer hullCapacity, List<String> installationIds,
                                      ShipMissionProfile missionProfile, String returnProtectionMaterialId,
                                      ShipHullGeometry hullGeometry, ShipDesignDesignation designation) {
    public ShipDesignSpecification(String id, String name, String ownerEntityId, String role,
            String hullMaterialId, List<String> moduleIds, String armorMaterialId, double armorThicknessCm,
            Integer hullCapacity, List<String> installationIds, ShipMissionProfile missionProfile,
            String returnProtectionMaterialId, ShipHullGeometry hullGeometry) {
        this(id, name, ownerEntityId, role, hullMaterialId, moduleIds, armorMaterialId, armorThicknessCm,
                hullCapacity, installationIds, missionProfile, returnProtectionMaterialId, hullGeometry,
                ShipDesignDesignation.CIVILIAN);
    }
    public ShipDesignSpecification(String id, String name, String ownerEntityId, String role, String hullMaterialId,
            List<String> moduleIds, String armorMaterialId, double armorThicknessCm, Integer hullCapacity,
            List<String> installationIds, ShipMissionProfile missionProfile, String returnProtectionMaterialId) {
        this(id, name, ownerEntityId, role, hullMaterialId, moduleIds, armorMaterialId, armorThicknessCm,
                hullCapacity, installationIds, missionProfile, returnProtectionMaterialId, null);
    }
    public ShipDesignSpecification(String id, String name, String ownerEntityId, String role, String hullMaterialId,
                                   List<String> moduleIds, String armorMaterialId, double armorThicknessCm,
                                   Integer hullCapacity, List<String> installationIds) {
        this(id, name, ownerEntityId, role, hullMaterialId, moduleIds, armorMaterialId, armorThicknessCm,
                hullCapacity, installationIds, ShipMissionProfile.GENERAL_PURPOSE, null);
    }
    public ShipDesignSpecification(String id, String name, String ownerEntityId, String role, String hullMaterialId,
                                   List<String> moduleIds, String armorMaterialId, double armorThicknessCm, Integer hullCapacity) {
        this(id, name, ownerEntityId, role, hullMaterialId, moduleIds, armorMaterialId, armorThicknessCm, hullCapacity, List.of(), ShipMissionProfile.GENERAL_PURPOSE, null);
    }
    public ShipDesignSpecification(String id, String name, String ownerEntityId, String role, String hullMaterialId,
                                   List<String> moduleIds, String armorMaterialId, double armorThicknessCm) {
        this(id, name, ownerEntityId, role, hullMaterialId, moduleIds, armorMaterialId, armorThicknessCm, null, List.of(), ShipMissionProfile.GENERAL_PURPOSE, null);
    }
    public ShipDesignSpecification(String id, String name, String ownerEntityId, String role, String hullMaterialId,
            List<String> moduleIds, String armorMaterialId, double armorThicknessCm, Integer hullCapacity,
            List<String> installationIds, ShipMissionProfile missionProfile) {
        this(id, name, ownerEntityId, role, hullMaterialId, moduleIds, armorMaterialId, armorThicknessCm,
                hullCapacity, installationIds, missionProfile, null);
    }
    public ShipDesignSpecification {
        moduleIds = moduleIds == null ? List.of() : List.copyOf(moduleIds);
        installationIds = installationIds == null ? List.of() : List.copyOf(installationIds);
        missionProfile = missionProfile == null ? ShipMissionProfile.GENERAL_PURPOSE : missionProfile;
        designation = designation == null ? ShipDesignDesignation.CIVILIAN : designation;
    }

    /** Compatibility input: computed stats and manufacturing metadata are deliberately ignored. */
    public static ShipDesignSpecification from(ShipDesign design) {
        if (design == null || design.isProprietaryCorporateDesign()) return null;
        return new ShipDesignSpecification(design.id(), design.name(), design.ownerEntityId(), ShipRole.GENERAL_PURPOSE,
                design.hullMaterialId(), design.equippedModuleIds(), design.armorMaterialId(), design.armorThicknessCm(), design.hullFrame() == null ? null : design.hullFrame().totalSlots(),
                design.assembly() == null ? List.of() : design.assembly().identities(), design.missionProfile(),
                design.returnProtectionMaterialId(), design.hullGeometry(), design.designation());
    }
}
