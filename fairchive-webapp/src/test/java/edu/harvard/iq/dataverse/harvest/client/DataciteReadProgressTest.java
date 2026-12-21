package edu.harvard.iq.dataverse.harvest.client;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class DataciteReadProgressTest {

    // -------------------- TESTS --------------------

    @Test
    public void isTotalKnown__beforeTotalFound() {
        // given
        DataciteReadProgress progress = new DataciteReadProgress();

        // when & then
        assertThat(progress.isTotalKnown()).isFalse();
    }

    @Test
    public void isTotalKnown__afterTotalFound() {
        // given
        DataciteReadProgress progress = new DataciteReadProgress();

        // when
        progress.totalFound(0);

        // then
        assertThat(progress.isTotalKnown()).isTrue();
    }

    @Test
    public void getChecked__sumsCheckedRecords() {
        // given
        DataciteReadProgress progress = new DataciteReadProgress();
        progress.totalFound(2500);

        // when
        progress.recordsChecked(1000);
        progress.recordsChecked(1000);

        // then
        assertThat(progress.getChecked()).isEqualTo(2000);
    }

    @Test
    public void getChecked__neverAboveTotal() {
        // given
        DataciteReadProgress progress = new DataciteReadProgress();
        progress.totalFound(1500);

        // when
        progress.recordsChecked(1600);

        // then
        assertThat(progress.getChecked()).isEqualTo(1500);
    }

    @Test
    public void isStopped__newProgress_notStopped() {
        // given
        DataciteReadProgress progress = new DataciteReadProgress();

        // when & then
        assertThat(progress.isStopped()).isFalse();
    }

    @Test
    public void isStopped__afterStop() {
        // given
        DataciteReadProgress progress = new DataciteReadProgress();

        // when
        progress.stop();

        // then
        assertThat(progress.isStopped()).isTrue();
    }
}
