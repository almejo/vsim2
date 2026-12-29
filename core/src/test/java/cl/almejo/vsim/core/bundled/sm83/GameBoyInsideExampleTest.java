package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.StickyText;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.simulation.GameBoyCartridgeProblem;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** «Game Boy por dentro»: the console of «Game Boy» with the CPU made of parts, and no game. */
class GameBoyInsideExampleTest {

    /** The start's 24 cycles and some of the empty cartridge's. */
    private static final long START_UP = 60L * (PartsCpuFile.CLOCK_HIGH + PartsCpuFile.CLOCK_LOW);

    private static CircuitDocument example() throws CircuitFormatException {
        return BundledExamples.open("game-boy-por-dentro", StandardComponentTypes.registry());
    }

    private static Map<String, Object> parametersOf(String typeId) throws CircuitFormatException {
        return new CircuitEdit(example(), StandardComponentTypes.registry()).only(typeId).parameters();
    }

    @Test
    void theExampleIsWiredAndExplainedCleanly() {
        ExampleChecks.assertExample(GameBoyInsideExample.console());
    }

    @Test
    void theCpuIsMadeOfPartsAndTheOtherChipsAreNot() throws CircuitFormatException {
        CircuitDocument document = example();
        assertThat(document.definitions()).extracting(definition -> definition.name())
                .contains(Sheet.CPU.title(), Sheet.CONTROL.title(), Sheet.ALU.title(), OneBitSheet.SHEET.title());
        assertThat(document.components()).extracting(Component::typeId)
                .doesNotContain(StandardComponentTypes.GAME_BOY_CORE)
                .contains(StandardComponentTypes.GAME_BOY_VIDEO, StandardComponentTypes.GAME_BOY_SYSTEM,
                        StandardComponentTypes.GAME_BOY_SOUND, StandardComponentTypes.PIXEL_SCREEN);
    }

    @Test
    void theCartridgeCarriesNoGame() throws CircuitFormatException {
        Map<String, Object> parameters = parametersOf(StandardComponentTypes.GAME_BOY_CARTRIDGE);
        for (String key : List.of(MemoryTypes.CONTENTS, MemoryTypes.LINK, MemoryTypes.SOURCE, "source-format")) {
            assertThat(String.valueOf(parameters.getOrDefault(key, ""))).as(key).isEmpty();
        }
    }

    /** Opened, it brings what «Game Boy» brings: the same parts with the same settings but for what the CPU asks. */
    @Test
    void theOtherPartsAreThoseOfTheExampleGameBoy() throws CircuitFormatException {
        CircuitDocument console = BundledExamples.open("game-boy", StandardComponentTypes.registry());
        CircuitDocument inside = example();
        Set<String> changed = Set.of(StandardComponentTypes.GAME_BOY_CORE, StandardComponentTypes.CLOCK,
                StandardComponentTypes.GAME_BOY_SOUND);
        for (Component part : console.components()) {
            if (!changed.contains(part.typeId())) {
                Component same = inside.component(part.id()).orElseThrow();
                assertThat(same.typeId()).isEqualTo(part.typeId());
                assertThat(same.parameters()).as(part.typeId()).isEqualTo(part.parameters());
            }
        }
        assertThat(inside.simulationSpeed()).isEqualTo(console.simulationSpeed());
    }

    /** «Sonido continuo» would hold the simulation at a step of the real speed it does not reach. */
    @Test
    void theSoundIsSilentAndDoesNotHoldTheSpeed() throws CircuitFormatException {
        assertThat(parametersOf(StandardComponentTypes.GAME_BOY_SOUND))
                .containsEntry(GameBoySoundTypes.MUTED, true).containsEntry(GameBoySoundTypes.CONTINUOUS, false);
    }

    @Test
    void theNoteSaysHowSlowItIsAndHowToLookInside() throws CircuitFormatException {
        assertThat(example().stickyNotes()).singleElement()
                .satisfies(note -> assertThat(((StickyText) note.content()).text())
                        .contains("2 cuadros por segundo", "3 %", "Doble clic"));
    }

    @Test
    void theNoteCoversNoWire() throws CircuitFormatException {
        StickyNote note = example().stickyNotes().getFirst();
        int right = note.position().x() + note.width();
        int bottom = note.position().y() + note.height();
        assertThat(example().wires()).noneMatch(wire ->
                Math.max(wire.start().x(), wire.end().x()) >= note.position().x()
                        && Math.min(wire.start().x(), wire.end().x()) <= right
                        && Math.max(wire.start().y(), wire.end().y()) >= note.position().y()
                        && Math.min(wire.start().y(), wire.end().y()) <= bottom);
    }

    @Test
    void theOnlyProblemAfterTheStartIsTheCartridgeWithoutImage() throws CircuitFormatException {
        ExampleSimulation simulation = new ExampleSimulation(example(), Map.of());
        simulation.engine().advance(START_UP);
        assertThat(simulation.engine().snapshot().failure()).isEmpty();
        assertThat(simulation.engine().snapshot().problems()).singleElement()
                .isInstanceOfSatisfying(GameBoyCartridgeProblem.class, problem -> assertThat(problem.cause())
                        .isEqualTo(GameBoyCartridgeProblem.Cause.NO_IMAGE));
    }
}
