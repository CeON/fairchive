package edu.harvard.iq.dataverse.harvest.client;

import edu.harvard.iq.dataverse.api.imports.ImportException;
import edu.harvard.iq.dataverse.persistence.user.GuestUser;
import edu.harvard.iq.dataverse.DataverseSession;
import edu.harvard.iq.dataverse.arquillian.facesmock.FacesContextMocker;
import edu.harvard.iq.dataverse.harvest.client.HarvestingClientsPage.PageMode;
import edu.harvard.iq.dataverse.harvest.client.oai.OaiHandler;
import edu.harvard.iq.dataverse.harvest.client.oai.OaiHandlerException;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestStyle;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestType;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;
import edu.harvard.iq.dataverse.settings.SettingsServiceBean;
import edu.harvard.iq.dataverse.timer.DataverseTimerServiceBean;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.dspace.xoai.model.oaipmh.MetadataFormat;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.faces.application.FacesMessage;
import javax.faces.component.UIInput;
import javax.faces.context.FacesContext;
import javax.faces.context.Flash;
import javax.faces.model.SelectItem;
import java.util.concurrent.Future;
import java.util.concurrent.CompletableFuture;
import java.util.List;
import java.util.Locale;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.DoiDataCiteRestApiUrl;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class HarvestingClientsPageTest {

    private static final String SERVER_URL = "https://oai.example.org/oai";

    @Mock
    private OaiHandler oaiHandler;

    private HarvestingClientsPage page;

    @BeforeEach
    public void setUp() throws Exception {
        page = new HarvestingClientsPage() {
            @Override
            OaiHandler createOaiHandler(String harvestingUrl) {
                return oaiHandler;
            }
        };
        page.setNewHarvestingUrl(SERVER_URL);
    }

    @AfterEach
    public void tearDown() {
        if (FacesContext.getCurrentInstance() != null) {
            FacesContext.getCurrentInstance().release();
        }
    }

    // -------------------- TESTS --------------------

    @Test
    public void validateServerUrlOAI__newClient() throws Exception {
        // given
        mockMetadataFormats();
        page.setPageMode(PageMode.CREATE);
        when(oaiHandler.listSets()).thenReturn(asList("setA", "setB"));

        // when
        boolean valid = page.validateServerUrlOAI();

        // then
        assertThat(valid).isTrue();
        assertThat(page.getOaiSetsSelectItems()).extracting(SelectItem::getValue)
                .containsExactly("setA", "setB");
    }

    @Test
    public void validateServerUrlOAI__editedClientWithSet() throws Exception {
        // given
        mockMetadataFormats();
        page.editClient(harvestingClient("setB"));
        when(oaiHandler.listSets()).thenReturn(asList("setA", "setB"));

        // when
        boolean valid = page.validateServerUrlOAI();

        // then
        assertThat(valid).isTrue();
        assertThat(page.getOaiSetsSelectItems()).extracting(SelectItem::getValue)
                .containsExactly("setA", "setB");
        assertThat(page.getNewOaiSet()).isEqualTo("setB");
    }

    @Test
    public void validateServerUrlOAI__editedClientWithoutSet() throws Exception {
        // given
        mockMetadataFormats();
        page.editClient(harvestingClient(null));
        when(oaiHandler.listSets()).thenReturn(asList("setA", "setB"));

        // when
        boolean valid = page.validateServerUrlOAI();

        // then
        assertThat(valid).isTrue();
        assertThat(page.getOaiSetsSelectItems()).extracting(SelectItem::getValue)
                .containsExactly("setA", "setB");
        assertThat(page.getNewOaiSet()).isEqualTo("none");
    }

    @Test
    public void validateServerUrlOAI__skipOaiSets() throws Exception {
        // given
        mockMetadataFormats();
        page.setPageMode(PageMode.CREATE);
        page.setSkipOaiSets(true);

        // when
        boolean valid = page.validateServerUrlOAI();

        // then
        assertThat(valid).isTrue();
        assertThat(page.getOaiSetsSelectItems()).isEmpty();
        verify(oaiHandler, never()).listSets();
    }

    @Test
    public void validateServerUrlOAI__skipOaiSets_editedClientWithSet() throws Exception {
        // given
        mockMetadataFormats();
        page.editClient(harvestingClient("storedSet"));
        page.setSkipOaiSets(true);

        // when
        boolean valid = page.validateServerUrlOAI();

        // then
        assertThat(valid).isTrue();
        assertThat(page.getOaiSetsSelectItems()).extracting(SelectItem::getValue)
                .containsExactly("storedSet");
        verify(oaiHandler, never()).listSets();
    }

    @Test
    public void validateServerUrlOAI__skipOaiSets_editedClientWithoutSet() throws Exception {
        // given
        mockMetadataFormats();
        page.editClient(harvestingClient(null));
        page.setSkipOaiSets(true);

        // when
        boolean valid = page.validateServerUrlOAI();

        // then
        assertThat(valid).isTrue();
        assertThat(page.getOaiSetsSelectItems()).isEmpty();
        verify(oaiHandler, never()).listSets();
    }

    @Test
    public void validateServerUrlOAI__skipOaiSets_serverWithoutMetadataFormats() throws Exception {
        // given
        FacesContext facesContext = FacesContextMocker.mockContext();
        when(facesContext.getExternalContext().getRequestLocale()).thenReturn(Locale.ENGLISH);
        page.setNewClientUrlInputField(mock(UIInput.class));
        page.setPageMode(PageMode.CREATE);
        page.setSkipOaiSets(true);
        when(oaiHandler.listMetadataFormats()).thenReturn(emptyList());

        // when
        boolean valid = page.validateServerUrlOAI();

        // then
        assertThat(valid).isFalse();
        assertThat(page.getOaiSetsSelectItems()).isNull();
        verify(oaiHandler, never()).listSets();
    }

    @Test
    public void displayOaiSetsHelpText__newClientOfServerWithSets() throws Exception {
        // given
        mockMetadataFormats();
        page.setPageMode(PageMode.CREATE);
        when(oaiHandler.listSets()).thenReturn(asList("setA", "setB"));
        page.validateServerUrlOAI();

        // when
        boolean displayed = page.displayOaiSetsHelpText();

        // then
        assertThat(displayed).isTrue();
    }

    @Test
    public void displayOaiSetsHelpText__newClient_skipOaiSets() throws Exception {
        // given
        mockMetadataFormats();
        page.setPageMode(PageMode.CREATE);
        page.setSkipOaiSets(true);
        page.validateServerUrlOAI();

        // when
        boolean displayed = page.displayOaiSetsHelpText();

        // then
        assertThat(displayed).isTrue();
    }

    @Test
    public void displayOaiSetsHelpText__editedClient() throws Exception {
        // given
        mockMetadataFormats();
        page.editClient(harvestingClient("setB"));
        when(oaiHandler.listSets()).thenReturn(asList("setA", "setB"));
        page.validateServerUrlOAI();

        // when
        boolean displayed = page.displayOaiSetsHelpText();

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void displayNoOaiSetsHelpText__newClientOfServerFailingToListSets() throws Exception {
        // given
        mockMetadataFormats();
        page.setPageMode(PageMode.CREATE);
        when(oaiHandler.listSets()).thenThrow(new OaiHandlerException("ListSets failed"));
        page.validateServerUrlOAI();

        // when
        boolean displayed = page.displayNoOaiSetsHelpText();

        // then
        assertThat(displayed).isTrue();
    }

    @Test
    public void displayNoOaiSetsHelpText__newClient_skipOaiSets() throws Exception {
        // given
        mockMetadataFormats();
        page.setPageMode(PageMode.CREATE);
        page.setSkipOaiSets(true);
        page.validateServerUrlOAI();

        // when
        boolean displayed = page.displayNoOaiSetsHelpText();

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void displayNoOaiSetsHelpText__editedClient() throws Exception {
        // given
        mockMetadataFormats();
        page.editClient(harvestingClient(null));
        when(oaiHandler.listSets()).thenReturn(emptyList());
        page.validateServerUrlOAI();

        // when
        boolean displayed = page.displayNoOaiSetsHelpText();

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void getHarvestTypeLabel__datacite() {
        // given
        FacesContext facesContext = FacesContextMocker.mockContext();
        when(facesContext.getExternalContext().getRequestLocale()).thenReturn(Locale.ENGLISH);

        // when
        String label = page.getHarvestTypeLabel(givenClientOfType(HarvestType.DATACITE_DOI));

        // then
        assertThat(label).isEqualTo("DataCite REST API");
    }

    @Test
    public void getHarvestTypeLabel__oai() {
        // given
        FacesContext facesContext = FacesContextMocker.mockContext();
        when(facesContext.getExternalContext().getRequestLocale()).thenReturn(Locale.ENGLISH);

        // when
        String label = page.getHarvestTypeLabel(givenClientOfType(HarvestType.OAI));

        // then
        assertThat(label).isEqualTo("OAI-PMH");
    }

    @Test
    public void displayHarvestingUrl__oaiClient() {
        // when
        boolean displayed = page.displayHarvestingUrl(givenClientOfType(HarvestType.OAI));

        // then
        assertThat(displayed).isTrue();
    }

    @Test
    public void displayHarvestingUrl__dataciteClient() {
        // when
        boolean displayed = page.displayHarvestingUrl(givenClientOfType(HarvestType.DATACITE_DOI));

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void displayDataciteTestEnvironmentBadge__dataciteClientOnTest() {
        // given
        mockDataciteRestApiUrlSetting("https://api.test.datacite.org");

        // when
        boolean displayed = page.displayDataciteTestEnvironmentBadge(givenClientOfType(HarvestType.DATACITE_DOI));

        // then
        assertThat(displayed).isTrue();
    }

    @Test
    public void displayDataciteTestEnvironmentBadge__dataciteClientOnProduction() {
        // given
        mockDataciteRestApiUrlSetting("https://api.datacite.org");

        // when
        boolean displayed = page.displayDataciteTestEnvironmentBadge(givenClientOfType(HarvestType.DATACITE_DOI));

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void displayDataciteTestEnvironmentBadge__oaiClient() {
        // when
        boolean displayed = page.displayDataciteTestEnvironmentBadge(givenClientOfType(HarvestType.OAI));

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void disableEditButton__idleOaiClient() {
        // when
        boolean disabled = page.disableEditButton(givenClientOfType(HarvestType.OAI));

        // then
        assertThat(disabled).isFalse();
    }

    @Test
    public void disableEditButton__oaiClientBeingHarvested() {
        // given
        HarvestingClient client = givenClientOfType(HarvestType.OAI);
        client.setHarvestingNow(true);

        // when
        boolean disabled = page.disableEditButton(client);

        // then
        assertThat(disabled).isTrue();
    }

    @Test
    public void disableEditButton__oaiClientBeingDeleted() {
        // given
        HarvestingClient client = givenClientOfType(HarvestType.OAI);
        client.setDeleteInProgress(true);

        // when
        boolean disabled = page.disableEditButton(client);

        // then
        assertThat(disabled).isTrue();
    }

    @Test
    public void disableEditButton__idleDataciteClient() {
        // when
        boolean disabled = page.disableEditButton(givenClientOfType(HarvestType.DATACITE_DOI));

        // then
        assertThat(disabled).isFalse();
    }

    @Test
    public void initNewDataciteClient__afterEditingClient() {
        // given
        page.editClient(givenDataciteClient());

        // when
        page.initNewDataciteClient(null);

        // then
        assertThat(page.isCreateMode()).isTrue();
        assertThat(page.isHarvestTypeDatacite()).isTrue();
        assertThat(page.getDataciteConfigForm().getQuery()).isNull();
    }

    @Test
    public void initNewClient__clearsClientOfCancelledEdit() {
        // given
        page.editClient(givenDataciteClient());

        // when
        page.initNewClient(null);

        // then
        assertThat(page.getSelectedClient()).isNull();
    }

    @Test
    public void initNewClient__leavesDeleteModeOfCancelledDeletion() {
        // given
        page.setClientForDelete(givenDataciteClient());

        // when
        page.initNewClient(null);

        // then
        assertThat(page.isDeleteMode()).isFalse();
    }

    @Test
    public void editClient__leavesDeleteModeOfCancelledDeletion() {
        // given
        page.setClientForDelete(givenDataciteClient());

        // when
        page.editClient(givenDataciteClient());

        // then
        assertThat(page.isDeleteMode()).isFalse();
    }

    @Test
    public void setClientForDelete__entersDeleteMode() {
        // given
        HarvestingClient client = givenDataciteClient();

        // when
        page.setClientForDelete(client);

        // then
        assertThat(page.isDeleteMode()).isTrue();
        assertThat(page.getSelectedClient()).isSameAs(client);
    }

    @Test
    public void initNewClient__afterDataciteClient() {
        // given
        page.initNewDataciteClient(null);

        // when
        page.initNewClient(null);

        // then
        assertThat(page.isHarvestTypeOAI()).isTrue();
    }

    @Test
    public void editClient__dataciteClient() {
        // when
        page.editClient(givenDataciteClient());

        // then
        assertThat(page.isEditMode()).isTrue();
        assertThat(page.isHarvestTypeDatacite()).isTrue();
        assertThat(page.getDataciteConfigForm().getQuery()).isEqualTo("publicationYear:2023");
    }

    @Test
    public void validateInitialSettings__newDataciteClient() throws Exception {
        // given
        page.initNewDataciteClient(null);
        page.setNewNickname("datacite");
        page.setSelectedDestinationDataverse(new Dataverse());
        page.harvestingClientService = mock(HarvestingClientDao.class);

        // when
        page.validateInitialSettings();

        // then
        assertThat(page.isCreateStepTwo()).isTrue();
        assertThat(page.isInitialSettingsValidated()).isTrue();
        verifyNoInteractions(oaiHandler);
    }

    @Test
    public void validateInitialSettings__editedDataciteClient() throws Exception {
        // given
        page.editClient(givenDataciteClient());

        // when
        page.validateInitialSettings();

        // then
        assertThat(page.isCreateStepTwo()).isTrue();
        verifyNoInteractions(oaiHandler);
    }

    @Test
    public void validateDataciteConfig__valid() {
        // given
        page.initNewDataciteClient(null);
        page.getDataciteConfigForm().setQuery("publicationYear:2023");

        // when
        page.validateDataciteConfig();

        // then
        assertThat(page.isCreateStepThree()).isTrue();
    }

    @Test
    public void validateDataciteConfig__conflictingDois_polishMessage() {
        // given
        mockPolishFacesContext();
        page.initNewDataciteClient(null);
        page.getDataciteConfigForm().setDois("10.5072/a");
        page.getDataciteConfigForm().setExcludedDois("10.5072/A");

        // when
        page.validateDataciteConfig();

        // then
        ArgumentCaptor<FacesMessage> message = ArgumentCaptor.forClass(FacesMessage.class);
        verify(FacesContext.getCurrentInstance()).addMessage(isNull(), message.capture());
        assertThat(message.getValue().getDetail()).isEqualTo("Te DOI s\u0105 jednocze\u015bnie na li\u015bcie"
                + " do zaimportowania i do wykluczenia: 10.5072/a. Usu\u0144 je z jednej z list.");
    }

    @Test
    public void validateDataciteConfig__invalid() {
        // given
        FacesContext facesContext = mockEnglishFacesContext();
        page.initNewDataciteClient(null);
        page.backToStepTwo();
        page.getDataciteConfigForm().setAdditionalParams("affiliation-country PL");

        // when
        page.validateDataciteConfig();

        // then
        assertThat(page.isCreateStepTwo()).isTrue();
        ArgumentCaptor<FacesMessage> message = ArgumentCaptor.forClass(FacesMessage.class);
        verify(facesContext).addMessage(isNull(), message.capture());
        assertThat(message.getValue().getSeverity()).isEqualTo(FacesMessage.SEVERITY_ERROR);
        assertThat(message.getValue().getSummary()).isEqualTo("Invalid DataCite configuration:");
        assertThat(message.getValue().getDetail())
                .isEqualTo("Additional parameter must be given as name=value: affiliation-country PL");
    }

    @Test
    public void createClient__dataciteClient() throws Exception {
        // given
        mockEnglishFacesContext();
        HarvestingClientsService harvestingClientsService = mockCreatedHarvestingClient();
        page.initNewDataciteClient(null);
        page.setNewNickname("datacite");
        page.setSelectedDestinationDataverse(new Dataverse());
        page.getDataciteConfigForm().setQuery("publicationYear:2023");
        page.getDataciteConfigForm().setDois("10.5072/ABC");

        // when
        page.createClient(null);

        // then
        HarvestingClient created = captureCreatedClient(harvestingClientsService);
        assertThat(created.getName()).isEqualTo("datacite");
        assertThat(created.getHarvestType()).isEqualTo(HarvestType.DATACITE_DOI);
        assertThat(created.getHarvestingUrl()).isNull();
        assertThat(created.getArchiveUrl()).isEqualTo("https://doi.org");
        assertThat(created.getMetadataPrefix()).isNull();
        assertThat(created.getHarvestStyle()).isEqualTo(HarvestStyle.DOI);
        DataciteHarvesterConfig config = DataciteHarvesterConfig.fromJson(created.getHarvesterConfig());
        assertThat(config.getQueryParams()).containsExactly(entry("query", "publicationYear:2023"));
        assertThat(config.getDois()).containsExactly("10.5072/ABC");
    }

    @Test
    public void createClient__oaiClient() throws Exception {
        // given
        mockEnglishFacesContext();
        HarvestingClientsService harvestingClientsService = mockCreatedHarvestingClient();
        page.initNewClient(null);
        page.setNewNickname("oai");
        page.setNewHarvestingUrl(SERVER_URL);
        page.setSelectedDestinationDataverse(new Dataverse());
        page.setNewOaiSet("setA");
        page.setNewMetadataFormat("oai_dc");

        // when
        page.createClient(null);

        // then
        HarvestingClient created = captureCreatedClient(harvestingClientsService);
        assertThat(created.getHarvestType()).isEqualTo(HarvestType.OAI);
        assertThat(created.getHarvestingUrl()).isEqualTo(SERVER_URL);
        assertThat(created.getArchiveUrl()).isEqualTo("https://oai.example.org");
        assertThat(created.getHarvestingSet()).isEqualTo("setA");
        assertThat(created.getMetadataPrefix()).isEqualTo("oai_dc");
        assertThat(created.getHarvestStyle()).isEqualTo(HarvestStyle.DATAVERSE);
        assertThat(created.getHarvesterConfig()).isNull();
    }

    @Test
    public void createClient__weeklySchedule() throws Exception {
        // given
        mockEnglishFacesContext();
        HarvestingClientsService harvestingClientsService = mockCreatedHarvestingClient();
        page.initNewDataciteClient(null);
        page.setNewNickname("datacite");
        page.setSelectedDestinationDataverse(new Dataverse());
        page.getDataciteConfigForm().setQuery("publicationYear:2023");
        page.setHarvestingScheduleRadio(2);
        page.setNewHarvestingScheduleDayOfWeek("Monday");
        page.setNewHarvestingScheduleTimeOfDay("3");
        page.setHarvestingScheduleRadioAMPM(1);

        // when
        page.createClient(null);

        // then
        HarvestingClient created = captureCreatedClient(harvestingClientsService);
        assertThat(created.isScheduled()).isTrue();
        assertThat(created.getSchedulePeriod()).isEqualTo(HarvestingClient.SCHEDULE_PERIOD_WEEKLY);
        assertThat(created.getScheduleDayOfWeek()).isEqualTo(1);
        assertThat(created.getScheduleHourOfDay()).isEqualTo(15);
    }

    @Test
    public void saveClient__dataciteClient() throws Exception {
        // given
        mockEnglishFacesContextWithFlash();
        HarvestingClientsService harvestingClientsService = mockUpdatedHarvestingClient();
        HarvestingClient client = givenDataciteClient();
        page.editClient(client);
        page.getDataciteConfigForm().setQuery("publicationYear:2024");

        // when
        page.saveClient(null);

        // then
        verify(harvestingClientsService).updateHarvestingClient(client);
        DataciteHarvesterConfig config = DataciteHarvesterConfig.fromJson(client.getHarvesterConfig());
        assertThat(config.getQueryParams()).containsExactly(
                entry("query", "publicationYear:2024"), entry("affiliation-country", "PL"));
        assertThat(client.getHarvestingUrl()).isEqualTo("https://api.datacite.org");
        assertThat(client.getHarvestingSet()).isNull();
        assertThat(client.getHarvestStyle()).isEqualTo(HarvestStyle.DOI);
    }

    @Test
    public void saveClient__unscheduled() throws Exception {
        // given
        mockEnglishFacesContextWithFlash();
        mockUpdatedHarvestingClient();
        HarvestingClient client = givenDataciteClient();
        client.setScheduled(true);
        client.setSchedulePeriod(HarvestingClient.SCHEDULE_PERIOD_DAILY);
        client.setScheduleHourOfDay(1);
        page.editClient(client);
        page.setHarvestingScheduleRadio(0);

        // when
        page.saveClient(null);

        // then
        assertThat(client.isScheduled()).isFalse();
        verify(page.dataverseTimerService).removeHarvestTimer(client);
    }

    @Test
    public void deleteClient__chosenForDelete() throws Exception {
        // given
        mockEnglishFacesContext();
        page.harvestingClientService = mock(HarvestingClientDao.class);
        HarvestingClientsService harvestingClientsService = mock(HarvestingClientsService.class);
        FieldUtils.writeField(page, "harvestingClientsService", harvestingClientsService, true);
        HarvestingClient client = givenDataciteClient();
        page.setClientForDelete(client);

        // when
        page.deleteClient();

        // then
        verify(harvestingClientsService).deleteClient(client);
        assertThat(page.getSelectedClient()).isNull();
        assertThat(page.isViewMode()).isTrue();
    }

    @Test
    public void deleteClient__editedClient_notDeleted() throws Exception {
        // given
        page.harvestingClientService = mock(HarvestingClientDao.class);
        HarvestingClientsService harvestingClientsService = mock(HarvestingClientsService.class);
        FieldUtils.writeField(page, "harvestingClientsService", harvestingClientsService, true);
        HarvestingClient client = givenDataciteClient();
        page.editClient(client);

        // when
        page.deleteClient();

        // then
        verifyNoInteractions(harvestingClientsService, page.harvestingClientService);
        assertThat(page.getSelectedClient()).isSameAs(client);
        assertThat(page.isEditMode()).isTrue();
    }

    @Test
    public void deleteClient__newClientAfterCancelledDelete_notDeleted() throws Exception {
        // given
        page.harvestingClientService = mock(HarvestingClientDao.class);
        HarvestingClientsService harvestingClientsService = mock(HarvestingClientsService.class);
        FieldUtils.writeField(page, "harvestingClientsService", harvestingClientsService, true);
        page.setClientForDelete(givenDataciteClient());
        page.initNewClient(null);

        // when
        page.deleteClient();

        // then
        verifyNoInteractions(harvestingClientsService, page.harvestingClientService);
        assertThat(page.isCreateMode()).isTrue();
    }

    @Test
    public void getNewHarvestTypeLabel__datacite() {
        // given
        mockEnglishFacesContext();
        page.initNewDataciteClient(null);

        // when
        String label = page.getNewHarvestTypeLabel();

        // then
        assertThat(label).isEqualTo("DataCite REST API");
    }

    @Test
    public void getClientDialogTitle__newDataciteClient() {
        // given
        mockEnglishFacesContext();
        page.initNewDataciteClient(null);

        // when
        String title = page.getClientDialogTitle();

        // then
        assertThat(title).isEqualTo("Create DataCite REST API Harvesting Client");
    }

    @Test
    public void getClientDialogTitle__editedDataciteClient() {
        // given
        mockEnglishFacesContext();
        page.editClient(givenDataciteClient());

        // when
        String title = page.getClientDialogTitle();

        // then
        assertThat(title).isEqualTo("Edit DataCite REST API Harvesting Client");
    }

    @Test
    public void getClientDialogTitle__newOaiClient() {
        // given
        mockEnglishFacesContext();
        page.initNewClient(null);

        // when
        String title = page.getClientDialogTitle();

        // then
        assertThat(title).isEqualTo("Create Harvesting Client");
    }

    @Test
    public void getClientDialogTitle__editedOaiClient() {
        // given
        mockEnglishFacesContext();
        page.editClient(harvestingClient("setA"));

        // when
        String title = page.getClientDialogTitle();

        // then
        assertThat(title).isEqualTo("Edit Harvesting Client");
    }

    @Test
    public void getStepLegend__dataciteClient() {
        // given
        mockEnglishFacesContext();
        page.initNewDataciteClient(null);

        // when
        String legend = page.getStepLegend(2);

        // then
        assertThat(legend).isEqualTo("Step 2 of 3 - Query Configuration");
    }

    @Test
    public void getStepLegend__oaiClient() {
        // given
        mockEnglishFacesContext();
        page.initNewClient(null);

        // when
        String legend = page.getStepLegend(2);

        // then
        assertThat(legend).isEqualTo("Step 2 of 4 - Format");
    }

    @Test
    public void getResourceTypeSelectItems() {
        // given
        mockEnglishFacesContext();

        // when
        List<SelectItem> items = page.getResourceTypeSelectItems();

        // then
        assertThat(items).hasSize(34);
        assertThat(items.get(0).getValue()).isEqualTo("audiovisual");
        assertThat(items.get(0).getLabel()).isEqualTo("Audiovisual");
        assertThat(items).extracting(SelectItem::getValue, SelectItem::getLabel)
                .contains(tuple("dataset", "Dataset"), tuple("book-chapter", "Book Chapter"));
    }

    @Test
    public void getResourceTypeSelectItems__polish() {
        // given
        mockPolishFacesContext();

        // when
        List<SelectItem> items = page.getResourceTypeSelectItems();

        // then
        assertThat(items).extracting(SelectItem::getValue, SelectItem::getLabel)
                .contains(tuple("dataset", "Zbi\u00f3r danych"), tuple("book", "Ksi\u0105\u017cka"));
    }

    @Test
    public void displayDataciteConfigStep__dataciteClientInStepTwo() {
        // given
        page.initNewDataciteClient(null);
        page.backToStepTwo();

        // when
        boolean displayed = page.displayDataciteConfigStep();

        // then
        assertThat(displayed).isTrue();
    }

    @Test
    public void displayDataciteConfigStep__oaiClientInStepTwo() {
        // given
        page.initNewClient(null);
        page.backToStepTwo();

        // when
        boolean displayed = page.displayDataciteConfigStep();

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void displayDataciteConfigStep__dataciteClientInStepOne() {
        // given
        page.initNewDataciteClient(null);

        // when
        boolean displayed = page.displayDataciteConfigStep();

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void displayScheduleStep__validatedClientInStepThree() {
        // given
        page.initNewDataciteClient(null);
        page.setInitialSettingsValidated(true);
        page.goToStepThree();

        // when
        boolean displayed = page.displayScheduleStep();

        // then
        assertThat(displayed).isTrue();
    }

    @Test
    public void displayScheduleStep__notValidatedClient() {
        // given
        page.initNewDataciteClient(null);
        page.goToStepThree();

        // when
        boolean displayed = page.displayScheduleStep();

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void displayScheduleStep__validatedClientInStepTwo() {
        // given
        page.initNewDataciteClient(null);
        page.setInitialSettingsValidated(true);
        page.backToStepTwo();

        // when
        boolean displayed = page.displayScheduleStep();

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void displayCreateButtonOnScheduleStep__newDataciteClient() {
        // given
        page.initNewDataciteClient(null);

        // when
        boolean displayed = page.displayCreateButtonOnScheduleStep();

        // then
        assertThat(displayed).isTrue();
    }

    @Test
    public void displayCreateButtonOnScheduleStep__newOaiClient() {
        // given
        page.initNewClient(null);

        // when
        boolean displayed = page.displayCreateButtonOnScheduleStep();

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void displayCreateButtonOnScheduleStep__editedDataciteClient() {
        // given
        page.editClient(givenDataciteClient());

        // when
        boolean displayed = page.displayCreateButtonOnScheduleStep();

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void displaySaveButtonOnScheduleStep__editedDataciteClient() {
        // given
        page.editClient(givenDataciteClient());

        // when
        boolean displayed = page.displaySaveButtonOnScheduleStep();

        // then
        assertThat(displayed).isTrue();
    }

    @Test
    public void displaySaveButtonOnScheduleStep__editedOaiClient() {
        // given
        page.editClient(harvestingClient("setA"));

        // when
        boolean displayed = page.displaySaveButtonOnScheduleStep();

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void displaySaveButtonOnScheduleStep__newDataciteClient() {
        // given
        page.initNewDataciteClient(null);

        // when
        boolean displayed = page.displaySaveButtonOnScheduleStep();

        // then
        assertThat(displayed).isFalse();
    }

    @Test
    public void runHarvest__harvestInProgress() {
        // given
        mockEnglishFacesContext();
        HarvestingClient harvestingClient = mockHarvestingClientState(true);

        // when
        page.runHarvest(harvestingClient);

        // then
        verifyNoInteractions(page.harvesterService);
    }

    @Test
    public void runHarvest__notHarvesting() {
        // given
        mockEnglishFacesContextWithFlash();
        HarvestingClient harvestingClient = mockHarvestingClientState(false);
        page.session = mock(DataverseSession.class);
        when(page.session.getUser()).thenReturn(GuestUser.get());

        // when
        page.runHarvest(harvestingClient);

        // then
        verify(page.harvesterService).doAsyncHarvest(any(), any());
    }

    @Test
    public void startDryRun__newClient() throws Exception {
        // given
        page.initNewDataciteClient(null);
        page.getDataciteConfigForm().setQuery("publicationYear:2023");
        page.dataciteDOIHarvester = mock(DataciteDOIHarvester.class);

        // when
        page.startDryRun();

        // then
        verify(page.dataciteDOIHarvester).dryRunInBackground(any(DataciteHarvesterConfig.class), isNull(),
                any(DataciteReadProgress.class));
        assertThat(page.isDryRunInProgress()).isFalse();
    }

    @Test
    public void startDryRun__editedClient() throws Exception {
        // given
        HarvestingClient harvestingClient = givenDataciteClient();
        harvestingClient.setId(5L);
        page.editClient(harvestingClient);
        page.dataciteDOIHarvester = mock(DataciteDOIHarvester.class);
        when(page.dataciteDOIHarvester.dryRunInBackground(any(DataciteHarvesterConfig.class), eq(5L),
                any(DataciteReadProgress.class)))
                .thenReturn(new CompletableFuture<>());

        // when
        page.startDryRun();

        // then
        assertThat(page.isDryRunInProgress()).isTrue();
    }

    @Test
    public void startDryRun__conflictingDois() {
        // given
        mockEnglishFacesContext();
        page.initNewDataciteClient(null);
        page.dataciteDOIHarvester = mock(DataciteDOIHarvester.class);
        page.getDataciteConfigForm().setDois("10.5072/a");
        page.getDataciteConfigForm().setExcludedDois("10.5072/a");

        // when
        page.startDryRun();

        // then
        assertThat(page.getDryRunError()).isEqualTo("These DOIs are both to import and to exclude: 10.5072/a."
                + " Remove them from one of the lists.");
        verifyNoInteractions(page.dataciteDOIHarvester);
    }

    @Test
    public void startDryRun__invalidConfig() {
        // given
        page.initNewDataciteClient(null);
        page.dataciteDOIHarvester = mock(DataciteDOIHarvester.class);

        // when
        page.startDryRun();

        // then
        assertThat(page.getDryRunError()).isEqualTo("Missing DOI's or query parameters");
        verifyNoInteractions(page.dataciteDOIHarvester);
    }

    @Test
    public void checkDryRun__ended() throws Exception {
        // given
        DataciteDryRunResult result = new DataciteDryRunResult();
        mockDryRun(CompletableFuture.completedFuture(result));
        page.startDryRun();

        // when
        page.checkDryRun();

        // then
        assertThat(page.getDryRunResult()).isSameAs(result);
        assertThat(page.isDryRunInProgress()).isFalse();
    }

    @Test
    public void checkDryRun__failed() throws Exception {
        // given
        CompletableFuture<DataciteDryRunResult> failed = new CompletableFuture<>();
        failed.completeExceptionally(new ImportException("The query matches 3 records, the limit is 2"));
        mockDryRun(failed);
        page.startDryRun();

        // when
        page.checkDryRun();

        // then
        assertThat(page.getDryRunError()).isEqualTo("The query matches 3 records, the limit is 2");
        assertThat(page.getDryRunResult()).isNull();
    }

    @Test
    public void checkDryRun__running() throws Exception {
        // given
        mockDryRun(new CompletableFuture<>());
        page.startDryRun();

        // when
        page.checkDryRun();

        // then
        assertThat(page.isDryRunInProgress()).isTrue();
        assertThat(page.getDryRunResult()).isNull();
    }

    @Test
    public void startDryRun__stopsDryRunInProgress() throws Exception {
        // given
        mockDryRun(new CompletableFuture<>());
        page.startDryRun();
        DataciteReadProgress first = page.getDryRunProgress();

        // when
        page.startDryRun();

        // then
        assertThat(first.isStopped()).isTrue();
        assertThat(page.getDryRunProgress()).isNotSameAs(first);
        assertThat(page.isDryRunInProgress()).isTrue();
    }

    @Test
    public void stopDryRun__inProgress_stopsItAndShowsStopped() throws Exception {
        // given
        mockDryRun(new CompletableFuture<>());
        page.startDryRun();
        DataciteReadProgress progress = page.getDryRunProgress();

        // when
        page.stopDryRun();

        // then
        assertThat(progress.isStopped()).isTrue();
        assertThat(page.isDryRunInProgress()).isFalse();
        assertThat(page.isDryRunStopped()).isTrue();
        assertThat(page.getDryRunResult()).isNull();
    }

    @Test
    public void stopDryRun__noneInProgress_showsNothingStopped() {
        // when
        page.stopDryRun();

        // then
        assertThat(page.isDryRunStopped()).isFalse();
    }

    @Test
    public void stopDryRun__resultCollected_keepsResult() throws Exception {
        // given
        givenDryRunRemoving(1);

        // when
        page.stopDryRun();

        // then
        assertThat(page.isDryRunStopped()).isFalse();
        assertThat(page.getDryRunResult()).isNotNull();
    }

    @Test
    public void stopDryRun__endedButResultNotCollected_keepsResult() throws Exception {
        // given
        DataciteDryRunResult result = new DataciteDryRunResult();
        mockDryRun(CompletableFuture.completedFuture(result));
        page.startDryRun();
        DataciteReadProgress progress = page.getDryRunProgress();

        // when
        page.stopDryRun();

        // then
        assertThat(page.isDryRunStopped()).isFalse();
        assertThat(page.getDryRunResult()).isSameAs(result);
        assertThat(progress.isStopped()).isFalse();
    }

    @Test
    public void editClient__stopsDryRunInProgress() throws Exception {
        // given
        mockDryRun(new CompletableFuture<>());
        page.startDryRun();
        DataciteReadProgress progress = page.getDryRunProgress();

        // when
        page.editClient(givenDataciteClient());

        // then
        assertThat(progress.isStopped()).isTrue();
        assertThat(page.isDryRunInProgress()).isFalse();
        assertThat(page.isDryRunStopped()).isFalse();
    }

    @Test
    public void initNewClient__stopsDryRunInProgress() throws Exception {
        // given
        mockDryRun(new CompletableFuture<>());
        page.startDryRun();
        DataciteReadProgress progress = page.getDryRunProgress();

        // when
        page.initNewClient(null);

        // then
        assertThat(progress.isStopped()).isTrue();
        assertThat(page.isDryRunInProgress()).isFalse();
    }

    @Test
    public void createClient__stopsDryRunInProgress() throws Exception {
        // given
        mockEnglishFacesContext();
        mockCreatedHarvestingClient();
        mockDryRun(new CompletableFuture<>());
        page.startDryRun();
        DataciteReadProgress progress = page.getDryRunProgress();
        page.setNewNickname("datacite");
        page.setSelectedDestinationDataverse(new Dataverse());

        // when
        page.createClient(null);

        // then
        assertThat(progress.isStopped()).isTrue();
        assertThat(page.isDryRunInProgress()).isFalse();
    }

    @Test
    public void saveClient__stopsDryRunInProgress() throws Exception {
        // given
        mockEnglishFacesContextWithFlash();
        mockUpdatedHarvestingClient();
        page.editClient(givenDataciteClient());
        mockDryRunInBackground(new CompletableFuture<>());
        page.startDryRun();
        DataciteReadProgress progress = page.getDryRunProgress();

        // when
        page.saveClient(null);

        // then
        assertThat(progress.isStopped()).isTrue();
        assertThat(page.isDryRunInProgress()).isFalse();
    }

    @Test
    public void preDestroy__stopsDryRunInProgress() throws Exception {
        // given
        mockDryRun(new CompletableFuture<>());
        page.startDryRun();
        DataciteReadProgress progress = page.getDryRunProgress();

        // when
        page.preDestroy();

        // then
        assertThat(progress.isStopped()).isTrue();
    }

    @Test
    public void displayDryRunProgress__noDryRun() {
        // when & then
        assertThat(page.displayDryRunProgress()).isFalse();
    }

    @Test
    public void displayDryRunProgress__totalNotKnownYet() throws Exception {
        // given
        mockDryRun(new CompletableFuture<>());
        page.startDryRun();

        // when & then
        assertThat(page.displayDryRunProgress()).isFalse();
    }

    @Test
    public void displayDryRunProgress__totalKnown() throws Exception {
        // given
        mockDryRun(new CompletableFuture<>());
        page.startDryRun();
        page.getDryRunProgress().totalFound(5000);

        // when & then
        assertThat(page.displayDryRunProgress()).isTrue();
    }

    @Test
    public void getDryRunRemovedDoisShown__limited() throws Exception {
        // given
        givenDryRunRemoving(25);

        // when & then
        assertThat(page.getDryRunRemovedDoisShown()).hasSize(20).startsWith("10.5072/removed-0");
    }

    @Test
    public void getDryRunRemovedDoisShown__noResult() {
        // when & then
        assertThat(page.getDryRunRemovedDoisShown()).isEmpty();
    }

    @Test
    public void getDryRunRemovedNotShown() throws Exception {
        // given
        givenDryRunRemoving(25);

        // when & then
        assertThat(page.getDryRunRemovedNotShown()).isEqualTo(5);
    }

    @Test
    public void displayDryRunRemovedNotShown__allShown() throws Exception {
        // given
        givenDryRunRemoving(20);

        // when & then
        assertThat(page.displayDryRunRemovedNotShown()).isFalse();
    }

    @Test
    public void displayDryRunRemovedNotShown__someNotShown() throws Exception {
        // given
        givenDryRunRemoving(21);

        // when & then
        assertThat(page.displayDryRunRemovedNotShown()).isTrue();
    }

    @Test
    public void displayDryRunRemovedDois__nothingRemoved() throws Exception {
        // given
        givenDryRunRemoving(0);

        // when & then
        assertThat(page.displayDryRunRemovedDois()).isFalse();
    }

    @Test
    public void displayDryRunRemovedDois__someRemoved() throws Exception {
        // given
        givenDryRunRemoving(1);

        // when & then
        assertThat(page.displayDryRunRemovedDois()).isTrue();
    }

    @Test
    public void displayDryRunRemovedDois__noResult() {
        // when & then
        assertThat(page.displayDryRunRemovedDois()).isFalse();
    }

    @Test
    public void getDataciteEnvironmentInfo__production() {
        // given
        mockEnglishFacesContext();
        mockDataciteRestApiUrlSetting("https://api.datacite.org/");

        // when
        String info = page.getDataciteEnvironmentInfo();

        // then
        assertThat(info).isEqualTo("Records are read from: DataCite production (https://api.datacite.org/).");
    }

    @Test
    public void getDataciteEnvironmentInfo__test() {
        // given
        mockEnglishFacesContext();
        mockDataciteRestApiUrlSetting("https://api.test.datacite.org");

        // when
        String info = page.getDataciteEnvironmentInfo();

        // then
        assertThat(info).startsWith("Records are read from: DataCite TEST environment (https://api.test.datacite.org).")
                .contains("DoiDataCiteRestApiUrl");
    }

    @Test
    public void getDataciteEnvironmentInfo__other() {
        // given
        mockEnglishFacesContext();
        mockDataciteRestApiUrlSetting(" https://datacite-proxy.example.org ");

        // when
        String info = page.getDataciteEnvironmentInfo();

        // then
        assertThat(info).isEqualTo("Records are read from: https://datacite-proxy.example.org "
                + "(not recognised as DataCite production or test).");
    }

    @Test
    public void getDataciteEnvironmentInfo__notConfigured() {
        // given
        mockEnglishFacesContext();
        mockDataciteRestApiUrlSetting("");

        // when
        String info = page.getDataciteEnvironmentInfo();

        // then
        assertThat(info).startsWith("The DataCite address is not configured.");
    }

    @Test
    public void getDataciteEnvironmentInfo__polish() {
        // given
        mockPolishFacesContext();
        mockDataciteRestApiUrlSetting("https://api.datacite.org");

        // when
        String info = page.getDataciteEnvironmentInfo();

        // then
        assertThat(info).isEqualTo("Rekordy s\u0105 pobierane z: DataCite \u2013 \u015Brodowisko produkcyjne "
                + "(https://api.datacite.org).");
    }

    @Test
    public void getDataciteEnvironmentName__test() {
        // given
        mockEnglishFacesContext();
        mockDataciteRestApiUrlSetting("https://api.test.datacite.org");

        // when
        String name = page.getDataciteEnvironmentName();

        // then
        assertThat(name).isEqualTo("DataCite TEST environment (https://api.test.datacite.org)");
    }

    @Test
    public void getDataciteEnvironmentStyleClass__production() {
        // given
        mockDataciteRestApiUrlSetting("https://api.datacite.org");

        // when & then
        assertThat(page.getDataciteEnvironmentStyleClass()).isEqualTo("alert alert-info");
    }

    @Test
    public void getDataciteEnvironmentStyleClass__test() {
        // given
        mockDataciteRestApiUrlSetting("https://api.test.datacite.org");

        // when & then
        assertThat(page.getDataciteEnvironmentStyleClass()).isEqualTo("alert alert-warning");
    }

    @Test
    public void getDataciteEnvironmentStyleClass__notConfigured() {
        // given
        mockDataciteRestApiUrlSetting(null);

        // when & then
        assertThat(page.getDataciteEnvironmentStyleClass()).isEqualTo("alert alert-danger");
    }

    // -------------------- PRIVATE --------------------

    private void mockDataciteRestApiUrlSetting(String restApiUrl) {
        page.settingsService = mock(SettingsServiceBean.class);
        when(page.settingsService.getValueForKey(DoiDataCiteRestApiUrl)).thenReturn(restApiUrl);
    }

    private void mockDryRun(Future<DataciteDryRunResult> dryRun) throws Exception {
        page.initNewDataciteClient(null);
        page.getDataciteConfigForm().setQuery("publicationYear:2023");
        mockDryRunInBackground(dryRun);
    }

    private void mockDryRunInBackground(Future<DataciteDryRunResult> dryRun) throws Exception {
        page.dataciteDOIHarvester = mock(DataciteDOIHarvester.class);
        when(page.dataciteDOIHarvester.dryRunInBackground(any(DataciteHarvesterConfig.class), isNull(),
                any(DataciteReadProgress.class)))
                .thenReturn(dryRun);
    }

    private void givenDryRunRemoving(int removed) throws Exception {
        DataciteDryRunResult result = new DataciteDryRunResult();
        for (int i = 0; i < removed; i++) {
            result.addRemovedDoi("10.5072/removed-" + i);
        }
        mockDryRun(CompletableFuture.completedFuture(result));
        page.startDryRun();
        page.checkDryRun();
    }

    private HarvestingClient mockHarvestingClientState(boolean harvestingNow) {
        HarvestingClient current = givenDataciteClient();
        current.setHarvestingNow(harvestingNow);
        page.harvestingClientService = mock(HarvestingClientDao.class);
        page.harvesterService = mock(HarvesterServiceBean.class);
        when(page.harvestingClientService.find(5L)).thenReturn(current);
        HarvestingClient shown = givenDataciteClient();
        shown.setId(5L);
        return shown;
    }

    private void mockMetadataFormats() throws Exception {
        when(oaiHandler.listMetadataFormats())
                .thenReturn(singletonList(new MetadataFormat().withMetadataPrefix("oai_dc")));
    }

    private FacesContext mockEnglishFacesContext() {
        FacesContext facesContext = FacesContextMocker.mockContext();
        when(facesContext.getExternalContext().getRequestLocale()).thenReturn(Locale.ENGLISH);
        return facesContext;
    }

    private void mockPolishFacesContext() {
        FacesContext facesContext = FacesContextMocker.mockContext();
        when(facesContext.getExternalContext().getRequestLocale()).thenReturn(new Locale("pl"));
    }

    private void mockEnglishFacesContextWithFlash() {
        FacesContext facesContext = mockEnglishFacesContext();
        when(facesContext.getExternalContext().getFlash()).thenReturn(mock(Flash.class));
    }

    private HarvestingClientsService mockCreatedHarvestingClient() throws Exception {
        HarvestingClientsService harvestingClientsService = givenPageServices();
        when(harvestingClientsService.createHarvestingClient(any())).thenAnswer(returnsFirstArg());
        return harvestingClientsService;
    }

    private HarvestingClientsService mockUpdatedHarvestingClient() throws Exception {
        HarvestingClientsService harvestingClientsService = givenPageServices();
        when(harvestingClientsService.updateHarvestingClient(any())).thenAnswer(returnsFirstArg());
        return harvestingClientsService;
    }

    private HarvestingClientsService givenPageServices() throws Exception {
        HarvestingClientsService harvestingClientsService = mock(HarvestingClientsService.class);
        FieldUtils.writeField(page, "harvestingClientsService", harvestingClientsService, true);
        page.harvestingClientService = mock(HarvestingClientDao.class);
        page.dataverseTimerService = mock(DataverseTimerServiceBean.class);
        return harvestingClientsService;
    }

    private HarvestingClient captureCreatedClient(HarvestingClientsService harvestingClientsService) {
        ArgumentCaptor<HarvestingClient> created = ArgumentCaptor.forClass(HarvestingClient.class);
        verify(harvestingClientsService).createHarvestingClient(created.capture());
        return created.getValue();
    }

    private HarvestingClient givenDataciteClient() {
        HarvestingClient harvestingClient = givenClientOfType(HarvestType.DATACITE_DOI);
        harvestingClient.setName("datacite");
        harvestingClient.setHarvestingUrl("https://api.datacite.org");
        harvestingClient.setArchiveUrl("https://doi.org");
        harvestingClient.setHarvestStyle(HarvestStyle.DOI);
        harvestingClient.setHarvesterConfig("{\"dois\":[\"10.5072/ABC\"],"
                + "\"queryParams\":{\"query\":\"publicationYear:2023\",\"affiliation-country\":\"PL\"}}");
        return harvestingClient;
    }

    private HarvestingClient givenClientOfType(HarvestType harvestType) {
        HarvestingClient harvestingClient = new HarvestingClient();
        harvestingClient.setHarvestType(harvestType);
        return harvestingClient;
    }

    private HarvestingClient harvestingClient(String harvestingSet) {
        HarvestingClient harvestingClient = new HarvestingClient();
        harvestingClient.setName("client");
        harvestingClient.setHarvestingUrl(SERVER_URL);
        harvestingClient.setHarvestingSet(harvestingSet);
        harvestingClient.setMetadataPrefix("oai_dc");
        return harvestingClient;
    }
}
