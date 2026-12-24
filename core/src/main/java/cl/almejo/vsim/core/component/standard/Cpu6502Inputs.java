package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.simulation.Cpu6502Problem;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;

/**
 * What the one-bit inputs of a «CPU 6502 (W65C02S)» say and what is wrong with them. All act at 0, so one that is loose
 * or not a 0 or a 1 counts as 1 (it asks for nothing) and is a problem while it lasts. Immutable: the part keeps the
 * last one and replaces it when an input changes.
 *
 * @param low       a bit per pin index: the inputs at 0
 * @param undefined the inputs something drives and that are neither 0 nor 1
 * @param loose     the inputs nothing drives
 */
record Cpu6502Inputs(int low, int undefined, int loose) {

    static final Cpu6502Inputs NONE = new Cpu6502Inputs(0, 0, 0);

    /** The inputs every part has, and the ones «Todos los pines» adds, with their names. */
    private static final int[] ALWAYS = {Cpu6502Pinout.CLOCK, Cpu6502Pinout.RESET, Cpu6502Pinout.INTERRUPT,
            Cpu6502Pinout.NON_MASKABLE_INTERRUPT, Cpu6502Pinout.READY};
    private static final int[] EXTRA = {Cpu6502Pinout.SET_OVERFLOW, Cpu6502Pinout.BUS_ENABLE};
    private static final List<String> NAMES = Cpu6502Pinout.shape(true, true).pins().stream()
            .map(PinSpec::name).toList();

    /** The inputs as {@code context} shows them now; {@code allPins} when SOB and BE exist. */
    static Cpu6502Inputs read(BehaviorContext context, boolean allPins) {
        Cpu6502Inputs inputs = NONE;
        for (int pin : ALWAYS) {
            inputs = inputs.with(context, pin);
        }
        if (allPins) {
            for (int pin : EXTRA) {
                inputs = inputs.with(context, pin);
            }
        }
        return inputs;
    }

    private Cpu6502Inputs with(BehaviorContext context, int pin) {
        Value value = context.input(pin);
        int mask = 1 << pin;
        if (value.equals(Value.ONE)) {
            return this;
        }
        if (value.equals(Value.ZERO)) {
            return new Cpu6502Inputs(low | mask, undefined, loose);
        }
        return context.isDriven(pin) ? new Cpu6502Inputs(low, undefined | mask, loose)
                : new Cpu6502Inputs(low, undefined, loose | mask);
    }

    boolean isLow(int pin) {
        return (low >> pin & 1) != 0;
    }

    /** Whether {@code pin} went from a clean 1 (or loose, which counts as 1) in {@code before} to 0 here. */
    boolean fell(int pin, Cpu6502Inputs before) {
        return isLow(pin) && !before.isLow(pin) && (before.undefined >> pin & 1) == 0;
    }

    /** The names of the inputs that are neither 0 nor 1. */
    List<String> undefinedNames() {
        return names(undefined);
    }

    private static List<String> names(int mask) {
        List<String> names = new ArrayList<>();
        for (int pin = 0; pin < NAMES.size(); pin++) {
            if ((mask >> pin & 1) != 0) {
                names.add(NAMES.get(pin));
            }
        }
        return names;
    }

    /** One problem per input that is loose or undefined, of part {@code componentId}. */
    List<Cpu6502Problem> problems(String componentId) {
        List<Cpu6502Problem> problems = new ArrayList<>();
        for (String name : undefinedNames()) {
            problems.add(Cpu6502Problem.ofInput(componentId, name.equals(NAMES.get(Cpu6502Pinout.CLOCK))
                    ? Cpu6502Problem.Cause.UNDEFINED_CLOCK : Cpu6502Problem.Cause.UNDEFINED_INPUT, name));
        }
        for (String name : names(loose)) {
            problems.add(Cpu6502Problem.ofInput(componentId, name.equals(NAMES.get(Cpu6502Pinout.CLOCK))
                    ? Cpu6502Problem.Cause.LOOSE_CLOCK : Cpu6502Problem.Cause.LOOSE_INPUT, name));
        }
        return problems;
    }
}
