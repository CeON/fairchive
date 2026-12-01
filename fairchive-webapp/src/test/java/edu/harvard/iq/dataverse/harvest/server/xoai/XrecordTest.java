package edu.harvard.iq.dataverse.harvest.server.xoai;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.dspace.xoai.model.oaipmh.Error.Code.CANNOT_DISSEMINATE_FORMAT;
import static org.dspace.xoai.model.oaipmh.Error.Code.ID_DOES_NOT_EXIST;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.Writer;
import java.util.Date;
import java.util.Optional;

import org.dspace.xoai.model.oaipmh.Header;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import edu.harvard.iq.dataverse.export.ExportService;
import edu.harvard.iq.dataverse.export.ExporterType;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersion;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersionRepository;

@ExtendWith(MockitoExtension.class)
class XrecordTest {

    private static final String GLOBAL_ID = "doi:10.5072/FK2/ABC";
    private static final String DATAVERSE_URL = "https://fairchive.example";

    @Mock
    private ExportService exportService;

    @Mock
    private DatasetVersionRepository repository;

    // -------------------- TESTS --------------------

    @Test
    void toRecordElement() throws Exception {
        // given
        DatasetVersion version = new DatasetVersion();
        mockReleasedVersion(Optional.of(version));
        doAnswer(invocation -> {
            invocation.<Writer>getArgument(0).write("<oai_dc:dc/>");
            return null;
        }).when(exportService).export(any(Writer.class), eq(version), eq(ExporterType.DUBLINCORE));

        // when
        byte[] recordElement = givenRecord(false).toRecordElement(exportService, repository, DATAVERSE_URL);

        // then
        assertThat(new String(recordElement, UTF_8))
                .startsWith("<record><header><identifier>" + GLOBAL_ID + "</identifier>")
                .endsWith("<metadata><oai_dc:dc/></metadata></record>");
    }

    @Test
    void toRecordElement__exporterFails() throws Exception {
        // given
        mockReleasedVersion(Optional.of(new DatasetVersion()));
        doThrow(new IllegalStateException("broken metadata"))
                .when(exportService).export(any(Writer.class), any(DatasetVersion.class), any(ExporterType.class));

        // when & then
        assertThatThrownBy(() -> givenRecord(false).toRecordElement(exportService, repository, DATAVERSE_URL))
                .isInstanceOfSatisfying(RecordRenderingException.class,
                        e -> assertThat(e.getCode()).isEqualTo(CANNOT_DISSEMINATE_FORMAT));
    }

    @Test
    void toRecordElement__noReleasedVersion() {
        // given
        mockReleasedVersion(Optional.empty());

        // when & then
        assertThatThrownBy(() -> givenRecord(false).toRecordElement(exportService, repository, DATAVERSE_URL))
                .isInstanceOfSatisfying(RecordRenderingException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ID_DOES_NOT_EXIST));
        verifyNoInteractions(exportService);
    }

    @Test
    void toRecordElement__deletedRecord() throws Exception {
        // when
        byte[] recordElement = givenRecord(true).toRecordElement(exportService, repository, DATAVERSE_URL);

        // then
        assertThat(new String(recordElement, UTF_8))
                .startsWith("<record><header status=\"deleted\">")
                .doesNotContain("<metadata>");
        verifyNoInteractions(exportService, repository);
    }

    // -------------------- PRIVATE --------------------

    private void mockReleasedVersion(Optional<DatasetVersion> version) {
        when(repository.findLatestReleasedByGlobalId(anyString(), anyString(), anyString())).thenReturn(version);
    }

    private Xrecord givenRecord(boolean deleted) {
        Header header = new Header().withIdentifier(GLOBAL_ID).withDatestamp(new Date(0));
        if (deleted) {
            header.withStatus(Header.Status.DELETED);
        }
        Xrecord record = new Xrecord().withFormatName("oai_dc").withGlobalId(GLOBAL_ID);
        record.withHeader(header);
        return record;
    }
}
