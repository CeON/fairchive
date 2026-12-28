/*
 *  (C) Michael Bar-Sinai
 */

package edu.harvard.iq.dataverse.util.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

import javax.json.Json;
import javax.json.JsonArray;
import javax.json.JsonArrayBuilder;
import javax.json.JsonObject;
import javax.json.JsonObjectBuilder;
import javax.json.JsonReader;
import javax.json.JsonValue;

import org.apache.commons.lang3.SerializationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.databind.ObjectMapper;

import edu.harvard.iq.dataverse.DatasetFieldServiceBean;
import edu.harvard.iq.dataverse.api.dto.IpGroupDTO;
import edu.harvard.iq.dataverse.authorization.groups.impl.ipaddress.IpGroupProvider;
import edu.harvard.iq.dataverse.common.Util;
import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.harvest.client.DataciteHarvesterConfig;
import edu.harvard.iq.dataverse.persistence.datafile.FileMetadata;
import edu.harvard.iq.dataverse.persistence.dataset.ControlledVocabularyValue;
import edu.harvard.iq.dataverse.persistence.dataset.Dataset;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetField;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetFieldType;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersion;
import edu.harvard.iq.dataverse.persistence.dataset.FieldType;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;
import edu.harvard.iq.dataverse.persistence.dataverse.DataverseTheme.Alignment;
import edu.harvard.iq.dataverse.persistence.group.IpAddress;
import edu.harvard.iq.dataverse.persistence.group.IpAddressRange;
import edu.harvard.iq.dataverse.persistence.group.IpGroup;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;
import edu.harvard.iq.dataverse.persistence.user.GuestUser;
import edu.harvard.iq.dataverse.qualifiers.TestBean;
import edu.harvard.iq.dataverse.settings.SettingsServiceBean;
import io.vavr.control.Try;

/**
 * @author michael
 */
@ExtendWith(MockitoExtension.class)
public class JsonParserTest {

	@Mock
	private SettingsServiceBean settingsService;

	MockDatasetFieldSvc datasetFieldTypeSvc = null;
	DatasetFieldType keywordType;
	DatasetFieldType descriptionType;
	DatasetFieldType subjectType;
	DatasetFieldType pubIdType;
	DatasetFieldType compoundSingleType;
	JsonParser sut;

	@BeforeAll
	public static void setUpClass() {
	}

	@AfterAll
	public static void tearDownClass() {
	}

	@BeforeEach
	public void setUp() {
		datasetFieldTypeSvc = new MockDatasetFieldSvc();

		keywordType = datasetFieldTypeSvc.add(new DatasetFieldType("keyword", FieldType.TEXT, true));
		descriptionType = datasetFieldTypeSvc.add(new DatasetFieldType("description", FieldType.TEXTBOX, false));

		subjectType = datasetFieldTypeSvc.add(new DatasetFieldType("subject", FieldType.TEXT, true));
		subjectType.setAllowControlledVocabulary(true);
		subjectType.setControlledVocabularyValues(Arrays.asList(new ControlledVocabularyValue(1l, "mgmt", subjectType),
				new ControlledVocabularyValue(2l, "law", subjectType),
				new ControlledVocabularyValue(3l, "cs", subjectType)));

		pubIdType = datasetFieldTypeSvc.add(new DatasetFieldType("publicationIdType", FieldType.TEXT, false));
		pubIdType.setAllowControlledVocabulary(true);
		pubIdType.setControlledVocabularyValues(Arrays.asList(new ControlledVocabularyValue(1l, "ark", pubIdType),
				new ControlledVocabularyValue(2l, "doi", pubIdType),
				new ControlledVocabularyValue(3l, "url", pubIdType)));

		compoundSingleType = datasetFieldTypeSvc.add(new DatasetFieldType("coordinate", FieldType.TEXT, true));
		Set<DatasetFieldType> childTypes = new HashSet<>();
		childTypes.add(datasetFieldTypeSvc.add(new DatasetFieldType("lat", FieldType.TEXT, false)));
		childTypes.add(datasetFieldTypeSvc.add(new DatasetFieldType("lon", FieldType.TEXT, false)));

		for (DatasetFieldType t : childTypes) {
			t.setParentDatasetFieldType(compoundSingleType);
		}
		compoundSingleType.setChildDatasetFieldTypes(childTypes);

		sut = new JsonParser(datasetFieldTypeSvc, null, settingsService);
	}

