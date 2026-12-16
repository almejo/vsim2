package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.appearance.SymbolDrawing;
import cl.almejo.vsim.core.component.appearance.SymbolElement;
import cl.almejo.vsim.core.component.appearance.SymbolNode;
import cl.almejo.vsim.core.component.appearance.SymbolPath;
import cl.almejo.vsim.core.component.appearance.SymbolPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.UartTypes;
import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.command.AddWireCommand;
import cl.almejo.vsim.core.command.SetLabelCommand;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.canvas.LabelLayout;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.event.KeyEvent;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;

class SelectToolTest {

    private final TestToolContext context = TestToolContext.withNewDocument();
    private final SelectTool tool = new SelectTool();

    @AfterEach
    void close() {
        context.close();
    }

    private Component not(int x, int y) {
        return place(context.openDocument(), StandardComponentTypes.BUFFER, x, y,
                Map.of(StandardComponentTypes.NEGATE, true));
    }

    @Test
    void clickingAComponentSelectsIt() {
        Component gate = not(0, 0);
        context.click(tool, 2, 2);
        assertThat(context.selection.ids()).containsExactly(gate.id());
    }

    @Test
    void clickingAWireSelectsIt() {
        Wire wire = new Wire(context.openDocument().document().newWireId(), new GridPoint(10, 0), new GridPoint(20, 0));
        context.openDocument().execute(new AddWireCommand(wire));
        context.click(tool, 15, 0.2);
        assertThat(context.selection.ids()).containsExactly(wire.id());
    }

    @Test
    void clickingEmptySpaceClearsTheSelection() {
        not(0, 0);
        context.click(tool, 2, 2);
        context.click(tool, 30, 30);
        assertThat(context.selection.isEmpty()).isTrue();
    }

    @Test
    void draggingMovesTheSelectionAsOneUndoStep() {
        Component gate = not(0, 0);
        context.drag(tool, 2, 2, 5, 3);
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(new GridPoint(3, 1));
        assertThat(context.openDocument().history().undoDescription()).contains("command.move");
        context.openDocument().history().undo();
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(GridPoint.ORIGIN);
    }

    @Test
    void releasingWithoutMovingCreatesNoUndoStep() {
        not(0, 0);
        context.drag(tool, 2, 2, 2.3, 1.8);
        assertThat(context.openDocument().history().undoDescription()).contains("command.add");
    }

    @Test
    void dragPaintsGhostsOfTheSelectionAtTheNewPlace() {
        Component gate = not(0, 0);
        tool.mousePressed(context, TestToolContext.at(2, 2));
        tool.mouseDragged(context, TestToolContext.at(6, 2));
        tool.paintOverlay(TestToolContext.scratchGraphics(), context);
        assertThat(context.ghosts).containsExactly(gate.translate(4, 0));
    }

    @Test
    void escapeCancelsADragInProgress() {
        Component gate = not(0, 0);
        tool.mousePressed(context, TestToolContext.at(2, 2));
        tool.mouseDragged(context, TestToolContext.at(6, 2));
        assertThat(tool.keyPressed(context, KeyEvent.VK_ESCAPE, false)).isTrue();
        tool.mouseReleased(context, TestToolContext.at(6, 2));
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(GridPoint.ORIGIN);
        assertThat(context.selection.ids()).containsExactly(gate.id());
    }

    @Test
    void releasingANonPrimaryButtonDoesNotEndTheDrag() {
        Component gate = not(0, 0);
        tool.mousePressed(context, TestToolContext.at(2, 2));
        tool.mouseDragged(context, TestToolContext.at(5, 3));
        tool.mouseReleased(context, TestToolContext.event(5, 3, CanvasMouseEvent.SECONDARY, 1, false));
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(GridPoint.ORIGIN);
        tool.mouseReleased(context, TestToolContext.at(5, 3));
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(new GridPoint(3, 1));
    }

    @Test
    void releasingWithAnEmptySelectionExecutesNothing() {
        Component gate = not(0, 0);
        tool.mousePressed(context, TestToolContext.at(2, 2));
        tool.mouseDragged(context, TestToolContext.at(5, 3));
        context.selection.clear();
        String before = context.openDocument().history().undoDescription().toString();
        tool.mouseReleased(context, TestToolContext.at(5, 3));
        assertThat(context.openDocument().history().undoDescription().toString()).isEqualTo(before);
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(GridPoint.ORIGIN);
    }

    @Test
    void escapeClearsTheSelection() {
        not(0, 0);
        context.click(tool, 2, 2);
        assertThat(tool.keyPressed(context, KeyEvent.VK_ESCAPE, false)).isTrue();
        assertThat(context.selection.isEmpty()).isTrue();
    }

    @Test
    void clickingASwitchTogglesItAndItsValueAsOneUndoStep() {
        Component lever = place(context.openDocument(), StandardComponentTypes.SWITCH, 0, 0, Map.of("value", "1"));
        waitUntil(() -> context.openDocument().latestSnapshot().componentState(lever.id().value())
                .equals(new VisibleState.SwitchState(Value.ONE)));
        context.click(tool, 1, 1);
        waitUntil(() -> context.openDocument().latestSnapshot().componentState(lever.id().value())
                .equals(new VisibleState.SwitchState(Value.ZERO)));
        assertThat(context.openDocument().history().undoDescription()).contains("command.switchClick");
        assertThat(context.openDocument().document().component(lever.id()).orElseThrow().parameters())
                .containsEntry("value", "0");
    }

    @Test
    void doubleClickConfiguresTheComponent() {
        Component gate = not(0, 0);
        tool.mousePressed(context, TestToolContext.at(2, 2));
        tool.mouseReleased(context, TestToolContext.at(2, 2));
        tool.mousePressed(context, TestToolContext.event(2, 2, CanvasMouseEvent.PRIMARY, 2, false));
        tool.mouseReleased(context, TestToolContext.event(2, 2, CanvasMouseEvent.PRIMARY, 2, false));
        assertThat(context.configured).isEqualTo(gate);
    }

    @Test
    void doubleClickOnAConstantEditsItsValueInsteadOfConfiguring() {
        Component constant = place(context.openDocument(), StandardComponentTypes.CONSTANT, 0, 0, Map.of());
        tool.mousePressed(context, TestToolContext.at(2, 1));
        tool.mouseReleased(context, TestToolContext.at(2, 1));
        tool.mousePressed(context, TestToolContext.event(2, 1, CanvasMouseEvent.PRIMARY, 2, false));
        tool.mouseReleased(context, TestToolContext.event(2, 1, CanvasMouseEvent.PRIMARY, 2, false));
        assertThat(context.valueEdited).isEqualTo(constant);
        assertThat(context.configured).isNull();
        assertThat(context.selection.ids()).containsExactly(constant.id());
    }

    @Test
    void doubleClickOnATunnelEditsItsNameInsteadOfConfiguring() {
        Component tunnel = place(context.openDocument(), StandardComponentTypes.TUNNEL_EXIT, 0, 0,
                Map.of("name", "CLK"));
        doubleClick(5, 1);
        assertThat(context.valueEdited).isEqualTo(tunnel);
        assertThat(context.configured).isNull();
    }

