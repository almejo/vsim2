package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.standard.ArithmeticTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.StandardParameters;
import cl.almejo.vsim.core.component.standard.WiringTypes;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.MachineLimits;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * One rule per Yosys cell type: which VSim parts a cell becomes and which module bits each of their pins carries
 * ({@link CellMapping}). Widths follow Yosys: the operands of a word-level cell are extended (with zeros, or the sign
 * when signed) or cut to the width the part works at, so the glue only has to bring each bit where it goes. Cells that
 * only copy bits ({@code $pos}, a one-bit reduction) become {@code aliases} instead of parts. Sequential parts get
 * their edge from {@code CLK_POLARITY}: VSim's own default is the falling edge.
 *
 * <p>The D flip-flop is never used: VSim's acts on the falling edge only, so every flip-flop is a one-bit Registro,
 * which has the edge as a parameter and the asynchronous clear Yosys's reset-to-0 flip-flops need.
 *
 * <p>Built for one module: parts made of several VSim parts join them with bits of their own, numbered after the
 * module's highest net.
 */
final class VerilogPartMapper {

    /** VSim's blocks and gates are at most 32 bits wide. */
    private static final int WIDEST = 32;
    /** A VSim gate has at most this many inputs; wider reductions are trees of gates. */
    private static final int MOST_GATE_INPUTS = 8;
    /**
     * From this many bits on, a reduction of one bus to «is zero», «is not zero» or «all ones» is one comparator
     * against a constant ({@code ready = RY == 0} reads as what it is) instead of a splitter fanning every bit into
     * gates; two bits stay one small gate. Bits from several places stay a gate up to {@value #MOST_GATE_INPUTS}
     * (a comparator would need a joiner to gather them).
     */
    private static final int NARROWEST_COMPARED_REDUCTION = 3;
    /** A VSim mux has at most 8 inputs, a demultiplexer 8 outputs: 3 select bits. */
    private static final int MOST_SELECT_BITS = 3;
    /** Ids of the machine definitions: {@code fsm1}, {@code fsm2}… */
    private static final String MACHINE_ID_PREFIX = "fsm";
    private static final YosysBit ZERO = new YosysBit.Constant('0');
    private static final char ONE = '1';
    /** The mux's «Entradas» (2, 4 or 8, as text). */
    private static final String MUX_INPUTS = "inputs";
    /** The demultiplexer's «Salidas» (2, 4 or 8, as text). */
    private static final String DEMUX_OUTPUTS = "outputs";
    private static final String DEMUX = "demux";
    private static final Pattern GATE_FLIP_FLOP = Pattern.compile("\\$_DFF_([NP])_");
    private static final Pattern GATE_FLIP_FLOP_WITH_RESET = Pattern.compile("\\$_DFF_([NP])([NP])([01])_");
    private static final Pattern GATE_FLIP_FLOP_WITH_ENABLE = Pattern.compile("\\$_DFFE_([NP])([NP])_");
    private static final Pattern GATE_LATCH = Pattern.compile("\\$_DLATCH_([NP])_");

    private final YosysModule module;
    private final VerilogNames names;
    private final List<String> sourceTexts;
    private final List<ComponentDefinition> machines = new ArrayList<>();
    private int nextFreshNet;

    VerilogPartMapper(YosysModule module, VerilogNames names, List<String> sourceTexts) {
        this.module = module;
        this.names = names;
        this.sourceTexts = List.copyOf(sourceTexts);
        this.nextFreshNet = highestNet(module) + 1;
    }

    /**
     * Whether {@code bits} are a run of one bus as it comes from where it is made: an input port or one cell's output,
     * in order. Such bits reach a part as one wire, with no joiner.
     */
    private boolean isOneBus(List<YosysBit> bits) {
        Stream<List<YosysBit>> inputs = module.ports().values().stream()
                .filter(port -> port.direction() == PortDirection.INPUT).map(YosysPort::bits);
        Stream<List<YosysBit>> outputs = module.cells().values().stream().flatMap(other -> other.connections()
                .entrySet().stream().filter(connection -> other.portDirections().get(connection.getKey())
                        == PortDirection.OUTPUT).map(Map.Entry::getValue));
        return Stream.concat(inputs, outputs).anyMatch(bus -> Collections.indexOfSubList(bus, bits) >= 0);
    }

    /** What {@code cell} becomes; no parts and no aliases (with a note) when VSim has no part for it. */
    CellMapping map(YosysCell cell) {
        return new Rule(cell).apply();
    }

    /** The machine definitions made so far for {@code $fsm} cells, to go into the document. */
    List<ComponentDefinition> machines() {
        return List.copyOf(machines);
    }

