package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

/** Gives every editor view the «Sistema Game Boy»'s face, registers and colour legend in «Propiedades». */
public final class GameBoySystemExtension implements EditorExtension {

    @Override
    public Runnable install(EditorView view) {
        return view.labelFeatures().properties().addComponentRows(new GameBoySystemRows(view.openDocument(),
                () -> view.services().appearance().scheme(), OpenDocument::latestSnapshot));
    }
}
