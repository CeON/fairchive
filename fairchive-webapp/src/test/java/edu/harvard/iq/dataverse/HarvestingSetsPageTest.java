package edu.harvard.iq.dataverse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import edu.harvard.iq.dataverse.harvest.server.OAISetServiceBean;
import edu.harvard.iq.dataverse.harvest.server.OaiSetException;
import edu.harvard.iq.dataverse.persistence.harvest.OAISet;
import edu.harvard.iq.dataverse.util.JsfHelper;

@ExtendWith(MockitoExtension.class)
class HarvestingSetsPageTest {

    private static final String SET_QUERY = "authorName:king";

    @InjectMocks
    private HarvestingSetsPage harvestingSetsPage;

    @Mock
    private OAISetServiceBean oaiSetService;

    // -------------------- TESTS --------------------

    @Test
    void displayIncludeHarvestedCheckbox__createMode() {
        // given
        harvestingSetsPage.initNewSet(null);

        // when & then
        assertThat(harvestingSetsPage.displayIncludeHarvestedCheckbox()).isTrue();
    }

    @Test
    void displayIncludeHarvestedCheckbox__editNamedSet() {
        // given
        harvestingSetsPage.editSet(givenNamedSet(false));

        // when & then
        assertThat(harvestingSetsPage.displayIncludeHarvestedCheckbox()).isTrue();
    }

    @Test
    void displayIncludeHarvestedCheckbox__editDefaultSet() {
        // given
        harvestingSetsPage.editSet(givenDefaultSet());

        // when & then
        assertThat(harvestingSetsPage.displayIncludeHarvestedCheckbox()).isTrue();
    }

    @Test
    void displayIncludeHarvestedCheckbox__viewMode() {
        // when & then
        assertThat(harvestingSetsPage.displayIncludeHarvestedCheckbox()).isFalse();
    }

    @Test
    void disableIncludeHarvestedCheckbox__queryNotValidated() {
        // given
        harvestingSetsPage.editSet(givenNamedSet(false));

        // when & then
        assertThat(harvestingSetsPage.disableIncludeHarvestedCheckbox()).isFalse();
    }

    @Test
    void disableIncludeHarvestedCheckbox__queryValidated() {
        // given
        harvestingSetsPage.editSet(givenNamedSet(false));
        harvestingSetsPage.setSetQueryValidated(true);

        // when & then
        assertThat(harvestingSetsPage.disableIncludeHarvestedCheckbox()).isTrue();
    }

    @Test
    void disableIncludeHarvestedCheckbox__editDefaultSet() {
        // given
        harvestingSetsPage.editSet(givenDefaultSet());

        // when & then
        assertThat(harvestingSetsPage.disableIncludeHarvestedCheckbox()).isFalse();
    }

    @Test
    void disableIncludeHarvestedCheckbox__createAfterEditingDefaultSet() {
        // given
        harvestingSetsPage.editSet(givenDefaultSet());
        harvestingSetsPage.initNewSet(null);
        harvestingSetsPage.setSetQueryValidated(true);

        // when & then
        assertThat(harvestingSetsPage.disableIncludeHarvestedCheckbox()).isTrue();
    }

    @Test
    void disableIncludeHarvestedCheckbox__setDeletedAfterCancelledEdit() {
        // given
        harvestingSetsPage.setConfiguredOAISets(new ArrayList<>());
        harvestingSetsPage.editSet(givenDefaultSet());
        harvestingSetsPage.setSelectedSet(givenNamedSet(false));
        try (MockedStatic<JsfHelper> jsfHelper = mockStatic(JsfHelper.class)) {
            harvestingSetsPage.deleteSet();
        }

        // when & then
        assertThat(harvestingSetsPage.disableIncludeHarvestedCheckbox()).isTrue();
    }

    @Test
    void initNewSet__includeHarvestedUnchecked() {
        // given
        harvestingSetsPage.setNewSetIncludeHarvested(true);

        // when
        harvestingSetsPage.initNewSet(null);

        // then
        assertThat(harvestingSetsPage.isNewSetIncludeHarvested()).isFalse();
    }

    @Test
    void initNewSet__selectedSetCleared() {
        // given
        harvestingSetsPage.editSet(givenDefaultSet());

        // when
        harvestingSetsPage.initNewSet(null);

        // then
        assertThat(harvestingSetsPage.getSelectedSet()).isNull();
    }

    @Test
    void editSet__includeHarvested() {
        // when
        harvestingSetsPage.editSet(givenNamedSet(true));

        // then
        assertThat(harvestingSetsPage.isNewSetIncludeHarvested()).isTrue();
    }

    @Test
    void saveSet__defaultSetIncludeHarvested() {
        // given
        OAISet defaultSet = givenDefaultSet();
        harvestingSetsPage.editSet(defaultSet);
        harvestingSetsPage.setNewSetIncludeHarvested(true);

        // when
        try (MockedStatic<JsfHelper> jsfHelper = mockStatic(JsfHelper.class)) {
            harvestingSetsPage.saveSet(null);
        }

        // then
        assertThat(defaultSet.isIncludeHarvested()).isTrue();
        verify(oaiSetService).save(defaultSet);
    }

    @Test
    void getSetInfoNumOfDatasets__includeHarvested() throws OaiSetException {
        // given
        when(oaiSetService.validateDefinitionQuery(SET_QUERY, true)).thenReturn(5);

        // when
        int count = harvestingSetsPage.getSetInfoNumOfDatasets(givenNamedSet(true));

        // then
        assertThat(count).isEqualTo(5);
    }

    @Test
    void getSetInfoNumOfDatasets__localOnly() throws OaiSetException {
        // given
        when(oaiSetService.validateDefinitionQuery(SET_QUERY, false)).thenReturn(2);

        // when
        int count = harvestingSetsPage.getSetInfoNumOfDatasets(givenNamedSet(false));

        // then
        assertThat(count).isEqualTo(2);
    }

    @Test
    void validateSetQuery__includeHarvested() throws OaiSetException {
        // given
        harvestingSetsPage.setNewSetQuery(SET_QUERY);
        harvestingSetsPage.setNewSetIncludeHarvested(true);
        when(oaiSetService.validateDefinitionQuery(SET_QUERY, true)).thenReturn(3);

        // when
        harvestingSetsPage.validateSetQuery();

        // then
        assertThat(harvestingSetsPage.getSetQueryResult()).isEqualTo(3);
    }

    // -------------------- PRIVATE --------------------

    private OAISet givenNamedSet(boolean includeHarvested) {
        OAISet oaiSet = new OAISet();
        oaiSet.setSpec("named");
        oaiSet.setDefinition(SET_QUERY);
        oaiSet.setIncludeHarvested(includeHarvested);
        return oaiSet;
    }

    private OAISet givenDefaultSet() {
        OAISet oaiSet = new OAISet();
        oaiSet.setSpec(OAISet.DEFAULT_SET_SPEC_NAME);
        oaiSet.setDefinition("");
        return oaiSet;
    }
}