    private static int highestNet(YosysModule module) {
        Stream<List<YosysBit>> lists = Stream.of(
                module.ports().values().stream().map(YosysPort::bits),
                module.cells().values().stream().flatMap(cell -> cell.connections().values().stream()),
                module.netNames().values().stream().map(YosysNet::bits)).flatMap(stream -> stream);
        return lists.flatMap(List::stream).filter(YosysBit.Net.class::isInstance)
                .mapToInt(bit -> ((YosysBit.Net) bit).number()).max().orElse(0);
    }

    /**
     * Adds the part of a selector whose words are {@code width} bits wide and that has {@code selectBits} select bits.
     */
    @FunctionalInterface
    private interface SelectorPart {
        void add(int width, int selectBits);
    }

    /** The mapping of one cell, built up as its parts are made. */
    private final class Rule {
        private final YosysCell cell;
        private final List<VerilogPart> parts = new ArrayList<>();
        private final Map<YosysBit.Net, YosysBit> aliases = new HashMap<>();
        private final List<ImportNote> notes = new ArrayList<>();

        Rule(YosysCell cell) {
            this.cell = cell;
        }

        CellMapping apply() {
            if (!mapped()) {
                parts.clear();
                aliases.clear();
                note(ImportNote.Kind.UNSUPPORTED, VerilogNotes.UNSUPPORTED_CELL, cell.type());
            }
            return new CellMapping(parts, aliases, notes);
        }

        /** Whether a rule took the cell; false leaves it out. */
        private boolean mapped() {
            return switch (cell.type()) {
                case "$not", "$_NOT_" -> unary(StandardComponentTypes.BUFFER, true);
                case "$pos", "$buf", "$_BUF_" -> copy();
                case "$and", "$_AND_" -> bitwise(StandardComponentTypes.AND, false);
                case "$or", "$_OR_" -> bitwise(StandardComponentTypes.OR, false);
                case "$xor", "$_XOR_" -> bitwise(StandardComponentTypes.XOR, false);
                case "$xnor", "$_XNOR_" -> bitwise(StandardComponentTypes.XOR, true);
                case "$_NAND_" -> bitwise(StandardComponentTypes.AND, true);
                case "$_NOR_" -> bitwise(StandardComponentTypes.OR, true);
                case "$_ANDNOT_" -> gateWithNegatedB(StandardComponentTypes.AND);
                case "$_ORNOT_" -> gateWithNegatedB(StandardComponentTypes.OR);
                case "$_MUX_" -> mux(1);
                case "$mux" -> mux(width("WIDTH"));
                case "$bmux" -> bigMux();
                case "$demux" -> demux();
                case "$tribuf", "$_TBUF_" -> triState();
                case "$reduce_and" -> reduction(StandardComponentTypes.AND, false);
                case "$reduce_or", "$reduce_bool" -> reduction(StandardComponentTypes.OR, false);
                case "$reduce_xor" -> reduction(StandardComponentTypes.XOR, false);
                case "$reduce_xnor" -> reduction(StandardComponentTypes.XOR, true);
                case "$logic_not" -> reduction(StandardComponentTypes.OR, true);
                case "$logic_and" -> logic(StandardComponentTypes.AND);
                case "$logic_or" -> logic(StandardComponentTypes.OR);
                case "$eq", "$eqx" -> comparison("A=B", false);
                case "$ne", "$nex" -> comparison("A=B", true);
                case "$lt" -> comparison("A<B", false);
                case "$gt" -> comparison("A>B", false);
                case "$le" -> comparison("A>B", true);
                case "$ge" -> comparison("A<B", true);
                case "$add" -> arithmetic(StandardComponentTypes.ADDER, "S");
                case "$sub" -> arithmetic(ArithmeticTypes.SUBTRACTOR, "D");
                case "$mul" -> arithmetic(ArithmeticTypes.MULTIPLIER, "P");
                case "$neg" -> unary(ArithmeticTypes.NEGATOR, false);
                case "$shl", "$sshl" -> shift(ArithmeticTypes.LOGICAL_LEFT, outputWidth());
                case "$shr" -> shift(ArithmeticTypes.LOGICAL_RIGHT, rightShiftWidth());
                case "$sshr" -> shift(signed("A") ? ArithmeticTypes.ARITHMETIC_RIGHT : ArithmeticTypes.LOGICAL_RIGHT,
                        rightShiftWidth());
                case "$shiftx" -> bitSelect();
                case "$dff", "$dffe", "$adff", "$adffe" -> wordRegister();
                case "$dlatch" -> wordLatch();
                case "$fsm" -> machine();
                default -> gateLevelSequential();
            };
        }

