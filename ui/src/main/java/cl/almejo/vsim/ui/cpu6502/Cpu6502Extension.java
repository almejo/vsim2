package cl.almejo.vsim.ui.cpu6502;

import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

/** Gives every editor view the «CPU 6502 (W65C02S)»'s face and colour legend in «Propiedades». */
public final class Cpu6502Extension implements EditorExtension {

    @Override
    public Runnable install(EditorView view) {
        return view.labelFeatures().properties().addComponentRows(new Cpu6502Rows(view.openDocument(),
                () -> view.services().appearance().scheme(), OpenDocument::latestSnapshot));
    }
}
