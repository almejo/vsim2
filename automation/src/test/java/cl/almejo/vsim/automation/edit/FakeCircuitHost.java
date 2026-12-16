package cl.almejo.vsim.automation.edit;

import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.DocumentSummary;
import cl.almejo.vsim.automation.DocumentVersion;
import cl.almejo.vsim.automation.FakeAutomationHost;
import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.command.History;
import cl.almejo.vsim.core.command.SetSwitchValueCommand;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.netlist.ProbeNaming;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * A headless editor for the edit tests: open circuits with their own history and registry, and the work of the AI run
 * at once on the calling thread (standing in for the editor thread).
 */
final class FakeCircuitHost extends FakeAutomationHost {

    private static final ComponentTypeRegistry BASE_REGISTRY = StandardComponentTypes.registry();

    private final Map<DocumentId, Circuit> circuits = new LinkedHashMap<>();
    /** True while the work given to {@link #onCircuit} runs: what the editor thread would be doing. */
    private volatile boolean onEditorThread;

    Circuit open(String id) {
        Circuit circuit = new Circuit(new CircuitDocument());
        circuits.put(new DocumentId(id), circuit);
        return circuit;
    }

    void close(String id) {
        circuits.remove(new DocumentId(id));
    }

    @Override
    protected List<DocumentSummary> openDocuments() {
        return circuits.entrySet().stream()
                .map(entry -> new DocumentSummary(entry.getKey(), entry.getKey().value(), entry.getValue().version(),
                        entry.getValue().history().isModified()))
                .toList();
    }

    @Override
    public <T> CompletableFuture<T> onCircuit(DocumentId document, Function<EditableCircuit, T> work) {
        Circuit circuit = circuits.get(document);
        if (circuit == null) {
            return CompletableFuture.failedFuture(new AutomationException(AutomationError.DOCUMENT_CLOSED, "closed"));
        }
        return run(() -> {
            onEditorThread = true;
            try {
                return work.apply(circuit);
            } finally {
                onEditorThread = false;
            }
        });
    }

    /** Whether the work given to {@link #onCircuit} is running now: the editor thread is busy with it. */
    boolean onEditorThread() {
        return onEditorThread;
    }

    /** One open circuit: its version grows with every change of its history's content, like {@code OpenDocument}. */
    static final class Circuit implements EditableCircuit {

        private final CircuitDocument document;
        private final ComponentTypeRegistry registry;
        private final History history;
        private long changeCount;
        private Command lastTop;
        private List<DefinitionBundle> library = List.of();
        private ProbeNaming probeNaming = ProbeNaming.NONE;
        /** What this place refuses every edit with, like a state machine's body; null: it takes them. */
        private AutomationException refusal;
        private final Set<String> underTest = new HashSet<>();

        Circuit(CircuitDocument document) {
            this.document = document;
            this.registry = BASE_REGISTRY.copy();
            this.registry.addResolver(SubcircuitTypes.resolverFor(document));
            this.history = new History(document);
            // Like OpenDocument.contentVersion(): every edit, undo and redo moves it, a save or a switch click does
            // not.
            history.addListener(changed -> {
                Command top = changed.undoCommand().orElse(null);
                if (top != lastTop) {
                    lastTop = top;
                    if (changed.lastChange().filter(SetSwitchValueCommand.class::isInstance).isEmpty()) {
                        changeCount++;
                    }
                }
            });
        }

        @Override
        public CircuitDocument document() {
            return document;
        }

        @Override
        public ComponentTypeRegistry registry() {
            return registry;
        }

        @Override
        public History history() {
            return history;
        }

        @Override
        public void execute(Command command) {
            requireAccepts(command);
            history.execute(command);
        }

        @Override
        public void requireAccepts(Command command) {
            if (refusal != null) {
                throw refusal;
            }
        }

        /** From now on every edit is refused with {@code newRefusal}, as a state machine's body place does. */
        void refuseEdits(AutomationException newRefusal) {
            refusal = newRefusal;
        }

        @Override
        public DocumentVersion version() {
            return new DocumentVersion(changeCount);
        }

        @Override
        public List<DefinitionBundle> library() {
            return library;
        }

        @Override
        public ProbeNaming probeNaming() {
            return probeNaming;
        }

        void useProbeNaming(ProbeNaming naming) {
            probeNaming = naming;
        }

        /** The user tests machine {@code definitionId} from now on, as «Modo prueba» does. */
        void startTesting(String definitionId) {
            underTest.add(definitionId);
        }

        @Override
        public Set<String> machinesUnderTest() {
            return Set.copyOf(underTest);
        }

        void useLibrary(List<DefinitionBundle> newLibrary) {
            library = List.copyOf(newLibrary);
        }

        List<String> elementIds() {
            return document.elements().stream().map(element -> element.id().value()).toList();
        }
    }
}
