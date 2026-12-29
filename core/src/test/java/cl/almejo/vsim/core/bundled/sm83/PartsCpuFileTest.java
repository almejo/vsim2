package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.GameBoySystemTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.value.Value;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The example «Game Boy» with the CPU made of parts in the place of its core. */
class PartsCpuFileTest {

    private static final String NAME = "Game Boy inside";
    private static final int CLOCK_PERIOD = PartsCpuFile.CLOCK_HIGH + PartsCpuFile.CLOCK_LOW;
    /** The Start ROM's program takes 24 cycles; one that began wrong goes through all its zeros and takes 200. */
    private static final int CYCLES_OF_A_GOOD_START = 30;

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();

    private CircuitDocument console() throws CircuitFormatException {
        return BundledExamples.open("game-boy", registry);
    }

    @Test
    void theExampleTakesTheCpuTheStartRomAndTheResetRegister() throws CircuitFormatException {
        CircuitDocument document = console();
        PartsCpuFile.convert(document, registry, ConsoleTexts.ENGLISH);
        assertThat(document.components()).extracting(Component::label)
                .contains(Sheet.CPU.title(), ConsoleTexts.ENGLISH.startRom(),
                        ConsoleTexts.ENGLISH.resetRegister(), "Cartridge");
        assertThat(document.components()).extracting(Component::typeId)
                .doesNotContain(StandardComponentTypes.GAME_BOY_CORE);
    }

    /** A hand lets go of the button at any moment of the clock, also just before an edge. */
    @Test
    void resetLetGoAtAnyMomentStartsTheProgramWell() throws CircuitFormatException {
        CircuitDocument document = console();
        PartsCpuFile.convert(document, registry, ConsoleTexts.ENGLISH);
        CircuitEdit edit = new CircuitEdit(document, registry);
        String button = edit.only(StandardComponentTypes.PUSH_BUTTON).id().value();
        Component system = edit.only(StandardComponentTypes.GAME_BOY_SYSTEM);
        String startAnswers = new NetlistCompiler(registry).compile(document).netIdOf(new PinRef(system.id(),
                registry.typeOf(system).specializedFor(system.parameters())
                        .pinIndexOf(GameBoySystemTypes.PIN_BIOS).orElseThrow()));
        SimulationEngine engine = new ExampleSimulation(document, Map.of()).engine();
        for (int moment = 0; moment < CLOCK_PERIOD; moment += 2) {
            engine.setInput(button, Value.ONE);
            long letGo = (engine.now() / CLOCK_PERIOD + 3) * CLOCK_PERIOD + moment;
            engine.runUntil(letGo);
            assertThat(engine.netValue(startAnswers)).as("BIOS, held in Reset").isEqualTo(Value.ONE);
            engine.setInput(button, Value.ZERO);
            engine.runUntil(letGo + CYCLES_OF_A_GOOD_START * CLOCK_PERIOD);
            assertThat(engine.netValue(startAnswers)).as("BIOS after letting go at %d", moment).isEqualTo(Value.ZERO);
        }
    }

    @Test
    void aFileIsWrittenOverOnlyWhenAsked(@TempDir Path folder) throws IOException, CircuitFormatException {
        Path source = folder.resolve("source.vsim");
        Path target = folder.resolve("target.vsim");
        String original = new CircuitFormat(registry).write(console());
        Files.writeString(source, original);
        Files.writeString(target, "mine");
        assertThatThrownBy(() -> PartsCpuFile.main(new String[] {source.toString(), target.toString(), NAME}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(target).hasContent("mine");
        assertThatThrownBy(() -> PartsCpuFile.main(
                new String[] {source.toString(), source.toString(), NAME, PartsCpuFile.REPLACE}))
                .isInstanceOf(IllegalArgumentException.class);
        PartsCpuFile.main(new String[] {source.toString(), target.toString(), NAME, PartsCpuFile.REPLACE});
        assertThat(new CircuitFormat(StandardComponentTypes.registry()).read(Files.readString(target)).name())
                .isEqualTo(NAME);
        assertThat(source).hasContent(original);
        try (var files = Files.list(folder)) {
            assertThat(files).containsExactlyInAnyOrder(source, target);
        }
    }

    @Test
    void aCircuitWithTwoCoresIsRefused() throws CircuitFormatException {
        CircuitDocument document = console();
        new CircuitEdit(document, registry).place(StandardComponentTypes.GAME_BOY_CORE, CircuitEdit.at(400, 400),
                Rotation.R0, "", Map.of());
        assertThatThrownBy(() -> PartsCpuFile.convert(document, registry, ConsoleTexts.ENGLISH))
                .hasMessageContaining("2 parts");
    }

    /** The lanes were drawn for one circuit: in another, nothing is joined by chance and left like that. */
    @Test
    void aCircuitWhoseLanesAreElsewhereIsRefused() throws CircuitFormatException {
        CircuitDocument document = console();
        Component cartridge = new CircuitEdit(document, registry).only(StandardComponentTypes.GAME_BOY_CARTRIDGE);
        document.replace(cartridge.withPosition(CircuitEdit.at(400, 400)));
        assertThatThrownBy(() -> PartsCpuFile.convert(document, registry, ConsoleTexts.ENGLISH))
                .hasMessageContaining("not joined");
    }
}
