package edu.harvard.iq.dataverse.harvest.client;

import static java.util.Locale.ENGLISH;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.jupiter.api.Test;

public class HarvestTriggerTest {

    // -------------------- TESTS --------------------

    @Test
    public void getLabel__scheduled() {
        // when & then
        assertThat(HarvestTrigger.scheduled().getLabel(ENGLISH)).isEqualTo("scheduled");
    }

    @Test
    public void getLabel__manualNamesTheUser() {
        // when & then
        assertThat(HarvestTrigger.manual("Jan Kowalski").getLabel(new Locale("pl")))
                .isEqualTo("uruchomione ręcznie przez Jan Kowalski");
    }
}
