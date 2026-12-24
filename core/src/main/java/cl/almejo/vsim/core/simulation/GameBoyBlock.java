package cl.almejo.vsim.core.simulation;

/**
 * The block of the Game Boy a {@link GameBoyPartProblem} comes from, said by the problem itself and not by the type of
 * the part: one part may hold several blocks (the DMG-CPU chip holds the core, the video, the system and the sound).
 * Each block keys its problems with its own prefix, so two blocks of one part never share a key.
 */
public enum GameBoyBlock {
    CORE("game-boy-core:"),
    VIDEO("game-boy-video:"),
    SYSTEM("game-boy-system:"),
    CARTRIDGE("game-boy-cartridge:"),
    SOUND("game-boy-sound:");

    private final String prefix;

    GameBoyBlock(String prefix) {
        this.prefix = prefix;
    }

    /** The start of the key of every problem of this block. */
    public String prefix() {
        return prefix;
    }

    /** The stable key of problem {@code cause} of this block in part {@code componentId}: no net, the list's place. */
    public String key(String componentId, Enum<?> cause) {
        return prefix + componentId + ":" + cause.name();
    }
}
