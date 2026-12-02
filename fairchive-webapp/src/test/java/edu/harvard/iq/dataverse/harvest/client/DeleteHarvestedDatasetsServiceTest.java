package edu.harvard.iq.dataverse.harvest.client;

import static java.util.Collections.singletonList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import javax.persistence.PersistenceException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import edu.harvard.iq.dataverse.harvest.server.OAIRecordServiceBean;
import edu.harvard.iq.dataverse.persistence.GlobalId;
import edu.harvard.iq.dataverse.persistence.datafile.DataFile;
import edu.harvard.iq.dataverse.persistence.datafile.DataFileRepository;
import edu.harvard.iq.dataverse.persistence.dataset.Dataset;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetRepository;
import edu.harvard.iq.dataverse.search.index.IndexServiceBean;

@ExtendWith(MockitoExtension.class)
class DeleteHarvestedDatasetsServiceTest {

    @InjectMocks
    private DeleteHarvestedDatasetsService deleteHarvestedDatasetsService;

    @Mock
    private DatasetRepository datasetRepository;

    @Mock
    private DataFileRepository dataFileRepository;

    @Mock
    private OAIRecordServiceBean oaiRecordService;

    @Mock
    private IndexServiceBean indexService;

    // -------------------- TESTS --------------------

    @Test
    void removeHarvestedDatasetInNewTransaction() {
        // given
        DataFile harvestedFile = new DataFile();
        Dataset dataset = givenHarvestedDataset();
        dataset.setFiles(singletonList(harvestedFile));

        // when
        deleteHarvestedDatasetsService.removeHarvestedDatasetInNewTransaction(dataset);

        // then
        verify(dataFileRepository).mergeAndDelete(harvestedFile);
        verify(datasetRepository).mergeAndDelete(dataset);
        assertThat(dataset.getFiles()).isNull();
    }

    @Test
    void removeHarvestedDatasetInNewTransaction__marksOaiRecordsAsRemoved() {
        // given
        Dataset dataset = givenHarvestedDataset();

        // when
        deleteHarvestedDatasetsService.removeHarvestedDatasetInNewTransaction(dataset);

        // then
        verify(oaiRecordService).markOaiRecordsAsRemoved("doi:10.5072/FK2/HARVESTED");
    }

    @Test
    void removeHarvestedDatasetByIdInNewTransaction() {
        // given
        Dataset dataset = givenHarvestedDataset();
        when(datasetRepository.getById(10L)).thenReturn(dataset);

        // when
        deleteHarvestedDatasetsService.removeHarvestedDatasetByIdInNewTransaction(10L);

        // then
        verify(datasetRepository).mergeAndDelete(dataset);
        verify(oaiRecordService).markOaiRecordsAsRemoved("doi:10.5072/FK2/HARVESTED");
    }

    @Test
    void removeHarvestedDatasetByIdInNewTransaction__removesIndexDocumentsAfterDatabase() {
        // given
        DataFile harvestedFile = new DataFile();
        harvestedFile.setId(11L);
        Dataset dataset = givenHarvestedDataset();
        dataset.setFiles(singletonList(harvestedFile));
        when(datasetRepository.getById(10L)).thenReturn(dataset);

        // when
        deleteHarvestedDatasetsService.removeHarvestedDatasetByIdInNewTransaction(10L);

        // then
        InOrder inOrder = inOrder(datasetRepository, indexService);
        inOrder.verify(datasetRepository).mergeAndDelete(dataset);
        inOrder.verify(datasetRepository).flush();
        inOrder.verify(indexService).deleteHarvestedDocuments(10L, singletonList(11L));
    }

    @Test
    void removeHarvestedDatasetByIdInNewTransaction__databaseRejects() {
        // given
        Dataset dataset = givenHarvestedDataset();
        when(datasetRepository.getById(10L)).thenReturn(dataset);
        doThrow(new PersistenceException("constraint violated")).when(datasetRepository).flush();

        // when
        Throwable thrown = catchThrowable(
                () -> deleteHarvestedDatasetsService.removeHarvestedDatasetByIdInNewTransaction(10L));

        // then
        assertThat(thrown).isInstanceOf(PersistenceException.class);
        verifyNoInteractions(indexService);
    }

    @Test
    void removeHarvestedDatasetInNewTransaction__leavesIndexDocuments() {
        // given
        Dataset dataset = givenHarvestedDataset();

        // when
        deleteHarvestedDatasetsService.removeHarvestedDatasetInNewTransaction(dataset);

        // then
        verifyNoInteractions(indexService);
    }

    // -------------------- PRIVATE --------------------

    private Dataset givenHarvestedDataset() {
        Dataset dataset = new Dataset();
        dataset.setId(10L);
        dataset.setGlobalId(new GlobalId("doi:10.5072/FK2/HARVESTED"));
        return dataset;
    }
}
