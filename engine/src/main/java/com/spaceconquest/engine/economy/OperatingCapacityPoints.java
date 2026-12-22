package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.ProductionEquipment;
import java.util.function.IntPredicate;

/** Fine operating steps based on the installed production-line scale shown in industry views. */
final class OperatingCapacityPoints {
    private OperatingCapacityPoints() {}

    static int forFacility(IndustrialFacility facility, int maximumWorkers) {
        if (maximumWorkers <= 0) return 0;
        ProductionEquipment equipment = facility.productionEquipment();
        if (equipment == null) return Math.min(ProductionEquipment.STANDARD_LINE_SIZE_MAX, maximumWorkers);
        long linePoints = (long) ProductionEquipment.STANDARD_LINE_SIZE_MAX * equipment.parallelLines();
        return (int) Math.max(1, Math.min(maximumWorkers, linePoints));
    }

    static int largestFundedPoint(int capacityPoints, IntPredicate isFunded) {
        int lastPoint = Math.max(0, capacityPoints - 1);
        int probe = 1;
        while (probe <= lastPoint) {
            if (isFunded.test(probe)) return largestFundedPoint(probe, lastPoint, isFunded);
            if (probe == lastPoint) break;
            probe = (int) Math.min(lastPoint, (long) probe * 2);
        }
        return 0;
    }

    private static int largestFundedPoint(int low, int high, IntPredicate isFunded) {
        int best = low;
        while (low <= high) {
            int middle = low + (high - low) / 2;
            if (isFunded.test(middle)) {
                best = middle;
                low = middle + 1;
            } else high = middle - 1;
        }
        return best;
    }

    static int workersAtPoint(int maximumWorkers, int point, int points) {
        if (maximumWorkers <= 0 || point <= 0 || points <= 0) return 0;
        double share = Math.clamp((double) point / points, 0, 1);
        int workers = (int) Math.ceil(maximumWorkers * share - 1e-9);
        return Math.max(1, Math.min(maximumWorkers, workers));
    }

    static int pointAtOrBelowWorkers(int maximumWorkers, int workers, int points) {
        if (maximumWorkers <= 0 || workers <= 0 || points <= 0) return 0;
        long boundedWorkers = Math.min(maximumWorkers, workers);
        return (int) Math.min(points, boundedWorkers * points / maximumWorkers);
    }

    static int stepToward(int currentPoint, int desiredPoint) {
        int current = Math.max(0, currentPoint);
        int desired = Math.max(0, desiredPoint);
        if (current < desired) return Math.min(desired, current + Math.max(1, current / 2));
        if (current > desired) return Math.max(desired, current - Math.max(1, current / 2));
        return current;
    }
}
