package edu.harvard.iq.dataverse.harvest.server.xoai;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.dspace.xoai.model.oaipmh.Error.Code.ID_DOES_NOT_EXIST;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.Date;
import java.util.Optional;

import org.dspace.xoai.model.oaipmh.Header;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import edu.harvard.iq.dataverse.export.ExportService;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersionRepository;

@ExtendWith(MockitoExtension.class)
class XgetRecordTest {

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
        Xrecord record = givenRecord();
        record.getHeader().withStatus(Header.Status.DELETED);

        // when
        byte[] recordElement = new XgetRecord(record).toRecordElement(exportService, repository, DATAVERSE_URL);

        // then
        assertThat(new String(recordElement, UTF_8))
                .startsWith("<record><header status=\"deleted\"><identifier>" + GLOBAL_ID + "</identifier>")
                .endsWith("</record>");
    }

    @Test
    void toRecordElement__datasetGone() {
        // given
        XgetRecord getRecord = new XgetRecord(givenRecord());
        when(repository.findLatestReleasedByGlobalId(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> getRecord.toRecordElement(exportService, repository, DATAVERSE_URL))
                .isInstanceOfSatisfying(RecordRenderingException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ID_DOES_NOT_EXIST));
    }

    @Test
    void toRecordElement__nullRecord() {
        // given
        XgetRecord getRecord = new XgetRecord(null);

        // when & then
        assertThatThrownBy(() -> getRecord.toRecordElement(exportService, repository, DATAVERSE_URL))
                .isInstanceOf(IOException.class);
    }

    // -------------------- PRIVATE --------------------

    private Xrecord givenRecord() {
        Xrecord record = new Xrecord().withFormatName("oai_dc").withGlobalId(GLOBAL_ID);
        record.withHeader(new Header().withIdentifier(GLOBAL_ID).withDatestamp(new Date(0)));
        return record;
    }
}
