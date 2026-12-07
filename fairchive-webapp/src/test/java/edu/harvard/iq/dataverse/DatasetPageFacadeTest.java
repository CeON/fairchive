package edu.harvard.iq.dataverse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import edu.harvard.iq.dataverse.dataset.DatasetService;
import edu.harvard.iq.dataverse.dataset.difference.DatasetFileTermDifferenceItem;
import edu.harvard.iq.dataverse.dataset.difference.LicenseDifferenceFinder;
import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.persistence.GlobalId;
import edu.harvard.iq.dataverse.persistence.datafile.DataFile;
import edu.harvard.iq.dataverse.persistence.datafile.FileMetadata;
import edu.harvard.iq.dataverse.persistence.datafile.license.FileTermsOfUse;
import edu.harvard.iq.dataverse.persistence.datafile.license.License;
import edu.harvard.iq.dataverse.persistence.datafile.license.TermsOfUseRepository;
import edu.harvard.iq.dataverse.persistence.dataset.Dataset;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersion;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersionRepository;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;
import edu.harvard.iq.dataverse.persistence.group.IPv4Address;
import edu.harvard.iq.dataverse.persistence.user.AuthenticatedUser;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DatasetPageFacadeTest {

    @Mock
    private DatasetVersionRepository dsvRepository;

    @Mock
    private LicenseDifferenceFinder licenseDifferenceFinder;
    
    @Mock
    private DataFileServiceBean dataFileService;
    
    @Mock
    private TermsOfUseRepository termsOfUseRepository;

    @Mock
    private DatasetService datasetService;

    @Mock
    private DataverseDao dataverseDao;

    @InjectMocks
    private DatasetPageFacade datasetPageFacade;

    @Test
    void isLatestDatasetWithAnyFilesIncluded() {
        //given
        Long dsvId = 1L;
        DatasetVersion datasetVersion = new DatasetVersion();


        //when
        Mockito.when(dsvRepository.findById(dsvId)).thenReturn(Optional.of(datasetVersion));

        boolean latestDatasetWithAnyFilesIncluded = datasetPageFacade.isLatestDatasetWithAnyFilesIncluded(dsvId);

        //then
        assertThat(latestDatasetWithAnyFilesIncluded).isFalse();
    }

    @Test
    void isLatestDatasetWithAnyFilesIncluded_WithFiles() {
        //given
        Long dsvId = 1L;
        DatasetVersion datasetVersion = new DatasetVersion();
        datasetVersion.addFileMetadata(new FileMetadata());

        //when
        Mockito.when(dsvRepository.findById(dsvId)).thenReturn(Optional.of(datasetVersion));

        boolean latestDatasetWithAnyFilesIncluded = datasetPageFacade.isLatestDatasetWithAnyFilesIncluded(dsvId);

        //then
        assertThat(latestDatasetWithAnyFilesIncluded).isTrue();
    }

    @Test
    void loadFilesTermDiffs() {
        //given
        Long dsvId = 1L;
        Long secondDsvId = 2L;

        //when
        Mockito.when(dsvRepository.findById(dsvId)).thenReturn(Optional.of(new DatasetVersion()));
        Mockito.when(dsvRepository.findById(secondDsvId)).thenReturn(Optional.of(new DatasetVersion()));
        Mockito.when(licenseDifferenceFinder.getLicenseDifference(Mockito.any(), Mockito.any())).thenReturn(new ArrayList<>());

        List<DatasetFileTermDifferenceItem> datasetFileTermDifferenceItems = datasetPageFacade.loadFilesTermDiffs(dsvId, secondDsvId);

        //then
        assertThat(datasetFileTermDifferenceItems).isEmpty();
    }

    @Test
    void isSameTermsOfUseForAllFiles() {
        //given
        Long dsvId = 1L;

        //when
        Mockito.when(dsvRepository.findById(dsvId)).thenReturn(Optional.of(new DatasetVersion()));

        boolean sameTermsOfUseForAllFiles = datasetPageFacade.isSameTermsOfUseForAllFiles(dsvId);

        //then
        assertThat(sameTermsOfUseForAllFiles).isTrue();
    }

    @Test
    void isSameTermsOfUseForAllFiles_WithFiles() {
        //given
        Long dsvId = 1L;
        DatasetVersion dsv = new DatasetVersion();
        FileMetadata fileMetadata = new FileMetadata();
        fileMetadata.setTermsOfUse(new FileTermsOfUse());
        dsv.addFileMetadata(fileMetadata);


        //when
        Mockito.when(dsvRepository.findById(dsvId)).thenReturn(Optional.of(dsv));
        Mockito.when(dataFileService.isSameTermsOfUse(Mockito.any(), Mockito.any())).thenReturn(true);

        boolean sameTermsOfUseForAllFiles = datasetPageFacade.isSameTermsOfUseForAllFiles(dsvId);

        //then
        assertThat(sameTermsOfUseForAllFiles).isTrue();
    }

    @Test
    void getTermsOfUseOfFirstFile() {
        //given
        Long dsvId = 1L;

        //when
        Mockito.when(termsOfUseRepository.retrieveFirstFileTermsOfUse(Mockito.any())).thenReturn(Optional.of(new FileTermsOfUse()));

        Optional<FileTermsOfUse> termsOfUseOfFirstFile = datasetPageFacade.getTermsOfUseOfFirstFile(dsvId);

        //then
        assertThat(termsOfUseOfFirstFile).isPresent();

    }

    @Test
    void retrieveDataset() {
        //given
        Long dsId = 1L;
        Dataset dataset = new Dataset();
        dataset.setId(1L);

        //when
        Mockito.when(datasetService.find(dsId)).thenReturn(dataset);
        Dataset foundDataset = datasetPageFacade.retrieveDataset(dsId);

        //then
        assertThat(foundDataset.getId()).isEqualTo(dsId);
    }

    @Test
    void findByGlobalId() {
        //given
        String globalId = "doi:10.5072/FK2/BYM3IW";
        Dataset dataset = new Dataset();
        dataset.setGlobalId(new GlobalId(globalId));

        //when
        Mockito.when(datasetService.findByGlobalId(globalId)).thenReturn(dataset);
        Dataset foundDataset = datasetPageFacade.findByGlobalId(globalId);

        //then
        assertThat(foundDataset.getGlobalId().toString()).isEqualTo(globalId);
    }

    @Test
    void filterDataversesForLinking() {
        //given
        String query = "test";
        DataverseRequest dataverseRequest = new DataverseRequest(new AuthenticatedUser(), new IPv4Address(1));
        Dataset dataset = new Dataset();

        //when
        Mockito.when(dataverseDao.filterDataversesForLinking(Mockito.any(), Mockito.any(), Mockito.any())).thenReturn(new ArrayList<>());
        List<Dataverse> foundDataverses = datasetPageFacade.filterDataversesForLinking(query, dataverseRequest, dataset);

        //then
        assertThat(foundDataverses).isEmpty();
    }

    @Test
    void assignDatasetThumbnailByNativeQuery() {
        //given
        Dataset dataset = new Dataset();
        DataFile file = new DataFile();

        //when
        datasetPageFacade.assignDatasetThumbnailByNativeQuery(dataset, file);

        //then
        Mockito.verify(datasetService, Mockito.times(1)).assignDatasetThumbnailByNativeQuery(dataset, file);
    }

    @Test
    void isMinorUpdate() {
        //given
        DatasetVersion datasetVersion = new DatasetVersion();
        datasetVersion.setVersionState(DatasetVersion.VersionState.RELEASED);

        Dataset dataset = new Dataset();
        dataset.getVersions().add(datasetVersion);
        datasetVersion.setDataset(dataset);

        //when
        Mockito.when(dsvRepository.findById(Mockito.any())).thenReturn(Optional.of(datasetVersion));

        boolean isMinorUpdate = datasetPageFacade.isMinorUpdate(1L);

        //then
        assertThat(isMinorUpdate).isTrue();

    }

    @Test
    void getFileSize() {
        //given
        DatasetVersion datasetVersion = new DatasetVersion();
        datasetVersion.addFileMetadata(new FileMetadata());

        //when
        when(dsvRepository.findById(any())).thenReturn(Optional.of(datasetVersion));

        int fileSize = datasetPageFacade.getFileSize(1L);

        //then
        assertThat(fileSize).isEqualTo(1);
    }
    
    @Test
    void getDcRightsSingleMetadataTest() {
        // given
        DatasetVersion datasetVersion = mock(DatasetVersion.class);
        FileMetadata m1 = mock(FileMetadata.class);
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(false);
        License l1 = new License();
        l1.setName("name1");
        l1.setUrl("url1");
        l1.setSpdxUrl("spdx-url1");
        l1.setSpdxOtherWebPage("spdx-other-page");
        ftu1.setLicense(l1);

        // when
        when(m1.getTermsOfUse()).thenReturn(ftu1);
        when(datasetVersion.getFileMetadatas()).thenReturn(Arrays.asList(m1));
        Mockito.when(dsvRepository.findById(1L)).thenReturn(Optional.of(datasetVersion));

        // then
        List<String> rights = datasetPageFacade.getDCRights(1L);
        assertThat(rights).contains("spdx-other-page");

        // given
        l1.setSpdxOtherWebPage("");

        // then
        rights = datasetPageFacade.getDCRights(1L);
        assertThat(rights).contains("spdx-url1");

        // given
        l1.setSpdxUrl("");

        // then
        rights = datasetPageFacade.getDCRights(1L);
        assertThat(rights).contains("url1");

        // given
        l1.setUrl("");

        // then
        rights = datasetPageFacade.getDCRights(1L);
        assertThat(rights).contains("name1");

        // given
        ftu1.setLicense(null);
        ftu1.setAllRightsReserved(true);

        // then
        rights = datasetPageFacade.getDCRights(1L);
        assertThat(rights).contains("All rights reserved");
    }

    @Test
    void getDcRightsMultipleMetadataTest() {
        // given
        DatasetVersion datasetVersion = mock(DatasetVersion.class);
        FileMetadata m1 = mock(FileMetadata.class);
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(false);
        License l1 = new License();
        l1.setName("name1");
        l1.setUrl("url1");
        l1.setSpdxUrl("spdx-url1");
        l1.setSpdxOtherWebPage("spdx-other-page1");
        ftu1.setLicense(l1);
        when(m1.getTermsOfUse()).thenReturn(ftu1);

        FileMetadata m2 = mock(FileMetadata.class);
        FileTermsOfUse ftu2 = new FileTermsOfUse();
        ftu2.setAllRightsReserved(false);
        License l2 = new License();
        l2.setName("name1");
        l2.setUrl("url1");
        l2.setSpdxUrl("spdx-url1");
        l2.setSpdxOtherWebPage("spdx-other-page1");
        ftu2.setLicense(l1);
        when(m2.getTermsOfUse()).thenReturn(ftu2);

        FileMetadata m3 = mock(FileMetadata.class);
        FileTermsOfUse ftu3 = new FileTermsOfUse();
        ftu3.setAllRightsReserved(false);
        License l3 = new License();
        l3.setName("name2");
        l3.setUrl("url2");
        l3.setSpdxUrl("spdx-url2");
        l3.setSpdxOtherWebPage("spdx-other-page2");
        ftu3.setLicense(l3);
        when(m3.getTermsOfUse()).thenReturn(ftu3);

        FileMetadata m4 = mock(FileMetadata.class);
        FileTermsOfUse ftu4 = new FileTermsOfUse();
        ftu4.setAllRightsReserved(true);
        when(m4.getTermsOfUse()).thenReturn(ftu4);

        // when
        when(datasetVersion.getFileMetadatas()).thenReturn(Arrays.asList(m1, m2, m3, m4));
        Mockito.when(dsvRepository.findById(1L)).thenReturn(Optional.of(datasetVersion));

        // then
        List<String> rights = datasetPageFacade.getDCRights(1L);
        assertThat(rights).containsExactly("spdx-other-page1", "spdx-other-page2", "All rights reserved");
    }

    @Test
    void getDcTermsLicensesSingleMetadataTest() {
        // given
        DatasetVersion datasetVersion = mock(DatasetVersion.class);
        FileMetadata m1 = mock(FileMetadata.class);
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(false);
        License l1 = new License();
        l1.setName("name1");
        l1.setUrl("url1");
        l1.setSpdxUrl("spdx-url1");
        l1.setSpdxOtherWebPage("spdx-other-page");
        ftu1.setLicense(l1);

        // when
        when(m1.getTermsOfUse()).thenReturn(ftu1);
        when(datasetVersion.getFileMetadatas()).thenReturn(Arrays.asList(m1));
        Mockito.when(dsvRepository.findById(1L)).thenReturn(Optional.of(datasetVersion));

        // then
        List<String> rights = datasetPageFacade.getDCTermsLicenses(1L);
        assertThat(rights).contains("spdx-other-page");

        // given
        l1.setSpdxOtherWebPage("");

        // then
        rights = datasetPageFacade.getDCTermsLicenses(1L);
        assertThat(rights).contains("spdx-url1");

        // given
        l1.setSpdxUrl("");

        // then
        rights = datasetPageFacade.getDCTermsLicenses(1L);
        assertThat(rights).contains("url1");

        // given
        l1.setUrl("");

        // then
        rights = datasetPageFacade.getDCTermsLicenses(1L);
        assertThat(rights).isEmpty();;

        // given
        ftu1.setLicense(null);
        ftu1.setAllRightsReserved(true);

        // then
        rights = datasetPageFacade.getDCTermsLicenses(1L);
        assertThat(rights).isEmpty();
    }

    @Test
    void getDcTermsLicensesMultipleMetadataTest() {
        // given
        DatasetVersion datasetVersion = mock(DatasetVersion.class);
        FileMetadata m1 = mock(FileMetadata.class);
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(false);
        License l1 = new License();
        l1.setName("name1");
        l1.setUrl("url1");
        l1.setSpdxUrl("spdx-url1");
        l1.setSpdxOtherWebPage("spdx-other-page1");
        ftu1.setLicense(l1);
        when(m1.getTermsOfUse()).thenReturn(ftu1);

        FileMetadata m2 = mock(FileMetadata.class);
        FileTermsOfUse ftu2 = new FileTermsOfUse();
        ftu2.setAllRightsReserved(false);
        License l2 = new License();
        l2.setName("name1");
        l2.setUrl("url1");
        l2.setSpdxUrl("spdx-url1");
        l2.setSpdxOtherWebPage("spdx-other-page1");
        ftu2.setLicense(l1);
        when(m2.getTermsOfUse()).thenReturn(ftu2);

        FileMetadata m3 = mock(FileMetadata.class);
        FileTermsOfUse ftu3 = new FileTermsOfUse();
        ftu3.setAllRightsReserved(false);
        License l3 = new License();
        l3.setName("name2");
        l3.setUrl("url2");
        l3.setSpdxUrl("spdx-url2");
        l3.setSpdxOtherWebPage("spdx-other-page2");
        ftu3.setLicense(l3);
        when(m3.getTermsOfUse()).thenReturn(ftu3);

        FileMetadata m4 = mock(FileMetadata.class);
        FileTermsOfUse ftu4 = new FileTermsOfUse();
        ftu4.setAllRightsReserved(true);
        when(m4.getTermsOfUse()).thenReturn(ftu4);

        // when
        when(datasetVersion.getFileMetadatas()).thenReturn(Arrays.asList(m1, m2, m3, m4));
        Mockito.when(dsvRepository.findById(1L)).thenReturn(Optional.of(datasetVersion));

        // then
        List<String> rights = datasetPageFacade.getDCTermsLicenses(1L);
        assertThat(rights).containsExactly("spdx-other-page1", "spdx-other-page2");
    }

    @Test
    void getDcAccessRightsPartiallyRestrictedTest() {
        // given
        DatasetVersion datasetVersion = mock(DatasetVersion.class);
        FileMetadata m1 = mock(FileMetadata.class);
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(false);
        License l1 = new License();
        l1.setName("name1");
        l1.setUrl("url1");
        l1.setSpdxUrl("spdx-url1");
        l1.setSpdxOtherWebPage("spdx-other-page1");
        ftu1.setLicense(l1);
        when(m1.getTermsOfUse()).thenReturn(ftu1);

        FileMetadata m2 = mock(FileMetadata.class);
        FileTermsOfUse ftu2 = new FileTermsOfUse();
        ftu2.setAllRightsReserved(false);
        License l2 = new License();
        l2.setName("name1");
        l2.setUrl("url1");
        l2.setSpdxUrl("spdx-url1");
        l2.setSpdxOtherWebPage("spdx-other-page1");
        ftu2.setLicense(l1);
        when(m2.getTermsOfUse()).thenReturn(ftu2);

        FileMetadata m3 = mock(FileMetadata.class);
        FileTermsOfUse ftu3 = new FileTermsOfUse();
        ftu3.setAllRightsReserved(false);
        License l3 = new License();
        l3.setName("name2");
        l3.setUrl("url2");
        l3.setSpdxUrl("spdx-url2");
        l3.setSpdxOtherWebPage("spdx-other-page2");
        ftu3.setLicense(l3);
        when(m3.getTermsOfUse()).thenReturn(ftu3);

        FileMetadata m4 = mock(FileMetadata.class);
        FileTermsOfUse ftu4 = new FileTermsOfUse();
        ftu4.setAllRightsReserved(true);
        when(m4.getTermsOfUse()).thenReturn(ftu4);

        // when
        when(datasetVersion.getFileMetadatas()).thenReturn(Arrays.asList(m1, m2, m3, m4));
        Mockito.when(dsvRepository.findById(1L)).thenReturn(Optional.of(datasetVersion));

        // then
        String accessRights = datasetPageFacade.getDCTermsAccessRights(1L);
        assertThat(accessRights).isEqualTo("partially resctricted");
    }
 
    @Test
    void getDcAccessRightsOpenTest() {
        // given
        DatasetVersion datasetVersion = mock(DatasetVersion.class);
        FileMetadata m1 = mock(FileMetadata.class);
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(false);
        License l1 = new License();
        l1.setName("name1");
        l1.setUrl("url1");
        l1.setSpdxUrl("spdx-url1");
        l1.setSpdxOtherWebPage("spdx-other-page1");
        ftu1.setLicense(l1);
        when(m1.getTermsOfUse()).thenReturn(ftu1);

        FileMetadata m2 = mock(FileMetadata.class);
        FileTermsOfUse ftu2 = new FileTermsOfUse();
        ftu2.setAllRightsReserved(false);
        License l2 = new License();
        l2.setName("name1");
        l2.setUrl("url1");
        l2.setSpdxUrl("spdx-url1");
        l2.setSpdxOtherWebPage("spdx-other-page1");
        ftu2.setLicense(l1);
        when(m2.getTermsOfUse()).thenReturn(ftu2);

        FileMetadata m3 = mock(FileMetadata.class);
        FileTermsOfUse ftu3 = new FileTermsOfUse();
        ftu3.setAllRightsReserved(false);
        License l3 = new License();
        l3.setName("name2");
        l3.setUrl("url2");
        l3.setSpdxUrl("spdx-url2");
        l3.setSpdxOtherWebPage("spdx-other-page2");
        ftu3.setLicense(l3);
        when(m3.getTermsOfUse()).thenReturn(ftu3);

        // when
        when(datasetVersion.getFileMetadatas()).thenReturn(Arrays.asList(m1, m2, m3));
        Mockito.when(dsvRepository.findById(1L)).thenReturn(Optional.of(datasetVersion));

        // then
        String accessRights = datasetPageFacade.getDCTermsAccessRights(1L);
        assertThat(accessRights).isEqualTo("open");
    }

    @Test
    void getDcAccessRightsRestrictedTest() {
        // given
        DatasetVersion datasetVersion = mock(DatasetVersion.class);
        FileMetadata m1 = mock(FileMetadata.class);
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(true);
        when(m1.getTermsOfUse()).thenReturn(ftu1);

        FileMetadata m2 = mock(FileMetadata.class);
        FileTermsOfUse ftu2 = new FileTermsOfUse();
        ftu2.setAllRightsReserved(true);
        when(m2.getTermsOfUse()).thenReturn(ftu2);

        // when
        when(datasetVersion.getFileMetadatas()).thenReturn(Arrays.asList(m1, m2));
        Mockito.when(dsvRepository.findById(1L)).thenReturn(Optional.of(datasetVersion));

        // then
        String accessRights = datasetPageFacade.getDCTermsAccessRights(1L);
        assertThat(accessRights).isEqualTo("resctricted");
    }
}