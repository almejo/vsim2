package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.MachineFinding;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.simulation.CircuitFlattener;
import cl.almejo.vsim.core.simulation.Problem;
import cl.almejo.vsim.core.simulation.ShortCircuit;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.ElementBoxes;
import cl.almejo.vsim.ui.problems.ProblemLocator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The minimap's sample circuits (layout and size samples, not working circuits: nothing here checks what they
 * compute). The committed files must be what {@link MinimapFixtures} builds; rewrite them after changing a builder,
 * from the repository root: {@code VSIM_WRITE_MINIMAP=1 ./gradlew :ui:test --tests '*MinimapFixturesTest.writeTheFiles'}.
 */
class MinimapFixturesTest {

    private static final Path RESOURCES = Path.of("src/test/resources/cl/almejo/vsim/ui/minimap");
    private static final double PIXELS_PER_UNIT = GridPoint.PIXELS_PER_UNIT;
    private static final double PANE_WIDTH = 1280;
    private static final double PANE_HEIGHT = 800;
    private static final double STATE_RADIUS = 40;

    static Stream<String> fixtureNames() {
        return MinimapFixtures.builders().keySet().stream();
    }

    private static Path file(String name) {
        return RESOURCES.resolve(name + ".vsim");
    }

    private static boolean fits(Bounds extent, double zoom) {
        return extent.width() * PIXELS_PER_UNIT * zoom <= PANE_WIDTH
                && extent.height() * PIXELS_PER_UNIT * zoom <= PANE_HEIGHT;
    }

    private static Bounds extentOf(OpenDocument open) {
        return new ElementBoxes(() -> open).extent().orElseThrow();
    }

    /** What the problems list would show for the circuit: the problems of an engine that ran a little. */
    private static List<Problem> problemsOf(OpenDocument open) {
        Netlist netlist = new NetlistCompiler(open.registry()).compile(open.document());
        SimulationEngine engine = new SimulationEngine();
        engine.update(new CircuitFlattener(open.registry()).flatten(open.document(), netlist));
        engine.advance(1000);
        return engine.snapshot().problems();
    }

    private static long shortCircuitsOf(OpenDocument open) {
        return problemsOf(open).stream().filter(ShortCircuit.class::isInstance).count();
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "VSIM_WRITE_MINIMAP", matches = "1")
    void writeTheFiles() throws IOException {
        Files.createDirectories(RESOURCES);
        for (Map.Entry<String, java.util.function.Supplier<FixtureCircuit>> entry
                : MinimapFixtures.builders().entrySet()) {
            Files.writeString(file(entry.getKey()), entry.getValue().get().content());
        }
    }

    @ParameterizedTest
    @MethodSource("fixtureNames")
    void theCommittedFileIsWhatTheBuilderProduces(String name) throws IOException {
        assertThat(Files.readString(file(name))).isEqualTo(MinimapFixtures.builders().get(name).get().content());
    }

    @ParameterizedTest
    @MethodSource("fixtureNames")
    void everyFileLoadsWithItsName(String name) throws Exception {
        try (OpenDocument open = OpenDocument.open(file(name), StandardComponentTypes.registry())) {
            assertThat(open.document().name()).isEqualTo(MinimapFixtures.builders().get(name).get().document().name());
            assertThat(open.document().components()).isNotEmpty();
        }
    }

    @Test
    void theCpuHasFourFramesAShortedGateAndItsNote() throws Exception {
        try (OpenDocument open = OpenDocument.open(file("cpu-8-bits"), StandardComponentTypes.registry())) {
            assertThat(open.document().frames()).extracting(frame -> frame.title()).hasSize(4)
                    .contains("Camino de datos");
            assertThat(open.document().labels()).anyMatch(label -> label.text().startsWith("Prueba:"));
            assertThat(shortCircuitsOf(open)).isGreaterThanOrEqualTo(1);
            assertThat(fits(extentOf(open), 1.0)).isFalse();
        }
    }

    @Test
    void theAluFitsAOnePaneAtFullSizeAndHasNoProblems() throws Exception {
        try (OpenDocument open = OpenDocument.open(file("alu-por-dentro"), StandardComponentTypes.registry())) {
            assertThat(fits(extentOf(open), 1.0)).isTrue();
            assertThat(problemsOf(open)).isEmpty();
        }
    }

    @Test
    void theTrafficLightHasEightStatesOneUnreachableAndADiagramThatDoesNotFit() throws Exception {
        try (OpenDocument open = OpenDocument.open(file("semaforo"), StandardComponentTypes.registry())) {
            ComponentDefinition definition = open.document().definitions().getFirst();
            List<MachineState> states = definition.machine().orElseThrow().states();
            assertThat(states).hasSize(8);
            assertThat(MachineChecks.check(definition.machine().orElseThrow()))
                    .anyMatch(finding -> finding.kind() == MachineFinding.Kind.UNREACHABLE_STATE
                            && finding.stateIds().equals(List.of("falla")));
            double left = states.stream().mapToDouble(state -> state.position().x()).min().orElseThrow();
            double right = states.stream().mapToDouble(state -> state.position().x()).max().orElseThrow();
            double top = states.stream().mapToDouble(state -> state.position().y()).min().orElseThrow();
            double bottom = states.stream().mapToDouble(state -> state.position().y()).max().orElseThrow();
            assertThat(right - left + 2 * STATE_RADIUS).isGreaterThan(PANE_WIDTH);
            assertThat(bottom - top + 2 * STATE_RADIUS).isGreaterThan(PANE_HEIGHT - 100);
            assertThat(states).extracting(MachineState::position).contains(new DiagramPoint(1900, 900));
        }
    }

    @Test
    void theBigCpuHasAboutFifteenHundredPartsInSixFramesAndTwoProblems() throws Exception {
        try (OpenDocument open = OpenDocument.open(file("cpu-grande"), StandardComponentTypes.registry())) {
            assertThat(open.document().components().size()).isBetween(1400, 1600);
            assertThat(open.document().frames()).hasSize(6);
            assertThat(shortCircuitsOf(open)).isEqualTo(2);
            assertThat(fits(extentOf(open), 1.0)).isFalse();
        }
    }

    @Test
    void theHugeCircuitHasThirtyFiveSpreadPartsAProblemInTheFarCornerAndDoesNotFitAtAQuarter() throws Exception {
        try (OpenDocument open = OpenDocument.open(file("enorme-casi-vacio"), StandardComponentTypes.registry())) {
            assertThat(open.document().components()).hasSize(35);
            assertThat(open.document().labels()).hasSize(1);
            Bounds extent = extentOf(open);
            assertThat(extent.width()).isGreaterThan(29_000);
            assertThat(extent.height()).isGreaterThan(19_000);
            assertThat(fits(extent, 0.25)).isFalse();
            List<Problem> problems = problemsOf(open);
            assertThat(problems).hasSize(1);
            Bounds where = ProblemLocator.boundsOf(problems.getFirst(), open).orElseThrow();
            assertThat(where.x()).isGreaterThan(29_000);
            assertThat(where.y()).isGreaterThan(19_000);
        }
    }
}
