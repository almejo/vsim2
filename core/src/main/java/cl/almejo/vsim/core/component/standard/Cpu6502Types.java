package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.core.component.ParameterSpec;

import java.util.List;
import java.util.Map;

/**
 * The «CPU 6502 (W65C02S)» part: the 6502 that is still made, with the names of its pins, one access to its bus per
 * cycle of {@code PHI2} (see {@link Cpu6502Behavior}). It lives in «Computadoras ▸ 6502». Without its registers it is
 * compact; «Todos los pines» adds the four pins a first circuit does not need.
 */
public final class Cpu6502Types {

    /** «Todos los pines»: SOB, BE, VPB and MLB too. */
    public static final String ALL_PINS = "all-pins";
    /** The width of the part and its height with and without the registers, in grid units. */
    public static final int WIDTH = Cpu6502Pinout.WIDTH;
    public static final int FULL_HEIGHT = Cpu6502Pinout.FULL_HEIGHT;
    public static final int COMPACT_HEIGHT = Cpu6502Pinout.COMPACT_HEIGHT;

    private static final String GROUP_APPEARANCE = "appearance";
    private static final List<ParameterSpec> PARAMETERS = List.of(
            ParameterSpec.bool(ALL_PINS, false).inGroup(GROUP_APPEARANCE),
            ParameterSpec.bool(GameBoyCoreTypes.SHOW_BUS, true).asDisplayOnly().inGroup(GROUP_APPEARANCE),
            ParameterSpec.bool(GameBoyCoreTypes.SHOW_REGISTERS, true).inGroup(GROUP_APPEARANCE),
            CpuButtonsParameter.SHOW_BUTTONS);

    private Cpu6502Types() {
    }

    static void register(ComponentTypeRegistry registry) {
        registry.register(ComponentType.parameterized(StandardComponentTypes.CPU_6502, ComponentCategory.COMPUTERS,
                PARAMETERS, Cpu6502Types::shape, parameters -> new Cpu6502Behavior(showsAllPins(parameters)))
                .inSubcategory(ComponentSubcategory.CPU_6502));
    }

    /** Whether the resolved {@code parameters} show the registers and the flags (the tall part). */
    public static boolean showsRegisters(Map<String, Object> parameters) {
        return GameBoyCoreTypes.showsRegisters(parameters);
    }

    /** Whether the resolved {@code parameters} show what the bus does. */
    public static boolean showsBus(Map<String, Object> parameters) {
        return !Boolean.FALSE.equals(parameters.get(GameBoyCoreTypes.SHOW_BUS));
    }

    private static boolean showsAllPins(Map<String, Object> parameters) {
        return Boolean.TRUE.equals(parameters.get(ALL_PINS));
    }

    private static ComponentShape shape(Map<String, Object> parameters) {
        return Cpu6502Pinout.shape(showsRegisters(parameters), showsAllPins(parameters));
    }
}
