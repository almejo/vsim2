package cl.almejo.vsim.core.logic;

/** A boolean as the bit it stands for: the one place that turns true / false into 1 / 0. */
public final class Bit {

    private Bit() {
    }

    /** 1 for true, 0 for false. */
    public static int number(boolean value) {
        return value ? 1 : 0;
    }

    /** "1" for true, "0" for false. */
    public static String text(boolean value) {
        return value ? "1" : "0";
    }
}
