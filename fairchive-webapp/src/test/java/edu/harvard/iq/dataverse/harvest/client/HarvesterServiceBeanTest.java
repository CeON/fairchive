package edu.harvard.iq.dataverse.harvest.client;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Date;
import java.util.logging.Logger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import edu.harvard.iq.dataverse.api.imports.ImportException;
import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestType;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;

@ExtendWith(MockitoExtension.class)
public class HarvesterServiceBeanTest {

    @InjectMocks
    private HarvesterServiceBean harvesterService;

    @Mock
    private HarvestingClientDao harvestingClientService;
    @Mock
    private OAIHarvester oaiHarvester;
    @Mock
    private DataciteDOIHarvester dataciteDOIHarvester;
    @Mock
    private HarvestFailureNotifier harvestFailureNotifier;
    @Mock
    private DataverseRequest request;

    private final HarvestingClient client = new HarvestingClient();
    private final HarvestTrigger trigger = HarvestTrigger.scheduled();
    private final Date startTime = new Date();
    private final Logger logger = Logger.getLogger(HarvesterServiceBeanTest.class.getName());

    @BeforeEach
    public void setUp() {
        when(oaiHarvester.harvestType()).thenReturn(HarvestType.OAI);
        when(dataciteDOIHarvester.harvestType()).thenReturn(HarvestType.DATACITE_DOI);
        harvesterService.postConstruct();
        client.setId(1L);
        client.setHarvestType(HarvestType.OAI);
    }

    // -------------------- TESTS --------------------

    @Test
    public void harvest__failureRecordedAndNotified() throws ImportException {
        // given
        doThrow(new ImportException("source is down")).when(oaiHarvester).harvest(request, client, logger);

        // when
        harvesterService.harvest(request, client, trigger, startTime, logger);

        // then
        verify(harvestingClientService).setHarvestFailure(eq(1L), any(Date.class), eq("source is down"));
        verify(harvestFailureNotifier).notifyFailed(eq(client), eq(trigger), eq(startTime), any(Date.class),
                eq("source is down"));
        verify(harvestingClientService).resetHarvestInProgress(1L);
    }

    @Test
    public void harvest__successWithFailedRecordsNotNotified() throws ImportException {
        // given
        HarvesterResult result = new HarvesterResult();
        result.incrementFailed();
        when(oaiHarvester.harvest(request, client, logger)).thenReturn(result);

        // when
        harvesterService.harvest(request, client, trigger, startTime, logger);

        // then
        verify(harvestingClientService).setHarvestSuccess(eq(1L), any(Date.class), eq(result));
        verifyNoInteractions(harvestFailureNotifier);
    }
}
