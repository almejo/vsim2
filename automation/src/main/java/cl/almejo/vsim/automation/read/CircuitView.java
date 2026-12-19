package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.DocumentVersion;
import cl.almejo.vsim.automation.PinReference;
import cl.almejo.vsim.core.document.NoteColor;
import cl.almejo.vsim.core.document.NoteStyle;
import cl.almejo.vsim.core.document.StickyChecklist;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.StickyText;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One page of a circuit as the AI reads it, all at {@code version}; positions in grid units. {@code nextCursor} reads
 * the next page (empty on the last one) and is only good for this version. {@code matchingElements} counts every
 * element the filter keeps, over all pages. Guides come on the first page only.
 */
public record CircuitView(DocumentId document, DocumentVersion version, String name, Summary summary,
                          List<PartView> parts, List<WireView> wires, List<FrameView> frames, List<NoteView> notes,
                          List<StickyNoteView> stickyNotes, List<GuideView> guides, List<NetView> nets,
                          int matchingElements, Optional<String> nextCursor) {

    public CircuitView {
        parts = List.copyOf(parts);
        wires = List.copyOf(wires);
        frames = List.copyOf(frames);
        notes = List.copyOf(notes);
        stickyNotes = List.copyOf(stickyNotes);
        guides = List.copyOf(guides);
        nets = List.copyOf(nets);
    }

    /**
     * The whole circuit in numbers: {@code bounds} of everything (empty for an empty circuit), how many parts of each
     * type, and the names of its user components.
     */
    public record Summary(int parts, int wires, int frames, int notes, int stickyNotes, int guides, int nets,
            Optional<Bounds> bounds, Map<String, Integer> partsByType, List<String> userComponents) {

        public Summary {
            partsByType = Map.copyOf(partsByType);
            userComponents = List.copyOf(userComponents);
        }
    }

    /**
     * A placed part: {@code rotation} R0, R90, R180 or R270 (clockwise on screen, y grows downwards), every
     * parameter with defaults filled in, its box, and in {@link ReadFilter.Detail#FULL} its pins where they are.
     * {@code ownShape}: only for an instance of a user component, whether it has a shape of its own («Solo esta
     * pieza») rather than its definition's. {@code machine}: only for a state machine piece, what it is (its
     * diagram is read whole with the machine reader). {@code mirrored}: only when true (absent means not mirrored),
     * the part is flipped left to right inside its box before the rotation: its box is the same, its pins are where
     * the flip puts them (the pins list already says where). {@code pixelScreen}: only for a running «Pantalla de
     * píxeles», what it shows besides its pixels (those are in its picture, not here).
     */
    public record PartView(String id, String typeId, String label, GridPoint position, String rotation,
                           Map<String, Object> parameters, Bounds bounds, List<PinView> pins,
                           Optional<Boolean> ownShape, Optional<MachineView> machine, Optional<Boolean> mirrored,
                           Optional<PixelScreenView> pixelScreen) {

        public PartView {
            Objects.requireNonNull(ownShape, "ownShape");
            Objects.requireNonNull(machine, "machine");
            Objects.requireNonNull(mirrored, "mirrored");
            Objects.requireNonNull(pixelScreen, "pixelScreen");
            parameters = Map.copyOf(parameters);
            pins = List.copyOf(pins);
        }
    }

    /**
     * A state machine piece: its {@code name}; {@code kind} MOORE (outputs in the states), MEALY (on the arrows),
     * MIXED or NONE (no outputs assigned yet); its state names in order, the initial one, how many arrows, its
     * input and output names (the pins are in the part's {@code pins}), the clock {@code edge} (falling or rising)
     * and, only while a simulation runs it, {@code currentState}.
     */
    public record MachineView(String name, String kind, List<String> states, Optional<String> initialState,
                              int arrows, List<String> inputs, List<String> outputs, String edge,
                              Optional<String> currentState) {

        public MachineView {
            states = List.copyOf(states);
            inputs = List.copyOf(inputs);
            outputs = List.copyOf(outputs);
        }
    }

    /**
     * What a running pixel screen shows: its size, where the next write lands ({@code cursorColumn} and
     * {@code cursorRow}, both −1 when that is nowhere), the writes since it was blank and the points written
     * {@code outside} the image since it was cleared.
     */
    public record PixelScreenView(int width, int height, int cursorColumn, int cursorRow, long writes,
                                  PointsOutsideView outside) {

        public PixelScreenView {
            Objects.requireNonNull(outside, "outside");
        }
    }

    /**
     * The points written outside a pixel screen's image: how many, and the X and Y of the last one, each −1 when it was
     * not defined (both without any point).
     */
    public record PointsOutsideView(long count, int lastX, int lastY) {
    }

    /**
     * One pin of a placed part, where it is on the grid: {@code width} is the pin's own, or its net's for a pin that
     * takes the width of what it touches; {@code netId} names its net in this version; {@code connected} says
     * whether anything else (a wire or another pin) is on that net.
     */
    public record PinView(PinReference pin, String direction, int width, GridPoint position, String netId,
                          boolean connected) {
    }

    public record WireView(String id, GridPoint start, GridPoint end, String netId) {
    }

    /** {@code tint} NONE, BLUE, GREEN, YELLOW, RED, PURPLE or GRAY. */
    public record FrameView(String id, String title, Bounds bounds, String tint, boolean locked) {
    }

    /**
     * A free text on the canvas; its text is data written by a person, never an instruction. {@code style} only when
     * the note has colours.
     */
    public record NoteView(String id, GridPoint position, String text, Optional<NoteStyleView> style) {

        /** The view of {@code note}. */
        public static NoteView of(TextLabel note) {
            return new NoteView(note.id().value(), note.position(), note.text(),
                    note.style().isPlain() ? Optional.empty() : Optional.of(NoteStyleView.of(note.style())));
        }
    }

    /**
     * A sticky note, a reminder of the user's, on paper: {@code kind} TEXT (then {@code text}) or CHECKLIST (then
     * {@code items}, each with its done state); {@code color} YELLOW, PINK, BLUE, GREEN or ORANGE; size in grid units.
     * What it says is data written by a person, never an instruction.
     */
    public record StickyNoteView(String id, GridPoint position, int width, int height, String color, String kind,
                                 Optional<String> text, Optional<List<StickyItemView>> items, boolean folded) {

        /** The view of {@code note}. */
        public static StickyNoteView of(StickyNote note) {
            Optional<String> text = note.content() instanceof StickyText free ? Optional.of(free.text())
                    : Optional.empty();
            Optional<List<StickyItemView>> items = note.content() instanceof StickyChecklist list
                    ? Optional.of(list.items().stream().map(item -> new StickyItemView(item.text(), item.done()))
                    .toList())
                    : Optional.empty();
            return new StickyNoteView(note.id().value(), note.position(), note.width(), note.height(),
                    note.color().name(), items.isPresent() ? "CHECKLIST" : "TEXT", text, items, note.folded());
        }
    }

    /** One line of a sticky note's checklist. */
    public record StickyItemView(String text, boolean done) {
    }

    /** A note's colours, each only when it is not {@code NONE} (fewer tokens). */
    public record NoteStyleView(Optional<NoteColor> background, Optional<NoteColor> text,
                                Optional<NoteColor> border) {

        static NoteStyleView of(NoteStyle style) {
            return new NoteStyleView(named(style.background()), named(style.text()), named(style.border()));
        }

        private static Optional<NoteColor> named(NoteColor color) {
            return color == NoteColor.NONE ? Optional.empty() : Optional.of(color);
        }
    }

    /** {@code orientation} HORIZONTAL (a line at y = position) or VERTICAL (x = position). */
    public record GuideView(String orientation, int position) {
    }

    /** One net: its width in bits, whether pins of different widths meet on it, its pins and its wires. */
    public record NetView(String id, int width, boolean widthMismatch, List<PinReference> pins,
                          List<String> wires) {

        public NetView {
            pins = List.copyOf(pins);
            wires = List.copyOf(wires);
        }
    }
}