        // --- state machines ---

        /**
         * A {@code $fsm} cell as one instance of a machine definition ({@link FsmMachines}); over VSim's limits it is
         * left out with a note saying how to get the circuit without machine extraction. An active-low reset goes
         * through a NOT, since the machine's {@code RST} is active high.
         */
        private boolean machine() {
            String definitionId = MACHINE_ID_PREFIX + (machines.size() + 1);
            // A module's only machine is the module («semaforo»), several are told apart by their registers.
            boolean onlyMachine = module.cells().values().stream().filter(other -> "$fsm".equals(other.type()))
                    .count() == 1;
            String registerName = StateNames.registerName(cell);
            String name = onlyMachine ? module.name() : registerName.isBlank() ? definitionId : registerName;
            Optional<FsmImport> built = FsmMachines.build(cell, module, definitionId, name, sourceTexts);
            if (built.isEmpty()) {
                note(ImportNote.Kind.UNSUPPORTED, FsmMachines.TOO_BIG, name,
                        String.valueOf(MachineLimits.MAXIMUM_STATES), String.valueOf(MachineLimits.MAXIMUM_INPUTS),
                        String.valueOf(MachineLimits.MAXIMUM_OUTPUTS));
                return true;
            }
            FsmImport imported = built.get();
            Map<String, List<YosysBit>> pins = new HashMap<>(imported.pinBits());
            if (imported.resetActiveLow() && pins.containsKey(MachineLimits.RESET)) {
                pins.put(MachineLimits.RESET, activeHigh(pins.get(MachineLimits.RESET), false));
            }
            machines.add(imported.definition());
            notes.addAll(imported.notes());
            // No label: the machine's box shows its name already.
            parts.add(new VerilogPart(SubcircuitTypes.typeIdOf(definitionId), Map.of(), pins, ""));
            return true;
        }

        // --- gates ---

        /** A one-input part ({@code A} → {@code Y}) of the result's width: the NOT, the negator. */
        private boolean unary(String typeId, boolean negate) {
            int width = outputWidth();
            if (tooWide(width)) {
                return true;
            }
            Map<String, Object> parameters = typeId.equals(StandardComponentTypes.BUFFER)
                    ? gateParameters(width, negate) : blockParameters(width);
            parts.add(new VerilogPart(typeId, parameters,
                    VerilogPart.inOrder(Map.entry(inputPin(typeId), operand("A", width)),
                    Map.entry(outputPin(typeId), output())), ""));
            return true;
        }

        /** {@code $pos}, a buffer: the result's bits are the operand's. */
        private boolean copy() {
            List<YosysBit> operand = operand("A", outputWidth());
            List<YosysBit> result = output();
            for (int bit = 0; bit < result.size(); bit++) {
                alias(result.get(bit), operand.get(bit));
            }
            return true;
        }

        private boolean bitwise(String typeId, boolean negate) {
            int width = outputWidth();
            if (tooWide(width)) {
                return true;
            }
            gate(typeId, negate, List.of(operand("A", width), operand("B", width)), output());
            return true;
        }

        /** {@code A op ~B} ({@code $_ANDNOT_}, {@code $_ORNOT_}): a NOT in front of B. */
        private boolean gateWithNegatedB(String typeId) {
            List<YosysBit> negatedB = fresh(1);
            gate(StandardComponentTypes.BUFFER, true, List.of(operand("B", 1)), negatedB);
            gate(typeId, false, List.of(operand("A", 1), negatedB), output());
            return true;
        }

        /** A gate of {@code inputs.size()} inputs (one: the buffer) as wide as each input. */
        private void gate(String typeId, boolean negate, List<List<YosysBit>> inputs, List<YosysBit> result) {
            int width = result.size();
            Map<String, Object> parameters = new HashMap<>(gateParameters(width, negate));
            Map<String, List<YosysBit>> pins = new HashMap<>();
            if (typeId.equals(StandardComponentTypes.BUFFER)) {
                pins.put("in", inputs.getFirst());
            } else {
                parameters.put(StandardComponentTypes.GATE_INPUTS, inputs.size());
                for (int index = 0; index < inputs.size(); index++) {
                    pins.put("in" + index, inputs.get(index));
                }
            }
            pins.put("out", result);
            parts.add(new VerilogPart(typeId, parameters, pins, ""));
        }

