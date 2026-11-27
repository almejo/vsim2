package cl.almejo.vsim.core.command;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentDefinition;

import java.util.Optional;

/**
 * Palette ▸ Memoria ▸ «Máquina de estados» (spec §1 «Create»): puts a new machine's {@code definition} in the
 * document and places one piece of it with its top-left at {@code origin}, as one undo step
 * ({@link CreateComponentCommand}).
 */
public final class CreateMachineCommand implements Command {

    private final CreateComponentCommand creation;

    /** @throws IllegalArgumentException when {@code definition} is not a machine */
    public CreateMachineCommand(ComponentDefinition definition, GridPoint origin) {
        if (!definition.isMachine()) {
            throw new IllegalArgumentException(definition.id() + " is not a state machine");
        }
        this.creation = new CreateComponentCommand(definition, origin, "command.createMachine");
    }

    /** @throws IllegalArgumentException when the document already has a definition with the machine's id */
    @Override
    public void apply(CircuitDocument document) {
        creation.apply(document);
    }

    @Override
    public void revert(CircuitDocument document) {
        creation.revert(document);
    }

    /** The placed piece, so the editor can select it; empty before the first apply. */
    public Optional<ElementId> instanceId() {
        return creation.instanceId();
    }

    public ComponentDefinition definition() {
        return creation.definition();
    }

    @Override
    public String description() {
        return creation.description();
    }
}
