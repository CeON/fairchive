package edu.harvard.iq.dataverse.harvest.client;

/**
 * Progress of reading the records of a DataCite configuration, shared
 * between the thread reading them and whoever waits for the outcome: how
 * many records there are and how many were checked, and a way to stop the
 * reading early.
 * <p>
 * Safe to use from several threads, as long as only the thread reading the
 * records reports them checked.
 *
 * @author Arkadiusz Kowal
 */
public class DataciteReadProgress {

    private static final long UNKNOWN = -1;

    private volatile long checked;
    private volatile long total = UNKNOWN;
    private volatile boolean stopped;

    // -------------------- GETTERS --------------------

    /**
     * Number of records to check; meaningful only once
     * {@link #isTotalKnown()}.
     */
    public long getTotal() {
        return total;
    }

    // -------------------- LOGIC --------------------

    /**
     * Returns true once the number of records to check is known: at once
     * for a configuration listing DOIs only, otherwise with the first page
     * of the search, and only if the search is within the configured limit.
     */
    public boolean isTotalKnown() {
        return total != UNKNOWN;
    }

    /**
     * Number of records checked so far, at most the {@link #getTotal()
     * total}: DataCite may find more records than it counted at first, when
     * records are added during the reading.
     */
    public long getChecked() {
        return isTotalKnown() ? Math.min(checked, total) : checked;
    }

    /**
     * Sets the number of records to check.
     */
    public void totalFound(long total) {
        this.total = total;
    }

    /**
     * Adds the given number of records to those checked.
     */
    public void recordsChecked(long count) {
        checked += count;
    }

    /**
     * Asks the reading to stop: it sends no further request to DataCite and
     * ends with no result.
     */
    public void stop() {
        stopped = true;
    }

    /**
     * Returns true if the reading was asked to stop.
     */
    public boolean isStopped() {
        return stopped;
    }
}
