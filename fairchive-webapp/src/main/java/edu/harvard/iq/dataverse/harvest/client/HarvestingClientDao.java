package edu.harvard.iq.dataverse.harvest.client;

import static javax.persistence.LockModeType.PESSIMISTIC_WRITE;

import edu.harvard.iq.dataverse.persistence.harvest.ClientHarvestRun;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;

import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.EntityManager;
import javax.persistence.NoResultException;
import javax.persistence.NonUniqueResultException;
import javax.persistence.PersistenceContext;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.logging.Logger;

/**
 * @author Leonid Andreev
 * <p>
 * Dedicated service for managing Harvesting Client Configurations
 */
@SuppressWarnings("serial")
@Stateless
public class HarvestingClientDao implements java.io.Serializable {

    @PersistenceContext(unitName = "VDCNet-ejbPU")
    private EntityManager em;

    private static final Logger logger = Logger.getLogger("edu.harvard.iq.dataverse.harvest.client.HarvestingClinetServiceBean");

    /**
     * Why a run ended by {@link #resetAllHarvestsInProgress(Date)} failed.
     */
    static final String INTERRUPTED_RUN_MESSAGE = "Interrupted by a restart of the server";

    public HarvestingClient find(Object pk) {
        return em.find(HarvestingClient.class, pk);
    }

    public HarvestingClient findByNickname(String nickName) {
        try {
            return em.createQuery("SELECT hc FROM HarvestingClient hc WHERE LOWER(hc.name)=:nickName", HarvestingClient.class)
                    .setParameter("nickName", nickName.toLowerCase())
                    .getSingleResult();
        } catch (NoResultException | NonUniqueResultException ex) {
            logger.fine("Unable to find a single harvesting client by nickname \"" + nickName + "\": " + ex);
            return null;
        }
    }

