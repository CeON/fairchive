package edu.harvard.iq.dataverse.harvest.client;

import edu.harvard.iq.dataverse.harvest.client.DataciteReconciliation.RecordStatus;
import edu.harvard.iq.dataverse.persistence.dataset.HarvestedDatasetState;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Date;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.assertj.core.api.Assertions.assertThat;

class DataciteReconciliationTest {

    private static final String UPDATED = "2024-03-26T17:01:40.000Z";

    // -------------------- TESTS --------------------

    @Test
    void classify__notHarvested() {
        // given
        DataciteReconciliation reconciliation = new DataciteReconciliation(emptyList(), emptyList());

        // when
        RecordStatus status = reconciliation.classify("10.18150/abc", UPDATED);

        // then
        assertThat(status).isEqualTo(RecordStatus.NEW);
    }

    @Test
    void classify__sameUpdateTime() {
        // given
        DataciteReconciliation reconciliation = givenHarvested("10.18150/abc", date(UPDATED));

        // when
        RecordStatus status = reconciliation.classify("10.18150/abc", UPDATED);

        // then
        assertThat(status).isEqualTo(RecordStatus.UNCHANGED);
    }

    @Test
    void classify__sameUpdateTimeReadFromDatabase() {
        // given
        DataciteReconciliation reconciliation = givenHarvested("10.18150/abc", new Timestamp(date(UPDATED).getTime()));

        // when
        RecordStatus status = reconciliation.classify("10.18150/abc", UPDATED);

        // then
        assertThat(status).isEqualTo(RecordStatus.UNCHANGED);
    }

    @Test
    void classify__differentUpdateTime() {
        // given
        DataciteReconciliation reconciliation = givenHarvested("10.18150/abc", date("2020-01-01T00:00:00Z"));

        // when
        RecordStatus status = reconciliation.classify("10.18150/abc", UPDATED);

        // then
        assertThat(status).isEqualTo(RecordStatus.CHANGED);
    }

    @Test
    void classify__updateTimeNotRecorded() {
        // given
        DataciteReconciliation reconciliation = givenHarvested("10.18150/abc", null);

        // when
        RecordStatus status = reconciliation.classify("10.18150/abc", UPDATED);

        // then
        assertThat(status).isEqualTo(RecordStatus.CHANGED);
    }

    @Test
    void classify__unreadableUpdateTime() {
        // given
        DataciteReconciliation reconciliation = givenHarvested("10.18150/abc", date(UPDATED));

        // when
        RecordStatus status = reconciliation.classify("10.18150/abc", "yesterday");

        // then
        assertThat(status).isEqualTo(RecordStatus.CHANGED);
    }

    @Test
    void classify__doiCaseIgnored() {
        // given
        DataciteReconciliation reconciliation = givenHarvested("10.18150/ABC", date(UPDATED));

        // when
        RecordStatus status = reconciliation.classify("10.18150/abc", UPDATED);

        // then
        assertThat(status).isEqualTo(RecordStatus.UNCHANGED);
    }

    @Test
    void classify__secondTime() {
        // given
        DataciteReconciliation reconciliation = new DataciteReconciliation(emptyList(), emptyList());
        reconciliation.classify("10.18150/abc", UPDATED);

        // when
        RecordStatus status = reconciliation.classify("10.18150/ABC", UPDATED);

        // then
        assertThat(status).isEqualTo(RecordStatus.DUPLICATE);
    }

    @Test
    void classify__excludedDoiCaseIgnored() {
        // given
        DataciteReconciliation reconciliation = new DataciteReconciliation(emptyList(), singletonList("10.18150/ABC"));

        // when
        RecordStatus status = reconciliation.classify("10.18150/abc", UPDATED);

        // then
        assertThat(status).isEqualTo(RecordStatus.EXCLUDED);
    }

    @Test
    void isExcluded__excludedDoiCaseIgnored() {
        // given
        DataciteReconciliation reconciliation = new DataciteReconciliation(emptyList(), singletonList("10.18150/ABC"));

        // when & then
        assertThat(reconciliation.isExcluded("10.18150/abc")).isTrue();
    }

    @Test
    void isExcluded__otherDoi() {
        // given
        DataciteReconciliation reconciliation = new DataciteReconciliation(emptyList(), singletonList("10.18150/ABC"));

        // when & then
        assertThat(reconciliation.isExcluded("10.18150/def")).isFalse();
    }

    @Test
    void getRemoved__excludedAlthoughFound() {
        // given
        HarvestedDatasetState harvested = new HarvestedDatasetState(1L, "10.18150/abc", date(UPDATED));
        DataciteReconciliation reconciliation = new DataciteReconciliation(singletonList(harvested),
                singletonList("10.18150/ABC"));
        reconciliation.classify("10.18150/abc", UPDATED);

        // when & then
        assertThat(reconciliation.getRemoved()).containsExactly(harvested);
    }

    @Test
    void getRemoved() {
        // given
        HarvestedDatasetState found = new HarvestedDatasetState(1L, "10.18150/found", date(UPDATED));
        HarvestedDatasetState notFound = new HarvestedDatasetState(2L, "10.18150/gone", date(UPDATED));
        DataciteReconciliation reconciliation = new DataciteReconciliation(asList(found, notFound), emptyList());
        reconciliation.classify("10.18150/FOUND", UPDATED);

        // when & then
        assertThat(reconciliation.getRemoved()).containsExactly(notFound);
    }

    @Test
    void getRemoved__nothingFound() {
        // given
        HarvestedDatasetState harvested = new HarvestedDatasetState(1L, "10.18150/abc", date(UPDATED));
        DataciteReconciliation reconciliation = new DataciteReconciliation(singletonList(harvested), emptyList());

        // when & then
        assertThat(reconciliation.getRemoved()).containsExactly(harvested);
    }

    @Test
    void toUpdateTime() {
        // when & then
        assertThat(DataciteReconciliation.toUpdateTime("2020-07-27T13:15:54Z"))
                .isEqualTo(date("2020-07-27T13:15:54Z"));
    }

    @Test
    void toUpdateTime__missing() {
        // when & then
        assertThat(DataciteReconciliation.toUpdateTime(null)).isNull();
    }

    @Test
    void toUpdateTime__unreadable() {
        // when & then
        assertThat(DataciteReconciliation.toUpdateTime("2020-07-27")).isNull();
    }

    // -------------------- PRIVATE --------------------

    private static DataciteReconciliation givenHarvested(String doi, Date sourceUpdateTime) {
        return new DataciteReconciliation(
                singletonList(new HarvestedDatasetState(1L, doi, sourceUpdateTime)), emptyList());
    }

    private static Date date(String iso) {
        return Date.from(Instant.parse(iso));
    }
}
