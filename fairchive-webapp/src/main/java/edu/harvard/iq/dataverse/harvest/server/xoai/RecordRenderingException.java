package edu.harvard.iq.dataverse.harvest.server.xoai;

import org.dspace.xoai.model.oaipmh.Error;

/**
 * Thrown when the {@code <record>} element of an OAI record cannot be
 * rendered. Carries the OAI-PMH error code that tells a harvester why:
 * {@code idDoesNotExist} when the dataset has no released version any more,
 * {@code cannotDisseminateFormat} when its metadata cannot be produced in
 * the requested format.
 *
 * @author Arkadiusz Kowal
 */
@SuppressWarnings("serial")
public class RecordRenderingException extends Exception {

    private final Error.Code code;

    // -------------------- CONSTRUCTORS --------------------

    public RecordRenderingException(final Error.Code code, final String message) {
        super(message);
        this.code = code;
    }

    public RecordRenderingException(final Error.Code code, final String message, final Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    // -------------------- GETTERS --------------------

    public Error.Code getCode() {
        return code;
    }
}
