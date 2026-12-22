package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

/** Gives every editor view the «Video Game Boy»'s face, colour legend and registers in «Propiedades». */
public final class GameBoyVideoExtension implements EditorExtension {

    @Override
    public Runnable install(EditorView view) {
        return view.labelFeatures().properties().addComponentRows(new GameBoyVideoRows(view.openDocument(),
                () -> view.services().appearance().scheme(), OpenDocument::latestSnapshot));
    }
}
