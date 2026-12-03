package cl.almejo.vsim.core.machine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Where «⇄ Pasar a Moore» puts the new state of a split ({@code S1'}): next to its original, on the nearest spot
 * where its drawing ({@link StateReach}) keeps {@link MachineKindChange#STATE_GAP} from every other state's drawing
 * and stays off every note and free text, preferring the side facing the arrows that enter it (so they stay short).
 * Candidates go round the original in rings, the first touching it; a spot on the far side counts as farther away.
 * When none is free (a crowded diagram), the copy goes under everything.
 */
final class SplitPlacement {

    /** How many directions each ring tries. */
    private static final int DIRECTIONS = 16;
    /** How many rings around the original are tried before going under everything. */
    private static final int RINGS = 12;
    /** How much farther each ring is than the last, in diagram units (half a state's usual radius). */
    private static final double RING_STEP = 20;

    private final StateReach reach;
    private final List<MachineNote> notes;
    private final List<MachineText> texts;

    SplitPlacement(StateReach reach, List<MachineNote> notes, List<MachineText> texts) {
        this.reach = Objects.requireNonNull(reach, "reach");
        this.notes = List.copyOf(notes);
        this.texts = List.copyOf(texts);
    }

    /**
     * The place of {@code copy}, a split of {@code original}, among the states already placed ({@code placed},
     * without the copy); {@code sources} are where the arrows entering the copy come from.
     */
    DiagramPoint place(MachineState copy, MachineState original, List<MachineState> placed,
                       List<DiagramPoint> sources) {
        double facing = facing(original.position(), sources);
        double contact = reach.of(original) + reach.of(copy) + MachineKindChange.STATE_GAP;
        List<Candidate> candidates = new ArrayList<>();
        for (int ring = 0; ring < RINGS; ring++) {
            double distance = contact + ring * RING_STEP;
            for (int direction = 0; direction < DIRECTIONS; direction++) {
                double angle = facing + 2 * Math.PI * direction / DIRECTIONS;
                double deviation = Math.min(direction, DIRECTIONS - direction) * 2 * Math.PI / DIRECTIONS;
                candidates.add(new Candidate(original.position().translated(distance * Math.cos(angle),
                        distance * Math.sin(angle)), distance * (1 + deviation / Math.PI)));
            }
        }
        candidates.sort(Comparator.comparingDouble(Candidate::cost));
        return candidates.stream().map(Candidate::position)
                .filter(position -> isFree(copy, position, placed)).findFirst()
                .orElseGet(() -> underEverything(copy, original, placed));
    }

    /**
     * The angle toward the arrows entering the copy (the mean of their directions from the original); straight down
     * (the diagram grows downward) when none comes from elsewhere or they cancel out.
     */
    private static double facing(DiagramPoint centre, List<DiagramPoint> sources) {
        double sumX = 0;
        double sumY = 0;
        for (DiagramPoint source : sources) {
            double length = Math.hypot(source.x() - centre.x(), source.y() - centre.y());
            if (length > 0) {
                sumX += (source.x() - centre.x()) / length;
                sumY += (source.y() - centre.y()) / length;
            }
        }
        return Math.hypot(sumX, sumY) < 1e-6 ? Math.PI / 2 : Math.atan2(sumY, sumX);
    }

    private boolean isFree(MachineState copy, DiagramPoint position, List<MachineState> placed) {
        double own = reach.of(copy);
        double clear = own + MachineKindChange.STATE_GAP;
        return placed.stream().noneMatch(state -> distance(state.position(), position)
                < own + reach.of(state) + MachineKindChange.STATE_GAP)
                && notes.stream().noneMatch(note -> distanceToNote(note, position) < clear)
                && texts.stream().noneMatch(text -> distance(text.position(), position) < clear);
    }

    /** Under the lowest state, note or text, in the original's column: always free. */
    private DiagramPoint underEverything(MachineState copy, MachineState original, List<MachineState> placed) {
        double bottom = original.position().y();
        for (MachineState state : placed) {
            bottom = Math.max(bottom, state.position().y() + reach.of(state));
        }
        for (MachineNote note : notes) {
            bottom = Math.max(bottom, note.position().y() + note.height());
        }
        for (MachineText text : texts) {
            bottom = Math.max(bottom, text.position().y());
        }
        return new DiagramPoint(original.position().x(), bottom + MachineKindChange.STATE_GAP + reach.of(copy));
    }

    private static double distanceToNote(MachineNote note, DiagramPoint position) {
        double nearestX = Math.clamp(position.x(), note.position().x(), note.position().x() + note.width());
        double nearestY = Math.clamp(position.y(), note.position().y(), note.position().y() + note.height());
        return Math.hypot(position.x() - nearestX, position.y() - nearestY);
    }

    private static double distance(DiagramPoint one, DiagramPoint other) {
        return Math.hypot(one.x() - other.x(), one.y() - other.y());
    }

    /** A spot to try and how much it costs: its distance, more on the side away from the entering arrows. */
    private record Candidate(DiagramPoint position, double cost) {
    }
}
