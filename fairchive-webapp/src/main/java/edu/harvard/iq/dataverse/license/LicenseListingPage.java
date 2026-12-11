package edu.harvard.iq.dataverse.license;

import static edu.harvard.iq.dataverse.common.BundleUtil.getStringFromBundle;
import static javax.faces.application.FacesMessage.SEVERITY_ERROR;
import static org.apache.commons.lang3.StringUtils.EMPTY;

import java.io.ByteArrayInputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import javax.faces.application.FacesMessage;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.validator.ValidatorException;
import javax.inject.Inject;
import javax.inject.Named;

import org.omnifaces.cdi.ViewScoped;
import org.primefaces.event.FileUploadEvent;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;
import org.primefaces.model.file.UploadedFile;

import edu.harvard.iq.dataverse.DataverseSession;
import edu.harvard.iq.dataverse.PermissionsWrapper;
import edu.harvard.iq.dataverse.bannersandmessages.validation.ImageValidator;
import edu.harvard.iq.dataverse.license.dto.LicenseDto;
import edu.harvard.iq.dataverse.license.dto.LicenseIconDto;
import edu.harvard.iq.dataverse.license.dto.LicenseMapper;
import edu.harvard.iq.dataverse.license.dto.LocaleTextDto;
import edu.harvard.iq.dataverse.persistence.config.URLValidator;
import edu.harvard.iq.dataverse.persistence.datafile.license.License;
import edu.harvard.iq.dataverse.persistence.datafile.license.LicenseRepository;
import edu.harvard.iq.dataverse.settings.SettingsWrapper;
import edu.harvard.iq.dataverse.util.SystemConfig;

/**
 * Page that is responsible for showing all valid and invalid licenses while also giving ability to disable/enable
 * them all across Dataverse.
 */
@SuppressWarnings("serial")
@ViewScoped
@Named("LicenseListingPage")
public class LicenseListingPage implements Serializable {

	private static final Pattern ALLOWED_SPDX_IDENTIFIER_CHARS = Pattern.compile("^[a-zA-Z0-9.+-]+$");
	
	private DataverseSession session;
    private SettingsWrapper settingsWrapper;
    private PermissionsWrapper permissionsWrapper;
    private LicenseRepository licenseRepository;
    private LicenseMapper licenseMapper;
    private SystemConfig systemConfig;
    private LicenseLimits licenseLimits;

    private List<LicenseDto> licenses = new ArrayList<>();

    private LicenseDto freshLicense;
    private LicenseDto licenseForPreview;
    private LicenseDto licenseForEdit;

    // -------------------- CONSTRUCTORS --------------------

    public LicenseListingPage() { }

    @Inject
    public LicenseListingPage(final DataverseSession session, 
    		                  final SettingsWrapper settingsWrapper,
                              final PermissionsWrapper permissionsWrapper,
                              final LicenseRepository licenseRepository,
                              final LicenseMapper licenseMapper,
                              final SystemConfig systemConfig,
                              final LicenseLimits licenseLimits) {
        this.session = session;
        this.settingsWrapper = settingsWrapper;
        this.permissionsWrapper = permissionsWrapper;
        this.licenseRepository = licenseRepository;
        this.licenseMapper = licenseMapper;
        this.systemConfig = systemConfig;
        this.licenseLimits = licenseLimits;
    }

    // -------------------- GETTERS --------------------

    public List<LicenseDto> getLicenses() {
        return this.licenses;
    }

    public LicenseDto getFreshLicense() {
        return this.freshLicense;
    }

    /**
     * Is Used to indicate which license localized names to show.
     */
    public LicenseDto getLicenseForPreview() {
        return this.licenseForPreview;
    }

    public LicenseDto getLicenseForEdit() {
        return this.licenseForEdit;
    }

    // -------------------- LOGIC --------------------

