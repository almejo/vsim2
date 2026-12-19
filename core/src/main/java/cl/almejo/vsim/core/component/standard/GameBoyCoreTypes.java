package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.geometry.GridSize;

import java.util.List;
import java.util.Map;

/**
 * The «Núcleo Game Boy (SM83)» part: only the core of the Game Boy's processor, one machine cycle per rising edge of
 * {@code CLK} with at most one access to the bus (see {@link GameBoyCoreBehavior}). It lives in «Computadoras ▸ Game
 * Boy». Its shape depends on «Mostrar registros»: with them the part is tall (the instruction, the registers, the flags
 * and the pointers), without them it only shows the instruction.
 */
public final class GameBoyCoreTypes {

    public static final String PIN_CLK = "CLK";
    public static final String PIN_RST = "RST";
    public static final String PIN_DI = "DI";
    public static final String PIN_IRQ = "IRQ";
    public static final String PIN_A = "A";
    public static final String PIN_DO = "DO";
    public static final String PIN_RD = "RD";
    public static final String PIN_WR = "WR";
    public static final String PIN_HALT = "HALT";
    public static final String PIN_IACK = "IACK";

    /** «Arranque»: {@link #BOOT_FROM_ZERO} or {@link #BOOT_AFTER_BIOS}. */
    public static final String BOOT = "boot";
    /** «Desde 0000»: PC 0000 and every register at zero, for a BIOS or one's own program. */
    public static final String BOOT_FROM_ZERO = "from-zero";
    /** «Como después de la BIOS»: PC 0100, AF 01B0, BC 0013, DE 00D8, HL 014D and SP FFFE. */
    public static final String BOOT_AFTER_BIOS = "after-bios";
    /** «Lectura sin respuesta»: {@link #STOP_AND_WARN} or {@link #READ_FF}. */
    public static final String UNANSWERED_READ = "unanswered-read";
    /** «Detener y avisar». */
    public static final String STOP_AND_WARN = "stop";
    /** «Leer FF»: a read nobody answered gives FF, as in many real machines. */
    public static final String READ_FF = "read-ff";
    /** «Mostrar el bus»: the line of the instruction panel with this cycle's access; a look only. */
    public static final String SHOW_BUS = "show-bus";
    /** «Mostrar registros»: the registers, the flags and the pointers; without them the part is compact. */
    public static final String SHOW_REGISTERS = "show-registers";

    /** The width of the part, in grid units, in both forms. */
    public static final int WIDTH = 58;
    /** The height with the registers. */
    public static final int FULL_HEIGHT = 33;
    /** The height without them. */
    public static final int COMPACT_HEIGHT = 16;

    private static final int AFTER_BIOS_START = 0x0100;
    private static final int DATA_WIDTH = 8;
    private static final int ADDRESS_WIDTH = 16;
    private static final int INTERRUPT_WIDTH = 5;
    /** The rows of CLK, RST, DI and IRQ, then of A, DO, RD, WR, HALT and IACK, in the full part. */
    private static final List<Integer> FULL_ROWS = List.of(4, 10, 18, 26, 4, 10, 16, 20, 24, 29);
    /** The same in the compact part. */
    private static final List<Integer> COMPACT_ROWS = List.of(3, 6, 10, 13, 3, 6, 8, 10, 12, 15);
    private static final String GROUP_BEHAVIOR = "behavior";
    private static final String GROUP_APPEARANCE = "appearance";

    private static final List<ParameterSpec> PARAMETERS = List.of(
            ParameterSpec.choice(BOOT, BOOT_FROM_ZERO, List.of(BOOT_FROM_ZERO, BOOT_AFTER_BIOS))
                    .inGroup(GROUP_BEHAVIOR),
            ParameterSpec.choice(UNANSWERED_READ, STOP_AND_WARN, List.of(STOP_AND_WARN, READ_FF))
                    .inGroup(GROUP_BEHAVIOR),
            ParameterSpec.bool(SHOW_BUS, true).asDisplayOnly().inGroup(GROUP_APPEARANCE),
            ParameterSpec.bool(SHOW_REGISTERS, true).inGroup(GROUP_APPEARANCE));

    private GameBoyCoreTypes() {
    }

    static void register(ComponentTypeRegistry registry) {
        registry.register(ComponentType.parameterized(StandardComponentTypes.GAME_BOY_CORE,
                ComponentCategory.COMPUTERS, PARAMETERS, GameBoyCoreTypes::shape, GameBoyCoreBehavior::new)
                .inSubcategory(ComponentSubcategory.GAME_BOY));
    }

    /** What the resolved {@code parameters} ask of the core: where it starts, its registers and unanswered reads. */
    public static Sm83Options options(Map<String, Object> parameters) {
        boolean afterBios = BOOT_AFTER_BIOS.equals(parameters.get(BOOT));
        return new Sm83Options(afterBios ? AFTER_BIOS_START : 0,
                afterBios ? Sm83Options.StartRegisters.GAME_BOY : Sm83Options.StartRegisters.ZERO,
                READ_FF.equals(parameters.get(UNANSWERED_READ)));
    }

    /** Whether the resolved {@code parameters} show the registers (the full part). */
    public static boolean showsRegisters(Map<String, Object> parameters) {
        return Boolean.TRUE.equals(parameters.get(SHOW_REGISTERS));
    }

    private static ComponentShape shape(Map<String, Object> parameters) {
        boolean full = showsRegisters(parameters);
        List<Integer> rows = full ? FULL_ROWS : COMPACT_ROWS;
        GridSize size = new GridSize(WIDTH, full ? FULL_HEIGHT : COMPACT_HEIGHT);
        return new ComponentShape(size, List.of(
                PinSpec.input(PIN_CLK, 0, rows.get(0)),
                PinSpec.input(PIN_RST, 0, rows.get(1)),
                PinSpec.input(PIN_DI, 0, rows.get(2), DATA_WIDTH),
                PinSpec.input(PIN_IRQ, 0, rows.get(3), INTERRUPT_WIDTH),
                PinSpec.output(PIN_A, WIDTH, rows.get(4), ADDRESS_WIDTH),
                PinSpec.output(PIN_DO, WIDTH, rows.get(5), DATA_WIDTH),
                PinSpec.output(PIN_RD, WIDTH, rows.get(6)),
                PinSpec.output(PIN_WR, WIDTH, rows.get(7)),
                PinSpec.output(PIN_HALT, WIDTH, rows.get(8)),
                PinSpec.output(PIN_IACK, WIDTH, rows.get(9), INTERRUPT_WIDTH)));
    }
}