    @Test
    void doubleClickOnAMemoryOpensItsContentEditorInsteadOfConfiguring() {
        Component memory = place(context.openDocument(), StandardComponentTypes.RAM, 0, 0, Map.of());
        doubleClick(6, 6);
        assertThat(context.memoryEdited).isEqualTo(memory);
        assertThat(context.configured).isNull();
        assertThat(context.selection.ids()).containsExactly(memory.id());
    }

    @Test
    void doubleClickOnATerminalsScreenOpensItsWindowAndOnItsTitleBarConfiguresIt() {
        Component terminal = place(context.openDocument(), StandardComponentTypes.TERMINAL, 0, 0, Map.of());
        doubleClick(4, 5);
        assertThat(context.terminalEdited).isEqualTo(terminal);
        assertThat(context.configured).isNull();

        context.terminalEdited = null;
        doubleClick(4, 1);
        assertThat(context.terminalEdited).isNull();
        assertThat(context.configured).isEqualTo(terminal);
    }

    @Test
    void doubleClickOnAnIntegratedUartsScreenOpensItsWindowAndOnItsTitleBarConfiguresIt() {
        Component uart = place(context.openDocument(), StandardComponentTypes.UART_16550, 0, 0, Map.of());
        double screenX = UartTypes.SCREEN_LEFT_UNITS + 2;
        double screenY = UartTypes.TITLE_BAR_UNITS + UartTypes.MARGIN_UNITS + 1;
        doubleClick(screenX, screenY);
        assertThat(context.terminalEdited).isEqualTo(uart);
        assertThat(context.configured).isNull();

        context.terminalEdited = null;
        doubleClick(screenX, 1);
        assertThat(context.terminalEdited).isNull();
        assertThat(context.configured).isEqualTo(uart);
    }

    @Test
    void doubleClickWhereAUartWithPinsWouldHaveItsScreenOpensNoWindow() {
        Component uart = place(context.openDocument(), StandardComponentTypes.UART_16550, 0, 0,
                Map.of(UartTypes.SCREEN, UartTypes.SCREEN_PINS));
        doubleClick(UartTypes.SCREEN_LEFT_UNITS + 2, UartTypes.TITLE_BAR_UNITS + UartTypes.MARGIN_UNITS + 1);
        assertThat(context.terminalEdited).isNull();
        assertThat(context.configured).isEqualTo(uart);
    }

    private void doubleClick(double x, double y) {
        tool.mousePressed(context, TestToolContext.at(x, y));
        tool.mouseReleased(context, TestToolContext.at(x, y));
        tool.mousePressed(context, TestToolContext.event(x, y, CanvasMouseEvent.PRIMARY, 2, false));
        tool.mouseReleased(context, TestToolContext.event(x, y, CanvasMouseEvent.PRIMARY, 2, false));
    }

    @Test
    void doubleClickOnABusInputPinEditsItsValueAndAOneBitPinIsConfigured() {
        Component bus = place(context.openDocument(), StandardComponentTypes.INPUT_PIN, 0, 0, Map.of("width", 8));
        doubleClick(0.6, 1);
        assertThat(context.valueEdited).isEqualTo(bus);
        assertThat(context.configured).isNull();
        assertThat(context.selection.ids()).containsExactly(bus.id());

        Component oneBit = place(context.openDocument(), StandardComponentTypes.INPUT_PIN, 0, 10, Map.of());
        doubleClick(0.6, 11);
        assertThat(context.configured).isEqualTo(oneBit);
        Component busOutput = place(context.openDocument(), StandardComponentTypes.OUTPUT_PIN, 0, 20,
                Map.of("width", 8));
        doubleClick(1.4, 21);
        assertThat(context.configured).isEqualTo(busOutput);
    }

    @Test
    void doubleClickOnTheValueBoxOfABusInputPinEditsItsValue() {
        Component bus = place(context.openDocument(), StandardComponentTypes.INPUT_PIN, 20, 0, Map.of("width", 8));
        java.awt.geom.Rectangle2D box = cl.almejo.vsim.ui.paint.InterfacePinPainter.valueBox(
                context.openDocument().registry().typeOf(bus), bus).orElseThrow();
        double gridX = box.getCenterX() / GridPoint.PIXELS_PER_UNIT;
        double gridY = box.getCenterY() / GridPoint.PIXELS_PER_UNIT;
        assertThat(gridX).isLessThan(20);
        doubleClick(gridX, gridY);
        assertThat(context.valueEdited).isEqualTo(bus);
        assertThat(context.selection.ids()).containsExactly(bus.id());
    }

    @Test
    void aClickOnABusInputPinStillTogglesIt() {
        Component bus = place(context.openDocument(), StandardComponentTypes.INPUT_PIN, 0, 0, Map.of("width", 4));
        waitUntil(() -> context.openDocument().latestSnapshot().componentState(bus.id().value())
                .equals(new VisibleState.SwitchState(Value.of(4, 0))));
        context.click(tool, 0.6, 1);
        waitUntil(() -> context.openDocument().latestSnapshot().componentState(bus.id().value())
                .equals(new VisibleState.SwitchState(Value.of(4, 0xF))));
        assertThat(context.valueEdited).isNull();
    }

    @Test
    void doubleClickOnAComponentLabelEditsTheLabelInsteadOfConfiguring() {
        Component gate = not(0, 10);
        context.openDocument().execute(new SetLabelCommand(gate.id(), "Compuerta U1"));
        Component labelled = context.openDocument().document().component(gate.id()).orElseThrow();
        Rectangle2D labelBounds = LabelLayout.componentLabel(context.openDocument().registry().typeOf(labelled),
                labelled).orElseThrow().bounds();
        double gridX = labelBounds.getCenterX() / GridPoint.PIXELS_PER_UNIT;
        double gridY = labelBounds.getCenterY() / GridPoint.PIXELS_PER_UNIT;
        tool.mousePressed(context, TestToolContext.at(gridX, gridY));
        tool.mouseReleased(context, TestToolContext.at(gridX, gridY));
        tool.mousePressed(context, TestToolContext.event(gridX, gridY, CanvasMouseEvent.PRIMARY, 2, false));
        tool.mouseReleased(context, TestToolContext.event(gridX, gridY, CanvasMouseEvent.PRIMARY, 2, false));
        assertThat(context.editedLabel).isEqualTo(labelled);
        assertThat(context.configured).isNull();
        assertThat(context.selection.ids()).containsExactly(gate.id());
    }

    @Test
    void rightClickSelectsTheElementAndOpensTheContextMenu() {
        Component gate = not(0, 0);
        tool.mousePressed(context, TestToolContext.event(2, 2, CanvasMouseEvent.SECONDARY, 1, false));
        assertThat(context.selection.ids()).containsExactly(gate.id());
        assertThat(context.contextMenuTarget).contains(gate);
    }

