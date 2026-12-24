package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.computer.w65c02.W65c02Access;
import cl.almejo.vsim.core.computer.w65c02.W65c02Core;
import cl.almejo.vsim.core.computer.w65c02.W65c02State;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * The face of the «CPU 6502 (W65C02S)» (drawing approved 2026-12-24), in its upright frame: the title and the CPU
 * buttons, the instruction with its cycles, its address as it is put together and what the bus does, and under it the
 * registers and the flags ({@link Cpu6502Registers}). A face too narrow for the title beside the buttons (the part
 * turned a quarter) puts them on two rows; one narrower still (turned and compact) gives every text its own row.
 */
final class Cpu6502Face {

    /** The panels' width in the upright part, and the room for the pins' names at each side. */
    static final double PANELS_WIDTH = 344;
    static final double PANELS_LEFT = 60;
    static final double INSTRUCTION_HEIGHT = 112;
    static final double PANEL_GAP = 6;
    private static final double INSTRUCTION_TOP = 32;
    private static final double TITLE_ROW = 16;
    private static final double BUTTONS_WIDTH = 180;
    private static final double BUTTONS_HEIGHT = 19;
    private static final double BUTTONS_TOP = 6;
    private static final double TITLE_GAP = 8;
    /** A face narrower than this has its title over the buttons; its pins' names go along its top and bottom. */
    private static final double WIDE_FROM = 400;
    private static final double TURNED_SIDE = 10;
    private static final double TURNED_TITLE_ROW = 36;
    private static final double TURNED_BUTTONS_TOP = 48;
    /** A panel narrower than this gives each text its own row. */
    private static final double ONE_TEXT_A_ROW_UNDER = 250;
    /** How much shorter the instruction panel is without the two rows of the bus. */
    private static final double BUS_ROWS = 28;
    private static final double TEXT_LEFT = 10;
    private static final double NAME_LEFT = 52;
    private static final double TEXT_RIGHT = 10;
    private static final double NOTES_LEFT = 90;
    private static final double UNUSED_GAP = 12;
    /** How much taller the panel with a row for each text is: the name, the dots, «no se usa» and the notes. */
    private static final double NARROW_EXTRA = 138;
    private static final float TITLE_SIZE = 11f;
    private static final float ADDRESS_SIZE = 11f;
    private static final float NAME_SIZE = 13f;
    private static final float LINE_SIZE = 9.5f;
    private static final float NEXT_SIZE = 8.5f;
    private static final Cpu6502State SAMPLE = sampleState();

    private Cpu6502Face() {
    }

    /**
     * The area a face is painted in: {@code width} pixels wide, with the registers or without, with the bus lines or
     * without, and with the CPU buttons or without.
     */
    record Frame(double width, boolean registers, boolean bus, boolean buttons) {

        boolean turned() {
            return width < WIDE_FROM;
        }

        /** The instruction panel: the rest goes under it. */
        Rectangle2D instruction() {
            double left = turned() ? TURNED_SIDE : (width - PANELS_WIDTH) / 2;
            double top = !turned() ? INSTRUCTION_TOP : buttons ? TURNED_BUTTONS_TOP + BUTTONS_HEIGHT + PANEL_GAP
                    : TURNED_BUTTONS_TOP;
            double panelWidth = width - 2 * left;
            double height = INSTRUCTION_HEIGHT - (bus ? 0 : BUS_ROWS)
                    + (panelWidth < ONE_TEXT_A_ROW_UNDER ? NARROW_EXTRA : 0);
            return new Rectangle2D.Double(left, top, panelWidth, height);
        }
    }

    /** The centre of each row of the instruction panel, from its top. */
    private record Rows(double address, double name, double dots, double addressing, double bus, double unused,
                        double next, double notes) {

        private static final Rows WIDE = new Rows(36, 36, 35, 56, 78, 78, 97, 9);
        private static final Rows NARROW = new Rows(32, 50, 70, 90, 112, 126, 144, 162);
        private static final Rows NARROW_WITHOUT_BUS = new Rows(32, 50, 70, 90, 112, 126, 144, 112);
    }

    /** What the palette and a part nobody simulates show: the CPU as it is before its first cycle. */
    static Cpu6502State sample() {
        return SAMPLE;
    }

    private static Cpu6502State sampleState() {
        W65c02Core core = new W65c02Core();
        return new Cpu6502State(core.state(), 0, core.lastAccess(), false, false, false, List.of());
    }

