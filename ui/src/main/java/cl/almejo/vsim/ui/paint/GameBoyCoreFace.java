package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Core;
import cl.almejo.vsim.core.computer.sm83.Sm83Disassembler;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static cl.almejo.vsim.ui.paint.GameBoyCorePanels.LETTER_SIZE;

/**
 * What the «Núcleo Game Boy (SM83)» shows inside its body, in local pixels of the face, upright (the approved drawing,
 * mockup 2026-12-19, and spec §12): the title; the «Instrucción» panel (its address, its name, one dot per cycle with
 * the current one lit and, after a small «BUS» tag, what the bus did in this cycle in the pins' names, «RD 0006 → 48»,
 * and, dim under it, what the pins announce for the next one, «sigue: RD 0007») and, unless compact, the registers,
 * the flags and the pointers. A stopped core says «Detenido» and why in the instruction panel and lights nothing.
 *
 * <p>A face is as wide as the body (the part upright) or as tall (the part turned a quarter, which paints it in the
 * frame turned back): a wide face puts the registers beside the flags and the pointers, a narrow one stacks every
 * panel in one column and wraps what does not fit. The inspector paints the wide face, scaled.
 */
final class GameBoyCoreFace {

    /** The body's width in local pixels; the panels are centred in it. */
    static final double BODY_WIDTH = GameBoyCoreTypes.WIDTH * PainterSupport.UNIT;
    /** The height of the body with the registers and without them. */
    static final double FULL_HEIGHT = GameBoyCoreTypes.FULL_HEIGHT * PainterSupport.UNIT;
    static final double COMPACT_HEIGHT = GameBoyCoreTypes.COMPACT_HEIGHT * PainterSupport.UNIT;
    /** The room the pins' names take along the top and the bottom edge of a stacked face (two lines of names). */
    static final double LABEL_STRIP = 26;
    /** A face narrower than this stacks its panels. */
    private static final double WIDE_FROM = 300;
    private static final double SIDE_ROOM = 62;
    /** Where the panels start in a wide face: the room for the pins' names is left of it. */
    static final double PANELS_LEFT = SIDE_ROOM;
    private static final double STACKED_SIDE = 10;
    private static final double TITLE_ROW = 13;
    private static final double STACKED_TITLE_ROW = LABEL_STRIP + 8;
    static final double INSTRUCTION_TOP = 26;
    private static final double STACKED_INSTRUCTION_TOP = STACKED_TITLE_ROW + 12;
    private static final double PANEL_GAP = 6;
    /**
     * The gap between the instruction panel and the registers in a wide face: two pixels more than between stacked
     * panels, as in the approved drawing.
     */
    private static final double WIDE_PANELS_GAP = PANEL_GAP + 2;
    private static final double ADDRESS_LEFT = 10;
    private static final double NAME_LEFT = 56;
    private static final double TEXT_RIGHT_MARGIN = 10;
    private static final double BUS_TAG_LEFT = 8;
    private static final double BUS_TAG_WIDTH = 30;
    private static final double BUS_TAG_HEIGHT = 14;
    private static final double BUS_TEXT_LEFT = 46;
    private static final double DOT_RADIUS = 4.5;
    private static final double DOT_STEP = 14;
    private static final double DOT_RIGHT = 12;
    private static final double LINE_STEP = 14;
    /** The rows of a wide instruction panel, from its top: the panel's height, and the centre of each row. */
    private static final double WIDE_HEIGHT = 88;
    private static final double WIDE_LINE_ROW = 40;
    private static final double WIDE_DOT_ROW = 33;
    private static final double WIDE_REASON_ROW = 62;
    private static final double WIDE_BUS_ROW = 63;
    private static final double WIDE_NEXT_ROW = 77;
    private static final double WIDE_NOTE_ROW = 9;
    /** The room a wide panel's title takes from its notes' line, which are right-aligned. */
    private static final double NOTES_TITLE_ROOM = 90;
    /** Where the registers' panels start in a wide face: under the instruction panel. */
    static final double WIDE_PANELS_TOP = INSTRUCTION_TOP + WIDE_HEIGHT + WIDE_PANELS_GAP;
    /** The bottom of the registers' panels in a wide face: the lowest thing it draws. */
    static final double WIDE_PANELS_BOTTOM = WIDE_PANELS_TOP + GameBoyCoreRegisters.REGISTERS_HEIGHT;
    /** The room the title leaves free of the face's width, and the notes' distance from a wide panel's right edge. */
    private static final double TITLE_MARGIN = 8;
    private static final double NOTE_RIGHT_MARGIN = 8;
    /** The same in a stacked one, where each row has its own line: the steps between them. */
    private static final double STACKED_NOTE_ROW = 27;
    private static final double NOTE_STEP = 10;
    private static final double NOTES_GAP = 4;
    private static final double LINE_GAP = 18;
    private static final double TAG_GAP = 17;
    private static final double ACCESS_GAP = 14;
    private static final double PANEL_BOTTOM = 10;
    private static final float FACE_TITLE_SIZE = 11f;
    private static final float ADDRESS_SIZE = 12f;
    private static final float NAME_SIZE = 13f;
    private static final float BUS_SIZE = 10.5f;
    private static final float NEXT_SIZE = 8.5f;
    private static final float NOTE_SIZE = 7f;
    private static final int FIRST_ADDRESS_DIGITS = 4;
    /** The name of the instruction before the first cycle, and what joins the notes of several undefined inputs. */
    private static final String NO_INSTRUCTION = "—";
    private static final String NOTES_SEPARATOR = " · ";
    private static final BasicStroke DOT_STROKE = new BasicStroke(1f);
    private static final BasicStroke TAG_STROKE = new BasicStroke(1f);
    private static final GameBoyCoreState SAMPLE = new GameBoyCoreState(
            new Sm83Core(Sm83Options.defaults()).state(), 0, new Sm83Access(0, 0, Sm83Access.Kind.READ), false, false,
            false);

