package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.GameBoyCartridgeProblem;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** «Game Boy»: the wired console, with a cartridge that carries no game. */
class GameBoyConsoleExampleTest {

    /** The jump at 0100, the cartridge's first bytes the DMA copies. */
    private static final List<Integer> FIRST_BYTES = List.of(0xC3, 0x50, 0x01);
    /** Simulated time between two looks at the OAM, and how many looks before giving up. */
    private static final long TIME_PER_LOOK = 1_000;
    private static final int MOST_LOOKS = 400;
    /** Longer than what is left of the DMA, so a byte nobody answered would be a problem by then. */
    private static final long REST_OF_THE_DMA = 20_000;

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();

    private CircuitDocument console() throws CircuitFormatException {
        return BundledExamples.open("game-boy", registry);
    }

    private static Component part(CircuitDocument document, String typeId) {
        return document.components().stream().filter(component -> component.typeId().equals(typeId))
                .findFirst().orElseThrow(() -> new AssertionError("no " + typeId));
    }

    private PinRef pin(CircuitDocument document, String typeId, String name) {
        Component component = part(document, typeId);
        return new PinRef(component.id(),
                registry.typeOf(component).specializedFor(component.parameters()).pinIndexOf(name).orElseThrow());
    }

    /** Whether every one of the {@code typeId.pin} names is on the same net. */
    private void assertJoined(CircuitDocument document, String... names) {
        Netlist netlist = new NetlistCompiler(registry).compile(document);
        List<PinRef> pins = Arrays.stream(names)
                .map(name -> pin(document, name.substring(0, name.indexOf('.')),
                        name.substring(name.indexOf('.') + 1)))
                .toList();
        assertThat(netlist.nets()).as("%s on one net", List.of(names))
                .anySatisfy(net -> assertThat(net.pins()).containsAll(pins));
    }

    @Test
    void theExampleIsWiredAndExplainedCleanly() {
        ExampleChecks.assertExample(GameBoyConsoleExample.console());
    }

    @Test
    void theCartridgeCarriesNoGame() throws CircuitFormatException {
        Map<String, Object> parameters = part(console(), StandardComponentTypes.GAME_BOY_CARTRIDGE).parameters();
        for (String key : List.of(MemoryTypes.CONTENTS, MemoryTypes.LINK, MemoryTypes.SOURCE,
                "source-format")) {
            assertThat(String.valueOf(parameters.getOrDefault(key, ""))).as(key).isEmpty();
        }
    }

    @Test
    void theChipsShareTheBusTheClockAndTheReset() throws CircuitFormatException {
        CircuitDocument document = console();
        assertJoined(document, "game-boy-core.A", "game-boy-video.A", "game-boy-system.A", "game-boy-sound.A",
                "game-boy-cartridge.A", "ram.A");
        assertJoined(document, "game-boy-core.DI", "game-boy-video.DI", "game-boy-system.DI", "game-boy-sound.DI",
                "game-boy-cartridge.DI", "ram.Q");
        assertJoined(document, "game-boy-core.DO", "game-boy-video.DO", "game-boy-system.DO", "game-boy-sound.DO",
                "game-boy-cartridge.DO", "ram.D");
        assertJoined(document, "game-boy-core.RD", "game-boy-video.RD", "game-boy-system.RD", "game-boy-sound.RD",
                "game-boy-cartridge.RD");
        assertJoined(document, "game-boy-core.WR", "game-boy-video.WR", "game-boy-system.WR", "game-boy-sound.WR",
                "game-boy-cartridge.WR", "ram.WE");
        assertJoined(document, "clock.out", "game-boy-core.CLK", "game-boy-video.CLK", "game-boy-system.CLK",
                "game-boy-sound.CLK", "game-boy-cartridge.CLK", "ram.CLK", "pixel-screen.CLK");
        assertJoined(document, "push-button.out", "game-boy-core.RST", "game-boy-video.RST",
                "game-boy-system.RST", "game-boy-sound.RST", "game-boy-cartridge.RST");
    }

    @Test
    void theScreenThePadAndTheChipsOwnSignalsAreConnected() throws CircuitFormatException {
        CircuitDocument document = console();
        assertJoined(document, "game-boy-video.D", "pixel-screen.D");
        assertJoined(document, "game-boy-video.WE", "pixel-screen.WE");
        assertJoined(document, "game-boy-video.INI", "pixel-screen.INI");
        assertJoined(document, "game-pad.buttons", "game-boy-system.BOT");
        assertJoined(document, "game-boy-system.DIV", "game-boy-sound.DIV");
        assertJoined(document, "game-boy-video.INT", "game-boy-system.INT");
        assertJoined(document, "game-boy-system.IRQ", "game-boy-core.IRQ");
        assertJoined(document, "game-boy-core.IACK", "game-boy-system.IACK");
        assertJoined(document, "game-boy-core.BOOT", "game-boy-system.BOOT");
        assertJoined(document, "game-boy-core.DMA", "game-boy-video.DMA");
    }

    /**
     * The program puts LDH (46),A and a jump to itself in high RAM and goes there with A = 01: a DMA from the
     * cartridge's page 01, while the core runs inside.
     */
    @Test
    void theSpritesCopiedStraightFromTheCartridgeAreItsBytes() throws CircuitFormatException {
        CircuitDocument document = console();
        Component cartridge = part(document, StandardComponentTypes.GAME_BOY_CARTRIDGE);
        Map<String, Object> parameters = new HashMap<>(cartridge.parameters());
        parameters.put(MemoryTypes.CONTENTS,
                "@0100 C3 50 01 @0150 3E E0 E0 80 3E 46 E0 81 3E 18 E0 82 3E FE E0 83 3E 01 C3 80 FF");
        document.replace(cartridge.withParameters(parameters));
        ExampleSimulation simulation = new ExampleSimulation(document, Map.of());
        String video = part(document, StandardComponentTypes.GAME_BOY_VIDEO).id().value();

        List<Integer> copied = List.of();
        for (int look = 0; look < MOST_LOOKS && !copied.equals(FIRST_BYTES); look++) {
            simulation.engine().advance(TIME_PER_LOOK);
            VisibleState.GameBoyVideoPartState shown = (VisibleState.GameBoyVideoPartState) simulation.engine()
                    .snapshot().componentState(video);
            copied = List.of(shown.video().oam().get(0), shown.video().oam().get(1), shown.video().oam().get(2));
        }
        simulation.engine().advance(REST_OF_THE_DMA);

        assertThat(copied).isEqualTo(FIRST_BYTES);
        assertThat(simulation.engine().snapshot().problems()).noneMatch(GameBoyVideoProblem.class::isInstance);
    }

    @Test
    void theOnlyProblemOfTheEmptyConsoleIsTheCartridgeWithoutImage() throws CircuitFormatException {
        ExampleSimulation simulation = new ExampleSimulation(console(), Map.of());
        simulation.engine().advance(3000);
        assertThat(simulation.engine().snapshot().failure()).isEmpty();
        assertThat(simulation.engine().snapshot().problems()).singleElement()
                .isInstanceOfSatisfying(GameBoyCartridgeProblem.class, problem -> assertThat(problem.cause())
                        .isEqualTo(GameBoyCartridgeProblem.Cause.NO_IMAGE));
    }
}