    /** The row of the CPU buttons on a face {@code width} pixels wide. */
    static Rectangle2D buttonsRow(double width) {
        if (width < WIDE_FROM) {
            return new Rectangle2D.Double(TURNED_SIDE, TURNED_BUTTONS_TOP, width - 2 * TURNED_SIDE, BUTTONS_HEIGHT);
        }
        return new Rectangle2D.Double((width + PANELS_WIDTH) / 2 - BUTTONS_WIDTH, BUTTONS_TOP, BUTTONS_WIDTH,
                BUTTONS_HEIGHT);
    }

    /** Paints the title and the panels; the buttons are the painter's. */
    static void paint(Graphics2D graphics, String title, Frame frame, Cpu6502State shown, ColorScheme scheme) {
        Rectangle2D instruction = frame.instruction();
        double room = frame.turned() || !frame.buttons() ? instruction.getWidth()
                : buttonsRow(frame.width()).getX() - instruction.getX() - TITLE_GAP;
        PartPanels.text(graphics, title, instruction.getX(), frame.turned() ? TURNED_TITLE_ROW : TITLE_ROW,
                PartPanels.fitted(graphics, title, TITLE_SIZE, false, room), scheme.text(),
                PainterSupport.ALIGN_LEFT, false);
        paintPanels(graphics, frame, shown, scheme);
    }

    /** Paints the panels without the title: what Propiedades shows. */
    static void paintPanels(Graphics2D graphics, Frame frame, Cpu6502State shown, ColorScheme scheme) {
        Rectangle2D panel = frame.instruction();
        PartPanels.panel(graphics, panel, Messages.text("cpu6502.face.instruction"), scheme);
        boolean narrow = panel.getWidth() < ONE_TEXT_A_ROW_UNDER;
        Rows rows = !narrow ? Rows.WIDE : frame.bus() ? Rows.NARROW : Rows.NARROW_WITHOUT_BUS;
        InstructionPanel texts = new InstructionPanel(graphics, panel, rows, narrow, scheme);
        texts.notes(shown);
        switch (shown.state().mode()) {
            case STOPPED_BY_PROBLEM -> texts.stoppedByProblem(shown.state());
            case WAITING -> texts.quiet(shown.state(), "cpu6502.face.waiting", "cpu6502.face.waitingNext");
            case STOPPED -> texts.quiet(shown.state(), "cpu6502.face.halted", "cpu6502.face.haltedNext");
            case RUNNING -> texts.running(shown, frame.bus());
        }
        if (frame.registers()) {
            Cpu6502Registers.paint(graphics, panel, shown, scheme);
        }
    }

