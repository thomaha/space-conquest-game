package com.spaceconquest.engine.technology;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.HashMap;
import java.util.Map;

/** Expands compact, application-local generation deltas before technology data becomes runtime records. */
public final class TechnologyDataCompression {
    private static final String INHERITS_GENERATION = "inheritsGeneration";
    private static final String REPLACE_OBJECT = "$replace";

    private TechnologyDataCompression() {}

    public static void expand(java.util.List<JsonNode> technologies) {
        if (technologies == null) return;
        for (JsonNode technology : technologies) {
            if (!(technology instanceof ObjectNode object)) continue;
            expandDevelopment(object);
            JsonNode applications = object.path("applications");
            if (applications instanceof ArrayNode array)
                for (JsonNode application : array) expandApplication(application);
        }
    }

    /** Compacts full definitions and removes duplicate generation-one application recipes in a source tree. */
    public static void compact(java.util.List<JsonNode> technologies) {
        expand(technologies);
        for (JsonNode technology : technologies) {
            if (!(technology instanceof ObjectNode object)) continue;
            compactDevelopment(object);
            JsonNode applications = object.path("applications");
            if (applications instanceof ArrayNode array)
                for (JsonNode application : array) compactApplication(application);
        }
    }

    private static void expandApplication(JsonNode node) {
        if (!(node instanceof ObjectNode application)) return;
        expandDevelopment(application);
        JsonNode generations = application.path("development").path("generations");
        if (!application.has("productionRecipe") && generations.isArray() && !generations.isEmpty()) {
            JsonNode firstGenerationRecipe = generationRecipeAtLevel(generations, 1);
            if (firstGenerationRecipe.isObject())
                application.set("productionRecipe", firstGenerationRecipe.deepCopy());
        }
        JsonNode nested = application.path("applications");
        if (nested instanceof ArrayNode array)
            for (JsonNode child : array) expandApplication(child);
    }

    private static void compactApplication(JsonNode node) {
        if (!(node instanceof ObjectNode application)) return;
        compactDevelopment(application);
        JsonNode generations = application.path("development").path("generations");
        if (application.hasNonNull("productionRecipe") && generations.isArray()
                && application.path("productionRecipe").equals(generationRecipeAtLevel(generations, 1)))
            application.remove("productionRecipe");
        JsonNode nested = application.path("applications");
        if (nested instanceof ArrayNode array)
            for (JsonNode child : array) compactApplication(child);
    }

    private static JsonNode generationRecipeAtLevel(JsonNode generations, int level) {
        for (JsonNode generation : generations) {
            if (generation.path("level").asInt(-1) == level) return generation.path("recipe");
        }
        return JsonNodeFactory.instance.nullNode();
    }

    private static void expandDevelopment(ObjectNode definition) {
        JsonNode generations = definition.path("development").path("generations");
        if (!(generations instanceof ArrayNode array)) return;
        Map<Integer, ObjectNode> expandedByLevel = new HashMap<>();
        for (int index = 0; index < array.size(); index++) {
            JsonNode source = array.get(index);
            if (!(source instanceof ObjectNode generation)) continue;
            int level = generation.path("level").asInt(-1);
            ObjectNode expanded = expandGeneration(generation, expandedByLevel, level);
            if (expandedByLevel.putIfAbsent(level, expanded) != null)
                throw new IllegalArgumentException("Duplicate technology generation level " + level);
            array.set(index, expanded);
        }
    }

    private static ObjectNode expandGeneration(ObjectNode source, Map<Integer, ObjectNode> expandedByLevel,
                                                int level) {
        if (level < 0) throw new IllegalArgumentException("Technology generation cannot have a negative level");
        JsonNode inheritance = source.get(INHERITS_GENERATION);
        if (inheritance == null) return source.deepCopy();
        if (!inheritance.canConvertToInt())
            throw new IllegalArgumentException("inheritsGeneration must be an integer at level " + level);
        int baseLevel = inheritance.asInt();
        ObjectNode base = expandedByLevel.get(baseLevel);
        if (base == null || baseLevel >= level)
            throw new IllegalArgumentException("Generation " + level + " inherits an unavailable generation " + baseLevel);
        ObjectNode patch = source.deepCopy();
        patch.remove(INHERITS_GENERATION);
        return merge(base, patch);
    }

    private static ObjectNode merge(ObjectNode base, ObjectNode patch) {
        ObjectNode merged = base.deepCopy();
        patch.fields().forEachRemaining(entry -> {
            JsonNode current = merged.get(entry.getKey());
            JsonNode replacement = entry.getValue();
            if (replacement instanceof ObjectNode replacementObject && isReplacement(replacementObject))
                merged.set(entry.getKey(), replacementObject.get(REPLACE_OBJECT).deepCopy());
            else if (current instanceof ObjectNode currentObject && replacement instanceof ObjectNode patchObject)
                merged.set(entry.getKey(), merge(currentObject, patchObject));
            else merged.set(entry.getKey(), replacement.deepCopy());
        });
        return merged;
    }

    private static void compactDevelopment(ObjectNode definition) {
        JsonNode generations = definition.path("development").path("generations");
        if (!(generations instanceof ArrayNode array) || array.size() < 2) return;
        JsonNode previous = array.get(0).deepCopy();
        for (int index = 1; index < array.size(); index++) {
            JsonNode current = array.get(index).deepCopy();
            if (!(previous instanceof ObjectNode previousObject) || !(current instanceof ObjectNode currentObject)) {
                previous = current;
                continue;
            }
            if (!sameFieldNames(previousObject, currentObject)) {
                previous = current;
                continue;
            }
            JsonNode delta = difference(previousObject, currentObject);
            if (delta instanceof ObjectNode objectDelta) {
                int previousLevel = previousObject.path("level").asInt(-1);
                objectDelta.put(INHERITS_GENERATION, previousLevel);
                if (objectDelta.toString().length() < currentObject.toString().length())
                    array.set(index, objectDelta);
            }
            previous = current;
        }
    }

    private static JsonNode difference(JsonNode base, JsonNode target) {
        if (base.equals(target)) return null;
        if (!(target instanceof ObjectNode targetObject)) return target.deepCopy();
        if (!(base instanceof ObjectNode baseObject) || !sameFieldNames(baseObject, targetObject))
            return replaceObject(target);
        ObjectNode delta = targetObject.objectNode();
        targetObject.fields().forEachRemaining(entry -> {
            JsonNode changed = difference(baseObject.get(entry.getKey()), entry.getValue());
            if (changed != null) delta.set(entry.getKey(), changed);
        });
        return delta;
    }

    private static ObjectNode replaceObject(JsonNode target) {
        ObjectNode replacement = JsonNodeFactory.instance.objectNode();
        replacement.set(REPLACE_OBJECT, target.deepCopy());
        return replacement;
    }

    private static boolean isReplacement(ObjectNode node) {
        return node.size() == 1 && node.has(REPLACE_OBJECT);
    }

    private static boolean sameFieldNames(ObjectNode left, ObjectNode right) {
        if (left.size() != right.size()) return false;
        var names = new java.util.HashSet<String>();
        left.fieldNames().forEachRemaining(names::add);
        var fields = right.fieldNames();
        while (fields.hasNext()) if (!names.contains(fields.next())) return false;
        return true;
    }
}
