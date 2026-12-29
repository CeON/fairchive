package edu.harvard.iq.dataverse.harvest.client;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static edu.harvard.iq.dataverse.harvest.client.DataciteHarvesterConfig.DEFAULT_RESOURCE_TYPE;
import static edu.harvard.iq.dataverse.harvest.client.DataciteHarvesterConfig.RESOURCE_TYPE_PARAM;
import static edu.harvard.iq.dataverse.harvest.client.DataciteHarvesterConfig.RESOURCE_TYPE_SEPARATOR;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toList;
import static org.apache.commons.lang3.StringUtils.defaultString;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

/**
 * Fields of the form of a DataCite harvesting client, as the user enters
 * them, converted to and from the {@link DataciteHarvesterConfig} stored
 * with the client. The query and the additional parameters together make up
 * the query parameters of the configuration; the additional parameters
 * ({@code name=value}) and the DOIs are entered one per line. The resource
 * types are selected from {@link DataciteHarvesterConfig#RESOURCE_TYPES}.
 */
public class DataciteHarvesterConfigForm implements Serializable {

    static final String QUERY_PARAM = "query";

    private static final String PARAM_SEPARATOR = "=";

    private static final String LINE_SEPARATOR = "\n";

    private static final Pattern LINE_BREAK = Pattern.compile("\\R");

    private String query;

    private List<String> resourceTypes = new ArrayList<>(singletonList(DEFAULT_RESOURCE_TYPE));

    private String additionalParams;

    private String dois;

    private String excludedDois;

    private Integer maxRecords;

    // -------------------- CONSTRUCTORS --------------------

    /**
     * An empty form, for a new client.
     */
    public DataciteHarvesterConfigForm() {
    }

    /**
     * The form filled in from the configuration of an existing client. A
     * {@value DataciteHarvesterConfig#RESOURCE_TYPE_PARAM} query parameter,
     * which a configuration written before the resource types had their own
     * field may hold, is moved to the resource types.
     */
    public DataciteHarvesterConfigForm(DataciteHarvesterConfig config) {
        this.query = config.getQueryParams().get(QUERY_PARAM);
        this.resourceTypes = Optional.ofNullable(config.getQueryParams().get(RESOURCE_TYPE_PARAM))
                .map(DataciteHarvesterConfigForm::splitResourceTypes)
                .orElseGet(() -> new ArrayList<>(config.getResourceTypes()));
        this.additionalParams = config.getQueryParams().entrySet().stream()
                .filter(param -> !hasOwnField(param.getKey()))
                .map(param -> param.getKey() + PARAM_SEPARATOR + param.getValue())
                .collect(joining(LINE_SEPARATOR));
        this.dois = String.join(LINE_SEPARATOR, config.getDois());
        this.excludedDois = String.join(LINE_SEPARATOR, config.getExcludedDois());
        this.maxRecords = config.getConfiguredMaxRecords();
    }

    // -------------------- GETTERS --------------------

    /**
     * The DataCite search query, sent as the {@value #QUERY_PARAM} parameter.
     */
    public String getQuery() {
        return query;
    }

    /**
     * The resource types the search is limited to, a record matching any of
     * them; {@value DataciteHarvesterConfig#DEFAULT_RESOURCE_TYPE} alone in
     * a new form.
     */
    public List<String> getResourceTypes() {
        return resourceTypes;
    }

    /**
     * The other parameters of the DataCite search, one {@code name=value}
     * per line.
     */
    public String getAdditionalParams() {
        return additionalParams;
    }

    /**
     * The DOIs imported on every run, one per line.
     */
    public String getDois() {
        return dois;
    }

    /**
     * The DOIs never imported, even if the query matches them, one per line.
     */
    public String getExcludedDois() {
        return excludedDois;
    }

    public Integer getMaxRecords() {
        return maxRecords;
    }

    // -------------------- LOGIC --------------------

    /**
     * The configuration the form describes, checked by
     * {@link DataciteHarvesterConfig#validate()}. Blank lines are skipped,
     * the values are trimmed, and a DOI loses a {@code https://doi.org/} or
     * {@code doi:} prefix.
     *
     * @throws IllegalArgumentException naming the first problem found: an
     *         additional parameter that is not {@code name=value}, is given
     *         twice, or is the query or the resource type, which have their
     *         own fields; no resource type selected; or any problem
     *         {@link DataciteHarvesterConfig#validate()} rejects
     */
    public DataciteHarvesterConfig toConfig() {
        Map<String, String> queryParams = new LinkedHashMap<>();
        if (isNotBlank(query)) {
            queryParams.put(QUERY_PARAM, query.trim());
        }
        nonBlankLines(additionalParams).forEach(line -> addAdditionalParam(queryParams, line));

        DataciteHarvesterConfig config = new DataciteHarvesterConfig();
        config.setQueryParams(queryParams);
        config.setResourceTypes(resourceTypes == null ? emptyList() : resourceTypes);
        config.setDois(nonBlankLines(dois).collect(toList()));
        config.setExcludedDois(nonBlankLines(excludedDois).collect(toList()));
        config.setMaxRecords(maxRecords);
        config.validate();
        return config;
    }

    // -------------------- PRIVATE --------------------

    private static void addAdditionalParam(Map<String, String> queryParams, String line) {
        String[] nameAndValue = line.split(PARAM_SEPARATOR, 2);
        String name = nameAndValue[0].trim();
        if (nameAndValue.length != 2 || name.isEmpty()) {
            throw new IllegalArgumentException("Additional parameter must be given as name=value: " + line);
        }
        if (QUERY_PARAM.equals(name)) {
            throw new IllegalArgumentException("The query has its own field, it is not an additional parameter");
        }
        if (RESOURCE_TYPE_PARAM.equals(name)) {
            throw new IllegalArgumentException("The resource types have their own field, they are not an additional"
                    + " parameter");
        }
        if (queryParams.containsKey(name)) {
            throw new IllegalArgumentException("Additional parameter given more than once: " + name);
        }
        queryParams.put(name, nameAndValue[1].trim());
    }

    private static boolean hasOwnField(String paramName) {
        return QUERY_PARAM.equals(paramName) || RESOURCE_TYPE_PARAM.equals(paramName);
    }

    /**
     * Splits a {@value DataciteHarvesterConfig#RESOURCE_TYPE_PARAM} value
     * into resource types, trimmed and lower-cased: DataCite matches them
     * regardless of case.
     */
    private static List<String> splitResourceTypes(String resourceTypeParam) {
        return Stream.of(resourceTypeParam.split(RESOURCE_TYPE_SEPARATOR))
                .map(resourceType -> resourceType.trim().toLowerCase(Locale.ROOT))
                .filter(resourceType -> !resourceType.isEmpty())
                .collect(toList());
    }

    private static Stream<String> nonBlankLines(String text) {
        return Stream.of(LINE_BREAK.split(defaultString(text)))
                .map(String::trim)
                .filter(line -> !line.isEmpty());
    }

    // -------------------- SETTERS --------------------

    public void setQuery(String query) {
        this.query = query;
    }

    public void setResourceTypes(List<String> resourceTypes) {
        this.resourceTypes = resourceTypes;
    }

    public void setAdditionalParams(String additionalParams) {
        this.additionalParams = additionalParams;
    }

    public void setDois(String dois) {
        this.dois = dois;
    }

    public void setExcludedDois(String excludedDois) {
        this.excludedDois = excludedDois;
    }

    public void setMaxRecords(Integer maxRecords) {
        this.maxRecords = maxRecords;
    }
}
