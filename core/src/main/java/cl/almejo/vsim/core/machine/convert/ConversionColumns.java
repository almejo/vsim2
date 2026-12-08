package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.machine.MachineBody;
import cl.almejo.vsim.core.machine.MachinePin;
import cl.almejo.vsim.core.machine.MachinePinEdits;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The names of a converted machine's columns. An input column is a pin bit called as the conditions call it (the pin's
 * name, also for a side «Como un bus»: {@code s3}); an output column is the pin's own name or, for a side «Como un
 * bus», the bus pin's name and the bit's index ({@code out1}; bit k is the k-th name of the side), with a {@code _}
 * added while an input has that name. State bits and excitation columns get their usual names ({@code Q1},
 * {@code D1}) unless a pin already has that name, ignoring case like a truth table: then a {@code _} is added until it
 * is free.
 */
final class ConversionColumns {

    /** What a name gets until it is free. */
    private static final String CLASH_SUFFIX = "_";

    private ConversionColumns() {
    }

    /**
     * One bit of a pin: its column in the table, the machine's name for it (what the conditions and the outputs say)
     * and its index on its pin (0 for a one-bit pin).
     */
    record PinBit(String column, String name, int bit) {
    }

    /** The inputs the conditions read, in pin order: an input no condition reads changes nothing and is no column. */
    static List<PinBit> inputBits(StateMachine machine) {
        Set<String> used = new HashSet<>(machine.inputNamesUsed());
        List<PinBit> bits = new ArrayList<>();
        for (PinBit bit : pinBits(machine, MachinePinEdits.Side.INPUT)) {
            if (used.contains(bit.name())) {
                bits.add(bit);
            }
        }
        return bits;
    }

    /** Every output pin's bits, in pin order (an output never given a value is a column of 0s). */
    static List<PinBit> outputBits(StateMachine machine) {
        return pinBits(machine, MachinePinEdits.Side.OUTPUT);
    }

    /** The bits of the pins of {@code side} in pin order, bit k of a bus being the k-th name. */
    static List<PinBit> pinBits(StateMachine machine, MachinePinEdits.Side side) {
        List<MachinePin> pins = machine.pins(side);
        boolean bus = MachineBody.isBus(machine, side);
        String busName = MachineBody.busName(machine, side);
        // an output bus bit's column must not be an input's column (an input called out1 beside the output bus out)
        Set<String> inputColumns = new HashSet<>();
        machine.inputNames().forEach(name -> inputColumns.add(key(name)));
        List<PinBit> bits = new ArrayList<>();
        for (int index = 0; index < pins.size(); index++) {
            String name = pins.get(index).name();
            if (!bus) {
                bits.add(new PinBit(name, name, 0));
            } else if (side == MachinePinEdits.Side.INPUT) {
                bits.add(new PinBit(name, name, index)); // called as the conditions call it (s3)
            } else {
                String column = busName + index; // the bus pin's name and the bit's index
                while (inputColumns.contains(key(column))) {
                    column = column + CLASH_SUFFIX;
                }
                bits.add(new PinBit(column, name, index));
            }
        }
        return bits;
    }

    /** Every name a state bit or an excitation column must not take: the pins and the pin bits' columns. */
    static Set<String> takenNames(StateMachine machine) {
        Set<String> taken = new HashSet<>();
        List<String> names = new ArrayList<>(machine.inputNames());
        names.addAll(machine.outputNames());
        names.add(MachineBody.busName(machine, MachinePinEdits.Side.INPUT));
        names.add(MachineBody.busName(machine, MachinePinEdits.Side.OUTPUT));
        pinBits(machine, MachinePinEdits.Side.INPUT).forEach(bit -> names.add(bit.column()));
        pinBits(machine, MachinePinEdits.Side.OUTPUT).forEach(bit -> names.add(bit.column()));
        names.forEach(name -> taken.add(key(name)));
        return taken;
    }

    /** {@code wanted}, each made free of {@code taken} (and of the ones before it), in order; adds them to it. */
    static List<String> unique(Collection<String> wanted, Set<String> taken) {
        List<String> names = new ArrayList<>();
        for (String name : wanted) {
            String candidate = name;
            while (!taken.add(key(candidate))) {
                candidate = candidate + CLASH_SUFFIX;
            }
            names.add(candidate);
        }
        return names;
    }

    /** The excitation columns of {@code bitNames} for {@code kind}: per bit, its letters with the bit's suffix. */
    static List<String> excitationNames(FlipFlopKind kind, List<String> bitNames, Set<String> taken) {
        List<String> wanted = new ArrayList<>();
        for (String bit : bitNames) {
            String suffix = bit.substring(StateCoding.BIT_PREFIX.length());
            for (String prefix : kind.excitationPrefixes()) {
                wanted.add(prefix + suffix);
            }
        }
        return unique(wanted, taken);
    }

    /** {@code names} with the values of {@code combination}'s bits, the first name the most significant bit. */
    static Map<String, Boolean> values(List<String> names, long combination) {
        Map<String, Boolean> values = new LinkedHashMap<>();
        for (int index = 0; index < names.size(); index++) {
            values.put(names.get(index), (combination >> (names.size() - 1 - index) & 1) == 1);
        }
        return values;
    }

    private static String key(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }
}
