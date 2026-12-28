package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.ui.clipboard.TaggedFragmentTransferable;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.util.Optional;

/**
 * What a drag of a user component out of the palette carries: the fragment plus the id of the type it was dragged
 * from, under a JVM-local flavor. The canvas that takes the drop reads the id to count the component as used
 * («Recientes»); a paste or a duplicate never carries it.
 */
public final class PaletteDragTransferable extends TaggedFragmentTransferable<String> {

    /** JVM-local flavor whose data is the type id (a {@link String}); only this application's windows read it. */
    public static final DataFlavor TYPE_FLAVOR = typeFlavor();

    public PaletteDragTransferable(String fragmentJson, String typeId) {
        super(fragmentJson, TYPE_FLAVOR, typeId);
    }

    /** The id of the palette type {@code transferable} was dragged from; empty when it did not come from there. */
    public static Optional<String> typeIdOf(Transferable transferable) {
        return tagOf(transferable, TYPE_FLAVOR, String.class);
    }

    private static DataFlavor typeFlavor() {
        return new DataFlavor(DataFlavor.javaJVMLocalObjectMimeType + ";class=java.lang.String",
                "VSim palette type");
    }
}