	@Test
	public void testChildValidation() throws JsonParseException {
		// This Json String is a compound field that contains the wrong
		// fieldType as a child ("description" is not a child of "coordinate").
		// It should throw a JsonParseException when it encounters the invalid child.

		// given
		String compoundString = "{ " + "            \"typeClass\": \"compound\"," + "            \"multiple\": true,"
				+ "            \"typeName\": \"coordinate\"," + "            \"value\": [" + "              {"
				+ "                \"description\": {" + "                  \"value\": \"0\","
				+ "                  \"typeClass\": \"primitive\"," + "                  \"multiple\": false,"
				+ "                  \"typeName\": \"description\"" + "                }" + "              }"
				+ "            ]" + "            " + "          }";

		// when
		JsonReader jsonReader = Json.createReader(new StringReader(compoundString));
		JsonObject obj = jsonReader.readObject();

		// then
		assertThrows(JsonParseException.class, () -> sut.parseField(obj));
	}

	/**
	 * Test that a complete dataverse JSON object is correctly parsed. This checks
	 * that required and optional properties are parsed into the correct dataverse
	 * properties.
	 *
	 * @throws JsonParseException when this test is broken.
	 */
	@Test
	public void testParseCompleteDataverse() throws JsonParseException {
		// given
		JsonObject dvJson;
		try (InputStreamReader reader = new InputStreamReader(
				getClass().getClassLoader().getResourceAsStream("json/dataverse-complete.json"),
				StandardCharsets.UTF_8)) {
			dvJson = Json.createReader(reader).readObject();
			Dataverse actual = sut.parseDataverse(dvJson);

			// when & then
			assertEquals("Scientific Research", actual.getName());
			assertEquals("science", actual.getAlias());
			assertEquals("Scientific Research University", actual.getAffiliation());
			assertEquals("We do all the science.", actual.getDescription());
			assertEquals("LABORATORY", actual.getDataverseType().toString());
			assertEquals(2, actual.getDataverseContacts().size());
			assertEquals(0, actual.getDataverseContacts().get(0).getDisplayOrder());
			assertEquals(1, actual.getDataverseContacts().get(1).getDisplayOrder());
			/**
			 * The JSON does not specify "permissionRoot" because it's a no-op so we don't
			 * want to document it in the API Guide. It's a no-op because as of fb7e65f
			 * (4.0) all dataverses have permissionRoot hard coded to true.
			 */
			assertFalse(actual.isPermissionRoot());
		} catch (IOException ioe) {
			throw new JsonParseException("Couldn't read test file", ioe);
		}
	}

	@Test
	public void testParseThemeDataverse() throws JsonParseException {
		// given
		JsonObject dvJson;
		try (InputStream jsonFile = ClassLoader.getSystemResourceAsStream("json/dataverse-theme.json")) {
			InputStreamReader reader = new InputStreamReader(jsonFile, StandardCharsets.UTF_8);
			dvJson = Json.createReader(reader).readObject();

			// when & then
			Dataverse actual = sut.parseDataverse(dvJson);
			assertEquals("testDv", actual.getName());
			assertEquals("testAlias", actual.getAlias());
			assertEquals("Test-Driven University", actual.getAffiliation());
			assertEquals("test Description.", actual.getDescription());
			assertEquals("UNCATEGORIZED", actual.getDataverseType().toString());
			assertEquals("gray", actual.getDataverseTheme().getBackgroundColor());
			assertEquals("red", actual.getDataverseTheme().getLinkColor());
			assertEquals("http://www.cnn.com", actual.getDataverseTheme().getLinkUrl());
			assertEquals("lion", actual.getDataverseTheme().getLogo());
			assertEquals(Alignment.CENTER, actual.getDataverseTheme().getLogoAlignment());
			assertEquals(2, actual.getDataverseContacts().size());
			assertEquals(0, actual.getDataverseContacts().get(0).getDisplayOrder());
			assertEquals(1, actual.getDataverseContacts().get(1).getDisplayOrder());
			assertTrue(actual.isPermissionRoot());
		} catch (IOException ioe) {
			throw new JsonParseException("Couldn't read test file", ioe);
		}
	}

	/**
	 * Test that a minimally complete dataverse JSON object is correctly parsed.
	 * This checks for required properties and default values for optional values.
	 *
	 * @throws JsonParseException when this test is broken.
	 */
	@Test
	public void testParseMinimalDataverse() throws JsonParseException {
		// given
		JsonObject dvJson;
		try (InputStream jsonFile = ClassLoader.getSystemResourceAsStream("json/minimal-dataverse.json")) {
			InputStreamReader reader = new InputStreamReader(jsonFile, StandardCharsets.UTF_8);
			dvJson = Json.createReader(reader).readObject();

			// when & then
			Dataverse actual = sut.parseDataverse(dvJson);
			assertEquals("testDv", actual.getName());
			assertEquals("testAlias", actual.getAlias());
			assertEquals("UNCATEGORIZED", actual.getDataverseType().toString());
			assertTrue(actual.getDataverseContacts().isEmpty());
			assertFalse(actual.isPermissionRoot());
			assertFalse(actual.isFacetRoot());
		} catch (IOException ioe) {
			throw new JsonParseException("Couldn't read test file", ioe);
		}
	}

