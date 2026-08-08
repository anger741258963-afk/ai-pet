package com.virtualaipet.story.engine;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Collection;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Evaluates the deliberately small trigger DSL against already-loaded domain facts. */
@Component
public class StoryTriggerEvaluator {
    public boolean evaluate(JsonNode rule, Map<String, Object> facts) {
        if (rule == null || rule.isMissingNode() || rule.isEmpty()) return true;
        String operator = rule.path("operator").asText("AND");
        if ("AND".equals(operator)) {
            for (JsonNode child : rule.path("rules")) if (!evaluate(child, facts)) return false;
            return true;
        }
        if ("OR".equals(operator)) {
            for (JsonNode child : rule.path("rules")) if (evaluate(child, facts)) return true;
            return false;
        }
        if ("NOT".equals(operator)) return !evaluate(rule.path("rule"), facts);
        Object actual = facts.get(rule.path("field").asText());
        Object expected = scalar(rule.path("value"));
        return switch (operator) {
            case "EXISTS" -> actual != null;
            case "NOT_EXISTS" -> actual == null;
            case "EQ" -> equal(actual, expected);
            case "NE" -> !equal(actual, expected);
            case "GT" -> compare(actual, expected) > 0;
            case "GTE" -> compare(actual, expected) >= 0;
            case "LT" -> compare(actual, expected) < 0;
            case "LTE" -> compare(actual, expected) <= 0;
            case "IN" -> contains(expected, actual);
            case "NOT_IN" -> !contains(expected, actual);
            default -> throw new IllegalArgumentException("Unsupported story trigger operator: " + operator);
        };
    }

    private Object scalar(JsonNode value) {
        if (value == null || value.isNull() || value.isMissingNode()) return null;
        if (value.isNumber()) return value.numberValue();
        if (value.isBoolean()) return value.booleanValue();
        if (value.isArray()) return java.util.stream.StreamSupport.stream(value.spliterator(), false)
            .map(this::scalar).toList();
        return value.asText();
    }

    private boolean equal(Object left, Object right) {
        return left == null ? right == null : String.valueOf(left).equals(String.valueOf(right));
    }

    private int compare(Object left, Object right) {
        if (left == null || right == null) return -1;
        if (left instanceof Number || right instanceof Number) {
            return Double.compare(Double.parseDouble(String.valueOf(left)), Double.parseDouble(String.valueOf(right)));
        }
        return String.valueOf(left).compareTo(String.valueOf(right));
    }

    private boolean contains(Object values, Object actual) {
        return values instanceof Collection<?> collection && collection.stream().anyMatch(value -> equal(value, actual));
    }
}
