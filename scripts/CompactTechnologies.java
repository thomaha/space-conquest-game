import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.spaceconquest.engine.technology.TechnologyDataCompression;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Writes the technology catalog using application-local generation inheritance. */
public final class CompactTechnologies {
    private CompactTechnologies() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: CompactTechnologies <input.json> <output.json>");
        Path input = Path.of(args[0]);
        Path output = Path.of(args[1]);
        ObjectMapper mapper = new ObjectMapper();
        List<JsonNode> definitions = mapper.readValue(Files.readAllBytes(input), new TypeReference<>() {});
        TechnologyDataCompression.expand(definitions);
        List<JsonNode> expandedOriginal = definitions.stream().map(node -> (JsonNode) node.deepCopy()).toList();
        TechnologyDataCompression.compact(definitions);
        Files.writeString(output, format(definitions, mapper));
        List<JsonNode> roundTrip = mapper.readValue(Files.readAllBytes(output), new TypeReference<>() {});
        TechnologyDataCompression.expand(roundTrip);
        if (!expandedOriginal.equals(roundTrip)) throw new IllegalStateException("Compacted file changed technology data");
        System.out.printf("Verified %s (%d bytes; input %d bytes)%n", output, Files.size(output), Files.size(input));
    }

    private static String format(List<JsonNode> definitions, ObjectMapper mapper) throws Exception {
        StringBuilder json = new StringBuilder("[\n");
        for (int index = 0; index < definitions.size(); index++) {
            appendTechnology(json, (ObjectNode) definitions.get(index), mapper);
            json.append(index + 1 < definitions.size() ? ",\n" : "\n");
        }
        return json.append("]\n").toString();
    }

    private static void appendTechnology(StringBuilder json, ObjectNode technology,
                                         ObjectMapper mapper) throws Exception {
        json.append("  {");
        var fields = technology.fields();
        while (fields.hasNext()) {
            var field = fields.next();
            json.append("\n    ").append(mapper.writeValueAsString(field.getKey())).append(" : ");
            if (field.getKey().equals("applications") && field.getValue() instanceof ArrayNode applications)
                appendApplications(json, applications, mapper, 6);
            else json.append(mapper.writeValueAsString(field.getValue()));
            json.append(fields.hasNext() ? "," : "");
        }
        json.append("\n  }");
    }

    private static void appendApplications(StringBuilder json, ArrayNode applications,
                                           ObjectMapper mapper, int indent) throws Exception {
        if (applications.isEmpty()) {
            json.append("[]");
            return;
        }
        json.append("[\n");
        for (int index = 0; index < applications.size(); index++) {
            appendApplication(json, (ObjectNode) applications.get(index), mapper, indent + 2);
            json.append(index + 1 < applications.size() ? ",\n" : "\n");
        }
        appendIndent(json, indent - 2);
        json.append("]");
    }

    private static void appendApplication(StringBuilder json, ObjectNode application,
                                          ObjectMapper mapper, int indent) throws Exception {
        appendIndent(json, indent);
        json.append("{");
        var fields = application.fields();
        while (fields.hasNext()) {
            var field = fields.next();
            json.append("\n");
            appendIndent(json, indent + 2);
            json.append(mapper.writeValueAsString(field.getKey())).append(" : ");
            if (field.getKey().equals("applications") && field.getValue() instanceof ArrayNode applications)
                appendApplications(json, applications, mapper, indent + 4);
            else if (field.getKey().equals("development") && field.getValue() instanceof ObjectNode development)
                appendDevelopment(json, development, mapper, indent + 2);
            else json.append(mapper.writeValueAsString(field.getValue()));
            json.append(fields.hasNext() ? "," : "");
        }
        json.append("\n");
        appendIndent(json, indent);
        json.append("}");
    }

    private static void appendDevelopment(StringBuilder json, ObjectNode development,
                                          ObjectMapper mapper, int indent) throws Exception {
        json.append("{");
        var fields = development.fields();
        while (fields.hasNext()) {
            var field = fields.next();
            json.append("\n");
            appendIndent(json, indent + 2);
            json.append(mapper.writeValueAsString(field.getKey())).append(" : ");
            if (field.getKey().equals("generations") && field.getValue() instanceof ArrayNode generations)
                appendGenerations(json, generations, mapper, indent + 2);
            else json.append(mapper.writeValueAsString(field.getValue()));
            json.append(fields.hasNext() ? "," : "");
        }
        json.append("\n");
        appendIndent(json, indent);
        json.append("}");
    }

    private static void appendGenerations(StringBuilder json, ArrayNode generations,
                                         ObjectMapper mapper, int indent) throws Exception {
        if (generations.isEmpty()) {
            json.append("[]");
            return;
        }
        json.append("[\n");
        for (int index = 0; index < generations.size(); index++) {
            appendIndent(json, indent + 2);
            json.append(mapper.writeValueAsString(generations.get(index)));
            json.append(index + 1 < generations.size() ? ",\n" : "\n");
        }
        appendIndent(json, indent);
        json.append("]");
    }

    private static void appendIndent(StringBuilder json, int count) {
        json.append(" ".repeat(Math.max(0, count)));
    }
}