	/**
	 * Test that a dataverse JSON object without alias fails to parse.
	 *
	 * @throws JsonParseException if all goes well - this is expected.
	 * @throws IOException        when test file IO goes wrong - this is bad.
	 */
	@Test
	public void testParseNoAliasDataverse() throws JsonParseException, IOException {
		// given
		JsonObject dvJson;
		try (InputStream jsonFile = ClassLoader.getSystemResourceAsStream("json/no-alias-dataverse.json")) {
			dvJson = Json.createReader(jsonFile).readObject();

			// when & then
			assertThrows(JsonParseException.class, () -> sut.parseDataverse(dvJson));
		}
	}

	/**
	 * Test that a dataverse JSON object without name fails to parse.
	 *
	 * @throws JsonParseException if all goes well - this is expected.
	 * @throws IOException        when test file IO goes wrong - this is bad.
	 */
	@Test
	public void testParseNoNameDataverse() throws JsonParseException, IOException {
		// given
		JsonObject dvJson;
		try (InputStream jsonFile = ClassLoader.getSystemResourceAsStream("json/no-name-dataverse.json")) {
			dvJson = Json.createReader(jsonFile).readObject();

			// when & then
			assertThrows(JsonParseException.class, () -> sut.parseDataverse(dvJson));
		}
	}

	/**
	 * Test that a dataverse JSON object with contacts, but without contact email
	 * fails to parse.
	 *
	 * @throws JsonParseException if all goes well - this is expected.
	 * @throws IOException        when test file IO goes wrong - this is bad.
	 */
	@Test
	public void testParseNoContactEmailsDataverse() throws JsonParseException, IOException {
		// given
		JsonObject dvJson;
		try (InputStream jsonFile = ClassLoader.getSystemResourceAsStream("json/no-contacts-dataverse.json")) {
			dvJson = Json.createReader(jsonFile).readObject();

			// when & then
			assertThrows(JsonParseException.class, () -> sut.parseDataverse(dvJson));
		}
	}

	/**
	 * Create a date, output it as a JSON string and parse it into the same date.
	 * This is a bit tricky, as parsing dates only looks at the first part of the
	 * date string, which means time zone indicators are ignored. Only when UTC
	 * dates and cleared calendars are used, it is "safe" to perform this
	 * round-trip.
	 *
	 * @throws ParseException if Dataverse outputs date strings that it cannot
	 *                        parse.
	 */
	@Test
	public void testDateRoundtrip() throws ParseException {
		// given
		Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
		c.clear();
		c.set(2015, 8, 15);
		Date d = c.getTime();
		String generated = format(d);

		// when
		Date parsedDate = sut.parseDate(generated);
		Calendar p = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
		p.clear();
		p.setTime(parsedDate);

		// then
		assertEquals(c.get(Calendar.YEAR), p.get(Calendar.YEAR));
		assertEquals(c.get(Calendar.MONTH), p.get(Calendar.MONTH));
		assertEquals(c.get(Calendar.DAY_OF_MONTH), p.get(Calendar.DAY_OF_MONTH));
	}

	/**
	 * Test that a date-time string that JsonParser can read correctly. This defines
	 * a non-UTC date-time that when output as a string and parsed must give the
	 * same date-time.
	 *
	 * @throws ParseException on a string that JsonParse cannot read.
	 */
	@Test
	public void testDateTimeRoundtrip() throws ParseException {
		// given
		Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Europe/Amsterdam"));
		c.clear();
		c.set(2015, 8, 15, 13, 37, 56);
		Date d = c.getTime();
		String generated = format(d);

		// when
		Date parsedDate = sut.parseTime(generated);

		// then
		assertEquals(d, parsedDate);
	}

