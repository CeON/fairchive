package edu.harvard.iq.dataverse.harvest.client;

import static edu.harvard.iq.dataverse.common.BundleUtil.getStringFromBundle;
import static edu.harvard.iq.dataverse.common.BundleUtil.getStringFromNonDefaultBundle;
import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.DoiDataCiteRestApiUrl;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.stream.Collectors.toList;
import static java.util.logging.Level.WARNING;
import static org.apache.commons.lang3.StringUtils.isEmpty;
import static org.apache.commons.lang3.StringUtils.trimToEmpty;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

import javax.annotation.PreDestroy;
import javax.ejb.EJB;
import javax.faces.application.FacesMessage;
import javax.faces.component.UIComponent;
import javax.faces.component.UIInput;
import javax.faces.context.FacesContext;
import javax.faces.event.ActionEvent;
import javax.faces.model.SelectItem;
import javax.inject.Inject;
import javax.inject.Named;
import javax.servlet.http.HttpServletRequest;

import org.dspace.xoai.model.oaipmh.MetadataFormat;
import org.omnifaces.cdi.ViewScoped;

import edu.harvard.iq.dataverse.DataverseSession;
import edu.harvard.iq.dataverse.NavigationWrapper;
import edu.harvard.iq.dataverse.api.imports.HarvestImporterType;
import edu.harvard.iq.dataverse.api.imports.ImportException;
import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.engine.command.exception.CommandException;
import edu.harvard.iq.dataverse.harvest.client.oai.OaiHandler;
import edu.harvard.iq.dataverse.harvest.client.oai.OaiHandlerException;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;
import edu.harvard.iq.dataverse.persistence.dataverse.DataverseRepository;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestStyle;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestType;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;
import edu.harvard.iq.dataverse.settings.SettingsServiceBean;
import edu.harvard.iq.dataverse.timer.DataverseTimerServiceBean;
import edu.harvard.iq.dataverse.util.JsfHelper;
import edu.harvard.iq.dataverse.util.SystemConfig;
import io.vavr.control.Try;

/**
 * @author Leonid Andreev
 */
@SuppressWarnings("serial")
@ViewScoped
@Named
public class HarvestingClientsPage implements java.io.Serializable {

    private static final Logger logger = Logger.getLogger(HarvestingClientsPage.class.getCanonicalName());

    @Inject
    DataverseSession session;
    @EJB
    DataverseRepository dataverseRepo;
    @EJB
    HarvestingClientDao harvestingClientService;
    @EJB
    HarvesterServiceBean harvesterService;
    @EJB
    DataverseTimerServiceBean dataverseTimerService;
    @EJB
    DataciteDOIHarvester dataciteDOIHarvester;
    @Inject
    NavigationWrapper navigationWrapper;
    @Inject
    private HarvestingClientsService harvestingClientsService;
    @Inject
    private SystemConfig systemConfig;
    @Inject
    SettingsServiceBean settingsService;

    private List<HarvestingClient> configuredHarvestingClients;
    private Dataverse dataverse;
    private Long dataverseId = null;
    private HarvestingClient selectedClient;


    public enum PageMode {

        VIEW, CREATE, EDIT, DELETE
    }

    private PageMode pageMode = PageMode.VIEW;

    public enum CreateStep {
        ONE, TWO, THREE, FOUR
    }

    private CreateStep createStep = CreateStep.ONE;

    private Dataverse selectedDestinationDataverse;

    public void setSelectedDestinationDataverse(Dataverse dv) {
        this.selectedDestinationDataverse = dv;
    }

    public Dataverse getSelectedDestinationDataverse() {
        return this.selectedDestinationDataverse;
    }

    public List<Dataverse> completeSelectedDataverse(final String query) {
        return this.dataverseRepo.findByAliasOrNameOrAffiliation(query, query, query);
    }

    public String init() {
        if (!session.getUser().isSuperuser() || systemConfig.isReadonlyMode()) {
            return navigationWrapper.notAuthorized();
        }

        if (dataverseId != null) {
            setDataverse(this.dataverseRepo.getById(getDataverseId()));
            if (getDataverse() == null) {
                return navigationWrapper.notFound();
            }
        } else {
            setDataverse(this.dataverseRepo.findRoot());
        }

        configuredHarvestingClients = harvestingClientService.getAllHarvestingClients();

        pageMode = PageMode.VIEW;
        FacesContext.getCurrentInstance()
                .addMessage(null, new FacesMessage(FacesMessage.SEVERITY_INFO, getStringFromBundle("harvestclients.title"),
                        getStringFromBundle("harvestclients.toptip")));

        if (hasInProgressTasks()) {
            FacesContext.getCurrentInstance()
                    .addMessage(null, new FacesMessage(FacesMessage.SEVERITY_INFO, getStringFromBundle("harvestclients.title"),
                            getStringFromBundle("harvestclients.task.running")));
        }

        return null;
    }

    public List<HarvestingClient> getConfiguredHarvestingClients() {
        return configuredHarvestingClients;
    }

    public void setConfiguredHarvestingClients(List<HarvestingClient> configuredClients) {
        configuredHarvestingClients = configuredClients;
    }

    public Dataverse getDataverse() {
        return dataverse;
    }

    public void setDataverse(Dataverse dataverse) {
        this.dataverse = dataverse;
    }

    public Long getDataverseId() {
        return dataverseId;
    }

    public void setDataverseId(Long dataverseId) {
        this.dataverseId = dataverseId;
    }

    public void setSelectedClient(HarvestingClient harvestingClient) {
        selectedClient = harvestingClient;
    }

    public void setClientForDelete(HarvestingClient harvestingClient) {
        selectedClient = harvestingClient;
        this.pageMode = PageMode.DELETE;
    }

    public HarvestingClient getSelectedClient() {
        return selectedClient;
    }

    public PageMode getPageMode() {
        return this.pageMode;
    }

    public void setPageMode(PageMode pageMode) {
        this.pageMode = pageMode;
    }

    public boolean isCreateMode() {
        return PageMode.CREATE == this.pageMode;
    }

    public boolean isEditMode() {
        return PageMode.EDIT == this.pageMode;
    }

    public boolean isViewMode() {
        return PageMode.VIEW == this.pageMode;
    }

