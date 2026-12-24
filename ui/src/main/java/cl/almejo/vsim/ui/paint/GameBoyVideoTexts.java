package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyVideoPartState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyDma;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideo;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoMode;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static cl.almejo.vsim.ui.paint.GameBoyCoreTexts.hex;

/**
 * The words the «Video Game Boy» says about what it does, shared by its face, its inspector and the Problemas list:
 * the mode by its name, the last access in the pins' names («RD FF44 → 57», «DMA C05A → FE5A»), what follows, and the
 * warnings.
 */
public final class GameBoyVideoTexts {

    /** A key of the bundles is its prefix and the name of the enum constant (MessagesTest finds a missing one). */
    private static final String MODE_PREFIX = "gameBoyVideo.mode.";
    private static final String PROBLEM_PREFIX = "gameBoyVideo.problem.";
    private static final int ADDRESS_DIGITS = 4;
    private static final int BYTE_DIGITS = 2;
    private static final int LINE_DIGITS = 3;
    private static final int DRAWING_START = GameBoyVideo.OAM_SCAN_CYCLES;
    private static final int CYCLES_PER_WRITE = 2;

    /** The registers' names from FF40, the hardware's: the same in every language. */
    private static final List<String> REGISTER_NAMES = List.of("LCDC", "STAT", "SCY", "SCX", "LY", "LYC", "DMA",
            "BGP", "OBP0", "OBP1", "WY", "WX");

    private GameBoyVideoTexts() {
    }

    /** The name of the video's register at {@code address} (FF40–FF4B). */
    public static String registerName(int address) {
        return REGISTER_NAMES.get(address - GameBoyVideoRegisters.FIRST);
    }

    /** «LY 087». */
    static String line(GameBoyVideoState state) {
        return Messages.format("gameBoyVideo.face.line", String.format(Locale.ROOT, "%0" + LINE_DIGITS + "d",
                state.line()));
    }

    /** «pantalla encendida» or «pantalla apagada». */
    static String screen(GameBoyVideoState state) {
        return Messages.text(state.screenOn() ? "gameBoyVideo.face.screenOn" : "gameBoyVideo.face.screenOff");
    }

    /** «modo 3 · dibuja»; with the screen off, «modo 0 · apagada». */
    static String mode(GameBoyVideoState state) {
        GameBoyVideoMode mode = state.mode();
        String name = state.screenOn() ? Messages.text(MODE_PREFIX + mode.name())
                : Messages.text("gameBoyVideo.mode.off");
        return Messages.format("gameBoyVideo.face.mode", mode.number(), name);
    }

    /** The last thing the video did, in the pins' names; «—» before anything. */
    static String last(GameBoyVideoEvent event) {
        String address = hex(event.address(), ADDRESS_DIGITS);
        String value = hex(event.value(), BYTE_DIGITS);
        return switch (event.kind()) {
            case NONE -> Messages.text("gameBoyVideo.last.none");
            case READ -> Messages.format("gameBoyVideo.last.read", address, value);
            case WRITE -> Messages.format("gameBoyVideo.last.write", address, value);
            case BLOCKED_READ -> Messages.format("gameBoyVideo.last.blockedRead", address);
            case BLOCKED_WRITE -> Messages.format("gameBoyVideo.last.blockedWrite", address, value);
            case DMA_COPY -> Messages.format("gameBoyVideo.last.dma", address, hex(event.target(), ADDRESS_DIGITS));
            case PIXELS -> Messages.format("gameBoyVideo.last.pixels", event.address());
            case FRAME -> Messages.text("gameBoyVideo.last.frame");
        };
    }

    /**
     * What comes next, dim under the last access: the DMA's next address, the next column the line is sent to, or the
     * next line; nothing with the screen off and no DMA.
     */
    static Optional<String> next(GameBoyVideoState state) {
        GameBoyDma dma = state.dma();
        if (dma.phase() == GameBoyDma.Phase.COPYING) {
            return Optional.of(Messages.format("gameBoyVideo.next.dma", hex(dma.address(), ADDRESS_DIGITS)));
        }
        if (dma.isActive()) {
            return Optional.of(Messages.text("gameBoyVideo.next.dmaTakesTheBus"));
        }
        if (!state.screenOn()) {
            return Optional.empty();
        }
        if (state.line() < GameBoyVideo.VISIBLE_LINES) {
            int write = state.cycle() < DRAWING_START ? 0 : (state.cycle() - DRAWING_START) / CYCLES_PER_WRITE + 1;
            if (write < GameBoyVideo.WRITES_PER_LINE) {
                return Optional.of(Messages.format("gameBoyVideo.next.column",
                        write * GameBoyVideo.PIXELS_PER_WRITE));
            }
        }
        return Optional.of(Messages.format("gameBoyVideo.next.line", (state.line() + 1) % GameBoyVideo.LINES));
    }

    /** «DMA 90/160» while it copies (or hands the bus over), «DMA libre» otherwise. */
    static String dma(GameBoyVideoState state) {
        return state.dma().isActive() ? Messages.format("gameBoyVideo.face.dma", state.dma().copied(),
                GameBoyDma.LENGTH) : Messages.text("gameBoyVideo.face.dmaIdle");
    }

    /** The accessible summary of a state: «LY 87, modo 3». */
    public static String summary(GameBoyVideoPartState shown) {
        return Messages.format("gameBoyVideo.inspector.state", shown.video().line(), shown.video().mode().number());
    }

    /** The sentence of a row of Problemas, about the part called {@code name}. */
    public static String sentence(GameBoyVideoProblem problem, String name) {
        return Messages.format(PROBLEM_PREFIX + problem.cause().name(), name, hex(problem.address(), ADDRESS_DIGITS));
    }
}
