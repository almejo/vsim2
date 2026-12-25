package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.RiscvCoreState;
import cl.almejo.vsim.core.component.standard.RiscvCoreTypes;
import cl.almejo.vsim.core.computer.riscv.Rv32Core;
import cl.almejo.vsim.core.computer.riscv.Rv32Options;
import cl.almejo.vsim.core.computer.riscv.Rv32Problem;
import cl.almejo.vsim.core.computer.riscv.Rv32State;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What the «CPU RISC-V» shows inside its body, in local pixels of the face, upright (the approved mockup 2026-12-23):
 * the title and the buttons; the «Instrucción» panel (address, assembly, a «C» for a short instruction, one dot per
 * clock of the instruction, what the bus did at the last clock and, dim, what the pins show for the next one); the 32
 * registers ({@link RiscvCoreRegisters}); and the «Estado» panel. A stopped processor says why in the instruction
 * panel and lights nothing.
 *
 * <p>The face is 608 pixels wide upright, 400 turned a quarter (its panels stacked, two columns of registers) and 200
 * turned a quarter without registers (everything in one narrow column).
 */
final class RiscvCoreFace {

    static final double BODY_WIDTH = RiscvCoreTypes.WIDTH * PainterSupport.UNIT;
    static final double FULL_HEIGHT = RiscvCoreTypes.FULL_HEIGHT * PainterSupport.UNIT;
    /** A face at least this wide is the part upright: title beside the buttons, pins' names left and right. */
    private static final double WIDE_FROM = 500;
    /** A face narrower than this stacks the rows of the instruction panel too. */
    private static final double NARROW_UNDER = 300;
    /** Where the panels start in a wide face: the room for the pins' names is left of it. */
    static final double PANELS_LEFT = 62;
    private static final double STACKED_SIDE = 12;
    private static final double TITLE_ROW = 13;
    /** The pins' names take two lines along the top edge of a turned face; the title goes under them. */
    private static final double STACKED_TITLE_ROW = 34;
    static final double INSTRUCTION_TOP = 26;
    private static final double STACKED_INSTRUCTION_TOP = 46;
    private static final double BUTTONS_WIDTH = 196;
    private static final double BUTTONS_HEIGHT = 20;
    private static final double BUTTONS_TOP = 3;
    private static final double STACKED_BUTTONS_HEIGHT = 18;
    private static final double BUTTONS_GAP = 6;
    static final double PANEL_GAP = 6;
    private static final double TEXT_LEFT = 10;
    private static final double TEXT_RIGHT = 10;
    private static final double NAME_LEFT = 86;
    private static final double BUS_TEXT_LEFT = 46;
    private static final double COMPRESSED_GAP = 12;
    /** The rows of a wide instruction panel, from its top. */
    private static final double WIDE_HEIGHT = 86;
    private static final double WIDE_NAME_ROW = 36;
    private static final double WIDE_REASON_ROW = 58;
    private static final double WIDE_BUS_ROW = 58;
    private static final double WIDE_NEXT_ROW = 75;
    private static final double NOTE_ROW = 9;
    private static final double NOTES_LEFT = 90;
    /** The steps between the rows of a narrow instruction panel. */
    private static final double LINE_STEP = 14;
    private static final double ROW_GAP = 18;
    /** Between the two lines of a long instruction in a narrow panel: its larger letters need more. */
    private static final double NAME_STEP = 16;
    private static final double PANEL_BOTTOM = 8;
    private static final float TITLE_SIZE = 12f;
    private static final float ADDRESS_SIZE = 12f;
    private static final float NAME_SIZE = 14f;
    private static final float BUS_SIZE = 11f;
    private static final float NEXT_SIZE = 9.5f;
    /** The instruction in a narrow panel, where it may take two lines. */
    private static final float NARROW_NAME_SIZE = BUS_SIZE + 1;
    /** Under the notes of a narrow panel, between the reason's first line and the next, and of the dots and the tag. */
    private static final double AFTER_NOTES_GAP = 2;
    private static final double AFTER_HEADLINE_GAP = 4;
    private static final double DOTS_LIFT = 1;
    private static final double NARROW_TAG_LIFT = LINE_STEP + 1;
    private static final String COMPRESSED_MARK = "C";
    private static final RiscvCoreState SAMPLE = new RiscvCoreState(new Rv32Core(Rv32Options.defaults()).state(),
            RiscvCoreState.LastClock.NONE, RiscvCoreState.Undefined.NONE);

