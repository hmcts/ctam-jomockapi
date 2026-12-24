package uk.gov.hmcts.ctam.jo.repository;

import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Repository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.ctam.jo.config.DeletedProperties;
import uk.gov.hmcts.ctam.jo.entity.DeletedRecord;
import uk.gov.hmcts.ctam.jo.entity.LeaverRecord;
import uk.gov.hmcts.ctam.jo.entity.OfficeHolder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Loads the configured deleted-records fixture once, at start-up, validates it and holds it in its FR-012 order (018
 * research R3, data-model.md § 4 and § 5). An invalid fixture throws {@link IllegalStateException}, so the service
 * never starts with data it hasn't checked (FR-036).
 *
 * <p>It takes the People and leavers repositories, so Spring loads and validates the office holders and the leavers
 * first, and a deleted record may share its personal_code with none of them (D-7). Neither of those repositories
 * learns about deleted records (FR-037).
 */
@Repository
public class FixtureDeletedRepository implements DeletedRepository {

    /**
     * By deleted_on, then personal_code as text ({@link String#compareTo}), never as a number (EC-011).
     */
    private static final Comparator<DeletedRecord> DELETED_ORDER =
            Comparator.comparing(DeletedRecord::getDeletedOn).thenComparing(DeletedRecord::getPersonalCode);

    private final List<DeletedRecord> records;

    public FixtureDeletedRepository(DeletedProperties properties, PeopleRepository people, LeaversRepository leavers,
                                    ResourceLoader resourceLoader, JsonMapper jsonMapper) {
        String fixture = properties.fixture();
        DeletedDatasetValidator validator = new DeletedDatasetValidator(
                people.findAll().stream().map(OfficeHolder::getPersonalCode).collect(Collectors.toSet()),
                leavers.findAll().stream().map(LeaverRecord::getPersonalCode).collect(Collectors.toSet()));
        List<DeletedRecord> loaded;
        try {
            loaded = load(fixture, validator, resourceLoader, StrictFixtureJson.mapper(jsonMapper));
        } catch (FixtureRuleException broken) {
            // The rule's message is the whole diagnosis; its stack is only the validator's.
            throw new IllegalStateException("Invalid deleted fixture " + fixture + ": " + broken.getMessage());
        }
        List<DeletedRecord> ordered = new ArrayList<>(loaded);
        ordered.sort(DELETED_ORDER);
        this.records = List.copyOf(ordered);
    }

    @Override
    public List<DeletedRecord> findAll() {
        return records;
    }

    private static List<DeletedRecord> load(String fixture, DeletedDatasetValidator validator,
                                            ResourceLoader resourceLoader, JsonMapper mapper) {
        // D-1: the fixture exists and is a JSON array, possibly empty.
        JsonNode array = FixtureShape.readArray(fixture, resourceLoader, mapper, "deleted records");
        List<DeletedRecord> loaded = new ArrayList<>();
        for (int position = 1; position <= array.size(); position++) {
            JsonNode node = array.get(position - 1);
            validator.checkShape(node, position);
            DeletedRecord deletedRecord;
            try {
                deletedRecord = mapper.treeToValue(node, DeletedRecord.class);
            } catch (JacksonException e) {
                throw DeletedDatasetValidator.atPosition(position, e.getOriginalMessage());
            }
            validator.checkRecord(deletedRecord);
            loaded.add(deletedRecord);
        }
        return loaded;
    }
}
