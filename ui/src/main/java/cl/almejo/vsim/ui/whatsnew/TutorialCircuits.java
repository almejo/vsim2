package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.CircuitFormatException;

/** The circuits «Pruébalo con este circuito» opens: the scenes of the pictures, resources under {@code /tutorial/}. */
final class TutorialCircuits {

    /** Reads the scene {@code name} (a resource of {@code /tutorial/}); replaceable in tests. */
    @FunctionalInterface
    interface Reader {
        CircuitDocument read(String name) throws CircuitFormatException;
    }

    private static final String FOLDER = "/tutorial/";

    private TutorialCircuits() {
    }

    /** A fresh document of the scene {@code name}, never shared; a missing resource is a read error. */
    static CircuitDocument read(String name) throws CircuitFormatException {
        return TipCircuit.readResource(FOLDER + name);
    }
}
