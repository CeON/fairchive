package edu.harvard.iq.dataverse.harvest.client;

import edu.harvard.iq.dataverse.api.imports.ImportException;
import edu.harvard.iq.dataverse.api.imports.ImportServiceBean;
import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.globalid.DataCiteDoisPage;
import edu.harvard.iq.dataverse.globalid.DataCiteFindDoiResponse;
import edu.harvard.iq.dataverse.globalid.DataCiteRestApiClient;
import edu.harvard.iq.dataverse.harvest.client.DataciteReconciliation.RecordStatus;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetRepository;
import edu.harvard.iq.dataverse.persistence.dataset.HarvestedDatasetState;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestType;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;
import org.apache.http.client.HttpResponseException;

import javax.ejb.AsyncResult;
import javax.ejb.Asynchronous;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.inject.Inject;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import static edu.harvard.iq.dataverse.globalid.DataCiteRestApiClient.FIRST_CURSOR;
import static edu.harvard.iq.dataverse.globalid.DataCiteRestApiClient.MAX_PAGE_SIZE;
import static java.util.Collections.emptyList;
import static javax.ejb.TransactionAttributeType.NOT_SUPPORTED;

/**
 * Harvests records from the DataCite REST API: the DOIs and the records
 * matching a DataCite search, both as configured with the harvesting client
 * ({@link DataciteHarvesterConfig}).
 * <p>
 * A harvest reconciles the client's datasets with what DataCite returns
 * ({@link DataciteReconciliation}): it imports the records not harvested yet,
 * replaces the datasets whose records changed since they were harvested,
 * leaves the others alone, and removes the datasets whose records DataCite no
 * longer returns &ndash; withdrawn at the source, or out of the query. A DOI
 * the configuration excludes counts as not returned. It removes nothing unless
 * it read everything DataCite returns.
 * <p>
 * Runs outside any transaction: each dataset is imported or removed in a
 * transaction of its own, so that one failing does not undo the others.
 */
@Stateless
@LocalBean
@TransactionAttribute(NOT_SUPPORTED)
public class DataciteDOIHarvester implements Harvester {

    private static final Logger logger = Logger.getLogger(DataciteDOIHarvester.class.getCanonicalName());

    /**
     * DataCite search parameter that limits the fields returned for each
     * record.
     */
    static final String FIELDS_PARAM = "fields[dois]";

    /**
     * Asks DataCite for the DOI and update time of each record only; enough
     * for a dry run, which imports nothing.
     */
    static final String DRY_RUN_FIELDS = "doi,updated";

    private static final int NOT_FOUND = 404;

    @Inject
    private DataCiteRestApiClient dataCiteRestApiClient;

    @Inject
    private ImportServiceBean importService;

    @Inject
    private DataciteDatasetMapper dataciteDatasetMapper;

    @Inject
    private DatasetRepository datasetRepository;

    @Inject
    private DeleteHarvestedDatasetsService deleteHarvestedDatasetsService;

    // -------------------- LOGIC --------------------

    @Override
    public HarvestType harvestType() {
        return HarvestType.DATACITE_DOI;
    }

    /**
     * Reconciles the client's datasets with the records DataCite returns for
     * its configuration: the records the configured search matches, and the
     * configured DOIs. A record that fails to import is counted as failed
     * and the harvest goes on; a failed one that was harvested earlier keeps
     * its previous dataset.
     * <p>
     * The configuration is validated when it is saved with the client; it is
     * validated again here, since a stored configuration may predate a rule.
     *
     * @throws ImportException when the client has no valid configuration, the
     *         search matches more records than the configuration allows, or
     *         DataCite cannot be read completely (a failed search request, or
     *         a configured DOI that fails other than by not being found)
     *         &ndash; nothing is removed then
     */
    @Override
    public HarvesterResult harvest(DataverseRequest dataverseRequest, HarvestingClient harvestingClient, Logger hdLogger)
            throws ImportException {
        DataciteHarvesterConfig config = readConfig(harvestingClient);
        DataciteReconciliation reconciliation = new DataciteReconciliation(
                datasetRepository.findHarvestedDatasetStates(harvestingClient.getId()), config.getExcludedDois());
        HarvesterResult rs = new HarvesterResult();

        forEachRecord(config, config.getSearchParams(), hdLogger, new DataciteReadProgress(),
                record -> harvestRecord(rs, dataverseRequest, harvestingClient, hdLogger, reconciliation, record));
        for (HarvestedDatasetState removed : reconciliation.getRemoved()) {
            removeDataset(rs, harvestingClient, hdLogger, removed,
                    reconciliation.isExcluded(removed.getHarvestIdentifier()));
        }

        return rs;
    }

