package edu.harvard.iq.dataverse.harvest.server.xoai;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.dspace.xoai.model.oaipmh.Error.Code.CANNOT_DISSEMINATE_FORMAT;
import static org.dspace.xoai.model.oaipmh.Error.Code.ID_DOES_NOT_EXIST;
import static org.slf4j.LoggerFactory.getLogger;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.Optional;

import org.dspace.xoai.model.oaipmh.Record;
import org.dspace.xoai.services.impl.UTCDateProvider;
import org.slf4j.Logger;

import edu.harvard.iq.dataverse.export.ExportService;
import edu.harvard.iq.dataverse.export.ExporterType;
import edu.harvard.iq.dataverse.persistence.GlobalId;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersion;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersionRepository;

/**
 * @author Leonid Andreev
 * <p>
 * This is the Dataverse extension of XOAI Record,
 * optimized to directly output a pre-exported metadata record to the
 * output stream, thus by-passing expensive parsing and writing by
 * an XML writer, as in the original XOAI implementation.
 */

public class Xrecord extends Record {
	
	public static final Logger log = getLogger(Xrecord.class);
	
    private static final byte[] METADATA_FIELD = "metadata".getBytes();
    private static final byte[] METADATA_START_ELEMENT = "<metadata>".getBytes();
    private static final byte[] METADATA_END_ELEMENT = "</metadata>".getBytes();
    private static final byte[] RECORD_START_ELEMENT = "<record>".getBytes();
    private static final byte[] RECORD_CLOSE_ELEMENT = "</record>".getBytes();
    private static final byte[] HEADER_FIELD = "header".getBytes();
    private static final byte[] STATUS_ATTRIBUTE = "status".getBytes();
    private static final byte[] IDENTIFIER_FIELD = "identifier".getBytes();
    private static final byte[] DATESTAMP_FIELD = "datestamp".getBytes();
    private static final byte[] SETSPEC_FIELD = "setSpec".getBytes();
    private static final String DATAVERSE_EXTENDED_METADATA_FORMAT = "dataverse_json";
    private static final byte[] DATAVERSE_EXTENDED_METADATA_FORMAT_BYTES = "dataverse_json".getBytes();
    private static final byte[] DATAVERSE_EXTENDED_METADATA_API = "/api/datasets/export".getBytes();
    private static final byte[] DIRECT_API_CALL = " directApiCall=\"".getBytes();
    private static final byte[] EXPORTER = "?exporter=".getBytes();
    private static final byte[] PERSISTENT_ID = "&amp;persistentId=".getBytes();
    
    private static final byte LT = '<';
    private static final byte GT = '>';
    private static final byte SLASH = '/';
	private static final byte DOUBLE_QUOTE = '"';
    private static final byte SPACE = ' ';
    private static final byte EQUALS = '=';
    
    private final static UTCDateProvider dateProvider = new UTCDateProvider();

    protected String globalId;
    protected String formatName;


    public String getGlobalId() {
        return this.globalId;
    }

    public Xrecord withGlobalId(final String id) {
        this.globalId = id;
        return this;
    }

    public String getFormatName() {
        return formatName;
    }

    public Xrecord withFormatName(String formatName) {
        this.formatName = formatName;
        return this;
    }

