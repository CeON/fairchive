package edu.harvard.iq.dataverse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import edu.harvard.iq.dataverse.persistence.datafile.FileMetadata;
import edu.harvard.iq.dataverse.persistence.datafile.license.FileTermsOfUse;
import edu.harvard.iq.dataverse.persistence.datafile.license.License;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersion;

@ExtendWith(MockitoExtension.class)
class LicenseMetaCalculatorTest {

    @Mock
    private DatasetVersion datasetVersion;

    @Test
    void getDcRightsSingleMetadataTest() {
        // given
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

        // then
        List<String> rights = LicenseMetaCalculator.getDCRights(datasetVersion);
        assertThat(rights).contains("spdx-other-page");

        // given
        l1.setSpdxOtherWebPage("");

        // then
        rights = LicenseMetaCalculator.getDCRights(datasetVersion);
        assertThat(rights).contains("spdx-url1");

        // given
        l1.setSpdxUrl("");

        // then
        rights = LicenseMetaCalculator.getDCRights(datasetVersion);
        assertThat(rights).contains("url1");

        // given
        l1.setUrl("");

        // then
        rights = LicenseMetaCalculator.getDCRights(datasetVersion);
        assertThat(rights).contains("name1");

        // given
        ftu1.setLicense(null);
        ftu1.setAllRightsReserved(true);

        // then
        rights = LicenseMetaCalculator.getDCRights(datasetVersion);
        assertThat(rights).contains("All rights reserved");
    }

    @Test
    void getDcRightsMultipleMetadataTest() {
        // given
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

        // then
        List<String> rights = LicenseMetaCalculator.getDCRights(datasetVersion);
        assertThat(rights).containsExactly("spdx-other-page1", "spdx-other-page2", "All rights reserved");
    }

    @Test
    void getDcTermsLicensesSingleMetadataTest() {
        // given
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

        // then
        List<String> rights = LicenseMetaCalculator.getDCTermsLicenses(datasetVersion);
        assertThat(rights).contains("spdx-other-page");

        // given
        l1.setSpdxOtherWebPage("");

        // then
        rights = LicenseMetaCalculator.getDCTermsLicenses(datasetVersion);
        assertThat(rights).contains("spdx-url1");

        // given
        l1.setSpdxUrl("");

        // then
        rights = LicenseMetaCalculator.getDCTermsLicenses(datasetVersion);
        assertThat(rights).contains("url1");

        // given
        l1.setUrl("");

        // then
        rights = LicenseMetaCalculator.getDCTermsLicenses(datasetVersion);
        assertThat(rights).isEmpty();;

        // given
        ftu1.setLicense(null);
        ftu1.setAllRightsReserved(true);

        // then
        rights = LicenseMetaCalculator.getDCTermsLicenses(datasetVersion);
        assertThat(rights).isEmpty();
    }

    @Test
    void getDcTermsLicensesMultipleMetadataTest() {
        // given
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

        // then
        List<String> rights = LicenseMetaCalculator.getDCTermsLicenses(datasetVersion);
        assertThat(rights).containsExactly("spdx-other-page1", "spdx-other-page2");
    }

    @Test
    void getDcAccessRightsPartiallyRestrictedTest() {
        // given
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

        // then
        String accessRights = LicenseMetaCalculator.getDCTermsAccessRights(datasetVersion);
        assertThat(accessRights).isEqualTo("partially resctricted");
    }
 
    @Test
    void getDcAccessRightsOpenTest() {
        // given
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

        // then
        String accessRights = LicenseMetaCalculator.getDCTermsAccessRights(datasetVersion);
        assertThat(accessRights).isEqualTo("open");
    }

    @Test
    void getDcAccessRightsRestrictedTest() {
        // given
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

        // then
        String accessRights = LicenseMetaCalculator.getDCTermsAccessRights(datasetVersion);
        assertThat(accessRights).isEqualTo("resctricted");
    }
}