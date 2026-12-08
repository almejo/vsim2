package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.WidthsFollowConnectionCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.MultiBitOrientation;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.ui.snap.SnappedPlacement;
import cl.almejo.vsim.ui.tunnel.NewTunnels;
import cl.almejo.vsim.ui.wiring.WidthsFollowNotice;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Adds one component with its starting parameters (the defaults; a tunnel proposes a name and a colour, see
 * {@link NewTunnels}; a palette preset such as NAND adds its own, {@code negate}) as one undo step and selects it.
 */
public final class ComponentPlacement {

    private static final ElementId PREVIEW_ID = new ElementId("placement");

    private ComponentPlacement() {
    }

    /**
     * Where a new {@code type} (with a preset's parameters) turned and mirrored as {@code orientation} lands when
     * the pointer is on {@code raw}: the magnet's answer for its box (the ghost of {@link PlaceComponentTool}, a
     * palette drop).
     */
    public static SnappedPlacement snapped(ToolContext context, ComponentType type, Map<String, Object> presetParameters,
                                           GridPoint raw, Orientation orientation) {
        Component atOrigin = newPart(context, type, PREVIEW_ID, GridPoint.ORIGIN, orientation, presetParameters);
        return SnappedPlacement.ofBox(context, Optional.of(type.bounds(atOrigin)), context.openDocument().registry(),
                raw);
    }

    public static Component place(ToolContext context, ComponentType type, GridPoint position, Rotation rotation) {
        return place(context, type, Map.of(), position, Orientation.of(rotation));
    }

    /**
     * Places {@code type} with {@code presetParameters} on top of its starting parameters (a NAND: an {@code and}
     * with {@code negate}); «Recientes» counts it by the entry it came from ({@code nand}).
     */
    public static Component place(ToolContext context, ComponentType type, Map<String, Object> presetParameters,
                                  GridPoint position, Orientation orientation) {
        Component component = newPart(context, type, context.openDocument().document().newComponentId(), position,
                orientation, presetParameters);
        WidthsFollowConnectionCommand command = WidthsFollowConnectionCommand.placing(
                new AddElementsCommand(List.of(component)), Set.of(component.id()), context.openDocument().registry(),
                context.openDocument()::compiledNetlistOf);
        context.openDocument().execute(command);
        WidthsFollowNotice.of(context.openDocument().document(), command).ifPresent(context::showNotice);
        NewTunnels.placed(context.openDocument(), component);
        context.selection().select(component.id());
        context.componentPlaced(StandardComponentTypes.nameId(type.id(), component.parameters()));
        context.repaint();
        return component;
    }

    /**
     * A new part as it is stored: a Switch or LED never keeps a mirror (it goes to the side its pin is on, the pin
     * where the mirror put it), so what is shown equals what reopening the file gives.
     */
    static Component newPart(ToolContext context, ComponentType type, ElementId id, GridPoint position,
                             Orientation orientation, Map<String, Object> presetParameters) {
        return MultiBitOrientation.normalized(type.newComponent(id, position, orientation,
                startingParameters(context, type, presetParameters), ""), type);
    }

    /** What a new {@code type} starts with: the tunnel's proposal (if a tunnel), then the preset's parameters. */
    static Map<String, Object> startingParameters(ToolContext context, ComponentType type,
                                                  Map<String, Object> presetParameters) {
        Map<String, Object> parameters = new HashMap<>(NewTunnels.parameters(context.openDocument(), type));
        parameters.putAll(presetParameters);
        return parameters;
    }
}
