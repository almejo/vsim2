package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.value.Value;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A CPU part that is no SM83, for the tests of the buttons: a clock input, instructions of 2 and 3 cycles, and the
 * three things a part needs (its progress, «Mostrar botones» and a painter). {@link #STOPPING} stops for good after
 * two instructions.
 */
public final class TestCpuPart {

    public static final String TYPE = "test-cpu-ui";
    public static final String STOPPING = "test-cpu-ui-stops";
    /** Where the buttons go on its face, in its own pixels. */
    public static final Rectangle2D ROW = new Rectangle2D.Double(20, 20, 100, 24);

    private TestCpuPart() {
    }

    /** The standard types and the two test CPUs. */
    public static ComponentTypeRegistry types() {
        ComponentTypeRegistry types = StandardComponentTypes.registry();
        types.register(type(TYPE, 0));
        types.register(type(STOPPING, 2));
        return types;
    }

    /** Gives {@code painters} the test CPUs' painter. */
    public static PainterRegistry register(PainterRegistry painters) {
        painters.register(TYPE, new Painter());
        painters.register(STOPPING, new Painter());
        return painters;
    }

    public static CpuButtonsPainter painter() {
        return new Painter();
    }

    /** {@code control}'s box, in the part's own pixels. */
    public static Rectangle2D box(CpuButtonsFace.Control control) {
        return CpuButtonsFace.boxOf(ROW, control);
    }

    /** The centre of {@code control}'s box, in the part's own pixels. */
    public static double centreX(CpuButtonsFace.Control control) {
        return CpuButtonsFace.boxOf(ROW, control).getCenterX();
    }

    private static ComponentType type(String id, int stopAfter) {
        return new ComponentType(id, ComponentCategory.DEBUG, new GridSize(18, 8),
                List.of(PinSpec.input("clk", 0, 6)), List.of(CpuButtonsParameter.SHOW_BUTTONS),
                parameters -> new Core(stopAfter));
    }

    /** Fills the body and draws the shared buttons; a lit LED as its state means stopped. */
    private static final class Painter implements CpuButtonsPainter {

        @Override
        public Optional<Rectangle2D> buttonsRow(ComponentType type, Map<String, Object> parameters,
                                                double faceWidth, double faceHeight) {
            return CpuButtonsFace.shown(type.resolveParameters(parameters)) ? Optional.of(ROW) : Optional.empty();
        }

        @Override
        public boolean stopped(VisibleState state) {
            return state instanceof VisibleState.LedState led && led.value().equals(Value.ONE);
        }

        @Override
        public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters,
                          VisibleState state, ColorScheme scheme, CpuButtonsFace.Look look) {
            graphics.setColor(scheme.componentFill());
            graphics.fillRect(0, 0, (int) (type.size().width() * PainterSupport.UNIT),
                    (int) (type.size().height() * PainterSupport.UNIT));
            buttonsRow(type, parameters, 0, 0).ifPresent(row -> CpuButtonsFace.paint(graphics, row, look, scheme));
        }
    }

    private record State(Value clock, int cycle, int instruction, long begun, boolean beganAtLastEdge,
                         boolean stopped) implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return 40;
        }
    }

    private static final class Core implements Behavior {

        private static final int[] LENGTHS = {2, 3};

        private final int stopAfter;
        private State state = new State(Value.ZERO, 0, -1, 0, false, false);

        Core(int stopAfter) {
            this.stopAfter = stopAfter;
        }

        @Override
        public void initialize(BehaviorContext context) {
            state = new State(context.input(0), 0, -1, 0, false, false);
        }

        @Override
        public void inputChanged(BehaviorContext context, int pinIndex) {
            Value clock = context.input(0);
            boolean rose = state.clock().equals(Value.ZERO) && clock.equals(Value.ONE);
            state = new State(clock, state.cycle(), state.instruction(), state.begun(), state.beganAtLastEdge(),
                    state.stopped());
            if (rose) {
                atEdge();
            }
        }

        private void atEdge() {
            boolean over = state.instruction() < 0
                    || state.cycle() >= LENGTHS[state.instruction() % LENGTHS.length];
            if (state.stopped() || over && stopAfter > 0 && state.begun() >= stopAfter) {
                state = new State(state.clock(), state.cycle(), state.instruction(), state.begun(), false, true);
            } else if (over) {
                state = new State(state.clock(), 1, state.instruction() + 1, state.begun() + 1, true, false);
            } else {
                state = new State(state.clock(), state.cycle() + 1, state.instruction(), state.begun(), false, false);
            }
        }

        @Override
        public VisibleState visibleState() {
            return new VisibleState.LedState(state.stopped() ? Value.ONE : Value.ZERO);
        }

        @Override
        public Optional<InstructionProgress> instructionProgress() {
            return Optional.of(new InstructionProgress(state.begun(), state.beganAtLastEdge(), state.stopped()));
        }

        @Override
        public BehaviorState saveState() {
            return state;
        }

        @Override
        public void restoreState(BehaviorState saved) {
            state = (State) saved;
        }
    }
}