	/**
	 * Expect an exception when the dataset JSON is empty.
	 *
	 * @throws JsonParseException when the test is broken
	 */
	@Test
	public void testParseEmptyDataset() {
		// given
		assertThrows(NullPointerException.class, () -> {
			JsonObject dsJson;
			try (InputStream jsonFile = ClassLoader.getSystemResourceAsStream("json/empty-dataset.json")) {
				InputStreamReader reader = new InputStreamReader(jsonFile, StandardCharsets.UTF_8);
				dsJson = Json.createReader(reader).readObject();

				// when
				Dataset actual = sut.parseDataset(dsJson);

				// then
				assertEquals("10.5072", actual.getAuthority());
				assertEquals("doi", actual.getProtocol());
			} catch (IOException ioe) {
				throw new JsonParseException("Couldn't read test file", ioe);
			}
		});
	}

	/**
	 * Expect an exception when the dataset version JSON contains fields that the
	 * {@link DatasetFieldService} doesn't know about.
	 *
	 * @throws JsonParseException as expected
	 * @throws IOException        when test file IO goes wrong - this is bad.
	 */
	@Test
	public void testParseOvercompleteDatasetVersion() throws JsonParseException, IOException {
		// given
		JsonObject dsJson;
		try (InputStream jsonFile = ClassLoader.getSystemResourceAsStream("json/complete-dataset-version.json")) {
			InputStreamReader reader = new InputStreamReader(jsonFile, StandardCharsets.UTF_8);
			dsJson = Json.createReader(reader).readObject();

			// when & then
			assertThrows(JsonParseException.class, () -> sut.parseDatasetVersion(dsJson));
		}
	}

	@Test
	public void testIpGroupRoundTrip() {
		// given
		IpGroup original = new IpGroup();
		original.setDescription("Ip group description");
		original.setDisplayName("Test-ip-group");
		original.setId(42l);
		original.setPersistedGroupAlias("test-ip-group");

		original.add(IpAddressRange.make(IpAddress.valueOf("1.2.1.1"), IpAddress.valueOf("1.2.1.10")));
		original.add(IpAddressRange.make(IpAddress.valueOf("1.1.1.1"), IpAddress.valueOf("1.1.1.1")));
		original.add(IpAddressRange.make(IpAddress.valueOf("1:2:3::4:5"), IpAddress.valueOf("1:2:3::4:5")));
		original.add(IpAddressRange.make(IpAddress.valueOf("1:2:3::3:ff"), IpAddress.valueOf("1:2:3::3:5")));

		JsonObject serialized = serialize(new IpGroupDTO.Converter().convert(original));

		// when
		IpGroup parsed = new JsonParser().parseIpGroup(serialized);

		// then
		assertEquals(original, parsed);

	}

	@Test
	public void testIpGroupRoundTrip_singleIpv4Address() {
		// given
		IpGroupProvider ipGroupProvider = new IpGroupProvider(null);
		IpGroup original = new IpGroup();
		original.setDescription("Ip group description");
		original.setDisplayName("Test-ip-group");
		original.setId(42l);
		original.setPersistedGroupAlias("test-ip-group");

		original.add(IpAddressRange.make(IpAddress.valueOf("1.1.1.1"), IpAddress.valueOf("1.1.1.1")));

		JsonObject serialized = serialize(new IpGroupDTO.Converter().convert(original));

		// when
		IpGroup parsed = new JsonParser().parseIpGroup(serialized);

		// then
		assertEquals(original, parsed);
		assertTrue(
				ipGroupProvider.contains(new DataverseRequest(GuestUser.get(), IpAddress.valueOf("1.1.1.1")), parsed));
		assertFalse(
				ipGroupProvider.contains(new DataverseRequest(GuestUser.get(), IpAddress.valueOf("1.1.1.2")), parsed));
		assertFalse(
				ipGroupProvider.contains(new DataverseRequest(GuestUser.get(), IpAddress.valueOf("1.1.2.1")), parsed));
		assertFalse(
				ipGroupProvider.contains(new DataverseRequest(GuestUser.get(), IpAddress.valueOf("1.1.1.0")), parsed));
		assertFalse(ipGroupProvider.contains(new DataverseRequest(GuestUser.get(), IpAddress.valueOf("1.1.1.250")),
				parsed));
		assertFalse(
				ipGroupProvider.contains(new DataverseRequest(GuestUser.get(), IpAddress.valueOf("1.2.1.1")), parsed));
		assertFalse(
				ipGroupProvider.contains(new DataverseRequest(GuestUser.get(), IpAddress.valueOf("2.1.1.1")), parsed));
		assertFalse(ipGroupProvider.contains(
				new DataverseRequest(GuestUser.get(), IpAddress.valueOf("fe80::22c9:d0ff:fe48:ce61")), parsed));

	}