        /** A reduction of A to one bit (negated for {@code $logic_not}); the result's other bits are 0. */
        private boolean reduction(String typeId, boolean negate) {
            List<YosysBit> result = output();
            YosysBit reduced = reduce(typeId, negate, bits("A"), Optional.of(result.getFirst()));
            if (!reduced.equals(result.getFirst())) {
                alias(result.getFirst(), reduced);
            }
            zeroAbove(result, 1);
            return true;
        }

        /** {@code $logic_and}, {@code $logic_or}: each operand reduced to «not zero», then the gate. */
        private boolean logic(String typeId) {
            List<YosysBit> result = output();
            YosysBit first = reduce(StandardComponentTypes.OR, false, bits("A"), Optional.empty());
            YosysBit second = reduce(StandardComponentTypes.OR, false, bits("B"), Optional.empty());
            gate(typeId, false, List.of(List.of(first), List.of(second)), List.of(result.getFirst()));
            zeroAbove(result, 1);
            return true;
        }

        /**
         * The bit that is {@code bits} reduced by {@code typeId}, negated if asked: the bit itself for one bit (a NOT
         * when negated), one comparator against a constant when a comparison says the same and there are at least
         * {@value #NARROWEST_COMPARED_REDUCTION} bits ({@link #compared}), else a gate up to {@value #MOST_GATE_INPUTS}
         * inputs, a tree of gates above. The last part drives {@code into} when present, else a fresh bit.
         */
        private YosysBit reduce(String typeId, boolean negate, List<YosysBit> bits, Optional<YosysBit> into) {
            if (bits.size() == 1 && !negate) {
                return bits.getFirst();
            }
            Optional<Comparison> comparison = comparisonFor(typeId, negate);
            boolean worthAComparator = bits.size() >= NARROWEST_COMPARED_REDUCTION && bits.size() <= WIDEST
                    && (bits.size() > MOST_GATE_INPUTS || isOneBus(bits));
            if (comparison.isPresent() && worthAComparator) {
                return compared(comparison.get(), bits, into.orElseGet(() -> fresh(1).getFirst()));
            }
            List<YosysBit> level = bits;
            while (level.size() > MOST_GATE_INPUTS) {
                List<YosysBit> next = new ArrayList<>();
                for (int first = 0; first < level.size(); first += MOST_GATE_INPUTS) {
                    List<YosysBit> chunk = level.subList(first, Math.min(level.size(), first + MOST_GATE_INPUTS));
                    next.add(chunk.size() == 1 ? chunk.getFirst() : reduceOnce(typeId, false, chunk,
                            fresh(1).getFirst()));
                }
                level = next;
            }
            return reduceOnce(typeId, negate, level, into.orElseGet(() -> fresh(1).getFirst()));
        }

        /**
         * {@code bits} compared with the constant of {@code comparison}, its result pin driving {@code into}: unsigned,
         * so «not zero» is {@code A>B} against 0.
         */
        private YosysBit compared(Comparison comparison, List<YosysBit> bits, YosysBit into) {
            List<YosysBit> constant = bits.stream().map(bit -> (YosysBit) new YosysBit.Constant(comparison.bit()))
                    .toList();
            Map<String, Object> parameters = new HashMap<>(blockParameters(bits.size()));
            parameters.put(StandardComponentTypes.SIGNEDNESS, StandardComponentTypes.SIGNEDNESS_UNSIGNED);
            parts.add(new VerilogPart(StandardComponentTypes.COMPARATOR, parameters,
                    VerilogPart.inOrder(Map.entry("A", bits), Map.entry("B", constant),
                    Map.entry(comparison.resultPin(), List.of(into))), ""));
            return into;
        }

        private YosysBit reduceOnce(String typeId, boolean negate, List<YosysBit> bits, YosysBit into) {
            if (bits.size() == 1) {
                gate(StandardComponentTypes.BUFFER, negate, List.of(bits), List.of(into));
            } else {
                gate(typeId, negate, bits.stream().map(List::of).toList(), List.of(into));
            }
            return into;
        }

        // --- multiplexers ---

        /** {@code Y = S ? B : A}: A on D0, B on D1. */
        private boolean mux(int width) {
            if (tooWide(width)) {
                return true;
            }
            parts.add(new VerilogPart(StandardComponentTypes.MUX, muxParameters(width, 2),
                    VerilogPart.inOrder(Map.entry("D0", operand("A", width)), Map.entry("D1", operand("B", width)),
                    Map.entry("S", bits("S")), Map.entry("Y", output())), ""));
            return true;
        }

        /** {@code $bmux}: A holds the 2^s words, S picks one. */
        private boolean bigMux() {
            return addSelectedPart(this::addBigMux);
        }