    private RiscvCoreFace() {
    }

    /** The area a face is painted in, with the registers or without, the bus lines or not and the buttons or not. */
    record Frame(double width, double height, boolean registers, boolean bus, boolean buttons) {

        boolean wide() {
            return width >= WIDE_FROM;
        }

        boolean narrow() {
            return width < NARROW_UNDER;
        }

        double side() {
            return wide() ? PANELS_LEFT : STACKED_SIDE;
        }

        double instructionTop() {
            if (wide()) {
                return INSTRUCTION_TOP;
            }
            return buttons ? STACKED_INSTRUCTION_TOP + STACKED_BUTTONS_HEIGHT + BUTTONS_GAP : STACKED_INSTRUCTION_TOP;
        }
    }

    /** What a processor nobody simulates shows: as it is after a reset. */
    static RiscvCoreState sample() {
        return SAMPLE;
    }

    /** The row of the CPU buttons on a face {@code width} pixels wide. */
    static Rectangle2D buttonsRow(double width) {
        if (width < WIDE_FROM) {
            return new Rectangle2D.Double(STACKED_SIDE, STACKED_INSTRUCTION_TOP, width - 2 * STACKED_SIDE,
                    STACKED_BUTTONS_HEIGHT);
        }
        return new Rectangle2D.Double(width - PANELS_LEFT - BUTTONS_WIDTH, BUTTONS_TOP, BUTTONS_WIDTH,
                BUTTONS_HEIGHT);
    }

    /** Paints the face in {@code frame}; {@code graphics} is upright, origin at its corner. */
    static void paint(Graphics2D graphics, String title, Frame frame, RiscvCoreState shown, ColorScheme scheme) {
        title(graphics, title, frame, scheme);
        paintPanels(graphics, frame, shown, scheme);
    }

    /** At the left of its row in a wide face with buttons, else centred; a narrow face says only «CPU RISC-V». */
    private static void title(Graphics2D graphics, String title, Frame frame, ColorScheme scheme) {
        boolean beside = frame.buttons() && frame.wide();
        String text = frame.narrow() ? Messages.text("riscvCore.face.shortTitle") : title;
        double room = beside ? buttonsRow(frame.width()).getX() - PANELS_LEFT - BUTTONS_GAP
                : frame.width() - 2 * STACKED_SIDE;
        float size = PartPanels.fitted(graphics, text, TITLE_SIZE, false, room);
        PartPanels.text(graphics, text, beside ? PANELS_LEFT : frame.width() / 2,
                frame.wide() ? TITLE_ROW : STACKED_TITLE_ROW, size, scheme.text(),
                beside ? PainterSupport.ALIGN_LEFT : PainterSupport.ALIGN_CENTER, false);
    }

    /** The panels without the title: what Propiedades shows too. */
    static void paintPanels(Graphics2D graphics, Frame frame, RiscvCoreState shown, ColorScheme scheme) {
        double left = frame.side();
        double width = frame.width() - 2 * left;
        Rectangle2D instruction = instructionPanel(graphics, frame, shown, left, width, scheme);
        double top = instruction.getMaxY() + PANEL_GAP;
        if (frame.registers()) {
            Rectangle2D registers = RiscvCoreRegisters.area(left, top, width, frame.wide());
            RiscvCoreRegisters.paint(graphics, registers, shown, frame.wide(), scheme);
            top = registers.getMaxY() + PANEL_GAP;
        }
        RiscvCoreStatePanel.paint(graphics, left, top, width, frame.narrow(), shown, scheme);
    }

