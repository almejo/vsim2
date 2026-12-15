package cl.almejo.vsim.core.io;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.simulation.history.HistoryOverride;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** A circuit's own history settings in its file: optional, never a reason for a load to fail. */
class HistoryOverrideInFilesTest {

    private static final String HEAD = "{\"formatVersion\":7,\"kind\":\"circuit\",\"historyOverride\":";

    private final CircuitFormat format = new CircuitFormat(StandardComponentTypes.registry());

    @Test
    void anOverrideRoundTrips() throws CircuitFormatException {
        CircuitDocument document = new CircuitDocument();
        document.setHistoryOverride(Optional.of(new HistoryOverride(256, 20_000)));

        String json = format.write(document);

        assertThat(json).contains("\"historyOverride\"").contains("\"megabytes\" : 256")
                .contains("\"eventsPerPhoto\" : 20000");
        assertThat(format.read(json).historyOverride()).contains(new HistoryOverride(256, 20_000));
    }

    @Test
    void aCircuitWithoutOneWritesNothingNewAndSavesTheSameBytes() {
        assertThat(format.write(new CircuitDocument())).doesNotContain("historyOverride");
    }

    @Test
    void theFormatVersionStaysBecauseAnOlderReaderIgnoresTheField() throws Exception {
        CircuitDocument document = new CircuitDocument();
        document.setHistoryOverride(Optional.of(new HistoryOverride(256, 20_000)));
        String json = format.write(document);

        assertThat(CircuitFormat.FORMAT_VERSION).isEqualTo(7);
        assertThat(json).contains("\"formatVersion\" : 7");
        // a reader that does not know the field (any earlier build) skips it: fileMapper ignores unknown properties
        record WithoutTheField(String format, int formatVersion, String kind) {
        }
        WithoutTheField older = CircuitFormat.fileMapper().readValue(json, WithoutTheField.class);
        assertThat(older.kind()).isEqualTo("circuit");
    }

    @Test
    void unknownKeysInsideTheEntryAreIgnored() throws CircuitFormatException {
        assertThat(format.read(HEAD + "{\"megabytes\":32,\"eventsPerPhoto\":3000,\"later\":true}}").historyOverride())
                .contains(new HistoryOverride(32, 3_000));
    }

    @Test
    void valuesOutOfTheBoundsAreClampedLikePreferencias() throws CircuitFormatException {
        assertThat(format.read(HEAD + "{\"megabytes\":-4,\"eventsPerPhoto\":0}}").historyOverride())
                .contains(new HistoryOverride(8, 1_000));
        assertThat(format.read(HEAD + "{\"megabytes\":0,\"eventsPerPhoto\":-1}}").historyOverride())
                .contains(new HistoryOverride(8, 1_000));
        assertThat(format.read(HEAD + "{\"megabytes\":99999999999999999999,\"eventsPerPhoto\":1e30}}")
                .historyOverride()).contains(new HistoryOverride(1_024, 1_000_000));
    }

    @Test
    void anythingThatIsNotTwoNumbersMeansThePreferences() throws CircuitFormatException {
        for (String invalid : new String[]{"\"big\"", "null", "true", "[1,2]", "7", "{}", "{\"megabytes\":64}",
                "{\"megabytes\":\"64\",\"eventsPerPhoto\":5000}", "{\"megabytes\":64,\"eventsPerPhoto\":null}",
                "{\"megabytes\":[],\"eventsPerPhoto\":{}}"}) {
            assertThat(format.read(HEAD + invalid + "}").historyOverride()).as(invalid).isEmpty();
        }
    }
}
