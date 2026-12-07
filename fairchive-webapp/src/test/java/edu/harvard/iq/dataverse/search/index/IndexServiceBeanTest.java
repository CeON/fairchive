package edu.harvard.iq.dataverse.search.index;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static java.util.Arrays.asList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class IndexServiceBeanTest {

    @InjectMocks
    private IndexServiceBean indexService;

    @Mock
    private SolrIndexServiceBean solrIndexService;

    @Test
    void getDataversePathsFromSegments() {
        // given
        List<String> segments = asList("1", "23", "456", "7890");

        // when
        List<String> paths = new IndexServiceBean().getDataversePathsFromSegments(segments);

        // then
        assertThat(paths).containsExactlyInAnyOrder("/1", "/1/23", "/1/23/456", "/1/23/456/7890");
    }

    @Test
    void deleteHarvestedDocuments__byIds() {
        // when
        indexService.deleteHarvestedDocuments(10L, asList(11L, 12L));

        // then
        verify(solrIndexService).deleteMultipleSolrIds(asList("dataset_10", "datafile_11", "datafile_12"));
    }
}