    private GameBoyCoreFace() {
    }

    /**
     * The area a face is painted in: {@code width} × {@code height} pixels, with the registers (full) or without
     * (compact), and with the bus lines or without.
     */
    record Frame(double width, double height, boolean registers, boolean bus) {

        /** Whether the panels are stacked in one column: the face is too narrow for the registers beside the rest. */
        boolean stacked() {
            return width < WIDE_FROM;
        }
    }

    /**
     * The instruction panel's texts, already cut to its width, and the centre of each row from the panel's top:
     * the undefined inputs, why it stopped, the bus access of this cycle and the one that follows (one line, shrunk
     * to fit).
     */
    private record Content(List<String> notes, Optional<String> mark, List<String> reason, List<String> access,
                           Optional<String> next, Rows rows) {
    }

    /** Where each row of the instruction panel is, from its top, and how tall the panel is. */
    private record Rows(double height, double notes, double address, double name, double dots, double reason,
                        double tag, double access, double next) {
    }

    /** What the palette and a part nobody simulates show: the core as it is after a reset. */
    static GameBoyCoreState sample() {
        return SAMPLE;
    }

    /** Paints the face in {@code frame} for {@code shown}; {@code graphics} is upright, origin at its corner. */
    static void paint(Graphics2D graphics, String title, Frame frame, GameBoyCoreState shown, ColorScheme scheme) {
        float titleSize = GameBoyCorePanels.fitted(graphics, title, FACE_TITLE_SIZE, false,
                frame.width() - TITLE_MARGIN);
        GameBoyCorePanels.text(graphics, title, frame.width() / 2, frame.stacked() ? STACKED_TITLE_ROW : TITLE_ROW,
                titleSize, scheme.text(), PainterSupport.ALIGN_CENTER, false);
        paintPanels(graphics, frame, shown, scheme);
    }

    /**
     * Paints the panels of the face in {@code frame}, without the title: what Propiedades shows. In a wide frame they
     * take {@link #PANELS_LEFT} … width − {@link #PANELS_LEFT} across and {@link #INSTRUCTION_TOP} …
     * {@link #WIDE_PANELS_BOTTOM} down.
     */
    static void paintPanels(Graphics2D graphics, Frame frame, GameBoyCoreState shown, ColorScheme scheme) {
        double left = frame.stacked() ? STACKED_SIDE : SIDE_ROOM;
        Content content = content(graphics, frame, shown, frame.width() - 2 * left);
        Rectangle2D panel = new Rectangle2D.Double(left, frame.stacked() ? STACKED_INSTRUCTION_TOP : INSTRUCTION_TOP,
                frame.width() - 2 * left, content.rows().height());
        GameBoyCorePanels.panel(graphics, panel, Messages.text("gameBoyCore.face.instruction"), scheme);
        warnings(graphics, panel, content, frame, scheme);
        if (shown.state().problem() != null) {
            stopped(graphics, panel, content, scheme);
        } else {
            instruction(graphics, panel, content, frame, shown, scheme);
        }
        if (frame.registers()) {
            GameBoyCoreRegisters.paint(graphics, panel, frame.stacked() ? panel.getMaxY() + PANEL_GAP : -1, shown,
                    scheme);
        }
    }

