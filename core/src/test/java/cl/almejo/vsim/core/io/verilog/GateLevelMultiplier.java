package cl.almejo.vsim.core.io.verilog;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A big gate-level netlist of our own, built here instead of read from Yosys: a sequential shift-and-add multiplier
 * of {@code width} bits as Yosys's {@code techmap} would leave it (one-bit {@code $_AND_}, {@code $_OR_},
 * {@code $_NOT_}, {@code $_XOR_} and {@code $_DFF_P_} cells). On {@code start} it loads {@code a} and {@code b} and
 * clears the product; on every other clock edge it adds the multiplicand to the product when the multiplier's lowest
 * bit is 1, then shifts the multiplicand left and the multiplier right. {@code ready} is 1 once the multiplier is 0.
 * At 32 bits it has about 670 cells, with long wires from the registers across the adder: the shape of a class's
 * 32-bit design in gates (a 32-bit design with a serial multiplier took the import past twenty minutes).
 */
final class GateLevelMultiplier {

    private static final String AND = "$_AND_";
    private static final String OR = "$_OR_";
    private static final String XOR = "$_XOR_";
    private static final String NOT = "$_NOT_";
    private static final String FLIP_FLOP = "$_DFF_P_";
    private static final YosysBit ZERO = new YosysBit.Constant('0');
    /** Yosys numbers nets from 2 (0 and 1 are the constants' old numbers). */
    private static final int FIRST_NET = 2;

    private final Map<String, YosysPort> ports = new LinkedHashMap<>();
    private final Map<String, YosysCell> cells = new LinkedHashMap<>();
    private final Map<String, YosysNet> netNames = new LinkedHashMap<>();
    private int nextNet = FIRST_NET;

    private GateLevelMultiplier() {
    }

    /** The netlist of a {@code width}-bit multiplier, its module {@code multiplier} marked as the top. */
    static YosysNetlist of(int width) {
        return new GateLevelMultiplier().build(width);
    }

    private YosysNetlist build(int width) {
        YosysBit clock = port("clk", PortDirection.INPUT, 1).getFirst();
        YosysBit start = port("start", PortDirection.INPUT, 1).getFirst();
        List<YosysBit> a = port("a", PortDirection.INPUT, width);
        List<YosysBit> b = port("b", PortDirection.INPUT, width);
        List<YosysBit> product = port("p", PortDirection.OUTPUT, width);
        YosysBit ready = port("ready", PortDirection.OUTPUT, 1).getFirst();
        List<YosysBit> multiplicand = named("multiplicand", width);
        List<YosysBit> multiplier = named("multiplier", width);
        YosysBit running = gate(NOT, start);
        List<YosysBit> shiftedLeft = new ArrayList<>();
        List<YosysBit> shiftedRight = new ArrayList<>();
        for (int bit = 0; bit < width; bit++) {
            shiftedLeft.add(bit == 0 ? ZERO : multiplicand.get(bit - 1));
            shiftedRight.add(bit == width - 1 ? ZERO : multiplier.get(bit + 1));
        }
        registers(clock, multiplicand, choose(start, running, a, shiftedLeft));
        registers(clock, multiplier, choose(start, running, b, shiftedRight));
        List<YosysBit> sum = added(product, multiplicand, multiplier.getFirst());
        List<YosysBit> next = new ArrayList<>();
        for (YosysBit bit : sum) {
            next.add(gate(AND, running, bit));
        }
        registers(clock, product, next);
        connect(gate(NOT, orOf(multiplier)), ready);
        YosysModule module = new YosysModule("multiplier", ports, cells, netNames,
                Map.of("top", "00000000000000000000000000000001"));
        return new YosysNetlist(Map.of(module.name(), module));
    }

    /** {@code product + (addendOn ? addend : 0)}, a ripple-carry adder of full adders, its carry out dropped. */
    private List<YosysBit> added(List<YosysBit> product, List<YosysBit> addend, YosysBit addendOn) {
        List<YosysBit> sum = new ArrayList<>();
        YosysBit carry = null;
        for (int bit = 0; bit < product.size(); bit++) {
            YosysBit term = gate(AND, addend.get(bit), addendOn);
            YosysBit half = gate(XOR, product.get(bit), term);
            if (carry == null) {
                sum.add(half);
                carry = gate(AND, product.get(bit), term);
            } else {
                sum.add(gate(XOR, half, carry));
                carry = gate(OR, gate(AND, product.get(bit), term), gate(AND, half, carry));
            }
        }
        return sum;
    }

    /** Bit by bit {@code select ? whenSet : whenClear}, with {@code notSelect} the select inverted. */
    private List<YosysBit> choose(YosysBit select, YosysBit notSelect, List<YosysBit> whenSet,
                                  List<YosysBit> whenClear) {
        List<YosysBit> chosen = new ArrayList<>();
        for (int bit = 0; bit < whenSet.size(); bit++) {
            chosen.add(gate(OR, gate(AND, select, whenSet.get(bit)), gate(AND, notSelect, whenClear.get(bit))));
        }
        return chosen;
    }

    /** The OR of every bit, as a chain of two-input gates. */
    private YosysBit orOf(List<YosysBit> bits) {
        YosysBit result = bits.getFirst();
        for (YosysBit bit : bits.subList(1, bits.size())) {
            result = gate(OR, result, bit);
        }
        return result;
    }

    private void registers(YosysBit clock, List<YosysBit> stored, List<YosysBit> data) {
        for (int bit = 0; bit < stored.size(); bit++) {
            cell(FLIP_FLOP, Map.of("C", PortDirection.INPUT, "D", PortDirection.INPUT, "Q", PortDirection.OUTPUT),
                    Map.of("C", List.of(clock), "D", List.of(data.get(bit)), "Q", List.of(stored.get(bit))));
        }
    }

    /** A one-input or two-input gate; its output, a fresh net. */
    private YosysBit gate(String type, YosysBit... inputs) {
        YosysBit output = fresh();
        Map<String, PortDirection> directions = new LinkedHashMap<>();
        Map<String, List<YosysBit>> connections = new LinkedHashMap<>();
        String[] names = {"A", "B"};
        for (int index = 0; index < inputs.length; index++) {
            directions.put(names[index], PortDirection.INPUT);
            connections.put(names[index], List.of(inputs[index]));
        }
        directions.put("Y", PortDirection.OUTPUT);
        connections.put("Y", List.of(output));
        cell(type, directions, connections);
        return output;
    }

    /** {@code target} driven by {@code source}: a buffer Yosys leaves as {@code $_BUF_}. */
    private void connect(YosysBit source, YosysBit target) {
        cell("$_BUF_", Map.of("A", PortDirection.INPUT, "Y", PortDirection.OUTPUT),
                Map.of("A", List.of(source), "Y", List.of(target)));
    }

    private void cell(String type, Map<String, PortDirection> directions, Map<String, List<YosysBit>> connections) {
        String name = "$abc$" + cells.size();
        cells.put(name, new YosysCell(name, type, Map.of(), directions, connections, Map.of()));
    }

    private List<YosysBit> port(String name, PortDirection direction, int width) {
        List<YosysBit> bits = named(name, width);
        ports.put(name, new YosysPort(name, direction, bits));
        return bits;
    }

    /** {@code width} fresh nets under a Verilog name. */
    private List<YosysBit> named(String name, int width) {
        List<YosysBit> bits = new ArrayList<>();
        for (int bit = 0; bit < width; bit++) {
            bits.add(fresh());
        }
        netNames.put(name, new YosysNet(name, bits, false));
        return bits;
    }

    private YosysBit fresh() {
        return new YosysBit.Net(nextNet++);
    }
}
