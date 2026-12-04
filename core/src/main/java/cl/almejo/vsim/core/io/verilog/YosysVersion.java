package cl.almejo.vsim.core.io.verilog;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The {@code major.minor} of a Yosys release, such as {@code 0.71}, and the oldest one VSim accepts.
 *
 * @param major the number before the dot
 * @param minor the number after it
 */
public record YosysVersion(int major, int minor) {

    /**
     * The oldest Yosys the import asks for: 0.67, the first release that has {@code read_slang} built in (its release
     * notes say «For SystemVerilog support now using sv-elab, built on top of slang library»), which the scripts use
     * for every {@code .sv} file. Before it that command was a plugin only some bundles had. The one we tested is
     * 0.71 (yowasp-yosys). The other commands of the scripts ({@code hierarchy -auto-top}, {@code dfflegalize},
     * {@code fsm}, {@code pmuxtree}, {@code abc -g}) are many years older, so the number is the slang one. It is a
     * floor, not a guarantee: a build without the slang plugin still fails, and then the classic reader takes over.
     */
    public static final YosysVersion MINIMUM = new YosysVersion(0, 67);

    private static final Pattern NUMBER = Pattern.compile("^Yosys\\s+(\\d+)\\.(\\d+)");

    /** The version a {@code -V} line says ({@code Yosys 0.71 (git sha1 …)}, or {@code Yosys 0.38+92 …}). */
    public static Optional<YosysVersion> parse(String line) {
        Matcher number = NUMBER.matcher(line.strip());
        if (!number.find()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new YosysVersion(Integer.parseInt(number.group(1)),
                    Integer.parseInt(number.group(2))));
        } catch (NumberFormatException tooBig) {
            return Optional.empty();
        }
    }

    /** Whether this release came before {@code other}. */
    public boolean isOlderThan(YosysVersion other) {
        return major != other.major ? major < other.major : minor < other.minor;
    }

    @Override
    public String toString() {
        return major + "." + minor;
    }
}
