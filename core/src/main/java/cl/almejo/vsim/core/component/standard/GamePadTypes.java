package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridSize;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The «Control de juego» part: four arrows, A, B, Select and Start, each 1 while it is held. It is a push button of
 * eight bits ({@link GamePadBehavior}); its output is one 8-bit bus or eight 1-bit pins, in the order of
 * {@link #BUTTON_NAMES}.
 */
public final class GamePadTypes {

    /** «Salida»: {@link #BUS} or {@link #PINS}. */
    public static final String OUTPUT = "output";
    /** «Un bus de 8 bits»: one output pin, bit 0 = right … bit 7 = start. */
    public static final String BUS = "bus";
    /** «Un pin por botón»: eight 1-bit output pins in the order of the bits, each named after its button. */
    public static final String PINS = "pins";

    /** The bit of each button in the held value; the four arrows come first. */
    public static final int RIGHT = 0;
    public static final int LEFT = 1;
    public static final int UP = 2;
    public static final int DOWN = 3;
    public static final int A = 4;
    public static final int B = 5;
    public static final int SELECT = 6;
    public static final int START = 7;

    /** The bits of the held value, and the names of the pins of {@link #PINS}: bit 0 first. */
    public static final List<String> BUTTON_NAMES = List.of("right", "left", "up", "down", "a", "b", "select",
            "start");
    /** The width of the held value, whatever the output. */
    public static final int WIDTH = BUTTON_NAMES.size();
    /** The name of the output pin of {@link #BUS}. */
    public static final String BUS_PIN = "buttons";

    /** The part's box, for the painter: pins are on its right edge, the buttons' drawing on the rest. */
    public static final GridSize SIZE = new GridSize(15, 12);
    /** The row of the first of the eight pins: below the title bar. */
    private static final int FIRST_PIN_ROW = 3;

    private static final ParameterSpec OUTPUT_PARAMETER = ParameterSpec.choice(OUTPUT, BUS, List.of(BUS, PINS));

    private GamePadTypes() {
    }

    /** Whether button {@code button} is one of the four arrows. */
    public static boolean isArrow(int button) {
        return button <= DOWN;
    }

    static void register(ComponentTypeRegistry registry) {
        registry.register(ComponentType.parameterized(StandardComponentTypes.GAME_PAD,
                ComponentCategory.INPUT_OUTPUT, List.of(OUTPUT_PARAMETER), GamePadTypes::shape,
                parameters -> new GamePadBehavior(PINS.equals(parameters.get(OUTPUT)))));
    }

    /** One bus pin in the middle of the right edge, or eight pins down it (one unit apart). */
    private static ComponentShape shape(Map<String, Object> resolved) {
        List<PinSpec> pins = new ArrayList<>();
        if (PINS.equals(resolved.get(OUTPUT))) {
            for (int index = 0; index < WIDTH; index++) {
                pins.add(PinSpec.output(BUTTON_NAMES.get(index), SIZE.width(), FIRST_PIN_ROW + index));
            }
        } else {
            pins.add(PinSpec.output(BUS_PIN, SIZE.width(), SIZE.height() / 2, WIDTH));
        }
        return new ComponentShape(SIZE, pins);
    }
}
