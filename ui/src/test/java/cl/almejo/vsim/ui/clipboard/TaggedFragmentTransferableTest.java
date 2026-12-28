package cl.almejo.vsim.ui.clipboard;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;

class TaggedFragmentTransferableTest {

    private static final DataFlavor TAG_FLAVOR = new DataFlavor(
            DataFlavor.javaJVMLocalObjectMimeType + ";class=java.lang.String", "test tag");

    @Test
    void offersItsTagBeforeTheFragmentAndItsText() throws UnsupportedFlavorException, IOException {
        Transferable transferable = new TaggedFragmentTransferable<>("{}", TAG_FLAVOR, "tag") {
        };

        assertThat(transferable.getTransferDataFlavors()).containsExactly(TAG_FLAVOR,
                FragmentTransferable.FRAGMENT_FLAVOR, DataFlavor.stringFlavor);
        assertThat(transferable.isDataFlavorSupported(TAG_FLAVOR)).isTrue();
        assertThat(transferable.getTransferData(DataFlavor.stringFlavor)).isEqualTo("{}");
        assertThat(TaggedFragmentTransferable.tagOf(transferable, TAG_FLAVOR, String.class)).contains("tag");
    }

    @Test
    void aTransferWithoutTheTagHasNone() {
        assertThat(TaggedFragmentTransferable.tagOf(new StringSelection("hello"), TAG_FLAVOR, String.class)).isEmpty();
        assertThat(TaggedFragmentTransferable.tagOf(null, TAG_FLAVOR, String.class)).isEmpty();
    }

    @Test
    void aPlatformThatRefusesDataBeforeTheDropGivesEmpty() {
        Transferable refusing = new TaggedFragmentTransferable<>("{}", TAG_FLAVOR, "tag") {
            @Override
            public Object getTransferData(DataFlavor flavor) {
                throw new IllegalStateException("No data before the drop");
            }
        };

        assertThat(TaggedFragmentTransferable.tagOf(refusing, TAG_FLAVOR, String.class)).isEmpty();
    }
}
