package cl.almejo.vsim.core.io.verilog;

import java.util.List;

/** Why Yosys could not be run (or did not accept the sources, for {@link Reason#REJECTED}). */
public final class YosysFailure extends Exception {

    /** The kinds of failure. */
    public enum Reason {
        /** The command could not be started: it does not exist or cannot be run. */
        NOT_FOUND,
        /** It ran longer than the timeout and was stopped. */
        TIMEOUT,
        /** The caller cancelled; the process was stopped. */
        CANCELLED,
        /** A file could not be copied, written or read. */
        IO,
        /** Yosys ran and refused the Verilog; {@link #errors()} says where. */
        REJECTED
    }

    private final transient Reason reason;
    private final transient List<YosysMessage> errors;
    private final String log;

    /** A failure with no cause: {@code detail} is for the log, never shown to the user. */
    public YosysFailure(Reason reason, String detail) {
        this(reason, detail, List.of(), "", null);
    }

    /** A failure that {@code cause} (an I/O error, an interruption) brought about. */
    public YosysFailure(Reason reason, String detail, Throwable cause) {
        this(reason, detail, List.of(), "", cause);
    }

    /** A refusal: {@code errors} and the whole {@code log} of Yosys. */
    public YosysFailure(String detail, List<YosysMessage> errors, String log) {
        this(Reason.REJECTED, detail, errors, log, null);
    }

    private YosysFailure(Reason reason, String detail, List<YosysMessage> errors, String log, Throwable cause) {
        super(reason + ": " + detail, cause);
        this.reason = reason;
        this.errors = List.copyOf(errors);
        this.log = log;
    }

    public Reason reason() {
        return reason;
    }

    /** The errors of a {@link Reason#REJECTED} failure; empty for the others. */
    public List<YosysMessage> errors() {
        return errors;
    }

    /** Yosys's whole output, when it ran. */
    public String log() {
        return log;
    }
}