    /**
     * All harvesting clients, of every harvest type, ordered by nickname.
     */
    public List<HarvestingClient> getAllHarvestingClients() {
        try {
            return em.createQuery("SELECT object(c) FROM HarvestingClient AS c ORDER BY c.name", HarvestingClient.class)
                    .getResultList();
        } catch (Exception ex) {
            logger.warning("Unknown exception caught while looking up configured Harvesting Clients: " + ex.getMessage());
        }
        return null;
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void resetHarvestInProgress(Long hcId) {
        HarvestingClient harvestingClient = em.find(HarvestingClient.class, hcId);
        if (harvestingClient == null) {
            return;
        }
        em.refresh(harvestingClient);
        harvestingClient.setHarvestingNow(false);

        // And if there is an unfinished RunResult object, we'll
        // just mark it as a failure:
        if (harvestingClient.getLastRun() != null
                && harvestingClient.getLastRun().isInProgress()) {
            harvestingClient.getLastRun().setFailed();
        }

    }

    /**
     * Starts a run of the client: marks it as harvesting and records a run
     * in progress, unless it is harvesting already. The client's row stays
     * locked from the check until the commit, so of two runs started at
     * once only one starts.
     *
     * @return false when the client is harvesting already, or does not
     *         exist; nothing is changed then
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public boolean startHarvest(Long hcId, Date startTime) {
        HarvestingClient harvestingClient = em.find(HarvestingClient.class, hcId, PESSIMISTIC_WRITE);
        if (harvestingClient == null || harvestingClient.isHarvestingNow()) {
            return false;
        }
        harvestingClient.setHarvestingNow(true);
        ClientHarvestRun currentRun = new ClientHarvestRun();
        currentRun.setHarvestingClient(harvestingClient);
        currentRun.setStartTime(startTime);
        currentRun.setInProgress();
        harvestingClient.getRunHistory().add(currentRun);
        return true;
    }

    /**
     * Ends every run left in progress, as failed with
     * {@value #INTERRUPTED_RUN_MESSAGE}, and clears the clients' harvesting
     * flags: for the start of the server, when no run can be in progress and
     * a flag still set was left by a run the server's shutdown interrupted.
     * Without this such a client could not be harvested again.
     *
     * @param currentTime recorded as the finish time of the interrupted runs
     * @return the runs ended
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public List<ClientHarvestRun> resetAllHarvestsInProgress(Date currentTime) {
        List<ClientHarvestRun> interruptedRuns = new ArrayList<>();
        List<HarvestingClient> harvestingClients = em.createQuery(
                "SELECT c FROM HarvestingClient c WHERE c.harvestingNow = true", HarvestingClient.class)
                .getResultList();
        for (HarvestingClient harvestingClient : harvestingClients) {
            logger.warning("Harvesting client id=" + harvestingClient.getId()
                    + " was left harvesting by an interrupted run; resetting it");
            harvestingClient.setHarvestingNow(false);
            ClientHarvestRun lastRun = harvestingClient.getLastRun();
            if (isInProgress(lastRun)) {
                lastRun.setFailed();
                lastRun.setFinishTime(currentTime);
                lastRun.setErrorMessage(INTERRUPTED_RUN_MESSAGE);
                interruptedRuns.add(lastRun);
            }
        }
        return interruptedRuns;
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void setDeleteInProgress(Long hcId) {
        HarvestingClient harvestingClient = em.find(HarvestingClient.class, hcId);
        if (harvestingClient == null) {
            return;
        }
        em.refresh(harvestingClient); // why are we doing this?
        harvestingClient.setDeleteInProgress(true);
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void setHarvestSuccess(Long hcId, Date currentTime, HarvesterResult result) {
        HarvestingClient harvestingClient = em.find(HarvestingClient.class, hcId);
        if (harvestingClient == null) {
            return;
        }
        em.refresh(harvestingClient);

        ClientHarvestRun currentRun = harvestingClient.getLastRun();

        if (currentRun != null && currentRun.isInProgress()) {
            // TODO: what if there's no current run in progress? should we just
            // give up quietly, or should we make a noise of some kind? -- L.A. 4.4      

            currentRun.setSuccess();
            currentRun.setFinishTime(currentTime);
            currentRun.setHarvestedDatasetCount((long) result.getNumHarvested());
            currentRun.setFailedDatasetCount((long) result.getNumFailed());
            currentRun.setDeletedDatasetCount((long) result.getNumDeleted());
            currentRun.setUpdatedDatasetCount((long) result.getNumUpdated());
            currentRun.setUnchangedDatasetCount((long) result.getNumUnchanged());
        }
    }

    /**
     * Ends the run in progress as failed.
     *
     * @param errorMessage why it failed, shown with the run's result
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void setHarvestFailure(Long hcId, Date currentTime, String errorMessage) {
        HarvestingClient harvestingClient = em.find(HarvestingClient.class, hcId);
        if (harvestingClient == null) {
            return;
        }
        em.refresh(harvestingClient);

        ClientHarvestRun currentRun = harvestingClient.getLastRun();

        if (currentRun != null && currentRun.isInProgress()) {
            // TODO: what if there's no current run in progress? should we just
            // give up quietly, or should we make a noise of some kind? -- L.A. 4.4      

            currentRun.setFailed();
            currentRun.setFinishTime(currentTime);
            currentRun.setErrorMessage(errorMessage);
        }
    }

    /**
     * Number of datasets harvested by any of the given clients. Counted
     * through the client a dataset was harvested from, so a client with no
     * destination collection is no obstacle, and a dataset created directly
     * in a collection a client harvests into is not counted.
     */
    public Long getNumberOfHarvestedDatasetByClients(List<HarvestingClient> clients) {
        if (clients.isEmpty()) {
            return 0L;
        }
        try {
            return em.createQuery("SELECT COUNT(d) FROM Dataset d WHERE d.harvestedFrom IN :clients", Long.class)
                    .setParameter("clients", clients)
                    .getSingleResult();
        } catch (Exception ex) {
            logger.info("Warning: exception trying to count harvested datasets by clients: " + ex.getMessage());
            return 0L;
        }
    }

    // -------------------- PRIVATE --------------------

    private static boolean isInProgress(ClientHarvestRun run) {
        return run != null && run.isInProgress();
    }
}
