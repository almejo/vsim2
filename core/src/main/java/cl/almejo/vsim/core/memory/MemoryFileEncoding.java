package cl.almejo.vsim.core.memory;

/** How the user wants a memory file read: let VSim decide, or force the «Texto» or «Binario» group of formats. */
public enum MemoryFileEncoding {
    AUTO,
    TEXT,
    BINARY
}
