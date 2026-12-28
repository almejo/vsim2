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

    static final DataFlavor ORIGIN_FLAVOR = localFlavor(DragOrigin.class, "VSim drag origin");

    CanvasDragTransferable(String fragmentJson, DragOrigin origin) {
        super(fragmentJson, ORIGIN_FLAVOR, origin);
    }

    /** The origin carried by {@code transferable}; empty when it has none or it cannot be read yet. */
    static Optional<DragOrigin> originOf(Transferable transferable) {
        return tagOf(transferable, ORIGIN_FLAVOR, DragOrigin.class);
    }
}
