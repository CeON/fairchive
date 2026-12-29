package edu.harvard.iq.dataverse.harvest.client;

import com.google.common.collect.ImmutableList;
import edu.harvard.iq.dataverse.api.dto.DatasetDTO;
import edu.harvard.iq.dataverse.api.imports.ImportException;
import edu.harvard.iq.dataverse.api.imports.ImportServiceBean;
import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.globalid.DataCiteDoisPage;
import edu.harvard.iq.dataverse.globalid.DataCiteFindDoiResponse;
import edu.harvard.iq.dataverse.globalid.DataCiteRestApiClient;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetRepository;
import edu.harvard.iq.dataverse.persistence.dataset.HarvestedDatasetState;
import edu.harvard.iq.dataverse.persistence.group.IpAddress;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;
import edu.harvard.iq.dataverse.persistence.user.GuestUser;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.http.client.HttpResponseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.logging.Logger;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.Collections.singletonMap;
import static java.util.stream.Collectors.toList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class DataciteDOIHarvesterTest {

    private static final long CLIENT_ID = 7L;

    private static final String UPDATED = "2024-03-26T17:01:40.000Z";

    private static final String UPDATED_LATER = "2025-01-02T10:00:00.000Z";

    @Mock
    private DataCiteRestApiClient dataCiteRestApiClient;

    @Mock
    private ImportServiceBean importService;

    @Spy
    private DataciteDatasetMapper dataciteDatasetMapper = new DataciteDatasetMapper();

    @Mock
    private DatasetRepository datasetRepository;

    @Mock
    private DeleteHarvestedDatasetsService deleteHarvestedDatasetsService;

    @Mock
    private HarvestingClient harvestingClient;

    @InjectMocks
    private DataciteDOIHarvester dataciteDOIHarvester = new DataciteDOIHarvester();

    private final List<DataciteHarvesterConfig.DOIValue> DOI_REPO = ImmutableList.of(
            newDOI("10.5438/0012"),
            newDOI("10.18150/0013"),
            newDOI("10.18150/0014"),
            newDOI("10.18150/0015"),
            newDOI("10.18150/0016"));

    private final Map<String, String> QUERY = singletonMap("affiliation-country", "PL");

    // -------------------- TESTS --------------------

    @Test
    public void harvest__listedDois() throws ImportException, IOException {
        // given
        for (DataciteHarvesterConfig.DOIValue doi : DOI_REPO) {
            when(dataCiteRestApiClient.findDoiWithRetries(eq(doi.getAuthority()), eq(doi.getId()), any()))
                    .thenReturn(newResponse(doi));
        }
        DataciteHarvesterConfig config = new DataciteHarvesterConfig();
        config.setDois(fullDois(DOI_REPO));
        mockHarvesterConfig(config);
        mockHarvestedDatasets();

        // when
        HarvesterResult result = harvest();

        // then
        for (DataciteHarvesterConfig.DOIValue doi : DOI_REPO) {
            verify(importService, times(1)).doImportHarvestedDataset(any(), any(),
                    eq(doi.getFull()),
                    argThat((DatasetDTO dto) -> dto.getAuthority().equals(doi.getAuthority()) && dto.getIdentifier().equals(doi.getId())),
                    any());
        }
        assertThat(result.getNumHarvested()).isEqualTo(5);
        assertThat(result.getNumDeleted()).isEqualTo(0);
        assertThat(result.getNumFailed()).isEqualTo(0);
    }

    @Test
    public void harvest__listedDoiNotFound() throws ImportException, IOException {
        // given
        DataciteHarvesterConfig.DOIValue hidden = DOI_REPO.get(0);
        when(dataCiteRestApiClient.findDoiWithRetries(eq(hidden.getAuthority()), eq(hidden.getId()), any()))
                .thenThrow(new HttpResponseException(404, "Not Found"));
        DataciteHarvesterConfig config = new DataciteHarvesterConfig();
        config.setDois(singletonList(hidden.getFull()));
        mockHarvesterConfig(config);
        mockHarvestedDatasets(new HarvestedDatasetState(100L, hidden.getFull(), date(UPDATED)));

        // when
        HarvesterResult result = harvest();

        // then
        verify(deleteHarvestedDatasetsService).removeHarvestedDatasetByIdInNewTransaction(100L);
        assertThat(result.getNumDeleted()).isEqualTo(1);
        assertThat(result.getNumFailed()).isEqualTo(0);
    }

    @Test
    public void harvest__listedDoiFails() throws IOException {
        // given
        DataciteHarvesterConfig.DOIValue failing = DOI_REPO.get(0);
        when(dataCiteRestApiClient.findDoiWithRetries(eq(failing.getAuthority()), eq(failing.getId()), any()))
                .thenThrow(new HttpResponseException(503, "Service Unavailable"));
        DataciteHarvesterConfig config = new DataciteHarvesterConfig();
        config.setDois(singletonList(failing.getFull()));
        mockHarvesterConfig(config);
        mockHarvestedDatasets(new HarvestedDatasetState(100L, DOI_REPO.get(1).getFull(), date(UPDATED)));

        // when & then
        assertThatThrownBy(this::harvest)
                .isInstanceOf(ImportException.class)
                .hasMessageContaining("Failed to read DOI " + failing.getFull());
        verifyNoInteractions(deleteHarvestedDatasetsService);
    }

    @Test
    public void harvest__noConfig() {
        // given
        when(harvestingClient.getName()).thenReturn("datacite");

        // when & then
        assertThatThrownBy(this::harvest)
                .isInstanceOf(ImportException.class)
                .hasMessage("Invalid DataCite configuration of client datacite: Missing DataCite harvester configuration");
    }

    @Test
    public void harvest__invalidConfig() {
        // given
        when(harvestingClient.getName()).thenReturn("datacite");
        mockHarvesterConfig(new DataciteHarvesterConfig());

        // when & then
        assertThatThrownBy(this::harvest)
                .isInstanceOf(ImportException.class)
                .hasMessage("Invalid DataCite configuration of client datacite: Missing DOI's or query parameters");
    }

    @Test
    public void harvest__query() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(3, "c2", DOI_REPO.get(0), DOI_REPO.get(1)));
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("c2"), eq(1000), any()))
                .thenReturn(page(3, null, DOI_REPO.get(2)));
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets();

        // when
        HarvesterResult result = harvest();

        // then
        for (DataciteHarvesterConfig.DOIValue doi : DOI_REPO.subList(0, 3)) {
            verify(importService, times(1)).doImportHarvestedDataset(any(), any(),
                    eq(doi.getFull()),
                    argThat((DatasetDTO dto) -> dto.getAuthority().equals(doi.getAuthority()) && dto.getIdentifier().equals(doi.getId())),
                    any());
        }
        assertThat(result.getNumHarvested()).isEqualTo(3);
        assertThat(result.getNumFailed()).isEqualTo(0);
    }

    @Test
    public void harvest__query_sourceUpdateTime() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(1, null, DOI_REPO.get(0)));
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets();

        // when
        harvest();

        // then
        verify(importService).doImportHarvestedDataset(any(), any(), eq(DOI_REPO.get(0).getFull()),
                any(DatasetDTO.class), eq(date(UPDATED)));
    }

    @Test
    public void harvest__query_exceedsMaxRecords() throws IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(3, "c2", DOI_REPO.get(0), DOI_REPO.get(1)));
        DataciteHarvesterConfig config = queryConfig();
        config.setMaxRecords(2);
        mockHarvesterConfig(config);
        mockHarvestedDatasets(new HarvestedDatasetState(100L, DOI_REPO.get(4).getFull(), date(UPDATED)));

        // when & then
        assertThatThrownBy(this::harvest)
                .isInstanceOf(ImportException.class)
                .hasMessage("The query matches 3 records, the limit is 2");
        verifyNoInteractions(importService, deleteHarvestedDatasetsService);
    }

    @Test
    public void harvest__query_exceedsDefaultMaxRecords() throws IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(80000000, "c2", DOI_REPO.get(0)));
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets();

        // when & then
        assertThatThrownBy(this::harvest)
                .isInstanceOf(ImportException.class)
                .hasMessage("The query matches 80000000 records, the limit is 100000");
        verifyNoInteractions(importService);
    }

    @Test
    public void harvest__query_emptyPageWithNextCursor() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(1, "c2", DOI_REPO.get(0)));
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("c2"), eq(1000), any()))
                .thenReturn(page(1, "c3"));
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets();

        // when
        HarvesterResult result = harvest();

        // then
        verify(dataCiteRestApiClient, never()).searchDois(any(), eq("c3"), eq(1000), any());
        assertThat(result.getNumHarvested()).isEqualTo(1);
    }

    @Test
    public void harvest__query_noMatches() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(0, null));
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets();

        // when
        HarvesterResult result = harvest();

        // then
        verify(importService, never()).doImportHarvestedDataset(any(), any(), anyString(), any(DatasetDTO.class), any());
        assertThat(result.getNumHarvested()).isEqualTo(0);
        assertThat(result.getNumFailed()).isEqualTo(0);
    }

    @Test
    public void harvest__query_failedRecord() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(2, null, DOI_REPO.get(0), DOI_REPO.get(1)));
        doThrow(new ImportException("Boom!")).when(importService)
                .doImportHarvestedDataset(any(), any(), eq(DOI_REPO.get(0).getFull()), any(DatasetDTO.class), any());
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets();

        // when
        HarvesterResult result = harvest();

        // then
        assertThat(result.getNumHarvested()).isEqualTo(1);
        assertThat(result.getNumFailed()).isEqualTo(1);
    }

    @Test
    public void harvest__query_searchFails() throws IOException {
        // given
        Map<String, String> query = singletonMap("query", "creators.affiliation.name:(\"AGH");
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(query)), eq("1"), eq(1000), any()))
                .thenThrow(new IOException("status code: 400, reason phrase: Bad Request Lexical error"));
        DataciteHarvesterConfig config = new DataciteHarvesterConfig();
        config.setQueryParams(query);
        mockHarvesterConfig(config);
        mockHarvestedDatasets();

        // when & then
        assertThatThrownBy(this::harvest)
                .isInstanceOf(ImportException.class)
                .hasMessageContaining("Lexical error");
    }

    @Test
    public void harvest__query_laterPageFails() throws IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(3, "c2", DOI_REPO.get(0)));
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("c2"), eq(1000), any()))
                .thenThrow(new IOException("status code: 429, reason phrase: Too Many Requests"));
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets(new HarvestedDatasetState(100L, DOI_REPO.get(4).getFull(), date(UPDATED)));

        // when & then
        assertThatThrownBy(this::harvest)
                .isInstanceOf(ImportException.class)
                .hasMessageContaining("Too Many Requests");
        verifyNoInteractions(deleteHarvestedDatasetsService);
    }

    @Test
    public void harvest__query_ownResourceType() throws ImportException, IOException {
        // given
        Map<String, String> query = new LinkedHashMap<>();
        query.put("affiliation-country", "PL");
        query.put("resource-type-id", "software");
        when(dataCiteRestApiClient.searchDois(eq(query), eq("1"), eq(1000), any()))
                .thenReturn(page(1, null, DOI_REPO.get(0)));
        DataciteHarvesterConfig config = new DataciteHarvesterConfig();
        config.setQueryParams(query);
        mockHarvesterConfig(config);
        mockHarvestedDatasets();

        // when
        HarvesterResult result = harvest();

        // then
        assertThat(result.getNumHarvested()).isEqualTo(1);
    }

    @Test
    public void harvest__unchangedRecord() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(1, null, DOI_REPO.get(0)));
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets(new HarvestedDatasetState(100L, DOI_REPO.get(0).getFull(), date(UPDATED)));

        // when
        HarvesterResult result = harvest();

        // then
        verifyNoInteractions(importService, deleteHarvestedDatasetsService);
        assertThat(result.getNumUnchanged()).isEqualTo(1);
        assertThat(result.getNumHarvested()).isEqualTo(0);
        assertThat(result.getNumUpdated()).isEqualTo(0);
    }

    @Test
    public void harvest__changedRecord() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(1, null, DOI_REPO.get(0)));
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets(new HarvestedDatasetState(100L, DOI_REPO.get(0).getFull(), date(UPDATED_LATER)));

        // when
        HarvesterResult result = harvest();

        // then
        verify(importService).doImportHarvestedDataset(any(), any(), eq(DOI_REPO.get(0).getFull()),
                any(DatasetDTO.class), eq(date(UPDATED)));
        assertThat(result.getNumUpdated()).isEqualTo(1);
        assertThat(result.getNumHarvested()).isEqualTo(0);
    }

    @Test
    public void harvest__changedRecordFails() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(1, null, DOI_REPO.get(0)));
        doThrow(new ImportException("Boom!")).when(importService)
                .doImportHarvestedDataset(any(), any(), anyString(), any(DatasetDTO.class), any());
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets(new HarvestedDatasetState(100L, DOI_REPO.get(0).getFull(), null));

        // when
        HarvesterResult result = harvest();

        // then
        assertThat(result.getNumFailed()).isEqualTo(1);
        assertThat(result.getNumUpdated()).isEqualTo(0);
    }

    @Test
    public void harvest__removedRecord() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(1, null, DOI_REPO.get(0)));
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets(new HarvestedDatasetState(100L, DOI_REPO.get(0).getFull(), date(UPDATED)),
                new HarvestedDatasetState(101L, DOI_REPO.get(1).getFull(), date(UPDATED)));

        // when
        HarvesterResult result = harvest();

        // then
        verify(deleteHarvestedDatasetsService).removeHarvestedDatasetByIdInNewTransaction(101L);
        verify(deleteHarvestedDatasetsService, never()).removeHarvestedDatasetByIdInNewTransaction(100L);
        assertThat(result.getNumDeleted()).isEqualTo(1);
        assertThat(result.getNumUnchanged()).isEqualTo(1);
    }

    @Test
    public void harvest__removalFails() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(0, null));
        doThrow(new IllegalStateException("Boom!")).when(deleteHarvestedDatasetsService)
                .removeHarvestedDatasetByIdInNewTransaction(anyLong());
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets(new HarvestedDatasetState(100L, DOI_REPO.get(0).getFull(), date(UPDATED)));

        // when
        HarvesterResult result = harvest();

        // then
        assertThat(result.getNumFailed()).isEqualTo(1);
        assertThat(result.getNumDeleted()).isEqualTo(0);
    }

    @Test
    public void harvest__doiListedAndMatched() throws ImportException, IOException {
        // given
        DataciteHarvesterConfig.DOIValue doi = DOI_REPO.get(0);
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(1, null, doi));
        when(dataCiteRestApiClient.findDoiWithRetries(eq(doi.getAuthority()), eq(doi.getId()), any()))
                .thenReturn(newResponse(doi));
        DataciteHarvesterConfig config = queryConfig();
        config.setDois(singletonList(doi.getFull()));
        mockHarvesterConfig(config);
        mockHarvestedDatasets();

        // when
        HarvesterResult result = harvest();

        // then
        verify(importService, times(1)).doImportHarvestedDataset(any(), any(), eq(doi.getFull()),
                any(DatasetDTO.class), any());
        assertThat(result.getNumHarvested()).isEqualTo(1);
    }

    @Test
    public void harvest__doiCaseIgnored() throws ImportException, IOException {
        // given
        DataciteHarvesterConfig.DOIValue doi = newDOI("10.18150/abc");
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(1, null, doi));
        mockHarvesterConfig(queryConfig());
        mockHarvestedDatasets(new HarvestedDatasetState(100L, "10.18150/ABC", date(UPDATED)));

        // when
        HarvesterResult result = harvest();

        // then
        verifyNoInteractions(importService, deleteHarvestedDatasetsService);
        assertThat(result.getNumUnchanged()).isEqualTo(1);
    }

    @Test
    public void harvest__excludedDoi_notImported() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(2, null, DOI_REPO.get(0), DOI_REPO.get(1)));
        DataciteHarvesterConfig config = queryConfig();
        config.setExcludedDois(singletonList(DOI_REPO.get(0).getFull()));
        mockHarvesterConfig(config);
        mockHarvestedDatasets();

        // when
        HarvesterResult result = harvest();

        // then
        verify(importService, never()).doImportHarvestedDataset(any(), any(), eq(DOI_REPO.get(0).getFull()),
                any(DatasetDTO.class), any());
        assertThat(result.getNumHarvested()).isEqualTo(1);
        assertThat(result.getNumDeleted()).isEqualTo(0);
    }

    @Test
    public void harvest__excludedDoi_harvestedDatasetRemoved() throws ImportException, IOException {
        // given
        DataciteHarvesterConfig.DOIValue doi = newDOI("10.18150/abc");
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(1, null, doi));
        DataciteHarvesterConfig config = queryConfig();
        config.setExcludedDois(singletonList("10.18150/ABC"));
        mockHarvesterConfig(config);
        mockHarvestedDatasets(new HarvestedDatasetState(100L, doi.getFull(), date(UPDATED)));

        // when
        HarvesterResult result = harvest();

        // then
        verify(deleteHarvestedDatasetsService).removeHarvestedDatasetByIdInNewTransaction(100L);
        verifyNoInteractions(importService);
        assertThat(result.getNumDeleted()).isEqualTo(1);
        assertThat(result.getNumUnchanged()).isEqualTo(0);
    }

    @Test
    public void harvest__excludedDoi_countsTowardsMaxRecords() throws IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(datasetsOnly(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(2, null, DOI_REPO.get(0), DOI_REPO.get(1)));
        DataciteHarvesterConfig config = queryConfig();
        config.setMaxRecords(1);
        config.setExcludedDois(singletonList(DOI_REPO.get(0).getFull()));
        mockHarvesterConfig(config);
        mockHarvestedDatasets(new HarvestedDatasetState(100L, DOI_REPO.get(0).getFull(), date(UPDATED)));

        // when & then
        assertThatThrownBy(this::harvest)
                .isInstanceOf(ImportException.class)
                .hasMessage("The query matches 2 records, the limit is 1");
        verifyNoInteractions(importService, deleteHarvestedDatasetsService);
    }

    @Test
    public void dryRun__excludedDois() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(dryRunSearch(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(3, null, DOI_REPO.get(0), DOI_REPO.get(1), DOI_REPO.get(2)));
        when(datasetRepository.findHarvestedDatasetStates(CLIENT_ID)).thenReturn(singletonList(
                new HarvestedDatasetState(100L, DOI_REPO.get(1).getFull(), date(UPDATED))));
        DataciteHarvesterConfig config = queryConfig();
        config.setExcludedDois(asList(DOI_REPO.get(0).getFull(), DOI_REPO.get(1).getFull()));

        // when
        DataciteDryRunResult result = dataciteDOIHarvester.dryRun(config, CLIENT_ID, new DataciteReadProgress());

        // then
        assertThat(result.getAdded()).isEqualTo(1);
        assertThat(result.getUnchanged()).isEqualTo(0);
        assertThat(result.getRemovedDois()).containsExactly(DOI_REPO.get(1).getFull());
    }

    @Test
    public void dryRun() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(dryRunSearch(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(3, null, DOI_REPO.get(0), DOI_REPO.get(1), DOI_REPO.get(2)));
        when(datasetRepository.findHarvestedDatasetStates(CLIENT_ID)).thenReturn(asList(
                new HarvestedDatasetState(100L, DOI_REPO.get(1).getFull(), date(UPDATED)),
                new HarvestedDatasetState(101L, DOI_REPO.get(2).getFull(), date(UPDATED_LATER)),
                new HarvestedDatasetState(102L, DOI_REPO.get(3).getFull(), date(UPDATED))));

        // when
        DataciteDryRunResult result = dataciteDOIHarvester.dryRun(queryConfig(), CLIENT_ID, new DataciteReadProgress());

        // then
        assertThat(result.getAdded()).isEqualTo(1);
        assertThat(result.getUnchanged()).isEqualTo(1);
        assertThat(result.getUpdated()).isEqualTo(1);
        assertThat(result.getRemovedDois()).containsExactly(DOI_REPO.get(3).getFull());
        verifyNoInteractions(importService, deleteHarvestedDatasetsService);
    }

    @Test
    public void dryRun__unsavedClient() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(dryRunSearch(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(1, null, DOI_REPO.get(0)));

        // when
        DataciteDryRunResult result = dataciteDOIHarvester.dryRun(queryConfig(), null, new DataciteReadProgress());

        // then
        assertThat(result.getAdded()).isEqualTo(1);
        assertThat(result.getRemoved()).isEqualTo(0);
        verifyNoInteractions(datasetRepository);
    }

    @Test
    public void dryRun__invalidConfig() {
        // when & then
        assertThatThrownBy(() -> dataciteDOIHarvester.dryRun(new DataciteHarvesterConfig(), null,
                new DataciteReadProgress()))
                .isInstanceOf(ImportException.class)
                .hasMessage("Invalid DataCite configuration: Missing DOI's or query parameters");
    }

    @Test
    public void dryRun__progressCountsSearchResultsAndListedDois() throws ImportException, IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(dryRunSearch(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(3, "c2", DOI_REPO.get(0), DOI_REPO.get(1)));
        when(dataCiteRestApiClient.searchDois(eq(dryRunSearch(QUERY)), eq("c2"), eq(1000), any()))
                .thenReturn(page(3, null, DOI_REPO.get(2)));
        mockFoundDoi(DOI_REPO.get(3));
        DataciteHarvesterConfig config = queryConfig();
        config.setDois(fullDois(DOI_REPO.subList(3, 4)));
        DataciteReadProgress progress = new DataciteReadProgress();

        // when
        dataciteDOIHarvester.dryRun(config, null, progress);

        // then
        assertThat(progress.getTotal()).isEqualTo(4);
        assertThat(progress.getChecked()).isEqualTo(4);
    }

    @Test
    public void dryRun__listedDoisOnly_totalIsTheirNumber() throws ImportException, IOException {
        // given
        mockFoundDoi(DOI_REPO.get(0));
        mockFoundDoi(DOI_REPO.get(1));
        DataciteHarvesterConfig config = new DataciteHarvesterConfig();
        config.setDois(fullDois(DOI_REPO.subList(0, 2)));
        DataciteReadProgress progress = new DataciteReadProgress();

        // when
        dataciteDOIHarvester.dryRun(config, null, progress);

        // then
        assertThat(progress.getTotal()).isEqualTo(2);
        assertThat(progress.getChecked()).isEqualTo(2);
    }

    @Test
    public void dryRun__exceedsMaxRecords_noProgressShown() throws IOException {
        // given
        when(dataCiteRestApiClient.searchDois(eq(dryRunSearch(QUERY)), eq("1"), eq(1000), any()))
                .thenReturn(page(3, "c2", DOI_REPO.get(0), DOI_REPO.get(1)));
        DataciteHarvesterConfig config = queryConfig();
        config.setMaxRecords(2);
        DataciteReadProgress progress = new DataciteReadProgress();

        // when
        catchThrowable(() -> dataciteDOIHarvester.dryRun(config, null, progress));

        // then
        assertThat(progress.isTotalKnown()).isFalse();
    }

    @Test
    public void dryRun__stoppedDuringPage_readsNoFurtherPage() throws IOException {
        // given
        DataciteReadProgress progress = new DataciteReadProgress();
        when(dataCiteRestApiClient.searchDois(eq(dryRunSearch(QUERY)), eq("1"), eq(1000), any()))
                .thenAnswer(invocation -> {
                    progress.stop();
                    return page(3, "c2", DOI_REPO.get(0), DOI_REPO.get(1));
                });

        // when
        Throwable thrown = catchThrowable(() -> dataciteDOIHarvester.dryRun(queryConfig(), null, progress));

        // then
        assertThat(thrown).isInstanceOf(ImportException.class)
                .hasMessage("Reading records from DataCite was stopped");
        verify(dataCiteRestApiClient, never()).searchDois(any(), eq("c2"), anyInt(), any());
    }

    @Test
    public void dryRun__stoppedDuringListedDoi_readsNoFurtherDoi() throws IOException {
        // given
        DataciteReadProgress progress = new DataciteReadProgress();
        when(dataCiteRestApiClient.findDoiWithRetries(eq(DOI_REPO.get(0).getAuthority()),
                eq(DOI_REPO.get(0).getId()), any()))
                .thenAnswer(invocation -> {
                    progress.stop();
                    return newResponse(DOI_REPO.get(0));
                });
        DataciteHarvesterConfig config = new DataciteHarvesterConfig();
        config.setDois(fullDois(DOI_REPO.subList(0, 2)));

        // when
        Throwable thrown = catchThrowable(() -> dataciteDOIHarvester.dryRun(config, null, progress));

        // then
        assertThat(thrown).isInstanceOf(ImportException.class)
                .hasMessage("Reading records from DataCite was stopped");
        verify(dataCiteRestApiClient, never()).findDoiWithRetries(eq(DOI_REPO.get(1).getAuthority()),
                eq(DOI_REPO.get(1).getId()), any());
    }

    @Test
    public void dryRun__stopPassesStopConditionToSearch() throws ImportException, IOException {
        // given
        ArgumentCaptor<BooleanSupplier> stopped = ArgumentCaptor.forClass(BooleanSupplier.class);
        when(dataCiteRestApiClient.searchDois(eq(dryRunSearch(QUERY)), eq("1"), eq(1000), stopped.capture()))
                .thenReturn(page(0, null));
        DataciteReadProgress progress = new DataciteReadProgress();
        dataciteDOIHarvester.dryRun(queryConfig(), null, progress);

        // when
        progress.stop();

        // then
        assertThat(stopped.getValue().getAsBoolean()).isTrue();
    }

    // -------------------- PRIVATE --------------------

    private HarvesterResult harvest() throws ImportException {
        return dataciteDOIHarvester.harvest(dataverseRequest(), harvestingClient, Logger.getLogger("test"));
    }

    private DataciteHarvesterConfig queryConfig() {
        DataciteHarvesterConfig config = new DataciteHarvesterConfig();
        config.setQueryParams(QUERY);
        return config;
    }

    private static DataCiteDoisPage page(long total, String nextCursor, DataciteHarvesterConfig.DOIValue... dois) {
        DataCiteDoisPage page = new DataCiteDoisPage();
        page.getMeta().setTotal(total);
        for (DataciteHarvesterConfig.DOIValue doi : dois) {
            page.getData().add(newResponse(doi));
        }
        if (nextCursor != null) {
            page.getLinks().setNext("https://api.datacite.org/dois?page%5Bcursor%5D=" + nextCursor + "&page%5Bsize%5D=2");
        }
        return page;
    }

    private static Map<String, String> datasetsOnly(Map<String, String> query) {
        Map<String, String> search = new LinkedHashMap<>(query);
        search.put("resource-type-id", "dataset");
        return search;
    }

    private static Map<String, String> dryRunSearch(Map<String, String> query) {
        Map<String, String> search = datasetsOnly(query);
        search.put("fields[dois]", "doi,updated");
        return search;
    }

    private void mockFoundDoi(DataciteHarvesterConfig.DOIValue doi) throws IOException {
        when(dataCiteRestApiClient.findDoiWithRetries(eq(doi.getAuthority()), eq(doi.getId()), any()))
                .thenReturn(newResponse(doi));
    }

    private void mockHarvesterConfig(DataciteHarvesterConfig config) {
        when(harvestingClient.getHarvesterConfig()).thenReturn(config.toJson());
    }

    private void mockHarvestedDatasets(HarvestedDatasetState... datasets) {
        when(harvestingClient.getId()).thenReturn(CLIENT_ID);
        when(datasetRepository.findHarvestedDatasetStates(CLIENT_ID))
                .thenReturn(datasets.length == 0 ? emptyList() : asList(datasets));
    }

    private static List<String> fullDois(List<DataciteHarvesterConfig.DOIValue> dois) {
        return dois.stream()
                .map(DataciteHarvesterConfig.DOIValue::getFull)
                .collect(toList());
    }

    private static Date date(String iso) {
        return Date.from(Instant.parse(iso));
    }

    private DataverseRequest dataverseRequest() {
        return new DataverseRequest(GuestUser.get(), IpAddress.valueOf("1.1.1.2"));
    }

    private DataciteHarvesterConfig.DOIValue newDOI(String doi) {
        return new DataciteHarvesterConfig.DOIValue(doi);
    }

    private static DataCiteFindDoiResponse newResponse(DataciteHarvesterConfig.DOIValue doi) {
        DataCiteFindDoiResponse response = new DataCiteFindDoiResponse();
        response.setId(RandomStringUtils.random(5));
        response.getAttributes().setCitationCount(3);
        response.getAttributes().setDoi(doi.getFull());
        response.getAttributes().setUpdated(UPDATED);
        response.getAttributes().setContributors(emptyList());
        return response;
    }
}
