package edu.harvard.iq.dataverse.license.dto;

import java.util.ArrayList;
import java.util.List;

public class LicenseDto {

    private Long id;

    private String name;

    private String url;

    private LicenseIconDto icon;

    private boolean active;

    private Long position;

    private List<LocaleTextDto> localizedNames;
    
    private String spdxFullName;
    
	private String spdxIdentifier;

    private String spdxUrl;

    private String spdxOtherWebPage
    ;
// -------------------- CONSTRUCTORS --------------------

    public LicenseDto() {
        localizedNames = new ArrayList<>();
    }

    public LicenseDto(Long id, String name, String url, LicenseIconDto icon, boolean active,
                      Long position, List<LocaleTextDto> localizedNames, String spdxFullName,
                      String spdxIdentifier, String spdxUrl, String spdxOtherWebPage) {
        this.id = id;
        this.name = name;
        this.url = url;
        this.icon = icon;
        this.active = active;
        this.position = position;
        this.localizedNames = localizedNames;
        this.spdxFullName = spdxFullName;
        this.spdxIdentifier = spdxIdentifier;
        this.spdxUrl = spdxUrl;
        this.spdxOtherWebPage = spdxOtherWebPage;
        
    }

    // -------------------- GETTERS --------------------

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getUrl() {
        return url;
    }

    public LicenseIconDto getIcon() {
        return icon;
    }

    public boolean isActive() {
        return active;
    }

    public Long getPosition() {
        return position;
    }

    public List<LocaleTextDto> getLocalizedNames() {
        return localizedNames;
    }
    
    public String getSpdxFullName() {
        return spdxFullName;
    }

    public String getSpdxIdentifier() {
        return spdxIdentifier;
    }

    public String getSpdxUrl() {
        return spdxUrl;
    }

    public String getSpdxOtherWebPage() {
        return spdxOtherWebPage;
    }

    // -------------------- SETTERS --------------------

    public void setActive(boolean active) {
        this.active = active;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public void setIcon(LicenseIconDto icon) {
        this.icon = icon;
    }

    public void setPosition(Long position) {
        this.position = position;
    }

    public void setLocalizedNames(List<LocaleTextDto> localizedNames) {
        this.localizedNames = localizedNames;
    }
    
    public void setSpdxFullName(String spdxFullName) {
        this.spdxFullName = spdxFullName;
    }

    public void setSpdxIdentifier(String spdxIdentifier) {
        this.spdxIdentifier = spdxIdentifier;
    }

    public void setSpdxUrl(String spdxUrl) {
        this.spdxUrl = spdxUrl;
    }

    public void setSpdxOtherWebPage(String spdxOtherWebPage) {
        this.spdxOtherWebPage = spdxOtherWebPage;
    }

}
