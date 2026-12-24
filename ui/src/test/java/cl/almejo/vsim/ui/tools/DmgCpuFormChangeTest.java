package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.ChangeParametersWithWiresCommand;
import cl.almejo.vsim.core.command.RotateElementsCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.ui.app.OpenDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.addWire;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** Changing the «DMG-CPU»'s «Cara»: the wires follow, one undo step, the chip goes on. */
class DmgCpuFormChangeTest {

    private final OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());

    @AfterEach
    void close() {
        openDocument.close();
    }

    private Component latest(Component part) {
        return openDocument.document().component(part.id()).orElseThrow();
    }

    private void changeForm(Component part, String form) {
        changeParameter(part, DmgCpuTypes.FORM, form);
    }

    private void changeParameter(Component part, String name, Object value) {
        ComponentType type = openDocument.registry().typeOf(latest(part));
        Map<String, Object> parameters = new HashMap<>(type.resolveParameters(latest(part).parameters()));
        parameters.put(name, value);
        openDocument.execute(ChangeParametersWithWiresCommand.of(openDocument.document(), openDocument.registry(),
                part.id(), parameters));
    }

    private GridPoint pinAt(Component part, String pin) {
        ComponentType type = openDocument.registry().typeOf(latest(part));
        return type.pinLocation(latest(part), type.pinIndexOf(pin).orElseThrow());
    }

    /** The places where wires end, one of which must be on each wired pin. */
    private List<GridPoint> wireEnds() {
        List<GridPoint> ends = new ArrayList<>();
        for (Wire wire : openDocument.document().wires()) {
            ends.add(wire.start());
            ends.add(wire.end());
        }
        return ends;
    }

    @ParameterizedTest
    @CsvSource({"0", "1", "2", "3"})
    void theWiresFollowThePinsOfTheThreeSidesAndOneUndoTakesItAllBack(int quarterTurns) {
        Component part = place(openDocument, StandardComponentTypes.DMG_CPU, 100, 100, Map.of());
        for (int turn = 0; turn < quarterTurns; turn++) {
            openDocument.execute(new RotateElementsCommand(List.of(part.id()), true, openDocument.registry()));
        }
        ComponentType type = openDocument.registry().typeOf(latest(part));
        List<String> wired = List.of(DmgCpuTypes.PIN_CLK, DmgCpuTypes.PIN_A, DmgCpuTypes.PIN_INI);
        for (String pin : wired) {
            GridPoint at = pinAt(part, pin);
            GridPoint local = type.pins().get(type.pinIndexOf(pin).orElseThrow()).position();
            // straight out of the side the pin is on, whatever the turn
            GridPoint outward = local.x() == 0 ? new GridPoint(-1, 0)
                    : local.y() == 0 ? new GridPoint(0, -1) : new GridPoint(1, 0);
            GridPoint far = farFrom(at, outward, quarterTurns);
            addWire(openDocument, at.x(), at.y(), far.x(), far.y());
        }
        List<Wire> before = List.copyOf(openDocument.document().wires());
        openDocument.history().clear();

        for (String form : List.of(DmgCpuTypes.FORM_FULL, DmgCpuTypes.FORM_COMPACT)) {
            changeForm(part, form);
            for (String pin : wired) {
                assertThat(wireEnds()).as("%s in %s", pin, form).contains(pinAt(part, pin));
            }
        }
        openDocument.history().undo();
        openDocument.history().undo();

        assertThat(openDocument.history().canUndo()).isFalse();
        assertThat(openDocument.document().wires()).containsExactlyInAnyOrderElementsOf(before);
        openDocument.history().redo();
        for (String pin : wired) {
            assertThat(wireEnds()).as("%s redone", pin).contains(pinAt(part, pin));
        }
    }

    private static GridPoint farFrom(GridPoint from, GridPoint outward, int quarterTurns) {
        int x = outward.x();
        int y = outward.y();
        for (int turn = 0; turn < quarterTurns; turn++) {
            int turnedX = -y;
            y = x;
            x = turnedX;
        }
        return new GridPoint(from.x() + 30 * x, from.y() + 30 * y);
    }

    @Test
    void everyPinKeepsItsUnitFromTheCornerInTheThreeFaces() {
        ComponentType type = openDocument.registry().require(StandardComponentTypes.DMG_CPU);
        for (String form : List.of(DmgCpuTypes.FORM_FULL, DmgCpuTypes.FORM_COMPACT)) {
            ComponentType shaped = type.specializedFor(Map.of(DmgCpuTypes.FORM, form));
            for (int pin = 0; pin < type.pinCount(); pin++) {
                GridPoint tabs = type.pins().get(pin).position();
                GridPoint other = shaped.pins().get(pin).position();
                assertThat(other.y()).isEqualTo(tabs.y());
                assertThat(other.x()).isEqualTo(tabs.x() == type.size().width() ? shaped.size().width() : tabs.x());
            }
        }
    }

    /** A clock on the chip's CLK: the core, with nothing to read, runs RST 38 and its SP goes down. */
    private Component clockedChip() {
        Component part = place(openDocument, StandardComponentTypes.DMG_CPU, 0, 0, Map.of());
        openDocument.execute(new AddElementsCommand(List.of(StandardComponentTypes.registry()
                .require(StandardComponentTypes.CLOCK).newComponentWithPinOn(new ElementId("clock"),
                        new GridPoint(0, 4), Orientation.UPRIGHT, Map.of("time-up", 1, "time-down", 1), ""))));
        openDocument.pause();
        awaitSimulation(openDocument);
        openDocument.step(400);
        awaitSimulation(openDocument);
        assertThat(stackPointer(part)).isLessThan(0xFFF0);
        return part;
    }

    private int stackPointer(Component part) {
        VisibleState.DmgCpuState state = (VisibleState.DmgCpuState) openDocument.latestSnapshot()
                .componentState(part.id().value());
        return state.core().state().registers().sp();
    }

    @Test
    void changingTheFaceAndUndoingItLeaveAPausedChipWhereItWas() {
        Component part = clockedChip();
        int stackPointer = stackPointer(part);

        for (String form : List.of(DmgCpuTypes.FORM_FULL, DmgCpuTypes.FORM_COMPACT, DmgCpuTypes.FORM_TABS)) {
            changeForm(part, form);
            awaitSimulation(openDocument);
            assertThat(stackPointer(part)).as(form).isEqualTo(stackPointer);
        }
        openDocument.history().undo();
        awaitSimulation(openDocument);

        assertThat(stackPointer(part)).isEqualTo(stackPointer);
        openDocument.step(100);
        awaitSimulation(openDocument);
        assertThat(stackPointer(part)).isLessThan(stackPointer);
    }

    @Test
    void changingTheFaceLeavesARunningChipRunningFromWhereItWas() {
        Component part = clockedChip();
        int stackPointer = stackPointer(part);
        openDocument.resume();

        changeForm(part, DmgCpuTypes.FORM_COMPACT);
        openDocument.pause();
        awaitSimulation(openDocument);

        assertThat(stackPointer(part)).isLessThanOrEqualTo(stackPointer);
    }

    /** What the core does is another chip: as before, it starts over. */
    @Test
    void changingWhatAnUnansweredReadDoesStillStartsTheChipOver() {
        Component part = clockedChip();
        int stackPointer = stackPointer(part);

        changeParameter(part, GameBoyCoreTypes.UNANSWERED_READ, GameBoyCoreTypes.STOP_AND_WARN);
        awaitSimulation(openDocument);

        assertThat(stackPointer(part)).isGreaterThan(stackPointer);
    }

    @ParameterizedTest
    @CsvSource({"tabs", "full", "compact"})
    void aCircuitIsSavedAndReopenedWithItsFaceAndItsOpenRow(String form, @TempDir Path folder) throws Exception {
        Component part = place(openDocument, StandardComponentTypes.DMG_CPU, 0, 0,
                Map.of(DmgCpuTypes.OPEN_BLOCK, DmgCpuTypes.BLOCK_SOUND));
        changeForm(part, form);
        Path file = folder.resolve("chip.vsim");
        openDocument.save(file);

        try (OpenDocument reopened = OpenDocument.open(file, StandardComponentTypes.registry())) {
            assertThat(reopened.document().component(part.id()).orElseThrow().parameters())
                    .containsEntry(DmgCpuTypes.FORM, form)
                    .containsEntry(DmgCpuTypes.OPEN_BLOCK, DmgCpuTypes.BLOCK_SOUND);
        }
    }
}
