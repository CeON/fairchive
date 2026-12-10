package edu.harvard.iq.dataverse.harvest.client;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

public class DataciteEnvironmentTest {

    // -------------------- TESTS --------------------

    @ParameterizedTest
    @ValueSource(strings = {"https://api.datacite.org", "https://api.datacite.org/",
            " HTTPS://API.DataCite.org// "})
    public void of__production(String restApiUrl) {
        // when & then
        assertThat(DataciteEnvironment.of(restApiUrl)).isEqualTo(DataciteEnvironment.PRODUCTION);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://api.test.datacite.org", "https://API.TEST.datacite.org/"})
    public void of__test(String restApiUrl) {
        // when & then
        assertThat(DataciteEnvironment.of(restApiUrl)).isEqualTo(DataciteEnvironment.TEST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://api.datacite.org", "https://datacite-proxy.example.org",
            "https://api.datacite.org/dois"})
    public void of__other(String restApiUrl) {
        // when & then
        assertThat(DataciteEnvironment.of(restApiUrl)).isEqualTo(DataciteEnvironment.OTHER);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    public void of__notConfigured(String restApiUrl) {
        // when & then
        assertThat(DataciteEnvironment.of(restApiUrl)).isEqualTo(DataciteEnvironment.NOT_CONFIGURED);
    }
}
