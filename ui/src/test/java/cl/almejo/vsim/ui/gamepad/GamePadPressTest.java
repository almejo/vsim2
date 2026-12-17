package cl.almejo.vsim.ui.gamepad;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.tools.CanvasCursor;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import cl.almejo.vsim.ui.tools.SelectTool;
import cl.almejo.vsim.ui.tools.TestToolContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.awt.event.KeyEvent;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.gamepad.PlayingFixture.A;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.RIGHT;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.expectHeld;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.on;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.onTheBody;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.placeOf;
import static org.assertj.core.api.Assertions.assertThat;

/** The mouse on a «Control de juego» with the Select tool: the button drawn under the pointer is the one held. */
class GamePadPressTest {

    private final OpenDocument document = OpenDocument.createEmpty(StandardComponentTypes.registry());
    private final TestToolContext context = new TestToolContext(document);
    private final SelectTool tool = new SelectTool();

    @AfterEach
    void close() {
        document.close();
    }

    private static Component control(OpenDocument where, Rotation rotation) {
        Component placed = StandardComponentTypes.registry().require(StandardComponentTypes.GAME_PAD)
                .newComponent(new ElementId("c90"), new GridPoint(20, 20), rotation, Map.of(), "");
        where.execute(new AddElementsCommand(List.of(placed)));
        return placed;
    }

    @ParameterizedTest
    @EnumSource(Rotation.class)
    void eachButtonIsFoundWhereItIsDrawnInEveryRotation(Rotation rotation) {
        Component pad = control(document, rotation);
        for (int button = 0; button < 8; button++) {
            tool.mousePressed(context, on(document, pad, button));
            expectHeld(document, pad, button);
            tool.mouseReleased(context, on(document, pad, button));
            expectHeld(document, pad);
        }
    }

    @Test
    void escapeTheFocusAndAnotherToolLetItGo() {
        Component pad = control(document, Rotation.R0);
        List<Runnable> endings = List.of(() -> tool.keyPressed(context, KeyEvent.VK_ESCAPE, false),
                () -> tool.focusLost(context), () -> tool.deactivated(context));
        for (Runnable ending : endings) {
            tool.mousePressed(context, on(document, pad, A));
            expectHeld(document, pad, A);
            assertThat(tool.holdsGesture()).isTrue();

            ending.run();

            expectHeld(document, pad);
            assertThat(tool.holdsGesture()).isFalse();
        }
    }

    @Test
    void draggingFromAButtonKeepsItHeldAndMovesNothing() {
        Component pad = control(document, Rotation.R0);
        tool.mousePressed(context, on(document, pad, RIGHT));
        tool.mouseDragged(context, TestToolContext.at(60, 60));

        expectHeld(document, pad, RIGHT);
        tool.mouseReleased(context, TestToolContext.at(60, 60));
        assertThat(document.document().component(pad.id()).orElseThrow().position()).isEqualTo(pad.position());
    }

    @Test
    void quickPressesAreNeverADoubleClick() {
        Component pad = control(document, Rotation.R0);
        context.click(tool, placeOf(document, pad, A).getX(), placeOf(document, pad, A).getY());
        Point2D place = placeOf(document, pad, A);
        tool.mousePressed(context, TestToolContext.event(place.getX(), place.getY(), CanvasMouseEvent.PRIMARY, 2,
                false));

        expectHeld(document, pad, A);
        assertThat(context.configured).isNull();
    }

    @Test
    void shiftOnAButtonSelectsTheControlWithoutPressing() {
        Component pad = control(document, Rotation.R0);
        Point2D place = placeOf(document, pad, A);

        tool.mousePressed(context, TestToolContext.withModifiers(place.getX(), place.getY(), true, false));

        expectHeld(document, pad);
        assertThat(context.selection().ids()).containsExactly(pad.id());
    }

    @Test
    void theHandShowsOverAButtonOnly() {
        Component pad = control(document, Rotation.R0);
        tool.mouseMoved(context, on(document, pad, A));
        assertThat(context.lastCursor()).isEqualTo(CanvasCursor.HAND);

        tool.mouseMoved(context, onTheBody(pad));
        assertThat(context.lastCursor()).isEqualTo(CanvasCursor.DEFAULT);
    }

    @Test
    void aControlInsideAComponentIsHeldInThePieceBeingLookedAt() {
        document.execute(new PutDefinitionsCommand(List.of(ExampleDefinitions.inverter())));
        document.execute(new AddElementsCommand(List.of(new Component(new ElementId("c5"),
                SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), new GridPoint(0, 0), Rotation.R0, Map.of(),
                ""))));
        OpenDocument body = document.openBody(ExampleDefinitions.INVERTER, Optional.of("c5"));
        try {
            TestToolContext inside = new TestToolContext(body);
            Component pad = control(body, Rotation.R0);

            tool.mousePressed(inside, on(body, pad, A));
            expectHeld(body, pad, A);
            tool.mouseReleased(inside, on(body, pad, A));
            expectHeld(body, pad);
        } finally {
            body.close();
        }
    }
}
