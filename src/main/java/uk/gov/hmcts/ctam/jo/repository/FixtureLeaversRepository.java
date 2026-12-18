package uk.gov.hmcts.ctam.jo.repository;

import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Repository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.ctam.jo.config.LeaversProperties;
import uk.gov.hmcts.ctam.jo.entity.LeaverRecord;
import uk.gov.hmcts.ctam.jo.entity.OfficeHolder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Loads the configured leavers fixture once, at start-up, validates it and holds it in its FR-012 order (017 research
 * R3, data-model.md § 4 and § 5). An invalid fixture throws {@link IllegalStateException}, so the service never starts
 * with data it hasn't checked (FR-036).
 *
 * <p>It takes the People repository, so Spring loads and validates the office holders first, and a leaver may share
 * no identifier with any of them (L-8).
 */
@Repository
public class FixtureLeaversRepository implements LeaversRepository {

    private static final Comparator<LeaverRecord> LEAVER_ORDER =
            Comparator.comparing(LeaverRecord::getLeftOn).thenComparing(LeaverRecord::getId);

    private final List<LeaverRecord> leavers;

    public FixtureLeaversRepository(LeaversProperties properties, PeopleRepository people,
                                    ResourceLoader resourceLoader, JsonMapper jsonMapper) {
        String fixture = properties.fixture();
        List<LeaverRecord> loaded;
        try {
            loaded = load(fixture, people.findAll(), resourceLoader, StrictFixtureJson.mapper(jsonMapper));
        } catch (FixtureRuleException broken) {
            // The rule's message is the whole diagnosis; its stack is only the validator's.
            throw new IllegalStateException("Invalid leavers fixture " + fixture + ": " + broken.getMessage());
        }
        List<LeaverRecord> ordered = new ArrayList<>(loaded);
        ordered.sort(LEAVER_ORDER);
        this.leavers = List.copyOf(ordered);
    }

    @Override
    public List<LeaverRecord> findAll() {
        return leavers;
    }

    private static List<LeaverRecord> load(String fixture, List<OfficeHolder> officeHolders,
                                           ResourceLoader resourceLoader, JsonMapper mapper) {
        // L-1: the fixture exists and is a JSON array, possibly empty.
        JsonNode array = FixtureShape.readArray(fixture, resourceLoader, mapper, "leavers");
        LeaversDatasetValidator validator = new LeaversDatasetValidator(officeHolders);
        List<LeaverRecord> leavers = new ArrayList<>();
        for (int position = 1; position <= array.size(); position++) {
            JsonNode node = array.get(position - 1);
            validator.checkShape(node, position);
            LeaverRecord record;
            try {
                record = mapper.treeToValue(node, LeaverRecord.class);
            } catch (JacksonException e) {
                throw LeaversDatasetValidator.atPosition(position, e.getOriginalMessage());
            }
            validator.checkRecord(record);
            leavers.add(record);
        }
        return leavers;
    }
}
