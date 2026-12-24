package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCartridgeState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge.Shown;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.GameBoyCartridgeInspectorFace.Meaning;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * What the «Cartucho Game Boy» shows on its label (mockup 2026-12-23), in local pixels, upright: the game's title, the
 * controller with the sizes, the banks now (the switchable one marked), the RAM, MBC1's mode, the last write to a
 * register in the bus lines' words, and the linked file's name. A block of fixed size; the part puts it in its label
 * and Propiedades draws it alone. Colours come from the scheme each time, never kept.
 */
final class GameBoyCartridgeFace {

    /** The block the content is drawn in. */
    static final double CONTENT_WIDTH = 188;
    static final double CONTENT_HEIGHT = 178;
    private static final double TITLE_ROW = 16;
    private static final float TITLE_SIZE = 12f;
    private static final double SUMMARY_ROW = 32;
    private static final double SEPARATOR_ROW = 43;
    private static final double FIRST_ROW = 60;
    private static final double ROW_STEP = 18;
    private static final double RANGE_COLUMN = 8;
    private static final double VALUE_COLUMN = 84;
    private static final double MARK_WIDTH = 3;
    private static final double MARK_HEIGHT = 12;
    private static final double MARK_COLUMN = 2;
    private static final double WRITE_ROW = 138;
    private static final double FILE_ROW = 162;
    private static final double NOTES_STEP = 10;
    private static final double FILE_ICON_WIDTH = 8;
    private static final double FILE_ICON_HEIGHT = 11;
    private static final double FILE_TEXT_COLUMN = 20;
    private static final double LEFT = 8;
    private static final float ROW_SIZE = 9f;
    private static final float RANGE_SIZE = 8f;
    private static final int MODE_ROW = 3;
    private static final GameBoyCartridgeState SAMPLE = new GameBoyCartridgeState(
            new GameBoyCartridge(new byte[0], GameBoyCartridge.Choice.HEADER).shown(), false, false, false, false);

    private GameBoyCartridgeFace() {
    }

    /** What the palette and a part nobody simulates show: an empty cartridge. */
    static GameBoyCartridgeState sample() {
        return SAMPLE;
    }

    /** Paints the label's content for {@code shown}; {@code title} stands for a game with no title. */
    static void paintContent(Graphics2D graphics, GameBoyCartridgeState shown, String title, String fileName,
                             ColorScheme scheme) {
        Shown banks = shown.shown();
        String name = GameBoyCartridgeTexts.title(banks, title);
        float titleSize = GameBoyCorePanels.fitted(graphics, name, TITLE_SIZE, true, CONTENT_WIDTH - 2 * LEFT);
        GameBoyCorePanels.text(graphics, name, CONTENT_WIDTH / 2, TITLE_ROW, titleSize, scheme.text(),
                PainterSupport.ALIGN_CENTER, true);
        String summary = GameBoyCartridgeTexts.summary(banks);
        GameBoyCorePanels.text(graphics, summary, CONTENT_WIDTH / 2, SUMMARY_ROW,
                GameBoyCorePanels.fitted(graphics, summary, RANGE_SIZE, false, CONTENT_WIDTH - 2 * LEFT),
                GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_CENTER, false);
        graphics.setColor(GameBoyCorePanels.dim(scheme));
        graphics.draw(new Line2D.Double(LEFT, SEPARATOR_ROW, CONTENT_WIDTH - LEFT, SEPARATOR_ROW));
        rows(graphics, banks, scheme);
        bottom(graphics, shown, fileName, scheme);
    }

    private static void rows(Graphics2D graphics, Shown banks, ColorScheme scheme) {
        row(graphics, 0, "0000–3FFF", GameBoyCartridgeTexts.bank(banks, banks.fixedRomBank()), null, scheme);
        row(graphics, 1, "4000–7FFF", GameBoyCartridgeTexts.bank(banks, banks.switchableRomBank()),
                GameBoyCartridgeInspectorFace.color(Meaning.BANK, scheme), scheme);
        row(graphics, 2, "A000–BFFF", GameBoyCartridgeTexts.ram(banks), null, scheme);
        String mode = GameBoyCartridgeTexts.mode(banks);
        if (!mode.isEmpty()) {
            row(graphics, MODE_ROW, Messages.text("gameBoyCartridge.face.mode"), mode, null, scheme);
        }
    }

