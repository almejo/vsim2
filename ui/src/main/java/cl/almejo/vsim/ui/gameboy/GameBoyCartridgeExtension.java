package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.memory.MemoryLinks;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

/**
 * Gives every editor view the «Cartucho Game Boy»'s face, file, header and registers in «Propiedades». The file is
 * linked, unlinked and opened with the memories' own machinery ({@link MemoryLinks}); its watcher is the memories'
 * (this extension's rows only read its problems).
 */
public final class GameBoyCartridgeExtension implements EditorExtension {

    private final MemoryLinks links;

    public GameBoyCartridgeExtension(MemoryLinks links) {
        this.links = links;
    }

    @Override
    public Runnable install(EditorView view) {
        return view.labelFeatures().properties().addComponentRows(new GameBoyCartridgeRows(view,
                view.openDocument(), () -> view.services().appearance().scheme(), OpenDocument::latestSnapshot, links,
                links.watcherOf(view.openDocument())));
    }
}
