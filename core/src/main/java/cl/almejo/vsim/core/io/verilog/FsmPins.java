package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.logic.ExpressionParser;
import cl.almejo.vsim.core.logic.Term;
import cl.almejo.vsim.core.machine.MachineConditions;
import cl.almejo.vsim.core.machine.MachineLimits;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The input and output pins of a machine made from a {@code $fsm} cell (spec §7b 3, 4, 10): one input per distinct
 * net of {@code CTRL_IN} (a constant bit is no pin, two bits on one net are one pin), in the order of their first
 * bit; one output per {@code CTRL_OUT} bit. Pins are named after their nets ({@code x}; a bus bit {@code a[1]} is
 * {@code a1}), made valid for {@link MachineConditions} (letters, digits and {@code _}, starting with a letter) and
 * distinct ignoring case; a net without a user name gives {@code in0}, {@code out0}…. A name that is {@code CLK} or
 * {@code RST} in any case (the pins every machine has) gets the suffix {@code _2} and is {@link #renamedReserved
 * reported}; any other clash gets a suffix too, silently.
 *
 * @param inputNames      the input pins' names, in pin order
 * @param inputNets       the net of each input pin
 * @param outputNames     the output pins' names, in {@code CTRL_OUT} order
 * @param outputBits      the {@code CTRL_OUT} bit of each output pin
 * @param inputOfBit      for each {@code CTRL_IN} bit, the index of its input pin, or {@code -1} for a constant
 * @param constants       for each {@code CTRL_IN} bit, its constant value ({@code 0}/{@code 1}), or a space for a net
 * @param renamedReserved the pins whose net was called {@code CLK} or {@code RST}, with the name they got
 */
