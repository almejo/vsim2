package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.InstructionRequest;
import cl.almejo.vsim.core.simulation.NetChangeProgress;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Optional;

/**
 * What a search for a wire's change, or for a CPU part's instruction, says (spec 2026-12-16-hasta-que-cambie-un-cable
 * §3.3 and §3.4): the strip while it goes on, the notice of each way it can end without a change, and the names of the
 * two wire actions. The wire or part is always the one the request carried ({@code label}), even when the circuit was
 * edited meanwhile. Times are grouped as the status bar groups them. Pure.
 */
final class NetChangeText {

    /** The longest name these texts write whole, in characters: a longer one would push the value out of sight. */
    static final int LONGEST_NAME = 30;
    /** What a shortened name keeps of its end, at least and at most: there is the pin («….q»). */
    private static final int SHORTEST_END = 14;
    private static final int LONGEST_END = 20;
    private static final String ELLIPSIS = "…";

    private NetChangeText() {
    }

    /**
     * {@code name} as the texts write it: whole up to {@link #LONGEST_NAME} characters, else its start and its end
     * around «…», with the whole pin after the last dot unless that alone is too long. Tooltips say the whole name.
     */
    static String shortName(String name) {
        int[] characters = name.codePoints().toArray(); // never half of a character outside the basic plane
        if (characters.length <= LONGEST_NAME) {
            return name;
        }
        int pin = name.codePointCount(Math.max(0, name.lastIndexOf('.')), name.length());
        int end = pin > LONGEST_END ? SHORTEST_END : Math.max(SHORTEST_END, pin);
        int start = LONGEST_NAME - ELLIPSIS.length() - end;
        return new String(characters, 0, start).stripTrailing() + ELLIPSIS
                + new String(characters, characters.length - end, end).stripLeading();
    }

    /** «Buscando el próximo cambio de «Lleno»… t = 12.345» (the strip), or the previous change backward. */
    static String searching(NetChangeProgress progress) {
        boolean instruction = progress.request() instanceof InstructionRequest;
        String key = (instruction ? "cpuButtons.searching." : "wireChange.searching.")
                + (progress.request().backward() ? "backward" : "forward");
        return Messages.format(key, shortName(progress.request().label()), progress.time());
    }

    /**
     * The notice of a search that did not end on what it looked for, said once, with the texts of its kind. Empty for
     * {@code FOUND} (the status text says a wire's change, {@link StepStatusText#ofChange}), for {@code PAUSED} (the
     * part that paused says it, as always) and for {@code CPU_STOPPED} (the part and Problemas say it).
     */
    static Optional<String> of(NetChangeReport report) {
        String kind = report.request() instanceof InstructionRequest ? "cpuButtons.notice." : "wireChange.notice.";
        String label = shortName(report.request().label());
        return switch (report.outcome()) {
            case FOUND, PAUSED, CPU_STOPPED -> Optional.empty();
            case STABLE -> Optional.of(Messages.format(kind + "stable", label));
            case LIMIT -> Optional.of(Messages.format(kind + "limit", label, report.time()));
            case STOPPED -> Optional.of(report.request().backward()
                    ? Messages.format(kind + "stoppedBack", label)
                    : Messages.format(kind + "stopped", label, report.time()));
            case NOTHING_EARLIER -> Optional.of(Messages.format(kind + "nothingEarlier", label, report.time()));
        };
    }

    /** «Avanzar hasta que cambie «Lleno»» for the menu, {@code wireName} as given; without one, plain. */
    static String actionName(boolean backward, Optional<String> wireName) {
        String plain = backward ? "action.rewindToWireChange" : "action.advanceToWireChange";
        return wireName.map(name -> Messages.format(plain + ".named", name)).orElseGet(() -> Messages.text(plain));
    }
}
