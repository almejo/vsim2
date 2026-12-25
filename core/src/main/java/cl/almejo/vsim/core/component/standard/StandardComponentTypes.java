package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentPreset;
import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ParameterProblem;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.tunnel.TunnelKind;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.IntStream;

/** The built-in components, with VSim's geometry converted to grid units. */
public final class StandardComponentTypes {

    /** «AND»; with «Negar salida» it is the NAND. */
    public static final String AND = "and";
    /** «OR»; with «Negar salida» it is the NOR. */
    public static final String OR = "or";
    /** «XOR» (odd parity with more than two inputs); with «Negar salida» it is the XNOR. */
    public static final String XOR = "xor";
    /** The controlled inverter preset: a {@link #TRI_STATE} with «Negar salida». Never a type id. */
    public static final String INVERTER_CONTROLLED_PRESET = "inverter-controlled";
    /** «Buffer»: one input copied to the output; with «Negar salida» it is the NOT. */
    public static final String BUFFER = "buffer";
    /** The NAND preset ({@link #presets()}): an {@link #AND} with «Negar salida». Never a type id. */
    public static final String NAND_PRESET = "nand";
    /** The NOR preset: an {@link #OR} with «Negar salida». Never a type id. */
    public static final String NOR_PRESET = "nor";
    /** The XNOR preset: an {@link #XOR} with «Negar salida». Never a type id. */
    public static final String XNOR_PRESET = "xnor";
    /** The NOT preset: a {@link #BUFFER} with «Negar salida». Never a type id. */
    public static final String NOT_PRESET = "not";
    /** «Entradas» of a gate (2..8); the output pin index equals it. */
    public static final String GATE_INPUTS = "inputs";
    /** «Negar salida» of a gate or the Buffer. */
    public static final String NEGATE = "negate";
    public static final String FLIP_FLOP_DATA = "flip-flop-data";
    /**
     * «Mostrar Q̅» of the D flip-flop: when off it has only D, Q and the clock. On for a new part; off for every D
     * flip-flop of a file older than format 5 ({@code FlipFlopNotOutputMigration}), whose Q wire may pass over Q̅.
     */
    public static final String SHOW_INVERTED = "showInverted";
    /**
     * «CLR y PRE» of the clocked flip-flops (D, JK, T, SR): when on, two asynchronous inputs are appended as the last
     * pins, CLR (bottom edge) and PRE (top edge). Off by default and absent from older files, which keep their pins.
     */
    public static final String CLEAR_AND_PRESET = "clearAndPreset";
    public static final String TRI_STATE = "tri-state";
    public static final String CLOCK = "clock";
    public static final String SWITCH = "switch";
    /** «Pulsador»: a one-bit input that gives 1 only while the mouse button is held on it. */
    public static final String PUSH_BUTTON = "push-button";
    public static final String CONSTANT = "constant";
    /** The width a Constante's raw parameters mean when they leave it out (its check runs on raw values). */
    private static final int CONSTANT_RAW_WIDTH = 4;
    public static final String LED = "led";
    /** «Matriz LED»: a grid of one-bit LEDs, by rows or scanned. */
    public static final String LED_MATRIX = "led-matrix";
    public static final String PIXEL_SCREEN = "pixel-screen";
    public static final String GAME_PAD = "game-pad";
    /** «Núcleo Game Boy (SM83)»: the Game Boy's processor core, in «Computadoras ▸ Game Boy». */
    public static final String GAME_BOY_CORE = "game-boy-core";
    /** «CPU RISC-V (RV32IMAC)», see {@link RiscvCoreTypes}. */
    public static final String RISCV_CORE = "riscv-core";
    /** «Video Game Boy»: the Game Boy's video (the DMG's PPU) with its VRAM, OAM and sprite DMA. */
    public static final String GAME_BOY_VIDEO = "game-boy-video";
    /** «Sistema Game Boy»: the timer, the interrupt flags, the joypad and FF50, in «Computadoras ▸ Game Boy». */
    public static final String GAME_BOY_SYSTEM = "game-boy-system";
    /** «DMG-CPU», the Game Boy's whole chip in one part (see {@link DmgCpuTypes}). */
    public static final String DMG_CPU = "dmg-cpu";
    /** «Cartucho Game Boy» (see {@link GameBoyCartridgeTypes}). */
    public static final String GAME_BOY_CARTRIDGE = "game-boy-cartridge";
    /** The «Sonido Game Boy»: the sound chip on the same bus. */
    public static final String GAME_BOY_SOUND = "game-boy-sound";
    /** «CPU 6502 (W65C02S)» ({@link Cpu6502Types}). */
    public static final String CPU_6502 = "cpu-6502";
    public static final String SEVEN_SEGMENTS_DISPLAY = "seven-segments-display";
    public static final String SEVEN_SEGMENTS_DISPLAY_DOUBLE = "seven-segments-display-double";
    /** «Terminal»: a text screen. */
    public static final String TERMINAL = "terminal";
    /** «Teclado»: a queue of bytes typed from the PC keyboard. */
    public static final String KEYBOARD = "keyboard";
    /** «UART 16550»: the standard serial port, with a screen and a keyboard inside it or TX and RX pins. */
    public static final String UART_16550 = "uart-16550";
    public static final String TIME_DIAGRAM = "time-diagram";
    public static final String INPUT_PIN = InterfacePins.INPUT_PIN;
    public static final String OUTPUT_PIN = InterfacePins.OUTPUT_PIN;
    public static final String BUS_SPLITTER = "bus-splitter";
    public static final String BUS_JOINER = "bus-joiner";
    public static final String ADDER = "adder";
    public static final String ALU = "alu";
    public static final String COMPARATOR = "comparator";
    /**
     * The comparator's «Números» parameter: {@link #SIGNEDNESS_UNSIGNED} («Sin signo») or {@link #SIGNEDNESS_SIGNED}
     * («Con signo»). Not to be confused with the «Mostrar como» format {@link ConstantValue#SIGNED}.
     */
    public static final String SIGNEDNESS = "signedness";
    public static final String SIGNEDNESS_UNSIGNED = "unsigned";
    public static final String SIGNEDNESS_SIGNED = "signed";
    public static final String MUX = "mux";
    public static final String DECODER = "decoder";
    public static final String REGISTER = "register";
    /** The register's «Disparo»: an edge ({@code falling}, {@code rising}) or a latch level. */
    public static final String TRIGGER = "trigger";
    /** «Disparo: Nivel alto»: a latch, open while CLK is 1. */
    public static final String TRIGGER_HIGH = "high";
    /** «Disparo: Nivel bajo»: a latch, open while CLK is 0. */
    public static final String TRIGGER_LOW = "low";
    private static final ParameterSpec TRIGGER_PARAMETER = ParameterSpec.choice(TRIGGER, StandardParameters.FALLING,
            List.of(StandardParameters.FALLING, StandardParameters.RISING, TRIGGER_HIGH, TRIGGER_LOW));
    public static final String COUNTER = "counter";
    /** «RAM» (see {@link MemoryTypes}). */
    public static final String RAM = "ram";
    /** «ROM» (see {@link MemoryTypes}). */
    public static final String ROM = "rom";
    /** «Túnel (entrada)»: gives its wire's signal a name (see {@link Tunnels}). */
    public static final String TUNNEL_ENTRANCE = "tunnel-in";
    /** «Túnel (salida)»: puts the signal of its name on its wire. */
    public static final String TUNNEL_EXIT = "tunnel-out";
    /** The name id of either tunnel with «Sin dirección» ({@link #nameId}): it has its own name and description. */
    public static final String TUNNEL_UNDIRECTED = "tunnel-undirected";
    /** The name of a 7-segment display's bus input. */
    public static final String DISPLAY_BUS_PIN = "bus";
    /** The parameter that sets a bus component's width in bits. */
    public static final String WIDTH = "width";
    /**
     * The groups of bits of a «Separador de bus» / «Unión de bus» ({@link BitGroups} text, {@code ""} = one bit per
     * pin), edited through «Bits por pin» and the «Grupos» window rather than as a field.
     */
    public static final String GROUPS = "groups";
    /** A Switch's «Valor»: what it drives; a click on the switch changes it (see {@link SwitchValues}). */
    public static final String VALUE = "value";

