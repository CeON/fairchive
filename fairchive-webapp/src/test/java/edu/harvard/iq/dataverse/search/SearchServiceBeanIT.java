package edu.harvard.iq.dataverse.search;

import com.google.common.collect.Lists;
import edu.harvard.iq.dataverse.DataverseDao;
import edu.harvard.iq.dataverse.arquillian.arquillianexamples.WebappArquillianDeployment;
import edu.harvard.iq.dataverse.arquillian.facesmock.FacesContextMocker;
import edu.harvard.iq.dataverse.authorization.AuthenticationServiceBean;
import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.persistence.dataverse.Dataverse;
import edu.harvard.iq.dataverse.persistence.group.IpAddress;
import edu.harvard.iq.dataverse.persistence.user.GuestUser;
import edu.harvard.iq.dataverse.search.SearchServiceBean.SortOrder;
import edu.harvard.iq.dataverse.search.query.SearchForTypes;
import edu.harvard.iq.dataverse.search.query.SearchObjectType;
import edu.harvard.iq.dataverse.search.response.DvObjectCounts;
import edu.harvard.iq.dataverse.search.response.FacetCategory;
import edu.harvard.iq.dataverse.search.response.FacetLabel;
import edu.harvard.iq.dataverse.search.response.PublicationStatusCounts;
import edu.harvard.iq.dataverse.search.response.SolrQueryResponse;
import edu.harvard.iq.dataverse.search.response.SolrSearchResult;
import edu.harvard.iq.dataverse.search.response.SolrSearchLocationResult;
import edu.harvard.iq.dataverse.search.response.GeoPoint;
import org.apache.commons.lang3.StringUtils;
import org.apache.solr.client.solrj.SolrServerException;
import org.jboss.arquillian.transaction.api.annotation.TransactionMode;
import org.jboss.arquillian.transaction.api.annotation.Transactional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.inject.Inject;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;


/**
 * @author madryk
 */
@Transactional(TransactionMode.ROLLBACK)
public class SearchServiceBeanIT extends WebappArquillianDeployment {

    @Inject
    private SearchServiceBean searchService;

    @Inject
    private DataverseDao dataverseDao;

    @Inject
    private AuthenticationServiceBean authenticationServiceBean;

    @Inject
    private SolrIndexCleaner solrIndexCleaner;


    private DataverseRequest adminDataverseRequest;
    private DataverseRequest guestDataverseRequest;


    @BeforeEach
    public void init() throws SolrServerException, IOException {
        adminDataverseRequest = new DataverseRequest(authenticationServiceBean.getAdminUser(), IpAddress.valueOf("127.0.0.1"));
        guestDataverseRequest = new DataverseRequest(GuestUser.get(), IpAddress.valueOf("127.0.0.1"));

        FacesContextMocker.mockServletRequest();
        solrIndexCleaner.cleanupSolrIndex();
    }

    // -------------------- TESTS --------------------

