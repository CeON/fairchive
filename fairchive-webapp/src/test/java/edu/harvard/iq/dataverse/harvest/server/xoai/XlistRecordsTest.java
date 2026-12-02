package edu.harvard.iq.dataverse.harvest.server.xoai;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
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
class XlistRecordsTest {

    @Mock
    private ExportService exportService;

    @Mock
    private DatasetVersionRepository repository;

    // -------------------- TESTS --------------------

    @Test
    void writeToStream__skipsRecordWithoutMetadata() throws Exception {
        // given
        DatasetVersion version = new DatasetVersion();
        when(repository.findLatestReleasedByGlobalId(anyString(), eq("10.5072"), eq("FK2/GOOD")))
                .thenReturn(Optional.of(version));
        when(repository.findLatestReleasedByGlobalId(anyString(), eq("10.5072"), eq("FK2/GONE")))
                .thenReturn(Optional.empty());
        doAnswer(invocation -> {
            invocation.<Writer>getArgument(0).write("<oai_dc:dc/>");
            return null;
        }).when(exportService).export(any(Writer.class), eq(version), eq(ExporterType.DUBLINCORE));

        XlistRecords listRecords = new XlistRecords();
        listRecords.withRecord(givenRecord("doi:10.5072/FK2/GONE"));
        listRecords.withRecord(givenRecord("doi:10.5072/FK2/GOOD"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        // when
        listRecords.writeToStream(out, exportService, repository, "https://fairchive.example");

        // then
        assertThat(new String(out.toByteArray(), UTF_8))
                .contains("doi:10.5072/FK2/GOOD")
                .doesNotContain("doi:10.5072/FK2/GONE")
                .startsWith("<record>")
                .endsWith("</record>");
    }

    // -------------------- PRIVATE --------------------

    private Xrecord givenRecord(String globalId) {
        Xrecord record = new Xrecord().withFormatName("oai_dc").withGlobalId(globalId);
        record.withHeader(new Header().withIdentifier(globalId).withDatestamp(new Date(0)));
        return record;
    }
}
