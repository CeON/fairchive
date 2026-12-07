package edu.harvard.iq.dataverse;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import javax.ejb.Stateless;
import javax.inject.Inject;

import org.apache.commons.lang3.StringUtils;

import edu.harvard.iq.dataverse.dataset.DatasetService;
import edu.harvard.iq.dataverse.dataset.difference.DatasetFileTermDifferenceItem;
import edu.harvard.iq.dataverse.dataset.difference.LicenseDifferenceFinder;
import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.persistence.datafile.DataFile;
import edu.harvard.iq.dataverse.persistence.datafile.FileMetadata;
import edu.harvard.iq.dataverse.persistence.datafile.license.FileTermsOfUse;
import edu.harvard.iq.dataverse.persistence.datafile.license.License;
import edu.harvard.iq.dataverse.persistence.datafile.license.TermsOfUseRepository;
import edu.harvard.iq.dataverse.persistence.dataset.Dataset;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersion;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersionRepository;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;

/**
 * Class which is designed as a workaround for memory problems with keeping ViewScoped beans and all it's data in memory.
 */
@Stateless
public class DatasetPageFacade {

    private static final String ACCESS_RIGTHS_RESTRICTED = "resctricted";
    private static final String ACCESS_RIGTHS_PARTALLY_RESTRICTED = "partially resctricted";
    private static final String ACCESS_RIGTHS_OPEN = "open";

    private DatasetVersionRepository dsvRepository;
    private LicenseDifferenceFinder licenseDifferenceFinder;
    private DataFileServiceBean dataFileService;
    private TermsOfUseRepository termsOfUseRepository;
    private DatasetService datasetService;
    private DataverseDao dataverseDao;
    private DatasetVersionRepository datasetVersionRepository;

    public DatasetPageFacade() {
    }

    @Inject
    public DatasetPageFacade(DatasetVersionRepository dsvRepository, 
                             LicenseDifferenceFinder licenseDifferenceFinder,
                             DataFileServiceBean dataFileService, 
                             TermsOfUseRepository termsOfUseRepository,
                             DatasetService datasetService, 
                             DataverseDao dataverseDao, 
                             DatasetVersionRepository datasetVersionRepository) {
        this.dsvRepository = dsvRepository;
        this.licenseDifferenceFinder = licenseDifferenceFinder;
        this.dataFileService = dataFileService;
        this.termsOfUseRepository = termsOfUseRepository;
        this.datasetService = datasetService;
        this.dataverseDao = dataverseDao;
        this.datasetVersionRepository = datasetVersionRepository;
    }

    public boolean isLatestDatasetWithAnyFilesIncluded(Long datasetVersionId) {
        Optional<DatasetVersion> dsv = dsvRepository.findById(datasetVersionId);

        DatasetVersion datasetVersion = dsv.orElseThrow(() -> new IllegalStateException("Provided dataset version id couldn't be found id: " + datasetVersionId));

        return !datasetVersion.getFileMetadatas().isEmpty();
    }

    public List<DatasetFileTermDifferenceItem> loadFilesTermDiffs(Long workingDatasetVersionId, Long releasedDatasetVersionId) {
        DatasetVersion workingVersion = dsvRepository.findById(workingDatasetVersionId)
                                                     .orElseThrow(() -> new IllegalStateException("Provided dataset version id couldn't be found id: " + workingDatasetVersionId));

        DatasetVersion releasedVersion = dsvRepository.findById(releasedDatasetVersionId)
                                                     .orElseThrow(() -> new IllegalStateException("Provided dataset version id couldn't be found id: " + releasedDatasetVersionId));

        return licenseDifferenceFinder.getLicenseDifference(workingVersion.getFileMetadatas(), releasedVersion.getFileMetadatas());
    }

    public boolean isSameTermsOfUseForAllFiles(Long datasetVersionId) {
        DatasetVersion dsv = dsvRepository.findById(datasetVersionId)
                                                     .orElseThrow(() -> new IllegalStateException("Provided dataset version id couldn't be found id: " + datasetVersionId));

        if (dsv.getFileMetadatas().isEmpty()) {
            return true;
        }
        FileTermsOfUse firstTermsOfUse = dsv.getFileMetadatas().get(0).getTermsOfUse();

        for (FileMetadata fileMetadata : dsv.getFileMetadatas()) {
            if (!dataFileService.isSameTermsOfUse(firstTermsOfUse, fileMetadata.getTermsOfUse())) {
                return false;
            }
        }

        return true;
    }

    public boolean isMinorUpdate(Long datasetVersionId) {
        DatasetVersion dsv = dsvRepository.findById(datasetVersionId)
                                          .orElseThrow(() -> new IllegalStateException("Provided dataset version id couldn't be found id: " + datasetVersionId));

        return dsv.isMinorUpdate();
    }

    public Optional<FileTermsOfUse> getTermsOfUseOfFirstFile(Long datasetVersionId) {
        return termsOfUseRepository.retrieveFirstFileTermsOfUse(datasetVersionId);
    }

    public Dataset retrieveDataset(Long datasetId) {
        return datasetService.find(datasetId);
    }

    public Dataset findByGlobalId(String globalId) {
        return datasetService.findByGlobalId(globalId);
    }

    public List<Dataverse> filterDataversesForLinking(String query, DataverseRequest dataverseRequest, Dataset dataset) {
        return dataverseDao.filterDataversesForLinking(query, dataverseRequest, dataset);
    }

    public void assignDatasetThumbnailByNativeQuery(Dataset dataset, DataFile datafile) {
        datasetService.assignDatasetThumbnailByNativeQuery(dataset, datafile);
    }

    public int getFileSize(Long dsvId) {
        return datasetVersionRepository.findById(dsvId)
                                .orElseThrow(() -> new IllegalStateException("Provided dataset version id couldn't be found id: " + dsvId))
                                .getFileMetadatas().size();
    }
    
    public List<String> getDCRights(Long datasetVersionId) {
    	DatasetVersion dsv = dsvRepository.findById(datasetVersionId)
                .orElseThrow(() -> new IllegalStateException("Provided dataset version id couldn't be found id: " + datasetVersionId));
        List<String> rights = new ArrayList<>();
        List<FileMetadata> filesMetadatas = dsv.getFileMetadatas();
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

    public List<String> getDCTermsLicenses(Long datasetVersionId) {
    	DatasetVersion dsv = dsvRepository.findById(datasetVersionId)
                .orElseThrow(() -> new IllegalStateException("Provided dataset version id couldn't be found id: " + datasetVersionId));        List<String> rights = new ArrayList<>();
        List<FileMetadata> filesMetadatas = dsv.getFileMetadatas();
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

    public String getDCTermsAccessRights(Long datasetVersionId) {
    	DatasetVersion dsv = dsvRepository.findById(datasetVersionId)
                .orElseThrow(() -> new IllegalStateException("Provided dataset version id couldn't be found id: " + datasetVersionId));        String rights = "";
        List<FileMetadata> filesMetadatas = dsv.getFileMetadatas();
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
