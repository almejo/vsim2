package cl.almejo.vsim.core.command;

import cl.almejo.vsim.core.command.MirrorElementsCommand.Direction;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.MultiBitLayout;
import cl.almejo.vsim.core.component.standard.MultiBitOrientation;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.FrameTint;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MirrorElementsCommandTest {

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private CircuitDocument document = new CircuitDocument();

    private Component place(String typeId, int x, int y, Orientation orientation, Map<String, Object> parameters) {
        Component component = registry.require(typeId).newComponent(document.newComponentId(), new GridPoint(x, y),
                orientation, parameters, "");
        document.add(component);
        return component;
    }

    private Component current(ElementId id) {
        return document.component(id).orElseThrow();
    }

    private GridPoint pin(ElementId id, int pinIndex) {
        Component component = current(id);
        return registry.require(component.typeId()).pinLocation(component, pinIndex);
    }

    private String sideOf(ElementId id) {
        Component component = current(id);
        return MultiBitLayout.sideOf(registry.require(component.typeId()), component.parameters());
    }

    private void mirror(Direction direction, List<ElementId> ids) {
        new MirrorElementsCommand(ids, direction, registry).apply(document);
    }

    private void turn(boolean clockwise, List<ElementId> ids) {
        new RotateElementsCommand(ids, clockwise, registry).apply(document);
    }

    private Set<DocumentElement> elements() {
        return Set.copyOf(document.elements());
    }

    private static GridPoint reflected(GridPoint point, Bounds box, Direction direction) {
        return direction == Direction.HORIZONTAL
                ? new GridPoint(2 * box.x() + box.width() - point.x(), point.y())
                : new GridPoint(point.x(), 2 * box.y() + box.height() - point.y());
    }

    @Test
    void aGroupHoldingAPartThatCannotBeMirroredStaysAsItIs() {
        Component gate = place(StandardComponentTypes.BUFFER, 0, 0, Orientation.UPRIGHT, Map.of());
        Component terminal = place(StandardComponentTypes.TERMINAL, 20, 0, Orientation.UPRIGHT, Map.of());
        MirrorElementsCommand command = new MirrorElementsCommand(List.of(gate.id(), terminal.id()),
                Direction.HORIZONTAL, registry);
        assertThat(command.changes(document)).isFalse();
        command.apply(document);
        assertThat(current(gate.id())).isEqualTo(gate);
        assertThat(current(terminal.id())).isEqualTo(terminal);
        assertThat(MirrorElementsCommand.mirroredGroup(List.of(gate, terminal), Direction.VERTICAL, registry))
                .containsExactly(gate, terminal);
        assertThat(StandardComponentTypes.isMirrorable(StandardComponentTypes.TERMINAL)).isFalse();
        assertThat(StandardComponentTypes.isMirrorable(StandardComponentTypes.RAM)).isTrue();
    }

    @Test
    void aLonePartMirroredHasEveryPinReflectedInItsBoxInEveryOrientationAndDirection() {
        ComponentType adder = registry.require(StandardComponentTypes.ADDER);
        for (Direction direction : Direction.values()) {
            for (Orientation orientation : Orientation.all()) {
                document = new CircuitDocument();
                Component part = place(StandardComponentTypes.ADDER, 10, 20, orientation, Map.of());
                Bounds box = adder.bounds(part);
                List<GridPoint> before = adder.pinLocations(part);

                mirror(direction, List.of(part.id()));

                Component after = current(part.id());
                assertThat(after.mirrored()).isNotEqualTo(orientation.mirrored());
                assertThat(adder.bounds(after)).isEqualTo(box);
                List<GridPoint> expected = before.stream().map(point -> reflected(point, box, direction)).toList();
                assertThat(adder.pinLocations(after)).as("%s %s", direction, orientation).isEqualTo(expected);
            }
        }
    }

    private List<ElementId> mixedGroup(int width, int height) {
        Component first = place(StandardComponentTypes.ADDER, 10, 10, Orientation.UPRIGHT, Map.of());
        Component second = place(StandardComponentTypes.BUFFER, 10 + width, 10 + height,
                Orientation.of(Rotation.R90), Map.of());
        Wire wire = new Wire(document.newWireId(), new GridPoint(2, 3), new GridPoint(4 + width, 3));
        TextLabel label = new TextLabel(document.newLabelId(), new GridPoint(4 + width, 1), "x");
        Frame frame = new Frame(document.newFrameId(), new GridPoint(1, 1), 9 + width, 8 + height, "t",
                FrameTint.NONE, false);
        document.add(wire);
        document.add(label);
        document.add(frame);
        return List.of(first.id(), second.id(), wire.id(), label.id(), frame.id());
    }

    @Test
    void mirroringTwiceIsTheIdentityForEveryGroupShapeAndAxis() {
        for (int width = 0; width <= 6; width++) {
            for (int height = 0; height <= 6; height++) {
                for (Direction direction : Direction.values()) {
                    document = new CircuitDocument();
                    List<ElementId> ids = mixedGroup(width, height);
                    Set<DocumentElement> before = elements();
                    mirror(direction, ids);
                    assertThat(elements()).isNotEqualTo(before);
                    mirror(direction, ids);
                    assertThat(elements()).as("%s %dx%d", direction, width, height).isEqualTo(before);
                }
            }
        }
    }

    @Test
    void mirroringLeftToRightThenTurningClockwiseEqualsTurningCounterclockwiseThenMirroring() {
        // Bounds whose two halves have the same parity, so the turn pivot is the true centre.
        document = new CircuitDocument();
        List<ElementId> ids = mixedGroup(2, 2);
        Set<DocumentElement> start = elements();

        mirror(Direction.HORIZONTAL, ids);
        turn(true, ids);
        Set<DocumentElement> mirrorThenTurn = elements();

        document = new CircuitDocument();
        start.forEach(document::add);
        turn(false, ids);
        mirror(Direction.HORIZONTAL, ids);

        assertThat(elements()).isEqualTo(mirrorThenTurn);
    }

    private Set<Set<PinRef>> netPins() {
        Set<Set<PinRef>> nets = new HashSet<>();
        new NetlistCompiler(registry).compile(document).nets().forEach(net -> nets.add(Set.copyOf(net.pins())));
        return nets;
    }

    @Test
    void aGroupOfPartsAndWiresStaysConnected() {
        Component first = place(StandardComponentTypes.BUFFER, 0, 0, Orientation.UPRIGHT, Map.of());
        Component second = place(StandardComponentTypes.BUFFER, 10, 3, Orientation.UPRIGHT, Map.of());
        Wire across = new Wire(document.newWireId(), pin(first.id(), 1), new GridPoint(8, 2));
        Wire down = new Wire(document.newWireId(), new GridPoint(8, 2), new GridPoint(8, 5));
        Wire into = new Wire(document.newWireId(), new GridPoint(8, 5), pin(second.id(), 0));
        document.add(across);
        document.add(down);
        document.add(into);
        Set<Set<PinRef>> before = netPins();
        assertThat(before).isNotEmpty();
        List<ElementId> ids = List.of(first.id(), second.id(), across.id(), down.id(), into.id());
        for (Direction direction : Direction.values()) {
            mirror(direction, ids);
            assertThat(netPins()).isEqualTo(before);
            assertThat(document.wire(across.id()).orElseThrow()).matches(wire -> wire.start().equals(pin(first.id(), 1))
                    || wire.end().equals(pin(first.id(), 1)));
            assertThat(document.wire(into.id()).orElseThrow()).matches(wire -> wire.start().equals(pin(second.id(), 0))
                    || wire.end().equals(pin(second.id(), 0)));
        }
    }

    @Test
    void undoAndRedoRestoreExactly() {
        List<ElementId> ids = mixedGroup(3, 2);
        Set<DocumentElement> before = elements();
        MirrorElementsCommand command = new MirrorElementsCommand(ids, Direction.HORIZONTAL, registry);
        command.apply(document);
        Set<DocumentElement> after = elements();
        assertThat(after).isNotEqualTo(before);
        command.revert(document);
        assertThat(elements()).isEqualTo(before);
        command.apply(document);
        assertThat(elements()).isEqualTo(after);
        assertThat(command.description()).isEqualTo("command.mirror");
    }

    @Test
    void aLoneLabelOnTheAxisChangesNothing() {
        TextLabel label = new TextLabel(document.newLabelId(), new GridPoint(5, 5), "x");
        document.add(label);
        MirrorElementsCommand command = new MirrorElementsCommand(List.of(label.id()), Direction.HORIZONTAL, registry);
        assertThat(command.changes(document)).isFalse();
    }

    @Test
    void aMultiBitSwitchSwapsItsSideAndItsPinGoesToTheReflectedPoint() {
        Component wide = place(StandardComponentTypes.SWITCH, 10, 10, Orientation.UPRIGHT, Map.of("width", 8));
        Component other = place(StandardComponentTypes.BUFFER, 30, 10, Orientation.UPRIGHT, Map.of());
        assertThat(sideOf(wide.id())).isEqualTo("right");
        GridPoint pinBefore = pin(wide.id(), 0);
        Bounds union = registry.require(wide.typeId()).bounds(wide)
                .union(registry.require(other.typeId()).bounds(other));

        mirror(Direction.HORIZONTAL, List.of(wide.id(), other.id()));

        assertThat(sideOf(wide.id())).isEqualTo("left");
        assertThat(current(wide.id()).mirrored()).isFalse();
        assertThat(current(wide.id()).rotation()).isEqualTo(Rotation.R0);
        assertThat(pin(wide.id(), 0)).isEqualTo(reflected(pinBefore, union, Direction.HORIZONTAL));
    }

    @Test
    void aMultiBitLedMirroredTopToBottomSwapsTopAndBottomOnly() {
        Component wide = place(StandardComponentTypes.LED, 10, 10, Orientation.UPRIGHT, Map.of("width", 8));
        turn(true, List.of(wide.id()));
        assertThat(sideOf(wide.id())).isEqualTo("top");
        GridPoint pinBefore = pin(wide.id(), 0);

        mirror(Direction.VERTICAL, List.of(wide.id()));
        assertThat(sideOf(wide.id())).isEqualTo("bottom");
        assertThat(pin(wide.id(), 0).x()).isEqualTo(pinBefore.x());

        mirror(Direction.HORIZONTAL, List.of(wide.id()));
        assertThat(sideOf(wide.id())).isEqualTo("bottom");
    }

    @Test
    void aMirroredMultiBitSwitchFromAFileNormalizesToTheSideItsPinIsOn() {
        ComponentType type = registry.require(StandardComponentTypes.SWITCH);
        Component fromFile = type.newComponent(new ElementId("c1"), new GridPoint(10, 10),
                new Orientation(Rotation.R0, true), Map.of("width", 8), "");
        GridPoint pinOnFile = type.pinLocation(fromFile, 0);

        Component normal = MultiBitOrientation.normalized(fromFile, type);

        assertThat(normal.mirrored()).isFalse();
        assertThat(MultiBitLayout.sideOf(type, normal.parameters())).isEqualTo("left");
        assertThat(type.pinLocation(normal, 0)).isEqualTo(pinOnFile);
    }

    @Test
    void aOneBitSwitchMirroredTwiceComesBackAndOnceHasItsPinReflected() {
        Component narrow = place(StandardComponentTypes.SWITCH, 10, 10, Orientation.UPRIGHT, Map.of());
        GridPoint pinBefore = pin(narrow.id(), 0);
        Bounds box = registry.require(narrow.typeId()).bounds(narrow);

        mirror(Direction.HORIZONTAL, List.of(narrow.id()));
        assertThat(pin(narrow.id(), 0)).isEqualTo(reflected(pinBefore, box, Direction.HORIZONTAL));

        mirror(Direction.HORIZONTAL, List.of(narrow.id()));
        assertThat(current(narrow.id())).isEqualTo(narrow);
    }

    @Test
    void mirroringAMultiBitPartAlongItsPinSideTwiceIsTheIdentityAlone() {
        for (String typeId : List.of(StandardComponentTypes.LED, StandardComponentTypes.SWITCH)) {
            for (String side : List.of("left", "right", "top", "bottom")) {
                for (Direction direction : Direction.values()) {
                    document = new CircuitDocument();
                    Component part = place(typeId, 10, 10, Orientation.UPRIGHT, Map.of("width", 4, "side", side));
                    mirror(direction, List.of(part.id()));
                    mirror(direction, List.of(part.id()));
                    assertThat(current(part.id())).as(typeId + " " + side + " " + direction).isEqualTo(part);
                }
            }
        }
    }

    @Test
    void mirroringAGroupWithAMultiBitLedTwiceIsTheIdentity() {
        for (Direction direction : Direction.values()) {
            document = new CircuitDocument();
            Component and = place(StandardComponentTypes.AND, 3, 5, Orientation.UPRIGHT, Map.of());
            Component led = place(StandardComponentTypes.LED, 11, 4, Orientation.UPRIGHT, Map.of("width", 4));
            GridPoint pin = pin(led.id(), 0);
            Wire wire = new Wire(document.newWireId(), pin, pin.translate(-2, 0));
            document.add(wire);
            List<ElementId> ids = List.of(and.id(), led.id(), wire.id());
            mirror(direction, ids);
            mirror(direction, ids);
            assertThat(current(and.id())).as(direction.toString()).isEqualTo(and);
            assertThat(current(led.id())).as(direction.toString()).isEqualTo(led);
            assertThat(document.element(wire.id()).orElseThrow()).isEqualTo(wire);
        }
    }
}
