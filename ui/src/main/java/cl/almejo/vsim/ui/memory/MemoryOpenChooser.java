package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.core.memory.MemoryFileEncoding;
import cl.almejo.vsim.ui.i18n.Messages;

import javax.swing.JFileChooser;
import javax.swing.filechooser.FileFilter;
import java.awt.Component;
import java.io.File;
import java.nio.file.Path;
import java.util.Optional;

/**
 * The window that opens a memory file to load, link or import: every file by default (VSim finds out its format), and
 * two choices, «Texto» and «Binario», for when the detection is wrong.
 */
final class MemoryOpenChooser {

    private MemoryOpenChooser() {
    }

    /** The file chosen and the format group the user picked, empty when cancelled. */
    static Optional<ChosenFile> choose(Component parent, Path folder, String titleKey) {
        JFileChooser chooser = new JFileChooser(folder.toFile());
        chooser.setDialogTitle(Messages.text(titleKey));
        FileFilter automatic = chooser.getAcceptAllFileFilter();
        FileFilter text = groupFilter("memory.format.group.text");
        FileFilter binary = groupFilter("memory.format.group.binary");
        chooser.addChoosableFileFilter(text);
        chooser.addChoosableFileFilter(binary);
        chooser.setFileFilter(automatic);
        if (chooser.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return Optional.empty();
        }
        FileFilter picked = chooser.getFileFilter();
        MemoryFileEncoding encoding = picked == text ? MemoryFileEncoding.TEXT
                : picked == binary ? MemoryFileEncoding.BINARY : MemoryFileEncoding.AUTO;
        return Optional.of(new ChosenFile(chooser.getSelectedFile().toPath(), encoding));
    }

    private static FileFilter groupFilter(String descriptionKey) {
        String description = Messages.text(descriptionKey);
        return new FileFilter() {
            @Override
            public boolean accept(File file) {
                return true;
            }

            @Override
            public String getDescription() {
                return description;
            }
        };
    }
}
