package edu.harvard.iq.dataverse.settings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.MapMaxFitZoom;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;

@ExtendWith(MockitoExtension.class)
class SettingsWrapperTest {

    @Mock(answer = CALLS_REAL_METHODS)
    private SettingsServiceBean settingService;

    @InjectMocks
    private SettingsWrapper settingsWrapper;

    // -------------------- TESTS --------------------

    @Test
    void getMapMaxFitZoom__default_when_not_set() {
        // given
        mockMapMaxFitZoomSetting("");

        // when
        int zoom = settingsWrapper.getMapMaxFitZoom();

        // then
        assertThat(zoom).isEqualTo(13);
    }

    @Test
    void getMapMaxFitZoom__configured_value() {
        // given
        mockMapMaxFitZoomSetting("15");

        // when
        int zoom = settingsWrapper.getMapMaxFitZoom();

        // then
        assertThat(zoom).isEqualTo(15);
    }

    @Test
    void getMapMaxFitZoom__default_when_not_a_number() {
        // given
        mockMapMaxFitZoomSetting("street");

        // when
        int zoom = settingsWrapper.getMapMaxFitZoom();

        // then
        assertThat(zoom).isEqualTo(13);
    }

    // -------------------- PRIVATE --------------------

    private void mockMapMaxFitZoomSetting(String value) {
        doReturn(value).when(settingService).getValueForKey(MapMaxFitZoom);
    }
}
