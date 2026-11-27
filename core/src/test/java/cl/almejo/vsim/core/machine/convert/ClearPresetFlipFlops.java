package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;

/**
 * The registry the conversion tests build and check with. When the real D, JK and T flip-flops have the asynchronous
 * {@code CLR} and {@code PRE} of task T2 (parameter {@value ConvertedCircuit#CLEAR_AND_PRESET}), it is the standard
 * registry. Until T2 is merged it is the standard registry with TEST-ONLY STAND-INS for those three flip-flops: the
 * same pins plus {@code PRE} on the top edge and {@code CLR} on the bottom edge when the parameter is on, active high,
 * {@code CLR} winning, falling edge. Delete the stand-ins once T2 is in.
 */
final class ClearPresetFlipFlops {

    private static final GridSize SIZE = new GridSize(4, 4);
    private static final List<String> KINDS = List.of(FlipFlopKind.D.typeId(), FlipFlopKind.JK.typeId(),
            FlipFlopKind.T.typeId());

    private ClearPresetFlipFlops() {
    }

    /** The standard registry when it has T2's flip-flops, else one with the stand-ins. */
    static ComponentTypeRegistry registry() {
        ComponentTypeRegistry standard = StandardComponentTypes.registry();
        if (realFlipFlopsHaveClearAndPreset()) {
            return standard;
        }
        ComponentTypeRegistry registry = new ComponentTypeRegistry();
        KINDS.forEach(kind -> registry.register(standIn(kind)));
        standard.all().stream().filter(type -> !KINDS.contains(type.id())).forEach(registry::register);
        return registry;
    }

    /** Whether T2 is merged: the standard D flip-flop knows the parameter. */
    static boolean realFlipFlopsHaveClearAndPreset() {
        return StandardComponentTypes.registry().require(FlipFlopKind.D.typeId())
                .parameterNamed(ConvertedCircuit.CLEAR_AND_PRESET).isPresent();
    }

    private static ComponentType standIn(String typeId) {
        List<ParameterSpec> parameters = List.of(ParameterSpec.bool(ConvertedCircuit.CLEAR_AND_PRESET, false),
                ParameterSpec.integer("delay", 1, 1, 1000));
        return ComponentType.parameterized(typeId, ComponentCategory.SEQUENTIAL, parameters,
                values -> shape(typeId, (Boolean) values.get(ConvertedCircuit.CLEAR_AND_PRESET)),
                values -> new StandIn(typeId, shape(typeId, (Boolean) values.get(ConvertedCircuit.CLEAR_AND_PRESET))));
    }

    private static ComponentShape shape(String typeId, boolean clearAndPreset) {
        List<PinSpec> pins = new ArrayList<>();
        if (typeId.equals(FlipFlopKind.JK.typeId())) {
            pins.add(PinSpec.input("j", 0, 1));
            pins.add(PinSpec.input("k", 0, 3));
        } else {
            pins.add(PinSpec.input(typeId.equals(FlipFlopKind.D.typeId()) ? "d" : "t", 0, 2));
        }
        pins.add(PinSpec.input("clock", 2, 4));
        pins.add(PinSpec.output("q", 4, 2));
        pins.add(PinSpec.output("nQ", 4, 3));
        if (clearAndPreset) {
            pins.add(PinSpec.input("PRE", 2, 0));
            pins.add(PinSpec.input("CLR", 1, 4));
        }
        return new ComponentShape(SIZE, pins);
    }

    /** A falling-edge flip-flop of one of the three kinds with asynchronous, active-high CLR and PRE. */
    private static final class StandIn implements Behavior {

        private final String typeId;
        private final List<PinSpec> pins;
        private Value previousClock = Value.HIGH_IMPEDANCE;
        private boolean state;

        StandIn(String typeId, ComponentShape shape) {
            this.typeId = typeId;
            this.pins = shape.pins();
        }

        @Override
        public void initialize(BehaviorContext context) {
            previousClock = context.input(index("clock"));
            drive(context);
        }

        @Override
        public void inputChanged(BehaviorContext context, int pinIndex) {
            Value clock = context.input(index("clock"));
            boolean falling = previousClock.equals(Value.ONE) && clock.equals(Value.ZERO);
            previousClock = clock;
            if (high(context, "CLR")) {
                state = false;
            } else if (high(context, "PRE")) {
                state = true;
            } else if (falling && pins.get(pinIndex).name().equals("clock")) {
                state = next(context);
            }
            drive(context);
        }

        private boolean next(BehaviorContext context) {
            if (typeId.equals(FlipFlopKind.JK.typeId())) {
                boolean set = high(context, "j");
                boolean reset = high(context, "k");
                return set && reset ? !state : set || state && !reset;
            }
            if (typeId.equals(FlipFlopKind.T.typeId())) {
                return state != high(context, "t");
            }
            return high(context, "d");
        }

        private boolean high(BehaviorContext context, String name) {
            int index = index(name);
            return index >= 0 && context.input(index).equals(Value.ONE);
        }

        private int index(String name) {
            for (int index = 0; index < pins.size(); index++) {
                if (pins.get(index).name().equals(name)) {
                    return index;
                }
            }
            return -1;
        }

        private void drive(BehaviorContext context) {
            context.drive(index("q"), Value.of(state), 1);
            context.drive(index("nQ"), Value.of(!state), 1);
        }
    }
}