	@Test
	public void testIpGroupRoundTrip_singleIpv6Address() {
		// given
		IpGroupProvider ipGroupProvider = new IpGroupProvider(null);
		IpGroup original = new IpGroup();
		original.setDescription("Ip group description");
		original.setDisplayName("Test-ip-group");
		original.setId(42l);
		original.setPersistedGroupAlias("test-ip-group");

		original.add(IpAddressRange.make(IpAddress.valueOf("fe80::22c9:d0ff:fe48:ce61"),
				IpAddress.valueOf("fe80::22c9:d0ff:fe48:ce61")));

		JsonObject serialized = serialize(new IpGroupDTO.Converter().convert(original));

		// when
		IpGroup parsed = new JsonParser().parseIpGroup(serialized);

		// then
		assertEquals(original, parsed);
		assertTrue(ipGroupProvider.contains(
				new DataverseRequest(GuestUser.get(), IpAddress.valueOf("fe80::22c9:d0ff:fe48:ce61")), parsed));
		assertFalse(ipGroupProvider.contains(
				new DataverseRequest(GuestUser.get(), IpAddress.valueOf("fe80::22c9:d0ff:fe48:ce60")), parsed));
		assertFalse(ipGroupProvider.contains(
				new DataverseRequest(GuestUser.get(), IpAddress.valueOf("fe80::22c9:d0ff:fe48:ce62")), parsed));
		assertFalse(ipGroupProvider.contains(
				new DataverseRequest(GuestUser.get(), IpAddress.valueOf("fe80::22c9:d0ff:fe47:ce61")), parsed));
		assertFalse(ipGroupProvider.contains(
				new DataverseRequest(GuestUser.get(), IpAddress.valueOf("fe80::22c9:d0af:fe48:ce61")), parsed));
		assertFalse(ipGroupProvider.contains(
				new DataverseRequest(GuestUser.get(), IpAddress.valueOf("fe79::22c9:d0ff:fe48:ce61")), parsed));
		assertFalse(
				ipGroupProvider.contains(new DataverseRequest(GuestUser.get(), IpAddress.valueOf("2.1.1.1")), parsed));

	}

	@Test
	public void testparseFiles() throws JsonParseException {
		// given
		JsonArrayBuilder metadatasJsonBuilder = Json.createArrayBuilder();
		JsonObjectBuilder fileMetadataGood = Json.createObjectBuilder();
		fileMetadataGood.add("label", "myLabel");
		JsonObjectBuilder fileGood = Json.createObjectBuilder();
		fileMetadataGood.add("dataFile", fileGood);
		fileMetadataGood.add("categories", Json.createArrayBuilder().add("Documentation"));
		JsonObjectBuilder fileMetadataBad = Json.createObjectBuilder();
		fileMetadataBad.add("label", "bad");
		JsonObjectBuilder fileBad = Json.createObjectBuilder();
		fileMetadataBad.add("dataFile", fileBad);
		fileMetadataBad.add("categories", Json.createArrayBuilder().add(BigDecimal.ONE));
		metadatasJsonBuilder.add(fileMetadataGood);
		metadatasJsonBuilder.add(fileMetadataBad);
		JsonArray metadatasJson = metadatasJsonBuilder.build();
		DatasetVersion dsv = createEmptyDatasetVersion();
		// when
		List<FileMetadata> fileMetadatas = new JsonParser().parseFiles(metadatasJson, dsv);

		// then
		assertEquals("myLabel", fileMetadatas.get(0).getLabel());
		assertEquals("Documentation", fileMetadatas.get(0).getCategories().get(0).getName());
		assertEquals(0, fileMetadatas.get(1).getCategories().size());
		List<FileMetadata> codeCoverage = new JsonParser()
				.parseFiles(Json.createArrayBuilder().add(Json.createObjectBuilder().add("label", "myLabel")
						.add("dataFile", Json.createObjectBuilder().add("categories", JsonValue.NULL))).build(), dsv);
		assertEquals(0, codeCoverage.get(0).getCategories().size());
	}

	@Test
	public void shouldParseDatasetVersionFilesWithProperDisplayOrder() throws JsonParseException {
		// given
		JsonObject versionJson = emptyDatasetVersionWithFilesJson();
		DatasetVersion datasetVersion = createEmptyDatasetVersion();

		// when
		datasetVersion = new JsonParser().parseDatasetVersion(versionJson, datasetVersion);

		// then
		verifyDisplayOrderAtIndex(datasetVersion, 0, 0);
		verifyDisplayOrderAtIndex(datasetVersion, 1, 1);
	}