    private static final GridSize GATE_SIZE = new GridSize(4, 4);
    /** The gate body's width; its height grows from 4 to 6 and 8 with the inputs. */
    private static final int GATE_WIDTH_IN_UNITS = 4;
    /** «Retardo» of gates and blocks: simulation units from an input change to the outputs. */
    static final ParameterSpec DELAY = ParameterSpec.integer("delay", 1, 1, 1_000_000);
    /** «Entradas» of AND/OR/XOR: 2..8 (more inputs, use buses). */
    public static final ParameterSpec GATE_INPUTS_SPEC = ParameterSpec.integer(GATE_INPUTS, 2, 2, 8);
    /** «Ancho (bits)» of a gate or the Buffer: 1..32 like the blocks, but 1 by default (gates are 1-bit). */
    public static final ParameterSpec GATE_WIDTH = ParameterSpec.integer(WIDTH, 1, 1, 32);
    /** «Negar salida»: the bubble on the output (NAND, NOR, XNOR, NOT). */
    public static final ParameterSpec NEGATE_SPEC = ParameterSpec.bool(NEGATE, false);
    /** «CLR y PRE» of the clocked flip-flops, off for a new part and for every file that does not say. */
    static final ParameterSpec CLEAR_AND_PRESET_SPEC = ParameterSpec.bool(CLEAR_AND_PRESET, false);
    /** «Mostrar Q̅» of the D flip-flop, on for a new part. */
    private static final ParameterSpec SHOW_INVERTED_SPEC = ParameterSpec.bool(SHOW_INVERTED, true);
    /**
     * The input rows of a gate by number of inputs (index = inputs). 2..4 keep VSim's rows, so old circuits keep their
     * wires; from 6 the type is taller and even counts skip the middle row, so the output stays centred.
     */
    private static final List<List<Integer>> GATE_INPUT_ROWS = List.of(List.of(), List.of(),
            List.of(0, 4),
            List.of(0, 2, 4),
            List.of(0, 1, 2, 3),
            List.of(0, 1, 2, 3, 4),
            List.of(0, 1, 2, 4, 5, 6),
            List.of(0, 1, 2, 3, 4, 5, 6),
            List.of(0, 1, 2, 3, 5, 6, 7, 8));
    private static final List<ComponentPreset> PRESETS = List.of(
            new ComponentPreset(NAND_PRESET, AND, Map.of(NEGATE, true)),
            new ComponentPreset(NOR_PRESET, OR, Map.of(NEGATE, true)),
            new ComponentPreset(XNOR_PRESET, XOR, Map.of(NEGATE, true)),
            new ComponentPreset(NOT_PRESET, BUFFER, Map.of(NEGATE, true)),
            new ComponentPreset(INVERTER_CONTROLLED_PRESET, TRI_STATE, Map.of(NEGATE, true)));
    /** A register shows its binary value in one line up to 16 bits and in two lines of 16 above. */
    public static final int REGISTER_ONE_LINE_BITS = 16;
    private static final int BUS_DEFAULT_WIDTH = 8;
    private static final ParameterSpec BUS_WIDTH = ParameterSpec.integer(WIDTH, BUS_DEFAULT_WIDTH, 2, 32);
    /** The groups of a bus part: hidden (Propiedades shows «Bits por pin» instead), short, and the layout reads it. */
    private static final ParameterSpec BUS_GROUPS = ParameterSpec.text(GROUPS, "", BitGroups::normalize)
            .asHidden().asShapeKey();
    /** The rows between two pins of a bus part with a pin of several bits, so two thick leads never touch. */
    public static final int GROUPED_PIN_SPACING = 2;
    /** How many characters of a grouped pin's label fit in one unit of its lead (the painter's small font). */
    public static final int GROUP_LABEL_CHARACTERS_PER_UNIT = 2;
    /**
     * Tunnels only join nets: the flattener leaves them out, so this behaviour never runs; it exists because every
     * type has one.
     */
    private static final Behavior TUNNEL_BEHAVIOR = (context, pinIndex) -> {
    };

