package com.spaceconquest.engine.technology;

/** The specific engineering generation quoted at project start; refinement cannot advance it. */
public record ResearchGeneration(int level, boolean refinement) {
    public ResearchGeneration { if (level < 1) throw new IllegalArgumentException("Research level must be positive"); }
}