	@Test
	public void parseHarvestingClient__dataciteConfig() throws JsonParseException {
		// given
		JsonObject clientJson = json("{ \"type\": \"DATACITE_DOI\", \"dataciteConfig\": { \"dois\": [ \"10.5072/a\" ], "
				+ "\"queryParams\": { \"affiliation-country\": \"PL\" }, \"maxRecords\": 5 } }");
		HarvestingClient client = new HarvestingClient();

		// when
		sut.parseHarvestingClient(clientJson, client);

		// then
		DataciteHarvesterConfig config = DataciteHarvesterConfig.fromJson(client.getHarvesterConfig());
		assertThat(config.getDois()).containsExactly("10.5072/a");
		assertThat(config.getQueryParams()).containsExactly(entry("affiliation-country", "PL"));
		assertThat(config.getMaxRecords()).isEqualTo(5);
	}

	@Test
	public void parseHarvestingClient__dataciteConfigExcludedDois() throws JsonParseException {
		// given
		JsonObject clientJson = json("{ \"type\": \"DATACITE_DOI\", \"dataciteConfig\": { "
				+ "\"queryParams\": { \"query\": \"AGH\" }, \"excludedDois\": [ \"doi:10.5072/b\" ] } }");
		HarvestingClient client = new HarvestingClient();

		// when
		sut.parseHarvestingClient(clientJson, client);

		// then
		assertThat(DataciteHarvesterConfig.fromJson(client.getHarvesterConfig()).getExcludedDois())
				.containsExactly("10.5072/b");
	}

	@Test
	public void parseHarvestingClient__dataciteConfigConflictingDois() {
		// given
		JsonObject clientJson = json("{ \"type\": \"DATACITE_DOI\", \"dataciteConfig\": { "
				+ "\"dois\": [ \"10.5072/a\" ], \"excludedDois\": [ \"10.5072/A\" ] } }");

		// when & then
		assertThatThrownBy(() -> sut.parseHarvestingClient(clientJson, new HarvestingClient()))
				.isInstanceOf(JsonParseException.class)
				.hasMessage("Invalid dataciteConfig: These DOIs are both to import and to exclude: 10.5072/a."
						+ " Remove them from one of the lists.");
	}

	@Test
	public void parseHarvestingClient__dataciteConfigMissing() {
		// given
		JsonObject clientJson = json("{ \"type\": \"DATACITE_DOI\" }");

		// when & then
		assertThatThrownBy(() -> sut.parseHarvestingClient(clientJson, new HarvestingClient()))
				.isInstanceOf(JsonParseException.class)
				.hasMessage("dataciteConfig is required for type DATACITE_DOI");
	}

	@Test
	public void parseHarvestingClient__dataciteConfigInvalid() {
		// given
		JsonObject clientJson = json("{ \"type\": \"DATACITE_DOI\", \"dataciteConfig\": { \"maxRecords\": 5 } }");

		// when & then
		assertThatThrownBy(() -> sut.parseHarvestingClient(clientJson, new HarvestingClient()))
				.isInstanceOf(JsonParseException.class)
				.hasMessage("Invalid dataciteConfig: Missing DOI's or query parameters");
	}

	@Test
	public void parseHarvestingClient__dataciteConfigOfOaiClient() {
		// given
		JsonObject clientJson = json("{ \"type\": \"OAI\", \"dataciteConfig\": { \"dois\": [ \"10.5072/a\" ] } }");

		// when & then
		assertThatThrownBy(() -> sut.parseHarvestingClient(clientJson, new HarvestingClient()))
				.isInstanceOf(JsonParseException.class)
				.hasMessage("dataciteConfig applies only to type DATACITE_DOI");
	}

	@Test
	public void parseHarvestingClient__oaiClientWithoutConfig() throws JsonParseException {
		// given
		JsonObject clientJson = json("{ \"type\": \"OAI\", \"harvestUrl\": \"https://example.org/oai\" }");
		HarvestingClient client = new HarvestingClient();

		// when
		sut.parseHarvestingClient(clientJson, client);

		// then
		assertThat(client.getHarvesterConfig()).isNull();
	}

	@Test
	public void parseHarvestingClient__weeklySchedule() throws JsonParseException {
		// given
		JsonObject clientJson = json("{ \"type\": \"OAI\", "
				+ "\"schedule\": { \"period\": \"weekly\", \"hourOfDay\": 13, \"dayOfWeek\": 0 } }");
		HarvestingClient client = new HarvestingClient();

		// when
		sut.parseHarvestingClient(clientJson, client);

		// then
		assertThat(client.isScheduled()).isTrue();
		assertThat(client.getSchedulePeriod()).isEqualTo(HarvestingClient.SCHEDULE_PERIOD_WEEKLY);
		assertThat(client.getScheduleHourOfDay()).isEqualTo(13);
		assertThat(client.getScheduleDayOfWeek()).isEqualTo(0);
	}