        private void addBigMux(int width, int selectBits) {
            int inputs = 1 << selectBits;
            Map<String, List<YosysBit>> pins = new HashMap<>();
            List<YosysBit> words = bits("A");
            for (int input = 0; input < inputs; input++) {
                pins.put("D" + input, words.subList(input * width, (input + 1) * width));
            }
            pins.put("S", bits("S"));
            pins.put("Y", output());
            parts.add(new VerilogPart(StandardComponentTypes.MUX, muxParameters(width, inputs), pins, ""));
        }

        /** {@code $demux}: A goes to the word of Y that S picks, the others are 0. */
        private boolean demux() {
            return addSelectedPart(this::addDemux);
        }

        private void addDemux(int width, int selectBits) {
            int outputs = 1 << selectBits;
            Map<String, List<YosysBit>> pins = new HashMap<>();
            pins.put("D", bits("A"));
            pins.put("S", bits("S"));
            List<YosysBit> words = output();
            for (int output = 0; output < outputs; output++) {
                pins.put("Y" + output, words.subList(output * width, (output + 1) * width));
            }
            Map<String, Object> parameters = VerilogPart.inOrder(Map.entry(StandardComponentTypes.WIDTH, width),
                    Map.entry(DEMUX_OUTPUTS, String.valueOf(outputs)));
            parts.add(new VerilogPart(DEMUX, parameters, pins, ""));
        }

        /**
         * What {@code $bmux} and {@code $demux} share: false (not mapped) when S is wider than
         * {@code MOST_SELECT_BITS}, true without a part when the words are too wide, else {@code build} adds the part,
         * given the word width and the select bits.
         */
        private boolean addSelectedPart(SelectorPart build) {
            int width = width("WIDTH");
            int selectBits = width("S_WIDTH");
            if (selectBits > MOST_SELECT_BITS) {
                return false;
            }
            if (!tooWide(width)) {
                build.add(width, selectBits);
            }
            return true;
        }

        private boolean triState() {
            int width = cell.type().equals("$tribuf") ? width("WIDTH") : 1;
            if (tooWide(width)) {
                return true;
            }
            parts.add(new VerilogPart(StandardComponentTypes.TRI_STATE, gateParameters(width, false),
                    VerilogPart.inOrder(Map.entry("in", bits("A")), Map.entry("enable", bits("EN")),
                    Map.entry("out", output())), ""));
            return true;
        }

        // --- arithmetic ---

        /**
         * A comparator's {@code result} pin into Y's first bit (through a NOT when {@code negate}: {@code $ne} is not
         * {@code A=B}, {@code $le} not {@code A>B}); Y's other bits are 0.
         */
        private boolean comparison(String result, boolean negate) {
            int width = Math.max(width("A_WIDTH"), width("B_WIDTH"));
            if (tooWide(width)) {
                return true;
            }
            boolean signed = signed("A") && signed("B");
            List<YosysBit> output = output();
            List<YosysBit> compared = negate ? fresh(1) : List.of(output.getFirst());
            Map<String, Object> parameters = new HashMap<>(blockParameters(width));
            parameters.put(StandardComponentTypes.SIGNEDNESS, signed ? StandardComponentTypes.SIGNEDNESS_SIGNED
                    : StandardComponentTypes.SIGNEDNESS_UNSIGNED);
            parts.add(new VerilogPart(StandardComponentTypes.COMPARATOR, parameters,
                    VerilogPart.inOrder(Map.entry("A", operand("A", width)), Map.entry("B", operand("B", width)),
                    Map.entry(result, compared)), ""));
            if (negate) {
                gate(StandardComponentTypes.BUFFER, true, List.of(compared), List.of(output.getFirst()));
            }
            zeroAbove(output, 1);
            return true;
        }

        /** A two-operand block at the result's width (the low bits of a sum do not depend on the operands' high). */
        private boolean arithmetic(String typeId, String resultPin) {
            int width = outputWidth();
            if (tooWide(width)) {
                return true;
            }
            Map<String, Object> parameters = new HashMap<>(blockParameters(width));
            if (typeId.equals(ArithmeticTypes.MULTIPLIER) && signed("A") && signed("B")) {
                parameters.put(StandardComponentTypes.SIGNEDNESS, StandardComponentTypes.SIGNEDNESS_SIGNED);
            }
            parts.add(new VerilogPart(typeId, parameters,
                    VerilogPart.inOrder(Map.entry("A", operand("A", width)), Map.entry("B", operand("B", width)),
                    Map.entry(resultPin, output())), ""));
            return true;
        }

