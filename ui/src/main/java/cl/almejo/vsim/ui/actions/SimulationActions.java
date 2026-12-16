package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.waveform.TimeAxis;

import javax.swing.Action;
import java.util.function.LongSupplier;

/**
 * The actions of Simulación. {@code refreshStepTooltip} writes «Avanzar N t»'s tooltip again after the fixed step
 * changed.
 */
record SimulationActions(Action start, Action pause, Action startOrPause, Action playBackward, Action restart,
                         Action step, Runnable refreshStepTooltip) {

    /** What the editor does for the ones that need its state. */
    record Behaviors(Runnable start, Runnable pause, Runnable startOrPause, Runnable playBackward) {
    }

    /** The actions over {@code openDocument}; {@code stepUnits} is how far «Avanzar N t» goes. */
    static SimulationActions create(OpenDocument openDocument, Behaviors behaviors, LongSupplier stepUnits) {
        Action start = Actions.of(Messages.text("action.start"), behaviors.start());
        Action pause = Actions.of(Messages.text("action.pause"), behaviors.pause());
        Action startOrPause = NamedActions.withKey("action.startOrPause", "simulation.startOrPause",
                behaviors.startOrPause());
        Action playBackward = NamedActions.withKey("action.playBackward", "simulation.playBackward",
                behaviors.playBackward());
        playBackward.putValue(Action.SHORT_DESCRIPTION, Messages.text("action.playBackward"));
        Action restart = NamedActions.withKey("action.restart", "simulation.restart", openDocument::restart);
        Action step = NamedActions.withKey("action.step", "simulation.step",
                () -> openDocument.step(stepUnits.getAsLong()));
        Runnable refreshStepTooltip = AcceleratorTooltip.installWithoutKey(step,
                () -> Messages.format("tooltip.step", TimeAxis.format(stepUnits.getAsLong())));
        Actions.disabledBecause(step, () -> StepReasons.ofFixedStep(true).orElseThrow()); // only a run turns it off
        return new SimulationActions(start, pause, startOrPause, playBackward, restart, step, refreshStepTooltip);
    }
}
