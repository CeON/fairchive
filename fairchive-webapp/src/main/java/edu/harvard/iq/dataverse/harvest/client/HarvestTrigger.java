package edu.harvard.iq.dataverse.harvest.client;

import static edu.harvard.iq.dataverse.common.BundleUtil.getStringFromBundleWithLocale;

import java.util.Locale;

/**
 * What started a harvest: the client's schedule, or a user.
 */
public final class HarvestTrigger {

    private final String userName;

    // -------------------- CONSTRUCTORS --------------------

    private HarvestTrigger(String userName) {
        this.userName = userName;
    }

    /**
     * A harvest started by the client's schedule.
     */
    public static HarvestTrigger scheduled() {
        return new HarvestTrigger(null);
    }

    /**
     * A harvest started on demand, on the page or through the API.
     *
     * @param userName full name of the user who started it
     */
    public static HarvestTrigger manual(String userName) {
        return new HarvestTrigger(userName);
    }

    // -------------------- LOGIC --------------------

    /**
     * Describes the trigger in the given language.
     */
    public String getLabel(Locale locale) {
        return userName == null
                ? getStringFromBundleWithLocale("harvest.failure.email.trigger.scheduled", locale)
                : getStringFromBundleWithLocale("harvest.failure.email.trigger.manual", locale, userName);
    }
}