    @Test
    public void search__with_query() throws SearchException {
        // given
        List<Dataverse> dataverses = Collections.singletonList(dataverseDao.findRootDataverse());

        // when & then
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "title:only", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.desc, 0, 20, false),
                "dataset_66_draft", "dataset_69");
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "only", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.desc, 0, 20, false),
                "dataset_66_draft", "dataset_69");
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "dateOfDeposit:2019", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.desc, 0, 20, false),
                "dataset_66_draft", "dataset_69", "dataset_52_draft");
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "doi:10.18150/FK2/MLXK1N", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.desc, 0, 20, false),
                "dataset_52_draft");

    }

    @Test
    public void search__with_filters() throws SearchException {
        // given
        List<Dataverse> dataverses = Collections.singletonList(dataverseDao.findRootDataverse());
        List<String> filters1 = Lists.newArrayList(
                "publicationStatus: Published");
        List<String> filters2 = Lists.newArrayList(
                "authorName_ss: \"Some author name\"");
        List<String> filters3 = Lists.newArrayList(
                "fileTypeGroupFacet: ZIP");

        // when & then
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", SearchForTypes.all(), filters1, "dateSort", SortOrder.desc, 0, 20, false),
                "dataset_74", "dataset_73", "dataset_72", "dataset_57", "dataset_101", "dataset_102",
                "dataset_56", "dataset_69", "dataverse_23", "dataverse_22", "dataverse_21", "dataverse_20", "dataverse_19");
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", SearchForTypes.all(), filters2, "dateSort", SortOrder.desc, 0, 20, false),
                "dataset_66_draft", "dataset_69", "dataset_52_draft");
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", SearchForTypes.all(), filters3, "dateSort", SortOrder.desc, 0, 20, false),
                "datafile_55_draft", "datafile_53_draft", "datafile_58_draft");
    }

    @Test
    public void search__with_dv_object_filter() throws SearchException {
        // given
        List<Dataverse> dataverses = Collections.singletonList(dataverseDao.findRootDataverse());
        SearchForTypes dataverseOnlyFilters = SearchForTypes.byTypes(SearchObjectType.DATAVERSES);
        SearchForTypes filesOnlyFilters = SearchForTypes.byTypes(SearchObjectType.FILES);
        SearchForTypes datasetsAndFilesFilters = SearchForTypes.byTypes(SearchObjectType.DATASETS, SearchObjectType.FILES);

        // when & then
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", dataverseOnlyFilters, Collections.emptyList(), "dateSort", SortOrder.desc, 0, 20, false),
                "dataverse_51", "dataverse_68", "dataverse_23", "dataverse_22", "dataverse_21", "dataverse_20", "dataverse_19", "dataverse_67");
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", filesOnlyFilters, Collections.emptyList(), "dateSort", SortOrder.desc, 0, 20, false),
                "datafile_55_draft", "datafile_53_draft", "datafile_58_draft");
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", datasetsAndFilesFilters, Collections.emptyList(), "dateSort", SortOrder.desc, 0, 20, false),
                "dataset_74", "dataset_73", "dataset_72", "dataset_57", "dataset_101", "dataset_102", "dataset_56_draft", "dataset_56",
                "dataset_66_draft", "dataset_69", "dataset_71_draft", "datafile_55_draft",
                "datafile_53_draft", "datafile_58_draft", "dataset_52_draft");
    }

    @Test
    public void search__with_sorting() throws SearchException {
        // given
        List<Dataverse> dataverses = Collections.singletonList(dataverseDao.findRootDataverse());

        // when & then
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.desc, 0, 20, false),
                "dataset_74", "dataset_73", "dataset_72", "dataset_57", "dataset_101", "dataset_102", "dataset_56_draft", "dataset_56", "dataset_66_draft", "dataset_69",
                "dataset_71_draft",
                "datafile_55_draft", "datafile_53_draft", // both have the same create date
                "datafile_58_draft",
                "dataset_52_draft", "dataverse_51", "dataverse_68", "dataverse_23", "dataverse_22", "dataverse_21");
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.asc, 0, 20, false),
                "dataverse_67", "dataverse_19", "dataverse_20", "dataverse_21", "dataverse_22", "dataverse_23",
                "dataverse_68", "dataverse_51", "dataset_52_draft",
                "datafile_58_draft",
                "datafile_55_draft", "datafile_53_draft", // both have the same create date
                "dataset_66_draft", "dataset_69", "dataset_71_draft", "dataset_56_draft", "dataset_56", "dataset_57", "dataset_101", "dataset_102");
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", SearchForTypes.all(), Collections.emptyList(), "nameSort", SortOrder.asc, 0, 30, false),
                SolrSearchResult::getNameSort,
                "dataverse_21",         // Andromeda
                "dataset_57",           // Dataset with versions (ver2)
                "dataset_66_draft",     // Draft only dataset
                "dataset_69",           // draft + release versions
                "dataset_52_draft",     // Draft with files
                "dataverse_19",         // Own Metadatablock Dataverse
                "dataverse_23",         // Papo
                "datafile_58_draft",    // restricted.zip
                "dataverse_68",         // subDataverse
                "datafile_55_draft",    // testfile1.zip
                "datafile_53_draft",    // testfile6.zip
                "dataverse_51",         // Unreleased Dataverse
                "dataverse_20",         // Wally
                "dataverse_67",         // withoutData
                "dataverse_22",         // Zebra
                "dataset_56_draft",     // null
                "dataset_56",           // null
                "dataset_71_draft",     // null
                "dataset_72",           // null
                "dataset_73",           // null
                "dataset_74",           // null
                "dataset_101",          // null
                "dataset_102");         // null
    }

    @Test
    public void search__with_paging() throws SearchException {
        // given
        List<Dataverse> dataverses = Collections.singletonList(dataverseDao.findRootDataverse());

        // when & then

        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.desc, 0, 6, false),
                "dataset_74", "dataset_73", "dataset_72", "dataset_57", "dataset_101", "dataset_102");
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.desc, 2, 1, false),
                "dataset_72");
        assertSearchResultIds(searchService.search(adminDataverseRequest, dataverses, "*", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.desc, 8, 100, false),
                "dataset_66_draft", "dataset_69", "dataset_71_draft", "datafile_55_draft", "datafile_53_draft", "datafile_58_draft", "dataset_52_draft",
                "dataverse_51", "dataverse_68", "dataverse_23", "dataverse_22", "dataverse_21", "dataverse_20",
                "dataverse_19", "dataverse_67");
    }

    @Test
    public void search__by_guest_user() throws SearchException {
        // when
        SolrQueryResponse searchResponse = searchService.search(guestDataverseRequest, Collections.singletonList(dataverseDao.findRootDataverse()),
                "*", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.desc, 0, 20, false);

        // then
        assertSearchResultIds(searchResponse, "dataset_74", "dataset_73", "dataset_72", "dataset_57", "dataset_101",
                "dataset_102", "dataset_56", "dataset_69", "dataverse_23", "dataverse_22", "dataverse_21", "dataverse_20", "dataverse_19");
    }

    @Test
    public void search__query_all() throws SearchException {

        // when
        SolrQueryResponse searchResponse = searchService.search(adminDataverseRequest, Collections.singletonList(dataverseDao.findRootDataverse()),
                "*", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.desc, 0, 30, false);

        // then
        assertSearchResultIds(searchResponse, "dataset_74", "dataset_73", "dataset_72",
                "dataset_57", "dataset_101", "dataset_102",
                "dataset_56_draft", "dataset_56", "dataset_66_draft", "dataset_69", "dataset_71_draft",
                "datafile_55_draft", "datafile_53_draft", "datafile_58_draft",
                "dataset_52_draft", "dataverse_51", "dataverse_68", "dataverse_23", "dataverse_22", "dataverse_21",
                "dataverse_20", "dataverse_19", "dataverse_67");

        assertThat(searchResponse.getNumResultsFound()).isEqualTo(23);
        assertThat(searchResponse.getResultsStart()).isEqualTo(0);

        assertThat(searchResponse.getSpellingSuggestionsByToken()).isEmpty();

        assertThat(searchResponse.getDvObjectCounts()).isEqualTo(new DvObjectCounts(8, 12, 3));
        assertThat(searchResponse.getPublicationStatusCounts()).isEqualTo(new PublicationStatusCounts(0, 9, 13, 7, 0));


        assertThat(searchResponse.getFilterQueriesActual())
                .containsExactlyInAnyOrder("dvObjectType:(dataverses OR datasets OR files)", "-entityId:1");


        List<FacetCategory> facets = searchResponse.getFacetCategoryList();
        assertThat(facets).extracting(FacetCategory::getName)
                .containsExactlyInAnyOrder("dvCategory", "publicationStatus", "publicationDate", "metadataSource",
                        "authorAffiliation_ss", "dateOfDeposit_ss", "subject_ss",
                        "authorName_ss", "fileAccess", "fileTag", "fileTypeGroupFacet", "license");

        FacetCategory dvCategoryFacet = extractFacetWithName(facets, "dvCategory");
        assertContainsFacetCount(dvCategoryFacet, "Journal", 1);
        assertContainsFacetCount(dvCategoryFacet, "Organization or Institution", 7);

        FacetCategory publicationStatusFacet = extractFacetWithName(facets, "publicationStatus");
        assertContainsFacetCount(publicationStatusFacet, "Draft", 7);
        assertContainsFacetCount(publicationStatusFacet, "Unpublished", 9);
        assertContainsFacetCount(publicationStatusFacet, "Published", 13);

        FacetCategory publicationDateFacet = extractFacetWithName(facets, "publicationDate");
        assertContainsFacetCount(publicationDateFacet, "2019", 9);

        FacetCategory authorAffilliationFacet = extractFacetWithName(facets, "authorAffiliation_ss");
        assertContainsFacetCount(authorAffilliationFacet, "author affiliation", 2);

        FacetCategory dateOfDepositFacet = extractFacetWithName(facets, "dateOfDeposit_ss");
        assertContainsFacetCount(dateOfDepositFacet, "2019", 3);

        FacetCategory subjectFacet = extractFacetWithName(facets, "subject_ss");
        assertContainsFacetCount(subjectFacet, "Arts and Humanities", 1);
        assertContainsFacetCount(subjectFacet, "Astronomy and Astrophysics", 2);

        FacetCategory authorNameFacet = extractFacetWithName(facets, "authorName_ss");
        assertContainsFacetCount(authorNameFacet, "Some author name", 3);

        FacetCategory fileAccessFacet = extractFacetWithName(facets, "fileAccess");
        assertContainsFacetCount(fileAccessFacet, "Public", 2);
        assertContainsFacetCount(fileAccessFacet, "Restricted", 1);

        FacetCategory fileTagFacet = extractFacetWithName(facets, "fileTag");
        assertContainsFacetCount(fileTagFacet, "Code", 2);

        FacetCategory fileTypeGroupFacet = extractFacetWithName(facets, "fileTypeGroupFacet");
        assertContainsFacetCount(fileTypeGroupFacet, "ZIP", 3);

    }

    @Test
    public void search__no_results() throws SearchException {

        // when
        SolrQueryResponse searchResponse = searchService.search(adminDataverseRequest, Collections.singletonList(dataverseDao.findRootDataverse()),
                "willDefenitelyNotExists", SearchForTypes.all(), Collections.emptyList(), "dateSort", SortOrder.desc, 0, 20, false);

        // then
        assertThat(searchResponse.getSolrSearchResults()).isEmpty();

        assertThat(searchResponse.getNumResultsFound()).isEqualTo(0L);
        assertThat(searchResponse.getResultsStart()).isEqualTo(0L);

        assertThat(searchResponse.getDvObjectCounts())
                .isEqualTo(DvObjectCounts.emptyDvObjectCounts());

        assertThat(searchResponse.getPublicationStatusCounts())
                .isEqualTo(PublicationStatusCounts.emptyPublicationStatusCounts());

        assertThat(searchResponse.getSpellingSuggestionsByToken()).hasSize(0);

        assertThat(searchResponse.getFacetCategoryList()).isEmpty();
    }

    @Test
    public void searchDatasetLocation() throws SearchException {

        // given
        List<String> filters = Lists.newArrayList("authorName_ss: \"Some author name\"");

        // when
        List<SolrSearchLocationResult> solrSearchMapResults = searchService.searchDatasetLocation(
                adminDataverseRequest,
                "*",
                filters);

        // then
        assertThat(solrSearchMapResults).hasSize(2);
        
        assertThat(solrSearchMapResults.get(0).getMarker())
                .isEqualTo(new GeoPoint(35.840585, 36.19439));
        assertThat(solrSearchMapResults.get(0).getDoi())
                .isEqualTo("doi:10.18150/FK2/QTVQKL");
        assertThat(solrSearchMapResults.get(0).getDatasetUrl())
                .isEqualTo("/dataset.xhtml?persistentId=doi:10.18150/FK2/QTVQKL&version=DRAFT");
        assertThat(solrSearchMapResults.get(0).getCustomData()).isEmpty();
    }

    @Test
    public void searchDatasetLocation__no_results() throws SearchException {

        // when
        List<SolrSearchLocationResult> solrSearchMapResults = searchService.searchDatasetLocation(adminDataverseRequest,
                "doi:10.18150/FK2/MLXK1N", Collections.emptyList());

        // then
        assertThat(solrSearchMapResults).isEmpty();
    }

    @Test
    public void countDatasetLocations_countsDatasetsNotMarkers() throws SearchException {

        // given
        List<String> filters = Lists.newArrayList("authorName_ss: \"Some author name\"");

        // when
        long count = searchService.countDatasetLocations(adminDataverseRequest, "*", filters);

        // then: searchDatasetLocation returns 2 markers here, both of one dataset
        assertThat(count).isEqualTo(1L);
    }

    @Test
    public void countDatasetLocations_zeroWithoutGeolocatedMatch() throws SearchException {

        // when
        long count = searchService.countDatasetLocations(adminDataverseRequest,
                "doi:10.18150/FK2/MLXK1N", Collections.emptyList());

        // then
        assertThat(count).isZero();
    }

    // -------------------- PRIVATE --------------------

    private void assertContainsFacetCount(FacetCategory actualFacet, String expectedName, long expectedCount) {
        FacetLabel actualFacetLabel = null;
        for (FacetLabel facetLabel: actualFacet.getFacetLabels()) {
            if (StringUtils.equals(facetLabel.getName(), expectedName)) {
                actualFacetLabel = facetLabel;
                break;
            }
        }
        assertThat(actualFacetLabel).isNotNull();
        assertThat(actualFacetLabel.getCount()).isEqualTo(expectedCount);
    }

    private FacetCategory extractFacetWithName(List<FacetCategory> facetCategories, String name) {
        return facetCategories.stream()
                .filter(f -> f.getName().equals(name))
                .findFirst()
                .orElseThrow(IllegalArgumentException::new);
    }

    /**
     * Asserts the results of a search sorted by date.
     */
    private void assertSearchResultIds(SolrQueryResponse queryResponse, String ... expectedSolrDocIds) {
        assertSearchResultIds(queryResponse, SolrSearchResult::getReleaseOrCreateDate, expectedSolrDocIds);
    }

    /**
     * Asserts the results and their order, except among the results of the
     * same sort value: their order in Solr changes when it merges the index
     * segments, which it does in the background.
     */
    private void assertSearchResultIds(SolrQueryResponse queryResponse, Function<SolrSearchResult, Object> sortValue,
                                       String ... expectedSolrDocIds) {
        List<SolrSearchResult> results = queryResponse.getSolrSearchResults();
        Map<String, Object> sortValues = new HashMap<>();
        results.forEach(result -> sortValues.put(result.getId(), sortValue.apply(result)));

        assertThat(results).extracting(SolrSearchResult::getId)
                .containsExactlyInAnyOrder(expectedSolrDocIds);
        assertThat(results).extracting(sortValue)
                .containsExactly(Arrays.stream(expectedSolrDocIds).map(sortValues::get).toArray());
    }
}
