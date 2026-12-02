package edu.harvard.iq.dataverse.api;

import static org.assertj.core.api.Assertions.assertThat;

import javax.json.Json;
import javax.json.JsonObject;

import org.junit.jupiter.api.Test;

import edu.harvard.iq.dataverse.persistence.harvest.OAISet;

class HarvestingServerTest {

    // -------------------- TESTS --------------------

    @Test
    void oaiSetAsJson__includeHarvested() {
        // given
        OAISet oaiSet = new OAISet();
        oaiSet.setSpec("aggregated");
        oaiSet.setName("aggregated");
        oaiSet.setDescription("");
        oaiSet.setDefinition("*:*");
        oaiSet.setIncludeHarvested(true);

        // when
        JsonObject json = HarvestingServer.oaiSetAsJson(oaiSet).build();

        // then
        assertThat(json.getBoolean("includeHarvested")).isTrue();
        assertThat(json.getString("definition")).isEqualTo("*:*");
    }

    @Test
    void hasValidFieldTypes() {
        // given
        JsonObject json = Json.createObjectBuilder()
                .add("name", "aggregated")
                .add("definition", "*:*")
                .add("includeHarvested", true)
                .build();

        // when & then
        assertThat(HarvestingServer.hasValidFieldTypes(json)).isTrue();
    }

    @Test
    void hasValidFieldTypes__absentFields() {
        // when & then
        assertThat(HarvestingServer.hasValidFieldTypes(Json.createObjectBuilder().build())).isTrue();
    }

    @Test
    void hasValidFieldTypes__includeHarvestedNotBoolean() {
        // given
        JsonObject json = Json.createObjectBuilder().add("includeHarvested", "yes").build();

        // when & then
        assertThat(HarvestingServer.hasValidFieldTypes(json)).isFalse();
    }

    @Test
    void hasValidFieldTypes__definitionNotString() {
        // given
        JsonObject json = Json.createObjectBuilder().add("definition", 1).build();

        // when & then
        assertThat(HarvestingServer.hasValidFieldTypes(json)).isFalse();
    }
}
