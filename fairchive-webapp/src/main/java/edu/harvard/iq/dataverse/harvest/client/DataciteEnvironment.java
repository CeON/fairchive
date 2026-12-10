package edu.harvard.iq.dataverse.harvest.client;

import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * The DataCite environment the DataCite REST API URL of the installation
 * points to, which DataCite harvesting clients read their records from.
 */
public enum DataciteEnvironment {

    PRODUCTION, TEST, OTHER, NOT_CONFIGURED;

    private static final String PRODUCTION_URL = "https://api.datacite.org";
    private static final String TEST_URL = "https://api.test.datacite.org";

    // -------------------- LOGIC --------------------

    /**
     * Recognises the environment of a DataCite REST API URL, ignoring
     * surrounding whitespace, trailing slashes and letter case.
     */
    public static DataciteEnvironment of(String restApiUrl) {
        if (isBlank(restApiUrl)) {
            return NOT_CONFIGURED;
        }
        String normalizedUrl = restApiUrl.trim().replaceAll("/+$", "").toLowerCase();
        if (PRODUCTION_URL.equals(normalizedUrl)) {
            return PRODUCTION;
        }
        return TEST_URL.equals(normalizedUrl) ? TEST : OTHER;
    }
}