    private StandardComponentTypes() {
    }

    public static ComponentTypeRegistry registry() {
        ComponentTypeRegistry registry = new ComponentTypeRegistry();
        registerAll(registry);
        return registry;
    }

    // A flat list of registrations in the order the catalogue shows them: it reads worse split in pieces.
    @SuppressWarnings("PMD.MethodBodyAtMostFiftyLines")
    public static void registerAll(ComponentTypeRegistry registry) {
        for (LogicOperation operation : LogicOperation.values()) {
            registry.register(logicGate(operation));
        }
        registry.register(ComponentType.parameterized(BUFFER, ComponentCategory.GATES,
                List.of(GATE_WIDTH, NEGATE_SPEC, DELAY),
                parameters -> bufferShape((Integer) parameters.get(WIDTH)),
                parameters -> new BufferBehavior((Boolean) parameters.get(NEGATE), (Integer) parameters.get("delay"))));
        registry.register(ComponentType.parameterized(FLIP_FLOP_DATA, ComponentCategory.SEQUENTIAL,
                List.of(SHOW_INVERTED_SPEC, CLEAR_AND_PRESET_SPEC, DELAY),
                parameters -> dataFlipFlopShape((Boolean) parameters.get(SHOW_INVERTED),
                        (Boolean) parameters.get(CLEAR_AND_PRESET)),
                parameters -> new FlipFlopDataBehavior((Integer) parameters.get("delay"),
                        (Boolean) parameters.get(SHOW_INVERTED), (Boolean) parameters.get(CLEAR_AND_PRESET))));
        SequentialTypes.register(registry);
        registry.register(ComponentType.parameterized(TRI_STATE, ComponentCategory.GATES,
                List.of(GATE_WIDTH, NEGATE_SPEC, DELAY),
                parameters -> triStateShape((Integer) parameters.get(WIDTH)),
                parameters -> new TriStateBehavior((Integer) parameters.get(WIDTH), (Boolean) parameters.get(NEGATE),
                        (Integer) parameters.get("delay"))));
        registry.register(new ComponentType(CLOCK, ComponentCategory.INPUT_OUTPUT, new GridSize(2, 2),
                List.of(PinSpec.output("out", 2, 2)),
                List.of(ParameterSpec.integer("time-up", 1000, 1, 1_000_000_000),
                        ParameterSpec.integer("time-down", 1000, 1, 1_000_000_000)),
                parameters ->
                new ClockBehavior((Integer) parameters.get("time-up"), (Integer) parameters.get("time-down"))));
        registry.register(ComponentType.parameterized(SWITCH, ComponentCategory.INPUT_OUTPUT,
                List.of(ParameterSpec.integer(WIDTH, 1, MultiBitLayout.MINIMUM_WIDTH, MultiBitLayout.MAXIMUM_WIDTH),
                        MultiBitLayout.sideParameter(MultiBitLayout.RIGHT),
                        // «Números» only says how «Valor» is read and shown: the behaviour never reads it
                        ParameterSpec.choice(SIGNEDNESS, SIGNEDNESS_UNSIGNED,
                                List.of(SIGNEDNESS_UNSIGNED, SIGNEDNESS_SIGNED)).asDisplayOnly(),
                        ParameterSpec.text(VALUE, "1", SwitchBehavior::normalizeValue).asLiveValue()),
                parameters ->
                switchShape((Integer) parameters.get(WIDTH), (String) parameters.get(MultiBitLayout.SIDE)),
                StandardComponentTypes::checkSwitch,
                parameters -> new SwitchBehavior(SwitchBehavior.parseNumber((String) parameters.get(VALUE),
                        (Integer) parameters.get(WIDTH)))));
        // the one-bit Switch's box and pin, so it lines up with a switch and rotates as one: a 1-unit grip on the
        // left, the 2 x 2 cap area, and the lead to the pin
        registry.register(new ComponentType(PUSH_BUTTON, ComponentCategory.INPUT_OUTPUT, new GridSize(4, 2),
                List.of(PinSpec.output("out", 4, 1)), List.of(), parameters -> new PushButtonBehavior()));
        registry.register(ComponentType.parameterized(CONSTANT, ComponentCategory.INPUT_OUTPUT,
                List.of(ParameterSpec.integer(WIDTH, 8, 1, ConstantValue.MAXIMUM_WIDTH),
                        ParameterSpec.text("value", "0", ConstantValue::normalize),
                        ConstantValue.READING_FORMAT_PARAMETER, ConstantValue.READING_FRACTION_PARAMETER),
                parameters -> constantShape((Integer) parameters.get(WIDTH), (String) parameters.get("format"),
                        (Integer) parameters.get(ConstantValue.FRACTION)),
                StandardComponentTypes::checkConstant,
                StandardComponentTypes::constantBehavior));
        registry.register(ComponentType.parameterized(LED, ComponentCategory.INPUT_OUTPUT,
                List.of(ParameterSpec.integer(WIDTH, 1, MultiBitLayout.MINIMUM_WIDTH, MultiBitLayout.MAXIMUM_WIDTH),
                        MultiBitLayout.sideParameter(MultiBitLayout.LEFT),
                        ParameterSpec.color("color", "red",
                                List.of("red", "green", "yellow", "blue", "orange", "white", "purple", "cyan"))),
                parameters -> ledShape((Integer) parameters.get(WIDTH), (String) parameters.get(MultiBitLayout.SIDE)),
                parameters -> new LedBehavior()));
        LedMatrixTypes.register(registry);
        PixelScreenTypes.register(registry);
        registry.register(sevenSegments(SEVEN_SEGMENTS_DISPLAY, 4));
        registry.register(sevenSegments(SEVEN_SEGMENTS_DISPLAY_DOUBLE, 8));
        TerminalTypes.register(registry);
        BreakpointTypes.register(registry);
        KeyboardTypes.register(registry);
        UartTypes.register(registry);
        GamePadTypes.register(registry);
        DmgCpuTypes.register(registry);
        GameBoyCoreTypes.register(registry);
        GameBoyVideoTypes.register(registry);
        GameBoySystemTypes.register(registry);
        GameBoyCartridgeTypes.register(registry);
        GameBoySoundTypes.register(registry);
        Cpu6502Types.register(registry);
        RiscvCoreTypes.register(registry);
        List<PinSpec> diagramPins = new ArrayList<>();
        for (int index = 0; index < 4; index++) {
            diagramPins.add(PinSpec.input("in" + index, 0, index * 2));
        }
        registry.register(new ComponentType(TIME_DIAGRAM, ComponentCategory.DEBUG, new GridSize(4, 6),
                diagramPins,
                List.of(ParameterSpec.integer("sample-interval", 150, 1, 1_000_000),
                        ParameterSpec.integer("history", 200, 10, 10_000)),
                parameters -> new TimeDiagramBehavior(4, (Integer) parameters.get("sample-interval"),
                        (Integer) parameters.get("history"))));
        registry.register(ComponentType.parameterized(INPUT_PIN, ComponentCategory.INPUT_OUTPUT,
                List.of(ParameterSpec.choice("value", "0", List.of("1", "0", "Z")), InterfacePins.WIDTH_PARAMETER,
                        ConstantValue.FORMAT_PARAMETER, ConstantValue.FRACTION_PARAMETER),
                parameters -> new ComponentShape(new GridSize(2, 2),
                        List.of(PinSpec.output("pin", 2, 1, (Integer) parameters.get(InterfacePins.WIDTH)))),
                parameters -> new SwitchBehavior(SwitchBehavior.parse((String) parameters.get("value"),
                        (Integer) parameters.get(InterfacePins.WIDTH)))));
        registry.register(ComponentType.parameterized(OUTPUT_PIN, ComponentCategory.INPUT_OUTPUT,
                List.of(InterfacePins.WIDTH_PARAMETER, ConstantValue.FORMAT_PARAMETER,
                        ConstantValue.FRACTION_PARAMETER),
                parameters -> new ComponentShape(new GridSize(2, 2),
                        List.of(PinSpec.input("pin", 0, 1, (Integer) parameters.get(InterfacePins.WIDTH)))),
                parameters -> newValueProbe()));
        registry.register(ComponentType.parameterized(BUS_SPLITTER, ComponentCategory.WIRING,
                List.of(BUS_WIDTH, BUS_GROUPS),
                parameters -> busShape(bitGroupsOf(parameters), false),
                StandardComponentTypes::checkBusGroups,
                parameters -> new BusSplitterBehavior(bitGroupsOf(parameters))));
        registry.register(ComponentType.parameterized(BUS_JOINER, ComponentCategory.WIRING,
                List.of(BUS_WIDTH, BUS_GROUPS),
                parameters -> busShape(bitGroupsOf(parameters), true),
                StandardComponentTypes::checkBusGroups,
                parameters -> new BusJoinerBehavior(bitGroupsOf(parameters))));
        for (TunnelKind kind : TunnelKind.values()) {
            registry.register(ComponentType.parameterized(kind.typeId(), ComponentCategory.WIRING,
                    Tunnels.parameters(kind), parameters -> Tunnels.shape(kind, parameters),
                    parameters -> TUNNEL_BEHAVIOR));
        }
        registerBlocks(registry);
        MemoryTypes.register(registry);
        ArithmeticTypes.register(registry);
        PlexerTypes.register(registry);
        WiringTypes.register(registry);
    }

