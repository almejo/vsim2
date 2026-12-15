package cl.almejo.vsim.ui.stepping;

import java.util.List;

/** The icons of «Paso a paso» and its advances (M6.1-B), by file name under {@code icons/}. */
public final class StepIcons {

    public static final String MODE = "step-mode";
    public static final String ADVANCE = "step-advance";
    public static final String CLOCK_EDGE = "step-clock-edge";
    /** «Avanzar un ciclo de reloj»: a whole period of a clock, with an arrow under it. */
    public static final String CLOCK_CYCLE = "step-clock-cycle";
    /** «Retroceder al evento anterior» («volver atrás»): the mirror of {@link #ADVANCE}, its arrow in red. */
    public static final String REWIND = "step-rewind";
    /** «Retroceder al flanco anterior»: the mirror of {@link #CLOCK_EDGE}. */
    public static final String REWIND_CLOCK_EDGE = "step-rewind-clock-edge";
    /** «Retroceder un ciclo de reloj»: the mirror of {@link #CLOCK_CYCLE}. */
    public static final String REWIND_CLOCK_CYCLE = "step-rewind-clock-cycle";
    /**
     * «Guardar historia para volver atrás»: a clock face whose circle is an arrow turning back, the arrowhead in the
     * rewinds' red.
     */
    public static final String KEEP_HISTORY = "step-keep-history";
    /** The arrow of the fixed step's split button (16 px, no action). */
    public static final String SIZE_MENU = "step-size";

    private StepIcons() {
    }

    /** Every step icon, once. */
    public static List<String> names() {
        return List.of(MODE, ADVANCE, CLOCK_EDGE, CLOCK_CYCLE, KEEP_HISTORY, REWIND, REWIND_CLOCK_EDGE,
                REWIND_CLOCK_CYCLE, SIZE_MENU);
    }
}