	@Test
	public void parseHarvestingClient__dailySchedule() throws JsonParseException {
		// given
		JsonObject clientJson = json("{ \"type\": \"OAI\", "
				+ "\"schedule\": { \"period\": \"daily\", \"hourOfDay\": 0, \"dayOfWeek\": 2 } }");
		HarvestingClient client = new HarvestingClient();

		// when
		sut.parseHarvestingClient(clientJson, client);

		// then
		assertThat(client.isScheduled()).isTrue();
		assertThat(client.getSchedulePeriod()).isEqualTo(HarvestingClient.SCHEDULE_PERIOD_DAILY);
		assertThat(client.getScheduleHourOfDay()).isEqualTo(0);
		assertThat(client.getScheduleDayOfWeek()).isNull();
	}

	@Test
	public void parseHarvestingClient__noneSchedule() throws JsonParseException {
		// given
		JsonObject clientJson = json("{ \"type\": \"OAI\", \"schedule\": { \"period\": \"none\" } }");
		HarvestingClient client = givenScheduledClient();

		// when
		sut.parseHarvestingClient(clientJson, client);

		// then
		assertThat(client.isScheduled()).isFalse();
		assertThat(client.getSchedulePeriod()).isNull();
		assertThat(client.getScheduleHourOfDay()).isNull();
	}

	@Test
	public void parseHarvestingClient__scheduleOmitted() throws JsonParseException {
		// given
		JsonObject clientJson = json("{ \"type\": \"OAI\" }");
		HarvestingClient client = givenScheduledClient();

		// when
		sut.parseHarvestingClient(clientJson, client);

		// then
		assertThat(client.isScheduled()).isTrue();
		assertThat(client.getScheduleHourOfDay()).isEqualTo(3);
	}

	@Test
	public void parseHarvestingClient__unknownSchedulePeriod() {
		// given
		JsonObject clientJson = json("{ \"type\": \"OAI\", \"schedule\": { \"period\": \"hourly\" } }");

		// when & then
		assertThatThrownBy(() -> sut.parseHarvestingClient(clientJson, new HarvestingClient()))
				.isInstanceOf(JsonParseException.class)
				.hasMessage("schedule.period must be one of none, daily, weekly, was: hourly");
	}

	@Test
	public void parseHarvestingClient__scheduleHourOutOfRange() {
		// given
		JsonObject clientJson = json("{ \"type\": \"OAI\", \"schedule\": { \"period\": \"daily\", \"hourOfDay\": 24 } }");

		// when & then
		assertThatThrownBy(() -> sut.parseHarvestingClient(clientJson, new HarvestingClient()))
				.isInstanceOf(JsonParseException.class)
				.hasMessage("schedule.hourOfDay must be a number from 0 to 23, was: 24");
	}

	@Test
	public void parseHarvestingClient__weeklyScheduleWithoutDay() {
		// given
		JsonObject clientJson = json("{ \"type\": \"OAI\", \"schedule\": { \"period\": \"weekly\", \"hourOfDay\": 1 } }");

		// when & then
		assertThatThrownBy(() -> sut.parseHarvestingClient(clientJson, new HarvestingClient()))
				.isInstanceOf(JsonParseException.class)
				.hasMessage("schedule.dayOfWeek must be a number from 0 to 6, was: null");
	}

	@Test
	public void parseHarvestingClient__weeklyScheduleDayOutOfRange() {
		// given
		JsonObject clientJson = json("{ \"type\": \"OAI\", "
				+ "\"schedule\": { \"period\": \"weekly\", \"hourOfDay\": 1, \"dayOfWeek\": 7 } }");

		// when & then
		assertThatThrownBy(() -> sut.parseHarvestingClient(clientJson, new HarvestingClient()))
				.isInstanceOf(JsonParseException.class)
				.hasMessage("schedule.dayOfWeek must be a number from 0 to 6, was: 7");
	}

	private HarvestingClient givenScheduledClient() {
		HarvestingClient client = new HarvestingClient();
		client.setScheduled(true);
		client.setSchedulePeriod(HarvestingClient.SCHEDULE_PERIOD_DAILY);
		client.setScheduleHourOfDay(3);
		return client;
	}

	JsonObject json(String s) {
		return Json.createReader(new StringReader(s)).readObject();
	}

