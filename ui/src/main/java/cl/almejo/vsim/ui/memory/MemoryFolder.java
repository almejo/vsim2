package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.ui.app.FileKind;
import cl.almejo.vsim.ui.app.LastFolder;
import cl.almejo.vsim.ui.app.UserFolders;
import cl.almejo.vsim.ui.window.EditorView;

import java.nio.file.Path;

/**
 * The folder every chooser of memory files starts in (importing, linking, exporting, dumping): the last one used for a
 * memory file, else the circuit's. The programs usually live together, in a folder that is not the circuit's. A null
 * view (the content editor without a window, in tests) starts in Documents and remembers nothing.
 */
final class MemoryFolder {

    private MemoryFolder() {
    }

    static Path startOf(EditorView view) {
        return view == null ? UserFolders.documents()
                : lastFolder(view).rememberedFirst(view.openDocument().path());
    }

    static void remember(EditorView view, Path file) {
        if (view != null) {
            lastFolder(view).remember(file);
        }
    }

    private static LastFolder lastFolder(EditorView view) {
        return new LastFolder(view.services().preferences(), FileKind.MEMORIES);
    }
}