    /** The instruction panel and, returned, the area it takes: taller when its texts need more lines. */
    private static Rectangle2D instructionPanel(Graphics2D graphics, Frame frame, RiscvCoreState shown, double left,
                                                double width, ColorScheme scheme) {
        InstructionContent content = InstructionContent.of(graphics, frame, shown, width);
        Rectangle2D panel = new Rectangle2D.Double(left, frame.instructionTop(), width, content.height());
        PartPanels.panel(graphics, panel, Messages.text("riscvCore.face.instruction"), scheme);
        warnings(graphics, panel, content, frame.narrow(), scheme);
        if (shown.state().isStopped()) {
            stopped(graphics, panel, content, scheme);
        } else {
            instruction(graphics, panel, content, frame.narrow(), shown, scheme);
            busLines(graphics, panel, content, frame, shown, scheme);
        }
        return panel;
    }

    /**
     * The instruction panel's texts, cut to its width, and the centre of each row from the panel's top.
     *
     * @param notes    the undefined inputs, one line each when they do not fit in one
     * @param headline why it stopped, empty while it runs
     * @param name     the instruction, in one line or two
     * @param access   what the bus did, empty without bus lines or when stopped
     * @param next     what comes next, empty without bus lines, when stopped or waiting
     */
    private record InstructionContent(List<String> notes, List<String> headline, List<String> name,
                                      List<String> access, List<String> next, Rows rows) {

        static InstructionContent of(Graphics2D graphics, Frame frame, RiscvCoreState shown, double width) {
            double room = width - TEXT_LEFT - TEXT_RIGHT;
            List<String> notes = notes(graphics, shown, frame.narrow() ? room : width - NOTES_LEFT);
            Optional<Rv32Problem> problem = shown.state().problem();
            List<String> headline = new ArrayList<>();
            problem.ifPresent(stop -> {
                headline.addAll(PartPanels.wrapped(graphics, RiscvCoreTexts.headline(stop), NAME_SIZE, false, room));
                headline.addAll(PartPanels.wrapped(graphics, RiscvCoreTexts.reason(stop), BUS_SIZE, false, room));
            });
            boolean running = problem.isEmpty();
            boolean waiting = shown.state().stage() == Rv32State.Stage.WAITING;
            List<String> name = running ? nameLines(graphics, frame, shown, room) : List.of();
            double accessRoom = frame.narrow() ? room : width - BUS_TEXT_LEFT - TEXT_RIGHT;
            String accessText = waiting ? Messages.text("riscvCore.bus.waiting") : RiscvCoreTexts.access(shown.last());
            List<String> access = frame.bus() && running
                    ? PartPanels.wrapped(graphics, accessText, BUS_SIZE, true, accessRoom) : List.of();
            List<String> next = frame.bus() && running && !waiting ? PartPanels.wrapped(graphics,
                    RiscvCoreTexts.next(shown.state().access()), NEXT_SIZE, true, accessRoom) : List.of();
            Rows rows = frame.narrow() ? Rows.narrow(notes.size(), headline, name, access, next)
                    : Rows.wide(notes.size(), headline);
            return new InstructionContent(notes, headline, name, access, next, rows);
        }

        private static List<String> nameLines(Graphics2D graphics, Frame frame, RiscvCoreState shown, double room) {
            String name = RiscvCoreTexts.name(shown.state());
            return frame.narrow() ? PartPanels.wrapped(graphics, name, NARROW_NAME_SIZE, true, room) : List.of(name);
        }

        /** The notes about undefined inputs, as many to a line as fit {@code room}. */
        private static List<String> notes(Graphics2D graphics, RiscvCoreState shown, double room) {
            RiscvCoreState.Undefined undefined = shown.undefined();
            List<String> notes = new ArrayList<>();
            addIf(notes, undefined.clock(), "riscvCore.face.clockUndefined");
            addIf(notes, undefined.reset(), "riscvCore.face.resetUndefined");
            addIf(notes, undefined.external(), "riscvCore.face.externalUndefined");
            addIf(notes, undefined.timer(), "riscvCore.face.timerUndefined");
            addIf(notes, undefined.software(), "riscvCore.face.softwareUndefined");
            return PartPanels.packed(graphics, notes, room);
        }

        private static void addIf(List<String> notes, boolean wrong, String key) {
            if (wrong) {
                notes.add(Messages.text(key));
            }
        }

        double height() {
            return rows.height();
        }
    }

