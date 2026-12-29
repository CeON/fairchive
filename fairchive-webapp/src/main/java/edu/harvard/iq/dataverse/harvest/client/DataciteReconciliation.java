package edu.harvard.iq.dataverse.harvest.client;

import edu.harvard.iq.dataverse.persistence.dataset.HarvestedDatasetState;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static java.util.stream.Collectors.toList;

/**
 * Compares the records a DataCite harvesting client finds at the source with
 * the datasets it harvested earlier: each record found is new, changed since
 * it was harvested, or unchanged, and every dataset whose record was not
 * found is to be removed. A record of an excluded DOI is treated as not
 * found. DOIs are compared case-insensitively.
 * <p>
 * Records are classified one by one as they arrive, so that a harvest need
 * not hold all of them; {@link #getRemoved()} is complete only after the last
 * record was classified.
 *
 * @author Arkadiusz Kowal
 */
public class DataciteReconciliation {

    private final Map<String, HarvestedDatasetState> harvested = new LinkedHashMap<>();

    private final Set<String> found = new HashSet<>();

    private final Set<String> excluded = new HashSet<>();

    // -------------------- CONSTRUCTORS --------------------

    /**
     * @param harvestedDatasets the datasets the client harvested earlier,
     *        empty for a client that has none (or is not saved yet)
     * @param excludedDois the DOIs the client never harvests
     */
    public DataciteReconciliation(List<HarvestedDatasetState> harvestedDatasets, List<String> excludedDois) {
        for (HarvestedDatasetState dataset : harvestedDatasets) {
            harvested.put(toKey(dataset.getHarvestIdentifier()), dataset);
        }
        for (String doi : excludedDois) {
            excluded.add(toKey(doi));
        }
    }

    // -------------------- LOGIC --------------------

    /**
     * Classifies a record found at the source and remembers it as found,
     * unless its DOI is excluded.
     *
     * @param doi the record's DOI
     * @param updated when DataCite last updated the record, in ISO 8601; a
     *        record whose time is missing or unreadable counts as changed
     * @return {@link RecordStatus#EXCLUDED} for an excluded DOI;
     *         {@link RecordStatus#DUPLICATE} for a DOI already classified in
     *         this run (listed in the configuration and matched by the query
     *         as well)
     */
    public RecordStatus classify(String doi, String updated) {
        String key = toKey(doi);
        if (excluded.contains(key)) {
            return RecordStatus.EXCLUDED;
        }
        if (!found.add(key)) {
            return RecordStatus.DUPLICATE;
        }
        HarvestedDatasetState dataset = harvested.get(key);
        if (dataset == null) {
            return RecordStatus.NEW;
        }
        return isUnchanged(dataset, updated) ? RecordStatus.UNCHANGED : RecordStatus.CHANGED;
    }

    /**
     * Whether the client never harvests the DOI.
     */
    public boolean isExcluded(String doi) {
        return excluded.contains(toKey(doi));
    }

    /**
     * The datasets whose records were not found or are excluded, in the
     * order the constructor received them.
     */
    public List<HarvestedDatasetState> getRemoved() {
        return harvested.entrySet().stream()
                .filter(entry -> !found.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .collect(toList());
    }

    /**
     * Reads DataCite's update time of a record.
     *
     * @return null when the time is missing or not in ISO 8601
     */
    public static Date toUpdateTime(String updated) {
        if (updated == null) {
            return null;
        }
        try {
            return Date.from(Instant.parse(updated));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    // -------------------- PRIVATE --------------------

    private static String toKey(String doi) {
        return Objects.toString(doi, "").toLowerCase(Locale.ROOT);
    }

    private static boolean isUnchanged(HarvestedDatasetState dataset, String updated) {
        Date remoteUpdateTime = toUpdateTime(updated);
        return remoteUpdateTime != null && dataset.getSourceUpdateTime() != null
                && remoteUpdateTime.getTime() == dataset.getSourceUpdateTime().getTime();
    }

    // -------------------- INNER CLASSES --------------------

    /**
     * What a re-harvest does with a record found at the source.
     */
    public enum RecordStatus {
        /** Not harvested yet: import it. */
        NEW,
        /** Harvested, changed at the source since: replace the dataset. */
        CHANGED,
        /** Harvested, not changed at the source since: leave it. */
        UNCHANGED,
        /** Already classified in this run: skip it. */
        DUPLICATE,
        /** Never harvested by the client: skip it, remove its dataset. */
        EXCLUDED
    }
}
