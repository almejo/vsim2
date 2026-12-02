package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.logic.Term;
import cl.almejo.vsim.core.logic.TruthTableSpec;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.LoopSide;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.core.machine.MachineLimits;
import cl.almejo.vsim.core.machine.MachinePin;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Turns a Yosys {@code $fsm} cell (from {@code fsm -expand -norecode -nomap}) into a «Máquina de estados» definition
 * that reads like one drawn in the machine editor (spec §3.3, §7b 3–5, 10):
 * <ul>
 *     <li>one state per {@code STATE_TABLE} code, in code order, named by {@link StateNames}; the initial state is
 *     {@code STATE_RST};</li>
 *     <li>the pins of {@link FsmPins}; the clock edge from {@code CLK_POLARITY}; a non-constant {@code ARST} is the
 *     machine's {@code RST} ({@link FsmImport#resetActiveLow()} when {@code ARST_POLARITY} is 0: the caller puts a
 *     NOT in front), a synchronous reset stays an input like any other;</li>
 *     <li>Moore or Mealy per output: an output that, in every state, has one value on every row leaving it is
 *     written in the states, any other on the arrows (only the outputs at 1 are written: an unwritten output is
 *     0, and so is an undefined one);</li>
 *     <li>one arrow per (source, target, Mealy outputs), its condition from {@link FsmConditions};</li>
 *     <li>the states on a circle in code order, the initial one on the left, then clockwise; a self loop away from
 *     the centre (on top for the initial state, whose left holds the initial mark).</li>
 * </ul>
 */
public final class FsmMachines {

    /** The states got numbered names: nothing in the source named them. Arguments: the machine. */
    public static final String STATE_NAMES_NUMBERED = "verilogImport.note.machineStatesNumbered";
    /** A net called {@code CLK}/{@code RST} became a pin with another name. Arguments: old, new, machine. */
    public static final String RESERVED_NAME_RENAMED = "verilogImport.note.machineReservedName";
    /** Too many inputs to simplify the conditions. Arguments: the machine, its inputs, the limit. */
    public static final String CONDITIONS_NOT_MINIMISED = "verilogImport.note.machineConditionsNotMinimised";

    /** Output bits Yosys leaves undefined ({@code x}) are taken as 0. Arguments: the machine, its outputs. */
    public static final String OUTPUT_UNDEFINED = "verilogImport.note.machineOutputUndefined";

    /**
     * The machine is over VSim's limits (states, inputs, outputs), so it stays a text on the canvas; the user is told
     * to make the JSON without machine extraction. Arguments: the machine's register, the limits.
     */
    public static final String TOO_BIG = "verilogImport.note.machineTooBig";

    /** Every note key of the machines, for the bundles' check. */
    public static final List<String> MESSAGE_KEYS =
            List.of(STATE_NAMES_NUMBERED, RESERVED_NAME_RENAMED, CONDITIONS_NOT_MINIMISED, OUTPUT_UNDEFINED, TOO_BIG);

    /** Diagram units between neighbouring states' centres: a state is 40 wide, a loop or label fits between. */
    private static final double NEIGHBOUR_DISTANCE = 260;
    private static final double SMALLEST_CIRCLE_RADIUS = 120;
    /** Room left of the circle for the initial mark, above it for the loops. */
    private static final double MARGIN = 140;

    private static final String STATE_ID_PREFIX = "s";
    private static final String TRANSITION_ID_PREFIX = "t";
    private static final char ONE = '1';
    private static final char ZERO = '0';

    private FsmMachines() {
    }

    /**
     * The machine of {@code fsm}, a cell of {@code module}, as the definition {@code definitionId} called
     * {@code name}; {@code sourceTexts} are the Verilog sources, for the state names. Empty when the machine is over
     * {@link MachineLimits} (the caller then imports without extraction, noted).
     */
    public static Optional<FsmImport> build(YosysCell fsm, YosysModule module, String definitionId, String name,
                                            List<String> sourceTexts) {
        Objects.requireNonNull(fsm, "fsm");
        Objects.requireNonNull(module, "module");
        FsmTable table = FsmTable.of(fsm);
        FsmPins pins = FsmPins.of(fsm, module);
        if (table.codes().size() > MachineLimits.MAXIMUM_STATES
                || pins.inputNames().size() > MachineLimits.MAXIMUM_INPUTS
                || pins.outputNames().size() > MachineLimits.MAXIMUM_OUTPUTS) {
            return Optional.empty();
        }
        List<ImportNote> notes = new ArrayList<>();
        Optional<List<String>> found = StateNames.find(fsm, sourceTexts, table.stateBits(), table.codes());
        List<String> stateNames = found.orElseGet(() -> StateNames.numbered(table.codes()));
        if (found.isEmpty()) {
            notes.add(note(fsm, module, STATE_NAMES_NUMBERED, name));
        }
        for (FsmPins.Renamed renamed : pins.renamedReserved()) {
            notes.add(note(fsm, module, RESERVED_NAME_RENAMED, renamed.original(), renamed.name(), name));
        }
        if (!FsmConditions.minimises(pins.inputNames().size())) {
            notes.add(note(fsm, module, CONDITIONS_NOT_MINIMISED, name,
                    String.valueOf(pins.inputNames().size()), String.valueOf(TruthTableSpec.MAXIMUM_INPUTS)));
        }
        Builder builder = new Builder(table, pins, stateNames);
        List<String> undefinedOutputs = builder.undefinedOutputs();
        if (!undefinedOutputs.isEmpty()) {
            notes.add(note(fsm, module, OUTPUT_UNDEFINED, name, String.join(", ", undefinedOutputs)));
        }
        StateMachine machine = builder.machine(edge(fsm));
        ComponentDefinition definition = MachineDefinitions.create(definitionId, name).withMachine(machine);
        boolean resetActiveLow = hasAsynchronousReset(fsm) && fsm.parameterNumber("ARST_POLARITY") == 0;
        return Optional.of(new FsmImport(definition, pinBits(fsm, pins), resetActiveLow, notes));
    }

