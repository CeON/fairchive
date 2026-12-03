package edu.harvard.iq.dataverse;

import static edu.harvard.iq.dataverse.persistence.dataverse.DataverseVersion.State.RELEASED;
import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.OnRequestCollectionsDefaultParentAlias;
import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.ReadonlyMode;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.common.collect.Lists;

import edu.harvard.iq.dataverse.DataverseHeaderFragment.Breadcrumb;
import edu.harvard.iq.dataverse.actionlogging.ActionLogServiceBean;
import edu.harvard.iq.dataverse.dataverse.DataverseService;
import edu.harvard.iq.dataverse.mail.confirmemail.ConfirmEmailServiceBean;
import edu.harvard.iq.dataverse.persistence.GlobalId;
import edu.harvard.iq.dataverse.persistence.datafile.DataFile;
import edu.harvard.iq.dataverse.persistence.datafile.FileMetadata;
import edu.harvard.iq.dataverse.persistence.dataset.Dataset;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetField;
import edu.harvard.iq.dataverse.persistence.dataset.DatasetFieldType;
import edu.harvard.iq.dataverse.persistence.dataset.FieldType;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;
import edu.harvard.iq.dataverse.persistence.dataverse.DataverseVersion;
import edu.harvard.iq.dataverse.persistence.user.AuthenticatedUser;
import edu.harvard.iq.dataverse.persistence.user.UserNotificationRepository;
import edu.harvard.iq.dataverse.settings.SettingsServiceBean;
import edu.harvard.iq.dataverse.users.SamlSessionRegistry;
import edu.harvard.iq.dataverse.util.SystemConfig;

@ExtendWith(MockitoExtension.class)
public class DataverseHeaderFragmentTest {
	
    private SettingsServiceBean settings;
    private DataverseHeaderFragment headerFragment;
    private DataverseSession session;
    private DataverseService dataverseService;
    private ConfirmEmailServiceBean confirmEmailServiceBean;
    private PermissionsWrapper permissionsWrapper; 
    
    @BeforeEach
    void setUp() {
    	
    	this.settings = Mockito.mock(SettingsServiceBean.class);
    	final SystemConfig config = new SystemConfig(this.settings);
    	this.session = new DataverseSession(Mockito.mock(ActionLogServiceBean.class), config);
    	this.dataverseService = Mockito.mock(DataverseService.class);
    	this.confirmEmailServiceBean = Mockito.mock(ConfirmEmailServiceBean.class);
    	this.permissionsWrapper = Mockito.mock(PermissionsWrapper.class);
    	
    	this.headerFragment = new DataverseHeaderFragment(
    			this.dataverseService,
    			this.permissionsWrapper,
    			config,
    			Mockito.mock(DataFileServiceBean.class),
    			this.session,
    			Mockito.mock(NavigationWrapper.class),
    			Mockito.mock(UserNotificationRepository.class),
    			this.confirmEmailServiceBean,
    			Mockito.mock(WidgetWrapper.class),
    			Mockito.mock(SamlSessionRegistry.class)
    			);
    }

    // -------------------- TESTS --------------------

    @Test
    void initBreadcrumbsForFileMetadata() {
        // given
        Dataverse rootDataverse = buildDataverse("root", "root name", null);
        Dataverse dataverse = buildDataverse("dvalias", "DV name", rootDataverse);
        Dataset dataset = buildDataset("ds title", dataverse);
        DataFile datafile = buildDataFile(101L, "filename.txt", dataset);
        // when
        headerFragment.initBreadcrumbsForFileMetadata(datafile.getLatestFileMetadata());
        // then
        List<Breadcrumb> breadcumbs = headerFragment.getBreadcrumbs();

        assertThat(breadcumbs)
            .extracting(Breadcrumb::getUrl, Breadcrumb::getBreadcrumbText)
            .containsExactly(
                tuple("/dataverse/root", "root name"),
                tuple("/dataverse/dvalias", "DV name"),
                tuple("/dataset.xhtml?persistentId=doi:10.1000/ABC&version=DRAFT", "ds title"),
                tuple("/file.xhtml?fileId=101&version=DRAFT", "filename.txt"));
    }