    /**
     * The block parts (adder to counter, M7): N-bit parts with «Ancho (bits)» ({@link BlockSignals#WIDTH}) and
     * «Retardo»; data in on the left, results out on the right, control on the top and bottom edges. Their size never
     * depends on the width.
     */
    private static void registerBlocks(ComponentTypeRegistry registry) {
        registry.register(ComponentType.parameterized(ADDER, ComponentCategory.ARITHMETIC,
                List.of(BlockSignals.WIDTH, DELAY),
                parameters -> adderShape((Integer) parameters.get(WIDTH)),
                parameters -> new AdderBehavior((Integer) parameters.get(WIDTH), (Integer) parameters.get("delay"))));
        registry.register(ComponentType.parameterized(COMPARATOR, ComponentCategory.ARITHMETIC,
                List.of(BlockSignals.WIDTH, ParameterSpec.choice(SIGNEDNESS, SIGNEDNESS_UNSIGNED,
                        List.of(SIGNEDNESS_UNSIGNED, SIGNEDNESS_SIGNED)), DELAY),
                parameters -> comparatorShape((Integer) parameters.get(WIDTH)),
                parameters -> new ComparatorBehavior(SIGNEDNESS_SIGNED.equals(parameters.get(SIGNEDNESS)),
                        (Integer) parameters.get("delay"))));
        registry.register(ComponentType.parameterized(ALU, ComponentCategory.ARITHMETIC,
                List.of(BlockSignals.WIDTH, DELAY),
                parameters -> aluShape((Integer) parameters.get(WIDTH)),
                parameters -> new AluBehavior((Integer) parameters.get(WIDTH), (Integer) parameters.get("delay"))));
        registry.register(ComponentType.parameterized(REGISTER, ComponentCategory.SEQUENTIAL,
                List.of(BlockSignals.WIDTH, DELAY, ConstantValue.FORMAT_PARAMETER, ConstantValue.FRACTION_PARAMETER,
                        TRIGGER_PARAMETER),
                parameters -> registerShape((Integer) parameters.get(WIDTH)),
                parameters -> new RegisterBehavior((Integer) parameters.get(WIDTH),
                        (Integer) parameters.get("delay"), String.valueOf(parameters.get(TRIGGER)))));
        registry.register(ComponentType.parameterized(COUNTER, ComponentCategory.SEQUENTIAL,
                List.of(BlockSignals.WIDTH, DELAY, ConstantValue.FORMAT_PARAMETER, ConstantValue.FRACTION_PARAMETER),
                parameters -> counterShape((Integer) parameters.get(WIDTH)),
                parameters -> new CounterBehavior((Integer) parameters.get(WIDTH),
                        (Integer) parameters.get("delay"))));
    }