    /** Where each row of the instruction panel is, from its top, and how tall the panel is. */
    private record Rows(double height, double notes, double address, double name, double reason, double access,
                        double next) {

        /**
         * The fixed rows of a wide panel; the notes take its title strip, and lines beyond the first push the rest
         * down.
         */
        static Rows wide(int noteLines, List<String> headline) {
            double pushed = LINE_STEP * Math.max(0, noteLines - 1);
            double bottom = WIDE_HEIGHT + pushed + Math.max(0, headline.size() - 2) * LINE_STEP;
            return new Rows(bottom, NOTE_ROW, WIDE_NAME_ROW + pushed, WIDE_NAME_ROW + pushed,
                    WIDE_REASON_ROW + pushed, WIDE_BUS_ROW + pushed, WIDE_NEXT_ROW + pushed);
        }

        /** Every row has its own line, one after the other: notes, address, name, access and what comes next. */
        static Rows narrow(int noteLines, List<String> headline, List<String> name, List<String> access,
                           List<String> next) {
            double notes = PartPanels.TITLE_STRIP + NOTE_ROW;
            double address = notes + LINE_STEP * noteLines + (noteLines == 0 ? 0 : AFTER_NOTES_GAP);
            double nameRow = address + ROW_GAP;
            double accessRow = nameRow + NAME_STEP * name.size() + ROW_GAP;
            double nextRow = accessRow + LINE_STEP * access.size() + 1;
            double end = headline.isEmpty() ? nextRow + LINE_STEP * next.size()
                    : address + LINE_STEP * headline.size();
            return new Rows(end + PANEL_BOTTOM, notes, address, nameRow, address, accessRow, nextRow);
        }
    }

    private static void warnings(Graphics2D graphics, Rectangle2D panel, InstructionContent content,
                                 boolean narrow, ColorScheme scheme) {
        Color color = PartPanels.readable(scheme.warning(), scheme);
        for (int line = 0; line < content.notes().size(); line++) {
            PartPanels.text(graphics, content.notes().get(line),
                    narrow ? panel.getX() + TEXT_LEFT : panel.getMaxX() - TEXT_RIGHT,
                    panel.getY() + content.rows().notes() + LINE_STEP * line, PartPanels.LETTER_SIZE, color,
                    narrow ? PainterSupport.ALIGN_LEFT : PainterSupport.ALIGN_RIGHT, false);
        }
    }

    private static void stopped(Graphics2D graphics, Rectangle2D panel, InstructionContent content,
                                ColorScheme scheme) {
        Color red = PartPanels.readable(PartPanels.stopped(scheme), scheme);
        double top = panel.getY() + content.rows().address();
        for (int line = 0; line < content.headline().size(); line++) {
            String text = content.headline().get(line);
            PartPanels.text(graphics, text, panel.getX() + TEXT_LEFT,
                    top + line * LINE_STEP + (line == 0 ? 0 : AFTER_HEADLINE_GAP),
                    PartPanels.fitted(graphics, text, line == 0 ? NAME_SIZE : BUS_SIZE, false,
                            panel.getWidth() - TEXT_LEFT - TEXT_RIGHT), red, PainterSupport.ALIGN_LEFT, false);
        }
    }