    @Test
    void initBreadcrumbs() {
        // given
        Dataverse rootDataverse = buildDataverse("root", "root name", null);
        Dataset dataset = buildDataset("ds title", rootDataverse);
        DataFile datafile = buildDataFile(101L, "filename.txt", dataset);
        // when
        headerFragment.initBreadcrumbs(datafile);
        // then
        List<Breadcrumb> breadcumbs = headerFragment.getBreadcrumbs();

        assertThat(breadcumbs)
            .extracting(Breadcrumb::getUrl, Breadcrumb::getBreadcrumbText)
            .containsExactly(
                tuple("/dataverse/root", "root name"),
                tuple("/dataset.xhtml?persistentId=doi:10.1000/ABC", "ds title"),
                tuple("/file.xhtml?fileId=101", "filename.txt"));
    }
    
    @Test
    void display_AddDatasetButton() {
    	
    	assertThat(this.headerFragment.displayAddDatasetButton()).isTrue();
    	assertThat(this.headerFragment.displayAddDatasetAddCollectionDropDown()).isFalse();
    	
    	when(this.settings.isTrueForKey(eq(ReadonlyMode))).thenReturn(true);
    	
    	assertThat(this.headerFragment.displayAddDatasetButton()).isFalse();
    	assertThat(this.headerFragment.displayAddDatasetAddCollectionDropDown()).isFalse();
    }
    
    @Test
    void display_AddDatasetAndCollectionButton() {
    	
    	assertThat(this.headerFragment.displayAddDatasetButton()).isTrue();
    	assertThat(this.headerFragment.displayAddDatasetAddCollectionDropDown()).isFalse();
    	
    	when(this.settings.getValueForKey(eq(OnRequestCollectionsDefaultParentAlias))).
    		thenReturn("alias1");
    	
    	assertThat(this.headerFragment.displayAddDatasetButton()).isTrue();
    	assertThat(this.headerFragment.displayAddDatasetAddCollectionDropDown()).isFalse();
    	
    	when(this.dataverseService.findByAlias(eq("alias1"))).
    		thenReturn(Optional.of(new Dataverse()));
    	
    	assertThat(this.headerFragment.displayAddDatasetButton()).isFalse();
    	assertThat(this.headerFragment.displayAddDatasetAddCollectionDropDown()).isTrue();
    	
    	this.session.logIn(new AuthenticatedUser());
    	
    	when(this.confirmEmailServiceBean.hasEffectivelyUnconfirmedMail(any(AuthenticatedUser.class))).
    		thenReturn(false);
    	
    	assertThat(this.headerFragment.displayAddDatasetButton()).isTrue();
    	assertThat(this.headerFragment.displayAddDatasetAddCollectionDropDown()).isFalse();
    	
    	when(this.permissionsWrapper.canIssueCreateDataverseCommand(any(Dataverse.class))).
    		thenReturn(true);
    	
    	assertThat(this.headerFragment.displayAddDatasetButton()).isFalse();
    	assertThat(this.headerFragment.displayAddDatasetAddCollectionDropDown()).isTrue();
    }

    // -------------------- PRIVATE --------------------

    private Dataverse buildDataverse(String alias, String name, Dataverse owner) {
        Dataverse dataverse = new Dataverse();
        DataverseVersion version = dataverse.addVersion(RELEASED);
        version.setAlias(alias);
        version.setName(name);
        dataverse.setOwner(owner);
        return dataverse;
    }

    private Dataset buildDataset(String title, Dataverse owner) {
        Dataset dataset = new Dataset();
        dataset.setGlobalId(new GlobalId("doi", "10.1000", "ABC"));
        DatasetFieldType titleFieldType = new DatasetFieldType("title", FieldType.TEXT, false);
        DatasetField titleField = new DatasetField();
        titleField.setDatasetFieldType(titleFieldType);
        titleField.setValue(title);
        dataset.getLatestVersion().setDatasetFields(Lists.newArrayList(titleField));
        dataset.setOwner(owner);
        return dataset;
    }

    private DataFile buildDataFile(Long id, String label, Dataset owner) {
        DataFile datafile = new DataFile();
        FileMetadata fileMetadata = new FileMetadata();
        fileMetadata.setLabel(label);
        fileMetadata.setDatasetVersion(owner.getLatestVersion());
        fileMetadata.setDataFile(datafile);
        datafile.getFileMetadatas().add(fileMetadata);
        datafile.setId(id);
        datafile.setOwner(owner);
        
        return datafile;
    }
}
