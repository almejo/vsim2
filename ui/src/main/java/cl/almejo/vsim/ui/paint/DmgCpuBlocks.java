package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyVideoPartState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters;
import cl.almejo.vsim.core.computer.sm83.Sm83HighRam;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * The four blocks of the «DMG-CPU»'s face, each drawn by the loose part's own face at the block's top left corner,
 * with what the chip adds beside it: IME, the video's twelve registers, IE and the eight buttons. A narrow video or
 * system block («Completa») leaves out the column at its right, the registers and the buttons' panel.
 */
final class DmgCpuBlocks {

    /** The column at the right of the video's and the system's blocks. */
    private static final double SIDE_LEFT = 200;
    private static final double SIDE_WIDTH = 140;
    private static final double TITLE_RIGHT_MARGIN = 8;
    private static final double VIDEO_PANEL_HEIGHT = 186;
    private static final double FIRST_REGISTER_ROW = 28;
    private static final double REGISTER_STEP = 13;
    private static final double SIDE_INSET = 10;
    private static final float VALUE_SIZE = 9.5f;
    private static final double CONTROL_HEIGHT = 166;
    private static final double FIRST_BUTTON_ROW = 30;
    private static final double BUTTON_STEP = 16;
    private static final double BUTTON_LAMP_LEFT = 14;
    private static final double BUTTON_NAME_LEFT = 26;
    private static final double BIOS_ROW = 182;
    private static final int BUTTONS = 8;
    private static final int BYTE_DIGITS = 2;

    private DmgCpuBlocks() {
    }

    /** Paints {@code block} of {@code width} pixels with its top left corner at the graphics' origin. */
    static void paint(Graphics2D graphics, DmgCpuBlock block, DmgCpuState shown, Listening listening,
                      double width, ColorScheme scheme) {
        Graphics2D content = (Graphics2D) graphics.create();
        try {
            switch (block) {
                case CORE -> core(content, shown, width, scheme);
                case VIDEO -> video(content, shown.video(), width, scheme);
                case SOUND -> GameBoySoundFace.paintBlock(content, shown.sound(), listening, width, scheme);
                case SYSTEM -> system(content, shown, width, scheme);
            }
        } finally {
            content.dispose();
        }
    }

    private static void core(Graphics2D graphics, DmgCpuState shown, double width, ColorScheme scheme) {
        GameBoyCoreFace.paintBlock(graphics, shown.core(), width, scheme);
        boolean enabled = shown.core().state().ime();
        PartPanels.text(graphics, Messages.format("dmgCpu.face.ime", enabled ? 1 : 0), width - TITLE_RIGHT_MARGIN,
                GameBoyCoreFace.FLAGS_PANEL_TOP + PartPanels.TITLE_STRIP / 2, PartPanels.PANEL_TITLE_SIZE,
                enabled ? scheme.text() : PartPanels.dim(scheme), PainterSupport.ALIGN_RIGHT, false);
    }

    /** Whether a block {@code width} pixels across has room for the column at its right. */
    private static boolean hasSideColumn(double width) {
        return width >= SIDE_LEFT + SIDE_WIDTH;
    }

    private static void video(Graphics2D graphics, GameBoyVideoPartState video, double width, ColorScheme scheme) {
        GameBoyVideoFace.paint(graphics, video, scheme);
        if (hasSideColumn(width)) {
            registers(graphics, video, scheme);
        }
    }

    private static void registers(Graphics2D graphics, GameBoyVideoPartState video, ColorScheme scheme) {
        PartPanels.panel(graphics, new Rectangle2D.Double(SIDE_LEFT, 0, SIDE_WIDTH, VIDEO_PANEL_HEIGHT),
                Messages.text("gameBoyCore.face.registers"), scheme);
        for (int address = GameBoyVideoRegisters.FIRST; address <= GameBoyVideoRegisters.LAST; address++) {
            double row = FIRST_REGISTER_ROW + (address - GameBoyVideoRegisters.FIRST) * REGISTER_STEP;
            PartPanels.text(graphics, GameBoyVideoTexts.registerName(address), SIDE_LEFT + SIDE_INSET, row,
                    PartPanels.SMALL_SIZE, PartPanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
            PartPanels.text(graphics, GameBoyCoreTexts.hex(video.video().register(address), BYTE_DIGITS),
                    SIDE_LEFT + SIDE_WIDTH - SIDE_INSET, row, VALUE_SIZE, scheme.text(), PainterSupport.ALIGN_RIGHT,
                    true);
        }
    }

    private static void system(Graphics2D graphics, DmgCpuState shown, double width, ColorScheme scheme) {
        graphics.translate(0, -GameBoySystemFace.TIMER_TOP);
        GameBoySystemFace.paintContentInBlock(graphics, shown.system(), scheme);
        Sm83HighRam highRam = shown.core().state().highRam();
        GameBoySystemFace.paintEnabledColumn(graphics, highRam == null ? 0 : highRam.interruptEnable(), scheme);
        if (hasSideColumn(width)) {
            control(graphics, shown.system(), scheme);
        }
    }

    private static void control(Graphics2D graphics, GameBoySystemState system, ColorScheme scheme) {
        double top = GameBoySystemFace.TIMER_TOP;
        PartPanels.panel(graphics, new Rectangle2D.Double(SIDE_LEFT, top, SIDE_WIDTH, CONTROL_HEIGHT),
                Messages.text("dmgCpu.face.control"), scheme);
        for (int bit = 0; bit < BUTTONS; bit++) {
            double row = top + FIRST_BUTTON_ROW + bit * BUTTON_STEP;
            boolean held = (system.buttons() >> bit & 1) != 0;
            GameBoySystemFace.lamp(graphics, SIDE_LEFT + BUTTON_LAMP_LEFT, row, held, scheme);
            PartPanels.text(graphics, GameBoySystemTexts.buttonName(bit), SIDE_LEFT + BUTTON_NAME_LEFT, row,
                    PartPanels.SMALL_SIZE, held ? scheme.text() : PartPanels.dim(scheme), PainterSupport.ALIGN_LEFT,
                    false);
        }
        PartPanels.text(graphics, Messages.text(system.registers().biosOn() ? "dmgCpu.face.biosOn"
                        : "dmgCpu.face.biosOff"), SIDE_LEFT + BUTTON_LAMP_LEFT - SIDE_INSET / 2, top + BIOS_ROW,
                PartPanels.SMALL_SIZE, PartPanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
    }
}