    @Test
    void rightClickOnEmptySpaceOpensTheCanvasMenu() {
        not(0, 0);
        context.click(tool, 2, 2);
        tool.mousePressed(context, TestToolContext.event(30, 30, CanvasMouseEvent.SECONDARY, 1, false));
        assertThat(context.selection.isEmpty()).isTrue();
        assertThat(context.contextMenuTarget).isEqualTo(Optional.empty());
    }

    @Test
    void dragFromAPinDrawsAWireAsOneUndoStep() {
        context.preferences.setWireMode(WireMode.PIECES); // one drag, one «L»; a click on a pin selects its part
        place(context.openDocument(), StandardComponentTypes.BUFFER, 0, 0, Map.of(StandardComponentTypes.NEGATE, true));
        context.drag(tool, 4.2, 2.1, 9, 2);
        assertThat(context.openDocument().document().wires()).singleElement()
                .satisfies(wire -> {
                    assertThat(wire.start()).isEqualTo(new GridPoint(4, 2));
                    assertThat(wire.end()).isEqualTo(new GridPoint(9, 2));
                });
        assertThat(context.openDocument().history().undoDescription()).contains("command.wire");
        assertThat(context.openDocument().document().components().get(0).position()).isEqualTo(GridPoint.ORIGIN);
    }

    @Test
    void tinyDragFromAPinIsAClick() {
        context.preferences.setWireMode(WireMode.PIECES); // one drag, one «L»; a click on a pin selects its part
        Component gate = not(0, 0);
        context.drag(tool, 4.1, 2, 4.3, 2.2);
        assertThat(context.openDocument().document().wires()).isEmpty();
        assertThat(context.selection.ids()).containsExactly(gate.id());
        assertThat(context.openDocument().history().undoDescription()).contains("command.add");
    }

    @Test
    void pressOnTheBodyAwayFromPinsStillMoves() {
        Component gate = not(0, 0);
        context.drag(tool, 2, 1, 5, 1);
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(new GridPoint(3, 0));
        assertThat(context.openDocument().document().wires()).isEmpty();
    }

    @Test
    void dragFromAnUnselectedWireStartsANewWireThere() {
        context.preferences.setWireMode(WireMode.PIECES); // one drag, one «L»; a click on a pin selects its part
        Wire existing = new Wire(context.openDocument().document().newWireId(), new GridPoint(0, 0),
                new GridPoint(10, 0));
        context.openDocument().execute(new AddWireCommand(existing));
        context.drag(tool, 5.2, 0.1, 5, 6);
        assertThat(context.openDocument().document().wires()).hasSize(2)
                .anySatisfy(wire -> {
                    assertThat(wire.start()).isEqualTo(new GridPoint(5, 0));
                    assertThat(wire.end()).isEqualTo(new GridPoint(5, 6));
                });
    }

    @Test
    void dragOfASelectedWireMovesIt() {
        Wire existing = new Wire(context.openDocument().document().newWireId(), new GridPoint(0, 0),
                new GridPoint(10, 0));
        context.openDocument().execute(new AddWireCommand(existing));
        context.click(tool, 5, 0.1);
        assertThat(context.selection.ids()).containsExactly(existing.id());
        context.drag(tool, 5, 0.1, 5, 3);
        assertThat(context.openDocument().document().wires()).singleElement()
                .satisfies(wire -> assertThat(wire.start()).isEqualTo(new GridPoint(0, 3)));
    }

    @Test
    void escapeCancelsAWireInProgress() {
        not(0, 0);
        tool.mousePressed(context, TestToolContext.at(4, 2));
        tool.mouseDragged(context, TestToolContext.at(9, 2));
        assertThat(tool.keyPressed(context, KeyEvent.VK_ESCAPE, false)).isTrue();
        tool.mouseReleased(context, TestToolContext.at(9, 2));
        assertThat(context.openDocument().document().wires()).isEmpty();
    }

    @Test
    void hoveringNearAPinHighlightsIt() {
        not(0, 0);
        tool.mouseMoved(context, TestToolContext.at(3.8, 2.3));
        assertThat(tool.hoverPin()).isEqualTo(new GridPoint(4, 2));
        tool.mouseMoved(context, TestToolContext.at(2, 2));
        assertThat(tool.hoverPin()).isNull();
    }

    @Test
    void wirePreviewIsPaintedWhileDragging() {
        context.preferences.setWireMode(WireMode.PIECES); // one drag, one «L»; a click on a pin selects its part
        not(0, 0);
        tool.mousePressed(context, TestToolContext.at(4, 2));
        tool.mouseDragged(context, TestToolContext.at(8, 5));
        tool.paintOverlay(TestToolContext.scratchGraphics(), context);
        assertThat(context.ghosts).hasSize(2).allMatch(Wire.class::isInstance);
    }

    @Test
    void pinJitterBetweenPressAndReleaseDrawsNoWire() {
        context.preferences.setWireMode(WireMode.PIECES); // one drag, one «L»; a click on a pin selects its part
        Component gate = not(4, 0);
        tool.mousePressed(context, TestToolContext.at(4.45, 2));
        tool.mouseDragged(context, TestToolContext.at(4.55, 2));
        tool.mouseReleased(context, TestToolContext.at(4.55, 2));
        assertThat(context.openDocument().document().wires()).isEmpty();
        assertThat(context.openDocument().history().undoDescription()).contains("command.add");
        assertThat(context.selection.ids()).containsExactly(gate.id());
    }

    @Test
    void clickingAWiredPinSelectsTheComponentNotTheWire() {
        context.preferences.setWireMode(WireMode.PIECES); // one drag, one «L»; a click on a pin selects its part
        Component gate = not(0, 0);
        context.openDocument().execute(new AddWireCommand(new Wire(context.openDocument().document().newWireId(),
                new GridPoint(4, 2), new GridPoint(9, 2))));
        context.click(tool, 4.3, 2);
        assertThat(context.selection.ids()).containsExactly(gate.id());
    }

    @Test
    void clickingAWiredSwitchNextToItsOutputPinTogglesIt() {
        context.preferences.setWireMode(WireMode.PIECES); // one drag, one «L»; a click on a pin selects its part
        Component lever = place(context.openDocument(), StandardComponentTypes.SWITCH, 0, 0, Map.of("value", "1"));
        GridPoint output = context.openDocument().registry().require(lever.typeId()).pinLocation(lever, 0);
        context.openDocument().execute(new AddWireCommand(new Wire(context.openDocument().document().newWireId(),
                output, new GridPoint(output.x() + 5, output.y()))));
        waitUntil(() -> context.openDocument().latestSnapshot().componentState(lever.id().value())
                .equals(new VisibleState.SwitchState(Value.ONE)));
        context.click(tool, output.x() + 0.2, output.y());
        waitUntil(() -> context.openDocument().latestSnapshot().componentState(lever.id().value())
                .equals(new VisibleState.SwitchState(Value.ZERO)));
        assertThat(context.selection.ids()).containsExactly(lever.id());
    }

