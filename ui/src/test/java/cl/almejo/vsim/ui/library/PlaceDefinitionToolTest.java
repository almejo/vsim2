package cl.almejo.vsim.ui.library;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import cl.almejo.vsim.ui.tools.TestToolContext;
import org.junit.jupiter.api.Test;

import java.awt.event.KeyEvent;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class PlaceDefinitionToolTest {

    private final DefinitionBundle doubleInverter = DefinitionBundle.of(ExampleDefinitions.doubleInverter(),
            id -> Optional.of(ExampleDefinitions.inverter()));

    @Test
    void placingBringsEveryDefinitionInOneUndoStep() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            PlaceDefinitionTool tool = new PlaceDefinitionTool(doubleInverter);
            context.setTool(tool);
            CircuitDocument document = context.openDocument().document();

            tool.mouseMoved(context, TestToolContext.at(10, 10));
            tool.paintOverlay(TestToolContext.scratchGraphics(), context);
            assertThat(context.ghosts).singleElement()
                    .extracting(element -> ((Component) element).typeId()).isEqualTo("subcircuit:double-inverter");

            tool.mousePressed(context, TestToolContext.at(10, 10));

            assertThat(document.definitions())
                    .containsExactly(ExampleDefinitions.inverter(), ExampleDefinitions.doubleInverter());
            Component instance = document.components().get(0);
            assertThat(document.components()).hasSize(1);
            assertThat(instance.position()).isEqualTo(new GridPoint(10, 10));
            assertThat(context.selection.ids()).containsExactly(instance.id());
            assertThat(context.tool).isSameAs(context.defaultTool);

            context.openDocument().history().undo();
            assertThat(document.definitions()).isEmpty();
            assertThat(document.components()).isEmpty();
        }
    }

    private static PlaceDefinitionTool.Extras extras(PlaceDefinitionTool.AfterPlacing afterPlacing) {
        return PlaceDefinitionTool.Extras.of("command.convertMachine", "Click to place", "Nothing was added",
                afterPlacing);
    }

    @Test
    void whileActiveItSaysWhatToDoAndEndingWithoutPlacingSaysNothingWasAdded() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            PlaceDefinitionTool tool = new PlaceDefinitionTool(doubleInverter, extras(PlaceDefinitionTool.AfterPlacing.STAY));
            context.setTool(tool);

            assertThat(tool.gesturePhrase(context)).isEqualTo("Click to place");
            tool.deactivated(context);

            assertThat(context.notices).containsExactly("Nothing was added");
            assertThat(context.openDocument().document().definitions()).isEmpty();
        }
    }

    @Test
    void placingKeepsItsOwnUndoLabelAndNeverSaysItWasCancelledNotEvenInOtherPanesTools() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            PlaceDefinitionTool.Extras extras = extras(PlaceDefinitionTool.AfterPlacing.STAY);
            PlaceDefinitionTool.Settled settled = new PlaceDefinitionTool.Settled();
            PlaceDefinitionTool tool = new PlaceDefinitionTool(doubleInverter, extras, settled);
            PlaceDefinitionTool otherPane = new PlaceDefinitionTool(doubleInverter, extras, settled);

            tool.mousePressed(context, TestToolContext.at(10, 10));
            tool.deactivated(context);
            otherPane.deactivated(context);

            assertThat(context.notices).isEmpty();
            assertThat(context.openDocument().history().undoDescription()).contains("command.convertMachine");
            assertThat(context.entered).isNull();
        }
    }

    @Test
    void theNewPiecesTabOpensAfterPlacingWhenAsked() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            new PlaceDefinitionTool(doubleInverter, extras(PlaceDefinitionTool.AfterPlacing.OPEN_ITS_TAB))
                    .mousePressed(context, TestToolContext.at(10, 10));

            assertThat(context.entered).isNotNull();
            assertThat(context.entered.typeId()).isEqualTo("subcircuit:double-inverter");
        }
    }

    @Test
    void shiftKeepsPlacingAndRKeysRotate() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            PlaceDefinitionTool tool = new PlaceDefinitionTool(doubleInverter);
            context.setTool(tool);
            assertThat(tool.keyStrokePressed(context, javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_R, 0))).isTrue();

            tool.mousePressed(context, TestToolContext.event(0, 0, CanvasMouseEvent.PRIMARY, 1, true));
            assertThat(context.tool).isSameAs(tool);
            tool.mousePressed(context, TestToolContext.at(10, 0));

            CircuitDocument document = context.openDocument().document();
            assertThat(document.components()).extracting(Component::rotation)
                    .containsExactly(Rotation.R90, Rotation.R90);
            assertThat(document.definitions()).hasSize(2);
            assertThat(context.tool).isSameAs(context.defaultTool);

            context.setTool(tool);
            assertThat(tool.keyPressed(context, KeyEvent.VK_ESCAPE, false)).isTrue();
            assertThat(context.tool).isSameAs(context.defaultTool);
        }
    }

    @Test
    void mMirrorsTheGhostAndThePlacedInstance() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            PlaceDefinitionTool tool = new PlaceDefinitionTool(doubleInverter);
            context.setTool(tool);
            assertThat(tool.keyStrokePressed(context, javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_M, 0))).isTrue();
            assertThat(tool.orientation().mirrored()).isTrue();
            tool.mousePressed(context, TestToolContext.at(0, 0));
            assertThat(context.openDocument().document().components()).singleElement()
                    .satisfies(placed -> assertThat(placed.mirrored()).isTrue());
        }
    }

    @Test
    void rotatesWithTheUsersBindingNotAFixedR() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            PlaceDefinitionTool tool = new PlaceDefinitionTool(doubleInverter);
            javax.swing.KeyStroke controlR = javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_R,
                    java.awt.event.InputEvent.CTRL_DOWN_MASK);
            context.keyBindings.assign("edit.rotateClockwise", controlR);
            assertThat(tool.keyStrokePressed(context, javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_R, 0))).isFalse();
            assertThat(tool.keyStrokePressed(context, controlR)).isTrue();
            assertThat(tool.rotation()).isEqualTo(Rotation.R90);
        }
    }

    @Test
    void aRightClickReturnsToTheDefaultToolWithoutPlacing() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            PlaceDefinitionTool tool = new PlaceDefinitionTool(doubleInverter);
            context.setTool(tool);

            tool.mousePressed(context, TestToolContext.event(4, 4, CanvasMouseEvent.SECONDARY, 1, false));

            assertThat(context.tool).isSameAs(context.defaultTool);
            assertThat(context.openDocument().document().definitions()).isEmpty();
        }
    }

    @Test
    void aRefusalAtTheClickIsToldAskedBeforeAnythingIsPlacedAndNoCancelFollowsInAnyPane() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            CircuitDocument document = context.openDocument().document();
            java.util.List<Integer> placedWhenAsked = new java.util.ArrayList<>();
            PlaceDefinitionTool.Extras extras = extras(PlaceDefinitionTool.AfterPlacing.STAY).refusingWhen(() -> {
                placedWhenAsked.add(document.components().size() + document.definitions().size());
                return Optional.of("Changed meanwhile");
            });
            PlaceDefinitionTool.Settled settled = new PlaceDefinitionTool.Settled();
            PlaceDefinitionTool tool = new PlaceDefinitionTool(doubleInverter, extras, settled);
            PlaceDefinitionTool otherPane = new PlaceDefinitionTool(doubleInverter, extras, settled);
            context.setTool(tool);

            tool.mousePressed(context, TestToolContext.at(10, 10));
            tool.deactivated(context);
            otherPane.deactivated(context);

            assertThat(placedWhenAsked).containsExactly(0);
            assertThat(context.notices).containsExactly("Changed meanwhile");
            assertThat(document.components()).isEmpty();
            assertThat(document.definitions()).isEmpty();
            assertThat(context.tool).isSameAs(context.defaultTool);
        }
    }

    @Test
    void theCancelIsToldOnceWhicheverPaneEndsFirst() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            PlaceDefinitionTool.Extras extras = extras(PlaceDefinitionTool.AfterPlacing.STAY);
            PlaceDefinitionTool.Settled settled = new PlaceDefinitionTool.Settled();
            PlaceDefinitionTool tool = new PlaceDefinitionTool(doubleInverter, extras, settled);
            PlaceDefinitionTool otherPane = new PlaceDefinitionTool(doubleInverter, extras, settled);

            otherPane.deactivated(context);
            tool.deactivated(context);

            assertThat(context.notices).containsExactly("Nothing was added");
        }
    }

    @Test
    void shiftCopiesTellNoCancelAfterTheFirstWasPlaced() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            PlaceDefinitionTool tool = new PlaceDefinitionTool(doubleInverter, extras(PlaceDefinitionTool.AfterPlacing.STAY));
            context.setTool(tool);

            tool.mousePressed(context, TestToolContext.event(0, 0, CanvasMouseEvent.PRIMARY, 1, true));
            tool.mousePressed(context, TestToolContext.event(10, 0, CanvasMouseEvent.PRIMARY, 1, true));
            tool.deactivated(context);

            assertThat(context.openDocument().document().components()).hasSize(2);
            assertThat(context.notices).isEmpty();
        }
    }

    @Test
    void thePlainExtrasAreSafeToShareAndNeverTellAnything() {
        try (TestToolContext context = TestToolContext.withNewDocument()) {
            PlaceDefinitionTool first = new PlaceDefinitionTool(doubleInverter, PlaceDefinitionTool.Extras.NONE);
            PlaceDefinitionTool second = new PlaceDefinitionTool(doubleInverter, PlaceDefinitionTool.Extras.NONE);

            second.deactivated(context);
            first.mousePressed(context, TestToolContext.at(10, 10));
            first.deactivated(context);
            second.mousePressed(context, TestToolContext.at(30, 10));

            assertThat(context.notices).isEmpty();
            assertThat(context.openDocument().document().components()).hasSize(2);
            assertThat(context.openDocument().history().undoDescription()).contains("command.add");
        }
    }
}
