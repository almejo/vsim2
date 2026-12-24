package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.ui.app.UserFolders;
import cl.almejo.vsim.ui.i18n.Messages;

import javax.swing.JOptionPane;
import java.nio.file.Path;
import java.util.Optional;

/** {@link MemoryLinkPrompts} with real file choosers and dialogs; the folder last chosen is offered next time. */
final class SwingMemoryLinkPrompts implements MemoryLinkPrompts {

    private Path lastFolder = UserFolders.documents();

    @Override
    public Optional<Path> chooseLinkFile(java.awt.Component parent) {
        return chooseLink(parent).map(ChosenFile::file);
    }

    @Override
    public Optional<Path> chooseMemoryFile(java.awt.Component parent) {
        return chooseMemory(parent).map(ChosenFile::file);
    }

    @Override
    public Optional<ChosenFile> chooseLink(java.awt.Component parent) {
        return choose(parent, "memory.link.title");
    }

    @Override
    public Optional<ChosenFile> chooseMemory(java.awt.Component parent) {
        return choose(parent, "memory.importComponent.title");
    }

    private Optional<ChosenFile> choose(java.awt.Component parent, String titleKey) {
        Optional<ChosenFile> chosen = MemoryOpenChooser.choose(parent, lastFolder, titleKey);
        chosen.map(file -> file.file().toAbsolutePath().getParent()).ifPresent(folder -> lastFolder = folder);
        return chosen;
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
