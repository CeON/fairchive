package edu.harvard.iq.dataverse.harvest.client;

import edu.harvard.iq.dataverse.DataverseDao;
import edu.harvard.iq.dataverse.arquillian.arquillianexamples.WebappArquillianDeployment;
import edu.harvard.iq.dataverse.persistence.harvest.ClientHarvestRun;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestType;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClientRepository;
import org.jboss.arquillian.transaction.api.annotation.TransactionMode;
import org.jboss.arquillian.transaction.api.annotation.Transactional;
import org.junit.jupiter.api.Test;

import javax.inject.Inject;
import java.util.Date;
import java.util.List;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@Transactional(TransactionMode.ROLLBACK)
public class HarvestingClientDaoIT extends WebappArquillianDeployment {

    @Inject
    private HarvestingClientDao harvestingClientDao;

    @Inject
    private DataverseDao dataverseDao;

    @Inject
    private HarvestingClientRepository harvestingClientRepository;

    // -------------------- TESTS --------------------

    @Test
    public void getAllHarvestingClients__everyHarvestType() {
        // given
        harvestingClientRepository.save(givenDataciteClient());

        // when
        List<HarvestingClient> clients = harvestingClientDao.getAllHarvestingClients();

        // then
        assertThat(clients).extracting(HarvestingClient::getName, HarvestingClient::getHarvestType)
                .containsExactly(
                        tuple("datacite_client", HarvestType.DATACITE_DOI),
                        tuple("harvest_client_name", HarvestType.OAI));
    }

    @Test
    public void getNumberOfHarvestedDatasetByClients__harvestedDatasetsOnly() {
        // given
        List<HarvestingClient> clients = singletonList(harvestingClientRepository.getById(12L));

        // when
        Long count = harvestingClientDao.getNumberOfHarvestedDatasetByClients(clients);

        // then
        assertThat(count).isEqualTo(1L);
    }

    @Test
    public void getNumberOfHarvestedDatasetByClients__clientWithoutCollection() {
        // given
        HarvestingClient clientWithoutCollection = givenDataciteClient();
        clientWithoutCollection.setDataverse(null);
        harvestingClientRepository.save(clientWithoutCollection);
        List<HarvestingClient> clients = harvestingClientDao.getAllHarvestingClients();

        // when
        Long count = harvestingClientDao.getNumberOfHarvestedDatasetByClients(clients);

        // then
        assertThat(count).isEqualTo(1L);
    }

    @Test
    public void getNumberOfHarvestedDatasetByClients__noClients() {
        // when
        Long count = harvestingClientDao.getNumberOfHarvestedDatasetByClients(emptyList());

        // then
        assertThat(count).isEqualTo(0L);
    }

    @Test
    @Transactional(TransactionMode.DISABLED)
    public void startHarvest__notHarvesting() {
        // when
        boolean started = harvestingClientDao.startHarvest(12L, new Date());

        // then
        assertThat(started).isTrue();
        HarvestingClient client = harvestingClientDao.find(12L);
        assertThat(client.isHarvestingNow()).isTrue();
        assertThat(client.getLastRun().isInProgress()).isTrue();
        assertThat(client.getRunHistory()).hasSize(1);
    }

    @Test
    @Transactional(TransactionMode.DISABLED)
    public void startHarvest__harvestingAlready() {
        // given
        harvestingClientDao.startHarvest(12L, new Date());

        // when
        boolean started = harvestingClientDao.startHarvest(12L, new Date());

        // then
        assertThat(started).isFalse();
        assertThat(harvestingClientDao.find(12L).getRunHistory()).hasSize(1);
    }

    @Test
    @Transactional(TransactionMode.DISABLED)
    public void resetAllHarvestsInProgress() {
        // given
        harvestingClientDao.startHarvest(12L, new Date());

        Date restartTime = new Date();

        // when
        List<ClientHarvestRun> interruptedRuns = harvestingClientDao.resetAllHarvestsInProgress(restartTime);

        // then
        assertThat(interruptedRuns)
                .extracting(run -> run.getHarvestingClient().getId())
                .containsExactly(12L);
        HarvestingClient client = harvestingClientDao.find(12L);
        assertThat(client.isHarvestingNow()).isFalse();
        assertThat(client.getLastRun().isFailed()).isTrue();
        assertThat(client.getLastRun().getFinishTime().getTime()).isEqualTo(restartTime.getTime());
        assertThat(client.getLastRun().getErrorMessage()).isEqualTo(HarvestingClientDao.INTERRUPTED_RUN_MESSAGE);
    }

    @Test
    @Transactional(TransactionMode.DISABLED)
    public void setHarvestFailure__errorMessage() {
        // given
        harvestingClientDao.startHarvest(12L, new Date());

        // when
        harvestingClientDao.setHarvestFailure(12L, new Date(), "The query matches 3 records, the limit is 2");

        // then
        assertThat(harvestingClientDao.find(12L).getLastRun().getErrorMessage())
                .isEqualTo("The query matches 3 records, the limit is 2");
    }

    @Test
    @Transactional(TransactionMode.DISABLED)
    public void setHarvestSuccess__counts() {
        // given
        harvestingClientDao.startHarvest(12L, new Date());
        HarvesterResult result = new HarvesterResult();
        result.incrementHarvested();
        result.incrementUpdated();
        result.incrementUpdated();
        result.incrementUnchanged();
        result.incrementDeleted();
        result.incrementFailed();

        // when
        harvestingClientDao.setHarvestSuccess(12L, new Date(), result);

        // then
        assertThat(harvestingClientDao.find(12L).getLastRun())
                .extracting(ClientHarvestRun::getHarvestedDatasetCount, ClientHarvestRun::getUpdatedDatasetCount,
                        ClientHarvestRun::getUnchangedDatasetCount, ClientHarvestRun::getDeletedDatasetCount,
                        ClientHarvestRun::getFailedDatasetCount)
                .containsExactly(1L, 2L, 1L, 1L, 1L);
    }

    // -------------------- PRIVATE --------------------

    private HarvestingClient givenDataciteClient() {
        HarvestingClient client = new HarvestingClient();
        client.setName("datacite_client");
        client.setHarvestType(HarvestType.DATACITE_DOI);
        client.setDataverse(dataverseDao.findByAlias("ownmetadatablocks"));
        client.setHarvesterConfig("{\"dois\":[\"10.5072/a\"]}");
        return client;
    }
}
