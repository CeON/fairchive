package edu.harvard.iq.dataverse.harvest.client;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * What a DataCite harvest would do, found by a dry run that changes nothing:
 * how many records it would add, replace and leave unchanged, and the DOIs
 * of the datasets it would remove.
 *
 * @author Arkadiusz Kowal
 */
public class DataciteDryRunResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private int added;
    private int updated;
    private int unchanged;
    private final List<String> removedDois = new ArrayList<>();

    // -------------------- GETTERS --------------------

    public int getAdded() {
        return added;
    }

    public int getUpdated() {
        return updated;
    }

    public int getUnchanged() {
        return unchanged;
    }

    public int getRemoved() {
        return removedDois.size();
    }

    /**
     * DOIs of the datasets the harvest would remove, as they were harvested.
     */
    public List<String> getRemovedDois() {
        return removedDois;
    }

    // -------------------- LOGIC --------------------

    public void incrementAdded() {
        added++;
    }

    public void incrementUpdated() {
        updated++;
    }

    public void incrementUnchanged() {
        unchanged++;
    }

    public void addRemovedDoi(String doi) {
        removedDois.add(doi);
    }
}
