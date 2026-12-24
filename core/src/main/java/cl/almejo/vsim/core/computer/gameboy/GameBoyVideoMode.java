package cl.almejo.vsim.core.computer.gameboy;

/** What the video is doing in a cycle; its {@link #number()} is the one STAT bits 1–0 show. */
public enum GameBoyVideoMode {
    /** Mode 0: the rest of a visible line, after drawing (also the mode of a screen turned off). */
    HORIZONTAL_BLANK(0),
    /** Mode 1: the ten lines between frames. */
    VERTICAL_BLANK(1),
    /** Mode 2: looks in the OAM for the sprites of the line; the OAM is blocked. */
    OAM_SCAN(2),
    /** Mode 3: draws the line and sends it to the screen; the VRAM and the OAM are blocked. */
    DRAWING(3);

    private final int number;

    GameBoyVideoMode(int number) {
        this.number = number;
    }

    public int number() {
        return number;
    }
}
