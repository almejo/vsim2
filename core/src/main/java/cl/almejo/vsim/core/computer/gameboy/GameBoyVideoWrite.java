package cl.almejo.vsim.core.computer.gameboy;

/** What became of a processor's write to the video. */
public enum GameBoyVideoWrite {
    /** Written. */
    TAKEN,
    /** Lost: the VRAM in mode 3, or the OAM in modes 2 and 3 or during the DMA (Pan Docs: writes are ignored). */
    BLOCKED,
    /**
     * Written, and it turned the screen off outside vertical blank: it works here, but Pan Docs says it may damage the
     * real hardware, so the part warns.
     */
    TURNED_OFF_OUTSIDE_VERTICAL_BLANK
}
