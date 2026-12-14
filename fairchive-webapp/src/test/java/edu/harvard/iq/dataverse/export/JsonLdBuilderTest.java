package edu.harvard.iq.dataverse.export;

import edu.harvard.iq.dataverse.DataFileServiceBean;
import edu.harvard.iq.dataverse.common.DatasetFieldConstant;
import edu.harvard.iq.dataverse.persistence.datafile.DataFile;
import edu.harvard.iq.dataverse.persistence.datafile.FileMetadata;
import edu.harvard.iq.dataverse.persistence.datafile.license.FileTermsOfUse;
import edu.harvard.iq.dataverse.persistence.datafile.license.License;
import edu.harvard.iq.dataverse.persistence.dataset.Dataset;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetField;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersion;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;
import edu.harvard.iq.dataverse.settings.SettingsServiceBean;
import edu.harvard.iq.dataverse.util.SystemConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import javax.json.Json;
import javax.json.JsonArray;
import javax.json.JsonObject;
import javax.json.JsonReader;
import java.io.StringReader;
import java.sql.Timestamp;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static edu.harvard.iq.dataverse.persistence.MocksFactory.create;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JsonLdBuilderTest {

    @InjectMocks
    private JsonLdBuilder jsonLdBuilder;

    @Mock
    private DataFileServiceBean dataFileService;

    @Mock
    private SettingsServiceBean settingsService;

    @Mock
    private SystemConfig systemConfig;

    /**
     * See also SchemaDotOrgExporterTest.java for more extensive tests.
     */

    @BeforeEach
    void beforeEach() {
        Dataverse dv = new Dataverse();
        dv.setName("RepOD");

        when(systemConfig.getDataverseSiteUrl()).thenReturn("localhost");
        when(settingsService.getValueForKey(SettingsServiceBean.Key.HideSchemaDotOrgDownloadUrls)).thenReturn("true");

        jsonLdBuilder = new JsonLdBuilder(dataFileService, settingsService, systemConfig);
    }

    // -------------------- TESTS --------------------

    @Test
    @DisplayName("Should return empty string for unpublished dataset")
    void getJsonLd__unpublished() {
        // given
        Dataset dataset = new Dataset();
        dataset.setProtocol("doi");
        dataset.setAuthority("10.5072/FK2");
        dataset.setIdentifier("LK0D1H");

        DatasetVersion datasetVersion = new DatasetVersion();
        datasetVersion.setDataset(dataset);
        datasetVersion.setVersionState(DatasetVersion.VersionState.DRAFT);

        // when
        String json = jsonLdBuilder.buildJsonLd(datasetVersion);

        // then
        assertThat(json).isEmpty();
    }

    @Test
    void testGetJsonLd() throws ParseException {
        // given
        Dataverse dataverse = new Dataverse();
        dataverse.setName("LibraScholar");

        Dataset dataset = new Dataset();
        dataset.setProtocol("doi");
        dataset.setAuthority("10.5072/FK2");
        dataset.setIdentifier("LK0D1H");
        dataset.setOwner(dataverse);

        DatasetVersion datasetVersion = new DatasetVersion();
        datasetVersion.setDataset(dataset);
        datasetVersion.setVersionState(DatasetVersion.VersionState.RELEASED);
        datasetVersion.setVersionNumber(1L);

        SimpleDateFormat dateFmt = new SimpleDateFormat("yyyyMMdd");
        Date publicationDate = dateFmt.parse("19551105");
        datasetVersion.setReleaseTime(publicationDate);
        dataset.setPublicationDate(new Timestamp(publicationDate.getTime()));

        // when
        String jsonLd = jsonLdBuilder.buildJsonLd(datasetVersion);

        // then
        JsonReader jsonReader = Json.createReader(new StringReader(jsonLd));
        JsonObject obj = jsonReader.readObject();
        assertEquals("http://schema.org", obj.getString("@context"));
        assertEquals("Dataset", obj.getString("@type"));
        assertEquals(true, obj.getBoolean("isAccessibleForFree"));
        assertEquals("https://doi.org/10.5072/FK2/LK0D1H", obj.getString("@id"));
        assertEquals("https://doi.org/10.5072/FK2/LK0D1H", obj.getString("identifier"));
        assertNull(obj.getJsonObject("license"));
        assertNull(obj.getString("schemaVersion", null));
        assertEquals("1955-11-05", obj.getString("dateModified"));
        assertEquals("1955-11-05", obj.getString("datePublished"));
        assertEquals("1", obj.getString("version"));
        assertEquals("", obj.getString("name"));
        JsonArray emptyArray = Json.createArrayBuilder().build();
        assertEquals(emptyArray, obj.getJsonArray("creator"));
        assertEquals(emptyArray, obj.getJsonArray("keywords"));
        assertEquals("Organization", obj.getJsonObject("publisher").getString("@type"));
        assertEquals("LibraScholar", obj.getJsonObject("publisher").getString("name"));
        assertEquals("Organization", obj.getJsonObject("provider").getString("@type"));
        assertEquals("LibraScholar", obj.getJsonObject("provider").getString("name"));
        assertEquals("LibraScholar", obj.getJsonObject("includedInDataCatalog").getString("name"));
    }

    @Test
    void testGetJsonLdWithSingleLicense() throws ParseException {
        // given
        Dataverse dataverse = new Dataverse();
        dataverse.setName("LibraScholar");

        Dataset dataset = new Dataset();
        dataset.setProtocol("doi");
        dataset.setAuthority("10.5072/FK2");
        dataset.setIdentifier("LK0D1H");
        dataset.setOwner(dataverse);

        DatasetVersion datasetVersion = new DatasetVersion();
        datasetVersion.setDataset(dataset);
        datasetVersion.setVersionState(DatasetVersion.VersionState.RELEASED);
        datasetVersion.setVersionNumber(1L);
        
        FileMetadata m1 = new FileMetadata();
        DataFile d1 = new DataFile();
        m1.setDataFile(d1);
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(false);
        License l1 = new License();
        l1.setId(1L);
        l1.setName("Name1");
        ftu1.setLicense(l1);
        m1.setTermsOfUse(ftu1);
        FileMetadata m2 = new FileMetadata();
        DataFile d2 = new DataFile();
        m2.setDataFile(d2);
        FileTermsOfUse ftu2 = new FileTermsOfUse();
        ftu2.setAllRightsReserved(false);
        ftu2.setLicense(l1);
        m2.setTermsOfUse(ftu2);
        
        datasetVersion.setFileMetadatas(Arrays.asList(m1, m2));

        SimpleDateFormat dateFmt = new SimpleDateFormat("yyyyMMdd");
        Date publicationDate = dateFmt.parse("19551105");
        datasetVersion.setReleaseTime(publicationDate);
        dataset.setPublicationDate(new Timestamp(publicationDate.getTime()));

        // when
        String jsonLd = jsonLdBuilder.buildJsonLd(datasetVersion);

        // then
        JsonReader jsonReader = Json.createReader(new StringReader(jsonLd));
        JsonObject obj = jsonReader.readObject();
        assertEquals("http://schema.org", obj.getString("@context"));
        assertEquals("Dataset", obj.getString("@type"));
        assertEquals(true, obj.getBoolean("isAccessibleForFree"));
        assertEquals("https://doi.org/10.5072/FK2/LK0D1H", obj.getString("@id"));
        assertEquals("https://doi.org/10.5072/FK2/LK0D1H", obj.getString("identifier"));
        assertNull(obj.getString("schemaVersion", null));
        assertEquals(obj.getJsonObject("license").getString("name"), "Name1");
        assertEquals(obj.getJsonObject("license").getString("@type"), "CreativeWork");
        assertEquals("1955-11-05", obj.getString("dateModified"));
        assertEquals("1955-11-05", obj.getString("datePublished"));
        assertEquals("1", obj.getString("version"));
        assertEquals("", obj.getString("name"));
        JsonArray emptyArray = Json.createArrayBuilder().build();
        assertEquals(emptyArray, obj.getJsonArray("creator"));
        assertEquals(emptyArray, obj.getJsonArray("keywords"));
        assertEquals("Organization", obj.getJsonObject("publisher").getString("@type"));
        assertEquals("LibraScholar", obj.getJsonObject("publisher").getString("name"));
        assertEquals("Organization", obj.getJsonObject("provider").getString("@type"));
        assertEquals("LibraScholar", obj.getJsonObject("provider").getString("name"));
        assertEquals("LibraScholar", obj.getJsonObject("includedInDataCatalog").getString("name"));
        assertThat(obj.getJsonArray("distribution").size()).isEqualTo(2);
        assertEquals(obj.getJsonArray("distribution").getJsonObject(0).getJsonObject("license").getString("name"), "Name1");
        assertEquals(obj.getJsonArray("distribution").getJsonObject(0).getJsonObject("license").getString("@type"), "CreativeWork");
        assertEquals(obj.getJsonArray("distribution").getJsonObject(1).getJsonObject("license").getString("name"), "Name1");
        assertEquals(obj.getJsonArray("distribution").getJsonObject(1).getJsonObject("license").getString("@type"), "CreativeWork");
    }

    @Test
    void testGetJsonLdWithDifferentLicenses() throws ParseException {
        // given
        Dataverse dataverse = new Dataverse();
        dataverse.setName("LibraScholar");

        Dataset dataset = new Dataset();
        dataset.setProtocol("doi");
        dataset.setAuthority("10.5072/FK2");
        dataset.setIdentifier("LK0D1H");
        dataset.setOwner(dataverse);

        DatasetVersion datasetVersion = new DatasetVersion();
        datasetVersion.setDataset(dataset);
        datasetVersion.setVersionState(DatasetVersion.VersionState.RELEASED);
        datasetVersion.setVersionNumber(1L);
        
        FileMetadata m1 = new FileMetadata();
        DataFile d1 = new DataFile();
        m1.setDataFile(d1);
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(false);
        License l1 = new License();
        l1.setId(1L);
        l1.setName("Name1");
        ftu1.setLicense(l1);
        m1.setTermsOfUse(ftu1);
        FileMetadata m2 = new FileMetadata();
        DataFile d2 = new DataFile();
        m2.setDataFile(d2);
        FileTermsOfUse ftu2 = new FileTermsOfUse();
        ftu2.setAllRightsReserved(false);
        License l2 = new License();
        l2.setId(2L);
        l2.setName("Name2");
        ftu2.setLicense(l2);
        m2.setTermsOfUse(ftu2);
        
        datasetVersion.setFileMetadatas(Arrays.asList(m1, m2));

        SimpleDateFormat dateFmt = new SimpleDateFormat("yyyyMMdd");
        Date publicationDate = dateFmt.parse("19551105");
        datasetVersion.setReleaseTime(publicationDate);
        dataset.setPublicationDate(new Timestamp(publicationDate.getTime()));

        // when
        String jsonLd = jsonLdBuilder.buildJsonLd(datasetVersion);

        // then
        JsonReader jsonReader = Json.createReader(new StringReader(jsonLd));
        JsonObject obj = jsonReader.readObject();
        assertEquals("http://schema.org", obj.getString("@context"));
        assertEquals("Dataset", obj.getString("@type"));
        assertEquals(true, obj.getBoolean("isAccessibleForFree"));
        assertEquals("https://doi.org/10.5072/FK2/LK0D1H", obj.getString("@id"));
        assertEquals("https://doi.org/10.5072/FK2/LK0D1H", obj.getString("identifier"));
        assertNull(obj.getString("schemaVersion", null));
        assertThat(obj.getJsonArray("license").size()).isEqualTo(2);
        assertEquals(obj.getJsonArray("license").getJsonObject(0).getString("name"), "Name1");
        assertEquals(obj.getJsonArray("license").getJsonObject(0).getString("@type"), "CreativeWork");
        assertEquals(obj.getJsonArray("license").getJsonObject(1).getString("name"), "Name2");
        assertEquals("1955-11-05", obj.getString("dateModified"));
        assertEquals("1955-11-05", obj.getString("datePublished"));
        assertEquals("1", obj.getString("version"));
        assertEquals("", obj.getString("name"));
        JsonArray emptyArray = Json.createArrayBuilder().build();
        assertEquals(emptyArray, obj.getJsonArray("creator"));
        assertEquals(emptyArray, obj.getJsonArray("keywords"));
        assertEquals("Organization", obj.getJsonObject("publisher").getString("@type"));
        assertEquals("LibraScholar", obj.getJsonObject("publisher").getString("name"));
        assertEquals("Organization", obj.getJsonObject("provider").getString("@type"));
        assertEquals("LibraScholar", obj.getJsonObject("provider").getString("name"));
        assertEquals("LibraScholar", obj.getJsonObject("includedInDataCatalog").getString("name"));
        assertThat(obj.getJsonArray("distribution").size()).isEqualTo(2);
        assertEquals(obj.getJsonArray("distribution").getJsonObject(0).getJsonObject("license").getString("name"), "Name1");
        assertEquals(obj.getJsonArray("distribution").getJsonObject(0).getJsonObject("license").getString("@type"), "CreativeWork");
        assertEquals(obj.getJsonArray("distribution").getJsonObject(1).getJsonObject("license").getString("name"), "Name2");
        assertEquals(obj.getJsonArray("distribution").getJsonObject(1).getJsonObject("license").getString("@type"), "CreativeWork");
    }

    @Test
    void testGetJsonLdWithEmbargoAndDifferentLicenses() throws ParseException {
        // given
        Dataverse dataverse = new Dataverse();
        dataverse.setName("LibraScholar");

        Dataset dataset = mock(Dataset.class, CALLS_REAL_METHODS);
        dataset.setProtocol("doi");
        dataset.setAuthority("10.5072/FK2");
        dataset.setIdentifier("LK0D1H");
        dataset.setOwner(dataverse);
        when(dataset.hasActiveEmbargo()).thenReturn(true);

        DatasetVersion datasetVersion = new DatasetVersion();
        datasetVersion.setDataset(dataset);
        datasetVersion.setVersionState(DatasetVersion.VersionState.RELEASED);
        datasetVersion.setVersionNumber(1L);
        
        FileMetadata m1 = new FileMetadata();
        DataFile d1 = new DataFile();
        m1.setDataFile(d1);
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(false);
        License l1 = new License();
        l1.setId(1L);
        l1.setName("Name1");
        ftu1.setLicense(l1);
        m1.setTermsOfUse(ftu1);
        FileMetadata m2 = new FileMetadata();
        DataFile d2 = new DataFile();
        m2.setDataFile(d2);
        FileTermsOfUse ftu2 = new FileTermsOfUse();
        ftu2.setAllRightsReserved(false);
        License l2 = new License();
        l2.setId(2L);
        l2.setName("Name2");
        ftu2.setLicense(l2);
        m2.setTermsOfUse(ftu2);
        
        datasetVersion.setFileMetadatas(Arrays.asList(m1, m2));

        SimpleDateFormat dateFmt = new SimpleDateFormat("yyyyMMdd");
        Date publicationDate = dateFmt.parse("19551105");
        datasetVersion.setReleaseTime(publicationDate);
        dataset.setPublicationDate(new Timestamp(publicationDate.getTime()));

        // when
        String jsonLd = jsonLdBuilder.buildJsonLd(datasetVersion);

        // then
        JsonReader jsonReader = Json.createReader(new StringReader(jsonLd));
        JsonObject obj = jsonReader.readObject();
        assertEquals("http://schema.org", obj.getString("@context"));
        assertEquals("Dataset", obj.getString("@type"));
        assertThat(obj.containsKey("isAccessibleForFree")).isFalse();
        assertEquals("https://doi.org/10.5072/FK2/LK0D1H", obj.getString("@id"));
        assertEquals("https://doi.org/10.5072/FK2/LK0D1H", obj.getString("identifier"));
        assertNull(obj.getString("schemaVersion", null));
        assertNull(obj.getJsonObject("license"));
        assertEquals("1955-11-05", obj.getString("dateModified"));
        assertEquals("1955-11-05", obj.getString("datePublished"));
        assertEquals("1", obj.getString("version"));
        assertEquals("", obj.getString("name"));
        JsonArray emptyArray = Json.createArrayBuilder().build();
        assertEquals(emptyArray, obj.getJsonArray("creator"));
        assertEquals(emptyArray, obj.getJsonArray("keywords"));
        assertEquals("Organization", obj.getJsonObject("publisher").getString("@type"));
        assertEquals("LibraScholar", obj.getJsonObject("publisher").getString("name"));
        assertEquals("Organization", obj.getJsonObject("provider").getString("@type"));
        assertEquals("LibraScholar", obj.getJsonObject("provider").getString("name"));
        assertEquals("LibraScholar", obj.getJsonObject("includedInDataCatalog").getString("name"));
        assertNull(obj.getJsonObject("distribution"));
    }
    
    @Test
    void getFunders() {
        // given
        DatasetVersion version = new DatasetVersion();
        version.setDatasetFields(IntStream.range(1, 10)
                .mapToObj(i -> {
                    switch(i % 3) {
                        case 0:
                            return create(DatasetFieldConstant.contributor, "",
                                    create(DatasetFieldConstant.contributorName, "funder-" + i),
                                    create(DatasetFieldConstant.contributorType, "Funder"));
                        case 1:
                            return create(DatasetFieldConstant.contributor, "",
                                    create(DatasetFieldConstant.contributorName, "editor-" + i),
                                    create(DatasetFieldConstant.contributorType, "Editor"));
                        case 2:
                            return create(DatasetFieldConstant.grantNumber, "",
                                    create(DatasetFieldConstant.grantNumberAgency, "agency-" + i));
                        default:
                            throw new RuntimeException("Unexpected");
                    }
                }).collect(Collectors.toList()));
        // when
        List<String> funders = jsonLdBuilder.getFunders(version);

        // then
        assertThat(funders)
                .containsExactlyInAnyOrder("funder-3", "funder-6", "funder-9", "agency-2", "agency-5", "agency-8");
    }

    @Test
    void getTimePeriodCovered() {
        // given
        DatasetVersion version = new DatasetVersion();
        version.setDatasetFields(Arrays.asList(
                createTimePeriod(null, null),
                createTimePeriod(null, "07-01-2022"),
                createTimePeriod("01-01-2022", null),
                createTimePeriod("01-01-2022", "07-01-2022"),
                createTimePeriod("08-01-2022", "13-01-2022")));

        // when
        List<String> timePeriodsCovered = jsonLdBuilder.getTimePeriodsCovered(version);

        // then
        assertThat(timePeriodsCovered)
                .containsExactlyInAnyOrder("01-01-2022/07-01-2022", "08-01-2022/13-01-2022");
    }

    @Test
    void getSpatialCoverages() {
        // given
        DatasetVersion version = new DatasetVersion();
        version.setDatasetFields(Arrays.asList(
                createSpatialCoverage("Warsaw", null, "Poland", null),
                createSpatialCoverage("Albany", "NY", "USA", "other"),
                createSpatialCoverage(null, null, null, null)));

        // when
        List<String> spatialCoverages = jsonLdBuilder.getSpatialCoverages(version);

        // then
        assertThat(spatialCoverages)
                .containsExactlyInAnyOrder("Warsaw, Poland", "Albany, NY, USA, other");
    }

    @Test
    void getTopicsClassification() {
        // given
        DatasetVersion version = new DatasetVersion();
        version.setDatasetFields(Arrays.asList(
                create("topicClassification", ""),
                create("topicClassification", "", create("topicClassValue", "")),
                create("topicClassification", "", create("topicClassValue", null)),
                create("topicClassification", "", create("topicClassValue", "classification-value-1")),
                create("topicClassification", "", create("topicClassValue", "classification-value-2"))));

        // when
        List<String> classifications = jsonLdBuilder.getTopicClassifications(version);

        // then
        assertThat(classifications)
                .containsExactlyInAnyOrder("classification-value-1", "classification-value-2");
    }

    @Test
    void testOnlyRestricted() {
        // given
        FileMetadata m1 = new FileMetadata();
        FileTermsOfUse ftu1 = mock(FileTermsOfUse.class);
        when(ftu1.getTermsOfUseType()).thenReturn(FileTermsOfUse.TermsOfUseType.RESTRICTED);
        m1.setTermsOfUse(ftu1);

        FileMetadata m2 = new FileMetadata();
        FileTermsOfUse ftu2 = mock(FileTermsOfUse.class);
        when(ftu2.getTermsOfUseType()).thenReturn(FileTermsOfUse.TermsOfUseType.RESTRICTED);
        m2.setTermsOfUse(ftu2);

        FileMetadata m3 = new FileMetadata();
        FileTermsOfUse ftu3 = mock(FileTermsOfUse.class);
        when(ftu3.getTermsOfUseType()).thenReturn(FileTermsOfUse.TermsOfUseType.LICENSE_BASED);
        m3.setTermsOfUse(ftu3);

        //then
        boolean onlyRestricted = jsonLdBuilder.hasOnlyRestrictedAccess(Arrays.asList(m1, m2));
        assertThat(onlyRestricted).isTrue();

        //then
        onlyRestricted = jsonLdBuilder.hasOnlyRestrictedAccess(Arrays.asList(m1, m2, m3));
        assertThat(onlyRestricted).isFalse();
    }

    @Test
    void testSomeRestricted() {
        //given
        FileMetadata m1 = new FileMetadata();
        FileTermsOfUse ftu1 = mock(FileTermsOfUse.class);
        when(ftu1.getTermsOfUseType()).thenReturn(FileTermsOfUse.TermsOfUseType.RESTRICTED);
        m1.setTermsOfUse(ftu1);

        FileMetadata m2 = new FileMetadata();
        FileTermsOfUse ftu2 = mock(FileTermsOfUse.class);
        when(ftu2.getTermsOfUseType()).thenReturn(FileTermsOfUse.TermsOfUseType.RESTRICTED);
        m2.setTermsOfUse(ftu2);

        FileMetadata m3 = new FileMetadata();
        FileTermsOfUse ftu3 = mock(FileTermsOfUse.class);
        when(ftu3.getTermsOfUseType()).thenReturn(FileTermsOfUse.TermsOfUseType.LICENSE_BASED);
        m3.setTermsOfUse(ftu3);

        FileMetadata m4 = new FileMetadata();
        FileTermsOfUse ftu4 = mock(FileTermsOfUse.class);
        when(ftu4.getTermsOfUseType()).thenReturn(FileTermsOfUse.TermsOfUseType.LICENSE_BASED);
        m4.setTermsOfUse(ftu4);

        //then
        boolean someRestricted = jsonLdBuilder.hasSomeRestrictedAccess(Arrays.asList(m1, m2));
        assertThat(someRestricted).isTrue();

        //then
        someRestricted = jsonLdBuilder.hasSomeRestrictedAccess(Arrays.asList(m1, m2, m3));
        assertThat(someRestricted).isTrue();

        //then
        someRestricted = jsonLdBuilder.hasSomeRestrictedAccess(Arrays.asList(m3, m4));
        assertThat(someRestricted).isFalse();
    }

    @Test
    void testOnlyAllRightsReserved() {
        //given
        FileMetadata m1 = new FileMetadata();
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(true);
        m1.setTermsOfUse(ftu1);

        FileMetadata m2 = new FileMetadata();
        FileTermsOfUse ftu2 = new FileTermsOfUse();
        ftu2.setAllRightsReserved(true);
        m2.setTermsOfUse(ftu2);

        FileMetadata m3 = new FileMetadata();
        FileTermsOfUse ftu3 = new FileTermsOfUse();
        ftu3.setAllRightsReserved(false);
        m3.setTermsOfUse(ftu3);

        //then
        boolean onlyAllRightsReserved = jsonLdBuilder.hasOnlyAllRightReserved(Arrays.asList(m1, m2));
        assertThat(onlyAllRightsReserved).isTrue();

        //then
        onlyAllRightsReserved = jsonLdBuilder.hasOnlyRestrictedAccess(Arrays.asList(m1, m2, m3));
        assertThat(onlyAllRightsReserved).isFalse();
    }

    @Test
    void testSomeAllRightsReserved() {
        //given
        FileMetadata m1 = new FileMetadata();
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(true);
        m1.setTermsOfUse(ftu1);

        FileMetadata m2 = new FileMetadata();
        FileTermsOfUse ftu2 = new FileTermsOfUse();
        ftu2.setAllRightsReserved(true);
        m2.setTermsOfUse(ftu2);

        FileMetadata m3 = new FileMetadata();
        FileTermsOfUse ftu3 = new FileTermsOfUse();
        ftu3.setAllRightsReserved(false);
        m3.setTermsOfUse(ftu3);

        FileMetadata m4 = new FileMetadata();
        FileTermsOfUse ftu4 = new FileTermsOfUse();
        ftu4.setAllRightsReserved(false);
        m4.setTermsOfUse(ftu4);

        //then
        boolean someAllRightsReserved = jsonLdBuilder.hasSomeAllRightReserved(Arrays.asList(m1, m2));
        assertThat(someAllRightsReserved).isTrue();

        //then
        someAllRightsReserved = jsonLdBuilder.hasSomeAllRightReserved(Arrays.asList(m1, m2, m3));
        assertThat(someAllRightsReserved).isTrue();

        //then
        someAllRightsReserved = jsonLdBuilder.hasSomeAllRightReserved(Arrays.asList(m3, m4));
        assertThat(someAllRightsReserved).isFalse();
    }

    @Test
    void testGetLicenses() {
        //given
        FileMetadata m1 = new FileMetadata();
        FileTermsOfUse ftu1 = new FileTermsOfUse();
        ftu1.setAllRightsReserved(true);
        m1.setTermsOfUse(ftu1);

        FileMetadata m2 = new FileMetadata();
        FileTermsOfUse ftu2 = new FileTermsOfUse();
        ftu2.setAllRightsReserved(false);
        m2.setTermsOfUse(ftu2);

        FileMetadata m3 = new FileMetadata();
        FileTermsOfUse ftu3 = new FileTermsOfUse();
        ftu3.setAllRightsReserved(false);
        License l3 = new License();
        l3.setId(1L);
        l3.setName("Name1");
        ftu3.setLicense(l3);
        m3.setTermsOfUse(ftu3);

        FileMetadata m4 = new FileMetadata();
        FileTermsOfUse ftu4 = new FileTermsOfUse();
        ftu4.setLicense(l3);
        ftu4.setAllRightsReserved(false);
        m4.setTermsOfUse(ftu4);

        FileMetadata m5 = new FileMetadata();
        FileTermsOfUse ftu5 = new FileTermsOfUse();
        License l5 = new License();
        l5.setId(2L);
        l5.setName("Name2");
        ftu5.setLicense(l5);
        ftu5.setAllRightsReserved(false);
        m5.setTermsOfUse(ftu5);

        //then
        List<License> licenses = jsonLdBuilder.getLicenses(Arrays.asList(m1, m2, m3, m4, m5));
        assertThat(licenses).extracting(license -> license.getName()).containsExactly("Name1", "Name2");
    }

    // -------------------- PRIVATE --------------------

    private DatasetField createTimePeriod(String start, String end) {
        return create(DatasetFieldConstant.timePeriodCovered, "",
                create(DatasetFieldConstant.timePeriodCoveredStart, start),
                create(DatasetFieldConstant.timePeriodCoveredEnd, end));
    }

    private DatasetField createSpatialCoverage(String city, String state, String country, String other) {
        return create(DatasetFieldConstant.geographicCoverage, "",
                create(DatasetFieldConstant.city, city),
                create(DatasetFieldConstant.state, state),
                create(DatasetFieldConstant.country, country),
                create(DatasetFieldConstant.otherGeographicCoverage, other));
    }
}
