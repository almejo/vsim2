package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.event.KeyEvent;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PlaceComponentToolTest {

    private final TestToolContext context = TestToolContext.withNewDocument();
    private final ComponentType clock = context.openDocument().registry().require(StandardComponentTypes.CLOCK);
    private final PlaceComponentTool tool = new PlaceComponentTool(clock);

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void aClickPlacesOneComponentAndReturnsToTheDefaultTool() {
        context.tool = tool;
        tool.mousePressed(context, TestToolContext.at(3.4, 4.6));
        assertThat(context.openDocument().document().components()).extracting(Component::position)
                .containsExactly(new GridPoint(3, 5));
        Component placed = context.openDocument().document().components().get(0);
        assertThat(placed.parameters()).isEqualTo(clock.resolveParameters(Map.of()));
        assertThat(context.selection.ids()).containsExactly(placed.id());
        assertThat(context.tool).isSameAs(context.defaultTool);
        context.openDocument().history().undo();
        assertThat(context.openDocument().document().components()).isEmpty();
    }

    @Test
    void shiftClickPlacesAndKeepsPlacing() {
        context.tool = tool;
        tool.mousePressed(context, TestToolContext.event(1, 1, CanvasMouseEvent.PRIMARY, 1, true));
        tool.mousePressed(context, TestToolContext.event(9, 1, CanvasMouseEvent.PRIMARY, 1, true));
        assertThat(context.openDocument().document().components()).hasSize(2);
        assertThat(context.tool).isSameAs(tool);
    }

    private static javax.swing.KeyStroke plainR() {
        return javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_R, 0);
    }

    private static javax.swing.KeyStroke shiftR() {
        return javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_R, java.awt.event.InputEvent.SHIFT_DOWN_MASK);
    }

    private static javax.swing.KeyStroke controlR() {
        return javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_R, java.awt.event.InputEvent.CTRL_DOWN_MASK);
    }

    @Test
    void rKeysRotateThePreviewAndTheNextPlacement() {
        assertThat(tool.keyStrokePressed(context, plainR())).isTrue();
        assertThat(tool.rotation()).isEqualTo(Rotation.R90);
        tool.keyStrokePressed(context, shiftR());
        tool.keyStrokePressed(context, shiftR());
        assertThat(tool.rotation()).isEqualTo(Rotation.R270);
        tool.mousePressed(context, TestToolContext.at(0, 0));
        assertThat(context.openDocument().document().components().get(0).rotation()).isEqualTo(Rotation.R270);
    }

    @Test
    void mKeysMirrorThePreviewAndTheNextPlacement() {
        assertThat(tool.keyStrokePressed(context, plainM())).isTrue();
        assertThat(tool.orientation()).isEqualTo(new Orientation(Rotation.R0, true));
        tool.mouseMoved(context, TestToolContext.at(2, 2));
        tool.paintOverlay(TestToolContext.scratchGraphics(), context);
        assertThat(context.ghosts).singleElement().isInstanceOfSatisfying(Component.class,
                ghost -> assertThat(ghost.mirrored()).isTrue());
        tool.keyStrokePressed(context, shiftM());
        assertThat(tool.orientation()).isEqualTo(new Orientation(Rotation.R180, false));
        tool.keyStrokePressed(context, plainM());
        tool.mousePressed(context, TestToolContext.at(0, 0));
        assertThat(context.openDocument().document().components().get(0).mirrored()).isTrue();
    }

    @Test
    void aPartWithAReadableScreenIgnoresTheMirrorKeys() {
        PlaceComponentTool terminalTool = new PlaceComponentTool(
                context.openDocument().registry().require(StandardComponentTypes.TERMINAL));
        assertThat(terminalTool.keyStrokePressed(context, plainM())).isTrue();
        assertThat(terminalTool.orientation()).isEqualTo(Orientation.UPRIGHT);
    }

    @Test
    void aSwitchOrLedPlacedWithMIsNeverStoredMirroredAndItsPinStaysWhereTheGhostShowsIt() {
        for (String typeId : java.util.List.of(StandardComponentTypes.SWITCH, StandardComponentTypes.LED)) {
            for (Map<String, Object> parameters : List.<Map<String, Object>>of(Map.of(), Map.of("width", 8))) {
                ComponentType type = context.openDocument().registry().require(typeId);
                PlaceComponentTool switchTool = new PlaceComponentTool(type, parameters);
                switchTool.keyStrokePressed(context, plainM());
                switchTool.mouseMoved(context, TestToolContext.at(10, 10));
                switchTool.paintOverlay(TestToolContext.scratchGraphics(), context);
                Component ghost = (Component) context.ghosts.get(context.ghosts.size() - 1);
                switchTool.mousePressed(context, TestToolContext.at(10, 10));
                java.util.List<Component> parts = context.openDocument().document().components();
                Component placed = parts.get(parts.size() - 1);
                assertThat(placed.mirrored()).as(typeId + parameters).isFalse();
                assertThat(ghost.mirrored()).as(typeId + parameters).isFalse();
                assertThat(placed).isEqualTo(ghost.withId(placed.id()));
                assertThat(cl.almejo.vsim.core.component.standard.MultiBitOrientation.normalized(placed, type))
                        .isEqualTo(placed);
            }
        }
    }

    private static javax.swing.KeyStroke plainM() {
        return javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_M, 0);
    }

    private static javax.swing.KeyStroke shiftM() {
        return javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_M, java.awt.event.InputEvent.SHIFT_DOWN_MASK);
    }

    @Test
    void theRotationFollowsTheUsersBindingAtOnce() {
        context.keyBindings.assign("edit.rotateClockwise", controlR());
        assertThat(tool.keyStrokePressed(context, plainR())).isFalse();
        assertThat(tool.rotation()).isEqualTo(Rotation.R0);
        assertThat(tool.keyStrokePressed(context, controlR())).isTrue();
        assertThat(tool.rotation()).isEqualTo(Rotation.R90);
        context.keyBindings.assign("edit.rotateCounterClockwise",
                javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_E, 0));
        assertThat(tool.keyStrokePressed(context, shiftR())).isFalse();
        tool.keyStrokePressed(context, javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_E, 0));
        assertThat(tool.rotation()).isEqualTo(Rotation.R0);
    }

    @Test
    void ghostFollowsTheMouse() {
        tool.mouseMoved(context, TestToolContext.at(7, 8));
        tool.paintOverlay(TestToolContext.scratchGraphics(), context);
        assertThat(context.ghosts).singleElement().isInstanceOfSatisfying(Component.class,
                ghost -> assertThat(ghost.position()).isEqualTo(new GridPoint(7, 8)));
    }

    @Test
    void escapeOrRightClickReturnToTheDefaultTool() {
        context.tool = tool;
        assertThat(tool.keyPressed(context, KeyEvent.VK_ESCAPE, false)).isTrue();
        assertThat(context.tool).isSameAs(context.defaultTool);
        context.tool = tool;
        tool.mousePressed(context, TestToolContext.event(0, 0, CanvasMouseEvent.SECONDARY, 1, false));
        assertThat(context.tool).isSameAs(context.defaultTool);
        assertThat(context.openDocument().document().components()).isEmpty();
    }
}