        /**
         * The shifter at {@code width}: S takes the amount's low bits. An amount with more bits that are not constant
         * 0, or a signed one, may shift otherwise than Yosys says: noted. The result is the shifter's low
         * {@link #outputWidth()} bits; a wider shifter drives the rest into bits nobody reads.
         */
        private boolean shift(String shiftType, int width) {
            if (tooWide(width)) {
                return true;
            }
            int selectBits = selectBitsFor(width);
            List<YosysBit> amount = bits("B");
            List<YosysBit> select = extended(amount, selectBits, false);
            boolean highBitsMatter = amount.stream().skip(selectBits).anyMatch(bit -> !bit.equals(ZERO));
            if (highBitsMatter || signed("B")) {
                note(ImportNote.Kind.DIFFERENT, VerilogNotes.SHIFT_AMOUNT, names.nameOf(output()));
            }
            List<YosysBit> result = new ArrayList<>(output());
            result.addAll(fresh(width - result.size()));
            Map<String, Object> parameters = new HashMap<>(blockParameters(width));
            parameters.put(ArithmeticTypes.SHIFT_TYPE, shiftType);
            parts.add(new VerilogPart(ArithmeticTypes.SHIFTER, parameters,
                    VerilogPart.inOrder(Map.entry("A", operand("A", width)), Map.entry("S", select),
                    Map.entry("Y", result)), ""));
            return true;
        }

        /**
         * A right shift moves the whole operand and Yosys then cuts it to the result: the shifter is as wide as the
         * wider of the two (a shifter cut to the result's width would shift in the wrong bits and, for an
         * arithmetic one, take the sign from the wrong bit).
         */
        private int rightShiftWidth() {
            return Math.max(bits("A").size(), outputWidth());
        }

        /**
         * {@code a[i]} ({@code $shiftx} of one bit): VSim's «Selector de bits» with groups of one bit. It fits when the
         * index has no bits the selector's S pin lacks and cannot be negative; any other {@code $shiftx} (a slice,
         * {@code a[i +: 4]}) is left out, noted. An index past the end reads 0 in the selector, x in Yosys.
         */
        private boolean bitSelect() {
            int inputWidth = bits("A").size();
            int selectBits = selectBitsFor(inputWidth);
            List<YosysBit> index = bits("B");
            boolean indexFits = index.stream().skip(selectBits).allMatch(ZERO::equals)
                    && !(signed("B") && index.size() <= selectBits);
            if (outputWidth() != 1 || inputWidth > WIDEST || !indexFits) {
                return false;
            }
            parts.add(new VerilogPart(WiringTypes.BIT_SELECTOR,
                    VerilogPart.inOrder(Map.entry(WiringTypes.INPUT_WIDTH, inputWidth),
                    Map.entry(WiringTypes.OUTPUT_WIDTH, 1)), VerilogPart.inOrder(Map.entry("in", bits("A")),
                    Map.entry("S", extended(index, selectBits, false)),
                    Map.entry("out", output())), ""));
            return true;
        }

        // --- registers ---

        /** {@code $dff}, {@code $dffe}, {@code $adff}, {@code $adffe}: a Registro of WIDTH bits. */
        private boolean wordRegister() {
            int width = width("WIDTH");
            if (tooWide(width)) {
                return true;
            }
            Optional<Boolean> enable = cell.connections().containsKey("EN")
                    ? Optional.of(polarity("EN_POLARITY")) : Optional.empty();
            Optional<Boolean> reset = cell.connections().containsKey("ARST")
                    ? Optional.of(polarity("ARST_POLARITY")) : Optional.empty();
            String resetValue = reset.isPresent() ? cell.parameterBits("ARST_VALUE") : "";
            register(width, edge(polarity("CLK_POLARITY")), bits("CLK"), bits("D"),
                    new Control(bits("EN"), enable), new Control(bits("ARST"), reset), resetValue);
            return true;
        }

        /** {@code $dlatch}: a Registro open while EN is at its level. */
        private boolean wordLatch() {
            int width = width("WIDTH");
            if (tooWide(width)) {
                return true;
            }
            String level = polarity("EN_POLARITY") ? StandardComponentTypes.TRIGGER_HIGH
                    : StandardComponentTypes.TRIGGER_LOW;
            register(width, level, bits("EN"), bits("D"), Control.NONE, Control.NONE, "");
            return true;
        }

