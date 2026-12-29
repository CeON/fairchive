package edu.harvard.iq.dataverse.harvest.client;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;
import io.vavr.control.Option;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptyMap;
import static java.util.Collections.singletonList;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toSet;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.trimToEmpty;

/**
 * Configuration of a DataCite harvesting client: the DOIs it imports, the
 * DataCite search whose matches it imports, and the DOIs it never imports.
 * Stored with the client as JSON
 * ({@link HarvestingClient#getHarvesterConfig()}), read by the DataCite
 * harvester on every run.
 */
public class DataciteHarvesterConfig {

    private static final String DOI_PART_SEPARATOR = "/";

    /**
     * What may precede a DOI given as a link or with its scheme:
     * {@code https://doi.org/}, {@code http://dx.doi.org/}, {@code doi:}.
     */
    private static final Pattern DOI_PREFIX = Pattern.compile("^(?i)(https?://(dx\\.)?doi\\.org/|doi:)");

    /**
     * Prefix of the DataCite paging parameters ({@code page[size]},
     * {@code page[cursor]}, {@code page[number]}), which the harvester sets
     * itself.
     */
    private static final String PAGING_PARAM_PREFIX = "page[";

    static final int DEFAULT_MAX_RECORDS = 100_000;

    static final String RESOURCE_TYPE_PARAM = "resource-type-id";

    static final String DEFAULT_RESOURCE_TYPE = "dataset";

    /**
     * Identifiers of the DataCite {@code resourceTypeGeneral} values, as
     * the {@value #RESOURCE_TYPE_PARAM} parameter of {@code GET /dois}
     * takes them.
     */
    public static final List<String> RESOURCE_TYPES = asList(
            "audiovisual", "award", "book", "book-chapter", "collection", "computational-notebook",
            "conference-paper", "conference-proceeding", "data-paper", "dataset", "dissertation", "event",
            "image", "instrument", "interactive-resource", "journal", "journal-article", "model",
            "output-management-plan", "peer-review", "physical-object", "poster", "preprint", "presentation",
            "project", "report", "service", "software", "sound", "standard", "study-registration", "text",
            "workflow", "other");

    static final String RESOURCE_TYPE_SEPARATOR = ",";

    private List<String> dois;

    private List<String> excludedDois;

    private Map<String, String> queryParams;

    private List<String> resourceTypes;

    private Integer maxRecords;

    // -------------------- GETTERS --------------------

    /**
     * Full DOIs imported on every run, each as {@code <authority>/<id>}.
     */
    public List<String> getDois() {
        return Option.of(dois).getOrElse(emptyList());
    }

    /**
     * Full DOIs never imported, even if the search matches them, each as
     * {@code <authority>/<id>}; a dataset harvested earlier from one of them
     * is removed by the next harvest. Applied to the records DataCite
     * returns, never sent to DataCite, and compared regardless of case.
     */
    public List<String> getExcludedDois() {
        return excludedDois == null ? emptyList() : excludedDois;
    }

    /**
     * Parameters of the DataCite search whose matches are imported, sent to
     * {@code GET /dois} as they are; all of them must match (DataCite joins
     * them with AND). Empty when the client imports no search.
     *
     * @see #getSearchParams()
     */
    public Map<String, String> getQueryParams() {
        return Option.of(queryParams).getOrElse(emptyMap());
    }

    /**
     * Resource types the search is limited to, a record matching any of
     * them; {@value #DEFAULT_RESOURCE_TYPE} alone when the configuration
     * sets none. They limit only the search, never the listed DOIs.
     *
     * @see #getSearchParams()
     */
    public List<String> getResourceTypes() {
        return resourceTypes == null ? singletonList(DEFAULT_RESOURCE_TYPE) : resourceTypes;
    }

