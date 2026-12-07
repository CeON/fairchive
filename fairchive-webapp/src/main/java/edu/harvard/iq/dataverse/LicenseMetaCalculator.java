package edu.harvard.iq.dataverse;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;

import edu.harvard.iq.dataverse.persistence.datafile.FileMetadata;
import edu.harvard.iq.dataverse.persistence.datafile.license.FileTermsOfUse;
import edu.harvard.iq.dataverse.persistence.datafile.license.License;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersion;

public class LicenseMetaCalculator {

    private static final String ACCESS_RIGTHS_RESTRICTED = "resctricted";
    private static final String ACCESS_RIGTHS_PARTALLY_RESTRICTED = "partially resctricted";
    private static final String ACCESS_RIGTHS_OPEN = "open";


    public static List<String> getDCRights(DatasetVersion workingVersion) {

        List<String> rights = new ArrayList<>();
        List<FileMetadata> filesMetadatas = workingVersion.getFileMetadatas();
        filesMetadatas.forEach(fileMetadata -> {
            if (fileMetadata.getTermsOfUse().getTermsOfUseType().equals(FileTermsOfUse.TermsOfUseType.ALL_RIGHTS_RESERVED)) {
                rights.add(fileMetadata.getTermsOfUse().getDisplayText());
            } else if (!fileMetadata.getTermsOfUse().getTermsOfUseType().equals(FileTermsOfUse.TermsOfUseType.RESTRICTED)) {
                License license = fileMetadata.getTermsOfUse().getLicense();
                if (StringUtils.isNotEmpty(license.getSpdxOtherWebPage())) {
                    rights.add(license.getSpdxOtherWebPage());
                } else if (StringUtils.isNotEmpty(license.getSpdxUrl())) {
                    rights.add(license.getSpdxUrl());
                }  else if (StringUtils.isNotEmpty(license.getUrl())) {
                    rights.add(license.getUrl());
                } else if (StringUtils.isNotEmpty(license.getName())) {
                    rights.add(license.getName());
                } 
            }
        });
        return rights.stream().distinct().collect(Collectors.toList());
    }

    public static List<String> getDCTermsLicenses(DatasetVersion workingVersion) {
        List<String> rights = new ArrayList<>();
        List<FileMetadata> filesMetadatas = workingVersion.getFileMetadatas();
        filesMetadatas.forEach(fileMetadata -> {
            if (!fileMetadata.getTermsOfUse().getTermsOfUseType().equals(FileTermsOfUse.TermsOfUseType.ALL_RIGHTS_RESERVED)
                    && !fileMetadata.getTermsOfUse().getTermsOfUseType().equals(FileTermsOfUse.TermsOfUseType.RESTRICTED)) {
                License license = fileMetadata.getTermsOfUse().getLicense();
                if (StringUtils.isNotEmpty(license.getSpdxOtherWebPage())) {
                    rights.add(license.getSpdxOtherWebPage());
                } else if (StringUtils.isNotEmpty(license.getSpdxUrl())) {
                    rights.add(license.getSpdxUrl());
                } else if (StringUtils.isNotEmpty(license.getUrl())) {
                    rights.add(license.getUrl());
                } 
            }
        });
        return rights.stream().distinct().collect(Collectors.toList());
    }

    public static String getDCTermsAccessRights(DatasetVersion workingVersion) {
        String rights = "";
        List<FileMetadata> filesMetadatas = workingVersion.getFileMetadatas();
        for (FileMetadata fileMetadata:filesMetadatas) {
            if (fileMetadata.getTermsOfUse().getTermsOfUseType().equals(FileTermsOfUse.TermsOfUseType.LICENSE_BASED) && StringUtils.isEmpty(rights)) {
                rights = ACCESS_RIGTHS_OPEN;
            } else if (fileMetadata.getTermsOfUse().getTermsOfUseType().equals(FileTermsOfUse.TermsOfUseType.LICENSE_BASED) && "restricted".equals(rights)) {
                rights = ACCESS_RIGTHS_PARTALLY_RESTRICTED;
            } else if (fileMetadata.getTermsOfUse().getTermsOfUseType().equals(FileTermsOfUse.TermsOfUseType.ALL_RIGHTS_RESERVED) && StringUtils.isEmpty(rights)) {
                rights = ACCESS_RIGTHS_RESTRICTED;
                }
            else if (fileMetadata.getTermsOfUse().getTermsOfUseType().equals(FileTermsOfUse.TermsOfUseType.ALL_RIGHTS_RESERVED) && "open".equals(rights)) {
                rights = ACCESS_RIGTHS_PARTALLY_RESTRICTED;
            }
        }
        return rights;
    }

}

