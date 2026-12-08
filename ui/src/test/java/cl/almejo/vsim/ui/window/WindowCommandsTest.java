package cl.almejo.vsim.ui.window;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.app.OpenDocument;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What the commands of a window do outside a real window: nothing, and they say so. */
class WindowCommandsTest {

    private final WindowCommands nowhere = new WindowCommands() {
        @Override public void newDocument() { }
        @Override public void open() { }
        @Override public void save() { }
        @Override public void saveAs() { }
        @Override public void closeWindow() { }
        @Override public void exit() { }
    };

    @Test
    void closingAGroupOutsideARealWindowClosesNothingAndSaysSo() {
        OpenDocument document = OpenDocument.createEmpty(StandardComponentTypes.registry());
        try {
            assertThat(nowhere.closeGroup(document)).isFalse();
        } finally {
            document.close();
        }
    }
}
