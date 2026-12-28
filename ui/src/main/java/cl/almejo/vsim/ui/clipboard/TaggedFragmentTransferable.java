package cl.almejo.vsim.ui.clipboard;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * A fragment (VSim flavor and plain text, like {@link FragmentTransferable}) plus one tag under a flavor of its own:
 * what tells a drag of this application apart from a paste. Extended by each kind of drag with its flavor and type.
 *
 * @param <T> what the tag says, such as where a canvas drag started
 */
public abstract class TaggedFragmentTransferable<T> implements Transferable {

    private final FragmentTransferable fragment;
    private final DataFlavor tagFlavor;
    private final T tag;

    protected TaggedFragmentTransferable(String fragmentJson, DataFlavor tagFlavor, T tag) {
        this.fragment = new FragmentTransferable(fragmentJson);
        this.tagFlavor = Objects.requireNonNull(tagFlavor, "tagFlavor");
        this.tag = Objects.requireNonNull(tag, "tag");
    }

    /**
     * A flavor called {@code name} whose data is an object of {@code type}, handed over inside this Java machine only:
     * only windows of this application can read it.
     */
    protected static DataFlavor localFlavor(Class<?> type, String name) {
        try {
            return new DataFlavor(DataFlavor.javaJVMLocalObjectMimeType + ";class=" + type.getName(), name,
                    type.getClassLoader());
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(type.getName() + " must be loadable", exception);
        }
    }

    /**
     * The tag {@code transferable} carries under {@code tagFlavor}; empty when it has none, when it is not a
     * {@code type} or when it cannot be read yet.
     */
    protected static <T> Optional<T> tagOf(Transferable transferable, DataFlavor tagFlavor, Class<T> type) {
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
        return Stream.concat(Stream.of(tagFlavor), Stream.of(fragment.getTransferDataFlavors()))
                .toArray(DataFlavor[]::new);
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
