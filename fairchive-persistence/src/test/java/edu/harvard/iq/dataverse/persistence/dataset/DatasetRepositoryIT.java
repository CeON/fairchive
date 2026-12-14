package edu.harvard.iq.dataverse.persistence.dataset;

import static java.util.stream.Collectors.toList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import javax.inject.Inject;

import org.junit.jupiter.api.Test;

import edu.harvard.iq.dataverse.persistence.DvObject;
import edu.harvard.iq.dataverse.persistence.PersistenceArquillianDeployment;

public class DatasetRepositoryIT extends PersistenceArquillianDeployment {

    private static final long HARVESTED_DATASET_ID = 71L;

    @Inject
    private DatasetRepository datasetRepository;


    //-------------------- TESTS --------------------

    @Test
    public void findHarvestedDatasetStates() {
        // when
        List<HarvestedDatasetState> states = datasetRepository.findHarvestedDatasetStates(12L);

        // then
        assertThat(states).extracting(HarvestedDatasetState::getDatasetId).containsExactly(71L);
    }

    @Test
    public void findHarvestedDatasetStates__clientWithoutDatasets() {
        // when
        List<HarvestedDatasetState> states = datasetRepository.findHarvestedDatasetStates(999L);

        // then
        assertThat(states).isEmpty();
    }

    @Test
    public void findByOwnerId() {
        // when
        List<Dataset> datasets = datasetRepository.findByOwnerId(19L);
        // then
        assertNotNull(datasets);
        assertEquals(2, datasets.size());
        assertThat(datasets.stream().map(Dataset::getId).collect(toList()), containsInAnyOrder(56L, 57L));
    }

    @Test
    public void findByOwnerId_dataverse_without_datasets() {
        // when
        List<Dataset> datasets = datasetRepository.findByOwnerId(67L);
        // then
        assertNotNull(datasets);
        assertEquals(0, datasets.size());
    }

    @Test
    public void findByOwnerId_non_existing_dataverse() {
        // when
        List<Dataset> datasets = datasetRepository.findByOwnerId(9999L);
        // then
        assertNotNull(datasets);
        assertEquals(0, datasets.size());
    }


    @Test
    public void findIdsByOwnerId() {
        // when
        List<Long> datasetIds = datasetRepository.findIdsByOwnerId(19L);
        // then
        assertNotNull(datasetIds);
        assertEquals(2, datasetIds.size());
        assertThat(datasetIds, containsInAnyOrder(56L, 57L));
    }

    @Test
    public void findIdsByOwnerId_dataverse_without_datasets() {
        // when
        List<Long> datasetIds = datasetRepository.findIdsByOwnerId(67L);
        // then
        assertNotNull(datasetIds);
        assertEquals(0, datasetIds.size());
    }

    @Test
    public void findIdsByOwnerId_non_existing_dataverse() {
        // when
        List<Long> datasetIds = datasetRepository.findIdsByOwnerId(9999L);
        // then
        assertNotNull(datasetIds);
        assertEquals(0, datasetIds.size());
    }

    @Test
    public void findAllIds_includesHarvestedDatasets() {
        // when
        List<Long> datasetIds = datasetRepository.findAllIds();

        // then
        assertThat(datasetIds)
                .isSorted()
                .containsAll(datasetRepository.findIdsByNullHarvestedFrom())
                .contains(HARVESTED_DATASET_ID);
    }

    @Test
    public void findIdsByNullHarvestedFrom_excludesHarvestedDatasets() {
        // when
        List<Long> datasetIds = datasetRepository.findIdsByNullHarvestedFrom();

        // then
        assertThat(datasetIds)
                .isNotEmpty()
                .doesNotContain(HARVESTED_DATASET_ID);
    }

    @Test
    public void findByNonRegisteredIdentifier() {
        // when
        List<Dataset> datasetsFound = datasetRepository.findByNonRegisteredIdentifier();

        // then
        assertThat(datasetsFound).size().isEqualTo(8);
        assertThat(datasetsFound).extracting(DvObject::getId)
                .containsOnly(52L, 56L, 57L, 66L, 72L, 73L, 74L, 69L);
    }
    
    @Test
    public void getDatasetByHarvestInfo() {
    	
    	assertNull(datasetRepository.getDatasetByHarvestInfo(1L, "abc"));
    }
}