    private static String edge(YosysCell fsm) {
        return fsm.parameterNumber("CLK_POLARITY") == 1 ? StateMachine.EDGE_RISING : StateMachine.EDGE_FALLING;
    }

    private static boolean hasAsynchronousReset(YosysCell fsm) {
        List<YosysBit> reset = fsm.connections().getOrDefault("ARST", List.of());
        return reset.size() == 1 && reset.getFirst() instanceof YosysBit.Net;
    }

    private static Map<String, List<YosysBit>> pinBits(YosysCell fsm, FsmPins pins) {
        Map<String, List<YosysBit>> pinBits = new LinkedHashMap<>();
        for (int pin = 0; pin < pins.inputNames().size(); pin++) {
            pinBits.put(pins.inputNames().get(pin), List.of(pins.inputNets().get(pin)));
        }
        for (int pin = 0; pin < pins.outputNames().size(); pin++) {
            pinBits.put(pins.outputNames().get(pin), List.of(pins.outputBits().get(pin)));
        }
        pinBits.put(MachineLimits.CLOCK, fsm.connections().getOrDefault("CLK", List.of()));
        if (hasAsynchronousReset(fsm)) {
            pinBits.put(MachineLimits.RESET, fsm.connections().get("ARST"));
        }
        return pinBits;
    }

    private static ImportNote note(YosysCell fsm, YosysModule module, String messageKey, String... arguments) {
        return VerilogNotes.note(ImportNote.Kind.APPROXIMATED, module.name(), fsm.source(), messageKey, arguments);
    }

    /** Makes the states and arrows of one machine. */
    private static final class Builder {

        private final FsmTable table;
        private final FsmPins pins;
        private final List<String> stateNames;
        /** The rows that can happen, by source state index, with their cubes. */
        private final List<List<Row>> rowsFrom = new ArrayList<>();
        /** The state indices in code order. */
        private final List<Integer> codeOrder;
        private final List<Boolean> mooreOutputs = new ArrayList<>();

        private record Row(Term cube, int toIndex, String outputs) {
        }

        Builder(FsmTable table, FsmPins pins, List<String> stateNames) {
            this.table = table;
            this.pins = pins;
            this.stateNames = stateNames;
            for (int index = 0; index < table.codes().size(); index++) {
                rowsFrom.add(new ArrayList<>());
            }
            for (FsmTable.Transition transition : table.transitions()) {
                pins.cube(transition.inputs()).ifPresent(cube -> rowsFrom.get(transition.fromIndex())
                        .add(new Row(cube, transition.toIndex(), transition.outputs())));
            }
            List<Integer> indices = new ArrayList<>();
            for (int index = 0; index < table.codes().size(); index++) {
                indices.add(index);
            }
            indices.sort(Comparator.comparing(table.codes()::get));
            codeOrder = List.copyOf(indices);
            for (int output = 0; output < pins.outputNames().size(); output++) {
                mooreOutputs.add(isMoore(output));
            }
        }

        StateMachine machine(String edge) {
            List<MachineState> states = new ArrayList<>();
            List<DiagramPoint> positions = positions();
            for (int place = 0; place < codeOrder.size(); place++) {
                int index = codeOrder.get(place);
                states.add(new MachineState(stateId(index), stateNames.get(index), positions.get(place),
                        stateOutputs(index)));
            }
            Optional<String> initial = table.resetIndex() < table.codes().size()
                    ? Optional.of(stateId(table.resetIndex())) : Optional.empty();
            return new StateMachine(states, transitions(), initial, pins.inputNames().stream().map(MachinePin::named)
                    .toList(), pins.outputNames().stream().map(MachinePin::named).toList(), false, false, edge,
                    List.of(), List.of());
        }