    @Test
    void deactivatingClearsTheHoverRingAndAnyPressInProgress() {
        not(0, 0);
        tool.mouseMoved(context, TestToolContext.at(3.8, 2.3));
        tool.mousePressed(context, TestToolContext.at(4, 2));
        tool.mouseDragged(context, TestToolContext.at(9, 2));
        tool.deactivated(context);
        assertThat(tool.hoverPin()).isNull();
        tool.mouseReleased(context, TestToolContext.at(9, 2));
        assertThat(context.openDocument().document().wires()).isEmpty();
    }

    @Test
    void releaseRecomputesTheHoverRing() {
        not(0, 0);
        tool.mouseMoved(context, TestToolContext.at(3.8, 2.3));
        tool.mousePressed(context, TestToolContext.at(2, 2));
        tool.mouseDragged(context, TestToolContext.at(2.2, 2));
        tool.mouseReleased(context, TestToolContext.at(2.2, 2));
        assertThat(tool.hoverPin()).isNull();
    }

    @Test
    void releaseNextToAPinShowsTheRing() {
        not(0, 0);
        tool.mousePressed(context, TestToolContext.at(2, 2));
        tool.mouseDragged(context, TestToolContext.at(2.2, 2));
        tool.mouseReleased(context, TestToolContext.at(4.2, 2));
        assertThat(tool.hoverPin()).isEqualTo(new GridPoint(4, 2));
    }

    @Test
    void leavingTheCanvasClearsTheHoverRing() {
        not(0, 0);
        tool.mouseMoved(context, TestToolContext.at(3.8, 2.3));
        assertThat(tool.hoverPin()).isNotNull();
        tool.mouseExited(context);
        assertThat(tool.hoverPin()).isNull();
    }

    @Test
    void aFirstPressWithClickCountTwoAfterActivationDoesNotConfigure() {
        Component gate = not(0, 0);
        tool.activated(context);
        tool.mousePressed(context, TestToolContext.event(2, 2, CanvasMouseEvent.PRIMARY, 2, false));
        tool.mouseReleased(context, TestToolContext.event(2, 2, CanvasMouseEvent.PRIMARY, 2, false));
        assertThat(context.configured).isNull();
        assertThat(context.selection.ids()).containsExactly(gate.id());
    }

    @Test
    void shiftClickAddsAndRemovesElements() {
        Component first = not(0, 0);
        Component second = not(10, 0);
        context.click(tool, 2, 2);
        context.clickWith(tool, 12, 2, true, false);
        assertThat(context.selection.ids()).containsExactlyInAnyOrder(first.id(), second.id());
        context.clickWith(tool, 2, 2, true, false);
        assertThat(context.selection.ids()).containsExactly(second.id());
    }

    @Test
    void controlClickTogglesToo() {
        Component first = not(0, 0);
        Component second = not(10, 0);
        context.clickWith(tool, 2, 2, false, true);
        context.clickWith(tool, 12, 2, false, true);
        assertThat(context.selection.ids()).containsExactlyInAnyOrder(first.id(), second.id());
        context.clickWith(tool, 12, 2, false, true);
        assertThat(context.selection.ids()).containsExactly(first.id());
    }

    @Test
    void shiftClickOnAPinTogglesItsComponentWithoutDrawing() {
        Component gate = not(0, 0);
        context.clickWith(tool, 4.1, 2, true, false);
        assertThat(context.selection.ids()).containsExactly(gate.id());
        assertThat(context.openDocument().document().wires()).isEmpty();
    }

    @Test
    void plainClickOnAnUnselectedElementReplacesTheSelection() {
        not(0, 0);
        not(10, 0);
        Component third = not(20, 0);
        context.clickWith(tool, 2, 2, true, false);
        context.clickWith(tool, 12, 2, true, false);
        context.click(tool, 22, 2);
        assertThat(context.selection.ids()).containsExactly(third.id());
    }

    @Test
    void plainClickOnAnElementOfAMultiSelectionNarrowsTheSelectionToIt() {
        Component first = not(0, 0);
        Component second = not(10, 0);
        context.selection.set(List.of(first.id(), second.id()));
        tool.mousePressed(context, TestToolContext.at(2, 2));
        assertThat(context.selection.ids()).containsExactlyInAnyOrder(first.id(), second.id());
        tool.mouseReleased(context, TestToolContext.at(2, 2));
        assertThat(context.selection.ids()).containsExactly(first.id());
        context.selection.set(List.of(first.id(), second.id()));
        context.preferences.setWireMode(WireMode.PIECES); // in the continuous mode a click on a pin starts a wire
        context.click(tool, 14.1, 2);
        assertThat(context.selection.ids()).containsExactly(second.id());
        assertThat(context.openDocument().document().wires()).isEmpty();
    }

    @Test
    void draggingAnElementOfAMultiSelectionMovesTheWholeGroupAsOneStep() {
        Component first = not(0, 0);
        Component second = not(10, 0);
        Wire wire = new Wire(context.openDocument().document().newWireId(), new GridPoint(0, 8), new GridPoint(6, 8));
        context.openDocument().execute(new AddWireCommand(wire));
        context.selection.set(List.of(first.id(), second.id(), wire.id()));
        context.drag(tool, 2, 2, 5, 3);
        var document = context.openDocument().document();
        assertThat(document.component(first.id()).orElseThrow().position()).isEqualTo(new GridPoint(3, 1));
        assertThat(document.component(second.id()).orElseThrow().position()).isEqualTo(new GridPoint(13, 1));
        assertThat(document.wire(wire.id()).orElseThrow().start()).isEqualTo(new GridPoint(3, 9));
        assertThat(context.openDocument().history().undoDescription()).contains("command.move");
        context.openDocument().history().undo();
        assertThat(document.component(first.id()).orElseThrow().position()).isEqualTo(GridPoint.ORIGIN);
        assertThat(document.component(second.id()).orElseThrow().position()).isEqualTo(new GridPoint(10, 0));
        assertThat(document.wire(wire.id()).orElseThrow().start()).isEqualTo(new GridPoint(0, 8));
    }

    @Test
    void pressOnAPinOfASelectedComponentInAMultiSelectionMovesTheGroup() {
        Component first = not(0, 0);
        Component second = not(10, 0);
        context.selection.set(List.of(first.id(), second.id()));
        context.drag(tool, 4.1, 2, 7.1, 2);
        var document = context.openDocument().document();
        assertThat(document.wires()).isEmpty();
        assertThat(document.component(first.id()).orElseThrow().position()).isEqualTo(new GridPoint(3, 0));
        assertThat(document.component(second.id()).orElseThrow().position()).isEqualTo(new GridPoint(13, 0));
        assertThat(context.openDocument().history().undoDescription()).contains("command.move");
    }

    @Test
    void pinOfAComponentOutsideTheSelectionStillStartsAWire() {
        context.preferences.setWireMode(WireMode.PIECES); // one drag, one «L»; a click on a pin selects its part
        Component first = not(0, 0);
        Component second = not(10, 0);
        not(20, 0);
        context.selection.set(List.of(first.id(), second.id()));
        context.drag(tool, 24.1, 2, 28, 2);
        assertThat(context.openDocument().document().wires()).singleElement().satisfies(wire -> {
            assertThat(wire.start()).isEqualTo(new GridPoint(24, 2));
            assertThat(wire.end()).isEqualTo(new GridPoint(28, 2));
        });
        assertThat(context.openDocument().document().component(first.id()).orElseThrow().position())
                .isEqualTo(GridPoint.ORIGIN);
    }

