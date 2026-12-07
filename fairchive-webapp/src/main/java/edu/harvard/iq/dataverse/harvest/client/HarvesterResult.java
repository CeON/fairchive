package edu.harvard.iq.dataverse.harvest.client;

/**
 * Harvest result keeping track of preformed operations.
 * <p>
 * A DataCite harvest counts its datasets apart: the added ones as harvested,
 * the replaced ones as updated, and those it left alone as unchanged. An OAI
 * harvest counts the added and the replaced ones together, as harvested.
 */
public class HarvesterResult {
    private int numHarvested = 0;
    private int numFailed = 0;
    private int numDeleted = 0;
    private int numUpdated = 0;
    private int numUnchanged = 0;

    // -------------------- GETTERS --------------------

    public int getNumDeleted() {
        return numDeleted;
    }

    public int getNumFailed() {
        return numFailed;
    }

    public int getNumHarvested() {
        return numHarvested;
    }

    public int getNumUpdated() {
        return numUpdated;
    }

    public int getNumUnchanged() {
        return numUnchanged;
    }

    // -------------------- LOGIC --------------------

    public void incrementHarvested() {
        numHarvested++;
    }

    public void incrementFailed() {
        numFailed++;
    }

    public void incrementDeleted() {
        numDeleted++;
    }

    public void incrementUpdated() {
        numUpdated++;
    }

    public void incrementUnchanged() {
        numUnchanged++;
    }
}