record FsmPins(List<String> inputNames, List<YosysBit> inputNets, List<String> outputNames, List<YosysBit> outputBits,
               List<Integer> inputOfBit, String constants, List<Renamed> renamedReserved) {

    /** A pin whose net's name, {@code original}, is a reserved pin's: it is called {@code name}. */
    record Renamed(String original, String name) {
    }

    private static final String INPUT_FALLBACK = "in";
    private static final String OUTPUT_FALLBACK = "out";
    private static final String SUFFIX_SEPARATOR = "_";
    /** The first suffix of a clashing name: {@code CLK} becomes {@code CLK_2}. */
    private static final int FIRST_SUFFIX = 2;
    private static final char NOT_A_CONSTANT = ' ';

    FsmPins {
        inputNames = List.copyOf(inputNames);
        inputNets = List.copyOf(inputNets);
        outputNames = List.copyOf(outputNames);
        outputBits = List.copyOf(outputBits);
        inputOfBit = List.copyOf(inputOfBit);
        renamedReserved = List.copyOf(renamedReserved);
    }

    /** The pins of {@code fsm}, a cell of {@code module}. */
    static FsmPins of(YosysCell fsm, YosysModule module) {
        List<YosysBit> inputBits = fsm.connections().getOrDefault("CTRL_IN", List.of());
        List<YosysBit> outputBits = fsm.connections().getOrDefault("CTRL_OUT", List.of());
        List<YosysBit> inputNets = new ArrayList<>();
        List<Integer> inputOfBit = new ArrayList<>();
        StringBuilder constants = new StringBuilder();
        for (YosysBit bit : inputBits) {
            if (bit instanceof YosysBit.Constant constant) {
                inputOfBit.add(-1);
                constants.append(constant.value() == '1' ? '1' : '0');
                continue;
            }
            if (!inputNets.contains(bit)) {
                inputNets.add(bit);
            }
            inputOfBit.add(inputNets.indexOf(bit));
            constants.append(NOT_A_CONSTANT);
        }
        Namer namer = new Namer(module);
        List<String> inputNames = namer.names(inputNets, INPUT_FALLBACK);
        List<String> outputNames = namer.names(outputBits, OUTPUT_FALLBACK);
        return new FsmPins(inputNames, inputNets, outputNames, outputBits, inputOfBit, constants.toString(),
                namer.renamedReserved);
    }

    /**
     * The cube a row's inputs ({@code 0}/{@code 1}/{@code -} per {@code CTRL_IN} bit, bit 0 first) select over the
     * input pins, with the convention of {@link Term} (pin 0 is the most significant bit); empty when the row cannot
     * happen: it wants a constant bit at the other value, or one net at 0 and at 1.
     */
    Optional<Term> cube(String rowInputs) {
        int pinCount = inputNames.size();
        long mask = 0;
        long value = 0;
        for (int bit = 0; bit < rowInputs.length(); bit++) {
            char wanted = rowInputs.charAt(bit);
            if (wanted != '0' && wanted != '1') {
                continue;
            }
            int pin = inputOfBit.get(bit);
            if (pin < 0) {
                if (constants.charAt(bit) != wanted) {
                    return Optional.empty();
                }
                continue;
            }
            long pinBit = 1L << (pinCount - 1 - pin);
            long wantedBit = wanted == '1' ? pinBit : 0;
            if ((mask & pinBit) != 0 && (value & pinBit) != wantedBit) {
                return Optional.empty();
            }
            mask |= pinBit;
            value |= wantedBit;
        }
        return Optional.of(new Term(mask, value));
    }

    /** Gives every pin a valid, distinct name; remembers which ones were the reserved pins' names. */
    private static final class Namer {

        private final YosysModule module;
        private final Set<String> taken = new HashSet<>();
        private final List<Renamed> renamedReserved = new ArrayList<>();

        Namer(YosysModule module) {
            this.module = module;
            taken.add(MachineLimits.CLOCK.toLowerCase(Locale.ROOT));
            taken.add(MachineLimits.RESET.toLowerCase(Locale.ROOT));
        }

        List<String> names(List<YosysBit> bits, String fallback) {
            List<String> names = new ArrayList<>();
            for (int index = 0; index < bits.size(); index++) {
                String wanted = userName(bits.get(index)).orElse(fallback + index);
                String name = distinct(wanted);
                if (!name.equals(wanted) && isReserved(wanted)) {
                    renamedReserved.add(new Renamed(wanted, name));
                }
                names.add(name);
            }
            return names;
        }

        private static boolean isReserved(String name) {
            return name.equalsIgnoreCase(MachineLimits.CLOCK) || name.equalsIgnoreCase(MachineLimits.RESET);
        }

        private String distinct(String wanted) {
            String name = wanted;
            for (int suffix = FIRST_SUFFIX; taken.contains(name.toLowerCase(Locale.ROOT)); suffix++) {
                name = wanted + SUFFIX_SEPARATOR + suffix;
            }
            taken.add(name.toLowerCase(Locale.ROOT));
            return name;
        }

        /**
         * The name the user gave {@code bit}'s net: among the named nets holding it, a port first, then the
         * shortest name; with its index when the net is a bus. Empty for a net only Yosys named.
         */
        private Optional<String> userName(YosysBit bit) {
            return module.netNames().values().stream()
                    .filter(net -> !net.hideName() && net.bits().contains(bit))
                    .min(Comparator.comparing((YosysNet net) -> !module.ports().containsKey(net.name()))
                            .thenComparingInt(net -> net.name().length())
                            .thenComparing(YosysNet::name))
                    .flatMap(net -> valid(net.bits().size() == 1 ? net.name()
                            : net.name() + net.bits().indexOf(bit)));
        }
    }

    /**
     * {@code name} as a condition name: Yosys's {@code \} and brackets dropped, any other character that cannot be
     * in a name made {@code _}; empty when nothing usable is left (it must start with a letter and read back as one
     * name).
     */
    static Optional<String> valid(String name) {
        String plain = name.startsWith("\\") ? name.substring(1) : name;
        StringBuilder result = new StringBuilder();
        for (char character : plain.toCharArray()) {
            if (character == '[' || character == ']') {
                continue;
            }
            boolean namePart = Character.isLetterOrDigit(character) || character == '_';
            result.append(namePart ? character : '_');
        }
        String cleaned = result.toString().replaceAll("_+", "_").replaceAll("^_|_$", "");
        if (!ExpressionParser.isName(cleaned)
                || !MachineConditions.parse(cleaned).names().equals(Set.of(cleaned))) {
            return Optional.empty();
        }
        return Optional.of(cleaned);
    }
}
