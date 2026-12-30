package edu.harvard.iq.dataverse.harvest.client;

import static java.util.Arrays.asList;
import static java.util.Locale.ENGLISH;
import static java.util.concurrent.CompletableFuture.completedFuture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import edu.harvard.iq.dataverse.DataverseDao;
import edu.harvard.iq.dataverse.authorization.AuthenticationServiceBean;
import edu.harvard.iq.dataverse.mail.EmailContent;
import edu.harvard.iq.dataverse.mail.MailService;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;
import edu.harvard.iq.dataverse.persistence.harvest.ClientHarvestRun;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestType;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;
import edu.harvard.iq.dataverse.persistence.user.AuthenticatedUser;
import edu.harvard.iq.dataverse.util.SystemConfig;

@ExtendWith(MockitoExtension.class)
public class HarvestFailureNotifierTest {

    private static final Locale POLISH = new Locale("pl");
    private static final Date START = new GregorianCalendar(2026, 11, 30, 2, 0).getTime();
    private static final Date FAILURE = new GregorianCalendar(2026, 11, 30, 2, 5).getTime();

    @InjectMocks
    private HarvestFailureNotifier notifier;

    @Mock
    private AuthenticationServiceBean authenticationService;
    @Mock
    private MailService mailService;
    @Mock
    private DataverseDao dataverseDao;
    @Mock
    private SystemConfig systemConfig;

    // -------------------- TESTS --------------------

    @Test
    public void notifyFailed__oaiClientInEnglish() {
        // given
        mockRootDataverse();
        mockSiteUrl();
        mockSuperusers(givenSuperuser("admin@example.com", ENGLISH));
        mockFooter(ENGLISH);
        mockSending("admin@example.com", completedFuture(true));

        // when
        notifier.notifyFailed(givenOaiClient(), HarvestTrigger.manual("Jan Kowalski"), START, FAILURE,
                "source {0} isn't available");

        // then
        EmailContent email = sentTo("admin@example.com");
        assertThat(email.getSubject()).isEqualTo("Root: Harvesting of \"oai_client\" FAILED");
        assertThat(email.getMessageText()).isEqualTo("Hello, \n\n"
                + "The harvest of the harvesting client \"oai_client\" (OAI-PMH) failed.\n\n"
                + "Source: https://example.org/oai, set: datasets\n"
                + "Started: 2026-12-30 02:00 (started manually by Jan Kowalski)\n"
                + "Failed: 2026-12-30 02:05\n\n"
                + "Reason:\nsource {0} isn't available\n\n"
                + "Last successful harvest of this client: none so far\n\n"
                + "No harvested datasets were removed because of this failure.\n\n"
                + "You can check the client and run the harvest again on the Manage Harvesting Clients page:\n"
                + "https://fairchive.example.com/harvestclients.xhtml");
        assertThat(email.getFooter()).isEqualTo("footer");
    }

    @Test
    public void notifyFailed__dataciteClientInPolish() {
        // given
        mockRootDataverse();
        mockSiteUrl();
        mockSuperusers(givenSuperuser("admin@example.com", POLISH));
        mockFooter(POLISH);
        mockSending("admin@example.com", completedFuture(true));
        HarvestingClient client = givenDataciteClient();
        client.addRun(givenSuccessfulRun(new GregorianCalendar(2026, 11, 29, 2, 0).getTime()));

        // when
        notifier.notifyFailed(client, HarvestTrigger.scheduled(), START, FAILURE, "timeout");

        // then
        EmailContent email = sentTo("admin@example.com");
        assertThat(email.getSubject()).isEqualTo("Root: Harwestowanie klienta \"uw_client\" NIE POWIODŁO SIĘ");
        assertThat(email.getMessageText())
                .contains("Źródło: DataCite, kolekcja: uw\n")
                .contains("Rozpoczęto: 2026-12-30 02:00 (według harmonogramu)\n")
                .contains("Ostatnie udane harwestowanie tego klienta: 2026-12-29 02:00\n");
    }

    @Test
    public void notifyFailed__oaiClientWithoutSet() {
        // given
        mockRootDataverse();
        mockSuperusers(givenSuperuser("admin@example.com", ENGLISH));
        mockSending("admin@example.com", completedFuture(true));
        HarvestingClient client = givenOaiClient();
        client.setHarvestingSet(null);

        // when
        notifier.notifyFailed(client, HarvestTrigger.scheduled(), START, FAILURE, "timeout");

        // then
        assertThat(sentTo("admin@example.com").getMessageText()).contains("Source: https://example.org/oai\n");
    }

    @Test
    public void notifyFailed__nestedExceptionsInSeparateLines() {
        // given
        mockRootDataverse();
        mockSuperusers(givenSuperuser("admin@example.com", ENGLISH));
        mockSending("admin@example.com", completedFuture(true));

        // when
        notifier.notifyFailed(givenOaiClient(), HarvestTrigger.scheduled(), START, FAILURE,
                "Reading https://example.org/oai failed: org.dspace.xoai.InvalidOAIResponse: "
                        + "java.net.ConnectException: Connection refused");

        // then
        assertThat(sentTo("admin@example.com").getMessageText()).contains("Reason:\n"
                + "Reading https://example.org/oai failed:\n"
                + "org.dspace.xoai.InvalidOAIResponse:\n"
                + "java.net.ConnectException: Connection refused\n\n");
    }

