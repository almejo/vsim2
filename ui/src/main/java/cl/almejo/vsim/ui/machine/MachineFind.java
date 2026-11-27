package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineNote;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineText;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.search.CompiledQuery;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.machine.MachineFindMarks.Kind;
import cl.almejo.vsim.ui.machine.MachineFindMarks.Target;
import cl.almejo.vsim.ui.search.ContentFind;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * «Buscar» on a machine's diagram: it finds the states by their name and Moore outputs, the arrows by their condition
 * and Mealy outputs (the label as the diagram writes it), the notes and the free texts by their words. The matches
 * come in reading order (top, then left, of what each one covers), are highlighted on the diagram
 * ({@link MachineFindMarks}) and the current one is selected and brought into view.
 */
final class MachineFind implements ContentFind {

    private final MachineCanvas canvas;

    MachineFind(MachineCanvas canvas) {
        this.canvas = canvas;
    }

    @Override
    public List<Match> find(CompiledQuery query) {
        Optional<StateMachine> machine = canvas.machine();
        if (machine.isEmpty() || query.matchesNothing()) {
            return List.of();
        }
        List<Candidate> found = new ArrayList<>();
        for (MachineState state : machine.get().states()) {
            if (query.matches(state.name()) || query.matches(MachineDiagramPainter.mooreLabelOf(state.outputs()))) {
                found.add(candidate(machine.get(), new Target(Kind.STATE, state.id()),
                        Messages.format("machine.find.state", state.name())));
            }
        }
        for (MachineTransition transition : machine.get().transitions()) {
            if (query.matches(MachineLabelText.of(transition))) {
                found.add(candidate(machine.get(), new Target(Kind.TRANSITION, transition.id()),
                        Messages.format("machine.find.transition", nameOf(machine.get(), transition.fromId()),
                                nameOf(machine.get(), transition.toId()))));
            }
        }
        for (MachineNote note : machine.get().notes()) {
            if (query.matches(note.text())) {
                found.add(candidate(machine.get(), new Target(Kind.NOTE, note.id()),
                        Messages.text("machine.find.note")));
            }
        }
        for (MachineText text : machine.get().texts()) {
            if (query.matches(text.text())) {
                found.add(candidate(machine.get(), new Target(Kind.TEXT, text.id()),
                        Messages.text("machine.find.text")));
            }
        }
        found.sort(Comparator.comparingDouble(Candidate::top).thenComparingDouble(Candidate::left));
        return found.stream().map(Candidate::match).toList();
    }

    @Override
    public void show(Set<Object> matches, Optional<Object> current) {
        if (matches.isEmpty()) {
            canvas.showFindMarks(Optional.empty());
            return;
        }
        canvas.showFindMarks(Optional.of(new MachineFindMarks(
                matches.stream().map(Target.class::cast).collect(Collectors.toSet()),
                current.map(Target.class::cast))));
    }

    @Override
    public void goTo(Object key) {
        canvas.selectAndShow((Target) key);
    }

    private static String nameOf(StateMachine machine, String stateId) {
        return machine.state(stateId).map(MachineState::name).orElse(stateId);
    }

    private static Candidate candidate(StateMachine machine, Target target, String where) {
        Rectangle2D bounds = target.bounds(machine).orElseGet(() -> new Rectangle2D.Double());
        return new Candidate(new Match(target, where), bounds.getY(), bounds.getX());
    }

    /** A match with where it sits, to put the matches in reading order. */
    private record Candidate(Match match, double top, double left) {
    }
}