    /** The texts of the instruction panel {@code area}, each on its row of {@code rows}. */
    private record InstructionPanel(Graphics2D graphics, Rectangle2D area, Rows rows, boolean narrow,
                                    ColorScheme scheme) {

        /** One text from {@code left} (from the panel's edge), shrunk to end before {@code right}. */
        private void line(String text, double left, double row, float size, Color color, double right) {
            double room = area.getWidth() - left - right;
            PartPanels.text(graphics, text, area.getX() + left, area.getY() + row,
                    PartPanels.fitted(graphics, text, size, true, room), color, PainterSupport.ALIGN_LEFT, true);
        }

        private void line(String text, double row, float size, Color color) {
            line(text, TEXT_LEFT, row, size, color, TEXT_RIGHT);
        }

        /** Where the instruction is, its text and its cycles; an interrupt or a reset is at no address. */
        private void heading(W65c02State state) {
            W65c02State.Sequence sequence = state.sequence();
            boolean instruction = sequence.kind() == W65c02State.Kind.INSTRUCTION;
            if (instruction) {
                line(Cpu6502Texts.word(sequence.address()), rows.address(), ADDRESS_SIZE, PartPanels.dim(scheme));
            }
            double right = narrow ? TEXT_RIGHT : CycleLine.dotsWidth(sequence.cycles());
            line(Cpu6502Texts.name(state), instruction && !narrow ? NAME_LEFT : TEXT_LEFT, rows.name(), NAME_SIZE,
                    scheme.text(), right);
            CycleLine.dots(graphics, area.getMaxX() - CycleLine.DOTS_RIGHT, area.getY() + rows.dots(),
                    sequence.cycle(), sequence.cycles(), scheme);
        }

        private void running(Cpu6502State shown, boolean bus) {
            heading(shown.state());
            if (bus || !shown.held()) {
                line(Cpu6502Texts.addressing(shown.state()), rows.addressing(), LINE_SIZE, PartPanels.dim(scheme));
            }
            if (shown.held()) {
                line(Messages.text("cpu6502.face.held"), bus ? rows.bus() : rows.addressing(), LINE_SIZE,
                        warning());
                if (bus) {
                    line(Messages.format("cpu6502.bus.repeats", Cpu6502Texts.announced(shown.next())), rows.next(),
                            NEXT_SIZE, PartPanels.dim(scheme));
                }
            } else if (bus) {
                busLines(shown);
            }
        }

        /** What the bus did in the last cycle (nothing before the first one) and what the pins show for the next. */
        private void busLines(Cpu6502State shown) {
            if (shown.state().sequence().cycle() > 0) {
                W65c02Access access = shown.state().lastAccess();
                String text = Cpu6502Texts.access(access);
                line(text, rows.bus(), LINE_SIZE, shown.offBus() ? PartPanels.dim(scheme) : busColor(access));
                if (shown.offBus() || !access.used()) {
                    double left = narrow ? TEXT_LEFT
                            : TEXT_LEFT + PartPanels.width(graphics, text, LINE_SIZE, true) + UNUSED_GAP;
                    line(Messages.text(shown.offBus() ? "cpu6502.bus.off" : "cpu6502.bus.unused"), left, rows.unused(),
                            LINE_SIZE, PartPanels.dim(scheme), TEXT_RIGHT);
                }
            }
            line(Messages.format("cpu6502.bus.next", Cpu6502Texts.announced(shown.next())), rows.next(), NEXT_SIZE,
                    PartPanels.dim(scheme));
        }

        private Color busColor(W65c02Access access) {
            if (!access.used()) {
                return PartPanels.dim(scheme);
            }
            return PartPanels.readable(access.kind() == W65c02Access.Kind.READ ? PartPanels.read(scheme)
                    : PartPanels.write(scheme), scheme);
        }

        private Color warning() {
            return PartPanels.readable(scheme.warning(), scheme);
        }

        /** After WAI or STP: why nothing goes on and what would wake it. */
        private void quiet(W65c02State state, String reasonKey, String nextKey) {
            heading(state);
            line(Messages.text(reasonKey), rows.addressing(), LINE_SIZE, warning());
            wrapped(Messages.text(nextKey), rows.addressing() + UNDER, NEXT_SIZE, PartPanels.dim(scheme));
        }

        private void stoppedByProblem(W65c02State state) {
            Color red = PartPanels.readable(PartPanels.stopped(scheme), scheme);
            line(Messages.text("cpu6502.face.stopped"), rows.address(), NAME_SIZE, red);
            wrapped(Cpu6502Texts.reason(state), rows.address() + UNDER, LINE_SIZE, red);
        }

        private void wrapped(String text, double top, float size, Color color) {
            List<String> lines = PartPanels.wrapped(graphics, text, size, true,
                    area.getWidth() - TEXT_LEFT - TEXT_RIGHT);
            for (int index = 0; index < lines.size(); index++) {
                line(lines.get(index), top + index * LINE_STEP, size, color);
            }
        }

        /** The bus let go and the undefined inputs: at the right of the title's strip, or a row for each. */
        private void notes(Cpu6502State shown) {
            List<String> notes = Cpu6502Texts.notes(shown);
            if (notes.isEmpty()) {
                return;
            }
            Color color = shown.undefinedInputs().isEmpty() ? scheme.text() : warning();
            if (!narrow) {
                note(String.join(NOTES_SEPARATOR, notes), rows.notes(), NOTES_LEFT, color);
                return;
            }
            for (int index = 0; index < notes.size(); index++) {
                note(notes.get(index), rows.notes() + index * NOTE_STEP, TEXT_LEFT, color);
            }
        }

        private void note(String text, double row, double left, Color color) {
            double room = area.getWidth() - left - TEXT_RIGHT;
            PartPanels.text(graphics, text, area.getMaxX() - TEXT_RIGHT, area.getY() + row,
                    PartPanels.fitted(graphics, text, PartPanels.SMALL_SIZE, false, room), color,
                    PainterSupport.ALIGN_RIGHT, false);
        }

        private static final String NOTES_SEPARATOR = " · ";
        private static final double NOTE_STEP = 12;
        private static final double UNDER = 20;
        private static final double LINE_STEP = 14;
    }
}