	public boolean assertFieldsEqual(DatasetField ex, DatasetField act) {
		if (ex == act) {
			return true;
		}
		if ((ex == null) ^ (act == null)) {
			return false;
		}

		// type
		if (!ex.getDatasetFieldType().equals(act.getDatasetFieldType())) {
			return false;
		}

		if (ex.getDatasetFieldType().isControlledVocabulary()) {
			List<ControlledVocabularyValue> exVals = ex.getControlledVocabularyValues();
			List<ControlledVocabularyValue> actVals = act.getControlledVocabularyValues();
			if (exVals.size() != actVals.size()) {
				return false;
			}
			Iterator<ControlledVocabularyValue> exItr = exVals.iterator();
			for (ControlledVocabularyValue actVal : actVals) {
				ControlledVocabularyValue exVal = exItr.next();
				if (!exVal.getId().equals(actVal.getId())) {
					return false;
				}
			}
			return true;

		} else {

			List<DatasetField> exVals = ex.getDatasetFieldsChildren();
			List<DatasetField> actVals = act.getDatasetFieldsChildren();

			if (ex.getFieldValue().isDefined() && act.getFieldValue().isDefined()) {
				return ex.getFieldValue().get().equals(act.getFieldValue().get());
			}
			if (exVals.size() != actVals.size()) {
				return false;
			}
			Iterator<DatasetField> exItr = exVals.iterator();
			for (DatasetField actVal : actVals) {
				DatasetField exVal = exItr.next();
				if (!exVal.getValue().equals(actVal.getValue())) {
					return false;
				}
			}
			return true;
		}
	}

	@SuppressWarnings("serial")
	@TestBean
	static class MockDatasetFieldSvc extends DatasetFieldServiceBean {

		Map<String, DatasetFieldType> fieldTypes = new HashMap<>();
		long nextId = 1;

		public DatasetFieldType add(DatasetFieldType t) {
			if (t.getId() == null) {
				t.setId(nextId++);
			}
			fieldTypes.put(t.getName(), t);
			return t;
		}

		@Override
		public DatasetFieldType findByName(String name) {
			return fieldTypes.get(name);
		}

		@Override
		public DatasetFieldType findByNameOpt(String name) {
			return findByName(name);
		}

		@Override
		public ControlledVocabularyValue findControlledVocabularyValueByDatasetFieldTypeAndStrValue(
				DatasetFieldType dsft, String strValue, boolean lenient) {
			ControlledVocabularyValue cvv = new ControlledVocabularyValue();
			cvv.setDatasetFieldType(dsft);
			cvv.setStrValue(strValue);
			return cvv;
		}

	}

	private <T> JsonObject serialize(T object) {
		ObjectMapper objectMapper = new ObjectMapper();
		String serializedObj = Try.of(() -> objectMapper.writeValueAsString(object))
				.getOrElseThrow(t -> new SerializationException("There was a problem with serializing object", t));
		JsonReader reader = Json.createReader(new StringReader(serializedObj));
		return reader.readObject();
	}

	private DatasetVersion createEmptyDatasetVersion() {
		DatasetVersion datasetVersion = new DatasetVersion();
		Dataset dataset = new Dataset();
		datasetVersion.setDataset(dataset);
		return datasetVersion;
	}

	private JsonObject emptyDatasetVersionWithFilesJson() {
		JsonArrayBuilder jsonFilesBuilder = Json.createArrayBuilder();
		jsonFilesBuilder.add(fileMetadatasAsJson("file1.png", "Documentation"));
		jsonFilesBuilder.add(fileMetadatasAsJson("file2.png", "Documentation"));
		JsonObjectBuilder versionJson = Json.createObjectBuilder();
		versionJson.add("files", jsonFilesBuilder);
		versionJson.add("metadataBlocks", Json.createObjectBuilder());
		return versionJson.build();
	}

	private JsonObjectBuilder fileMetadatasAsJson(String label, String category) {
		JsonObjectBuilder jsonBuilder = Json.createObjectBuilder();
		jsonBuilder.add("label", label);
		JsonObjectBuilder file = Json.createObjectBuilder();
		jsonBuilder.add("dataFile", file);
		jsonBuilder.add("categories", Json.createArrayBuilder().add(category));
		return jsonBuilder;
	}

	private void verifyDisplayOrderAtIndex(DatasetVersion datasetVersion, int displayOrder, int index) {
		assertEquals(displayOrder, datasetVersion.getFileMetadatas().get(index).getDisplayOrder());
	}

	public String format(Date date) {
		return date != null ? Util.getDateTimeFormat().format(date) : null;
	}
}