    public boolean isDeleteMode() {
        return PageMode.DELETE == this.pageMode;
    }

    public boolean isCreateStepOne() {
        return CreateStep.ONE == this.createStep;
    }

    public boolean isCreateStepTwo() {
        return CreateStep.TWO == this.createStep;
    }

    public boolean isCreateStepThree() {
        return CreateStep.THREE == this.createStep;
    }

    public boolean isCreateStepFour() {
        return CreateStep.FOUR == this.createStep;
    }


    /**
     * Starts a harvest of the client in the background, unless the client is
     * being harvested already &ndash; the list of clients the page shows may
     * be older than that harvest.
     */
    public void runHarvest(HarvestingClient harvestingClient) {
        if (isHarvestingNow(harvestingClient)) {
            JsfHelper.addErrorMessage(getStringFromBundle("harvestclients.actions.runharvest.inprogress",
                    harvestingClient.getName()));
            configuredHarvestingClients = harvestingClientService.getAllHarvestingClients();
            return;
        }
        try {
            DataverseRequest dataverseRequest = new DataverseRequest(session.getUser(), (HttpServletRequest) null);
            harvesterService.doAsyncHarvest(dataverseRequest, harvestingClient);
        } catch (Exception ex) {
            String failMessage = getStringFromBundle("harvest.start.error");
            JsfHelper.addErrorMessage(failMessage);
            return;
        }

        String successMessage = getStringFromBundle("harvestclients.actions.runharvest.success");
        successMessage = successMessage.replace("{0}", harvestingClient.getName());
        JsfHelper.addFlashSuccessMessage(successMessage);

        // refresh the harvesting clients list - we want this one to be showing
        // "inprogress"; and we want to be able to disable all the actions buttons
        // for it:
        // (looks like we need to sleep for a few milliseconds here, to make sure 
        // it has already been updated with the "inprogress" setting)
        try {
            Thread.sleep(500L);
        } catch (Exception e) {
        }


        configuredHarvestingClients = harvestingClientService.getAllHarvestingClients();


    }

    public void editClient(HarvestingClient harvestingClient) {
        setSelectedClient(harvestingClient);

        this.newNickname = harvestingClient.getName();
        this.newHarvestingUrl = harvestingClient.getHarvestingUrl();
        this.initialSettingsValidated = false;

        // TODO: do we want to try and contact the server, again, to make 
        // sure the metadataformat and/or set are still supported? 
        // and if not, what do we do? 
        // alternatively, should we make these 2 fields not editable at all?

        this.newOaiSet = !isEmpty(harvestingClient.getHarvestingSet()) 
                            ? harvestingClient.getHarvestingSet() 
                            : "none";
        this.skipOaiSets = false;
        this.newMetadataFormat = harvestingClient.getMetadataPrefix();
        this.newHarvestingStyle = harvestingClient.getHarvestStyle();

        this.newHarvestType = harvestingClient.getHarvestType();
        resetDryRun();
        this.dataciteConfigForm = isHarvestTypeDatacite()
                ? new DataciteHarvesterConfigForm(
                        DataciteHarvesterConfig.fromJson(harvestingClient.getHarvesterConfig()))
                : new DataciteHarvesterConfigForm();

        if (harvestingClient.isScheduled()) {
            if (HarvestingClient.SCHEDULE_PERIOD_DAILY.equals(harvestingClient.getSchedulePeriod())) {
                this.harvestingScheduleRadio = harvestingScheduleRadioDaily;
                setHourOfDayAMPMfromInteger(harvestingClient.getScheduleHourOfDay());

            } else if (HarvestingClient.SCHEDULE_PERIOD_WEEKLY.equals(harvestingClient.getSchedulePeriod())) {
                this.harvestingScheduleRadio = harvestingScheduleRadioWeekly;
                setHourOfDayAMPMfromInteger(harvestingClient.getScheduleHourOfDay());
                setWeekdayFromInteger(harvestingClient.getScheduleDayOfWeek());

            } else {
                // ok, the client is marked as "scheduled" - but the actual
                // schedule type is not specified. 
                // so we'll show it as unscheduled on the edit form:
                this.harvestingScheduleRadio = harvestingScheduleRadioNone;
                this.newHarvestingScheduleDayOfWeek = "Sunday";
                this.newHarvestingScheduleTimeOfDay = "12";
                this.harvestingScheduleRadioAMPM = harvestingScheduleRadioAM;
            }
        } else {
            this.harvestingScheduleRadio = harvestingScheduleRadioNone;
            // unscheduled; but we populate this values to act as the defaults 
            // if they decide to schedule it and toggle the form to show the 
            // time and/or day pulldowns:
            this.newHarvestingScheduleDayOfWeek = "Sunday";
            this.newHarvestingScheduleTimeOfDay = "12";
            this.harvestingScheduleRadioAMPM = harvestingScheduleRadioAM;
        }

        this.createStep = CreateStep.ONE;
        this.pageMode = PageMode.EDIT;

    }


    /**
     * Deletes the client chosen with {@link #setClientForDelete}, once the
     * user has confirmed it. Does nothing when no deletion was asked for:
     * a client may be selected also because it is, or was, being edited.
     */
    public void deleteClient() {
        if (!isDeleteMode()) {
            logger.warning("Delete called, but the page is not in the delete mode: " + pageMode);
            return;
        }

        if (selectedClient != null) {

            logger.info("proceeding to delete harvesting client " + selectedClient.getName());
            try {
                harvestingClientService.setDeleteInProgress(selectedClient.getId());
                harvestingClientsService.deleteClient(selectedClient);
                JsfHelper.addInfoMessage(getStringFromBundle("harvestclients.tab.header.action.delete.infomessage"));
            } catch (Exception ex) {
                JsfHelper.addErrorMessage(getStringFromBundle("harvest.delete.error") + ex.getMessage());
            }
        } else {
            logger.warning("Delete called, with a null selected harvesting client");
        }

        selectedClient = null;
        configuredHarvestingClients = harvestingClientService.getAllHarvestingClients();
        this.pageMode = PageMode.VIEW;

    }

