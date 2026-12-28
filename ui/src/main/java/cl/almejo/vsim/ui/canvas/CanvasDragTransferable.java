package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.ui.clipboard.TaggedFragmentTransferable;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.util.Optional;

/**
 * What a drag out of a canvas carries: the fragment plus its {@link DragOrigin} under a JVM-local flavor that only
 * windows of this application can read.
 */
final class CanvasDragTransferable extends TaggedFragmentTransferable<DragOrigin> {

    static final DataFlavor ORIGIN_FLAVOR = originFlavor();

    CanvasDragTransferable(String fragmentJson, DragOrigin origin) {
        super(fragmentJson, ORIGIN_FLAVOR, origin);
    }

    /** The origin carried by {@code transferable}; empty when it has none or it cannot be read yet. */
    static Optional<DragOrigin> originOf(Transferable transferable) {
        return tagOf(transferable, ORIGIN_FLAVOR, DragOrigin.class);
    }

    private static DataFlavor originFlavor() {
        try {
            return new DataFlavor(DataFlavor.javaJVMLocalObjectMimeType + ";class=" + DragOrigin.class.getName(),
                    "VSim drag origin", DragOrigin.class.getClassLoader());
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException("DragOrigin must be loadable", exception);
        }
    }
}
