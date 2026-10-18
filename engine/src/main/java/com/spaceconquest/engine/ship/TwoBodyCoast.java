package com.spaceconquest.engine.ship;

import static com.spaceconquest.engine.ship.VectorFlight.*;

/** Exact elliptic coasting when the entire orbit stays inside the existing gravity domain. */
final class TwoBodyCoast {
    record Motion(LocalSiteGeometry.Point position, LocalSiteGeometry.Point velocity) {}
    private TwoBodyCoast() {}

    static Motion advance(LocalSiteGeometry.Point position, LocalSiteGeometry.Point velocity,
                          TwoBodyFlight.Gravity gravity, double seconds) {
        double radius = norm(position), speedSquared = dot(velocity, velocity), mu = gravity.gravitationalParameter();
        double alpha = 2 / radius - speedSquared / mu;
        if (!Double.isFinite(alpha) || alpha <= 0) return null;
        double radial = dot(position, velocity);
        double angularSquared = dot(cross(position, velocity), cross(position, velocity));
        double eccentricitySquared = 1 - angularSquared * alpha / mu;
        if (!Double.isFinite(eccentricitySquared) || eccentricitySquared >= 1) return null;
        double eccentricity = Math.sqrt(Math.max(0, eccentricitySquared));
        double periapsis = (1 - eccentricity) / alpha, apoapsis = (1 + eccentricity) / alpha;
        if (periapsis <= gravity.minimumRadiusMeters() + 1 || apoapsis >= gravity.maximumRadiusMeters() - 1
                || Math.sqrt(mu * (2 / periapsis - alpha)) >= InterstellarTravel.MAX_CRUISE_MPS) return null;
        double rootMu = Math.sqrt(mu), period = 2 * Math.PI / (rootMu * alpha * Math.sqrt(alpha));
        double time = seconds % period, chi = rootMu * alpha * time;
        boolean converged = false;
        for (int iteration = 0; iteration < 40; iteration++) {
            double z = alpha * chi * chi, c = c(z), s = s(z);
            double residual = radial / rootMu * chi * chi * c + (1 - alpha * radius) * chi * chi * chi * s
                    + radius * chi - rootMu * time;
            if (Math.abs(residual) <= rootMu * 1e-10) { converged = true; break; }
            double derivative = radial / rootMu * chi * (1 - z * s) + (1 - alpha * radius) * chi * chi * c + radius;
            if (!Double.isFinite(derivative) || derivative <= 0) return null;
            chi -= residual / derivative;
            if (!Double.isFinite(chi)) return null;
        }
        if (!converged) return null;
        double z = alpha * chi * chi, c = c(z), s = s(z);
        double f = 1 - chi * chi / radius * c, g = time - chi * chi * chi / rootMu * s;
        var nextPosition = add(scale(position, f), scale(velocity, g));
        double nextRadius = norm(nextPosition);
        double fdot = rootMu / (nextRadius * radius) * (alpha * chi * chi * chi * s - chi);
        double gdot = 1 - chi * chi / nextRadius * c;
        var nextVelocity = add(scale(position, fdot), scale(velocity, gdot));
        if (!Double.isFinite(nextRadius) || nextRadius <= gravity.minimumRadiusMeters()
                || nextRadius >= gravity.maximumRadiusMeters() || !Double.isFinite(norm(nextVelocity))) return null;
        return new Motion(nextPosition, nextVelocity);
    }

    private static double c(double z) {
        return z < 1e-6 ? .5 - z / 24 + z * z / 720 - z * z * z / 40320
                : (1 - Math.cos(Math.sqrt(z))) / z;
    }
    private static double s(double z) {
        double root = Math.sqrt(z);
        return z < 1e-6 ? 1.0 / 6 - z / 120 + z * z / 5040 - z * z * z / 362880
                : (root - Math.sin(root)) / (root * root * root);
    }
    private static double dot(LocalSiteGeometry.Point a, LocalSiteGeometry.Point b) {
        return a.xMeters() * b.xMeters() + a.yMeters() * b.yMeters() + a.zMeters() * b.zMeters();
    }
    private static LocalSiteGeometry.Point cross(LocalSiteGeometry.Point a, LocalSiteGeometry.Point b) {
        return new LocalSiteGeometry.Point(a.yMeters() * b.zMeters() - a.zMeters() * b.yMeters(),
                a.zMeters() * b.xMeters() - a.xMeters() * b.zMeters(), a.xMeters() * b.yMeters() - a.yMeters() * b.xMeters());
    }
}
