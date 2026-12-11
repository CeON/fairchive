package edu.harvard.iq.dataverse.license.reorder;


import static org.apache.commons.lang3.StringUtils.EMPTY;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.inject.Inject;
import javax.inject.Named;

import org.omnifaces.cdi.ViewScoped;
import org.primefaces.event.ReorderEvent;

import edu.harvard.iq.dataverse.DataverseSession;
import edu.harvard.iq.dataverse.PermissionsWrapper;
import edu.harvard.iq.dataverse.license.dto.LicenseMapper;
import edu.harvard.iq.dataverse.license.dto.LicenseSimpleDto;
import edu.harvard.iq.dataverse.persistence.datafile.license.License;
import edu.harvard.iq.dataverse.persistence.datafile.license.LicenseRepository;
import edu.harvard.iq.dataverse.util.SystemConfig;
import io.vavr.Tuple;
import io.vavr.Tuple2;

@SuppressWarnings("serial")
@ViewScoped
@Named("LicenseReorderPage")
public class LicenseReorderPage implements Serializable {

    private DataverseSession session;
    private PermissionsWrapper permissionsWrapper;
    private LicenseRepository licenseRepository;
    private LicenseMapper licenseMapper;
    private SystemConfig config;

    private List<LicenseSimpleDto> licenses = new ArrayList<>();
    private Tuple2<Integer, Integer> lastReorderFromAndTo;
    private LicenseSimpleDto lastReorderLicense;
    
    public LicenseReorderPage() {}

    @Inject
    public LicenseReorderPage(final DataverseSession session, 
    		                  final PermissionsWrapper permissionsWrapper,
			                  final LicenseRepository licenseRepository,
			                  final LicenseMapper licenseMapper,
			                  final SystemConfig config) {

		this.session = session;
		this.permissionsWrapper = permissionsWrapper;
		this.licenseRepository = licenseRepository;
		this.licenseMapper = licenseMapper;
		this.config = config;
	}

    // -------------------- GETTERS --------------------
    
	public List<LicenseSimpleDto> getLicenses() {
		
        return this.licenses;
    }

    public Tuple2<Integer, Integer> getLastReorderFromAndTo() {
    	
        return this.lastReorderFromAndTo;
    }

    public LicenseSimpleDto getLastReorderLicense() {
    	
        return this.lastReorderLicense;
    }

    // -------------------- LOGIC --------------------

	public String init() {

		if (this.config.isReadonlyMode()) {
			return this.permissionsWrapper.notAuthorized();
		}

		if (!this.session.isSuperUserLoggedIn()) {
			return this.permissionsWrapper.notAuthorized();
		}

		this.licenses = this.licenseMapper.mapToSimpleDtos(
				this.licenseRepository.findAllOrderedByPosition(),
				Locale.forLanguageTag(this.session.getLocaleCode()));

		return EMPTY;
	}

    public void moveUp(final int licenseIndex) {
    	
        final LicenseSimpleDto licenseToMove = this.licenses.remove(licenseIndex);
        this.licenses.add(licenseIndex - 1, licenseToMove);

        this.lastReorderFromAndTo = Tuple.of(licenseIndex, licenseIndex - 1);
        this.lastReorderLicense = licenseToMove;
    }

    public void moveDown(final int licenseIndex) {
    	
        final LicenseSimpleDto licenseToMove = this.licenses.remove(licenseIndex);
        this.licenses.add(licenseIndex + 1, licenseToMove);

        this.lastReorderFromAndTo = Tuple.of(licenseIndex, licenseIndex + 1);
        this.lastReorderLicense = licenseToMove;
    }

    public void onRowReorder(final ReorderEvent event) {
    	
        this.lastReorderFromAndTo = Tuple.of(event.getFromIndex(), event.getToIndex());
        this.lastReorderLicense = licenses.get(event.getToIndex());
    }

    public void undoLastReorder() {
    	
        final LicenseSimpleDto licenseMoved = this.licenses.
        		remove(this.lastReorderFromAndTo._2().intValue());
        this.licenses.add(this.lastReorderFromAndTo._1(), licenseMoved);

        this.lastReorderFromAndTo = null;
        this.lastReorderLicense = null;
    }

    /**
     * Saves new positions of the licenses.
     *
     * @return redirect link
     */
    public String saveChanges() {

        this.licenses.forEach(licenseDto ->
             {
                 final License license = this.licenseRepository.
                		 getById(licenseDto.getLicenseId());
                 license.setPosition(this.licenses.indexOf(licenseDto) + 1L);
                 this.licenseRepository.save(license);
             });

        return "/dashboard-licenses.xhtml?&faces-redirect=true";
    }

    public String cancel() {
    	
        return "/dashboard-licenses.xhtml?&faces-redirect=true";
    }
}
