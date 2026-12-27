package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.core.memory.MemoryFileEncoding;

import java.nio.file.Path;
import java.util.Optional;

/**
 * What linking a memory and importing a file as a memory ask the user through a window, so tests answer without one
 * ({@link SwingMemoryLinkPrompts} is the real one).
 */
public interface MemoryLinkPrompts {

    /** «Enlazar…»: the file to link the memory to; the chooser starts in {@code folder}. */
    Optional<Path> chooseLinkFile(java.awt.Component parent, Path folder);

    /** Archivo ▸ Importar ▸ «Memoria desde archivo…»: the file to make a new memory of, starting in {@code folder}. */
    Optional<Path> chooseMemoryFile(java.awt.Component parent, Path folder);

    /** {@link #chooseLinkFile} with the format the user picked; the file is detected unless this is overridden. */
    default Optional<ChosenFile> chooseLink(java.awt.Component parent, Path folder) {
        return chooseLinkFile(parent, folder).map(file -> new ChosenFile(file, MemoryFileEncoding.AUTO));
    }

    /** {@link #chooseMemoryFile} with the format the user picked. */
    default Optional<ChosenFile> chooseMemory(java.awt.Component parent, Path folder) {
        return chooseMemoryFile(parent, folder).map(file -> new ChosenFile(file, MemoryFileEncoding.AUTO));
    }

    /**
     * A file without a header: RAM or ROM, words, width and name, starting from what the file suggests
     * ({@code proposal}); empty when the user cancels.
     */
    Optional<MemoryFileImport.Proposal> chooseKind(java.awt.Component parent, String fileName,
                                                   MemoryFileImport.Proposal proposal);

    void inform(java.awt.Component parent, String message);
}