    @Test
    void pinOfTheOnlySelectedComponentStillStartsAWire() {
        context.preferences.setWireMode(WireMode.PIECES); // one drag, one «L»; a click on a pin selects its part
        Component gate = not(0, 0);
        context.click(tool, 2, 2);
        context.drag(tool, 4.1, 2, 9, 2);
        assertThat(context.openDocument().document().wires()).hasSize(1);
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(GridPoint.ORIGIN);
    }

    @Test
    void controlPressDoesNotDragButShiftPressMovesTheSelection() {
        Component gate = not(0, 0);
        context.click(tool, 2, 2);
        context.dragWith(tool, 2, 2, 5, 3, false, true);
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(GridPoint.ORIGIN);
        assertThat(context.selection.isEmpty()).isTrue();
        context.click(tool, 2, 2);
        context.dragWith(tool, 2, 2, 5, 3, true, false);
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(new GridPoint(3, 1));
        assertThat(context.selection.ids()).containsExactly(gate.id());
        context.openDocument().history().undo();
        context.selection.clear();
        context.dragWith(tool, 4.1, 2, 9, 2, false, true);
        assertThat(context.openDocument().document().wires()).isEmpty();
        assertThat(context.selection.ids()).containsExactly(gate.id());
        assertThat(context.openDocument().history().undoDescription()).contains("command.add");
    }

    private Wire wireFrom(int startX, int startY, int endX, int endY) {
        Wire wire = new Wire(context.openDocument().document().newWireId(), new GridPoint(startX, startY),
                new GridPoint(endX, endY));
        context.openDocument().execute(new AddWireCommand(wire));
        return wire;
    }

    private TextLabel labelAt(int x, int y) {
        TextLabel label = new TextLabel(context.openDocument().document().newLabelId(), new GridPoint(x, y), "nota");
        context.openDocument().execute(new AddElementsCommand(List.of(label)));
        return label;
    }

    @Test
    void bandSelectsEverythingFullyInsideWithoutAnUndoStep() {
        Component inside = not(0, 0);
        not(10, 0);
        Wire wire = wireFrom(0, 8, 6, 8);
        TextLabel note = labelAt(2, 10);
        String before = context.openDocument().history().undoDescription().toString();
        context.drag(tool, -1, -1, 7, 11);
        assertThat(context.selection.ids()).containsExactlyInAnyOrder(inside.id(), wire.id(), note.id());
        assertThat(context.openDocument().history().undoDescription().toString()).isEqualTo(before);
    }

    @Test
    void bandEnclosingABusPinsBodyAndValueBoxSelectsIt() {
        Component bus = place(context.openDocument(), StandardComponentTypes.INPUT_PIN, 20, 0, Map.of("width", 8));
        java.awt.geom.Rectangle2D area = cl.almejo.vsim.ui.canvas.SelectionArea.of(bus,
                context.openDocument().registry());
        double unit = GridPoint.PIXELS_PER_UNIT;
        context.drag(tool, Math.floor(area.getMinX() / unit) - 1, Math.floor(area.getMinY() / unit) - 1,
                Math.ceil(area.getMaxX() / unit) + 1, Math.ceil(area.getMaxY() / unit) + 1);
        assertThat(context.selection.ids()).containsExactly(bus.id());
    }

    @Test
    void bandEnclosingOnlyABusPinsBodyLeavesItOut() {
        // decision: "fully inside" counts what the pin draws, its value box included (like its selection outline)
        Component bus = place(context.openDocument(), StandardComponentTypes.INPUT_PIN, 20, 0, Map.of("width", 8));
        cl.almejo.vsim.core.geometry.Bounds body = context.openDocument().registry().typeOf(bus).bounds(bus);
        context.drag(tool, body.x() - 0.5, body.y() - 0.5, body.maximumX() + 0.5, body.maximumY() + 0.5);
        assertThat(context.selection.ids()).isEmpty();
    }

    @Test
    void bandEnclosingOnlyAOneBitPinsBodySelectsIt() {
        Component pin = place(context.openDocument(), StandardComponentTypes.INPUT_PIN, 20, 0, Map.of());
        cl.almejo.vsim.core.geometry.Bounds body = context.openDocument().registry().typeOf(pin).bounds(pin);
        context.drag(tool, body.x() - 0.5, body.y() - 0.5, body.maximumX() + 0.5, body.maximumY() + 0.5);
        assertThat(context.selection.ids()).containsExactly(pin.id());
    }

    @Test
    void partlyCoveredElementsAreLeftOut() {
        Component inside = not(0, 0);
        not(10, 0);
        wireFrom(0, 8, 20, 8);
        context.drag(tool, -1, -1, 12, 9);
        assertThat(context.selection.ids()).containsExactly(inside.id());
    }

    @Test
    void bandWorksInAnyDirection() {
        Component gate = not(0, 0);
        context.drag(tool, 5, 5, -1, -1);
        assertThat(context.selection.ids()).containsExactly(gate.id());
        context.selection.clear();
        context.drag(tool, 5, -1, -1, 5);
        assertThat(context.selection.ids()).containsExactly(gate.id());
        context.selection.clear();
        context.drag(tool, -1, 5, 5, -1);
        assertThat(context.selection.ids()).containsExactly(gate.id());
    }

    @Test
    void plainBandReplacesAndShiftOrControlBandAdds() {
        Component first = not(0, 0);
        Component second = not(10, 0);
        context.click(tool, 12, 2);
        context.drag(tool, -1, -1, 5, 5);
        assertThat(context.selection.ids()).containsExactly(first.id());
        context.click(tool, 12, 2);
        context.dragWith(tool, -1, -1, 5, 5, true, false);
        assertThat(context.selection.ids()).containsExactlyInAnyOrder(first.id(), second.id());
        context.selection.select(second.id());
        context.dragWith(tool, -1, -1, 5, 5, false, true);
        assertThat(context.selection.ids()).containsExactlyInAnyOrder(first.id(), second.id());
    }

    @Test
    void controlShiftBandTakesTheEnclosedElementsOutOfTheSelection() {
        Component first = not(0, 0);
        Component second = not(10, 0);
        Component third = not(20, 0);
        context.selection.set(java.util.Set.of(first.id(), second.id(), third.id()));
        context.dragWith(tool, -1, -1, 15, 5, true, true);
        assertThat(context.selection.ids()).containsExactly(third.id());
    }

