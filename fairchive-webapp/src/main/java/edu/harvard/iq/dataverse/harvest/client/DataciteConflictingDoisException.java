package edu.harvard.iq.dataverse.harvest.client;

import java.util.List;

/**
 * Thrown when a {@link DataciteHarvesterConfig} lists the same DOIs both to
 * import and to exclude. A type of its own, so that the user interface can
 * show the problem in the user's language, with a long list of DOIs
 * shortened; the message, which the REST API returns, is in English and names
 * all of them.
 *
 * @author Arkadiusz Kowal
 */
public class DataciteConflictingDoisException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    static final int DOIS_SHOWN = 20;

    private final String doisShown;

    // -------------------- CONSTRUCTORS --------------------

    /**
     * @param dois the DOIs on both lists, at least one
     */
    public DataciteConflictingDoisException(List<String> dois) {
        super("These DOIs are both to import and to exclude: " + String.join(", ", dois)
                + ". Remove them from one of the lists.");
        this.doisShown = summarize(dois);
    }

    // -------------------- GETTERS --------------------

    /**
     * The conflicting DOIs as the user interface shows them, separated with
     * commas: the first {@value #DOIS_SHOWN} of them, then the number of the
     * others, as in {@code 10.5072/a, 10.5072/b, ... (+15)}.
     */
    public String getDoisShown() {
        return doisShown;
    }

    // -------------------- PRIVATE --------------------

    private static String summarize(List<String> dois) {
        if (dois.size() <= DOIS_SHOWN) {
            return String.join(", ", dois);
        }
        return String.join(", ", dois.subList(0, DOIS_SHOWN)) + ", ... (+" + (dois.size() - DOIS_SHOWN) + ")";
    }
}