    /**
     * Largest number of records the search may match: a harvest whose search
     * matches more fails before importing or removing anything. The search is
     * never truncated &ndash; a harvest removes every dataset its search no
     * longer returns, so a truncated search would remove the records beyond
     * the limit. {@value #DEFAULT_MAX_RECORDS} when the configuration sets
     * none, so that a mistaken query (DataCite ignores a parameter name it
     * does not know, which widens the search) cannot import a large part of
     * DataCite. The {@link #getExcludedDois() excluded DOIs} the search
     * matches count as well.
     */
    public int getMaxRecords() {
        return Option.of(maxRecords).getOrElse(DEFAULT_MAX_RECORDS);
    }

    /**
     * Largest number of records the search may match, as configured:
     * {@code null} when the configuration sets none, unlike
     * {@link #getMaxRecords()}, which then gives the default.
     */
    public Integer getConfiguredMaxRecords() {
        return maxRecords;
    }

    // -------------------- LOGIC --------------------

    /**
     * Reads the configuration stored with a client. The DOIs lose the
     * surrounding spaces and a {@code https://doi.org/} or {@code doi:}
     * prefix, and one listed twice, regardless of case, is kept once.
     *
     * @throws IllegalArgumentException when the JSON is blank or malformed
     */
    public static DataciteHarvesterConfig fromJson(String json) {
        if (isBlank(json)) {
            throw new IllegalArgumentException("Missing DataCite harvester configuration");
        }
        try {
            DataciteHarvesterConfig config = new Gson().fromJson(json, DataciteHarvesterConfig.class);
            // Gson fills in the fields directly, only the setters normalize the DOIs
            config.setDois(config.getDois());
            config.setExcludedDois(config.getExcludedDois());
            return config;
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("Malformed DataCite harvester configuration: " + e.getMessage(), e);
        }
    }

    /**
     * The configuration as JSON, in the form {@link #fromJson(String)} reads.
     */
    public String toJson() {
        return new Gson().toJson(this);
    }

    /**
     * {@link #getDois() The DOIs} split into authority and identifier.
     *
     * @throws IllegalArgumentException when a DOI has no slash
     */
    public List<DOIValue> getDoiValues() {
        return getDois().stream()
                .map(DOIValue::new)
                .collect(toList());
    }

    /**
     * The parameters actually sent to the DataCite search: the
     * {@link #getQueryParams() query parameters}, limited to the
     * {@link #getResourceTypes() resource types}
     * ({@code resource-type-id=dataset,software}) unless they name a
     * resource type themselves, as configurations written before the
     * resource types had their own field may.
     */
    public Map<String, String> getSearchParams() {
        Map<String, String> searchParams = new LinkedHashMap<>(getQueryParams());
        searchParams.putIfAbsent(RESOURCE_TYPE_PARAM, String.join(RESOURCE_TYPE_SEPARATOR, getResourceTypes()));
        return searchParams;
    }

    /**
     * Rejects a configuration that lists neither DOIs to import nor a search,
     * a DOI without a slash, a DOI both to import and to exclude, a paging
     * parameter (the harvester pages itself), a blank search value, a
     * {@code maxRecords} below 1 or given without a search (it limits only
     * the search, never the listed DOIs), and, when
     * there is a search, an empty or unknown resource type list (DataCite
     * matches nothing for an unknown type, so a harvest would remove every
     * dataset of the client) and resource types given both in their own
     * field and as the {@value #RESOURCE_TYPE_PARAM} parameter. Resource
     * types are not checked without a search: they limit only the search,
     * never the listed DOIs. Parameter
     * names are not checked otherwise: note that DataCite silently ignores a
     * name it does not know.
     *
     * @throws DataciteConflictingDoisException when DOIs are both to import
     *         and to exclude
     * @throws IllegalArgumentException naming the first problem found
     */
    public void validate() {
        if (hasNothingToHarvest()) {
            throw new IllegalArgumentException("Missing DOI's or query parameters");
        }
        getDoiValues();
        getExcludedDois().forEach(DOIValue::new);
        validateNoConflictingDois();
        for (Map.Entry<String, String> param : getQueryParams().entrySet()) {
            if (param.getKey().startsWith(PAGING_PARAM_PREFIX)) {
                throw new IllegalArgumentException("DataCite paging parameter not allowed, the harvester pages itself: "
                        + param.getKey());
            }
            if (isBlank(param.getValue())) {
                throw new IllegalArgumentException("Empty value of DataCite query parameter: " + param.getKey());
            }
        }
        if (maxRecords != null) {
            if (maxRecords < 1) {
                throw new IllegalArgumentException("maxRecords must be at least 1, was: " + maxRecords);
            }
            if (getQueryParams().isEmpty()) {
                throw new IllegalArgumentException("maxRecords applies only to queryParams, which are missing");
            }
        }
        validateResourceTypes();
    }

