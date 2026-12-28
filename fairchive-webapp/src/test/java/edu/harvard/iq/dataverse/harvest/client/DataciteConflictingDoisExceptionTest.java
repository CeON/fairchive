package edu.harvard.iq.dataverse.harvest.client;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static java.util.Arrays.asList;
import static java.util.stream.Collectors.toList;
import static org.assertj.core.api.Assertions.assertThat;

public class DataciteConflictingDoisExceptionTest {

    // -------------------- TESTS --------------------

    @Test
    public void getDoisShown__allShown() {
        // given
        DataciteConflictingDoisException exception = new DataciteConflictingDoisException(
                asList("10.5072/a", "10.5072/b"));

        // when & then
        assertThat(exception.getDoisShown()).isEqualTo("10.5072/a, 10.5072/b");
    }

    @Test
    public void getDoisShown__tooManyToShow() {
        // given
        List<String> dois = IntStream.rangeClosed(1, 25).mapToObj(i -> "10.5072/" + i).collect(toList());
        DataciteConflictingDoisException exception = new DataciteConflictingDoisException(dois);

        // when & then
        assertThat(exception.getDoisShown())
                .startsWith("10.5072/1, ")
                .endsWith(", 10.5072/20, ... (+5)");
    }

    @Test
    public void getMessage__namesAllDois() {
        // given
        List<String> dois = IntStream.rangeClosed(1, 25).mapToObj(i -> "10.5072/" + i).collect(toList());

        // when
        DataciteConflictingDoisException exception = new DataciteConflictingDoisException(dois);

        // then
        assertThat(exception.getMessage()).isEqualTo("These DOIs are both to import and to exclude: "
                + String.join(", ", dois) + ". Remove them from one of the lists.");
    }
}
