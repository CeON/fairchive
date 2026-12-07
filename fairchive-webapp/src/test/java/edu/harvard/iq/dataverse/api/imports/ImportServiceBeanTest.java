package edu.harvard.iq.dataverse.api.imports;

import static java.util.Arrays.asList;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import javax.persistence.EntityManager;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import edu.harvard.iq.dataverse.api.dto.DatasetDTO;
import edu.harvard.iq.dataverse.EjbDataverseEngine;
import edu.harvard.iq.dataverse.dataset.DatasetService;
import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.engine.command.impl.CreateHarvestedDatasetCommand;
import edu.harvard.iq.dataverse.engine.command.impl.DeleteDatasetCommand;
import edu.harvard.iq.dataverse.harvest.server.OAIRecordServiceBean;
import edu.harvard.iq.dataverse.persistence.GlobalId;
import edu.harvard.iq.dataverse.persistence.dataset.Dataset;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetField;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetFieldType;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetFieldTypeRepository;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetVersion;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;
import edu.harvard.iq.dataverse.persistence.harvest.HarvestingClient;
import edu.harvard.iq.dataverse.search.index.IndexServiceBean;
import edu.harvard.iq.dataverse.validation.DatasetFieldValidationService;
import edu.harvard.iq.dataverse.validation.field.FieldValidationResult;

@ExtendWith(MockitoExtension.class)
class ImportServiceBeanTest {

    @Mock
    private EntityManager em;

    @Mock
    private EjbDataverseEngine engineSvc;

    @Mock
    private DatasetService datasetService;

    @Mock
    private HarvestedJsonParser harvestedJsonParser;

    @Mock
    private DatasetFieldValidationService fieldValidationService;
    
    @Mock
    private DatasetFieldTypeRepository typeRepository;

    @Mock
    private IndexServiceBean indexService;

    @Mock
    private OAIRecordServiceBean oaiRecordService;

    @InjectMocks
    private ImportServiceBean importServiceBean;

    private DataverseRequest dataverseRequest;
    private HarvestingClient harvestingClient;
    private Dataverse dataverse;
    private String harvestIdentifier;
    private String jsonMetadata;

    @BeforeEach
    void setUp() {
        // Setup common test data
        dataverseRequest = mock(DataverseRequest.class);
        dataverse = new Dataverse();
        dataverse.setId(1L);
        dataverse.setAlias("testDataverse");

        harvestingClient = new HarvestingClient();
        harvestingClient.setDataverse(dataverse);

        harvestIdentifier = "test:123";
        jsonMetadata = "{\"datasetVersion\":{\"metadataBlocks\":{}}}";
    }

    @Test
    void shouldRemoveInvalidFieldsWhenImportingDataverseJson() throws Exception {
        // Given
        Dataset dataset = createDatasetWithInvalidFields();
        DatasetVersion datasetVersion = dataset.getLatestVersion();

        DatasetField invalidField = createDatasetField("invalidField");
        DatasetField validField = createDatasetField("validField");
        DatasetField parentField = createDatasetField("parentField");
        DatasetField childValidField = createDatasetField("childValidField");
        DatasetField childInvalidField = createDatasetField("childInvalidField");

        List<DatasetField> childFields = new ArrayList<>(asList(childValidField, childInvalidField));

        parentField.getChildren().addAll(childFields);
        
        List<DatasetField> datasetFields = new ArrayList<>(asList(validField, invalidField, parentField));
        datasetVersion.setDatasetFields(datasetFields);

        FieldValidationResult invalidFieldResult1 = mock(FieldValidationResult.class);
        when(invalidFieldResult1.getField()).thenReturn(invalidField);
        FieldValidationResult invalidFieldResult2 = mock(FieldValidationResult.class);
        when(invalidFieldResult2.getField()).thenReturn(childInvalidField);
        List<FieldValidationResult> validationResults = asList(invalidFieldResult1, invalidFieldResult2);

        when(harvestedJsonParser.parseDataset(jsonMetadata)).thenReturn(dataset);
        when(datasetService.findByGlobalId(anyString())).thenReturn(null);
        when(fieldValidationService.validateFieldsOfDatasetVersion(datasetVersion))
                .thenReturn(validationResults);
        when(engineSvc.submit(any(CreateHarvestedDatasetCommand.class))).thenReturn(dataset);

        // When
        Dataset result = importServiceBean.doImportHarvestedDataset(
                dataverseRequest,
                harvestingClient,
                harvestIdentifier,
                HarvestImporterType.DATAVERSE_JSON,
                jsonMetadata
        );

        // Then
        Assertions.assertThat(result).isNotNull();
        Assertions.assertThat(datasetVersion.getDatasetFields())
                .hasSize(2);
        Assertions.assertThat(checkIfContainsNotPersistedDataField(datasetVersion.getDatasetFields(), validField))
                .isTrue();
        Assertions.assertThat(checkIfContainsNotPersistedDataField(datasetVersion.getDatasetFields(), parentField))
                .isTrue();
        Assertions.assertThat(checkIfContainsNotPersistedDataField(datasetVersion.getDatasetFields(), invalidField))
                .isFalse();

        Assertions.assertThat(parentField.getDatasetFieldsChildren()).hasSize(1);
        Assertions.assertThat(checkIfContainsNotPersistedDataField(parentField.getDatasetFieldsChildren(), childValidField))
                 .isTrue();
        Assertions.assertThat(checkIfContainsNotPersistedDataField(parentField.getDatasetFieldsChildren(), childInvalidField))
                 .isFalse();
        
    }

