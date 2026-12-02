package edu.harvard.iq.dataverse.harvest.client;

import static java.util.stream.Collectors.toList;

import edu.harvard.iq.dataverse.harvest.server.OAIRecordServiceBean;
import edu.harvard.iq.dataverse.persistence.datafile.DataFile;
import edu.harvard.iq.dataverse.persistence.datafile.DataFileRepository;
import edu.harvard.iq.dataverse.persistence.dataset.Dataset;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetRepository;
import edu.harvard.iq.dataverse.search.index.IndexServiceBean;

import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.inject.Inject;
import java.io.Serializable;
import java.util.List;
import java.util.logging.Logger;

/**
 * Removes harvested datasets: the files, the dataset, and &ndash; at once, in
 * the same transaction &ndash; the OAI-PMH records of the dataset, which are
 * marked as deleted rather than removed, so that the harvesters of this
 * installation learn of the removal.
 */
@Stateless
public class DeleteHarvestedDatasetsService implements Serializable {

    private static final Logger logger = Logger.getLogger(DeleteHarvestedDatasetsService.class.getCanonicalName());
    private static final long serialVersionUID = -756523918526241095L;

    private DatasetRepository datasetRepository;
    private DataFileRepository dataFileRepository;
    private OAIRecordServiceBean oaiRecordService;
    private IndexServiceBean indexService;


    @Deprecated
    public DeleteHarvestedDatasetsService() {
    }

    @Inject
    public DeleteHarvestedDatasetsService(DatasetRepository datasetRepository, DataFileRepository dataFileRepository,
                                          OAIRecordServiceBean oaiRecordService, IndexServiceBean indexService) {
        this.datasetRepository = datasetRepository;
        this.dataFileRepository = dataFileRepository;
        this.oaiRecordService = oaiRecordService;
        this.indexService = indexService;
    }

    // -------------------- LOGIC --------------------

    /**
     * Removes a harvested dataset, leaving its search index documents to the
     * caller: deleting a whole client removes those of all its datasets at
     * once.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void removeHarvestedDatasetInNewTransaction(Dataset doomedDataset) {
        removeHarvestedDataset(doomedDataset);
    }

    /**
     * Removes a harvested dataset together with its search index documents:
     * the removal of a single dataset that its source no longer provides.
     * The documents are deleted only once the database has accepted the
     * removal, so that a removal the database rejects leaves the dataset
     * searchable.
     *
     * @throws javax.persistence.EntityNotFoundException when there is no
     *         dataset with the id
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void removeHarvestedDatasetByIdInNewTransaction(Long datasetId) {
        Dataset doomedDataset = datasetRepository.getById(datasetId);
        List<Long> fileIds = doomedDataset.getFiles().stream()
                .map(DataFile::getId)
                .collect(toList());
        removeHarvestedDataset(doomedDataset);
        datasetRepository.flush();
        indexService.deleteHarvestedDocuments(datasetId, fileIds);
    }

    // -------------------- PRIVATE --------------------

    private void removeHarvestedDataset(Dataset doomedDataset) {
        for (DataFile harvestedFile : doomedDataset.getFiles()) {
            logger.fine("removing file: " + harvestedFile.getId());
            dataFileRepository.mergeAndDelete(harvestedFile);
        }
        logger.fine("removing dataset: " + doomedDataset.getId());
        doomedDataset.setFiles(null);
        datasetRepository.mergeAndDelete(doomedDataset);
        oaiRecordService.markOaiRecordsAsRemoved(doomedDataset.getGlobalId().asString());
    }
}
