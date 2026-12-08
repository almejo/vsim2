package cl.almejo.vsim.ui.problems;

import cl.almejo.vsim.core.command.AddWireCommand;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.MachineFinding;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.simulation.ConnectivityProblem;
import cl.almejo.vsim.core.simulation.DisplayBusOverride;
import cl.almejo.vsim.core.simulation.DriverRef;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.simulation.LinkedFileProblem;
import cl.almejo.vsim.core.simulation.MachineProblem;
import cl.almejo.vsim.core.simulation.ShortCircuit;
import cl.almejo.vsim.core.simulation.TunnelProblem;
import cl.almejo.vsim.core.simulation.WidthMismatch;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.app.OpenDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

class ProblemLocatorTest {

    private final OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());

    @AfterEach
    void close() {
        openDocument.close();
    }

    private Bounds boundsOfPiece(Component component) {
        return openDocument.registry().typeOf(component).bounds(component);
    }

    private Net shortedNet() {
        place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of("value", "1"));
        place(openDocument, StandardComponentTypes.SWITCH, 0, 6, Map.of("value", "0"));
        Wire wire = new Wire(openDocument.document().newWireId(), new GridPoint(4, 1), new GridPoint(4, 7));
        openDocument.execute(new AddWireCommand(wire));
        return openDocument.netlist().netForWire(wire.id()).orElseThrow();
    }

    private Component inverterInstance(int x) {
        openDocument.execute(new PutDefinitionsCommand(List.of(ExampleDefinitions.inverter())));
        return place(openDocument, SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), x, 20, Map.of());
    }

    @Test
    void aShortCircuitIsTheBoundsOfItsNetPoints() {
        Net net = shortedNet();

        Optional<Bounds> bounds = ProblemLocator.boundsOf(new ShortCircuit(net.id().value(), List.of(), 1),
                openDocument);

        assertThat(bounds).isEqualTo(ProblemLocator.boundsOf(net));
        assertThat(bounds.orElseThrow().contains(new GridPoint(4, 1))).isTrue();
        assertThat(bounds.orElseThrow().contains(new GridPoint(4, 7))).isTrue();
    }

    @Test
    void aWidthMismatchIsTheBoundsOfItsNet() {
        Net net = shortedNet();

        assertThat(ProblemLocator.boundsOf(new WidthMismatch(net.id().value(), List.of()), openDocument))
                .isEqualTo(ProblemLocator.boundsOf(net));
    }

    @Test
    void aDisplayBusOverrideIsTheBoundsOfItsNet() {
        Net net = shortedNet();

        assertThat(ProblemLocator.boundsOf(new DisplayBusOverride(net.id().value(), "c1"), openDocument))
                .isEqualTo(ProblemLocator.boundsOf(net));
    }

    @Test
    void aProblemOnAMissingNetHasNoPlace() {
        assertThat(ProblemLocator.boundsOf(new ShortCircuit("n:gone", List.of(), 1), openDocument)).isEmpty();
    }

    @Test
    void aTunnelProblemIsTheUnionOfItsTunnels() {
        Component first = place(openDocument, StandardComponentTypes.TUNNEL_ENTRANCE, 80, 20, Map.of("name", "CLK"));
        Component second = place(openDocument, StandardComponentTypes.TUNNEL_ENTRANCE, 80, 30, Map.of("name", "CLK"));

        assertThat(ProblemLocator.boundsOf(new TunnelProblem("n:none", TunnelProblem.Kind.DUPLICATE_ENTRANCE, "CLK",
                List.of(first.id().value(), second.id().value())), openDocument))
                .contains(boundsOfPiece(first).union(boundsOfPiece(second)));
    }

    @Test
    void aConnectivityProblemOnAPieceIsThePieceBounds() {
        Component piece = place(openDocument, StandardComponentTypes.SWITCH, 10, 10, Map.of());

        assertThat(ProblemLocator.boundsOf(new ConnectivityProblem("n:x", piece.id().value(), 0, GridPoint.ORIGIN,
                ConnectivityProblem.Cause.UNSUPPORTED_DRAWING), openDocument)).contains(boundsOfPiece(piece));
    }

    @Test
    void aConnectivityProblemOnAWireIsItsPosition() {
        Net net = shortedNet();
        GridPoint position = new GridPoint(4, 3);

        assertThat(ProblemLocator.boundsOf(new ConnectivityProblem("n:x", net.wires().iterator().next().value(), 0, position,
                ConnectivityProblem.Cause.UNSUPPORTED_DRAWING), openDocument))
                .contains(Bounds.of(position, position));
    }

    @Test
    void aConnectivityProblemOfTheWholeDocumentHasNoPlace() {
        assertThat(ProblemLocator.boundsOf(new ConnectivityProblem("drawing:d", ConnectivityProblem.NO_ELEMENT, -1,
                GridPoint.ORIGIN, ConnectivityProblem.Cause.UNSUPPORTED_DRAWING), openDocument)).isEmpty();
    }

    @Test
    void aLinkedFileProblemIsTheMemoryBounds() {
        Component memory = place(openDocument, StandardComponentTypes.RAM, 30, 30, Map.of());

        assertThat(ProblemLocator.boundsOf(new LinkedFileProblem(memory.id().value(), "x.hex",
                LinkedFileProblem.Kind.MISSING, ""), openDocument)).contains(boundsOfPiece(memory));
    }

    @Test
    void aMachineProblemIsTheBoundsOfThePieceHoldingItsCopy() {
        Component piece = place(openDocument, StandardComponentTypes.SWITCH, 50, 10, Map.of());
        MachineFinding finding = new MachineFinding(MachineFinding.Kind.NO_STATES, List.of(), List.of(), List.of(),
                Map.of(), MachineFinding.NO_COLUMN);

        assertThat(ProblemLocator.boundsOf(
                MachineProblem.of("m1", Optional.of(piece.id().value() + "/c2"), finding), openDocument))
                .contains(boundsOfPiece(piece));
    }

    @Test
    void aShortInsideAnInstanceIsTheInstanceBoundsInThisDocument() {
        Component instance = inverterInstance(60);

        assertThat(ProblemLocator.boundsOf(new ShortCircuit(instance.id().value() + "/n:inside",
                List.of(new DriverRef(instance.id().value() + "/c2", 1, Value.ONE)), 1), openDocument))
                .contains(boundsOfPiece(instance));
    }

    @Test
    void aWidthMismatchInsideTwoInstancesIsTheirUnion() {
        Component first = inverterInstance(60);
        Component second = place(openDocument, SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), 70, 20,
                Map.of());

        assertThat(ProblemLocator.boundsOf(new WidthMismatch(first.id().value() + "/n:inside", List.of(
                new FlatPinRef(first.id().value() + "/c2", 0), new FlatPinRef(second.id().value() + "/c2", 0))),
                openDocument)).contains(boundsOfPiece(first).union(boundsOfPiece(second)));
    }

    @Test
    void aConnectivityProblemInsideAnInstanceIsTheInstanceBounds() {
        Component instance = inverterInstance(60);

        assertThat(ProblemLocator.boundsOf(new ConnectivityProblem(instance.id().value() + "/n:inside",
                instance.id().value() + "/c2", 0, GridPoint.ORIGIN, ConnectivityProblem.Cause.UNSUPPORTED_DRAWING),
                openDocument)).contains(boundsOfPiece(instance));
    }

    @Test
    void aComponentIsItsBoundsAndAMissingOneHasNone() {
        Component piece = place(openDocument, StandardComponentTypes.SWITCH, 10, 10, Map.of());

        assertThat(ProblemLocator.componentPlace(piece.id(), openDocument).map(ProblemLocator.Place::bounds))
                .contains(boundsOfPiece(piece));
        assertThat(ProblemLocator.componentPlace(new ElementId("c999"), openDocument)).isEmpty();
    }

    @Test
    void aProblemOnALiveNetIsLocatedAsThatNet() {
        Net net = shortedNet();

        Optional<ProblemLocator.Location> location = ProblemLocator.locate(
                new ShortCircuit(net.id().value(), List.of(), 1), openDocument);

        assertThat(location).contains(new ProblemLocator.NetPlace(net));
    }

    @Test
    void aProblemOnAPieceIsLocatedAsAPlaceWithThePieceToSelect() {
        Component piece = place(openDocument, StandardComponentTypes.SWITCH, 10, 10, Map.of());

        Optional<ProblemLocator.Location> location = ProblemLocator.locate(
                new ConnectivityProblem("n:x", piece.id().value(), 0, GridPoint.ORIGIN,
                        ConnectivityProblem.Cause.UNSUPPORTED_DRAWING), openDocument);

        assertThat(location).contains(new ProblemLocator.Place(boundsOfPiece(piece), List.of(piece.id())));
    }

    @Test
    void aProblemWithNoPlaceHereIsNotLocated() {
        assertThat(ProblemLocator.locate(new ShortCircuit("n:gone", List.of(), 1), openDocument)).isEmpty();
    }

    @Test
    void aPlaceKeepsItsOwnCopyOfItsParts() {
        List<ElementId> parts = new ArrayList<>(List.of(new ElementId("c1")));
        ProblemLocator.Place place = new ProblemLocator.Place(new Bounds(0, 0, 1, 1), parts);

        parts.add(new ElementId("c2"));

        assertThat(place.parts()).containsExactly(new ElementId("c1"));
    }
}