        /** Whether {@code output} has one value on every row leaving each state (an undefined value counts as 0). */
        private boolean isMoore(int output) {
            for (List<Row> rows : rowsFrom) {
                if (rows.stream().map(row -> isOne(row.outputs(), output)).distinct().count() > 1) {
                    return false;
                }
            }
            return true;
        }

        /** The outputs some row that can happen leaves undefined ({@code x}, {@code -}): they are taken as 0. */
        List<String> undefinedOutputs() {
            List<String> undefined = new ArrayList<>();
            for (int output = 0; output < pins.outputNames().size(); output++) {
                int bit = output;
                boolean anyUndefined = rowsFrom.stream().flatMap(List::stream)
                        .anyMatch(row -> row.outputs().charAt(bit) != ONE && row.outputs().charAt(bit) != ZERO);
                if (anyUndefined) {
                    undefined.add(pins.outputNames().get(output));
                }
            }
            return undefined;
        }

        private static boolean isOne(String outputs, int output) {
            return outputs.charAt(output) == ONE;
        }

        private List<OutputAssignment> stateOutputs(int index) {
            List<Row> rows = rowsFrom.get(index);
            List<OutputAssignment> outputs = new ArrayList<>();
            for (int output = 0; output < mooreOutputs.size(); output++) {
                if (mooreOutputs.get(output) && !rows.isEmpty() && isOne(rows.getFirst().outputs(), output)) {
                    outputs.add(new OutputAssignment(pins.outputNames().get(output), true));
                }
            }
            return outputs;
        }

        /** The Mealy outputs at 1 of {@code row}. */
        private List<OutputAssignment> arrowOutputs(Row row) {
            List<OutputAssignment> outputs = new ArrayList<>();
            for (int output = 0; output < mooreOutputs.size(); output++) {
                if (!mooreOutputs.get(output) && isOne(row.outputs(), output)) {
                    outputs.add(new OutputAssignment(pins.outputNames().get(output), true));
                }
            }
            return outputs;
        }

        /** The arrows: per source in code order, per target in code order, one per set of Mealy outputs. */
        private List<MachineTransition> transitions() {
            List<MachineTransition> transitions = new ArrayList<>();
            for (int from : codeOrder) {
                boolean loopPlaced = false;
                for (int to : codeOrder) {
                    Map<List<OutputAssignment>, List<Term>> groups = new LinkedHashMap<>();
                    for (Row row : rowsFrom.get(from)) {
                        if (row.toIndex() == to) {
                            groups.computeIfAbsent(arrowOutputs(row), outputs -> new ArrayList<>()).add(row.cube());
                        }
                    }
                    for (Map.Entry<List<OutputAssignment>, List<Term>> group : groups.entrySet()) {
                        Optional<LoopSide> loopSide = from == to && !loopPlaced ? Optional.of(loopSide(from))
                                : Optional.empty();
                        loopPlaced |= from == to;
                        transitions.add(new MachineTransition(TRANSITION_ID_PREFIX + transitions.size(),
                                stateId(from), stateId(to), FsmConditions.text(group.getValue(), pins.inputNames()),
                                group.getKey(), loopSide));
                    }
                }
            }
            return transitions;
        }

        /** The id of the state at {@code index} of the table: numbered in code order, like its place. */
        private String stateId(int index) {
            return STATE_ID_PREFIX + codeOrder.indexOf(index);
        }

        /** The place of each state in code order: on a circle, the initial state on the left, then clockwise. */
        private List<DiagramPoint> positions() {
            int count = codeOrder.size();
            double radius = count < 2 ? 0
                    : Math.max(SMALLEST_CIRCLE_RADIUS, NEIGHBOUR_DISTANCE / 2 / Math.sin(Math.PI / count));
            List<DiagramPoint> positions = new ArrayList<>();
            for (int place = 0; place < count; place++) {
                double angle = angle(place);
                positions.add(new DiagramPoint(Math.round(MARGIN + radius + radius * Math.cos(angle)),
                        Math.round(MARGIN + radius + radius * Math.sin(angle))));
            }
            return positions;
        }

        /**
         * Where on the circle the state at {@code place} (in code order) is: the initial state at π (the left), the
         * next ones clockwise on the screen (y grows downwards).
         */
        private double angle(int place) {
            int initialPlace = Math.max(0, codeOrder.indexOf(table.resetIndex()));
            return Math.PI + 2 * Math.PI * (place - initialPlace) / codeOrder.size();
        }

        /** The side of a state's first self loop: away from the circle's centre, on top for the initial state. */
        private LoopSide loopSide(int index) {
            if (index == table.resetIndex() || codeOrder.size() < 2) {
                return LoopSide.TOP;
            }
            double angle = angle(codeOrder.indexOf(index));
            double outwardX = Math.cos(angle);
            double outwardY = Math.sin(angle);
            if (Math.abs(outwardX) > Math.abs(outwardY)) {
                return outwardX > 0 ? LoopSide.RIGHT : LoopSide.LEFT;
            }
            return outwardY > 0 ? LoopSide.BOTTOM : LoopSide.TOP;
        }
    }
}
