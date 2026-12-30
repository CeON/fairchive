package edu.harvard.iq.dataverse.harvest.client;

import static java.util.logging.Level.INFO;
import static java.util.logging.Level.SEVERE;
import static java.util.logging.Logger.getLogger;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.logging.FileHandler;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

import javax.annotation.PostConstruct;
import javax.ejb.Asynchronous;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.faces.bean.ManagedBean;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestType;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;

/**
 * @author Leonid Andreev
 */
@Stateless(name = "harvesterService")
@ManagedBean
public class HarvesterServiceBean {
    @PersistenceContext(unitName = "VDCNet-ejbPU")
    private EntityManager em;

    @EJB
    private HarvestingClientDao harvestingClientService;
    @EJB
    private OAIHarvester oaiHarvester;
    @EJB
    private DataciteDOIHarvester dataciteDOIHarvester;
    @EJB
    private HarvestFailureNotifier harvestFailureNotifier;

    private final Map<HarvestType, Harvester> harvesterMap = new HashMap<>();

    private static final Logger logger = getLogger(HarvesterServiceBean.class.getName());
    private static final SimpleDateFormat logFormatter = new SimpleDateFormat("yyyy-MM-dd'T'HH-mm-ss");

    public HarvesterServiceBean() {

    }

    // -------------------- LOGIC --------------------

    @PostConstruct
    public void postConstruct() {
        this.harvesterMap.put(this.oaiHarvester.harvestType(), this.oaiHarvester);
        this.harvesterMap.put(this.dataciteDOIHarvester.harvestType(), this.dataciteDOIHarvester);
    }

    /**
     * Called to run an "On Demand" harvest.
     */
    @Asynchronous
    public void doAsyncHarvest(final DataverseRequest request, final HarvestingClient client) {

        try {
            doHarvest(request, client.getId(),
                    HarvestTrigger.manual(request.getUser().getDisplayInfo().getTitle()));
        } catch (final Exception e) {
            logger.log(SEVERE, "Could not run an asynchronous harvest, client=" + client.getName(), e);
        }
    }

    /**
     * Run a scheduled harvest for an individual harvesting Dataverse
     *
     * @param request
     * @param harvestingClientId
     * @throws IOException
     */
    public void doHarvest(final DataverseRequest request, final Long harvestingClientId)
    				throws IOException {
        doHarvest(request, harvestingClientId, HarvestTrigger.scheduled());
    }

    // -------------------- PRIVATE --------------------

    private void doHarvest(final DataverseRequest request, final Long harvestingClientId,
            final HarvestTrigger trigger) throws IOException {

        final HarvestingClient client = harvestingClientService.find(harvestingClientId);
        if (client == null) {
            throw new IOException("No such harvesting client: id=" + harvestingClientId);
        }

        final Dataverse harvestingDataverse = client.getDataverse();

        final String logTimestamp = logFormatter.format(new Date());
        Logger hdLogger = getLogger(HarvesterServiceBean.class.getName() + '.' + 
        		harvestingDataverse.getAlias() + logTimestamp);
        final String logFileName = "../logs" + File.separator + "harvest_" + 
        		client.getName() + '_' + logTimestamp + ".log";
        final FileHandler fileHandler = new FileHandler(logFileName);
        fileHandler.setFormatter(new SimpleFormatter()); 
        hdLogger.setUseParentHandlers(false);
        hdLogger.addHandler(fileHandler);

        try {
            final Date startTime = new Date();
            if (this.harvestingClientService.startHarvest(harvestingClientId, startTime)) {
                harvest(request, client, trigger, startTime, hdLogger);
            } else {
                hdLogger.log(SEVERE, "Cannot begin harvesting, Dataverse " + 
                		harvestingDataverse.getName() + " is currently being harvested.");
            }
        } finally {
            fileHandler.close();
            hdLogger.removeHandler(fileHandler);
        }
    }

    /**
     * Runs a harvest the client was marked for, records its result, and
     * clears the mark; only the run that set the mark may clear it. The
     * superusers are notified when the harvest fails.
     */
    void harvest(final DataverseRequest request, final HarvestingClient client,
            final HarvestTrigger trigger, final Date startTime, final Logger hdLogger) {
        final Long harvestingClientId = client.getId();
        try {
            final HarvesterResult result = resolveHarvester(client).harvest(request, client, hdLogger);

            this.harvestingClientService.setHarvestSuccess(harvestingClientId, new Date(), result);
            hdLogger.log(INFO, "COMPLETED HARVEST, client=" + client.getName()
                    + ", type=" + client.getHarvestType());
            hdLogger.log(INFO, "Datasets created: " + result.getNumHarvested() + 
            		", datasets updated: " + result.getNumUpdated() + 
            		", datasets unchanged: " + result.getNumUnchanged() + 
            		", datasets deleted: " + result.getNumDeleted() + 
            		", datasets failed: " + result.getNumFailed());
        } catch (Throwable e) {
            hdLogger.log(SEVERE, "Exception processing harvest, client=" + client.getName()
                    + ", type=" + client.getHarvestType() + ' ' + e.getClass().getName(), e);
            hdLogger.log(INFO, "HARVEST NOT COMPLETED DUE TO UNEXPECTED ERROR.");
            // TODO:
            // even though this harvesting run failed, we may have had successfully
            // processed some number of datasets, by the time the exception was thrown.
            // We should record that number too. And the number of the datasets that
            // had failed, that we may have counted.  -- L.A. 4.4
            final Date failureTime = new Date();
            final String reason = Objects.toString(e.getMessage(), e.getClass().getName());
            this.harvestingClientService.setHarvestFailure(harvestingClientId, failureTime, reason);
            this.harvestFailureNotifier.notifyFailed(client, trigger, startTime, failureTime, reason);
        } finally {
            this.harvestingClientService.resetHarvestInProgress(harvestingClientId);
        }
    }

    private Harvester resolveHarvester(final HarvestingClient client) {
        final Harvester harvester = this.harvesterMap.get(client.getHarvestType());
        if (harvester == null) {
            throw new IllegalStateException("Unsupported harvest type");
        }

        return harvester;
    }
}