    /** The name of the instruction in progress; «—» before the first cycle. */
    static String nameOf(Sm83State state) {
        return state.instruction().cycles() == 0 ? NO_INSTRUCTION : Sm83Disassembler.name(state);
    }

    /** What the bus line says: the access, or that the core waits for an interrupt (it makes no access then). */
    static String busText(GameBoyCoreState shown) {
        return switch (shown.state().mode()) {
            case HALTED -> Messages.text("gameBoyCore.bus.halted");
            case STOPPED -> Messages.text("gameBoyCore.bus.stopped");
            default -> GameBoyCoreTexts.access(shown.access());
        };
    }

    /** What the dim line under it says the pins announce for the next cycle; none while it waits or is stopped. */
    static Optional<String> nextText(GameBoyCoreState shown) {
        boolean running = shown.state().mode() == Sm83State.Mode.RUNNING;
        return running ? Optional.of(GameBoyCoreTexts.next(shown.next())) : Optional.empty();
    }

    private static Content content(Graphics2D graphics, Frame frame, GameBoyCoreState shown, double panelWidth) {
        boolean stacked = frame.stacked();
        double room = stacked ? panelWidth - ADDRESS_LEFT - TEXT_RIGHT_MARGIN : Double.MAX_VALUE;
        Optional<String> mark = shown.busReleased() ? Optional.of(Messages.text("gameBoyCore.face.busReleased"))
                : Optional.empty();
        List<String> notes = notes(graphics, shown, stacked ? mark : Optional.empty(),
                stacked ? panelWidth - 2 * STACKED_SIDE : panelWidth - NOTES_TITLE_ROOM);
        boolean stopped = shown.state().problem() != null;
        List<String> reason = stopped ? GameBoyCorePanels.wrapped(graphics,
                GameBoyCoreTexts.reason(shown.state().problem()), BUS_SIZE, false, room) : List.of();
        List<String> access = frame.bus() && !stopped
                ? GameBoyCorePanels.wrapped(graphics, busText(shown), BUS_SIZE, true, room) : List.of();
        Optional<String> next = frame.bus() && !stopped ? nextText(shown) : Optional.empty();
        Rows rows = stacked ? stackedRows(notes.size(), reason, access, next) : wideRows();
        return new Content(notes, stacked ? Optional.empty() : mark, reason, access, next, rows);
    }

    private static Rows wideRows() {
        return new Rows(WIDE_HEIGHT, WIDE_NOTE_ROW, WIDE_LINE_ROW, WIDE_LINE_ROW, WIDE_DOT_ROW,
                WIDE_REASON_ROW, WIDE_BUS_ROW, WIDE_BUS_ROW, WIDE_NEXT_ROW);
    }

    /** Every row has its own line, one after the other; a text cut in several lines pushes the rest down. */
    private static Rows stackedRows(int noteLines, List<String> reason, List<String> access,
                                    Optional<String> next) {
        double address = STACKED_NOTE_ROW + NOTES_GAP + NOTE_STEP * noteLines;
        double name = address + LINE_GAP;
        double dots = name + LINE_GAP;
        double tag = dots + TAG_GAP;
        double accessTop = tag + ACCESS_GAP;
        double nextTop = accessTop + LINE_STEP * access.size() + 1;
        double nextHeight = next.isPresent() ? LINE_STEP : 0;
        double end = reason.isEmpty() ? nextTop + nextHeight : name + LINE_STEP * reason.size();
        return new Rows(end + PANEL_BOTTOM, STACKED_NOTE_ROW, address, name, dots, name, tag, accessTop, nextTop);
    }

    /**
     * The notes about undefined inputs and lost accesses, as many to a line as fit {@code room}; {@code mark} (the
     * released bus, in a stacked face, where there is no spare corner for it) goes first.
     */
    private static List<String> notes(Graphics2D graphics, GameBoyCoreState shown, Optional<String> mark,
                                      double room) {
        List<String> notes = new ArrayList<>();
        mark.ifPresent(notes::add);
        if (shown.clockUndefined()) {
            notes.add(Messages.text("gameBoyCore.face.clockUndefined"));
        }
        if (shown.resetUndefined()) {
            notes.add(Messages.text("gameBoyCore.face.resetUndefined"));
        }
        if (shown.interruptsUndefined()) {
            notes.add(Messages.text("gameBoyCore.face.interruptsUndefined"));
        }
        if (shown.dmaUndefined()) {
            notes.add(Messages.text("gameBoyCore.face.dmaUndefined"));
        }
        if (shown.state().busDuringDmaAddress() != Sm83State.NO_ADDRESS) {
            notes.add(Messages.format("gameBoyCore.face.busLost", GameBoyCoreTexts.hex(
                    shown.state().busDuringDmaAddress(), FIRST_ADDRESS_DIGITS)));
        }
        if (notes.isEmpty()) {
            return List.of();
        }
        return packed(graphics, notes, room);
    }

