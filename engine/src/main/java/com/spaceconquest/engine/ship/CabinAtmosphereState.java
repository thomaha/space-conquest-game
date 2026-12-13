package com.spaceconquest.engine.ship;

import java.util.Map;
import java.util.TreeMap;
import com.spaceconquest.engine.PhysicalUnitRounding;

/** Gas physically inside a ship cabin, separate from the ship's resupply cargo. */
public record CabinAtmosphereState(Map<String, Double> gasKg) {
    public record Leakage(CabinAtmosphereState remainingAtmosphere, Map<String, Double> lostKg) {}
    public record Replenishment(CabinAtmosphereState atmosphere, Map<String, Double> remainingCargoKg,
                                Map<String, Double> transferredKg) {}

    public CabinAtmosphereState {
        gasKg = PhysicalUnitRounding.kilograms(gasKg);
        if (gasKg.entrySet().stream().anyMatch(entry -> entry.getKey() == null || entry.getKey().isBlank()
                || entry.getValue() == null || !Double.isFinite(entry.getValue()) || entry.getValue() < 0))
            throw new IllegalArgumentException("Invalid cabin atmosphere inventory");
    }

    public static CabinAtmosphereState empty() {
        return new CabinAtmosphereState(Map.of());
    }

    public double massKg() {
        return gasKg.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    /** Removes the requested technology-defined gas losses and reports any unavailable loss mass. */
    public Leakage leak(Map<String, Double> requestedLossKg) {
        var remaining = new TreeMap<>(gasKg);
        var lost = new TreeMap<String, Double>();
        if (requestedLossKg != null) requestedLossKg.forEach((gas, requested) -> {
            if (gas == null || gas.isBlank() || requested == null || !Double.isFinite(requested) || requested < 0)
                throw new IllegalArgumentException("Invalid cabin atmosphere leakage");
            double available = remaining.getOrDefault(gas, 0.0);
            double actual = PhysicalUnitRounding.kilograms(Math.min(available, requested));
            double stock = available - actual;
            if (stock <= 1e-9) remaining.remove(gas);
            else remaining.put(gas, stock);
            lost.put(gas, actual);
        });
        return new Leakage(new CabinAtmosphereState(remaining), Map.copyOf(lost));
    }

    /** Transfers only locally carried gas into the cabin up to its technology-defined target inventory. */
    public Replenishment replenish(Map<String, Double> targetKg, Map<String, Double> cargoKg) {
        return replenish(targetKg, cargoKg, 1);
    }

    /** Applies an operating fraction to transfer capacity without changing the stored cargo balance. */
    public Replenishment replenish(Map<String, Double> targetKg, Map<String, Double> cargoKg,
                                   double transferFraction) {
        if (!Double.isFinite(transferFraction) || transferFraction < 0 || transferFraction > 1)
            throw new IllegalArgumentException("Invalid cabin atmosphere transfer fraction");
        var atmosphere = new TreeMap<>(gasKg);
        var cargo = validatedCargo(cargoKg);
        var transferred = new TreeMap<String, Double>();
        if (targetKg != null) targetKg.forEach((gas, target) -> {
            if (gas == null || gas.isBlank() || target == null || !Double.isFinite(target) || target < 0)
                throw new IllegalArgumentException("Invalid cabin atmosphere target");
            double deficit = Math.max(0, target - atmosphere.getOrDefault(gas, 0.0));
            double amount = PhysicalUnitRounding.kilograms(Math.min(deficit, cargo.getOrDefault(gas, 0.0) * transferFraction));
            if (amount <= 1e-9) return;
            atmosphere.merge(gas, amount, Double::sum);
            double remainingCargo = cargo.get(gas) - amount;
            if (remainingCargo <= 1e-9) cargo.remove(gas);
            else cargo.put(gas, remainingCargo);
            transferred.put(gas, amount);
        });
        return new Replenishment(new CabinAtmosphereState(atmosphere), Map.copyOf(cargo), Map.copyOf(transferred));
    }

    private static TreeMap<String, Double> validatedCargo(Map<String, Double> cargoKg) {
        var cargo = new TreeMap<String, Double>();
        if (cargoKg == null) return cargo;
        cargoKg.forEach((gas, amount) -> {
            if (gas == null || gas.isBlank() || amount == null || !Double.isFinite(amount) || amount < 0)
                throw new IllegalArgumentException("Invalid cabin atmosphere cargo");
            cargo.put(gas, PhysicalUnitRounding.kilograms(amount));
        });
        return cargo;
    }
}
