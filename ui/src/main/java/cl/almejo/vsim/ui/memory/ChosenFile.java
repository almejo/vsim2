package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.core.memory.MemoryFileEncoding;

import java.nio.file.Path;

/** A file the user chose and how to read it: detected, or forced to «Texto» or «Binario» in the chooser. */
public record ChosenFile(Path file, MemoryFileEncoding encoding) {
}