    @Test
    void controlShiftBandLeavesPartlyCoveredAndUnselectedElementsAlone() {
        Component first = not(0, 0);
        Component second = not(10, 0);
        not(20, 0);
        context.selection.set(java.util.Set.of(first.id(), second.id()));
        context.dragWith(tool, -1, -1, 12, 5, true, true);
        assertThat(context.selection.ids()).containsExactly(second.id());
        context.dragWith(tool, 19, -1, 25, 5, true, true);
        assertThat(context.selection.ids()).containsExactly(second.id());
        context.clickWith(tool, 30, 30, true, true);
        assertThat(context.selection.ids()).containsExactly(second.id());
    }

    @Test
    void theSubtractBandIsPaintedDifferentlyFromTheAdditiveOne() {
        not(0, 0);
        tool.mousePressed(context, TestToolContext.withModifiers(-1, -1, true, false));
        tool.mouseDragged(context, TestToolContext.withModifiers(5, 3, true, false));
        java.awt.image.BufferedImage adding = paintBandWithPhase(0);
        tool.mouseReleased(context, TestToolContext.withModifiers(5, 3, true, false));
        tool.mousePressed(context, TestToolContext.withModifiers(-1, -1, true, true));
        tool.mouseDragged(context, TestToolContext.withModifiers(5, 3, true, true));
        java.awt.image.BufferedImage removing = paintBandWithPhase(0);
        tool.mouseReleased(context, TestToolContext.withModifiers(5, 3, true, true));
        boolean different = false;
        for (int y = 0; y < adding.getHeight() && !different; y++) {
            for (int x = 0; x < adding.getWidth() && !different; x++) {
                different = adding.getRGB(x, y) != removing.getRGB(x, y);
            }
        }
        assertThat(different).isTrue();
    }

    @Test
    void shiftClickOnEmptySpaceKeepsTheSelection() {
        Component gate = not(0, 0);
        context.click(tool, 2, 2);
        context.clickWith(tool, 30, 30, true, false);
        assertThat(context.selection.ids()).containsExactly(gate.id());
    }

    @Test
    void escapeCancelsTheBand() {
        Component gate = not(0, 0);
        not(10, 0);
        context.click(tool, 2, 2);
        tool.mousePressed(context, TestToolContext.at(-1, -1));
        tool.mouseDragged(context, TestToolContext.at(15, 5));
        assertThat(tool.keyPressed(context, KeyEvent.VK_ESCAPE, false)).isTrue();
        assertThat(tool.rubberBand()).isNull();
        tool.mouseReleased(context, TestToolContext.at(15, 5));
        assertThat(context.selection.ids()).containsExactly(gate.id());
    }

    @Test
    void theBandIsPaintedWhileDragging() {
        not(0, 0);
        tool.mousePressed(context, TestToolContext.at(-1, -1));
        tool.mouseDragged(context, TestToolContext.at(5, 3));
        assertThat(tool.rubberBand()).isEqualTo(new Rectangle2D.Double(-1, -1, 6, 4));
        tool.paintOverlay(TestToolContext.scratchGraphics(), context);
        tool.mouseReleased(context, TestToolContext.at(5, 3));
        assertThat(tool.rubberBand()).isNull();
    }

    @Test
    void theBandIsPaintedWithThePhaseFromTheContext() {
        not(0, 0);
        tool.mousePressed(context, TestToolContext.at(-1, -1));
        tool.mouseDragged(context, TestToolContext.at(5, 3));
        assertThat(tool.animatesOutline()).isTrue();
        java.awt.image.BufferedImage first = paintBandWithPhase(0);
        java.awt.image.BufferedImage second = paintBandWithPhase(3);
        boolean different = false;
        for (int y = 0; y < first.getHeight() && !different; y++) {
            for (int x = 0; x < first.getWidth() && !different; x++) {
                different = first.getRGB(x, y) != second.getRGB(x, y);
            }
        }
        assertThat(different).isTrue();
        tool.mouseReleased(context, TestToolContext.at(5, 3));
        assertThat(tool.animatesOutline()).isFalse();
    }

    private java.awt.image.BufferedImage paintBandWithPhase(double phase) {
        context.selectionDashPhase = phase;
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(200, 150,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = image.createGraphics();
        graphics.translate(40, 40);
        tool.paintOverlay(graphics, context);
        graphics.dispose();
        return image;
    }

    @Test
    void doubleClickOnAFreeTextEditsIt() {
        TextLabel label = labelAt(10, 10);
        tool.mousePressed(context, TestToolContext.at(10.3, 10.5));
        tool.mouseReleased(context, TestToolContext.at(10.3, 10.5));
        tool.mousePressed(context, TestToolContext.event(10.3, 10.5, CanvasMouseEvent.PRIMARY, 2, false));
        tool.mouseReleased(context, TestToolContext.event(10.3, 10.5, CanvasMouseEvent.PRIMARY, 2, false));
        assertThat(context.editedLabel).isEqualTo(label);
        assertThat(context.selection.ids()).containsExactly(label.id());
        assertThat(context.configured).isNull();
    }

    @Test
    void draggingAFreeTextMovesIt() {
        TextLabel label = labelAt(10, 10);
        context.drag(tool, 10.3, 10.5, 13.3, 12.5);
        assertThat(context.openDocument().document().label(label.id()).orElseThrow().position())
                .isEqualTo(new GridPoint(13, 12));
        assertThat(context.openDocument().history().undoDescription()).contains("command.move");
    }

    @Test
    void movingFromIsKnownOnlyWhileTheSelectionMayBeMoved() {
        not(0, 0);
        assertThat(tool.movingFrom()).isEmpty();
        tool.mousePressed(context, TestToolContext.at(2, 2));
        tool.mouseDragged(context, TestToolContext.at(5, 3));
        assertThat(tool.movingFrom()).contains(new GridPoint(2, 2));
        tool.mouseReleased(context, TestToolContext.at(5, 3));
        assertThat(tool.movingFrom()).isEmpty();
    }

    @Test
    void drawingAWireFromAPinIsNotAMove() {
        not(0, 0);
        tool.mousePressed(context, TestToolContext.at(4, 2));
        tool.mouseDragged(context, TestToolContext.at(8, 2));
        assertThat(tool.movingFrom()).isEmpty();
    }

    @Test
    void cancelMoveAbandonsTheDragWithoutAnUndoStep() {
        Component gate = not(0, 0);
        tool.mousePressed(context, TestToolContext.at(2, 2));
        tool.mouseDragged(context, TestToolContext.at(5, 3));
        tool.cancelMove(context);
        tool.mouseReleased(context, TestToolContext.at(5, 3));
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(GridPoint.ORIGIN);
        assertThat(context.openDocument().history().undoDescription()).contains("command.add");
        assertThat(context.selection.ids()).containsExactly(gate.id());
        assertThat(tool.movingFrom()).isEmpty();
    }

    @Test
    void movingFromIsEmptyWhileARubberBandIsDragged() {
        not(0, 0);
        tool.mousePressed(context, TestToolContext.at(-1, -1));
        tool.mouseDragged(context, TestToolContext.at(5, 3));
        assertThat(tool.movingFrom()).isEmpty();
        tool.mouseReleased(context, TestToolContext.at(5, 3));
    }

    @Test
    void pressOnAFreeTextOverAPinMovesTheTextInsteadOfStartingAWire() {
        not(0, 0); // output pin at (4, 2)
        TextLabel label = labelAt(4, 2);
        assertThat(context.hitTester().elementAt(context.openDocument().document(), new Point2D.Double(4.2, 2.4)))
                .contains(label);
        context.drag(tool, 4.2, 2.4, 8.2, 6.4);
        assertThat(context.openDocument().document().wires()).isEmpty();
        assertThat(context.openDocument().document().label(label.id()).orElseThrow().position())
                .isEqualTo(new GridPoint(8, 6));
        assertThat(context.selection.ids()).containsExactly(label.id());
    }

    @Test
    void autoscrollsOnlyWhileMovingTheSelectionOrDraggingABand() {
        not(0, 0);
        assertThat(tool.autoscrolls()).isFalse();
        tool.mousePressed(context, TestToolContext.at(2, 2));
        assertThat(tool.autoscrolls()).isTrue();
        tool.mouseReleased(context, TestToolContext.at(2, 2));
        assertThat(tool.autoscrolls()).isFalse();
        tool.mousePressed(context, TestToolContext.at(30, 30));
        tool.mouseDragged(context, TestToolContext.at(34, 34));
        assertThat(tool.autoscrolls()).isTrue();
        tool.mouseReleased(context, TestToolContext.at(34, 34));
        tool.mousePressed(context, TestToolContext.at(0, 2)); // the NOT input pin: draws a wire
        assertThat(tool.autoscrolls()).isFalse();
    }

    @Test
    void controlHeldAtTheReleaseCopiesTheSelectionAsOneUndoStep() {
        Component gate = not(0, 0);
        tool.mousePressed(context, TestToolContext.at(2, 2));
        tool.mouseDragged(context, TestToolContext.at(5, 3));
        tool.mouseReleased(context, TestToolContext.withModifiers(5, 3, false, true));

        List<Component> components = context.openDocument().document().components();
        assertThat(components).hasSize(2);
        assertThat(context.openDocument().document().component(gate.id()).orElseThrow().position())
                .isEqualTo(GridPoint.ORIGIN);
        Component copy = components.get(1);
        assertThat(copy.position()).isEqualTo(new GridPoint(3, 1));
        assertThat(context.selection.ids()).containsExactly(copy.id());
        assertThat(context.openDocument().history().undoDescription()).contains("command.paste");
        context.openDocument().history().undo();
        assertThat(context.openDocument().document().components()).containsExactly(gate);
    }

    // --- entering a user component (spec §4.4) ---

    private Component inverterInstance(int x, int y) {
        if (context.openDocument().document().definition(ExampleDefinitions.INVERTER).isEmpty()) {
            context.openDocument().execute(new PutDefinitionsCommand(List.of(ExampleDefinitions.inverter())));
        }
        return place(context.openDocument(), SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), x, y, Map.of());
    }

