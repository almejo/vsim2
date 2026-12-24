package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.geometry.GridSize;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The «DMG-CPU» part: the Game Boy's chip in one part, with the core, the video, the system (timer, interrupts,
 * gamepad), the sound, the high RAM and the DMA inside (see {@link DmgCpuBehavior}). It lives in «Computadoras ▸ Game
 * Boy», beside the loose parts it does not replace. The cartridge's bus is on the top edge, in the columns of the
 * «Cartucho Game Boy»'s pins, with the work RAM's CS; the clock, reset and gamepad are on the left; the screen's pins
 * on the right. Every pin keeps its unit in the three faces.
 *
 * <p>The unanswered read is the core's parameter and the listening controls are the sound's: same names, so whatever
 * edits or reads them there does it here.
 */
public final class DmgCpuTypes {

    public static final String PIN_CLK = "CLK";
    public static final String PIN_RST = "RST";
    /** In: the gamepad's bus. */
    public static final String PIN_BOT = "BOT";
    public static final String PIN_A = "A";
    /** Out: the byte written. */
    public static final String PIN_DO = "DO";
    public static final String PIN_RD = "RD";
    public static final String PIN_WR = "WR";
    /** In: the byte read. */
    public static final String PIN_DI = "DI";
    /** Out: 1 while A is one of the work RAM's addresses. A decode of ours, not a signal of the real chip. */
    public static final String PIN_CS = "CS";
    public static final String PIN_D = "D";
    public static final String PIN_WE = "WE";
    public static final String PIN_INI = "INI";

    /** «Cara»: {@link #FORM_TABS}, {@link #FORM_FULL} or {@link #FORM_COMPACT}. */
    public static final String FORM = "form";
    /** «Con pestañas»: a row for each block and the open one below. */
    public static final String FORM_TABS = "tabs";
    /** «Completa»: the four blocks at once. */
    public static final String FORM_FULL = "full";
    /** «Compacta»: only the four summaries. */
    public static final String FORM_COMPACT = "compact";
    /** The block open in «Con pestañas»: set by a click on the face, not listed in Propiedades. */
    public static final String OPEN_BLOCK = "open-block";
    public static final String BLOCK_CORE = "core";
    public static final String BLOCK_VIDEO = "video";
    public static final String BLOCK_SOUND = "sound";
    public static final String BLOCK_SYSTEM = "system";
    /** The blocks in the order of the face's rows and of the tabs of Propiedades. */
    public static final List<String> BLOCKS = List.of(BLOCK_CORE, BLOCK_VIDEO, BLOCK_SOUND, BLOCK_SYSTEM);

    private static final Map<String, GridSize> SIZES = Map.of(FORM_TABS, new GridSize(58, 54),
            FORM_FULL, new GridSize(80, 78), FORM_COMPACT, new GridSize(38, 36));
    private static final int ADDRESS_WIDTH = 16;
    private static final int DATA_WIDTH = 8;
    /** Eight pixels of two bits. */
    private static final int PIXELS_WIDTH = 16;
    /** The chip starts as after the BIOS, and its high RAM and IE are inside. */
    private static final Map<String, Object> CORE_PARAMETERS = Map.of(
            GameBoyCoreTypes.BOOT, GameBoyCoreTypes.BOOT_AFTER_BIOS,
            GameBoyCoreTypes.INTERNAL_HIGH_RAM, GameBoyCoreTypes.YES);

    private DmgCpuTypes() {
    }

    static void register(ComponentTypeRegistry registry) {
        registry.register(ComponentType.parameterized(StandardComponentTypes.DMG_CPU, ComponentCategory.COMPUTERS,
                parameters(), DmgCpuTypes::shape, DmgCpuBehavior::new).inSubcategory(ComponentSubcategory.GAME_BOY));
    }

    private static List<ParameterSpec> parameters() {
        List<ParameterSpec> parameters = new ArrayList<>(List.of(
                ParameterSpec.choice(FORM, FORM_TABS, List.of(FORM_TABS, FORM_FULL, FORM_COMPACT))
                        .inGroup("appearance"),
                ParameterSpec.choice(OPEN_BLOCK, BLOCK_CORE, BLOCKS).asHidden().asDisplayOnly(),
                CpuButtonsParameter.SHOW_BUTTONS,
                GameBoyCoreTypes.unansweredRead(GameBoyCoreTypes.READ_FF)));
        parameters.addAll(GameBoySoundTypes.listeningParameters());
        return List.copyOf(parameters);
    }

    /** What the resolved {@code parameters} ask of the core inside. */
    static Sm83Options coreOptions(Map<String, Object> parameters) {
        Map<String, Object> ofTheCore = new HashMap<>(CORE_PARAMETERS);
        ofTheCore.put(GameBoyCoreTypes.UNANSWERED_READ, parameters.get(GameBoyCoreTypes.UNANSWERED_READ));
        return GameBoyCoreTypes.options(ofTheCore);
    }

    /** The pins in the order {@link DmgCpuBehavior} numbers them. */
    private static ComponentShape shape(Map<String, Object> parameters) {
        GridSize size = SIZES.get(String.valueOf(parameters.get(FORM)));
        return new ComponentShape(size, List.of(
                PinSpec.input(PIN_CLK, 0, 4),
                PinSpec.input(PIN_RST, 0, 8),
                PinSpec.input(PIN_BOT, 0, 17, DATA_WIDTH),
                PinSpec.output(PIN_A, 13, 0, ADDRESS_WIDTH),
                PinSpec.output(PIN_DO, 17, 0, DATA_WIDTH),
                PinSpec.output(PIN_RD, 20, 0),
                PinSpec.output(PIN_WR, 23, 0),
                PinSpec.input(PIN_DI, 26, 0, DATA_WIDTH),
                PinSpec.output(PIN_CS, 30, 0),
                PinSpec.output(PIN_D, size.width(), 5, PIXELS_WIDTH),
                PinSpec.output(PIN_WE, size.width(), 8),
                PinSpec.output(PIN_INI, size.width(), 11)));
    }
}
