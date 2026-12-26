package cl.almejo.vsim.ui.riscv;

import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.app.OpenDocument;

/** Gives every editor view the «CPU RISC-V»'s state, control registers and legend in «Propiedades». */
public final class RiscvCoreExtension implements EditorExtension {

    @Override
    public Runnable install(EditorView view) {
        return view.labelFeatures().properties().addComponentRows(new RiscvCoreRows(view.openDocument(),
                () -> view.services().appearance().scheme(), OpenDocument::latestSnapshot));
    }
}