    @Test
    void doDeleteHarvestedDataset() throws Exception {
        // given
        Dataset dataset = createDatasetWithInvalidFields();
        when(datasetService.getDatasetByHarvestInfo(dataverse, harvestIdentifier)).thenReturn(dataset);
        when(em.merge(dataset)).thenReturn(dataset);

        // when
        boolean deleted = importServiceBean.doDeleteHarvestedDataset(
                dataverseRequest, harvestingClient, harvestIdentifier);

        // then
        Assertions.assertThat(deleted).isTrue();
        verify(indexService).deleteHarvestedDocuments(dataset);
        verify(engineSvc).submit(any(DeleteDatasetCommand.class));
    }

    @Test
    void doDeleteHarvestedDataset__marksOaiRecordsAsRemoved() throws Exception {
        // given
        Dataset dataset = createDatasetWithInvalidFields();
        when(datasetService.getDatasetByHarvestInfo(dataverse, harvestIdentifier)).thenReturn(dataset);
        when(em.merge(dataset)).thenReturn(dataset);

        // when
        importServiceBean.doDeleteHarvestedDataset(dataverseRequest, harvestingClient, harvestIdentifier);

        // then
        verify(oaiRecordService).markOaiRecordsAsRemoved("doi:10.5072/FK2/TEST123");
    }

    @Test
    void doDeleteHarvestedDataset__notHarvestedDataset() throws Exception {
        // given
        when(datasetService.getDatasetByHarvestInfo(dataverse, harvestIdentifier)).thenReturn(null);

        // when
        boolean deleted = importServiceBean.doDeleteHarvestedDataset(
                dataverseRequest, harvestingClient, harvestIdentifier);

        // then
        Assertions.assertThat(deleted).isFalse();
        verifyNoInteractions(indexService, engineSvc, oaiRecordService);
    }

    @Test
    void doImportHarvestedDataset__dataciteXml() throws Exception {
        // given
        Dataset dataset = createDatasetWithInvalidFields();
        String xml = "<resource xmlns=\"http://datacite.org/schema/kernel-4\">"
                + "<identifier identifierType=\"DOI\">10.5072/FK2/TEST123</identifier>"
                + "<titles><title>Harvested title</title></titles>"
                + "</resource>";
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        when(harvestedJsonParser.parseDataset(json.capture())).thenReturn(dataset);
        when(datasetService.findByGlobalId(anyString())).thenReturn(null);
        when(engineSvc.submit(any(CreateHarvestedDatasetCommand.class))).thenReturn(dataset);

        // when
        Dataset result = importServiceBean.doImportHarvestedDataset(dataverseRequest, harvestingClient,
                harvestIdentifier, HarvestImporterType.DATACITE, xml);

        // then
        Assertions.assertThat(result).isSameAs(dataset);
        Assertions.assertThat(result.getHarvestedFrom()).isSameAs(harvestingClient);
        Assertions.assertThat(result.getHarvestIdentifier()).isEqualTo(harvestIdentifier);
        Assertions.assertThat(json.getValue())
                .contains("\"authority\": \"10.5072\"")
                .contains("\"identifier\": \"FK2/TEST123\"")
                .contains("Harvested title");
    }

    @Test
    void doImportHarvestedDataset__datasetDto_sourceUpdateTime() throws Exception {
        // given
        Dataset dataset = createDatasetWithInvalidFields();
        Date sourceUpdateTime = new Date(1711472500000L);
        when(harvestedJsonParser.parseDataset(anyString())).thenReturn(dataset);
        when(datasetService.findByGlobalId(anyString())).thenReturn(null);
        when(engineSvc.submit(any(CreateHarvestedDatasetCommand.class))).thenReturn(dataset);

        // when
        Dataset result = importServiceBean.doImportHarvestedDataset(dataverseRequest, harvestingClient,
                harvestIdentifier, new DatasetDTO(), sourceUpdateTime);

        // then
        Assertions.assertThat(result.getHarvestSourceUpdateTime()).isEqualTo(sourceUpdateTime);
    }

    private Dataset createDatasetWithInvalidFields() {
        Dataset dataset = new Dataset();
        dataset.setId(100L);
        dataset.setGlobalId(new GlobalId("doi:10.5072/FK2/TEST123"));

        DatasetVersion version = new DatasetVersion();
        version.setDataset(dataset);
        version.setVersionState(DatasetVersion.VersionState.RELEASED);

        dataset.setVersions(new ArrayList<>(asList(version)));

        return dataset;
    }

    private DatasetField createDatasetField(String fieldName) {
        DatasetField field = new DatasetField();
        DatasetFieldType fieldType = new DatasetFieldType();
        fieldType.setName(fieldName);
        field.setDatasetFieldType(fieldType);
        return field;
    }
    
    private boolean checkIfContainsNotPersistedDataField(List<DatasetField> fields, DatasetField field) {
    	for (DatasetField datasetField:fields) {
    		if (datasetField == field) {
    			return true;
    		}
    	}
    	return false;
    }
}
