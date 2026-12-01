package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineNote;
import cl.almejo.vsim.core.machine.MachineText;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.canvas.PaintPolicy;
import cl.almejo.vsim.ui.paint.ColorScheme;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A machine's diagram as every view of it draws it: the board, the notes and the free texts under the arrows and the
 * states ({@link MachineDiagramPainter}), with the same colours, glows, labels and fonts. The machine tab
 * ({@link MachineCanvas}), the read-only viewer ({@link MachineDiagramViewer}) and the exported picture
 * ({@link MachineDiagramPicture}) all paint through here, so a diagram never looks two ways (hand test of hitos 5–7);
 * they differ only in what {@link Scene} they give: the tab its live marks and the notes' buttons, the others none.
 */
final class MachineScenePainter {

    private MachineScenePainter() {
    }

    /**
     * What one view shows of {@code machine} laid out by {@code geometry}: the {@code marks} to light (active state,
     * selection, problems' glows), the view's {@code zoom} (the notes' buttons hide when it is small) and how the notes
     * are drawn ({@code noteControls}).
     */
    record Scene(StateMachine machine, MachineDiagramGeometry geometry, MachineDiagramPainter.Marks marks,
                 double zoom, NoteControls noteControls) {

        Scene {
            Objects.requireNonNull(machine, "machine");
            Objects.requireNonNull(geometry, "geometry");
            Objects.requireNonNull(marks, "marks");
            Objects.requireNonNull(noteControls, "noteControls");
        }

        /**
         * {@code machine} seen and never edited, at {@code zoom}: nothing selected or active, the notes without their
         * buttons, and its problems glowing when {@code glows} says so.
         */
        static Scene readOnly(StateMachine machine, MachineDiagramGeometry geometry, MachineGlows glows, double zoom) {
            return new Scene(machine, geometry, new MachineDiagramPainter.Marks(Optional.empty(),
                    new MachineSelection(), glows), zoom, NoteControls.NONE);
        }

        /** This scene with the states {@code stateIds} outlined dashed. */
        Scene withDashedStates(Set<String> stateIds) {
            return new Scene(machine, geometry, marks.withDashedStates(stateIds), zoom, noteControls);
        }
    }

    /**
     * How the notes are drawn: under {@code policy} (the canvas one shows their ✕ and «–», the image one does not),
     * with the ✕ of the note {@code closeHoveredNoteId} at full strength (the pointer is on it).
     */
    record NoteControls(PaintPolicy policy, Optional<String> closeHoveredNoteId) {

        /** A view nobody edits in: no buttons on the notes. */
        static final NoteControls NONE = new NoteControls(PaintPolicy.IMAGE, Optional.empty());

        NoteControls {
            Objects.requireNonNull(policy, "policy");
            Objects.requireNonNull(closeHoveredNoteId, "closeHoveredNoteId");
        }

        /** The editing tab's notes: with their ✕ and «–», {@code closeHoveredNoteId}'s ✕ lit. */
        static NoteControls editing(Optional<String> closeHoveredNoteId) {
            return new NoteControls(PaintPolicy.CANVAS, closeHoveredNoteId);
        }

        boolean closeHovered(MachineNote note) {
            return closeHoveredNoteId.filter(note.id()::equals).isPresent();
        }
    }

    /** The empty board of a view {@code width} × {@code height} on screen, smooth for what goes on it. */
    static void paintBoard(Graphics2D screen, int width, int height, ColorScheme colours) {
        screen.setColor(MachineColors.background(colours));
        screen.fillRect(0, 0, width, height);
        smooth(screen);
    }

    /** Lines and letters drawn smooth, as on every view of a diagram. */
    static void smooth(Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    /**
     * Paints {@code scene} in diagram units (the caller has applied the view's zoom and pan): the notes, then the
     * texts (each one ringed while it is selected), then the arrows and the states over them.
     */
    static void paint(Graphics2D canvas, Scene scene, ColorScheme colours) {
        MachineDiagramPainter.Marks marks = scene.marks();
        for (MachineNote note : scene.machine().notes()) {
            MachineNotePainting.paint(canvas, note, colours, scene.zoom(), scene.noteControls().policy(),
                    scene.noteControls().closeHovered(note));
            if (marks.selection().containsNote(note.id())) {
                MachineNotePainting.paintSelection(canvas, note, colours, marks.antsPhase());
            }
        }
        for (MachineText text : scene.machine().texts()) {
            MachineTextPainting.paint(canvas, text, colours);
            if (marks.selection().containsText(text.id())) {
                MachineTextPainting.paintSelection(canvas, text, colours, marks.antsPhase());
            }
        }
        MachineDiagramPainter.paint(canvas, scene.machine(), scene.geometry(), marks, colours);
    }
}