        /** The gate level's flip-flops ({@code $_DFF_P_}, {@code $_DFF_PP0_}, {@code $_DFFE_PP_}) and latches. */
        private boolean gateLevelSequential() {
            Matcher plain = GATE_FLIP_FLOP.matcher(cell.type());
            Matcher withReset = GATE_FLIP_FLOP_WITH_RESET.matcher(cell.type());
            Matcher withEnable = GATE_FLIP_FLOP_WITH_ENABLE.matcher(cell.type());
            Matcher latch = GATE_LATCH.matcher(cell.type());
            if (plain.matches()) {
                register(1, edge(isPositive(plain.group(1))), bits("C"), bits("D"), Control.NONE, Control.NONE, "");
            } else if (withReset.matches()) {
                register(1, edge(isPositive(withReset.group(1))), bits("C"), bits("D"), Control.NONE,
                        new Control(bits("R"), Optional.of(isPositive(withReset.group(2)))), withReset.group(3));
            } else if (withEnable.matches()) {
                register(1, edge(isPositive(withEnable.group(1))), bits("C"), bits("D"),
                        new Control(bits("E"), Optional.of(isPositive(withEnable.group(2)))), Control.NONE, "");
            } else if (latch.matches()) {
                register(1, isPositive(latch.group(1)) ? StandardComponentTypes.TRIGGER_HIGH
                        : StandardComponentTypes.TRIGGER_LOW, bits("E"), bits("D"), Control.NONE, Control.NONE, "");
            } else {
                return false;
            }
            return true;
        }

        /**
         * A Registro labelled with its Verilog name. The enable goes to EN and an asynchronous reset to CLR, each
         * through a NOT when active low. CLR clears, so the bits that reset to 1 are held inverted: a NOT before
         * their D and one after their Q, and the reset reads as 1 outside (see {@link #invertedWhereResetIsOne}).
         */
        private void register(int width, String trigger, List<YosysBit> clock, List<YosysBit> data,
                              Control enable, Control reset, String resetValue) {
            List<YosysBit> stored = bits("Q");
            Map<String, List<YosysBit>> pins = new HashMap<>();
            pins.put("CLK", clock);
            enable.activeHigh().ifPresent(high -> pins.put("EN", activeHigh(enable.bits(), high)));
            if (reset.activeHigh().isPresent()) {
                pins.put("CLR", activeHigh(reset.bits(), reset.activeHigh().get()));
            }
            List<Integer> resetsToOne = resetsToOne(resetValue);
            pins.put("D", invertedWhereResetIsOne(data, resetsToOne, true));
            pins.put("Q", invertedWhereResetIsOne(stored, resetsToOne, false));
            Map<String, Object> parameters = new HashMap<>(blockParameters(width));
            parameters.put(StandardComponentTypes.TRIGGER, trigger);
            parts.add(new VerilogPart(StandardComponentTypes.REGISTER, parameters, pins, names.nameOf(stored)));
        }

        /** The bit numbers (0 is the least significant) an {@code ARST_VALUE} text, most significant first, sets. */
        private List<Integer> resetsToOne(String resetValue) {
            List<Integer> ones = new ArrayList<>();
            for (int bit = 0; bit < resetValue.length(); bit++) {
                if (resetValue.charAt(resetValue.length() - 1 - bit) == ONE) {
                    ones.add(bit);
                }
            }
            return ones;
        }

        /**
         * {@code bits} as the register sees them: the bits at {@code ones} replaced by fresh ones joined to the
         * originals by a NOT, in front of the register for its data ({@code toRegister}), after it for its output.
         * Unchanged when no bit resets to 1.
         */
        private List<YosysBit> invertedWhereResetIsOne(List<YosysBit> bits, List<Integer> ones,
                                                       boolean toRegister) {
            if (ones.isEmpty()) {
                return bits;
            }
            List<YosysBit> original = ones.stream().map(bits::get).toList();
            List<YosysBit> inverted = fresh(ones.size());
            gate(StandardComponentTypes.BUFFER, true, List.of(toRegister ? original : inverted),
                    toRegister ? inverted : original);
            List<YosysBit> seen = new ArrayList<>(bits);
            for (int position = 0; position < ones.size(); position++) {
                seen.set(ones.get(position), inverted.get(position));
            }
            return seen;
        }

        /** {@code bits} as an active-high signal: itself, or through a NOT. */
        private List<YosysBit> activeHigh(List<YosysBit> bits, boolean high) {
            if (high) {
                return bits;
            }
            List<YosysBit> negated = fresh(1);
            gate(StandardComponentTypes.BUFFER, true, List.of(bits), negated);
            return negated;
        }

        // --- bits and parameters ---

        private List<YosysBit> bits(String port) {
            return cell.connections().getOrDefault(port, List.of());
        }

        private List<YosysBit> output() {
            return bits("Y");
        }

        private int outputWidth() {
            return output().size();
        }

        /** Operand {@code port} at {@code width} bits: cut, or extended with its sign when signed, else zeros. */
        private List<YosysBit> operand(String port, int width) {
            return extended(bits(port), width, signed(port));
        }

