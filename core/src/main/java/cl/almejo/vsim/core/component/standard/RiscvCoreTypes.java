package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.computer.riscv.Rv32Options;
import cl.almejo.vsim.core.geometry.GridSize;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The «CPU RISC-V (RV32IMAC)» part: a real 32-bit processor, one access to the bus per rising edge of {@code CLK} (see
 * {@link RiscvCoreBehavior}). It lives in «Computadoras ▸ RISC-V». Its shape depends on «Mostrar registros»: with them
 * it is tall (the instruction, the 32 registers and the state), without them half as tall. The size and the places of
 * the pins are here and nowhere else (the approved mockup, 2026-12-23).
 */
public final class RiscvCoreTypes {

    public static final String PIN_CLK = "CLK";
    public static final String PIN_RST = "RST";
    public static final String PIN_DI = "DI";
    /** In: interrupt requests by level; unconnected counts as 0. */
    public static final String PIN_EXT = "EXT";
    public static final String PIN_TMR = "TMR";
    public static final String PIN_SFT = "SFT";
    public static final String PIN_A = "A";
    public static final String PIN_DO = "DO";
    public static final String PIN_RD = "RD";
    public static final String PIN_WR = "WR";
    public static final String PIN_HALT = "HALT";

    /** «Dirección inicial»: where the program counter starts, as «0x00000000»; even. */
    public static final String START_ADDRESS = "start-address";
    /** «Lectura sin respuesta»: {@link #STOP_AND_WARN} or {@link #ACCESS_FAULT}. */
    public static final String UNANSWERED_READ = "unanswered-read";
    /** «Detener y avisar». */
    public static final String STOP_AND_WARN = "stop";
    /** «Excepción de acceso»: the program gets the exception of a real processor. */
    public static final String ACCESS_FAULT = "access-fault";
    /** «Mostrar el bus»: the lines of the instruction panel with the accesses; a look only. */
    public static final String SHOW_BUS = "show-bus";
    /** «Mostrar registros»: the 32 registers; without them the part is compact. */
    public static final String SHOW_REGISTERS = "show-registers";

    /** The width of the part, in grid units, in both forms. */
    public static final int WIDTH = 76;
    /** The height with the registers. */
    public static final int FULL_HEIGHT = 50;
    /** The height without them. */
    public static final int COMPACT_HEIGHT = 25;

    public static final int WORD_WIDTH = 32;
    public static final int WRITE_WIDTH = 4;
    private static final int HEXADECIMAL = 16;
    /** The pins of the left side, top to bottom, then those of the right one; {@code rows} follow the same order. */
    private static final List<Pin> INPUTS = List.of(new Pin(PIN_CLK, 1), new Pin(PIN_RST, 1),
            new Pin(PIN_DI, WORD_WIDTH), new Pin(PIN_EXT, 1), new Pin(PIN_TMR, 1), new Pin(PIN_SFT, 1));
    private static final List<Pin> OUTPUTS = List.of(new Pin(PIN_A, WORD_WIDTH), new Pin(PIN_DO, WORD_WIDTH),
            new Pin(PIN_RD, 1), new Pin(PIN_WR, WRITE_WIDTH), new Pin(PIN_HALT, 1));
    /** The rows of CLK, RST, DI, EXT, TMR and SFT, then of A, DO, RD, WR and HALT, in the full part. */
    private static final List<Integer> FULL_ROWS = List.of(4, 13, 21, 30, 38, 47, 4, 15, 26, 36, 47);
    /** The same in the compact part. */
    private static final List<Integer> COMPACT_ROWS = List.of(4, 8, 11, 15, 18, 22, 4, 9, 13, 18, 22);
    private static final Pattern ADDRESS_TEXT = Pattern.compile("(?:0[xX])?([0-9a-fA-F]{1,8})");
    private static final String GROUP_BEHAVIOR = "behavior";
    private static final String GROUP_APPEARANCE = "appearance";

    private static final List<ParameterSpec> PARAMETERS = List.of(
            ParameterSpec.text(START_ADDRESS, "0x00000000", RiscvCoreTypes::canonicalAddress)
                    .inGroup(GROUP_BEHAVIOR),
            ParameterSpec.choice(UNANSWERED_READ, STOP_AND_WARN, List.of(STOP_AND_WARN, ACCESS_FAULT))
                    .inGroup(GROUP_BEHAVIOR),
            ParameterSpec.bool(SHOW_BUS, true).asDisplayOnly().inGroup(GROUP_APPEARANCE),
            ParameterSpec.bool(SHOW_REGISTERS, true).inGroup(GROUP_APPEARANCE),
            CpuButtonsParameter.SHOW_BUTTONS);

    private record Pin(String name, int width) {
    }

    private RiscvCoreTypes() {
    }

    static void register(ComponentTypeRegistry registry) {
        registry.register(ComponentType.parameterized(StandardComponentTypes.RISCV_CORE,
                ComponentCategory.COMPUTERS, PARAMETERS, RiscvCoreTypes::shape, RiscvCoreBehavior::new)
                .inSubcategory(ComponentSubcategory.RISC_V));
    }

    /**
     * An address as it is saved: hexadecimal, with or without «0x», of up to 8 digits and even.
     *
     * @throws IllegalArgumentException for anything else
     */
    static String canonicalAddress(String text) {
        Matcher matcher = ADDRESS_TEXT.matcher(text.strip());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Not a hexadecimal address: " + text);
        }
        int address = Integer.parseUnsignedInt(matcher.group(1), HEXADECIMAL);
        if ((address & 1) != 0) {
            throw new IllegalArgumentException("The start address must be even: " + text);
        }
        return String.format("0x%08X", address);
    }

    /** What the resolved {@code parameters} ask of the processor. */
    public static Rv32Options options(Map<String, Object> parameters) {
        String address = canonicalAddress(String.valueOf(parameters.get(START_ADDRESS)));
        return new Rv32Options(Integer.parseUnsignedInt(address.substring(2), HEXADECIMAL),
                ACCESS_FAULT.equals(parameters.get(UNANSWERED_READ)) ? Rv32Options.UnansweredRead.ACCESS_FAULT
                        : Rv32Options.UnansweredRead.STOP);
    }

    /** Whether the resolved {@code parameters} show the registers (the full part). */
    public static boolean showsRegisters(Map<String, Object> parameters) {
        return Boolean.TRUE.equals(parameters.get(SHOW_REGISTERS));
    }

    /** Whether the resolved {@code parameters} show the lines of the bus. */
    public static boolean showsBus(Map<String, Object> parameters) {
        return !Boolean.FALSE.equals(parameters.get(SHOW_BUS));
    }

    private static ComponentShape shape(Map<String, Object> parameters) {
        boolean full = showsRegisters(parameters);
        List<Integer> rows = full ? FULL_ROWS : COMPACT_ROWS;
        List<PinSpec> pins = new ArrayList<>(rows.size());
        for (Pin pin : INPUTS) {
            pins.add(PinSpec.input(pin.name(), 0, rows.get(pins.size()), pin.width()));
        }
        for (Pin pin : OUTPUTS) {
            pins.add(PinSpec.output(pin.name(), WIDTH, rows.get(pins.size()), pin.width()));
        }
        return new ComponentShape(new GridSize(WIDTH, full ? FULL_HEIGHT : COMPACT_HEIGHT), pins);
    }
}
