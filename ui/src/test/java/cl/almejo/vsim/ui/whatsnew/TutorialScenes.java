package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The circuit of «Primeros pasos», built in Java like the tips' circuits: two switches A and B, an AND and an LED Y.
 * The pictures show it at three moments (the parts placed, wired, simulated with A = B = 1), and two of them are the
 * files «Pruébalo con este circuito» opens ({@link #files()}). The files carry no name: the tutorial names the circuit
 * from the bundle when it opens one, in the user's language.
 */
final class TutorialScenes {

    /** The resource folder of the pictures and the scene files. */
    static final String FOLDER = "tutorial";
    /** The circuit of page 2: the parts placed, no wires yet. */
    static final String PARTS_FILE = "step-2.vsim";
    /** The circuit of pages 3 to 5: wired, both switches off. */
    static final String WIRED_FILE = "step-3.vsim";

    private static final Map<String, Object> ON = Map.of(StandardComponentTypes.VALUE, "1");
    private static final Map<String, Object> OFF = Map.of(StandardComponentTypes.VALUE, "0");
    private static final Map<String, Object> RED = Map.of("color", "red");
    private static final Map<String, Object> NO_PARAMETERS = Map.of();

    private TutorialScenes() {
    }

    /** The committed scene files by resource name, built unnamed. */
    static Map<String, Supplier<CircuitDocument>> files() {
        Map<String, Supplier<CircuitDocument>> files = new LinkedHashMap<>();
        files.put(PARTS_FILE, () -> parts(""));
        files.put(WIRED_FILE, () -> wired("", false));
        return files;
    }

    /** The four parts placed and unconnected, both switches off, named {@code name}. */
    static CircuitDocument parts(String name) {
        return placed(name, false);
    }

    /** The four parts wired (A and B to the AND, the AND to Y), both switches at {@code inputsOn}. */
    static CircuitDocument wired(String name, boolean inputsOn) {
        CircuitDocument document = placed(name, inputsOn);
        wire(document, 6, 4, 12, 4);
        wire(document, 6, 8, 12, 8);
        wire(document, 16, 6, 20, 6);
        return document;
    }

    /**
     * Switches at (2, 3) and (2, 7) with outputs at (6, 4) and (6, 8); AND inputs (12, 4), (12, 8), output (16, 6);
     * LED input (20, 6).
     */
    private static CircuitDocument placed(String name, boolean inputsOn) {
        CircuitDocument document = new CircuitDocument();
        document.setName(name);
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        place(document, registry, StandardComponentTypes.SWITCH, new GridPoint(2, 3), inputsOn ? ON : OFF, "A");
        place(document, registry, StandardComponentTypes.SWITCH, new GridPoint(2, 7), inputsOn ? ON : OFF, "B");
        place(document, registry, StandardComponentTypes.AND, new GridPoint(12, 4), NO_PARAMETERS, "");
        place(document, registry, StandardComponentTypes.LED, new GridPoint(19, 3), RED, "Y");
        return document;
    }

    private static void place(CircuitDocument document, ComponentTypeRegistry registry, String typeId,
                              GridPoint position, Map<String, Object> parameters, String label) {
        document.add(registry.require(typeId).newComponent(document.newComponentId(), position, Rotation.R0,
                parameters, label));
    }

    private static void wire(CircuitDocument document, int startX, int startY, int endX, int endY) {
        document.add(new Wire(document.newWireId(), new GridPoint(startX, startY), new GridPoint(endX, endY)));
    }
}
