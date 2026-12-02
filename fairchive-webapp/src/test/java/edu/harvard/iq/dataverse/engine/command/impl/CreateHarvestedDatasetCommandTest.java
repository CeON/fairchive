package edu.harvard.iq.dataverse.engine.command.impl;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import edu.harvard.iq.dataverse.engine.command.CommandContext;
import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.persistence.dataset.Dataset;

@ExtendWith(MockitoExtension.class)
class CreateHarvestedDatasetCommandTest {

    @Mock
    private DataverseRequest request;

    @Mock
    private CommandContext ctxt;

    // -------------------- TESTS --------------------

    @Test
    void handlePid() {
        // given
        Dataset dataset = new Dataset();
        CreateHarvestedDatasetCommand command = new CreateHarvestedDatasetCommand(dataset, request);

        // when
        command.handlePid(dataset, ctxt);

        // then
        assertThat(dataset.getGlobalIdCreateTime()).isEqualTo(command.getTimestamp());
    }

    @Test
    void postPersist() {
        // given
        Dataset dataset = new Dataset();
        CreateHarvestedDatasetCommand command = new CreateHarvestedDatasetCommand(dataset, request);

        // when
        command.postPersist(dataset, ctxt);

        // then
        assertThat(dataset.getLastChangeForExporterTime().getOrNull()).isEqualTo(command.getTimestamp());
    }
}
