package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.memory.MemoryContents;

import java.util.List;
import java.util.Map;

/**
 * The «Cartucho Game Boy» part: the game's ROM, its memory bank controller and its RAM as one chip that decodes its own
 * addresses (see {@link GameBoyCartridgeBehavior}). It lives in «Computadoras ▸ Game Boy». It is upright, like a
 * cartridge, and all its pins come out of the bottom edge. The ROM image is kept in the hidden parameters a memory
 * has ({@link MemoryTypes#CONTENTS}, {@link MemoryTypes#LINK}, {@link MemoryTypes#SOURCE}), so loading, linking and
 * watching a file are the memories' own.
 */
public final class GameBoyCartridgeTypes {

    public static final String PIN_CLK = "CLK";
    public static final String PIN_RST = "RST";
    public static final String PIN_A = "A";
    public static final String PIN_DI = "DI";
    public static final String PIN_RD = "RD";
    public static final String PIN_WR = "WR";
    public static final String PIN_DO = "DO";

    /** «Controlador»: what decides the memory bank controller. */
    public static final String CONTROLLER = "controller";
    public static final String CONTROLLER_HEADER = "header";
    public static final String CONTROLLER_NONE = "none";
    public static final String CONTROLLER_MBC1 = "mbc1";
    public static final String CONTROLLER_MBC3 = "mbc3";
    public static final String CONTROLLER_MBC5 = "mbc5";

    /** The size of the part, in grid units. */
    public static final int WIDTH = 28;
    public static final int HEIGHT = 40;

    /** The biggest ROM a cartridge has (header size code 8): the memory's contents past it are not read. */
    public static final int MAXIMUM_IMAGE_BYTES = 8 * 1024 * 1024;

    /** A ROM image is bytes. */
    public static final int IMAGE_WIDTH = 8;

    private static final int ADDRESS_WIDTH = 16;
    private static final int DATA_WIDTH = 8;
    private static final int BYTE_MASK = 0xFF;
    /** The pins' columns along the bottom edge, in pin order. */
    private static final int[] COLUMNS = {3, 7, 11, 15, 19, 22, 25};

    private static final List<ParameterSpec> PARAMETERS = List.of(
            ParameterSpec.choice(CONTROLLER, CONTROLLER_HEADER, List.of(CONTROLLER_HEADER, CONTROLLER_NONE,
                    CONTROLLER_MBC1, CONTROLLER_MBC3, CONTROLLER_MBC5)),
            MemoryTypes.CONTENTS_PARAMETER, MemoryTypes.LINK_PARAMETER, MemoryTypes.SOURCE_PARAMETER,
            MemoryTypes.SOURCE_FORMAT_PARAMETER);

    private GameBoyCartridgeTypes() {
    }

    static void register(ComponentTypeRegistry registry) {
        registry.register(ComponentType.parameterized(StandardComponentTypes.GAME_BOY_CARTRIDGE,
                ComponentCategory.COMPUTERS, PARAMETERS, resolved -> shape(),
                GameBoyCartridgeTypes::behavior).inSubcategory(ComponentSubcategory.GAME_BOY));
    }

    private static GameBoyCartridgeBehavior behavior(Map<String, Object> resolved) {
        byte[] image = image(MemoryContents.decode((String) resolved.get(MemoryTypes.CONTENTS)));
        return new GameBoyCartridgeBehavior(image, choice(resolved));
    }

    /** What «Controlador» says. */
    public static GameBoyCartridge.Choice choice(Map<String, Object> resolved) {
        return switch (String.valueOf(resolved.get(CONTROLLER))) {
            case CONTROLLER_NONE -> GameBoyCartridge.Choice.NONE;
            case CONTROLLER_MBC1 -> GameBoyCartridge.Choice.MBC1;
            case CONTROLLER_MBC3 -> GameBoyCartridge.Choice.MBC3;
            case CONTROLLER_MBC5 -> GameBoyCartridge.Choice.MBC5;
            default -> GameBoyCartridge.Choice.HEADER;
        };
    }

    /**
     * The ROM image the contents make: byte {@code n} is word {@code n} (its low 8 bits), up to the last word that is
     * not zero (a memory keeps no zeros, so what comes after reads 00), and never past {@link #MAXIMUM_IMAGE_BYTES}.
     */
    public static byte[] image(MemoryContents contents) {
        int length = (int) Math.min(contents.highestAddress() + 1, MAXIMUM_IMAGE_BYTES);
        byte[] image = new byte[length];
        contents.forEachNonZero((address, value) -> {
            if (address < image.length) {
                image[(int) address] = (byte) (value & BYTE_MASK);
            }
        });
        return image;
    }

    private static ComponentShape shape() {
        return new ComponentShape(new GridSize(WIDTH, HEIGHT), List.of(
                PinSpec.input(PIN_CLK, COLUMNS[0], HEIGHT),
                PinSpec.input(PIN_RST, COLUMNS[1], HEIGHT),
                PinSpec.input(PIN_A, COLUMNS[2], HEIGHT, ADDRESS_WIDTH),
                PinSpec.input(PIN_DI, COLUMNS[3], HEIGHT, DATA_WIDTH),
                PinSpec.input(PIN_RD, COLUMNS[4], HEIGHT),
                PinSpec.input(PIN_WR, COLUMNS[5], HEIGHT),
                PinSpec.output(PIN_DO, COLUMNS[6], HEIGHT, DATA_WIDTH)));
    }
}
