package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

/** Gives every editor view the «DMG-CPU»'s «BIOS» and the four tabs of its blocks in «Propiedades». */
public final class DmgCpuExtension implements EditorExtension {

    @Override
    public Runnable install(EditorView view) {
        DmgCpuRows rows = new DmgCpuRows(view.openDocument(), () -> view.services().appearance().scheme(),
                OpenDocument::latestSnapshot);
        Runnable removeRows = view.labelFeatures().properties().addComponentRows(rows);
        // a click on a summary of «Compacta»
        Runnable removeOpener = view.setPropertiesSectionOpener((chip, block) -> rows.open(chip.id(), block));
        return () -> {
            removeOpener.run();
            removeRows.run();
        };
    }
}