    // -------------------- PRIVATE --------------------

    private boolean hasNothingToHarvest() {
        return getDois().isEmpty() && getQueryParams().isEmpty();
    }

    private void validateNoConflictingDois() {
        Set<String> excluded = getExcludedDois().stream()
                .map(DataciteHarvesterConfig::toLowerCase)
                .collect(toSet());
        List<String> conflicting = getDois().stream()
                .filter(doi -> excluded.contains(toLowerCase(doi)))
                .collect(toList());
        if (!conflicting.isEmpty()) {
            throw new DataciteConflictingDoisException(conflicting);
        }
    }

    private static String toLowerCase(String doi) {
        return doi.toLowerCase(Locale.ROOT);
    }

    /**
     * Strips the surrounding spaces and the prefix of each DOI, and keeps
     * only the first of those that differ at most in letter case.
     */
    private static List<String> normalizeDois(List<String> dois) {
        Set<String> seen = new HashSet<>();
        return dois.stream()
                .map(doi -> DOI_PREFIX.matcher(trimToEmpty(doi)).replaceFirst(""))
                .filter(doi -> seen.add(toLowerCase(doi)))
                .collect(toList());
    }

    private boolean limitsNoSearch() {
        return resourceTypes == null || getQueryParams().isEmpty();
    }

    private void validateResourceTypes() {
        if (limitsNoSearch()) {
            return;
        }
        if (resourceTypes.isEmpty()) {
            throw new IllegalArgumentException("At least one resource type must be selected");
        }
        for (String resourceType : resourceTypes) {
            if (!RESOURCE_TYPES.contains(resourceType)) {
                throw new IllegalArgumentException("Unknown DataCite resource type: " + resourceType);
            }
        }
        if (getQueryParams().containsKey(RESOURCE_TYPE_PARAM)) {
            throw new IllegalArgumentException("Resource types given both as resourceTypes and as the "
                    + RESOURCE_TYPE_PARAM + " query parameter");
        }
    }

    // -------------------- SETTERS --------------------

    public void setDois(List<String> dois) {
        this.dois = normalizeDois(dois);
    }

    public void setExcludedDois(List<String> excludedDois) {
        this.excludedDois = normalizeDois(excludedDois);
    }

    public void setQueryParams(Map<String, String> queryParams) {
        this.queryParams = queryParams;
    }

    public void setResourceTypes(List<String> resourceTypes) {
        this.resourceTypes = resourceTypes;
    }

    public void setMaxRecords(Integer maxRecords) {
        this.maxRecords = maxRecords;
    }

    // -------------------- INNER CLASSES --------------------

    public static class DOIValue {
        private final String authority;
        private final String id;

        // -------------------- CONSTRUCTORS --------------------

        public DOIValue(String authority, String id) {
            this.authority = authority;
            this.id = id;
        }

        /**
         * Splits a DOI at its first slash: the identifier part may contain
         * further slashes ({@code 10.5072/FK2/ABC}).
         */
        public DOIValue(String fullDoi) {
            String[] doiParts = fullDoi.split(DOI_PART_SEPARATOR, 2);
            if (doiParts.length != 2) {
                throw new IllegalArgumentException("Invalid DOI: " + fullDoi);
            }
            this.authority = doiParts[0];
            this.id = doiParts[1];
        }

        // -------------------- GETTERS --------------------

        public String getAuthority() {
            return authority;
        }

        public String getId() {
            return id;
        }

        public String getFull() {
            return authority + DOI_PART_SEPARATOR + id;
        }
    }
}