    /**
     * Finds what a harvest with the given configuration would do to the
     * client's datasets, changing nothing. Reads only the DOI and update time
     * of each record the search matches.
     *
     * @param harvestingClientId the client whose datasets are compared, or
     *        null for a client not saved yet, which has none
     * @param progress where the dry run reports how many records it checked
     *        of how many, and where it can be stopped; once stopped, it sends
     *        no further request to DataCite
     * @throws ImportException when the configuration is invalid, or the
     *         search matches more records than it allows, or DataCite cannot
     *         be read completely, or the dry run was stopped
     */
    public DataciteDryRunResult dryRun(DataciteHarvesterConfig config, Long harvestingClientId,
                                       DataciteReadProgress progress) throws ImportException {
        validate(config);
        DataciteReconciliation reconciliation = new DataciteReconciliation(harvestingClientId == null
                ? emptyList()
                : datasetRepository.findHarvestedDatasetStates(harvestingClientId), config.getExcludedDois());
        DataciteDryRunResult result = new DataciteDryRunResult();

        Map<String, String> searchParams = new LinkedHashMap<>(config.getSearchParams());
        searchParams.put(FIELDS_PARAM, DRY_RUN_FIELDS);
        forEachRecord(config, searchParams, logger, progress, record -> countRecord(result, reconciliation, record));
        for (HarvestedDatasetState removed : reconciliation.getRemoved()) {
            result.addRemovedDoi(removed.getHarvestIdentifier());
        }

        return result;
    }

    /**
     * Runs {@link #dryRun} in the background: reading a large search takes
     * minutes, about ten seconds per thousand records.
     *
     * @return the result; {@link Future#get()} throws, as the cause of its
     *         exception, the {@link ImportException} {@link #dryRun} throws
     */
    @Asynchronous
    public Future<DataciteDryRunResult> dryRunInBackground(DataciteHarvesterConfig config, Long harvestingClientId,
                                                           DataciteReadProgress progress) throws ImportException {
        return new AsyncResult<>(dryRun(config, harvestingClientId, progress));
    }

    // -------------------- PRIVATE --------------------

    private DataciteHarvesterConfig readConfig(HarvestingClient harvestingClient) throws ImportException {
        try {
            DataciteHarvesterConfig config = DataciteHarvesterConfig.fromJson(harvestingClient.getHarvesterConfig());
            config.validate();
            return config;
        } catch (IllegalArgumentException e) {
            throw new ImportException("Invalid DataCite configuration of client " + harvestingClient.getName()
                    + ": " + e.getMessage(), e);
        }
    }

    private static void validate(DataciteHarvesterConfig config) throws ImportException {
        try {
            config.validate();
        } catch (IllegalArgumentException e) {
            throw new ImportException("Invalid DataCite configuration: " + e.getMessage(), e);
        }
    }

    /**
     * Hands every record DataCite returns for the configuration to the
     * consumer: those the search matches, then the configured DOIs. Reports
     * its progress, and stops before the next request once it is stopped.
     */
    private void forEachRecord(DataciteHarvesterConfig config, Map<String, String> searchParams, Logger hdLogger,
                               DataciteReadProgress progress, Consumer<DataCiteFindDoiResponse> consumer)
            throws ImportException {
        if (config.getQueryParams().isEmpty()) {
            progress.totalFound(config.getDoiValues().size());
        } else {
            forEachSearchResult(config, searchParams, hdLogger, progress, consumer);
        }
        for (DataciteHarvesterConfig.DOIValue doi : config.getDoiValues()) {
            throwIfStopped(progress);
            findDoi(doi, hdLogger, progress).ifPresent(consumer);
            progress.recordsChecked(1);
        }
    }

    private void forEachSearchResult(DataciteHarvesterConfig config, Map<String, String> searchParams, Logger hdLogger,
                                     DataciteReadProgress progress, Consumer<DataCiteFindDoiResponse> consumer)
            throws ImportException {
        String cursor = FIRST_CURSOR;
        while (cursor != null) {
            throwIfStopped(progress);
            DataCiteDoisPage page = searchDois(config, searchParams, cursor, progress);
            if (FIRST_CURSOR.equals(cursor)) {
                checkTotal(config, page.getMeta().getTotal(), hdLogger);
                progress.totalFound(page.getMeta().getTotal() + config.getDoiValues().size());
            }
            page.getData().forEach(consumer);
            progress.recordsChecked(page.getData().size());
            cursor = page.getData().isEmpty() ? null : DataCiteRestApiClient.nextCursor(page).orElse(null);
        }
    }

    private static void throwIfStopped(DataciteReadProgress progress) throws ImportException {
        if (progress.isStopped()) {
            throw new ImportException("Reading records from DataCite was stopped");
        }
    }

