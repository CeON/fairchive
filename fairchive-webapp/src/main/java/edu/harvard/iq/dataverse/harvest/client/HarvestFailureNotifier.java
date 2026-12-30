package edu.harvard.iq.dataverse.harvest.client;

import static edu.harvard.iq.dataverse.common.BundleUtil.getStringFromBundleWithLocale;
import static org.apache.commons.lang3.StringUtils.EMPTY;
import static org.apache.commons.lang3.StringUtils.isBlank;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Pattern;

import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import edu.harvard.iq.dataverse.DataverseDao;
import edu.harvard.iq.dataverse.authorization.AuthenticationServiceBean;
import edu.harvard.iq.dataverse.mail.EmailContent;
import edu.harvard.iq.dataverse.mail.MailService;
import edu.harvard.iq.dataverse.persistence.harvest.ClientHarvestRun;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestType;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;
import edu.harvard.iq.dataverse.persistence.user.AuthenticatedUser;
import edu.harvard.iq.dataverse.util.SystemConfig;

/**
 * E-mails all superusers about a failed run of a harvesting client, each in
 * their notifications language. The e-mails are sent in the background, and
 * any problem with them is only logged, so that neither the harvest nor the
 * start of the server depends on them.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class HarvestFailureNotifier {

    private static final Logger logger = LoggerFactory.getLogger(HarvestFailureNotifier.class);

    private static final String DATE_FORMAT = "yyyy-MM-dd HH:mm";

    /**
     * The space before a full class name, such as that of the next cause in
     * the message of an exception made from another one.
     */
    private static final Pattern BEFORE_NESTED_EXCEPTION = Pattern.compile("(?<=:) (?=([a-z]\\w*\\.)+[A-Z]\\w*)");

    private AuthenticationServiceBean authenticationService;
    private MailService mailService;
    private DataverseDao dataverseDao;
    private SystemConfig systemConfig;

    // -------------------- CONSTRUCTORS --------------------

    @Deprecated
    public HarvestFailureNotifier() {
        // JEE requirement
    }

    @Inject
    public HarvestFailureNotifier(AuthenticationServiceBean authenticationService, MailService mailService,
                                  DataverseDao dataverseDao, SystemConfig systemConfig) {
        this.authenticationService = authenticationService;
        this.mailService = mailService;
        this.dataverseDao = dataverseDao;
        this.systemConfig = systemConfig;
    }

    // -------------------- LOGIC --------------------

    /**
     * Notifies about a run that has just failed.
     *
     * @param client the client as the run used it; it may have been changed
     *        or deleted since
     * @param reason why the run failed, as recorded with its result
     */
    public void notifyFailed(HarvestingClient client, HarvestTrigger trigger, Date startTime, Date failureTime,
                             String reason) {
        notifySuperusers(client, trigger, startTime, failureTime, reason);
    }

    /**
     * Notifies about a run a restart of the server interrupted. What started
     * such a run is not known any more, so the e-mail does not say it.
     *
     * @param run the run, already recorded as failed
     */
    public void notifyInterrupted(ClientHarvestRun run) {
        notifySuperusers(run.getHarvestingClient(), null, run.getStartTime(), run.getFinishTime(),
                run.getErrorMessage());
    }

    // -------------------- PRIVATE --------------------

    private void notifySuperusers(HarvestingClient client, HarvestTrigger trigger, Date startTime, Date failureTime,
                                  String reason) {
        try {
            String rootName = dataverseDao.findRootDataverse().getName();
            for (AuthenticatedUser superuser : authenticationService.findSuperUsers()) {
                if (isBlank(superuser.getEmail())) {
                    logger.warn("Superuser {} has no e-mail address, not notified about the failed harvest of {}",
                            superuser.getUserIdentifier(), client.getName());
                    continue;
                }
                Locale locale = superuser.getNotificationsLanguage();
                String started = formatDate(startTime)
                        + (trigger == null ? EMPTY : " (" + trigger.getLabel(locale) + ")");
                send(superuser, client, new EmailContent(
                        getStringFromBundleWithLocale("harvest.failure.email.subject", locale,
                                rootName, client.getName()),
                        buildMessage(client, locale, started, formatDate(failureTime), reason),
                        mailService.getDefaultFooterMailMessage(locale)));
            }
        } catch (Exception e) {
            logger.error("Failed to notify superusers about the failed harvest of " + client.getName(), e);
        }
    }

    private void send(AuthenticatedUser superuser, HarvestingClient client, EmailContent content) {
        mailService.sendMailAsync(superuser.getEmail(), null, content).whenComplete((sent, exception) -> {
            if (exception != null || !sent) {
                logger.error("Failed to e-mail superuser " + superuser.getUserIdentifier()
                        + " about the failed harvest of " + client.getName(), exception);
            }
        });
    }

    private String buildMessage(HarvestingClient client, Locale locale, String started, String failed,
                                String reason) {
        Date lastSuccess = client.getLastSuccessfulHarvestTime();
        return getStringFromBundleWithLocale("notification.email.greeting", locale)
                + getStringFromBundleWithLocale("harvest.failure.email.body", locale,
                        client.getName(),
                        getStringFromBundleWithLocale("harvestclients.type." + client.getHarvestType(), locale),
                        describeSource(client, locale),
                        started,
                        failed,
                        BEFORE_NESTED_EXCEPTION.matcher(reason).replaceAll("\n"),
                        lastSuccess == null
                                ? getStringFromBundleWithLocale("harvest.failure.email.noSuccessYet", locale)
                                : formatDate(lastSuccess),
                        systemConfig.getDataverseSiteUrl() + "/harvestclients.xhtml");
    }

    private static String describeSource(HarvestingClient client, Locale locale) {
        if (client.getHarvestType() == HarvestType.DATACITE_DOI) {
            return getStringFromBundleWithLocale("harvest.failure.email.source.datacite", locale,
                    client.getDataverse().getAlias());
        }
        return isBlank(client.getHarvestingSet())
                ? client.getHarvestingUrl()
                : getStringFromBundleWithLocale("harvest.failure.email.source.oaiSet", locale,
                        client.getHarvestingUrl(), client.getHarvestingSet());
    }

    private static String formatDate(Date date) {
        return new SimpleDateFormat(DATE_FORMAT).format(date);
    }
}
