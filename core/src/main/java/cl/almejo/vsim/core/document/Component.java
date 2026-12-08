package cl.almejo.vsim.core.document;

import cl.almejo.vsim.core.component.appearance.ComponentAppearance;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A placed component. {@code position} is the origin of the component's local coordinates; {@code mirrored} flips the
 * part inside its own box before the {@code rotation} (local x becomes width − x, see {@link Orientation}), so its box
 * is the same mirrored or not; {@code labelOffset} is where the user moved the label (empty = the automatic place).
 * {@code memoryContents} is a user-component piece's own initial contents of memories inside it (spec §6.6b), by the
 * memory's path inside the piece ({@code "c10"}, {@code "c2/c10"} for a deeper one), each as
 * {@code MemoryContents.encode()} gives it; empty for every other part and for a piece that uses its component's
 * contents.
 */
public record Component(ElementId id, String typeId, GridPoint position, Rotation rotation, boolean mirrored,
                        Map<String, Object> parameters, String label, Optional<LabelOffset> labelOffset,
                        Optional<ComponentAppearance> appearance, Map<String, String> memoryContents)
        implements DocumentElement {

    /** A component whose label sits at the automatic place. */
    public Component(ElementId id, String typeId, GridPoint position, Rotation rotation,
                     Map<String, Object> parameters, String label) {
        this(id, typeId, position, rotation, parameters, label, Optional.empty());
    }

    /** A placed component without its own appearance. */
    public Component(ElementId id, String typeId, GridPoint position, Rotation rotation,
                     Map<String, Object> parameters, String label, Optional<LabelOffset> labelOffset) {
        this(id, typeId, position, rotation, parameters, label, labelOffset, Optional.empty());
    }

    /** A placed component whose memories (if it is a piece with any) use its component's contents. */
    public Component(ElementId id, String typeId, GridPoint position, Rotation rotation,
                     Map<String, Object> parameters, String label, Optional<LabelOffset> labelOffset,
                     Optional<ComponentAppearance> appearance) {
        this(id, typeId, position, rotation, parameters, label, labelOffset, appearance, Map.of());
    }

    /** An unmirrored placed component (a new part; a copy keeps its own mirror through the {@code with…} methods). */
    public Component(ElementId id, String typeId, GridPoint position, Rotation rotation,
                     Map<String, Object> parameters, String label, Optional<LabelOffset> labelOffset,
                     Optional<ComponentAppearance> appearance, Map<String, String> memoryContents) {
        this(id, typeId, position, rotation, false, parameters, label, labelOffset, appearance, memoryContents);
    }

    public Component {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(typeId, "typeId");
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(rotation, "rotation");
        // a screen, table or display is never mirrored, whichever way it came (a file, a paste, the AI)
        mirrored = mirrored && StandardComponentTypes.isMirrorable(typeId);
        parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
        label = label == null ? "" : label;
        labelOffset = labelOffset == null ? Optional.empty() : labelOffset;
        Objects.requireNonNull(appearance, "appearance");
        memoryContents = memoryContents == null ? Map.of() : Map.copyOf(memoryContents);
    }

    public Component withPosition(GridPoint newPosition) {
        return new Component(id, typeId, newPosition, rotation, mirrored, parameters, label, labelOffset,
                appearance, memoryContents);
    }

    /** This component under another id, everything else kept (a pasted or renamed copy). */
    public Component withId(ElementId newId) {
        return new Component(newId, typeId, position, rotation, mirrored, parameters, label, labelOffset,
                appearance, memoryContents);
    }

    /** Its rotation and mirror together. */
    public Orientation orientation() {
        return new Orientation(rotation, mirrored);
    }

    public Component withOrientation(Orientation newOrientation) {
        return new Component(id, typeId, position, newOrientation.rotation(), newOrientation.mirrored(), parameters,
                label, labelOffset, appearance, memoryContents);
    }

    public Component withMirrored(boolean newMirrored) {
        return new Component(id, typeId, position, rotation, newMirrored, parameters, label, labelOffset,
                appearance, memoryContents);
    }

    public Component withRotation(Rotation newRotation) {
        return new Component(id, typeId, position, newRotation, mirrored, parameters, label, labelOffset,
                appearance, memoryContents);
    }

    public Component withParameters(Map<String, Object> newParameters) {
        return new Component(id, typeId, position, rotation, mirrored, newParameters, label, labelOffset,
                appearance, memoryContents);
    }

    public Component withLabel(String newLabel) {
        return new Component(id, typeId, position, rotation, mirrored, parameters, newLabel, labelOffset,
                appearance, memoryContents);
    }

    public Component withLabelOffset(Optional<LabelOffset> newLabelOffset) {
        return new Component(id, typeId, position, rotation, mirrored, parameters, label, newLabelOffset,
                appearance, memoryContents);
    }

    public Component withAppearance(Optional<ComponentAppearance> newAppearance) {
        return new Component(id, typeId, position, rotation, mirrored, parameters, label, labelOffset,
                newAppearance, memoryContents);
    }

    /** This piece with {@code newMemoryContents} as its own memory contents (see the record's description). */
    public Component withMemoryContents(Map<String, String> newMemoryContents) {
        return new Component(id, typeId, position, rotation, mirrored, parameters, label, labelOffset, appearance,
                newMemoryContents);
    }

    @Override
    public Component translate(int deltaX, int deltaY) {
        return withPosition(position.translate(deltaX, deltaY));
    }
}
