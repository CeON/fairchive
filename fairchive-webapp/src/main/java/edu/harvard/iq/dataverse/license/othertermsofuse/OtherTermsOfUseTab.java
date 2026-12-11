package edu.harvard.iq.dataverse.license.othertermsofuse;

import static edu.harvard.iq.dataverse.util.FileUtil.getFileFromResources;
import static org.apache.commons.lang3.StringUtils.EMPTY;

import java.io.ByteArrayInputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Named;

import org.omnifaces.cdi.ViewScoped;
import org.primefaces.model.DefaultStreamedContent;

import edu.harvard.iq.dataverse.DataverseSession;
import edu.harvard.iq.dataverse.PermissionsWrapper;
import edu.harvard.iq.dataverse.settings.SettingsServiceBean;
import edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key;

@SuppressWarnings("serial")
@ViewScoped
@Named("OtherTermsOfUseTab")
public class OtherTermsOfUseTab implements Serializable {

    private DataverseSession session;
    private PermissionsWrapper permissionsWrapper;
    private SettingsServiceBean settings;

    private List<OtherTermsOfUseDto> otherTermsOfUseDto = new ArrayList<>();
    
    public OtherTermsOfUseTab() {}

    @Inject
    public OtherTermsOfUseTab(final DataverseSession session, 
    						  final PermissionsWrapper permissionsWrapper,
			                  final SettingsServiceBean settings) {

		this.session = session;
		this.permissionsWrapper = permissionsWrapper;
		this.settings = settings;
	}

	public List<OtherTermsOfUseDto> getOtherTermsOfUseDto() {
        return this.otherTermsOfUseDto;
    }


    public String init() {

        if (!this.session.isSuperUserLoggedIn()) {
            return this.permissionsWrapper.notAuthorized();
        }

        this.otherTermsOfUseDto.add(new OtherTermsOfUseDto(Key.AllRightsReservedTermsOfUseActive,
                                                      "All rights reserved",
                                                      get(Key.AllRightsReservedTermsOfUseActive),
                                                      getImage("/images/allrightsreserved.png")));

        this.otherTermsOfUseDto.add(new OtherTermsOfUseDto(Key.RestrictedAccessTermsOfUseActive,
                                                      "Restricted access",
                                                      get(Key.RestrictedAccessTermsOfUseActive),
                                                      getImage("/images/restrictedaccess.png")));
        return EMPTY;
    }

    public void saveLicenseActiveStatus(final OtherTermsOfUseDto otherTermsOfUseDto) {
    	
        this.settings.setValueForKey(otherTermsOfUseDto.getIsActiveSettingKey(),
        		String.valueOf(otherTermsOfUseDto.isActive()));
    }
    
    private static DefaultStreamedContent getImage(final String path) {
    	
    	return DefaultStreamedContent
    			.builder()
    			.stream(() -> new ByteArrayInputStream(getFileFromResources(path)))
    			.build();
    }
    
    private boolean get(final SettingsServiceBean.Key key) {
    	
    	return this.settings.getValueForKeyAsBoolean(key, false);
    }
}