    /** {@code notes} joined with a separator, starting a new line when the next one would pass {@code room}. */
    private static List<String> packed(Graphics2D graphics, List<String> notes, double room) {
        List<String> lines = new ArrayList<>();
        String current = "";
        for (String note : notes) {
            String joined = current.isEmpty() ? note : current + NOTES_SEPARATOR + note;
            if (!current.isEmpty() && GameBoyCorePanels.width(graphics, joined, LETTER_SIZE, false) > room) {
                lines.add(current);
                current = note;
            } else {
                current = joined;
            }
        }
        lines.add(current);
        return lines;
    }

    private static void instruction(Graphics2D graphics, Rectangle2D panel, Content content, Frame frame,
                                    GameBoyCoreState shown, ColorScheme scheme) {
        Sm83State state = shown.state();
        double left = panel.getX();
        double top = panel.getY();
        Rows rows = content.rows();
        int address = state.instruction().cycles() == 0 ? state.registers().pc() : state.instruction().address();
        GameBoyCorePanels.text(graphics, GameBoyCoreTexts.hex(address, FIRST_ADDRESS_DIGITS), left + ADDRESS_LEFT,
                top + rows.address(), ADDRESS_SIZE, GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_LEFT, true);
        double nameLeft = frame.stacked() ? ADDRESS_LEFT : NAME_LEFT;
        double dotsWidth = frame.stacked() ? 0 : state.instruction().cycles() * DOT_STEP + DOT_RIGHT;
        String name = nameOf(state);
        GameBoyCorePanels.text(graphics, name, left + nameLeft, top + rows.name(), GameBoyCorePanels.fitted(graphics,
                        name, NAME_SIZE, true, panel.getWidth() - nameLeft - TEXT_RIGHT_MARGIN - dotsWidth),
                scheme.text(), PainterSupport.ALIGN_LEFT, true);
        dots(graphics, panel, rows, state, scheme);
        if (!content.access().isEmpty()) {
            busLines(graphics, panel, content, frame, shown, scheme);
        }
    }

    /**
     * One dot per cycle of the instruction, from the right edge: done ones filled dim, the current lit,
     * the rest hollow.
     */
    private static void dots(Graphics2D graphics, Rectangle2D panel, Rows rows, Sm83State state,
                             ColorScheme scheme) {
        int total = state.instruction().cycles();
        for (int cycle = 1; cycle <= total; cycle++) {
            double centerX = panel.getMaxX() - DOT_RIGHT - (total - cycle) * DOT_STEP;
            Ellipse2D dot = new Ellipse2D.Double(centerX - DOT_RADIUS, panel.getY() + rows.dots() - DOT_RADIUS,
                    2 * DOT_RADIUS, 2 * DOT_RADIUS);
            Color color = cycle == state.instruction().cycle() ? GameBoyCorePanels.lit(scheme)
                    : GameBoyCorePanels.dim(scheme);
            graphics.setColor(color);
            if (cycle <= state.instruction().cycle()) {
                graphics.fill(dot);
            }
            graphics.setStroke(DOT_STROKE);
            graphics.draw(dot);
        }
    }

    /**
     * «BUS» in a small tag, then «RD 0006 → 48» in the read colour, «WR FFFC ← 0A» in the write one, or the internal
     * cycle, and under it, dim, what the pins announce next («sigue: RD 0007»). The tag sits beside the text in a wide
     * face and above it in a stacked one.
     */
    private static void busLines(Graphics2D graphics, Rectangle2D panel, Content content, Frame frame,
                                 GameBoyCoreState shown, ColorScheme scheme) {
        Rows rows = content.rows();
        busTag(graphics, panel.getX() + BUS_TAG_LEFT, panel.getY() + rows.tag(), scheme);
        double textLeft = panel.getX() + (frame.stacked() ? ADDRESS_LEFT : BUS_TEXT_LEFT);
        Color color = switch (shown.access().kind()) {
            case READ -> GameBoyCorePanels.readable(GameBoyCorePanels.read(scheme), scheme);
            case WRITE -> GameBoyCorePanels.readable(GameBoyCorePanels.write(scheme), scheme);
            case NONE -> GameBoyCorePanels.dim(scheme);
        };
        lines(graphics, content.access(), textLeft, panel.getY() + rows.access(), BUS_SIZE, color);
        content.next().ifPresent(next -> nextLine(graphics, next, panel, textLeft, rows, scheme));
    }