        private boolean signed(String port) {
            String parameter = port + "_SIGNED";
            return cell.parameters().containsKey(parameter) && cell.parameterNumber(parameter) != 0;
        }

        private boolean polarity(String parameter) {
            return !cell.parameters().containsKey(parameter) || cell.parameterNumber(parameter) != 0;
        }

        private int width(String parameter) {
            return (int) cell.parameterNumber(parameter);
        }

        private boolean tooWide(int width) {
            if (width <= WIDEST) {
                return false;
            }
            note(ImportNote.Kind.UNSUPPORTED, VerilogNotes.TOO_WIDE, cell.type(), String.valueOf(width));
            parts.clear();
            aliases.clear();
            return true;
        }

        /** Bits {@code from} and above of {@code result} are constant 0. */
        private void zeroAbove(List<YosysBit> result, int from) {
            for (int bit = from; bit < result.size(); bit++) {
                alias(result.get(bit), ZERO);
            }
        }

        private void alias(YosysBit copy, YosysBit original) {
            if (copy instanceof YosysBit.Net net) {
                aliases.put(net, original);
            }
        }

        private List<YosysBit> fresh(int count) {
            List<YosysBit> bits = new ArrayList<>();
            for (int bit = 0; bit < count; bit++) {
                bits.add(new YosysBit.Net(nextFreshNet++));
            }
            return bits;
        }

        private void note(ImportNote.Kind kind, String key, String... arguments) {
            notes.add(VerilogNotes.note(kind, module.name(), cell.source(), key, arguments));
        }
    }

    /** A reduction said as a comparison: the comparator's result pin against a constant of {@code bit}s. */
    private record Comparison(String resultPin, char bit) {
    }

    /**
     * The comparison a reduction by {@code typeId} (negated if asked) is: OR is «not zero» ({@code A>0}), its negation
     * ({@code $logic_not}) «is zero» ({@code A=0}), AND «all ones» ({@code A=11…1}); empty for the rest (XOR has no
     * comparison).
     */
    private static Optional<Comparison> comparisonFor(String typeId, boolean negate) {
        if (typeId.equals(StandardComponentTypes.OR)) {
            return Optional.of(negate ? new Comparison("A=B", '0') : new Comparison("A>B", '0'));
        }
        if (typeId.equals(StandardComponentTypes.AND) && !negate) {
            return Optional.of(new Comparison("A=B", ONE));
        }
        return Optional.empty();
    }

    /** An enable or a reset: its bits and whether it is active high; no {@code activeHigh} when the cell has none. */
    private record Control(List<YosysBit> bits, Optional<Boolean> activeHigh) {
        static final Control NONE = new Control(List.of(), Optional.empty());
    }

    /** {@code bits} cut or extended to {@code width}: with copies of the top bit when {@code signed}, else zeros. */
    static List<YosysBit> extended(List<YosysBit> bits, int width, boolean signed) {
        List<YosysBit> result = new ArrayList<>(bits.subList(0, Math.min(width, bits.size())));
        YosysBit filler = signed && !bits.isEmpty() ? bits.getLast() : ZERO;
        while (result.size() < width) {
            result.add(filler);
        }
        return result;
    }

    /** The select bits that number {@code count} things: at least 1 (a shifter or selector always has the pin). */
    private static int selectBitsFor(int count) {
        return Math.max(1, Integer.SIZE - Integer.numberOfLeadingZeros(count - 1));
    }

    private static boolean isPositive(String letter) {
        return letter.equals("P");
    }

    private static String edge(boolean positive) {
        return positive ? StandardParameters.RISING : StandardParameters.FALLING;
    }

    private static Map<String, Object> gateParameters(int width, boolean negate) {
        return VerilogPart.inOrder(Map.entry(StandardComponentTypes.WIDTH, width),
                Map.entry(StandardComponentTypes.NEGATE, negate));
    }

    private static Map<String, Object> blockParameters(int width) {
        return Map.of(StandardComponentTypes.WIDTH, width);
    }

    private static Map<String, Object> muxParameters(int width, int inputs) {
        return VerilogPart.inOrder(Map.entry(StandardComponentTypes.WIDTH, width),
                Map.entry(MUX_INPUTS, String.valueOf(inputs)));
    }

    private static String inputPin(String typeId) {
        return typeId.equals(StandardComponentTypes.BUFFER) ? "in" : "A";
    }

    private static String outputPin(String typeId) {
        return typeId.equals(StandardComponentTypes.BUFFER) ? "out" : "Y";
    }
}