    public void createClient(ActionEvent ae) {

        HarvestingClient newHarvestingClient = new HarvestingClient(); // will be set as type OAI by default

        newHarvestingClient.setName(newNickname);

        if (getSelectedDestinationDataverse() == null) {
            JsfHelper.addErrorMessage(getStringFromBundle("harvest.create.error"), "");
        }

        newHarvestingClient.setDataverse(getSelectedDestinationDataverse());
        if (getSelectedDestinationDataverse().getHarvestingClientConfigs() == null) {
            getSelectedDestinationDataverse().setHarvestingClientConfigs(new ArrayList<>());
        }
        getSelectedDestinationDataverse().getHarvestingClientConfigs().add(newHarvestingClient);

        if (isHarvestTypeDatacite()) {
            newHarvestingClient.setHarvestType(HarvestType.DATACITE_DOI);
            newHarvestingClient.setArchiveUrl(DOI_ARCHIVE_URL);
            newHarvestingClient.setHarvestStyle(HarvestStyle.DOI);
            newHarvestingClient.setHarvesterConfig(dataciteConfigForm.toConfig().toJson());
        } else {
            newHarvestingClient.setHarvestingUrl(newHarvestingUrl);
            if (!isEmpty(newOaiSet)) {
                newHarvestingClient.setHarvestingSet(newOaiSet);
            }
            newHarvestingClient.setMetadataPrefix(newMetadataFormat);
            newHarvestingClient.setHarvestStyle(newHarvestingStyle);
            // make default archive url (used to generate links pointing back to the
            // archival sources, when harvested datasets are displayed in search results),
            // from the harvesting url:
            newHarvestingClient.setArchiveUrl(makeDefaultArchiveUrl());
        }

        applySchedule(newHarvestingClient);

        Try.of(() -> harvestingClientsService.createHarvestingClient(newHarvestingClient))
                .onSuccess(harvestingClient -> {
                    configuredHarvestingClients = harvestingClientService.getAllHarvestingClients();
                    JsfHelper.addSuccessMessage(getStringFromBundle("harvestclients.newClientDialog.success", harvestingClient.getName()));
                })
                .onFailure(this::handleCreateHarvestingClientFailure);

        // the dialog closes, so the result of a dry run can no longer be shown:
        cancelDryRun();
        setPageMode(PageMode.VIEW);
    }

    // this saves an existing client that the user has edited: 

    public void saveClient(ActionEvent ae) {

        HarvestingClient harvestingClient = getSelectedClient();

        if (harvestingClient == null) {
            // TODO: 
            // tell the user somehow that the client cannot be saved, and advise
            // them to save the settings they have entered. 
            // as of now - we will show an error message, but only after the 
            // edit form has been closed.        
        }

        // nickname is not editable for existing clients:
        //harvestingClient.setName(newNickname);
        if (isHarvestTypeDatacite()) {
            harvestingClient.setHarvesterConfig(dataciteConfigForm.toConfig().toJson());
        } else {
            harvestingClient.setHarvestingUrl(newHarvestingUrl);
            harvestingClient.setHarvestingSet(newOaiSet);
            harvestingClient.setMetadataPrefix(newMetadataFormat);
            harvestingClient.setHarvestStyle(newHarvestingStyle);
        }

        applySchedule(harvestingClient);

        Try.of(() -> harvestingClientsService.updateHarvestingClient(harvestingClient))
                .onSuccess(updatedClient -> {
                    configuredHarvestingClients = harvestingClientService.getAllHarvestingClients();
                    if (!updatedClient.isScheduled()) {
                        dataverseTimerService.removeHarvestTimer(updatedClient);
                    }
                    JsfHelper.addFlashSuccessMessage(getStringFromBundle("harvest.update.success", updatedClient.getName()));
                })
                .onFailure(this::handleUpdateHarvestingClientFailure);

        // the dialog closes, so the result of a dry run can no longer be shown:
        cancelDryRun();
        setPageMode(PageMode.VIEW);
    }

    public void validateMetadataFormat(FacesContext context, UIComponent toValidate, Object rawValue) {
        String value = (String) rawValue;
        UIInput input = (UIInput) toValidate;
        input.setValid(true); // Optimistic approach

        // metadataFormats are selected from a pulldown that's populated with 
        // the values returned by the remote OAI server. 
        // the only validation we want is to make sure the select one from the 
        // menu. 
        if (context.getExternalContext().getRequestParameterMap().get("DO_VALIDATION") != null
                && isEmpty(value)) {

            input.setValid(false);
            context.addMessage(toValidate.getClientId(),
                               new FacesMessage(FacesMessage.SEVERITY_ERROR, "", 
                                       getStringFromBundle("harvestclients.newClientDialog.oaiMetadataFormat.required")));

        }
    }

    public boolean validateNickname() {

        if (!isEmpty(getNewNickname())) {

            if (getNewNickname().length() > 30 || (!Pattern.matches("^[a-zA-Z0-9\\_\\-]+$", getNewNickname()))) {
                //input.setValid(false);
                FacesContext.getCurrentInstance().addMessage(getNewClientNicknameInputField().getClientId(),
                                                             new FacesMessage(FacesMessage.SEVERITY_ERROR, "", 
                                                                     getStringFromBundle("harvestclients.newClientDialog.nickname.invalid")));
                return false;

                // If it passes the regex test, check 
            } else if (harvestingClientService.findByNickname(getNewNickname()) != null) {
                //input.setValid(false);
                FacesContext.getCurrentInstance().addMessage(getNewClientNicknameInputField().getClientId(),
                                                             new FacesMessage(FacesMessage.SEVERITY_ERROR, "", 
                                                                     getStringFromBundle("harvestclients.newClientDialog.nickname.alreadyused")));
                return false;
            }
            return true;
        }

        // Nickname field is empty:
        FacesContext.getCurrentInstance().addMessage(getNewClientNicknameInputField().getClientId(),
                                                     new FacesMessage(FacesMessage.SEVERITY_ERROR, "", 
                                                             getStringFromBundle("harvestclients.newClientDialog.nickname.required")));
        return false;
    }

    public boolean validateSelectedDataverse() {
        if (selectedDestinationDataverse == null) {
            FacesContext.getCurrentInstance().addMessage(getSelectedDataverseMenu().getClientId(),
                                                         new FacesMessage(FacesMessage.SEVERITY_ERROR, "", 
                                                                 getStringFromBundle("harvestclients.newClientDialog.dataverse.required")));
            return false;
        }
        return true;
    }