    /** A 4 x 8 block: A[N] at (0, 3), B[N] at (0, 5), Cin at (2, 0), S[N] at (4, 4), Cout at (2, 8). */
    private static ComponentShape adderShape(int width) {
        return new ComponentShape(new GridSize(4, 8), List.of(
                PinSpec.input("A", 0, 3, width),
                PinSpec.input("B", 0, 5, width),
                PinSpec.input("Cin", 2, 0),
                PinSpec.output("S", 4, 4, width),
                PinSpec.output("Cout", 2, 8)));
    }

    /**
     * A 6 x 10 chevron: A[N] at (0, 2) and B[N] at (0, 8), clear of the notch; OP[3] at (3, 10) on the bottom; Y[N], Z,
     * N, C, V at (6, 3..7), on the short right edge.
     */
    private static ComponentShape aluShape(int width) {
        return new ComponentShape(new GridSize(6, 10), List.of(
                PinSpec.input("A", 0, 2, width),
                PinSpec.input("B", 0, 8, width),
                PinSpec.input("OP", 3, 10, 3),
                PinSpec.output("Y", 6, 3, width),
                PinSpec.output("Z", 6, 4),
                PinSpec.output("N", 6, 5),
                PinSpec.output("C", 6, 6),
                PinSpec.output("V", 6, 7)));
    }

    /** An 8 x 8 box: A[N] at (0, 2), B[N] at (0, 6); A&lt;B, A=B, A&gt;B at (8, 2), (8, 4), (8, 6). */
    private static ComponentShape comparatorShape(int width) {
        return new ComponentShape(new GridSize(8, 8), List.of(
                PinSpec.input("A", 0, 2, width),
                PinSpec.input("B", 0, 6, width),
                PinSpec.output("A<B", 8, 2),
                PinSpec.output("A=B", 8, 4),
                PinSpec.output("A>B", 8, 6)));
    }

    /**
     * A thin register (format 5): 12 x 4, or 12 x 5 over {@value #REGISTER_ONE_LINE_BITS} bits so its binary value
     * fits in two lines. D[N] at (0, 2), Q[N] at (12, 2), EN, CLR and CLK on the bottom edge at x = 6, 8, 10. Its size
     * depends on the width only (not on «Mostrar como»). Files of format 4 and older had it 12 x 7
     * ({@code RegisterShapeMigration} adds wires from the moved pins to where they were).
     */
    private static ComponentShape registerShape(int width) {
        int height = registerHeight(width);
        return new ComponentShape(new GridSize(12, height), List.of(
                PinSpec.input("D", 0, 2, width),
                PinSpec.input("EN", 6, height),
                PinSpec.input("CLR", 8, height),
                PinSpec.input("CLK", 10, height),
                PinSpec.output("Q", 12, 2, width)));
    }

    /** The register's height at {@code width} bits: 4, or 5 when its binary value takes two lines. */
    public static int registerHeight(int width) {
        return width > REGISTER_ONE_LINE_BITS ? 5 : 4;
    }

    /** The counter's 12 x 7 box (the register's before format 5) with LD at (4, 7) and C at (12, 5) on the right. */
    private static ComponentShape counterShape(int width) {
        return new ComponentShape(new GridSize(12, 7), List.of(
                PinSpec.input("D", 0, 2, width),
                PinSpec.input("LD", 4, 7),
                PinSpec.input("EN", 6, 7),
                PinSpec.input("CLR", 8, 7),
                PinSpec.input("CLK", 10, 7),
                PinSpec.output("Q", 12, 2, width),
                PinSpec.output("C", 12, 5)));
    }

    /** One bit is today's pill with its pin on the right; more bits are the rows of {@link MultiBitLayout}. */
    private static ComponentShape switchShape(int width, String side) {
        if (width == 1) {
            return new ComponentShape(new GridSize(4, 2), List.of(PinSpec.output("out", 4, 1)));
        }
        return MultiBitLayout.shape(width, side, "out", PinDirection.OUTPUT);
    }

    /** One bit is today's round light with its pin below; more bits are the rows of {@link MultiBitLayout}. */
    private static ConstantBehavior constantBehavior(Map<String, Object> parameters) {
        int width = (Integer) parameters.get(WIDTH);
        return new ConstantBehavior(Value.of(width, ConstantValue.bitsOf((String) parameters.get("value"),
                width, (String) parameters.get(ConstantValue.FORMAT),
                (Integer) parameters.get(ConstantValue.FRACTION)).orElseThrow()));
    }

    private static ComponentShape ledShape(int width, String side) {
        if (width == 1) {
            return new ComponentShape(new GridSize(2, 3), List.of(PinSpec.input("in", 1, 3)));
        }
        return MultiBitLayout.shape(width, side, "in", PinDirection.INPUT);
    }

