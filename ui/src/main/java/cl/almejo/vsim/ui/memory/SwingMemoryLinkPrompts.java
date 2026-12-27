package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.ui.i18n.Messages;

import javax.swing.JOptionPane;
import java.nio.file.Path;
import java.util.Optional;

/** {@link MemoryLinkPrompts} with real file choosers and dialogs. */
final class SwingMemoryLinkPrompts implements MemoryLinkPrompts {

    @Override
    public Optional<Path> chooseLinkFile(java.awt.Component parent, Path folder) {
        return chooseLink(parent, folder).map(ChosenFile::file);
    }

    @Override
    public Optional<Path> chooseMemoryFile(java.awt.Component parent, Path folder) {
        return chooseMemory(parent, folder).map(ChosenFile::file);
    }

    @Override
    public Optional<ChosenFile> chooseLink(java.awt.Component parent, Path folder) {
        return MemoryOpenChooser.choose(parent, folder, "memory.link.title");
    }

    @Override
    public Optional<ChosenFile> chooseMemory(java.awt.Component parent, Path folder) {
        return MemoryOpenChooser.choose(parent, folder, "memory.importComponent.title");
    }

    @Override
    public Optional<MemoryFileImport.Proposal> chooseKind(java.awt.Component parent, String fileName,
                                                          MemoryFileImport.Proposal proposal) {
        return MemoryKindDialog.ask(parent, fileName, proposal);
    }

    @Override
    public void inform(java.awt.Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, Messages.text("memory.editor.confirmTitle"),
                JOptionPane.INFORMATION_MESSAGE);
    }
}