    private static void row(Graphics2D graphics, int index, String label, String value, Color mark,
                            ColorScheme scheme) {
        double y = FIRST_ROW + index * ROW_STEP;
        GameBoyCorePanels.text(graphics, label, RANGE_COLUMN, y, RANGE_SIZE, GameBoyCorePanels.dim(scheme),
                PainterSupport.ALIGN_LEFT, false);
        boolean marked = mark != null;
        if (marked) {
            swatch(graphics, mark, y);
        }
        GameBoyCorePanels.text(graphics, value, VALUE_COLUMN, y,
                GameBoyCorePanels.fitted(graphics, value, ROW_SIZE, false, CONTENT_WIDTH - VALUE_COLUMN - LEFT),
                marked ? GameBoyCorePanels.readable(mark, scheme) : scheme.text(), PainterSupport.ALIGN_LEFT, marked);
    }

    /** The small solid bar that marks a highlighted line at its left edge. */
    private static void swatch(Graphics2D graphics, Color color, double y) {
        graphics.setColor(color);
        graphics.fill(new Rectangle2D.Double(MARK_COLUMN, y - MARK_HEIGHT / 2, MARK_WIDTH, MARK_HEIGHT));
    }

    private static void bottom(Graphics2D graphics, GameBoyCartridgeState shown, String fileName,
                               ColorScheme scheme) {
        List<String> notes = GameBoyCartridgeTexts.notes(shown);
        if (notes.isEmpty()) {
            lastWrite(graphics, shown.shown(), scheme);
        } else {
            List<String> lines = GameBoyCorePanels.wrapped(graphics, String.join(" · ", notes),
                    GameBoyCorePanels.LETTER_SIZE, false, CONTENT_WIDTH - 2 * LEFT);
            for (int index = 0; index < lines.size(); index++) {
                GameBoyCorePanels.text(graphics, lines.get(index), LEFT, WRITE_ROW - NOTES_STEP + index * NOTES_STEP,
                        GameBoyCorePanels.LETTER_SIZE, GameBoyCorePanels.stopped(scheme), PainterSupport.ALIGN_LEFT,
                        false);
            }
        }
        file(graphics, fileName, scheme);
    }

    private static void lastWrite(Graphics2D graphics, Shown banks, ColorScheme scheme) {
        String write = GameBoyCartridgeTexts.lastWrite(banks.registers());
        boolean written = banks.registers().lastAddress() >= 0;
        Color color = GameBoyCartridgeInspectorFace.color(Meaning.WRITE, scheme);
        if (written) {
            swatch(graphics, color, WRITE_ROW);
        }
        GameBoyCorePanels.text(graphics, write, LEFT, WRITE_ROW, GameBoyCorePanels.fitted(graphics, write, ROW_SIZE,
                true, CONTENT_WIDTH - 2 * LEFT), written ? GameBoyCorePanels.readable(color, scheme)
                : GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_LEFT, true);
    }

    /** A sheet with its top-right corner folded, {@link #FILE_ICON_WIDTH} by {@link #FILE_ICON_HEIGHT}. */
    private static Path2D.Double fileIcon(double left, double top) {
        Path2D.Double sheet = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        double fold = FILE_ICON_WIDTH * 3 / 8;
        sheet.moveTo(left, top);
        sheet.lineTo(left + FILE_ICON_WIDTH - fold, top);
        sheet.lineTo(left + FILE_ICON_WIDTH, top + fold);
        sheet.lineTo(left + FILE_ICON_WIDTH, top + FILE_ICON_HEIGHT);
        sheet.lineTo(left, top + FILE_ICON_HEIGHT);
        sheet.closePath();
        sheet.moveTo(left + FILE_ICON_WIDTH - fold, top);
        sheet.lineTo(left + FILE_ICON_WIDTH - fold, top + fold);
        sheet.lineTo(left + FILE_ICON_WIDTH, top + fold);
        sheet.closePath();
        return sheet;
    }

    /** The file's icon and name (or «sin archivo») in the memories' read colour. */
    private static void file(Graphics2D graphics, String fileName, ColorScheme scheme) {
        Color color = GameBoyCartridgeInspectorFace.color(Meaning.FILE, scheme);
        graphics.setColor(color);
        graphics.fill(fileIcon(LEFT, FILE_ROW - FILE_ICON_HEIGHT / 2));
        String line = GameBoyCartridgeTexts.fileLine(fileName);
        GameBoyCorePanels.text(graphics, line, FILE_TEXT_COLUMN, FILE_ROW, GameBoyCorePanels.fitted(graphics, line,
                ROW_SIZE, false, CONTENT_WIDTH - FILE_TEXT_COLUMN - LEFT),
                fileName.isBlank() ? GameBoyCorePanels.dim(scheme) : GameBoyCorePanels.readable(color, scheme),
                PainterSupport.ALIGN_LEFT, false);
    }
}
