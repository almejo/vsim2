package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

/** Gives every editor view the «Núcleo Game Boy (SM83)»'s face and colour legend in «Propiedades». */
public final class GameBoyCoreExtension implements EditorExtension {

    @Override
    public Runnable install(EditorView view) {
        return view.labelFeatures().properties().addComponentRows(new GameBoyCoreRows(view.openDocument(),
                () -> view.services().appearance().scheme(), OpenDocument::latestSnapshot));
    }
}