    /**
     * Renders the whole {@code <record>} element of this record into memory,
     * so that nothing is written to the response for a record that turns
     * out to be broken.
     *
     * @return the record element
     * @throws RecordRenderingException with {@code idDoesNotExist} if the
     *         dataset has no released version any more (it was removed
     *         before the next set export marked its record as deleted), or
     *         with {@code cannotDisseminateFormat} if its metadata cannot be
     *         produced in the requested format
     */
    public byte[] toRecordElement(final ExportService exportService,
            final DatasetVersionRepository repository, final String dataverseUrl)
            throws RecordRenderingException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            out.write(RECORD_START_ELEMENT);
            writeToStream(out, exportService, repository, dataverseUrl);
            out.write(RECORD_CLOSE_ELEMENT);
            return out.toByteArray();
        } catch (IOException | RuntimeException e) {
            throw new RecordRenderingException(CANNOT_DISSEMINATE_FORMAT,
                    "The metadata of this record cannot be produced in the requested format.", e);
        }
    }

    private void writeToStream(final OutputStream out, final ExportService exportService,
            final DatasetVersionRepository repository, final String dataverseUrl)
            throws IOException, RecordRenderingException {
        writeItemHeader(out);

        // header.getStatus() is only non-null when it's indicating "deleted".
        if (header.getStatus() == null) { // Deleted records should not show metadata
            if (!isExtendedDataverseMetadataMode(formatName)) {
                out.write(METADATA_START_ELEMENT);

                if (this.globalId != null && formatName != null) {
                    final DatasetVersion version = findLatestReleasedVersion(repository)
                            .orElseThrow(() -> new RecordRenderingException(ID_DOES_NOT_EXIST,
                                    "The dataset of this record no longer exists."));
                    try {
                        final Writer writer = new OutputStreamWriter(out, UTF_8);
                        exportService.export(writer, version, ExporterType.fromPrefix(formatName).get());
                        writer.flush();
                    } catch (final Exception e) {
                        throw new RuntimeException(e);
                    }
                }
                out.write(METADATA_END_ELEMENT);
            } else {
            	writeCustomMetadataExtensionRef(out, this.globalId, dataverseUrl);
            }
        }
        out.flush();
    }

    private Optional<DatasetVersion> findLatestReleasedVersion(final DatasetVersionRepository repository) {
        final GlobalId id = new GlobalId(this.globalId);
        return repository.findLatestReleasedByGlobalId(id.getProtocol(), id.getAuthority(), id.getIdentifier());
    }

    private void writeItemHeader(final OutputStream out) throws IOException {
    	
    	out.write(LT);
    	out.write(HEADER_FIELD);
        if (this.header.getStatus() != null) {
        	out.write(SPACE);
        	out.write(STATUS_ATTRIBUTE);
        	out.write(EQUALS);
        	out.write(DOUBLE_QUOTE);
        	out.write(this.header.getStatus().value().getBytes(UTF_8));
        	out.write(DOUBLE_QUOTE);
        }
    	out.write(GT);
    	{
	    	out.write(LT);
	    	out.write(IDENTIFIER_FIELD);
	    	out.write(GT);
	    	out.write(this.header.getIdentifier().getBytes(UTF_8));
	    	out.write(LT);
	    	out.write(SLASH);
	    	out.write(IDENTIFIER_FIELD);
	    	out.write(GT);
    	}
    	{
	    	out.write(LT);
	    	out.write(DATESTAMP_FIELD);
	    	out.write(GT);
	    	out.write(dateProvider.format(this.header.getDatestamp()).getBytes(UTF_8));
	    	out.write(LT);
	    	out.write(SLASH);
	    	out.write(DATESTAMP_FIELD);
	    	out.write(GT);
    	}
    	{
    		for (final String setSpec : this.header.getSetSpecs()) {
    	    	out.write(LT);
    	    	out.write(SETSPEC_FIELD);
    	    	out.write(GT);
    	    	out.write(setSpec.getBytes(UTF_8));
    	    	out.write(LT);
    	    	out.write(SLASH);
    	    	out.write(SETSPEC_FIELD);
    	    	out.write(GT);
    		}
    	}
    	out.write(LT);
    	out.write(SLASH);
    	out.write(HEADER_FIELD);
    	out.write(GT);
    }
    
    private void writeCustomMetadataExtensionRef(final OutputStream out, 
    		final String identifier, final String dataverseUrl) throws IOException {
    	
    	 out.write(LT);
    	 out.write(METADATA_FIELD);
    	 out.write(DIRECT_API_CALL);
    	 out.write(dataverseUrl.getBytes(UTF_8));
    	 out.write(DATAVERSE_EXTENDED_METADATA_API);
    	 out.write(EXPORTER);
    	 out.write(DATAVERSE_EXTENDED_METADATA_FORMAT_BYTES);
    	 out.write(PERSISTENT_ID);
    	 out.write(identifier.getBytes(UTF_8));
    	 out.write(DOUBLE_QUOTE);
    	 out.write(SLASH);
    	 out.write(GT);
    }

    private boolean isExtendedDataverseMetadataMode(String formatName) {
        return DATAVERSE_EXTENDED_METADATA_FORMAT.equals(formatName);
    }
}
