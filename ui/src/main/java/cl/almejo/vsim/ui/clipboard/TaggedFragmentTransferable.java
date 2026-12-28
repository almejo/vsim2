package cl.almejo.vsim.ui.clipboard;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;
import java.util.Optional;

/**
 * A fragment (VSim flavor and plain text, like {@link FragmentTransferable}) plus one tag under a flavor of its own:
 * what tells a drag of this application apart from a paste. Extended by each kind of drag with its flavor and type.
 *
 * @param <T> what the tag says, such as where a canvas drag started
 */
public class TaggedFragmentTransferable<T> implements Transferable {

    private final FragmentTransferable fragment;
    private final DataFlavor tagFlavor;
    private final T tag;

    public TaggedFragmentTransferable(String fragmentJson, DataFlavor tagFlavor, T tag) {
        this.fragment = new FragmentTransferable(fragmentJson);
        this.tagFlavor = tagFlavor;
        this.tag = tag;
    }

    /**
     * The tag {@code transferable} carries under {@code tagFlavor}; empty when it has none, when it is not a
     * {@code type} or when it cannot be read yet.
     */
    public static <T> Optional<T> tagOf(Transferable transferable, DataFlavor tagFlavor, Class<T> type) {
        if (transferable == null || !transferable.isDataFlavorSupported(tagFlavor)) {
            return Optional.empty();
        }
        try {
            Object found = transferable.getTransferData(tagFlavor);
            return type.isInstance(found) ? Optional.of(type.cast(found)) : Optional.empty();
        } catch (UnsupportedFlavorException | IOException | RuntimeException exception) {
            // Some platforms refuse to hand out data before the drop; the drop itself reads it again.
            return Optional.empty();
        }
    }

    @Override
    public DataFlavor[] getTransferDataFlavors() {
        return new DataFlavor[]{tagFlavor, FragmentTransferable.FRAGMENT_FLAVOR, DataFlavor.stringFlavor};
    }

    @Override
    public boolean isDataFlavorSupported(DataFlavor flavor) {
        return tagFlavor.equals(flavor) || fragment.isDataFlavorSupported(flavor);
    }

    @Override
    public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
        if (tagFlavor.equals(flavor)) {
            return tag;
        }
        return fragment.getTransferData(flavor);
    }
}
