package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.MultiBitLayout;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.simulation.CircuitFlattener;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.app.OpenDocument;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A circuit simulated by hand on the test's thread, one event after another with its inputs moved at random (the same
 * ones each time: a fixed seed), so a test sees every snapshot of it in order.
 */
final class SteppedCircuit implements AutoCloseable {

    private static final Path EXAMPLES = Path.of("../core/src/main/resources/cl/almejo/vsim/core/bundled/examples");
    private static final long SEED = 20261217;
    private static final GridPoint FIRST = new GridPoint(14, 10);
    private static final int STEP_ACROSS = 34;
    private static final int STEP_DOWN = 30;
    private static final int COLUMNS = 2;
    private static final int EVENTS_TO_SETTLE = 4;
    private static final int GAME_PAD_BUTTONS = 8;

    private final OpenDocument openDocument;
    private final SimulationEngine engine = new SimulationEngine();
    private final Random random = new Random(SEED);
    private final List<Component> inputs;

    private SteppedCircuit(OpenDocument openDocument) {
        this.openDocument = openDocument;
        openDocument.pause();
        engine.update(new CircuitFlattener(openDocument.registry()).flatten(openDocument.document(),
                openDocument.netlist()));
        inputs = openDocument.document().components().stream().filter(SteppedCircuit::isInput).toList();
    }

    private static boolean isInput(Component component) {
        return List.of(StandardComponentTypes.SWITCH, StandardComponentTypes.PUSH_BUTTON,
                StandardComponentTypes.INPUT_PIN, StandardComponentTypes.GAME_PAD).contains(component.typeId());
    }

    /** The bundled example {@code id}. */
    static SteppedCircuit example(String id) throws Exception {
        return new SteppedCircuit(OpenDocument.open(EXAMPLES.resolve(id + ".vsim"),
                StandardComponentTypes.registry()));
    }

    /** What {@code elements} make. */
    static SteppedCircuit of(List<? extends DocumentElement> elements) {
        return of(List.of(), elements);
    }

    /** What {@code elements} make, some of them pieces of {@code definitions}. */
    static SteppedCircuit of(List<ComponentDefinition> definitions, List<? extends DocumentElement> elements) {
        OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        openDocument.execute(new PutDefinitionsCommand(definitions));
        openDocument.execute(new AddElementsCommand(List.copyOf(elements)));
        return new SteppedCircuit(openDocument);
    }

    /**
     * Parts of {@code typeId} in each of {@code orientations}, a switch of its width on each pin that reads and a wire
     * out of each pin that drives.
     */
    static SteppedCircuit partsOf(String typeId, Map<String, Object> parameters, List<Orientation> orientations) {
        ComponentType type = StandardComponentTypes.registry().require(typeId);
        ElementList elements = new ElementList();
        for (int index = 0; index < orientations.size(); index++) {
            GridPoint position = new GridPoint(FIRST.x() + index % COLUMNS * STEP_ACROSS,
                    FIRST.y() + index / COLUMNS * STEP_DOWN);
            elements.addFed(type, type.newComponent(elements.nextId("c"), position, orientations.get(index),
                    parameters, ""));
        }
        return of(elements.elements);
    }

    /** The elements of a circuit being made, with their ids. */
    private static final class ElementList {

        private final List<DocumentElement> elements = new ArrayList<>();
        private int last;

        ElementId nextId(String prefix) {
            last++;
            return new ElementId(prefix + last);
        }

        void addFed(ComponentType type, Component part) {
            ComponentType shaped = type.forComponent(part);
            elements.add(part);
            for (int pinIndex = 0; pinIndex < shaped.pinCount(); pinIndex++) {
                PinSpec pin = shaped.pin(pinIndex);
                GridPoint point = shaped.pinLocation(part, pinIndex);
                if (pin.isDriver()) {
                    elements.add(new Wire(nextId("w"), point, new GridPoint(point.x(), point.y() + 3)));
                } else if (!pin.isAdaptiveWidth() && pin.width() <= MultiBitLayout.MAXIMUM_WIDTH) {
                    elements.add(StandardComponentTypes.registry().require(StandardComponentTypes.SWITCH)
                            .newComponentWithPinOn(nextId("c"), point, Orientation.UPRIGHT,
                                    Map.of(StandardComponentTypes.WIDTH, pin.width()), ""));
                }
            }
        }
    }

    OpenDocument openDocument() {
        return openDocument;
    }

    /** The circuit as it is now, as the document publishes it. */
    SimulationSnapshot now() {
        SimulationSnapshot snapshot = engine.snapshot();
        return new SimulationSnapshot(snapshot.revision(), openDocument.netlistToken(), snapshot.time(), true,
                snapshot.netValues(), snapshot.componentStates(), snapshot.problems(), snapshot.failure());
    }

    private int widthOf(Component input) {
        return StandardComponentTypes.GAME_PAD.equals(input.typeId()) ? GAME_PAD_BUTTONS
                : openDocument.registry().typeOf(input).pin(0).width();
    }

    /** With each of these switches on or off. */
    SimulationSnapshot with(Map<String, Boolean> switches) {
        switches.forEach((id, on) -> {
            int width = widthOf(openDocument.document().component(new ElementId(id)).orElseThrow());
            engine.setInput(id, Value.of(width, on ? -1 : 0));
        });
        return now();
    }

    /** After what changed reached the parts it feeds. */
    SimulationSnapshot settled() {
        for (int event = 0; event < EVENTS_TO_SETTLE; event++) {
            engine.advanceToNextEvent();
        }
        return now();
    }

    /** After a few of its inputs changed and the next event happened. */
    SimulationSnapshot next() {
        for (Component input : inputs) {
            if (random.nextInt(3) == 0) {
                int width = widthOf(input);
                engine.setInput(input.id().value(), Value.of(width, random.nextLong()));
            }
        }
        engine.advanceToNextEvent();
        return now();
    }

    @Override
    public void close() {
        openDocument.close();
    }
}