    /** The dim line with what the pins announce next, shrunk to fit the panel. */
    private static void nextLine(Graphics2D graphics, String next, Rectangle2D panel, double textLeft, Rows rows,
                                 ColorScheme scheme) {
        float size = GameBoyCorePanels.fitted(graphics, next, NEXT_SIZE, true,
                panel.getMaxX() - textLeft - TEXT_RIGHT_MARGIN);
        GameBoyCorePanels.text(graphics, next, textLeft, panel.getY() + rows.next() + 1, size,
                GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_LEFT, true);
    }

    /** {@code lines}, monospaced, one under the other from {@code top}. */
    private static void lines(Graphics2D graphics, List<String> lines, double left, double top, float size,
                              Color color) {
        for (int line = 0; line < lines.size(); line++) {
            GameBoyCorePanels.text(graphics, lines.get(line), left, top + 1 + line * LINE_STEP, size, color,
                    PainterSupport.ALIGN_LEFT, true);
        }
    }

    private static void busTag(Graphics2D graphics, double left, double centerY, ColorScheme scheme) {
        graphics.setColor(GameBoyCorePanels.dim(scheme));
        graphics.setStroke(TAG_STROKE);
        graphics.draw(new RoundRectangle2D.Double(left, centerY - BUS_TAG_HEIGHT / 2 + 1, BUS_TAG_WIDTH,
                BUS_TAG_HEIGHT, 3, 3));
        GameBoyCorePanels.text(graphics, Messages.text("gameBoyCore.face.bus"), left + BUS_TAG_WIDTH / 2, centerY + 1,
                NOTE_SIZE, GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_CENTER, false);
    }

    private static void stopped(Graphics2D graphics, Rectangle2D panel, Content content, ColorScheme scheme) {
        Color red = GameBoyCorePanels.readable(GameBoyCorePanels.stopped(scheme), scheme);
        GameBoyCorePanels.text(graphics, Messages.text("gameBoyCore.face.stopped"), panel.getX() + ADDRESS_LEFT,
                panel.getY() + content.rows().address(), ADDRESS_SIZE + 2, red, PainterSupport.ALIGN_LEFT, true);
        for (int line = 0; line < content.reason().size(); line++) {
            GameBoyCorePanels.text(graphics, content.reason().get(line), panel.getX() + ADDRESS_LEFT,
                    panel.getY() + content.rows().reason() + line * LINE_STEP, BUS_SIZE, red,
                    PainterSupport.ALIGN_LEFT, false);
        }
    }

    /**
     * «bus suelto: DMA» in a wide face: the video owns the bus now; plain text, it is not a problem. At the right end
     * of the title's row, where the notes do not reach.
     */
    private static void releasedMark(Graphics2D graphics, String mark, Frame frame, ColorScheme scheme) {
        GameBoyCorePanels.text(graphics, mark, frame.width() - NOTE_RIGHT_MARGIN, TITLE_ROW, LETTER_SIZE,
                scheme.text(), PainterSupport.ALIGN_RIGHT, false);
    }

    /**
     * The inputs the core read as something else than a 0 or a 1: at the strip's right end of a wide face, under the
     * strip of a stacked one.
     */
    private static void warnings(Graphics2D graphics, Rectangle2D panel, Content content, Frame frame,
                                 ColorScheme scheme) {
        content.mark().ifPresent(mark -> releasedMark(graphics, mark, frame, scheme));
        Color color = GameBoyCorePanels.readable(scheme.warning(), scheme);
        for (int line = 0; line < content.notes().size(); line++) {
            double y = panel.getY() + content.rows().notes() + NOTE_STEP * line;
            String note = content.notes().get(line);
            if (frame.stacked()) {
                GameBoyCorePanels.text(graphics, note, panel.getX() + ADDRESS_LEFT, y, LETTER_SIZE, color,
                        PainterSupport.ALIGN_LEFT, false);
            } else {
                GameBoyCorePanels.text(graphics, note, panel.getMaxX() - NOTE_RIGHT_MARGIN, y, LETTER_SIZE, color,
                        PainterSupport.ALIGN_RIGHT, false);
            }
        }
    }
}