    private static void checkTotal(DataciteHarvesterConfig config, long total, Logger hdLogger) throws ImportException {
        hdLogger.info("DataCite query " + config.getSearchParams() + " matches " + total + " records");
        if (total > config.getMaxRecords()) {
            throw new ImportException("The query matches " + total + " records, the limit is "
                    + config.getMaxRecords());
        }
    }

    private DataCiteDoisPage searchDois(DataciteHarvesterConfig config, Map<String, String> searchParams, String cursor,
                                        DataciteReadProgress progress) throws ImportException {
        try {
            return dataCiteRestApiClient.searchDois(searchParams, cursor, MAX_PAGE_SIZE, progress::isStopped);
        } catch (IOException e) {
            throw new ImportException("DataCite query " + config.getSearchParams() + " failed: " + e.getMessage(), e);
        }
    }

    /**
     * Reads a configured DOI.
     *
     * @return empty when DataCite has no findable record of it (hidden or
     *         removed at the source, or mistyped)
     * @throws ImportException when DataCite fails otherwise
     */
    private Optional<DataCiteFindDoiResponse> findDoi(DataciteHarvesterConfig.DOIValue doi, Logger hdLogger,
                                                      DataciteReadProgress progress) throws ImportException {
        try {
            return Optional.of(dataCiteRestApiClient.findDoiWithRetries(doi.getAuthority(), doi.getId(),
                    progress::isStopped));
        } catch (IOException e) {
            if (isNotFound(e)) {
                hdLogger.info("DOI " + doi.getFull() + " is not findable in DataCite");
                return Optional.empty();
            }
            throw new ImportException("Failed to read DOI " + doi.getFull() + " from DataCite: " + e.getMessage(), e);
        }
    }

    private static boolean isNotFound(IOException e) {
        return e instanceof HttpResponseException && ((HttpResponseException) e).getStatusCode() == NOT_FOUND;
    }

    private void harvestRecord(HarvesterResult rs, DataverseRequest dataverseRequest, HarvestingClient harvestingClient,
                               Logger hdLogger, DataciteReconciliation reconciliation, DataCiteFindDoiResponse record) {
        DataCiteFindDoiResponse.Attributes attributes = record.getAttributes();
        RecordStatus status = reconciliation.classify(attributes.getDoi(), attributes.getUpdated());
        if (status == RecordStatus.UNCHANGED) {
            rs.incrementUnchanged();
        } else if (status == RecordStatus.NEW || status == RecordStatus.CHANGED) {
            importRecord(rs, dataverseRequest, harvestingClient, hdLogger, record, status);
        }
    }

    private void importRecord(HarvesterResult rs, DataverseRequest dataverseRequest, HarvestingClient harvestingClient,
                              Logger hdLogger, DataCiteFindDoiResponse record, RecordStatus status) {
        DataCiteFindDoiResponse.Attributes attributes = record.getAttributes();
        try {
            importService.doImportHarvestedDataset(dataverseRequest, harvestingClient, attributes.getDoi(),
                    dataciteDatasetMapper.toDataset(record), DataciteReconciliation.toUpdateTime(attributes.getUpdated()));
            if (status == RecordStatus.NEW) {
                rs.incrementHarvested();
            } else {
                rs.incrementUpdated();
            }
        } catch (Exception e) {
            rs.incrementFailed();
            hdLogger.log(Level.SEVERE, "Failed to import DOI (" + attributes.getDoi() + "); client "
                    + harvestingClient.getName()
                    + "; "
                    + e.getMessage(), e);
        }
    }

    private void removeDataset(HarvesterResult rs, HarvestingClient harvestingClient, Logger hdLogger,
                               HarvestedDatasetState removed, boolean excluded) {
        try {
            deleteHarvestedDatasetsService.removeHarvestedDatasetByIdInNewTransaction(removed.getDatasetId());
            rs.incrementDeleted();
            hdLogger.info("Removed DOI (" + removed.getHarvestIdentifier() + "), "
                    + (excluded ? "excluded in the client configuration" : "no longer returned by DataCite"));
        } catch (Exception e) {
            rs.incrementFailed();
            hdLogger.log(Level.SEVERE, "Failed to remove DOI (" + removed.getHarvestIdentifier() + "); client "
                    + harvestingClient.getName()
                    + "; "
                    + e.getMessage(), e);
        }
    }

    private static void countRecord(DataciteDryRunResult result, DataciteReconciliation reconciliation,
                                    DataCiteFindDoiResponse record) {
        DataCiteFindDoiResponse.Attributes attributes = record.getAttributes();
        RecordStatus status = reconciliation.classify(attributes.getDoi(), attributes.getUpdated());
        if (status == RecordStatus.NEW) {
            result.incrementAdded();
        } else if (status == RecordStatus.CHANGED) {
            result.incrementUpdated();
        } else if (status == RecordStatus.UNCHANGED) {
            result.incrementUnchanged();
        }
    }
}