    public String init() {

        if (!this.session.getUser().isSuperuser() || this.systemConfig.isReadonlyMode()) {
            return this.permissionsWrapper.notAuthorized();
        }

        this.licenses = this.licenseMapper.mapToDtos(
        		this.licenseRepository.findAllOrderedByPosition());
        removeLicenseLanguagesNotPresentInDataverse(this.licenses);

        this.freshLicense = prepareFreshLicense();

        return EMPTY;
    }

    /**
     * Handles image upload for new license.
     */
    public void uploadImageForNewLicenseEvent(final FileUploadEvent event) {
        final UploadedFile uploadedImage = event.getFile();

        if (!isUploadedImageValid(event, uploadedImage)) {
        	return;
        }

        this.freshLicense.getIcon().setContent(uploadedImage.getContent());
        this.freshLicense.getIcon().setContentType(uploadedImage.getContentType());
    }

    /**
     * Handles image upload for license that already exists and wants to be edited.
     */
    public void editLicenseImageEvent(final FileUploadEvent event) {
        final UploadedFile uploadedImage = event.getFile();

        if (!isUploadedImageValid(event, uploadedImage)) {
        	return;
        }

        licenseForEdit.getIcon().setContent(uploadedImage.getContent());
        licenseForEdit.getIcon().setContentType(uploadedImage.getContentType());
    }

    /**
     * Validates and sets active license status
     */
    public void saveLicenseActiveStatus(final LicenseDto licenseDto) {

        if (this.licenseRepository.countActiveLicenses() <= 1 && !licenseDto.isActive()) {
            licenseDto.setActive(true);
            displayNoLicensesActiveWarningMessage();
            return;
        }

        License license = this.licenseRepository.getById(licenseDto.getId());
        license.setActive(licenseDto.isActive());
        this.licenseRepository.save(license);
    }

    /**
     * Saves new license and validates if there are any errors.
     *
     * @return redirect string
     */
    public String saveNewLicense() {

        this.freshLicense.setPosition(this.licenseRepository.findMaxLicensePosition() + 1);
        final License license = this.licenseMapper.mapToLicense(this.freshLicense);
        this.licenseRepository.save(license);

        this.freshLicense = prepareFreshLicense();

        return "/dashboard-licenses.xhtml?&faces-redirect=true";
    }

    public String saveEditedLicense(final LicenseDto licenseDto) {

        License license = this.licenseRepository.getById(licenseDto.getId());
        license = this.licenseMapper.editLicense(licenseDto, license);
        this.licenseRepository.save(license);

        return "/dashboard-licenses.xhtml?&faces-redirect=true";
    }

    public void validateLicenseUrl(final FacesContext context, 
    		final UIComponent toValidate, final Object rawValue)
    				throws ValidatorException {
    	
        final String valueStr = (String)rawValue;

        if (!URLValidator.isURLValid(valueStr)) {
            final String message = getStringFromBundle("dashboard.license.invalidURL", 
            		getStringFromBundle("dashboard.license." + toValidate.getId()));
            throw new ValidatorException(
            		new FacesMessage(FacesMessage.SEVERITY_ERROR, EMPTY, message));
        }
    }

    public void validateSpdxIdentifier(final FacesContext context, 
    		final UIComponent toValidate, final Object rawValue) 
    				throws ValidatorException {
    	
        final String valueStr = (String)rawValue;

        if (!ALLOWED_SPDX_IDENTIFIER_CHARS.matcher(valueStr).matches()) {
            final String message = getStringFromBundle("dashboard.license.invalidSpdxIdentifier");
            throw new ValidatorException(
            		new FacesMessage(FacesMessage.SEVERITY_ERROR, EMPTY, message));
        }
    }

    public String redirectToLicenseReorderPage() {
    	
        return "/dashboard-licenses-reorder.xhtml?&faces-redirect=true";
    }

    public int getLicenseIconFileSizeLimit() {
    	
        return this.licenseLimits.getMaxSizeInBytes();
    }

