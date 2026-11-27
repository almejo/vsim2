package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.ConversionCheck;
import cl.almejo.vsim.core.machine.convert.ConversionCost;
import cl.almejo.vsim.core.machine.convert.ConversionOptions;
import cl.almejo.vsim.core.machine.convert.ConversionPlan;
import cl.almejo.vsim.core.machine.convert.FlipFlopKind;
import cl.almejo.vsim.core.machine.convert.MachineConversion;
import cl.almejo.vsim.core.machine.convert.StateEncoding;
import cl.almejo.vsim.ui.karnaugh.Background;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * What «Convertir a circuito» shows and builds (decisions 2–4 of hitos 5–7), without Swing: the machine, the options
 * the user chose (state code in step 2, flip-flops and gates in step 5), the name of the new component and, worked
 * out off the EDT each time the options change ({@link Background}, a generation counter so a stale result never
 * overwrites a newer one), the costs of the three codes, the plan of the chosen one, the component it builds and the
 * check that it does what the machine does. When the chosen code cannot be built (binary or Gray of a machine too big
 * for a truth table), one flip-flop per state is taken instead.
 */
public final class ConversionAssistantModel {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConversionAssistantModel.class);

    /**
     * One result of the work: for {@code options} (maybe another code than asked), the costs of the three codes, the
     * plan, and, when it can be built, the component and its check.
     */
    public record Preview(ConversionOptions options, Map<StateEncoding, ConversionCost> costs, ConversionPlan plan,
                          Optional<DefinitionBundle> bundle, Optional<ConversionCheck> check) {
    }

    private final StateMachine machine;
    private final String machineName;
    private final String definitionId;
    private final ComponentTypeRegistry registry;
    private final Background background;
    private final Function<String, Optional<String>> nameProblem;
    private final List<Runnable> listeners = new ArrayList<>();
    private ConversionOptions options = ConversionOptions.DEFAULTS;
    private String name;
    private Optional<Preview> preview = Optional.empty();
    private boolean failed;
    private int generation;

    /**
     * @param machineName  the machine's name: the frame of the circuit is titled with it
     * @param definitionId the id the new component gets
     * @param name         the name proposed for the new component («Detector 11 · circuito»)
     * @param nameProblem  why a name cannot be the new component's, as the user reads it; empty when it can
     * @param registry     the types the work reads on the {@code background} worker: never a document's own registry
     *                     (it is EDT-only); the registered types are enough (the circuit is built of standard parts)
     */
    public ConversionAssistantModel(StateMachine machine, String machineName, String definitionId, String name,
                                    Function<String, Optional<String>> nameProblem,
                                    ComponentTypeRegistry registry, Background background) {
        this.machine = Objects.requireNonNull(machine, "machine");
        this.machineName = Objects.requireNonNull(machineName, "machineName");
        this.definitionId = Objects.requireNonNull(definitionId, "definitionId");
        this.name = Objects.requireNonNull(name, "name");
        this.nameProblem = Objects.requireNonNull(nameProblem, "nameProblem");
        this.registry = Objects.requireNonNull(registry, "registry");
        this.background = Objects.requireNonNull(background, "background");
        compute();
    }

    public StateMachine machine() {
        return machine;
    }

    /** The types the background work reads (see the constructor). */
    public ComponentTypeRegistry registry() {
        return registry;
    }

    public String machineName() {
        return machineName;
    }

    public ConversionOptions options() {
        return options;
    }

    /** The latest result, for the options it says; empty while the first is being worked out. */
    public Optional<Preview> preview() {
        return preview;
    }

    /** Whether the options changed and their result is not in yet. */
    public boolean working() {
        return !failed && preview.map(shown -> !shown.options().equals(options)).orElse(true);
    }

    /** Whether working the options out failed (a bug: the log has it). */
    public boolean failed() {
        return failed;
    }

    public String name() {
        return name;
    }

    public void setName(String newName) {
        if (!newName.equals(name)) {
            name = newName;
            fire();
        }
    }

    /** Why the name cannot be used; empty when it can. */
    public Optional<String> nameProblem() {
        return nameProblem.apply(name);
    }

    public void chooseEncoding(StateEncoding encoding) {
        change(options.withEncoding(encoding));
    }

    public void chooseFlipFlops(FlipFlopKind kind) {
        change(options.withFlipFlops(kind));
    }

    public void chooseGates(GeneratorOptions.GateStyle gates) {
        GeneratorOptions current = options.gates();
        change(new ConversionOptions(options.encoding(), options.flipFlops(),
                new GeneratorOptions(gates, current.form(), current.shareTerms())));
    }

    /** Whether «Crear» can build: the result of these options is in, it can be built and the name is good. */
    public boolean canCreate() {
        return !working() && preview.flatMap(Preview::bundle).isPresent() && nameProblem().isEmpty();
    }

    /** The definition «Crear» puts in the circuit: the built component with the name the user gave. */
    public Optional<ComponentDefinition> definitionToCreate() {
        if (!canCreate()) {
            return Optional.empty();
        }
        ComponentDefinition built = preview.flatMap(Preview::bundle).orElseThrow().root();
        return Optional.of(new ComponentDefinition(built.id(), name.strip(), built.description(), built.size(),
                built.pinout(), built.body()));
    }

    public Runnable addListener(Runnable listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
        return () -> listeners.remove(listener);
    }

    private void change(ConversionOptions newOptions) {
        if (!newOptions.equals(options)) {
            options = newOptions;
            failed = false;
            compute();
            fire();
        }
    }

    private void compute() {
        int asked = ++generation;
        ConversionOptions wanted = options;
        background.run(() -> work(wanted), result -> arrived(asked, result), failure -> workFailed(asked, failure));
    }

    /** Off the EDT: the costs, the plan (one flip-flop per state when the code asked for cannot be built), the rest. */
    private Preview work(ConversionOptions wanted) {
        Map<StateEncoding, ConversionCost> costs = MachineConversion.costs(machine, wanted.flipFlops(),
                wanted.gates().gates());
        ConversionOptions effective = costs.get(wanted.encoding()).available() ? wanted
                : wanted.withEncoding(StateEncoding.ONE_HOT);
        ConversionPlan plan = MachineConversion.plan(machine, effective);
        if (!plan.available()) {
            return new Preview(effective, costs, plan, Optional.empty(), Optional.empty());
        }
        DefinitionBundle bundle = MachineConversion.build(machine, plan, definitionId, name, machineName, registry);
        ConversionCheck check = MachineConversion.verify(machine, bundle, registry);
        return new Preview(effective, costs, plan, Optional.of(bundle), Optional.of(check));
    }

    private void arrived(int asked, Preview result) {
        if (asked != generation) {
            return;
        }
        failed = false;
        options = result.options();
        preview = Optional.of(result);
        fire();
    }

    private void workFailed(int asked, Throwable failure) {
        LOGGER.error("Could not convert the machine", failure);
        if (asked == generation) {
            failed = true;
            fire();
        }
    }

    private void fire() {
        List.copyOf(listeners).forEach(Runnable::run);
    }
}