    public boolean validateServerUrlOAI() throws Exception {
        if (!isEmpty(getNewHarvestingUrl())) {

            OaiHandler oaiHandler = createOaiHandler(getNewHarvestingUrl());
            boolean success = true;
            String message = null;

            // First, we'll try to obtain the list of supported metadata formats:
            try {
                List<MetadataFormat> formats = oaiHandler.listMetadataFormats();
                if (!formats.isEmpty()) {
                    List<MetadataFormat> supportedFormats = HarvestImporterType.filterSupported(formats);
                    if (!supportedFormats.isEmpty()) {
                        createOaiMetadataFormatSelectItems(supportedFormats);
                    } else {
                        success = false;
                        message = "No supported formats received from ListMetadataFormats";
                    }
                } else {
                    success = false;
                    message = "received empty list from ListMetadataFormats";
                }

                // TODO: differentiate between different exceptions/failure scenarios } catch (OaiHandlerException ohee) {
            } catch (Exception ex) {
            	logger.log(WARNING, "Error while validating server.", ex);
                success = false;
                message = "Failed to execute listmetadataformats; " + ex.getMessage();

            }

            if (success) {
                logger.info("metadataformats: success");
                logger.info(getOaiMetadataFormatSelectItems().size() + " metadata formats total.");
            } else {
                logger.info("metadataformats: failed;" + message);
            }
            // And if that worked, the list of sets provided:

            if (success) {
                if (skipOaiSets) {
                    // an edited client keeps the set it already has as the only one to select,
                    // otherwise saving it would silently clear that set:
                    String storedSet = isEditMode() ? getSelectedClient().getHarvestingSet() : null;
                    createOaiSetsSelectItems(singletonList(storedSet));
                } else {
                    try {
                        createOaiSetsSelectItems(oaiHandler.listSets());
                    } catch (Exception ex) {
                        //success = false;
                        // ok - we'll try and live without sets for now...
                        // (since listMetadataFormats has succeeded earlier, may
                        // be safe to assume that this OAI server is at least
                        // somewhat functioning...)
                        // (XOAI ListSets buggy as well?)
                        logger.log(WARNING, "Failed to execute ListSets." , ex);
                    }
                }
                return true;
            }

            FacesContext.getCurrentInstance().addMessage(getNewClientUrlInputField().getClientId(),
                                                         new FacesMessage(FacesMessage.SEVERITY_ERROR, "", 
                                                                 getNewHarvestingUrl() 
                                                                 + ": "
                                                                 + getStringFromBundle("harvestclients.newClientDialog.url.invalid")));
            return false;

        }
        FacesContext.getCurrentInstance().addMessage(getNewClientUrlInputField().getClientId(),
                                                     new FacesMessage(FacesMessage.SEVERITY_ERROR, "", 
                                                             getNewHarvestingUrl() 
                                                             + ": " 
                                                             + getStringFromBundle("harvestclients.newClientDialog.url.required")));
        return false;
    }

    /**
     * Creates the handler used to query the OAI server; overridden in tests.
     */
    OaiHandler createOaiHandler(String harvestingUrl) throws OaiHandlerException {
        return new OaiHandler(harvestingUrl);
    }

    /**
     * Checks the first step of the client form and moves on to the second:
     * in create mode the nickname and the collection, and for an OAI client
     * the server, which is contacted for its sets and metadata formats. All
     * checks run, so that every problem is reported at once.
     */
    public void validateInitialSettings() throws Exception {
        boolean nicknameValidated = !isCreateMode() || validateNickname();
        boolean destinationDataverseValidated = !isCreateMode() || validateSelectedDataverse();
        boolean urlValidated = !isHarvestTypeOAI() || validateServerUrlOAI();

        if (nicknameValidated && destinationDataverseValidated && urlValidated) {
            setInitialSettingsValidated(true);
            this.createStep = CreateStep.TWO;
        }
        // (and if not - it stays set to false)
    }

