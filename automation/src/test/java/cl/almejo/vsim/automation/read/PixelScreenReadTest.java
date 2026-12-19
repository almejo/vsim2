package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.automation.read.CircuitView.PartView;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.pixels.OutOfRange;
import cl.almejo.vsim.core.pixels.PixelRows;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** What reading the circuit says of a «Pantalla de píxeles»: its size, its cursor and its writes, never its pixels. */
class PixelScreenReadTest {

    private final ReadFixture fixture = new ReadFixture();

    private Component screen() {
        return fixture.place(StandardComponentTypes.PIXEL_SCREEN, 0, 0, Rotation.R0, Map.of("width", 16, "height", 8),
                "lcd");
    }

    private PartView read(Component part) {
        CircuitView view = CircuitReader.read(fixture.source(), ReadFilter.FULL, Optional.empty());
        return view.parts().stream().filter(candidate -> candidate.id().equals(part.id().value())).findFirst()
                .orElseThrow();
    }

    private void simulate(Component part, VisibleState state) {
        fixture.useSnapshot(new SimulationSnapshot(0, 0, 0, true, Map.of(), Map.of(part.id().value(), state),
                List.of(), Optional.empty()));
    }

    @Test
    void aRunningScreenGivesItsSizeItsCursorItsWritesAndThePointsOutside() {
        Component part = screen();
        PixelRows rows = new PixelRows(16, 8, 1);
        rows.write(0, 0, 1, false);
        simulate(part, new PixelScreenState(1, 3, rows.share(), 5, 2, new OutOfRange(3, 200, 10), 42));

        assertThat(read(part).pixelScreen()).hasValue(new CircuitView.PixelScreenView(16, 8, 5, 2, 42,
                new CircuitView.PointsOutsideView(3, 200, 10)));
    }

    @Test
    void theCoordinateOfThePointOutsideThatWasNotDefinedIsMinusOne() {
        Component part = screen();
        simulate(part, new PixelScreenState(1, 3, new PixelRows(16, 8, 1).share(), 0, 0,
                new OutOfRange(1, OutOfRange.UNKNOWN, 10), 1));

        assertThat(read(part).pixelScreen().orElseThrow().outside())
                .isEqualTo(new CircuitView.PointsOutsideView(1, -1, 10));
    }

    @Test
    void aCursorNowhereIsMinusOneAndAScreenNotRunningHasNoReading() {
        Component part = screen();
        assertThat(read(part).pixelScreen()).isEmpty();

        simulate(part, new PixelScreenState(1, 3, new PixelRows(16, 8, 1).share(), -1, -1, OutOfRange.NONE, 0));
        assertThat(read(part).pixelScreen()).hasValueSatisfying(screen -> {
            assertThat(screen.cursorColumn()).isEqualTo(-1);
            assertThat(screen.cursorRow()).isEqualTo(-1);
        });
    }

    @Test
    void otherPartsHaveNoPixelReading() {
        Component clock = fixture.place(StandardComponentTypes.CLOCK, 10, 16);
        assertThat(read(clock).pixelScreen()).isEmpty();
    }
}