    /**
     * The value must be a number that fits the width, negative only with «Con signo» (and more than one bit);
     * {@code Z} only exists for one bit.
     */
    private static Optional<ParameterProblem> checkSwitch(Map<String, Object> raw) {
        Object rawWidth = raw == null ? null : raw.get(WIDTH);
        int width;
        try {
            width = rawWidth == null ? 1 : rawWidth instanceof Number number ? number.intValue()
                    : Integer.parseInt(rawWidth.toString().trim());
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
        if (width < MultiBitLayout.MINIMUM_WIDTH || width > MultiBitLayout.MAXIMUM_WIDTH) {
            return Optional.empty();
        }
        Object rawValue = raw == null ? null : raw.get(VALUE);
        String text = rawValue == null ? "1" : rawValue.toString().strip();
        if (SwitchBehavior.isHighImpedanceText(text)) {
            return width == 1 ? Optional.empty() : Optional.of(new ParameterProblem(VALUE, "switch.noZ", List.of()));
        }
        boolean negativeAllowed = width > 1 && SIGNEDNESS_SIGNED.equals(raw.get(SIGNEDNESS));
        if (!ConstantValue.isValidText(text) || text.startsWith("-") && !negativeAllowed) {
            return Optional.of(new ParameterProblem(VALUE, "constant.invalidValue", List.of()));
        }
        if (!ConstantValue.fitsText(text, width)) {
            return Optional.of(new ParameterProblem(VALUE, "constant.doesNotFit", List.of(width)));
        }
        return Optional.empty();
    }

    /**
     * The box of a constant: height 2, as wide as its longest possible text needs (so the shape never depends on the
     * value), the bus pin on the right edge, in the middle.
     */
    private static ComponentShape constantShape(int width, String format, int fractionBits) {
        // About one grid unit per character (a bold 9 px digit is under 8 px wide), plus room for margins and the lead.
        int boxWidth = Math.max(4, ConstantValue.longestDisplay(width, format, fractionBits) + 2);
        return new ComponentShape(new GridSize(boxWidth, 2), List.of(PinSpec.output("out", boxWidth, 1, width)));
    }

    /** The value must be a number and fit the width. A width out of range is left to the width parameter itself. */
    private static Optional<ParameterProblem> checkConstant(Map<String, Object> raw) {
        return checkValueFitsWidth(raw, CONSTANT_RAW_WIDTH, ConstantValue.MAXIMUM_WIDTH);
    }

    /**
     * The «Valor» text of {@code raw} is a number that fits its «Ancho»; {@code absentWidth} stands in for a missing
     * width and {@code maximumWidth} is where the width parameter itself starts refusing (not this check's business).
     * Shared by the Constante and the «Punto de parada».
     */
    static Optional<ParameterProblem> checkValueFitsWidth(Map<String, Object> raw, int absentWidth, int maximumWidth) {
        Object rawWidth = raw == null ? null : raw.get(WIDTH);
        int width;
        try {
            width = rawWidth == null ? absentWidth : rawWidth instanceof Number number ? number.intValue()
                    : Integer.parseInt(rawWidth.toString().trim());
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
        if (width < 1 || width > maximumWidth) {
            return Optional.empty();
        }
        Object rawValue = raw == null ? null : raw.get("value");
        String text = rawValue == null ? "0" : rawValue.toString();
        Object rawFormat = raw == null ? null : raw.get(ConstantValue.FORMAT);
        String format = rawFormat == null ? ConstantValue.AUTO : rawFormat.toString();
        int fraction = 0;
        try {
            Object rawFraction = raw == null ? null : raw.get(ConstantValue.FRACTION);
            fraction = rawFraction == null ? 0 : rawFraction instanceof Number number ? number.intValue()
                    : Integer.parseInt(rawFraction.toString().trim());
        } catch (NumberFormatException exception) {
            // a bad fraction is left to the fraction parameter itself
        }
        // a float has no format at this width, so «1.5» is not a number the part can read there
        if (!ConstantValue.isValidText(text, ConstantValue.resolveFormat(format, width))) {
            return Optional.of(new ParameterProblem("value", "constant.invalidValue", List.of()));
        }
        if (!ConstantValue.fitsText(text, width, format, fraction)) {
            return Optional.of(new ParameterProblem("value", "constant.doesNotFit", List.of(width)));
        }
        return Optional.empty();
    }

    /** A passive behavior that only shows the value at its single input, like an LED or an output pin. */
    public static Behavior newValueProbe() {
        return new LedBehavior();
    }

    /** AND, OR or XOR with «Entradas», «Ancho (bits)», «Negar salida» and «Retardo», in that order. */
    private static ComponentType logicGate(LogicOperation operation) {
        return ComponentType.parameterized(operation.typeId(), ComponentCategory.GATES,
                List.of(GATE_INPUTS_SPEC, GATE_WIDTH, NEGATE_SPEC, DELAY),
                parameters -> gateShape((Integer) parameters.get(GATE_INPUTS), (Integer) parameters.get(WIDTH)),
                parameters -> new LogicGateBehavior(operation, (Integer) parameters.get(GATE_INPUTS),
                        (Boolean) parameters.get(NEGATE), (Integer) parameters.get("delay")));
    }

    /**
     * A 4-wide gate: inputs in0.. on the left edge at {@link #gateInputRows}, out on the right edge at
     * {@link #gateOutputRow} (the last pin, so its index is the number of inputs). Every pin has the gate's width.
     */
    private static ComponentShape gateShape(int inputs, int width) {
        List<PinSpec> pins = new ArrayList<>();
        List<Integer> rows = gateInputRows(inputs);
        for (int index = 0; index < inputs; index++) {
            pins.add(PinSpec.input("in" + index, 0, rows.get(index), width));
        }
        int outputRow = gateOutputRow(inputs);
        pins.add(PinSpec.output("out", GATE_WIDTH_IN_UNITS, outputRow, width));
        return new ComponentShape(new GridSize(GATE_WIDTH_IN_UNITS, 2 * outputRow), pins);
    }

    /** The tri-state buffer's 4 x 4 box: in at (0, 2), out at (4, 2), enable (1 bit) at (2, 4). */
    private static ComponentShape triStateShape(int width) {
        return new ComponentShape(GATE_SIZE, List.of(PinSpec.input("in", 0, 2, width),
                PinSpec.output("out", GATE_WIDTH_IN_UNITS, 2, width), PinSpec.input("enable", 2, 4)));
    }

    /**
     * The D flip-flop's 4 x 4 box: D (0, 2), Q (4, 2), the clock (2, 4) and, when shown, Q̅ (4, 3) as the last pin, so
     * the first three indices never change; «CLR y PRE» (when on) come after every other pin.
     */
    private static ComponentShape dataFlipFlopShape(boolean showInverted, boolean clearAndPreset) {
        List<PinSpec> pins = new ArrayList<>(List.of(PinSpec.input("d", 0, 2),
                PinSpec.output(SequentialTypes.OUTPUT_PIN, 4, 2), PinSpec.input(SequentialTypes.CLOCK_PIN, 2, 4)));
        if (showInverted) {
            pins.add(PinSpec.output(SequentialTypes.NOT_OUTPUT_PIN, 4, 3));
        }
        return new ComponentShape(GATE_SIZE, SequentialTypes.withClearAndPreset(pins, clearAndPreset));
    }

    /** The Buffer's 4 x 4 box (the old NOT's): in at (0, 2), out at (4, 2). */
    private static ComponentShape bufferShape(int width) {
        return new ComponentShape(GATE_SIZE, List.of(PinSpec.input("in", 0, 2, width),
                PinSpec.output("out", GATE_WIDTH_IN_UNITS, 2, width)));
    }

    /**
     * The rows of a gate's inputs, top to bottom: 2 → 0, 4; 3 → 0, 2, 4; 4 → 0..3; 5 → 0..4; 6 → 0, 1, 2, 4, 5, 6;
     * 7 → 0..6; 8 → 0..3, 5..8.
     *
     * @throws IllegalArgumentException outside 2..8
     */
    public static List<Integer> gateInputRows(int inputs) {
        requireGateInputs(inputs);
        return GATE_INPUT_ROWS.get(inputs);
    }

    /** The row of a gate's output: 2 up to 5 inputs, 3 with 6 or 7, 4 with 8 (half the type's height). */
    public static int gateOutputRow(int inputs) {
        requireGateInputs(inputs);
        return inputs <= 5 ? 2 : inputs <= 7 ? 3 : 4;
    }

    private static void requireGateInputs(int inputs) {
        if (inputs < GATE_INPUTS_SPEC.minimum() || inputs > GATE_INPUTS_SPEC.maximum()) {
            throw new IllegalArgumentException("a gate has 2..8 inputs: " + inputs);
        }
    }

    /**
     * NAND, NOR, XNOR, NOT and the controlled inverter: the parts with «Negar salida» on, offered as their own entries.
     */
    public static List<ComponentPreset> presets() {
        return PRESETS;
    }

    /** The preset called {@code id} ({@code nand}, {@code not}, …); empty for a type id or an unknown id. */
    public static Optional<ComponentPreset> preset(String id) {
        return PRESETS.stream().filter(preset -> preset.id().equals(id)).findFirst();
    }

    /**
     * The id that names a part of {@code typeId} with {@code parameters} (the message key {@code component.<id>}):
     * {@code nand}, {@code nor}, {@code xnor}, {@code not} or {@code inverter-controlled} for a gate, Buffer or
     * tri-state buffer with «Negar salida» on, {@code tunnel-undirected} for a tunnel «Sin dirección», the type id
     * otherwise.
     */
    public static String nameId(String typeId, Map<String, Object> parameters) {
        if (Tunnels.isTunnel(typeId) && Tunnels.UNDIRECTED.equals(parameters.get(Tunnels.DIRECTION))) {
            return TUNNEL_UNDIRECTED;
        }
        if (!Boolean.TRUE.equals(parameters.get(NEGATE))) {
            return typeId;
        }
        return PRESETS.stream().filter(preset -> preset.typeId().equals(typeId)).map(ComponentPreset::id)
                .findFirst().orElse(typeId);
    }

    /**
     * A display of {@code bitCount} one-bit inputs in0.. on the top edge (in0, bit 0, on the right) and, appended after
     * them so their indices never change, a {@code bitCount}-bit bus input on the bottom edge, centred.
     */
    private static ComponentType sevenSegments(String id, int bitCount) {
        List<PinSpec> pins = new ArrayList<>();
        for (int index = 0; index < bitCount; index++) {
            pins.add(PinSpec.input("in" + index, bitCount - index, 0));
        }
        pins.add(PinSpec.input(DISPLAY_BUS_PIN, bitCount / 2, 6, bitCount));
        return new ComponentType(id, ComponentCategory.INPUT_OUTPUT, new GridSize(bitCount, 6), pins, List.of(),
                parameters -> new SevenSegmentsDisplayBehavior(bitCount));
    }

    /**
     * Whether {@code typeId} is set by hand while simulating like a switch: the Switch or the push button (a truth
     * table row tried in the circuit, «Crear componente»).
     */
    public static boolean isSwitchOrPushButton(String typeId) {
        return SWITCH.equals(typeId) || PUSH_BUTTON.equals(typeId);
    }

    /**
     * The parts whose body is something to read (a screen, a table, a keyboard, a diagram, a display) and that are
     * never mirrored: they are also the ones the user can resize, and a mirror would grow their box away from the grip.
     * The game pad is not resized, but its mirrored right arrow would point left.
     * A {@link cl.almejo.vsim.core.document.Component} of one of these is always unmirrored, whatever route made it.
     */
    private static final Set<String> NEVER_MIRRORED = Set.of(TERMINAL, KEYBOARD, UART_16550, TIME_DIAGRAM,
            SEVEN_SEGMENTS_DISPLAY, SEVEN_SEGMENTS_DISPLAY_DOUBLE, LED_MATRIX, PIXEL_SCREEN,
            GAME_PAD, GAME_BOY_CORE, GAME_BOY_VIDEO, GAME_BOY_SYSTEM, GAME_BOY_CARTRIDGE, GAME_BOY_SOUND, DMG_CPU,
            CPU_6502, RISCV_CORE);

    /** Whether a part of type {@code typeId} can be mirrored (every part but those of {@link #NEVER_MIRRORED}). */
    public static boolean isMirrorable(String typeId) {
        return !NEVER_MIRRORED.contains(typeId);
    }

    /** The types that are never mirrored (see {@link #isMirrorable}). */
    public static Set<String> neverMirrored() {
        return NEVER_MIRRORED;
    }

    /**
     * Whether a part of type {@code typeId} may be stored with a mirror: mirrorable, and not a Switch or LED, whose
     * mirror is always the side its pin is on ({@link MultiBitOrientation}).
     */
    public static boolean storesMirror(String typeId) {
        return isMirrorable(typeId) && MultiBitLayout.defaultSideOf(typeId).isEmpty();
    }

    /** True for both 7-segment displays. */
    public static boolean isSevenSegmentsDisplay(String typeId) {
        return SEVEN_SEGMENTS_DISPLAY.equals(typeId) || SEVEN_SEGMENTS_DISPLAY_DOUBLE.equals(typeId);
    }

    /** The index of a 7-segment display's bus input: the last pin, after the one-bit inputs 0..index-1. */
    public static int sevenSegmentsBusPin(ComponentType display) {
        return display.pinCount() - 1;
    }

    /**
     * The bus on the top row, then one pin per group, named {@code b<label>} and as wide as its group. With one bit per
     * pin (in any order) that is the part of before groups: two units wide, {@code b0} at row 1 and a pin per row.
     * When some pin carries several bits the pins go every {@link #GROUPED_PIN_SPACING} rows (thick leads never touch)
     * and the lead from the spine to the pins is long enough for the longest label written above it
     * ({@link #groupedLeadLength}). The splitter's bus is at (0, 0) and its pins at (width, 1), (width, 1 + spacing)…;
     * the joiner mirrors it: pins in at x = 0, the bus out at (width, 0).
     */
    private static ComponentShape busShape(BitGroups groups, boolean joining) {
        boolean grouped = IntStream.range(0, groups.pinCount()).anyMatch(pin -> groups.widthOf(pin) > 1);
        int spacing = grouped ? GROUPED_PIN_SPACING : 1;
        int width = 1 + (grouped ? groupedLeadLength(groups) : 1);
        List<PinSpec> pins = new ArrayList<>();
        pins.add(new PinSpec("bus", new GridPoint(joining ? width : 0, 0),
                joining ? PinDirection.OUTPUT : PinDirection.INPUT, groups.width()));
        for (int pin = 0; pin < groups.pinCount(); pin++) {
            pins.add(new PinSpec(groups.pinName(pin), new GridPoint(joining ? 0 : width, 1 + pin * spacing),
                    joining ? PinDirection.INPUT : PinDirection.OUTPUT, groups.widthOf(pin)));
        }
        return new ComponentShape(new GridSize(width, 1 + (groups.pinCount() - 1) * spacing), pins);
    }

    /**
     * The units from the spine to the pins of a grouped bus part: {@link #GROUP_LABEL_CHARACTERS_PER_UNIT} characters
     * of its longest label a unit, plus one character of air at the spine (the painter writes the label in a small
     * font whose characters are narrower than half a unit).
     */
    private static int groupedLeadLength(BitGroups groups) {
        int longest = IntStream.range(0, groups.pinCount()).map(pin -> groups.label(pin).length()).max().orElse(1);
        return Math.max(1, Math.ceilDiv(longest + 1, GROUP_LABEL_CHARACTERS_PER_UNIT));
    }

    /**
     * Whether parts of {@code typeId} group their bus bits into pins: the «Separador de bus» and the «Unión de bus».
     */
    public static boolean hasBitGroups(String typeId) {
        return BUS_SPLITTER.equals(typeId) || BUS_JOINER.equals(typeId);
    }

    /**
     * The parameters {@code changed} of a bus part whose resolved parameters are {@code current}, with the groups its
     * new «Ancho» needs ({@link BitGroups#resized}): equal pins stay equal with the same bits per pin, custom groups
     * lose the bits beyond a narrower bus. Propiedades and the AI's {@code SetParameters} give only the width; without
     * this a narrower bus would be refused for bits it no longer has and a wider one would leave its new bits unused.
     * The same width, or one that cannot be read or is out of range (the width parameter reports it), changes nothing.
     */
    public static Map<String, Object> regroupedForWidth(Map<String, Object> current, Map<String, Object> changed) {
        OptionalInt newWidth = busWidthOf(changed);
        if (newWidth.isEmpty() || !(current.get(WIDTH) instanceof Integer width) || width == newWidth.getAsInt()
                || !(current.get(GROUPS) instanceof String groups) || BitGroups.problem(groups, width).isPresent()) {
            return changed;
        }
        Map<String, Object> regrouped = new HashMap<>(changed);
        regrouped.put(GROUPS, BitGroups.parse(groups, width).resized(newWidth.getAsInt()).canonical());
        return regrouped;
    }

    /**
     * {@code raw} with its groups in the text they are stored as for its width: {@code ""} for one bit per pin, so
     * {@code 0|1|2|3} on a 4-bit bus is stored like a part that never had groups. Groups with a problem are left for
     * the parameter check to report.
     */
    public static Map<String, Object> withCanonicalGroups(Map<String, Object> raw) {
        OptionalInt width = busWidthOf(raw);
        if (width.isEmpty() || !(raw.get(GROUPS) instanceof String groups)
                || BitGroups.problem(groups, width.getAsInt()).isPresent()) {
            return raw;
        }
        Map<String, Object> canonical = new HashMap<>(raw);
        canonical.put(GROUPS, BitGroups.parse(groups, width.getAsInt()).canonical());
        return canonical;
    }

    /** The groups of a bus part's resolved parameters. */
    private static BitGroups bitGroupsOf(Map<String, Object> parameters) {
        return BitGroups.parse((String) parameters.get(GROUPS), (Integer) parameters.get(WIDTH));
    }

    /**
     * The groups must fit the width: no bit beyond it, no bit in two pins, no empty pin, at most 32 pins, readable
     * text. A width out of range is left to the width parameter itself.
     */
    private static Optional<ParameterProblem> checkBusGroups(Map<String, Object> raw) {
        Object rawGroups = raw == null ? null : raw.get(GROUPS);
        if (rawGroups == null) {
            return Optional.empty();
        }
        OptionalInt width = busWidthOf(raw);
        return width.isEmpty() ? Optional.empty() : BitGroups.problem(rawGroups.toString(), width.getAsInt());
    }

    /**
     * The «Ancho» of a bus part's raw parameters (a number or its text; the default when missing), empty when it cannot
     * be read or is out of range.
     */
    private static OptionalInt busWidthOf(Map<String, Object> raw) {
        Object rawWidth = raw.get(WIDTH);
        int width;
        try {
            width = rawWidth == null ? BUS_DEFAULT_WIDTH : rawWidth instanceof Number number ? number.intValue()
                    : Integer.parseInt(rawWidth.toString().trim());
        } catch (NumberFormatException exception) {
            return OptionalInt.empty();
        }
        return width < BUS_WIDTH.minimum() || width > BUS_WIDTH.maximum() ? OptionalInt.empty() : OptionalInt.of(width);
    }
}