    private static void instruction(Graphics2D graphics, Rectangle2D panel, InstructionContent content,
                                    boolean narrow, RiscvCoreState shown, ColorScheme scheme) {
        Rv32State.Instruction instruction = shown.state().instruction();
        int address = instruction.form() == Rv32State.Instruction.Form.NONE ? shown.state().pc()
                : instruction.address();
        Rows rows = content.rows();
        PartPanels.text(graphics, RiscvCoreTexts.hex(address), panel.getX() + TEXT_LEFT, panel.getY() + rows.address(),
                ADDRESS_SIZE, PartPanels.dim(scheme), PainterSupport.ALIGN_LEFT, true);
        int cycles = shown.last().cycles();
        double dotsLeft = panel.getMaxX() - CycleLine.dotsWidth(cycles);
        CycleLine.dots(graphics, panel.getMaxX() - CycleLine.DOTS_RIGHT, panel.getY() + rows.address() - DOTS_LIFT,
                shown.last().cycle(), cycles, scheme);
        if (instruction.form() == Rv32State.Instruction.Form.COMPRESSED) {
            PartPanels.text(graphics, COMPRESSED_MARK, dotsLeft - COMPRESSED_GAP, panel.getY() + rows.address(),
                    ADDRESS_SIZE, PartPanels.readable(PartPanels.read(scheme), scheme), PainterSupport.ALIGN_CENTER,
                    true);
        }
        double left = panel.getX() + (narrow ? TEXT_LEFT : NAME_LEFT);
        double room = narrow ? panel.getWidth() - TEXT_LEFT - TEXT_RIGHT : dotsLeft - 2 * COMPRESSED_GAP - left;
        for (int line = 0; line < content.name().size(); line++) {
            String text = content.name().get(line);
            PartPanels.text(graphics, text, left, panel.getY() + rows.name() + line * NAME_STEP,
                    PartPanels.fitted(graphics, text, narrow ? NARROW_NAME_SIZE : NAME_SIZE, true, room),
                    scheme.text(), PainterSupport.ALIGN_LEFT, true);
        }
    }

    /** «BUS» in a small tag, the access of the last clock and, dim, what the pins show next. */
    private static void busLines(Graphics2D graphics, Rectangle2D panel, InstructionContent content, Frame frame,
                                 RiscvCoreState shown, ColorScheme scheme) {
        if (content.access().isEmpty()) {
            return;
        }
        Rows rows = content.rows();
        double textLeft = panel.getX() + (frame.narrow() ? TEXT_LEFT : BUS_TEXT_LEFT);
        CycleLine.tag(graphics, Messages.text("riscvCore.face.bus"), panel.getX() + CycleLine.TAG_LEFT,
                panel.getY() + rows.access() - (frame.narrow() ? NARROW_TAG_LIFT : 0), scheme);
        lines(graphics, content.access(), textLeft, panel.getY() + rows.access(), panel, BUS_SIZE,
                accessColor(shown.last(), scheme));
        lines(graphics, content.next(), textLeft, panel.getY() + rows.next(), panel, NEXT_SIZE,
                PartPanels.dim(scheme));
    }

    /** What the last clock did on the bus has the colour of a read or of a write; nothing is dim. */
    private static Color accessColor(RiscvCoreState.LastClock last, ColorScheme scheme) {
        return last.taken().map(taken -> switch (taken.kind()) {
            case READ -> PartPanels.readable(PartPanels.read(scheme), scheme);
            case WRITE -> PartPanels.readable(PartPanels.write(scheme), scheme);
            case NONE -> PartPanels.dim(scheme);
        }).orElse(PartPanels.dim(scheme));
    }

    /** {@code lines}, monospaced, one under the other from {@code top}, each shrunk to the panel if it must. */
    private static void lines(Graphics2D graphics, List<String> lines, double left, double top, Rectangle2D panel,
                              float size, Color color) {
        for (int line = 0; line < lines.size(); line++) {
            String text = lines.get(line);
            PartPanels.text(graphics, text, left, top + line * LINE_STEP,
                    PartPanels.fitted(graphics, text, size, true, panel.getMaxX() - left - TEXT_RIGHT), color,
                    PainterSupport.ALIGN_LEFT, true);
        }
    }
}
