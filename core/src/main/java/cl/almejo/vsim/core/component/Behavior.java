package cl.almejo.vsim.core.component;

import cl.almejo.vsim.core.terminal.TypingEdit;
import cl.almejo.vsim.core.value.Value;

import java.util.Map;
import java.util.Optional;

/** Simulation logic of one component instance. Called only from the simulation thread. */
public interface Behavior {

    /** What a part that makes no sound gives. */
    int[] NO_SOUND_FRAMES = new int[0];

    /** Called once when the instance joins the simulation; inputs are already connected. */
    default void initialize(BehaviorContext context) {
    }

    /** Called when the value seen on an input pin changes, but for its {@link #ignoredStep}. */
    void inputChanged(BehaviorContext context, int pinIndex);

    /**
     * The clean step of input pin {@code pinIndex} that changes nothing in this part, whatever its other pins and its
     * state are (the fall of the clock, for a part that acts on the rise): the engine does not call
     * {@link #inputChanged} for it. A change from or to Z or a conflict is always told. The part must then expect the
     * next change it hears to start from a value it was not told about (see {@code ClockEdgeDetector}). Asked once,
     * when the instance is built. Default: none, every change is told.
     */
    default Optional<ClockStep> ignoredStep(int pinIndex) {
        return Optional.empty();
    }

    /**
     * Where this part is in its program, for a CPU part (the buttons |◀ ▶| on its face and the instruction search).
     * Read on the simulation thread from the state the part has committed. Default: empty, the part is no CPU.
     */
    default Optional<InstructionProgress> instructionProgress() {
        return Optional.empty();
    }

    /** Immutable state the UI needs to draw the component (LED on, digits, samples...). */
    default VisibleState visibleState() {
        return VisibleState.NONE;
    }

    default boolean isInteractive() {
        return false;
    }

    /** User clicked the component while simulating (e.g. toggles a switch). */
    default void interact(BehaviorContext context) {
    }

    /**
     * User clicked bit {@code bit} (0 = least significant) of the component while simulating: a multi-bit switch
     * toggles just that bit. Every other component ignores it.
     */
    default void interactBit(BehaviorContext context, int bit) {
    }

    /**
     * Whether {@code SimulationEngine#restart} carries this component's value over to the new run. True for switches
     * and input pins; a push button starts released.
     */
    default boolean keepsValueOnRestart() {
        return true;
    }

    /**
     * Makes an input component (a switch or an input pin) drive {@code value} from now on (M6.1-C truth tables).
     * Returns false, changing nothing, for every other component.
     */
    default boolean setValue(BehaviorContext context, Value value) {
        return false;
    }

    /**
     * The {@linkplain ParameterSpec#liveValue() live value} of the component changed to the one {@code parameters}
     * (resolved) give, while it keeps running: an input drives it now, unless it drives it already (the click that
     * the edit records reached the simulation first). Only called on behaviours of types with a live-value parameter.
     */
    default void takeLiveValue(BehaviorContext context, Map<String, Object> parameters) {
    }

    /**
     * «Restaurar contenido inicial»: a part with contents (a RAM) goes back to the ones it started with, without
     * restarting the rest of the simulation. Every other component ignores it.
     */
    default void restoreInitialState(BehaviorContext context) {
    }

    /**
     * Whether the user can type into the component from the PC keyboard (a Teclado, spec §10): a click captures the
     * keyboard for it and the keys reach {@link #acceptBytes} and {@link #editTyping}. False for every other one.
     */
    default boolean acceptsTyping() {
        return false;
    }

    /**
     * Bytes typed into the component (one character's bytes, or one key's sequence) at the current time: returns how
     * many it took, 0 when it has no room. Taking whole characters only is the component's choice; the default takes
     * nothing. Not an edit of the document.
     */
    default int acceptBytes(BehaviorContext context, byte[] bytes) {
        return 0;
    }

    /** An edit of the typed text not read yet (Logisim's arrows in its Keyboard queue). The default ignores it. */
    default void editTyping(BehaviorContext context, TypingEdit edit) {
    }

    /**
     * This behaviour replaces {@code previous}, the one the same component (same type) ran with before a parameter
     * change rebuilt it: it may take over what {@code previous} held (a Terminal keeps its screen when its rows
     * change). Called by {@code SimulationEngine#update} before {@link #initialize}; never by «Reiniciar», which starts
     * every part from nothing. {@code previous} no longer runs. Default: nothing is taken.
     */
    default void adoptStateFrom(Behavior previous) {
    }

    /**
     * An immutable copy of everything this behaviour keeps between events, so that {@link #restoreState} can bring it
     * back later («volver atrás»). A behaviour with mutable fields must override it and {@link #restoreState}
     * together. Default: {@link BehaviorState#NONE} (nothing kept).
     */
    default BehaviorState saveState() {
        return BehaviorState.NONE;
    }

    /**
     * Puts back the state {@link #saveState} returned earlier on this same behaviour object. Never schedules events
     * nor drives pins: the engine restores the queue and the pins itself. Default: nothing to restore.
     */
    default void restoreState(BehaviorState state) {
    }

    /**
     * Whether this behaviour makes sound frames the engine hands to whoever listens ({@link #takeSoundFrames}). False
     * for every part but a sound chip.
     */
    default boolean makesSound() {
        return false;
    }

    /**
     * The sound frames made since the last call, oldest first (packed as {@code GameBoySoundFrame} says); none are
     * kept after. Side output of the running part: a «Play hacia atrás» piece collects them while it re-simulates, so
     * the sound can be played reversed.
     */
    default int[] takeSoundFrames() {
        return NO_SOUND_FRAMES;
    }

    /** Drops the sound frames not taken (a step, a rewind or a walk nobody listens to). */
    default void discardSoundFrames() {
    }
}