    @Test
    public void notifyFailed__superuserWithoutEmailSkipped() {
        // given
        mockRootDataverse();
        mockSuperusers(givenSuperuser("", ENGLISH), givenSuperuser("second@example.com", ENGLISH));
        mockSending("second@example.com", completedFuture(true));

        // when
        notifier.notifyFailed(givenOaiClient(), HarvestTrigger.scheduled(), START, FAILURE, "timeout");

        // then
        sentTo("second@example.com");
        verify(mailService).getDefaultFooterMailMessage(ENGLISH);
        verifyNoMoreInteractions(mailService);
    }

    @Test
    public void notifyFailed__sendingFailureNotThrown() {
        // given
        mockRootDataverse();
        mockSuperusers(givenSuperuser("first@example.com", ENGLISH), givenSuperuser("second@example.com", ENGLISH));
        CompletableFuture<Boolean> failed = new CompletableFuture<>();
        failed.completeExceptionally(new IllegalArgumentException("invalid system e-mail"));
        mockSending("first@example.com", failed);
        mockSending("second@example.com", completedFuture(false));

        // when & then
        assertThatCode(() -> notifier.notifyFailed(givenOaiClient(), HarvestTrigger.scheduled(), START, FAILURE,
                "timeout")).doesNotThrowAnyException();
        sentTo("second@example.com");
    }

    @Test
    public void notifyFailed__preparationFailureNotThrown() {
        // given
        when(dataverseDao.findRootDataverse()).thenThrow(new IllegalStateException("no database"));

        // when & then
        assertThatCode(() -> notifier.notifyFailed(givenOaiClient(), HarvestTrigger.scheduled(), START, FAILURE,
                "timeout")).doesNotThrowAnyException();
    }

    @Test
    public void notifyInterrupted__triggerNotGiven() {
        // given
        mockRootDataverse();
        mockSuperusers(givenSuperuser("admin@example.com", ENGLISH));
        mockSending("admin@example.com", completedFuture(true));
        ClientHarvestRun run = new ClientHarvestRun();
        run.setHarvestingClient(givenOaiClient());
        run.setStartTime(START);
        run.setFinishTime(FAILURE);
        run.setErrorMessage(HarvestingClientDao.INTERRUPTED_RUN_MESSAGE);

        // when
        notifier.notifyInterrupted(run);

        // then
        assertThat(sentTo("admin@example.com").getMessageText())
                .contains("Started: 2026-12-30 02:00\nFailed: 2026-12-30 02:05\n")
                .contains("Reason:\nInterrupted by a restart of the server\n");
    }

    // -------------------- PRIVATE --------------------

    private void mockRootDataverse() {
        Dataverse root = new Dataverse();
        root.setName("Root");
        when(dataverseDao.findRootDataverse()).thenReturn(root);
    }

    private void mockSiteUrl() {
        when(systemConfig.getDataverseSiteUrl()).thenReturn("https://fairchive.example.com");
    }

    private void mockSuperusers(AuthenticatedUser... superusers) {
        when(authenticationService.findSuperUsers()).thenReturn(asList(superusers));
    }

    private void mockFooter(Locale locale) {
        when(mailService.getDefaultFooterMailMessage(locale)).thenReturn("footer");
    }

    private void mockSending(String address, CompletableFuture<Boolean> result) {
        when(mailService.sendMailAsync(eq(address), isNull(), any(EmailContent.class))).thenReturn(result);
    }

    private EmailContent sentTo(String address) {
        ArgumentCaptor<EmailContent> content = ArgumentCaptor.forClass(EmailContent.class);
        verify(mailService).sendMailAsync(eq(address), isNull(), content.capture());
        return content.getValue();
    }

    private AuthenticatedUser givenSuperuser(String email, Locale language) {
        AuthenticatedUser superuser = new AuthenticatedUser();
        superuser.setEmail(email);
        superuser.setNotificationsLanguage(language);
        return superuser;
    }

    private HarvestingClient givenOaiClient() {
        HarvestingClient client = new HarvestingClient();
        client.setName("oai_client");
        client.setHarvestType(HarvestType.OAI);
        client.setHarvestingUrl("https://example.org/oai");
        client.setHarvestingSet("datasets");
        return client;
    }

    private HarvestingClient givenDataciteClient() {
        Dataverse collection = new Dataverse();
        collection.setAlias("uw");
        HarvestingClient client = new HarvestingClient();
        client.setName("uw_client");
        client.setHarvestType(HarvestType.DATACITE_DOI);
        client.setDataverse(collection);
        return client;
    }

    private ClientHarvestRun givenSuccessfulRun(Date startTime) {
        ClientHarvestRun run = new ClientHarvestRun();
        run.setStartTime(startTime);
        run.setSuccess();
        return run;
    }
}
