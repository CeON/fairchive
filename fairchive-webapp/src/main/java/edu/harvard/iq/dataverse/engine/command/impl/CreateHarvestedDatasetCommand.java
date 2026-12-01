package edu.harvard.iq.dataverse.engine.command.impl;

import edu.harvard.iq.dataverse.engine.command.CommandContext;
import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.engine.command.RequiredPermissions;
import edu.harvard.iq.dataverse.persistence.dataset.Dataset;
import edu.harvard.iq.dataverse.persistence.user.Permission;

/**
 * Creates a new harvested dataset. Harvested datasets are indexed locally, while their
 * data actually lives in a different Dataverse installation.
 *
 * @author michael
 */
@SuppressWarnings("serial")
@RequiredPermissions(Permission.AddDataset)
public class CreateHarvestedDatasetCommand extends AbstractCreateDatasetCommand {

    public CreateHarvestedDatasetCommand(Dataset theDataset, DataverseRequest aRequest) {
        super(theDataset, aRequest);
    }

    @Override
    protected void handlePid(Dataset theDataset, CommandContext ctxt) {
        theDataset.setGlobalIdCreateTime(getTimestamp());
    }

    /**
     * Marks the import as a metadata change, so that the next OAI set export
     * gives the record a new datestamp and incremental harvesters fetch it.
     * <p>
     * For now this marks every harvested dataset on every harvest: a
     * re-harvest deletes and re-creates each dataset, changed or not, so all
     * of them get a new datestamp. Once re-harvesting detects unchanged
     * records and updates only the changed ones in place
     * (kmd-aggregator#26), only real changes should be marked.
     */
    @Override
    protected void postPersist(Dataset theDataset, CommandContext ctxt) {
        theDataset.setLastChangeForExporterTime(getTimestamp());
    }

}
