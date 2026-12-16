package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineKindChange.Direction;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.MachineKindChange.StateMerge;
import cl.almejo.vsim.core.machine.MachineKindChange.StateSplit;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.i18n.QuotedNames;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What the preview of «⇄ Pasar a Mealy» / «⇄ Pasar a Moore» tells in words (flow E of the machine mockup): the states
 * that join or split, the arrows added so a state that stays keeps its behaviour, the outputs that move one edge and
 * the initial state's outputs that a Mealy machine cannot show before the first edge.
 */
final class MachineKindChangeText {

    private MachineKindChangeText() {
    }

    /** The sentence about when the output comes, which the user reads before accepting. */
    static String timing(Direction direction) {
        return Messages.text(byDirection(direction, "machine.kindChange.timing.toMealy",
                "machine.kindChange.timing.toMoore"));
    }

    private static String byDirection(Direction direction, String toMealyKey, String toMooreKey) {
        return switch (direction) {
            case TO_MEALY -> toMealyKey;
            case TO_MOORE -> toMooreKey;
        };
    }

    /** The lines of the preview, in the order the user reads them; never empty. */
    static List<String> lines(KindChangePreview preview) {
        Direction direction = preview.direction();
        List<String> lines = new ArrayList<>();
        for (StateMerge merge : preview.merges()) {
            lines.add(Messages.format("machine.kindChange.merge",
                    QuotedNames.list(merge.mergedStateIds().stream()
                            .map(id -> nameOf(preview.original(), id)).toList()),
                    QuotedNames.of(nameOf(preview.original(), merge.keptStateId()))));
        }
        for (StateSplit split : preview.splits()) {
            lines.add(Messages.format("machine.kindChange.split",
                    QuotedNames.of(nameOf(preview.original(), split.originalStateId())),
                    QuotedNames.list(split.stateIds().stream().map(id -> nameOf(preview.result(), id)).toList())));
        }
        if (preview.merges().isEmpty() && preview.splits().isEmpty()) {
            lines.add(Messages.text(byDirection(direction, "machine.kindChange.noMerges",
                    "machine.kindChange.noSplits")));
        }
        for (String transitionId : preview.addedTransitionIds()) {
            preview.result().transition(transitionId).ifPresent(transition -> lines.add(Messages.format(
                    "machine.kindChange.added", nameOf(preview.result(), transition.fromId()),
                    nameOf(preview.result(), transition.toId()))));
        }
        if (!preview.shiftedOutputs().isEmpty()) {
            lines.add(Messages.format(byDirection(direction, "machine.kindChange.shifted.toMealy",
                    "machine.kindChange.shifted.toMoore"), QuotedNames.list(preview.shiftedOutputs())));
        }
        if (!preview.initialStateOutputs().isEmpty()) {
            lines.add(Messages.format("machine.kindChange.initialOutputs",
                    preview.original().initialStateId().map(id -> nameOf(preview.original(), id)).orElse(""),
                    MachineOutputsText.write(preview.initialStateOutputs())));
        }
        return lines;
    }

    private static String nameOf(StateMachine machine, String stateId) {
        Optional<MachineState> state = machine.state(stateId);
        return state.map(MachineState::name).orElse(stateId);
    }
}
