package dk.game.report;

import dk.game.common.GameException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Parts of a report a player can hide before sharing or forwarding it, and the report fields each removes.
 * Hidden fields become null; the client shows them as hidden.
 */
public final class ReportHiding {

    static final Map<String, List<String>> PARTS = Map.of(
            "attackerUnits", List.of("attackerSent", "attackerLost"),
            "attackerLosses", List.of("attackerLost"),
            "defenderUnits", List.of("defenderUnits", "defenderLost"),
            "defenderLosses", List.of("defenderLost"),
            "loot", List.of("loot", "carryCapacity"),
            "units", List.of("units"),
            "goods", List.of("goods", "lost"));

    private ReportHiding() {
    }

    /** Validated, de-duplicated parts in a stable order. */
    public static Set<String> parse(List<String> parts) {
        Set<String> out = new LinkedHashSet<>();
        if (parts != null) {
            for (String part : parts) {
                if (!PARTS.containsKey(part)) {
                    throw GameException.badRequest("unknown_report_part");
                }
                out.add(part);
            }
        }
        return out;
    }

    public static Set<String> fromColumn(String column) {
        Set<String> out = new LinkedHashSet<>();
        if (column != null && !column.isBlank()) {
            out.addAll(List.of(column.split(",")));
        }
        return out;
    }

    /** Sorted, so the same parts always give the same text (share links are reused by it). */
    public static String toColumn(Set<String> parts) {
        return String.join(",", new java.util.TreeSet<>(parts));
    }

    /** The report JSON with the given parts set to null. */
    public static String apply(JsonMapper json, String data, Set<String> parts) {
        if (parts.isEmpty()) {
            return data;
        }
        JsonNode tree = json.readTree(data);
        if (tree instanceof ObjectNode object) {
            for (String part : parts) {
                for (String field : PARTS.get(part)) {
                    if (object.has(field)) {
                        object.putNull(field);
                    }
                }
            }
        }
        return json.writeValueAsString(tree);
    }
}