    @Test
    void doubleClickOnACustomInstanceEnters() {
        Component instance = inverterInstance(0, 0);
        doubleClick(2, 1);
        assertThat(context.entered).isEqualTo(instance);
        assertThat(context.configured).isNull();
        assertThat(context.selection.ids()).containsExactly(instance.id());
    }

    @Test
    void doubleClickOnABuiltInPartStillConfigures() {
        Component gate = not(0, 0);
        doubleClick(2, 2);
        assertThat(context.configured).isEqualTo(gate);
        assertThat(context.entered).isNull();
    }

    @Test
    void doubleClickOnTheLabelOfACustomInstanceStillEditsIt() {
        Component instance = inverterInstance(0, 10);
        context.openDocument().execute(new SetLabelCommand(instance.id(), "U4"));
        Component labelled = context.openDocument().document().component(instance.id()).orElseThrow();
        Rectangle2D labelBounds = LabelLayout.componentLabel(context.openDocument().registry().typeOf(labelled),
                labelled).orElseThrow().bounds();
        doubleClick(labelBounds.getCenterX() / GridPoint.PIXELS_PER_UNIT,
                labelBounds.getCenterY() / GridPoint.PIXELS_PER_UNIT);
        assertThat(context.editedLabel).isEqualTo(labelled);
        assertThat(context.entered).isNull();
    }

    @Test
    void enterWithExactlyOneCustomInstanceSelectedEnters() {
        Component instance = inverterInstance(0, 0);
        context.selection.select(instance.id());
        assertThat(tool.keyPressed(context, KeyEvent.VK_ENTER, false)).isTrue();
        assertThat(context.entered).isEqualTo(instance);
    }

    @Test
    void enterWithAnythingElseSelectedIsNotTaken() {
        Component instance = inverterInstance(0, 0);
        Component gate = not(0, 20);
        context.selection.select(gate.id());
        assertThat(tool.keyPressed(context, KeyEvent.VK_ENTER, false)).isFalse();
        context.selection.select(instance.id());
        context.selection.add(gate.id());
        assertThat(tool.keyPressed(context, KeyEvent.VK_ENTER, false)).isFalse();
        assertThat(context.entered).isNull();
    }

    @Test
    void hoveringACustomInstanceShowsTheEnterChipAndAClickOnItEnters() {
        Component instance = inverterInstance(0, 0);
        tool.mouseMoved(context, TestToolContext.at(2, 1));
        Rectangle2D chip = tool.enterChipBounds(context).orElseThrow();
        double gridX = chip.getCenterX() / GridPoint.PIXELS_PER_UNIT;
        double gridY = chip.getCenterY() / GridPoint.PIXELS_PER_UNIT;
        tool.mouseMoved(context, TestToolContext.at(gridX, gridY));
        assertThat(tool.enterChipBounds(context)).contains(chip); // still shown with the pointer on it

        context.click(tool, gridX, gridY);

        assertThat(context.entered).isEqualTo(instance);
        assertThat(context.openDocument().document().component(instance.id()).orElseThrow().position())
                .isEqualTo(instance.position());
    }

    @Test
    void thePointerOverTheEnterChipShowsAHandAndLeavingItGivesTheCursorBack() {
        inverterInstance(0, 0);
        tool.mouseMoved(context, TestToolContext.at(2, 1));
        CanvasCursor onTheInstance = Objects.requireNonNullElse(context.lastCursor(), CanvasCursor.DEFAULT);
        assertThat(onTheInstance).isNotEqualTo(CanvasCursor.HAND);
        Rectangle2D chip = tool.enterChipBounds(context).orElseThrow();
        double gridX = chip.getCenterX() / GridPoint.PIXELS_PER_UNIT;
        double gridY = chip.getCenterY() / GridPoint.PIXELS_PER_UNIT;

        tool.mouseMoved(context, TestToolContext.at(gridX, gridY));
        assertThat(context.lastCursor()).isEqualTo(CanvasCursor.HAND);

        tool.mouseMoved(context, TestToolContext.at(2, 1));
        assertThat(context.lastCursor()).isEqualTo(onTheInstance);
        tool.mouseMoved(context, TestToolContext.at(gridX, gridY));
        tool.mouseMoved(context, TestToolContext.at(40, 40));
        assertThat(context.lastCursor()).isEqualTo(CanvasCursor.DEFAULT);
    }