    public StreamedContent getLicenseIconForDisplay(final LicenseIconDto licenseIconDto) {
    	
        return DefaultStreamedContent.builder()
                .contentType(licenseIconDto.getContentType())
                .stream(() -> new ByteArrayInputStream(licenseIconDto.getContent()))
                .build();
    }

    public void removeLicenseIcon(final LicenseIconDto licenseIconDto) {
    	
        licenseIconDto.setContent(new byte[0]);
        licenseIconDto.setContentType(EMPTY);
    }

    public boolean hasIcon(final LicenseIconDto licenseIconDto) {
    	
        return licenseIconDto != null 
        		&& licenseIconDto.getContent() != null 
        		&& licenseIconDto.getContent().length > 0;
    }

    public String getLocalizedNameLabel(final LocaleTextDto localeTextDto) {
    	
        return getStringFromBundle("dashboard.license.localizedName", 
        		localeTextDto.getLocale().getDisplayName(this.session.getLocale()));
    }

    public String getRequiredMessage(final String fieldName) {
    	
        return getStringFromBundle("dashboard.license.missingTextField", fieldName);
    }

    // -------------------- PRIVATE --------------------

    /**
     * Prepares licenseDto in order to use it for adding new license.
     *
     * @return licenseDto
     */
    private LicenseDto prepareFreshLicense() {
    	
        final LicenseDto licenseDto = new LicenseDto();

        this.settingsWrapper.getConfiguredLocales()
                .keySet()
                .forEach(localeKey ->
                        licenseDto.getLocalizedNames()
                                .add(new LocaleTextDto(Locale.forLanguageTag(localeKey), EMPTY)));

        licenseDto.setIcon(new LicenseIconDto());
        licenseDto.setUrl(EMPTY);
        licenseDto.setName(EMPTY);
        licenseDto.setActive(false);
        licenseDto.setSpdxFullName(EMPTY);
        licenseDto.setSpdxIdentifier(EMPTY);
        licenseDto.setSpdxUrl(EMPTY);
        licenseDto.setSpdxOtherWebPage(EMPTY);

        return licenseDto;
    }

    private void removeLicenseLanguagesNotPresentInDataverse(
    		final List<LicenseDto> licenses) {
    	
        final Set<String> dataverseLocales = 
        		this.settingsWrapper.getConfiguredLocales().keySet();

        licenses.stream()
                .map(LicenseDto::getLocalizedNames)
                .forEach(localeTextDtos -> localeTextDtos
                        .removeIf(localeTextDto -> !dataverseLocales.contains(localeTextDto.getLocale().getLanguage())));
    }

    private void displayNoLicensesActiveWarningMessage() {
    	
        FacesContext.getCurrentInstance().
                addMessage(null, new FacesMessage(SEVERITY_ERROR,
                		EMPTY, getStringFromBundle("dashboard.license.noActiveLicensesWarning")));
    }

    private boolean isUploadedImageValid(final FileUploadEvent event, 
    		final UploadedFile uploadedImage) {
    	
        if (ImageValidator.isImageResolutionTooBig(uploadedImage.getContent(),
                this.licenseLimits.getMaxWidth(), this.licenseLimits.getMaxHeight())) {

            final FacesContext context = FacesContext.getCurrentInstance();
            context.validationFailed();
            final FacesMessage message = new FacesMessage(SEVERITY_ERROR, EMPTY, 
            		getStringFromBundle("dashboard.license.fileType.resolutionError"));
            FacesContext.getCurrentInstance().addMessage(event.getComponent().
            		getClientId(context), message);
            return false;
        }
        return true;
    }

    // -------------------- SETTERS --------------------

    public void setLicenseForPreview(final LicenseDto licenseForPreview) {
    	
        this.licenseForPreview = licenseForPreview;
    }

    public void setLicenseForEdit(final LicenseDto licenseForEdit) {
        this.licenseForEdit = licenseForEdit;
    }

}
