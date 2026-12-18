package uk.gov.hmcts.ctam.jo.repository;

import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.ctam.jo.util.StrictFormats;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * The shape checks shared by the fixture loaders that read a JSON array of records (017 research R2): the array
 * itself, and each record's keys, their kinds and which may be null. They run on the JSON tree before binding, since
 * a bound record can't tell a missing key from a null one.
 */
final class FixtureShape {

    /**
     * The JSON kinds a fixture value may have.
     */
    enum Kind {
        STRING("a string"), TEXT("a non-blank, trimmed string"), INTEGER("an integer"), BOOLEAN("a boolean"),
        DATE("a YYYY-MM-DD date"), ARRAY("an array");

        private final String description;

        Kind(String description) {
            this.description = description;
        }
    }

    /**
     * One required key: its kind, and whether it may be null.
     */
    record Key(Kind kind, boolean nullable) {
    }

    private FixtureShape() {
    }

    /**
     * The keys of one kind of record, in the fixture's key order, from (name, kind, nullable) triples.
     */
    static Map<String, Key> keys(Object... specs) {
        Map<String, Key> keys = new LinkedHashMap<>();
        for (int index = 0; index < specs.length; index += 3) {
            keys.put((String) specs[index], new Key((Kind) specs[index + 1], (Boolean) specs[index + 2]));
        }
        return keys;
    }

    /**
     * The fixture exists, is valid JSON and is an array, possibly empty.
     *
     * @param holds what the array holds, for the message "must be a JSON array of {@code holds}"
     */
    static JsonNode readArray(String fixture, ResourceLoader resourceLoader, JsonMapper mapper, String holds) {
        Resource resource = resourceLoader.getResource(fixture);
        if (!resource.exists()) {
            throw new FixtureRuleException("resource not found");
        }
        JsonNode array;
        try (InputStream in = resource.getInputStream()) {
            array = mapper.readTree(in);
        } catch (IOException | JacksonException e) {
            throw new FixtureRuleException("not valid JSON: " + e.getMessage());
        }
        if (array == null || !array.isArray()) {
            throw new FixtureRuleException("must be a JSON array of " + holds);
        }
        return array;
    }

    /**
     * Every key present, of its kind, null only where allowed, and no other key, in key order, so the first failure
     * is the same on every start.
     *
     * @param prefix put before each key's name in a message, such as {@code "entries[0]."} for a nested list
     * @param broken turns a rule into the exception, adding the record's owner
     */
    static void checkKeys(JsonNode node, Map<String, Key> keys, String prefix,
                          Function<String, FixtureRuleException> broken) {
        for (String name : node.propertyNames()) {
            if (!keys.containsKey(name)) {
                throw broken.apply(prefix + name + " is not a known key");
            }
        }
        keys.forEach((name, key) -> {
            JsonNode value = node.get(name);
            if (value == null || value.isNull() && !key.nullable()) {
                throw broken.apply(prefix + name + " is required");
            }
            if (!value.isNull() && !hasKind(value, key.kind())) {
                throw broken.apply(prefix + name + " must be " + key.kind().description);
            }
        });
    }

    private static boolean hasKind(JsonNode value, Kind kind) {
        return switch (kind) {
            case STRING -> value.isString();
            case TEXT -> value.isString() && !value.asString().isBlank()
                         && value.asString().equals(value.asString().strip());
            case INTEGER -> value.isIntegralNumber() && value.canConvertToLong();
            case BOOLEAN -> value.isBoolean();
            case DATE -> value.isString() && StrictFormats.strictDate(value.asString()).isPresent();
            case ARRAY -> value.isArray();
        };
    }
}
