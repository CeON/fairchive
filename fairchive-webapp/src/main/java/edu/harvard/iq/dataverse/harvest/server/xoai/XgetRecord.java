/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package edu.harvard.iq.dataverse.harvest.server.xoai;

import org.dspace.xoai.model.oaipmh.GetRecord;
import edu.harvard.iq.dataverse.export.ExportService;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersionRepository;

import org.dspace.xoai.model.oaipmh.Record;

import java.io.IOException;

/**
 * @author Leonid Andreev
 * <p>
 * This is the Dataverse extension of XOAI GetRecord,
 * optimized to stream individual records to the output directly
 */

public class XgetRecord extends GetRecord {
    private Record recordCopy;

    public Record getRecord() {
        return recordCopy;
    }

    public XgetRecord(Xrecord record) {
        super(record);
        this.recordCopy = record;
    }

    /**
     * Renders the {@code <record>} element of the requested record.
     *
     * @return the record element
     * @throws RecordRenderingException if the record element cannot be
     *         rendered; its code is the OAI-PMH error to answer with
     * @see Xrecord#toRecordElement
     */
    public byte[] toRecordElement(final ExportService exportService,
            final DatasetVersionRepository repository, final String dataverseUrl)
            throws IOException, RecordRenderingException {
        if (this.getRecord() == null) {
            throw new IOException("XgetRecord: null Record");
        }
        return ((Xrecord) this.getRecord()).toRecordElement(exportService, repository, dataverseUrl);
    }
}
