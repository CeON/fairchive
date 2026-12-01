package edu.harvard.iq.dataverse.harvest.client;

import static java.util.Collections.singletonList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import edu.harvard.iq.dataverse.harvest.server.OAIRecordServiceBean;
import edu.harvard.iq.dataverse.persistence.GlobalId;
import edu.harvard.iq.dataverse.persistence.datafile.DataFile;
import edu.harvard.iq.dataverse.persistence.datafile.DataFileRepository;
import edu.harvard.iq.dataverse.persistence.dataset.Dataset;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetRepository;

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

    // -------------------- PRIVATE --------------------

    private Dataset givenHarvestedDataset() {
        Dataset dataset = new Dataset();
        dataset.setId(10L);
        dataset.setGlobalId(new GlobalId("doi:10.5072/FK2/HARVESTED"));
        return dataset;
    }
}