    /**
     * Checks the DataCite configuration entered in the second step of the
     * form, by the same rules as the API, and moves on to the schedule step;
     * otherwise stays in the second step, with a message naming the problem.
     */
    public void validateDataciteConfig() {
        try {
            dataciteConfigForm.toConfig();
            this.createStep = CreateStep.THREE;
        } catch (IllegalArgumentException e) {
            FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR,
                    getStringFromBundle("harvestclients.newClientDialog.datacite.invalid"), dataciteConfigError(e)));
        }
    }

    /**
     * Starts a dry run of the DataCite configuration as entered in the form,
     * saved or not, against the datasets of the client being edited (none
     * for a new client). The page polls {@link #checkDryRun()} until it ends.
     * A dry run still in progress is stopped first, so that the page runs
     * one at a time.
     */
    public void startDryRun() {
        resetDryRun();
        DataciteReadProgress progress = new DataciteReadProgress();
        try {
            dryRun = dataciteDOIHarvester.dryRunInBackground(dataciteConfigForm.toConfig(),
                    isEditMode() ? getSelectedClient().getId() : null, progress);
            dryRunProgress = progress;
        } catch (IllegalArgumentException e) {
            dryRunError = dataciteConfigError(e);
        } catch (ImportException e) {
            dryRunError = e.getMessage();
        }
    }

    /**
     * Collects the result of the dry run in progress, if it has ended.
     */
    public void checkDryRun() {
        if (dryRun == null || !dryRun.isDone()) {
            return;
        }
        try {
            dryRunResult = dryRun.get();
        } catch (ExecutionException e) {
            dryRunError = e.getCause().getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            dryRunError = e.getMessage();
        } finally {
            dryRun = null;
            dryRunProgress = null;
        }
    }

    /**
     * Stops the dry run in progress, if any: it sends no further request to
     * DataCite, and the page shows that it was stopped, with no result. A dry
     * run that has already ended keeps its result, even if the page has not
     * collected it yet.
     */
    public void stopDryRun() {
        checkDryRun();
        if (isDryRunInProgress()) {
            cancelDryRun();
            dryRunStopped = true;
        }
    }

    /**
     * Stops the dry run in progress when the page is left or the session
     * ends, as its result can no longer be shown.
     */
    @PreDestroy
    public void preDestroy() {
        cancelDryRun();
    }

    /**
     * Returns true if the dry run in progress knows how many records it
     * checks, and so can show how many it has checked.
     */
    public boolean displayDryRunProgress() {
        return dryRunProgress != null && dryRunProgress.isTotalKnown();
    }

    /**
     * Which DataCite environment DataCite clients read their records from,
     * and its address, as the setting of the installation is now.
     */
    public String getDataciteEnvironmentInfo() {
        return getStringFromBundle("harvestclients.newClientDialog.datacite.environment."
                + getDataciteEnvironment(), getDataciteRestApiUrl());
    }

    /**
     * Name of the DataCite environment DataCite clients read their records
     * from, with its address, for the result of a dry run.
     */
    public String getDataciteEnvironmentName() {
        return getStringFromBundle("harvestclients.newClientDialog.datacite.environment.name."
                + getDataciteEnvironment(), getDataciteRestApiUrl());
    }

    /**
     * Style of {@link #getDataciteEnvironmentInfo()}: a warning for the test
     * environment, an error when no address is configured.
     */
    public String getDataciteEnvironmentStyleClass() {
        switch (getDataciteEnvironment()) {
            case TEST:
                return "alert alert-warning";
            case NOT_CONFIGURED:
                return "alert alert-danger";
            default:
                return "alert alert-info";
        }
    }

    /**
     * The DOIs the dry run would remove, at most
     * {@value #DRY_RUN_REMOVED_SHOWN} of them; empty when there is no result.
     */
    public List<String> getDryRunRemovedDoisShown() {
        return dryRunResult == null
                ? emptyList()
                : dryRunResult.getRemovedDois().stream().limit(DRY_RUN_REMOVED_SHOWN).collect(toList());
    }

    /**
     * How many of the DOIs the dry run would remove the page does not list.
     */
    public int getDryRunRemovedNotShown() {
        return dryRunResult == null ? 0 : Math.max(0, dryRunResult.getRemoved() - DRY_RUN_REMOVED_SHOWN);
    }

    /**
     * Returns true if the dry run would remove more DOIs than the page lists.
     */
    public boolean displayDryRunRemovedNotShown() {
        return getDryRunRemovedNotShown() > 0;
    }

    /**
     * Returns true if the dry run would remove any dataset.
     */
    public boolean displayDryRunRemovedDois() {
        return dryRunResult != null && dryRunResult.getRemoved() > 0;
    }

    public void backToStepOne() {
        this.initialSettingsValidated = false;
        this.createStep = CreateStep.ONE;
    }

    public void goToStepThree() {
        this.createStep = CreateStep.THREE;
    }

    public void backToStepTwo() {
        this.createStep = CreateStep.TWO;
    }

    public void goToStepFour() {
        this.createStep = CreateStep.FOUR;
    }

    public void backToStepThree() {
        this.createStep = CreateStep.THREE;
    }

    /*
     * Variables and methods for creating a new harvesting client:
     */

    /**
     * Archive URL of a DataCite client, which the form does not ask for: the
     * harvested datasets link to their sources through their DOIs. A DataCite
     * client has no harvesting URL or metadata format, as the harvester reads
     * the DataCite REST API URL from the settings.
     */
    static final String DOI_ARCHIVE_URL = "https://doi.org";

    /**
     * Bundle of the display names of the DataCite resource types, keyed by
     * their identifiers.
     */
    private static final String RESOURCE_TYPE_BUNDLE = "DataciteResourceType";

    private HarvestType newHarvestType = HarvestType.OAI;
    private DataciteHarvesterConfigForm dataciteConfigForm = new DataciteHarvesterConfigForm();

    /**
     * Largest number of DOIs a dry run lists as to be removed; the rest are
     * only counted.
     */
    static final int DRY_RUN_REMOVED_SHOWN = 20;

    private transient Future<DataciteDryRunResult> dryRun;
    private transient DataciteReadProgress dryRunProgress;
    private boolean dryRunStopped;
    private DataciteDryRunResult dryRunResult;
    private String dryRunError;

    UIInput newClientNicknameInputField;
    UIInput newClientUrlInputField;
    UIInput hiddenInputField;
    /*UISelectOne*/ UIInput metadataFormatMenu;
    UIInput selectedDataverseMenu;

    private String newNickname = "";
    private String newHarvestingUrl = "";
    private boolean initialSettingsValidated = false;
    private String newOaiSet = "";
    private boolean skipOaiSets = false;
    private String newMetadataFormat = "";
    private HarvestStyle newHarvestingStyle;

    private int harvestingScheduleRadio;

    private static final int harvestingScheduleRadioNone = 0;
    private static final int harvestingScheduleRadioDaily = 1;
    private static final int harvestingScheduleRadioWeekly = 2;

    private String newHarvestingScheduleDayOfWeek = "Sunday";
    private String newHarvestingScheduleTimeOfDay = "12";

    private int harvestingScheduleRadioAMPM;
    private static final int harvestingScheduleRadioAM = 0;
    private static final int harvestingScheduleRadioPM = 1;


    public void initNewClient(ActionEvent ae) {
        this.selectedClient = null;
        this.newNickname = "";
        this.newHarvestingUrl = "";
        this.initialSettingsValidated = false;
        this.newOaiSet = "";
        this.skipOaiSets = false;
        this.newMetadataFormat = "";
        this.newHarvestingStyle = HarvestStyle.DATAVERSE;

        this.newHarvestType = HarvestType.OAI;
        this.dataciteConfigForm = new DataciteHarvesterConfigForm();
        resetDryRun();
        this.harvestingScheduleRadio = harvestingScheduleRadioNone;

        this.newHarvestingScheduleDayOfWeek = "Sunday";
        this.newHarvestingScheduleTimeOfDay = "12";

        this.harvestingScheduleRadioAMPM = harvestingScheduleRadioAM;

        this.pageMode = PageMode.CREATE;
        this.createStep = CreateStep.ONE;
        this.selectedDestinationDataverse = null;

    }

    /**
     * Opens the form for a new DataCite client, empty.
     */
    public void initNewDataciteClient(ActionEvent ae) {
        initNewClient(ae);
        this.newHarvestType = HarvestType.DATACITE_DOI;
    }

    public boolean isInitialSettingsValidated() {
        return this.initialSettingsValidated;
    }

    public void setInitialSettingsValidated(boolean validated) {
        this.initialSettingsValidated = validated;
    }


    public String getNewNickname() {
        return newNickname;
    }

    public void setNewNickname(String newNickname) {
        this.newNickname = newNickname;
    }

    public String getNewHarvestingUrl() {
        return newHarvestingUrl;
    }

    public void setNewHarvestingUrl(String newHarvestingUrl) {
        this.newHarvestingUrl = newHarvestingUrl;
    }

    public boolean isHarvestTypeOAI() {
        return newHarvestType == HarvestType.OAI;
    }

    public boolean isHarvestTypeDatacite() {
        return newHarvestType == HarvestType.DATACITE_DOI;
    }

    /**
     * The fields of the DataCite configuration in the client form.
     */
    public DataciteHarvesterConfigForm getDataciteConfigForm() {
        return dataciteConfigForm;
    }

    /**
     * The DataCite resource types the search of a DataCite client can be
     * limited to, labelled in the user's language, in DataCite's order.
     */
    public List<SelectItem> getResourceTypeSelectItems() {
        return DataciteHarvesterConfig.RESOURCE_TYPES.stream()
                .map(resourceType -> new SelectItem(resourceType,
                        getStringFromNonDefaultBundle(resourceType, RESOURCE_TYPE_BUNDLE)))
                .collect(toList());
    }

    public boolean isDryRunInProgress() {
        return dryRun != null;
    }

    /**
     * Result of the last dry run; null while none has ended, or it failed.
     */
    public DataciteDryRunResult getDryRunResult() {
        return dryRunResult;
    }

    /**
     * Why the last dry run failed; null unless it did.
     */
    public String getDryRunError() {
        return dryRunError;
    }

    /**
     * Progress of the dry run in progress; null when there is none.
     */
    public DataciteReadProgress getDryRunProgress() {
        return dryRunProgress;
    }

    /**
     * Returns true if the last dry run was stopped before it ended.
     */
    public boolean isDryRunStopped() {
        return dryRunStopped;
    }

    /**
     * Label of the harvest type of the client in the form.
     */
    public String getNewHarvestTypeLabel() {
        return getStringFromBundle("harvestclients.type." + newHarvestType);
    }

    /**
     * Title of the client form: creating or editing a client, the DataCite
     * one named as such.
     */
    public String getClientDialogTitle() {
        String key = isCreateMode()
                ? "harvestclients.newClientDialog.title.new"
                : "harvestclients.viewEditDialog.title";
        return getStringFromBundle(isHarvestTypeDatacite() ? key + "." + HarvestType.DATACITE_DOI : key);
    }

    /**
     * Heading of a step of the client form; an OAI client is set up in
     * four steps, a DataCite one in three.
     */
    public String getStepLegend(int step) {
        return getStringFromBundle(isHarvestTypeDatacite()
                ? "harvestclients.newClientDialog.datacite.step" + step
                : "harvestclients.newClientDialog.step" + step);
    }

    /**
     * Returns true if the form shows the DataCite configuration step.
     */
    public boolean displayDataciteConfigStep() {
        return isCreateStepTwo() && isHarvestTypeDatacite();
    }

    /**
     * Returns true if the form shows the schedule step, which a client of
     * any type reaches once its first step is validated.
     */
    public boolean displayScheduleStep() {
        return isCreateStepThree() && initialSettingsValidated;
    }

    /**
     * Returns true if the schedule step ends the creation of a client:
     * a DataCite client has no display step after it.
     */
    public boolean displayCreateButtonOnScheduleStep() {
        return isHarvestTypeDatacite() && isCreateMode();
    }

    /**
     * Returns true if the schedule step ends the editing of a client:
     * a DataCite client has no display step after it.
     */
    public boolean displaySaveButtonOnScheduleStep() {
        return isHarvestTypeDatacite() && isEditMode();
    }

    public String getNewOaiSet() {
        return newOaiSet;
    }

    public void setNewOaiSet(String newOaiSet) {
        this.newOaiSet = newOaiSet;
    }

    /**
     * Returns true if the list of sets is not to be fetched from
     * the OAI server, so that no set can be selected.
     */
    public boolean isSkipOaiSets() {
        return skipOaiSets;
    }

    public void setSkipOaiSets(boolean skipOaiSets) {
        this.skipOaiSets = skipOaiSets;
    }

    /**
     * Returns true if a new client is to be told that selecting no set
     * harvests the default set of the server.
     */
    public boolean displayOaiSetsHelpText() {
        return isCreateMode() && (skipOaiSets || hasOaiSets());
    }

    /**
     * Label of the harvest type of a client, shown in the Type column of the
     * clients table.
     */
    public String getHarvestTypeLabel(HarvestingClient harvestingClient) {
        return getStringFromBundle("harvestclients.type." + harvestingClient.getHarvestType());
    }

    /**
     * Returns true if the clients table shows the harvesting URL of a client,
     * which only an OAI client has.
     */
    public boolean displayHarvestingUrl(HarvestingClient harvestingClient) {
        return harvestingClient.getHarvestType() == HarvestType.OAI;
    }

    /**
     * Returns true if the clients table marks a client as reading from the
     * DataCite test environment: a DataCite client, while the installation
     * is set up to use that environment.
     */
    public boolean displayDataciteTestEnvironmentBadge(HarvestingClient harvestingClient) {
        return harvestingClient.getHarvestType() == HarvestType.DATACITE_DOI
                && getDataciteEnvironment() == DataciteEnvironment.TEST;
    }

    /**
     * Returns true if the edit button of a client is shown disabled: while
     * the client is being harvested or deleted.
     */
    public boolean disableEditButton(HarvestingClient harvestingClient) {
        return harvestingClient.isHarvestingNow() || harvestingClient.isDeleteInProgress();
    }

    /**
     * Returns true if a new client is to be told that the server offers
     * no named sets, which is also the case if listing them has failed.
     */
    public boolean displayNoOaiSetsHelpText() {
        return isCreateMode() && !skipOaiSets && !hasOaiSets();
    }

    public String getNewMetadataFormat() {
        return newMetadataFormat;
    }

    public void setNewMetadataFormat(String newMetadataFormat) {
        this.newMetadataFormat = newMetadataFormat;
    }

    public HarvestStyle getNewHarvestingStyle() {
        return newHarvestingStyle;
    }

    public void setNewHarvestingStyle(HarvestStyle newHarvestingStyle) {
        this.newHarvestingStyle = newHarvestingStyle;
    }

    public int getHarvestingScheduleRadio() {
        return this.harvestingScheduleRadio;
    }

    public void setHarvestingScheduleRadio(int harvestingScheduleRadio) {
        this.harvestingScheduleRadio = harvestingScheduleRadio;
    }

    public boolean isNewHarvestingScheduled() {
        return this.harvestingScheduleRadio != harvestingScheduleRadioNone;
    }

    public boolean isNewHarvestingScheduledWeekly() {
        return this.harvestingScheduleRadio == harvestingScheduleRadioWeekly;
    }

    public boolean isNewHarvestingScheduledDaily() {
        return this.harvestingScheduleRadio == harvestingScheduleRadioDaily;
    }

    public String getNewHarvestingScheduleDayOfWeek() {
        return newHarvestingScheduleDayOfWeek;
    }

    public void setNewHarvestingScheduleDayOfWeek(String newHarvestingScheduleDayOfWeek) {
        this.newHarvestingScheduleDayOfWeek = newHarvestingScheduleDayOfWeek;
    }

    public String getNewHarvestingScheduleTimeOfDay() {
        return newHarvestingScheduleTimeOfDay;
    }

    public void setNewHarvestingScheduleTimeOfDay(String newHarvestingScheduleTimeOfDay) {
        this.newHarvestingScheduleTimeOfDay = newHarvestingScheduleTimeOfDay;
    }

    public int getHarvestingScheduleRadioAMPM() {
        return this.harvestingScheduleRadioAMPM;
    }

    public void setHarvestingScheduleRadioAMPM(int harvestingScheduleRadioAMPM) {
        this.harvestingScheduleRadioAMPM = harvestingScheduleRadioAMPM;
    }

    public boolean isHarvestingScheduleTimeOfDayPM() {
        return getHarvestingScheduleRadioAMPM() == harvestingScheduleRadioPM;
    }

    public void toggleNewClientSchedule() {

    }


    public UIInput getNewClientNicknameInputField() {
        return newClientNicknameInputField;
    }

    public void setNewClientNicknameInputField(UIInput newClientInputField) {
        this.newClientNicknameInputField = newClientInputField;
    }

    public UIInput getNewClientUrlInputField() {
        return newClientUrlInputField;
    }

    public void setNewClientUrlInputField(UIInput newClientInputField) {
        this.newClientUrlInputField = newClientInputField;
    }

    public UIInput getHiddenInputField() {
        return hiddenInputField;
    }

    public void setHiddenInputField(UIInput hiddenInputField) {
        this.hiddenInputField = hiddenInputField;
    }

    public UIInput getMetadataFormatMenu() {
        return metadataFormatMenu;
    }

    public void setMetadataFormatMenu(UIInput metadataFormatMenu) {
        this.metadataFormatMenu = metadataFormatMenu;
    }

    public UIInput getSelectedDataverseMenu() {
        return selectedDataverseMenu;
    }

    public void setSelectedDataverseMenu(UIInput selectedDataverseMenu) {
        this.selectedDataverseMenu = selectedDataverseMenu;
    }

    private List<SelectItem> oaiSetsSelectItems;

    public List<SelectItem> getOaiSetsSelectItems() {
        return oaiSetsSelectItems;
    }

    public void setOaiSetsSelectItems(List<SelectItem> oaiSetsSelectItems) {
        this.oaiSetsSelectItems = oaiSetsSelectItems;
    }

    private void createOaiSetsSelectItems(List<String> setNames) {
        setOaiSetsSelectItems(new ArrayList<>());
        if (setNames != null) {
            for (String set : setNames) {
                if (!isEmpty(set)) {
                    getOaiSetsSelectItems().add(new SelectItem(set, set));
                }
            }
        }
    }

    private List<SelectItem> oaiMetadataFormatSelectItems;

    public List<SelectItem> getOaiMetadataFormatSelectItems() {
        return oaiMetadataFormatSelectItems;
    }

    public void setOaiMetadataFormatSelectItems(List<SelectItem> oaiMetadataFormatSelectItems) {
        this.oaiMetadataFormatSelectItems = oaiMetadataFormatSelectItems;
    }

    private void createOaiMetadataFormatSelectItems(List<MetadataFormat> formats) {
        setOaiMetadataFormatSelectItems(new ArrayList<>());
        if (formats != null) {
            for (MetadataFormat f : formats) {
                String prefix = f.getMetadataPrefix();
                if (!isEmpty(prefix)) {
                    getOaiMetadataFormatSelectItems().add(new SelectItem(prefix, prefix));
                }
            }
        }
    }


    private List<SelectItem> harvestingStylesSelectItems = null;

    public List<SelectItem> getHarvestingStylesSelectItems() {
        if (this.harvestingStylesSelectItems == null) {
            this.harvestingStylesSelectItems = Arrays.stream(HarvestStyle.values())
                    .map(style -> new SelectItem(style, style.getDescription()))
                    .collect(toList());
        }
        return this.harvestingStylesSelectItems;
    }

    public void setHarvestingStylesSelectItems(List<SelectItem> harvestingStylesSelectItems) {
        this.harvestingStylesSelectItems = harvestingStylesSelectItems;
    }

    private List<String> weekDays = null;
    private List<SelectItem> daysOfWeekSelectItems = null;

    public List<SelectItem> getDaysOfWeekSelectItems() {
        if (this.daysOfWeekSelectItems == null) {
            List<String> weekDays = getWeekDays();
            this.daysOfWeekSelectItems = new ArrayList<>();
            for (int i = 0; i < weekDays.size(); i++) {
                this.daysOfWeekSelectItems.add(new SelectItem(weekDays.get(i), weekDays.get(i)));
            }
        }

        return this.daysOfWeekSelectItems;
    }

    private List<String> getWeekDays() {
        if (weekDays == null) {
            weekDays = Arrays.asList("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday");
        }
        return weekDays;
    }

    private Integer getWeekDayNumber(String weekDayName) {
        List<String> weekDays = getWeekDays();
        int i = 0;
        for (String weekDayString : weekDays) {
            if (weekDayString.equals(weekDayName)) {
                return new Integer(i);
            }
            i++;
        }
        return null;
    }

    private Integer getWeekDayNumber() {
        return getWeekDayNumber(getNewHarvestingScheduleDayOfWeek());
    }

    private void setWeekdayFromInteger(Integer weekday) {
        if (weekday == null || weekday < 1 || weekday > 7) {
            weekday = 0;  //set default to Sunday
        }
        this.newHarvestingScheduleDayOfWeek = getWeekDays().get(weekday);
    }

    private Integer getHourOfDay() {
        Integer hour = null;
        if (getNewHarvestingScheduleTimeOfDay() != null) {
            try {
                hour = new Integer(getNewHarvestingScheduleTimeOfDay());
            } catch (Exception ex) {
                hour = null;
            }
        }

        if (hour != null) {
            if (hour.intValue() == 12) {
                hour = 0;
            }
            if (isHarvestingScheduleTimeOfDayPM()) {
                hour = hour + 12;
            }
        }

        return hour;
    }

    private void setHourOfDayAMPMfromInteger(Integer hour24) {
        if (hour24 == null || hour24.intValue() > 23) {
            hour24 = 0;
        }

        if (hour24.intValue() > 11) {
            hour24 = hour24.intValue() - 12;
            this.harvestingScheduleRadioAMPM = harvestingScheduleRadioPM;
        } else {
            this.harvestingScheduleRadioAMPM = harvestingScheduleRadioAM;
        }

        if (hour24.intValue() == 0) {
            this.newHarvestingScheduleTimeOfDay = "12";
        } else {
            this.newHarvestingScheduleTimeOfDay = hour24.toString();
        }
    }

    private String makeDefaultArchiveUrl() {
        String archiveUrl = null;

        if (getNewHarvestingUrl() != null) {
            int k = getNewHarvestingUrl().indexOf('/', 8);
            if (k > -1) {
                archiveUrl = getNewHarvestingUrl().substring(0, k);
            }
        }

        return archiveUrl;
    }

    public void setDaysOfWeekSelectItems(List<SelectItem> daysOfWeekSelectItems) {
        this.daysOfWeekSelectItems = daysOfWeekSelectItems;
    }

    private List<SelectItem> hoursOfDaySelectItems = null;

    public List<SelectItem> getHoursOfDaySelectItems() {
        if (this.hoursOfDaySelectItems == null) {
            this.hoursOfDaySelectItems = new ArrayList<>();
            this.hoursOfDaySelectItems.add(new SelectItem(12 + "", "12:00"));
            for (int i = 1; i < 12; i++) {
                this.hoursOfDaySelectItems.add(new SelectItem(i + "", i + ":00"));
            }
        }

        return this.hoursOfDaySelectItems;
    }

    public void setHoursOfDaySelectItems(List<SelectItem> hoursOfDaySelectItems) {
        this.hoursOfDaySelectItems = hoursOfDaySelectItems;
    }

    // -------------------- PRIVATE ---------------------

    private static String dataciteConfigError(IllegalArgumentException e) {
        return e instanceof DataciteConflictingDoisException
                ? getStringFromBundle("harvestclients.newClientDialog.datacite.conflictingDois",
                        ((DataciteConflictingDoisException) e).getDoisShown())
                : e.getMessage();
    }

    private void resetDryRun() {
        cancelDryRun();
        dryRunStopped = false;
        dryRunResult = null;
        dryRunError = null;
    }

    private void cancelDryRun() {
        if (dryRunProgress != null) {
            dryRunProgress.stop();
        }
        dryRun = null;
        dryRunProgress = null;
    }

    private DataciteEnvironment getDataciteEnvironment() {
        return DataciteEnvironment.of(getDataciteRestApiUrl());
    }

    private String getDataciteRestApiUrl() {
        return trimToEmpty(settingsService.getValueForKey(DoiDataCiteRestApiUrl));
    }

    private boolean isHarvestingNow(HarvestingClient harvestingClient) {
        HarvestingClient current = harvestingClientService.find(harvestingClient.getId());
        return current != null && current.isHarvestingNow();
    }

    private void applySchedule(HarvestingClient harvestingClient) {
        if (!isNewHarvestingScheduled()) {
            harvestingClient.setScheduled(false);
            return;
        }
        harvestingClient.setScheduled(true);
        if (isNewHarvestingScheduledWeekly()) {
            harvestingClient.setSchedulePeriod(HarvestingClient.SCHEDULE_PERIOD_WEEKLY);
            harvestingClient.setScheduleDayOfWeek(getWeekDayNumber());
        } else {
            harvestingClient.setSchedulePeriod(HarvestingClient.SCHEDULE_PERIOD_DAILY);
        }
        harvestingClient.setScheduleHourOfDay(getHourOfDay());
    }

    private boolean hasOaiSets() {
        return oaiSetsSelectItems != null && !oaiSetsSelectItems.isEmpty();
    }

    private void handleCreateHarvestingClientFailure(Throwable throwable) {
        if(throwable instanceof CommandException) {
            logger.log(Level.WARNING, "Harvesting client creation command failed", throwable);
            JsfHelper.addErrorMessage(
                    getStringFromBundle("harvest.createCommand.error"),
                    throwable.getMessage());
        } else if(throwable instanceof Exception) {
            JsfHelper.addErrorMessage(getStringFromBundle("harvest.create.fail"), "");
            logger.log(Level.SEVERE, "Harvesting client creation failed (reason unknown)." 
                    + throwable.getMessage(), throwable);
        }
    }

    private void handleUpdateHarvestingClientFailure(Throwable throwable) {
        if (throwable instanceof CommandException) {
            logger.log(Level.WARNING, "Failed to save harvesting client", throwable);
            JsfHelper.addErrorMessage(
                    getStringFromBundle("harvest.save.failure1"),
                    throwable.getMessage());
        } else if (throwable instanceof Exception) {
            JsfHelper.addErrorMessage(getStringFromBundle("harvest.save.failure2"), "");
            logger.log(Level.SEVERE, "Failed to save harvesting client (reason unknown)." 
            + throwable.getMessage(), throwable);
        }
    }

    private boolean hasInProgressTasks() {
        return configuredHarvestingClients
                .stream()
                .anyMatch(client -> client.isHarvestingNow() || client.isDeleteInProgress());
    }
}
