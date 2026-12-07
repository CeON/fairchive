package edu.harvard.iq.dataverse.persistence.dataset;

import java.util.Date;

/**
 * A harvested dataset reduced to what a re-harvest compares with the source:
 * which dataset it is, under which identifier it was harvested, and when the
 * source last changed it ({@link Dataset#getHarvestSourceUpdateTime()}).
 *
 * @author Arkadiusz Kowal
 */
public class HarvestedDatasetState {

    private final Long datasetId;
    private final String harvestIdentifier;
    private final Date sourceUpdateTime;

    // -------------------- CONSTRUCTORS --------------------

    public HarvestedDatasetState(Long datasetId, String harvestIdentifier, Date sourceUpdateTime) {
        this.datasetId = datasetId;
        this.harvestIdentifier = harvestIdentifier;
        this.sourceUpdateTime = sourceUpdateTime;
    }

    // -------------------- GETTERS --------------------

    public Long getDatasetId() {
        return datasetId;
    }

    public String getHarvestIdentifier() {
        return harvestIdentifier;
    }

    /**
     * Null when the dataset was harvested before the source's update time
     * was recorded.
     */
    public Date getSourceUpdateTime() {
        return sourceUpdateTime;
    }
}