    @Test
    void aBuiltInPartOrEmptySpaceShowsNoChip() {
        not(0, 0);
        tool.mouseMoved(context, TestToolContext.at(2, 2));
        assertThat(tool.enterChipBounds(context)).isEmpty();
        inverterInstance(0, 20);
        tool.mouseMoved(context, TestToolContext.at(2, 21));
        assertThat(tool.enterChipBounds(context)).isPresent();
        tool.mouseMoved(context, TestToolContext.at(40, 40));
        assertThat(tool.enterChipBounds(context)).isEmpty();
    }

    /** The inverter drawn as a triangle pointing right: its top-right corner of the extent is empty. */
    private Component triangleInstance(int x, int y) {
        int full = 4 * SymbolPoint.EIGHTHS;
        SymbolPath triangle = new SymbolPath(List.of(
                new SymbolNode(new SymbolPoint(0, 0), Optional.empty()),
                new SymbolNode(new SymbolPoint(0, full), Optional.empty()),
                new SymbolNode(new SymbolPoint(full, full / 2), Optional.empty())), true, false);
        SymbolDrawing drawing = new SymbolDrawing(new GridSize(4, 4), List.<SymbolElement>of(triangle), true);
        context.openDocument().execute(new PutDefinitionsCommand(
                List.of(ExampleDefinitions.inverter().withAppearance(Optional.of(drawing)))));
        return place(context.openDocument(), SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), x, y, Map.of());
    }

    @Test
    void theEnterChipStaysWhilePointerCrossesTheEmptyPartOfTheExtentOfACustomShape() {
        Component instance = triangleInstance(0, 0);
        tool.mouseMoved(context, TestToolContext.at(0.5, 2)); // on the drawn shape
        Rectangle2D chip = tool.enterChipBounds(context).orElseThrow();
        tool.mouseMoved(context, TestToolContext.at(3.6, 0.3)); // empty corner of the extent, outside the triangle
        assertThat(tool.enterChipBounds(context)).contains(chip);
        double gridX = chip.getCenterX() / GridPoint.PIXELS_PER_UNIT;
        double gridY = chip.getCenterY() / GridPoint.PIXELS_PER_UNIT;
        tool.mouseMoved(context, TestToolContext.at(gridX, gridY));
        assertThat(tool.enterChipBounds(context)).contains(chip);

        context.click(tool, gridX, gridY);

        assertThat(context.entered).isEqualTo(instance);
    }

    @Test
    void theEnterChipOfACustomShapeGoesWhenThePointerLeavesTheExtent() {
        triangleInstance(0, 0);
        tool.mouseMoved(context, TestToolContext.at(0.5, 2));
        assertThat(tool.enterChipBounds(context)).isPresent();
        tool.mouseMoved(context, TestToolContext.at(3.6, 0.3));
        tool.mouseMoved(context, TestToolContext.at(10, 10));
        assertThat(tool.enterChipBounds(context)).isEmpty();
    }

    @Test
    void theEnterChipStaysOnAStraightPathFromTheShapeToItEvenWhenThePathLeavesTheExtentBesideTheChip() {
        triangleInstance(0, 0);
        tool.mouseMoved(context, TestToolContext.at(0.5, 3));
        Rectangle2D chip = tool.enterChipBounds(context).orElseThrow();
        double targetX = chip.getCenterX() / GridPoint.PIXELS_PER_UNIT;
        double targetY = chip.getCenterY() / GridPoint.PIXELS_PER_UNIT;
        double[][] starts = {{0.5, 3}, {3.5, 3.5}, {3, 2}, {1, 1}};
        for (double[] start : starts) {
            tool.mouseMoved(context, TestToolContext.at(start[0], start[1]));
            for (int step = 1; step <= 40; step++) {
                tool.mouseMoved(context, TestToolContext.at(start[0] + (targetX - start[0]) * step / 40,
                        start[1] + (targetY - start[1]) * step / 40));
                assertThat(tool.enterChipBounds(context)).as("from %s step %d", java.util.Arrays.toString(start), step)
                        .isPresent();
            }
        }
    }

    @Test
    void aRightPressInTheMiddleOfADragCancelsItWithoutChangingTheSelectionOrOpeningTheMenu() {
        Component first = not(0, 0);
        Component second = not(20, 0);
        context.openDocument().history().clear();
        GridPoint firstPosition = context.openDocument().document().component(first.id()).orElseThrow().position();

        tool.mousePressed(context, TestToolContext.event(2, 1, CanvasMouseEvent.PRIMARY, 1, false));
        tool.mouseDragged(context, TestToolContext.event(10, 1, CanvasMouseEvent.PRIMARY, 1, false));
        tool.mousePressed(context, TestToolContext.event(22, 1, CanvasMouseEvent.SECONDARY, 1, false));
        tool.mouseReleased(context, TestToolContext.event(22, 1, CanvasMouseEvent.SECONDARY, 1, false));
        tool.mouseReleased(context, TestToolContext.event(10, 1, CanvasMouseEvent.PRIMARY, 1, false));

        assertThat(context.contextMenuTarget).isNull();
        assertThat(context.selection.ids()).doesNotContain(second.id());
        assertThat(tool.isIdle()).isTrue();
        assertThat(context.openDocument().document().component(first.id()).orElseThrow().position())
                .isEqualTo(firstPosition);
        assertThat(context.openDocument().document().component(second.id()).orElseThrow().position())
                .isEqualTo(new GridPoint(20, 0));
        assertThat(context.openDocument().history().undoCommand()).isEmpty();
    }

    @Test
    void losingTheFocusInTheMiddleOfAMoveCancelsItLikeEscape() {
        Component first = not(0, 0);
        context.openDocument().history().clear();
        GridPoint firstPosition = context.openDocument().document().component(first.id()).orElseThrow().position();
        tool.mousePressed(context, TestToolContext.at(2, 1));
        tool.mouseDragged(context, TestToolContext.at(10, 1));
        assertThat(tool.isIdle()).isFalse();

        tool.focusLost(context); // a modal dialog took the release

        assertThat(tool.isIdle()).isTrue();
        assertThat(tool.holdsGesture()).isFalse();
        assertThat(tool.movingElements(context)).isEmpty();
        assertThat(tool.interrupt(context)).isEmpty();
        assertThat(context.openDocument().history().undoCommand()).isEmpty();
        tool.mouseReleased(context, TestToolContext.at(10, 1));
        assertThat(context.openDocument().document().component(first.id()).orElseThrow().position())
                .isEqualTo(firstPosition);
    }

    @Test
    void interruptingAMoveCancelsIt() {
        not(0, 0);
        tool.mousePressed(context, TestToolContext.at(2, 1));
        tool.mouseDragged(context, TestToolContext.at(10, 1));

        assertThat(tool.interrupt(context)).isEmpty();

        assertThat(tool.isIdle()).isTrue();
        assertThat(tool.movingElements(context)).isEmpty();
    }
}
