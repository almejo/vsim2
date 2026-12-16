package cl.almejo.vsim.automation.edit;

import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.automation.PinReference;
import cl.almejo.vsim.automation.PlainText;
import cl.almejo.vsim.automation.check.MeasuredBounds;
import cl.almejo.vsim.automation.check.TextMeasure;
import cl.almejo.vsim.automation.edit.EditOperation.AddGuide;
import cl.almejo.vsim.automation.edit.EditOperation.AddNote;
import cl.almejo.vsim.automation.edit.EditOperation.AddStickyNote;
import cl.almejo.vsim.automation.edit.EditOperation.AddWire;
import cl.almejo.vsim.automation.edit.EditOperation.Connect;
import cl.almejo.vsim.automation.edit.EditOperation.CreateComponent;
import cl.almejo.vsim.automation.edit.EditOperation.CreateMachine;
import cl.almejo.vsim.automation.edit.EditOperation.ConvertMachine;
import cl.almejo.vsim.automation.edit.EditOperation.EditMachine;
import cl.almejo.vsim.automation.edit.EditOperation.Delete;
import cl.almejo.vsim.automation.edit.EditOperation.MakeFrame;
import cl.almejo.vsim.automation.edit.EditOperation.Move;
import cl.almejo.vsim.automation.edit.EditOperation.PlaceInstance;
import cl.almejo.vsim.automation.edit.EditOperation.PlacePart;
import cl.almejo.vsim.automation.edit.EditOperation.RemoveGuide;
import cl.almejo.vsim.automation.edit.EditOperation.SetComponentShape;
import cl.almejo.vsim.automation.edit.EditOperation.SetLabel;
import cl.almejo.vsim.automation.edit.EditOperation.SetMemoryContents;
import cl.almejo.vsim.automation.edit.EditOperation.SetParameters;
import cl.almejo.vsim.automation.edit.EditOperation.SetStickyItem;
import cl.almejo.vsim.automation.edit.EditOperation.TidyWires;
import cl.almejo.vsim.automation.edit.EditReceipt.ConnectionReport;
import cl.almejo.vsim.automation.edit.EditReceipt.CreatedComponent;
import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.AddWireCommand;
import cl.almejo.vsim.core.command.ChangeAppearanceCommand;
import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.command.ChangeParametersWithWiresCommand;
import cl.almejo.vsim.core.command.ChangeStickyNoteCommand;
import cl.almejo.vsim.core.command.ConnectedWidths;
import cl.almejo.vsim.core.command.CreateFrameCommand;
import cl.almejo.vsim.core.command.MoveWithWiresCommand;
import cl.almejo.vsim.core.command.PinJoinCheck;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.command.RemoveElementsCommand;
import cl.almejo.vsim.core.command.ReplaceContentCommand;
import cl.almejo.vsim.core.command.SetGuidesCommand;
import cl.almejo.vsim.core.command.SetLabelCommand;
import cl.almejo.vsim.core.command.SetNoteStyleCommand;
import cl.almejo.vsim.core.command.TidyWiresCommand;
import cl.almejo.vsim.core.component.ComponentPreset;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ElementBounds;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.appearance.ComponentAppearance;
import cl.almejo.vsim.core.component.appearance.DraftProblem;
import cl.almejo.vsim.core.component.appearance.SymbolDraft;
import cl.almejo.vsim.core.component.appearance.SymbolTemplates;
import cl.almejo.vsim.core.component.standard.ConstantFormatChange;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.MultiBitOrientation;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.TerminalTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.FrameContents;
import cl.almejo.vsim.core.document.FrameTint;
import cl.almejo.vsim.core.document.Guide;
import cl.almejo.vsim.core.document.NoteStyle;
import cl.almejo.vsim.core.document.StickyChecklist;
import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.document.StickyContent;
import cl.almejo.vsim.core.document.StickyItem;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.StickyText;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.LegacyGateMigration;
import cl.almejo.vsim.core.layout.CircuitTidy;
import cl.almejo.vsim.core.layout.CircuitTidyOptions;
import cl.almejo.vsim.core.layout.CircuitTidyPlan;
import cl.almejo.vsim.core.layout.TextBoxes;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.ConvertedSelection;
import cl.almejo.vsim.core.library.DefinitionBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.DefinitionIds;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.library.DefinitionUpdateSafety;
import cl.almejo.vsim.core.library.PinBridges;
import cl.almejo.vsim.core.library.PinOrder;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.logic.Bit;
import cl.almejo.vsim.core.logic.TruthTableSpec;
import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.ConversionCheck;
import cl.almejo.vsim.core.machine.convert.ConversionOptions;
import cl.almejo.vsim.core.machine.convert.ConversionPlan;
import cl.almejo.vsim.core.machine.convert.MachineConversion;
import cl.almejo.vsim.automation.read.MachineProblemViews;
import cl.almejo.vsim.automation.machine.MachineReferences;
import cl.almejo.vsim.core.library.TestParts;
import cl.almejo.vsim.core.library.UnsafeDefinitionUpdateException;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.netlist.ProbeNaming;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.core.wiring.ShapeChangePlan;
import cl.almejo.vsim.core.wiring.TidyOptions;
import cl.almejo.vsim.core.wiring.TidyPlan;
import cl.almejo.vsim.core.wiring.WireTidy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * Carries out an AI edit call on a {@link CircuitDocument#copy() candidate copy} of the circuit (A§6.2): every
 * operation in order, with the commands the user's own actions use, resolving aliases, pins, widths and routes. The
 * first operation that cannot be done throws an {@link AutomationException} naming it, and the circuit itself was
 * never touched; when all succeed, the candidate is the circuit as the call leaves it, ready to be written in one
 * step.
 */
final class EditPlanner {

    /**
     * The most operations one call may carry: a whole stage is a few dozen; more is a mistake or a runaway. Every
     * placement and connect compiles the netlist on the editor thread (review M8: 199 of them on a circuit of 500
     * parts take about half a second), so the limit also bounds how long the editor waits.
     */
    static final int MAXIMUM_OPERATIONS = 200;

    /** Targets that name what an earlier operation of the call made start with this. */
    static final String ALIAS_PREFIX = "new:";

    /** Grid units between a frame and what it wraps, as «Enmarcar selección» leaves them. */
    private static final int FRAME_MARGIN = 2;
    /** Grid units the frame's title bar takes above the margin. */
    private static final int FRAME_TITLE_ROOM = 2;

    /**
     * What the call leaves: the candidate circuit and what the receipt reports. {@code layoutGuides}: the guides this
     * edit added only to align ({@code AddGuide.layoutOnly}); {@code registry}: the candidate's own registry (it knows
     * the components the call created); {@code machines}: the ids of the state machines it changed or converted
     * (refused while the user tests one of them).
     */
    record PlannedEdit(CircuitDocument candidate, Map<String, String> aliases, List<ConnectionReport> connections,
                       List<CreatedComponent> components, List<String> warnings, List<Guide> layoutGuides,
                       ComponentTypeRegistry registry, Set<String> machines) {
    }

    private final CircuitDocument original;
    private final Function<String, Optional<MemoryContents>> ownContents;
    private final ComponentTypeRegistry liveRegistry;
    private final List<DefinitionBundle> library;
    private final TextMeasure measure;
    /** The name a deleted part's unnamed waveform channel showed, stored in it when it moves (keeps its row's name). */
    private final ProbeNaming naming;
    private final CircuitDocument candidate;
    private final ComponentTypeRegistry registry;
    private final CandidateNetlist netlists;
    private final ConnectRouting routing;
    private final Map<String, ElementId> elementAliases = new LinkedHashMap<>();
    private final Map<String, String> definitionAliases = new LinkedHashMap<>();
    private final Map<String, String> aliases = new LinkedHashMap<>();
    private final List<ConnectionReport> connections = new ArrayList<>();
    private final List<CreatedComponent> components = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<Guide> layoutGuides = new ArrayList<>();
    private final MachinePlanning machines;
    private int operationIndex;

    private EditPlanner(CircuitDocument original, ComponentTypeRegistry liveRegistry,
                        List<DefinitionBundle> library, TextMeasure measure, ProbeNaming naming,
                        Function<String, Optional<MemoryContents>> ownContents) {
        this.ownContents = ownContents;
        this.naming = naming;
        this.original = original;
        this.liveRegistry = liveRegistry;
        this.library = List.copyOf(library);
        this.measure = measure;
        this.candidate = original.copy();
        // The live registry resolves the live circuit's components; the candidate needs its own (it may add one).
        this.registry = liveRegistry.copy();
        this.registry.addResolver(SubcircuitTypes.resolverFor(candidate));
        this.netlists = new CandidateNetlist(registry);
        this.routing = new ConnectRouting(candidate, registry, netlists, this::reference);
        this.machines = new MachinePlanning(candidate);
    }

    /**
     * Carries out {@code operations} on a copy of {@code document}; {@code registry} is the circuit's own. Neither is
     * changed. {@code library} is the user's library: an instance of one of its components brings the component's
     * definitions into the circuit, as placing it from the palette does. {@code measure} places the texts as the
     * editor draws them, so a frame wraps its notes and part labels whole; {@code naming} gives the name a waveform
     * channel with no name of its own shows, stored in it when a deletion moves it.
     *
     * @throws AutomationException for the first operation that cannot be done, with its index in the recovery data
     */
    static PlannedEdit plan(CircuitDocument document, ComponentTypeRegistry registry,
                            List<EditOperation> operations) {
        return plan(document, registry, List.of(), TextMeasure.APPROXIMATE, ProbeNaming.NONE, operations);
    }

    static PlannedEdit plan(CircuitDocument document, ComponentTypeRegistry registry, List<DefinitionBundle> library,
                            TextMeasure measure, ProbeNaming naming, List<EditOperation> operations) {
        return plan(document, registry, library, measure, naming, operations, memoryId -> Optional.empty());
    }

    /**
     * As above; {@code ownContents} gives the words a memory starts from when they are not the part's: a piece's own
     * contents (spec §6.6b), so {@code SetMemoryContents} adds to those.
     */
    static PlannedEdit plan(CircuitDocument document, ComponentTypeRegistry registry, List<DefinitionBundle> library,
                            TextMeasure measure, ProbeNaming naming, List<EditOperation> operations,
                            Function<String, Optional<MemoryContents>> ownContents) {
        if (operations.isEmpty()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "An edit needs at least one operation");
        }
        if (operations.size() > MAXIMUM_OPERATIONS) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "An edit carries at most "
                    + MAXIMUM_OPERATIONS + " operations; split it", Map.of("maximum", MAXIMUM_OPERATIONS));
        }
        EditPlanner planner = new EditPlanner(document, registry, library, measure, naming, ownContents);
        for (EditOperation operation : operations) {
            planner.carryOut(operation);
            planner.operationIndex++;
        }
        planner.warnAboutNewWidthMismatches();
        planner.machines.warnAboutErrors(planner.warnings);
        return new PlannedEdit(planner.candidate, planner.aliases, planner.connections, planner.components,
                planner.warnings, List.copyOf(planner.layoutGuides), planner.registry, planner.machines.touched());
    }

    /** The farthest an AI edit places or moves anything from the origin, in grid units. */
    static final int MAXIMUM_COORDINATE = 1_000_000;

    /** The most words one SetMemoryContents writes. */
    static final int MAXIMUM_MEMORY_WORDS = 4096;

    private void carryOut(EditOperation operation) {
        try {
            requirePlainTexts(operation);
            requireWithinLimits(operation);
            switch (operation) {
                case PlacePart placePart -> placePart(placePart);
                case SetParameters setParameters -> setParameters(setParameters);
                case SetLabel setLabel -> setLabel(setLabel);
                case Connect connect -> connect(connect);
                case AddWire addWire -> addWire(addWire);
                case Move move -> move(move);
                case Delete delete -> delete(delete);
                case MakeFrame makeFrame -> makeFrame(makeFrame);
                case AddNote addNote -> addNote(addNote);
                case AddStickyNote addStickyNote -> addStickyNote(addStickyNote);
                case SetStickyItem setStickyItem -> setStickyItem(setStickyItem);
                case AddGuide addGuide -> addGuide(addGuide);
                case RemoveGuide removeGuide -> removeGuide(removeGuide);
                case CreateComponent createComponent -> createComponent(createComponent);
                case PlaceInstance placeInstance -> placeInstance(placeInstance);
                case SetComponentShape setComponentShape -> setComponentShape(setComponentShape);
                case SetMemoryContents setMemoryContents -> setMemoryContents(setMemoryContents);
                case TidyWires tidyWires -> tidyWires(tidyWires);
                case CreateMachine createMachine -> createMachine(createMachine);
                case EditMachine editMachine -> editMachine(editMachine);
                case ConvertMachine convertMachine -> convertMachine(convertMachine);
            }
        } catch (AutomationException refusal) {
            throw located(operation, refusal.error(), refusal.getMessage(), refusal.recovery());
        } catch (IllegalArgumentException invalid) {
            throw located(operation, AutomationError.INVALID_PARAMETER, ParameterProblemWords.of(invalid), Map.of());
        }
    }

    /** The texts of {@code operation} that Swing shows: never HTML (review M4). */
    private static void requirePlainTexts(EditOperation operation) {
        switch (operation) {
            case PlacePart placePart -> PlainText.require(placePart.label(), "label");
            case SetLabel setLabel -> setLabel.text().ifPresent(text -> PlainText.require(text, "label"));
            case MakeFrame makeFrame -> PlainText.require(makeFrame.title(), "frame title");
            case AddNote addNote -> PlainText.require(addNote.text(), "note");
            case AddStickyNote addStickyNote -> {
                addStickyNote.text().ifPresent(text -> PlainText.require(text, "sticky note"));
                addStickyNote.items().ifPresent(items -> items.forEach(item -> PlainText.require(item,
                        "sticky note item")));
            }
            case CreateComponent createComponent -> {
                PlainText.require(createComponent.name(), "component name");
                createComponent.pinNames().values().forEach(name -> PlainText.require(name, "pin name"));
            }
            default -> {
            }
        }
    }

    /** The positions, sizes and deltas of {@code operation} stay within ±{@link #MAXIMUM_COORDINATE} grid units. */
    private static void requireWithinLimits(EditOperation operation) {
        switch (operation) {
            case PlacePart placePart -> {
                requireWithinLimit("x", placePart.x());
                requireWithinLimit("y", placePart.y());
            }
            case PlaceInstance placeInstance -> {
                requireWithinLimit("x", placeInstance.x());
                requireWithinLimit("y", placeInstance.y());
            }
            case AddNote addNote -> {
                requireWithinLimit("x", addNote.x());
                requireWithinLimit("y", addNote.y());
            }
            case AddStickyNote sticky -> {
                requireWithinLimit("x", sticky.x());
                requireWithinLimit("y", sticky.y());
                sticky.width().ifPresent(width -> requireWithinLimit("width", width));
                sticky.height().ifPresent(height -> requireWithinLimit("height", height));
            }
            case AddGuide addGuide -> requireWithinLimit("position", addGuide.position());
            // RemoveGuide and Move are not bounded here: a file may hold guides and elements past the limit, and the
            // AI may take them out or bring them closer; only where a move ends is checked (requireMovedWithinLimit)
            case AddWire addWire -> requirePointsWithinLimit(addWire.points(), "points");
            case Connect connect -> requirePointsWithinLimit(connect.via(), "via");
            case MakeFrame makeFrame -> makeFrame.bounds().ifPresent(EditPlanner::requireBoundsWithinLimit);
            case SetComponentShape setComponentShape -> setComponentShape.pins().forEach(pin -> {
                requireWithinLimit("pins.x", pin.x());
                requireWithinLimit("pins.y", pin.y());
            });
            default -> {
            }
        }
    }

    private static void requireBoundsWithinLimit(Bounds bounds) {
        requireWithinLimit("bounds.x", bounds.x());
        requireWithinLimit("bounds.y", bounds.y());
        requireWithinLimit("bounds.width", bounds.width());
        requireWithinLimit("bounds.height", bounds.height());
        requireWithinLimit("bounds.x + width", (long) bounds.x() + bounds.width());
        requireWithinLimit("bounds.y + height", (long) bounds.y() + bounds.height());
    }

    private static void requirePointsWithinLimit(List<GridPoint> points, String name) {
        for (GridPoint point : points) {
            requireWithinLimit(name + ".x", point.x());
            requireWithinLimit(name + ".y", point.y());
        }
    }

    private static void requireWithinLimit(String name, long value) {
        if (Math.abs(value) > MAXIMUM_COORDINATE) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "The value of " + name + " (" + value
                    + ") is too far from the origin: coordinates, sizes and moves stay within ±" + MAXIMUM_COORDINATE
                    + " grid units", Map.of("argument", name, "maximum", MAXIMUM_COORDINATE));
        }
    }

    private AutomationException located(EditOperation operation, AutomationError error, String message,
                                        Map<String, Object> recovery) {
        Map<String, Object> located = new LinkedHashMap<>(recovery);
        located.put("operation", operationIndex);
        located.put("kind", operation.kind());
        return new AutomationException(error, "Operation " + operationIndex + " (" + operation.kind()
                + ", counting from 0): "
                + message + ". Nothing was changed", located);
    }

    // --- parts ---

    private void placePart(PlacePart operation) {
        String alias = newAlias(operation.alias());
        Optional<ComponentPreset> preset = StandardComponentTypes.preset(operation.typeId());
        String typeId = preset.map(ComponentPreset::typeId).orElse(operation.typeId());
        // A preset is only a starting point: what the caller passes explicitly wins over its defaults.
        Map<String, Object> parameters = new HashMap<>();
        preset.ifPresent(found -> parameters.putAll(found.parameters()));
        parameters.putAll(operation.parameters());
        bringFromLibrary(typeId);
        ComponentType type = registry.find(typeId)
                .orElseThrow(() -> new AutomationException(AutomationError.INVALID_REFERENCE, "There is no component "
                        + "type " + operation.typeId() + "; " + legacyGateHint(operation.typeId())
                        + "describe the components to see the types"));
        requireKnownParameters(type, parameters);
        requireNotMemoryFiles(type, parameters);
        requireNotTerminalOutputFile(type, parameters);
        BusGroupsProblems.require(type, parameters, "the new " + typeId);
        Map<String, Object> stored = StandardComponentTypes.hasBitGroups(typeId)
                ? StandardComponentTypes.withCanonicalGroups(parameters) : parameters;
        if (operation.mirrored() && !StandardComponentTypes.isMirrorable(typeId)) {
            warnings.add(at() + "the " + typeId + " cannot be mirrored (what it shows is read): it was placed "
                    + "unmirrored");
        }
        Orientation orientation = new Orientation(operation.rotation(), operation.mirrored());
        // A multi-bit Switch or LED asked for turned stays upright with its pin where the turn would put it.
        Component component = MultiBitOrientation.normalized(type.newComponent(candidate.newComponentId(),
                new GridPoint(operation.x(), operation.y()), orientation, stored, operation.label()), type);
        place(component, alias);
    }

    /** For an old gate id such as {@code nand2}: what replaces it, so the AI corrects itself in one turn. */
    private static String legacyGateHint(String typeId) {
        return LegacyGateMigration.replacement(typeId)
                .map(found -> "use \"" + found.typeId() + "\" with \"inputs\": "
                        + found.parameters().get(StandardComponentTypes.GATE_INPUTS) + ", \"negate\": "
                        + found.parameters().get(StandardComponentTypes.NEGATE) + "; ")
                .orElse("");
    }

    private void placeInstance(PlaceInstance operation) {
        String alias = newAlias(operation.alias());
        ComponentDefinition definition = requireDefinition(operation.definition());
        Component instance = new Component(candidate.newComponentId(), SubcircuitTypes.typeIdOf(definition.id()),
                new GridPoint(operation.x(), operation.y()), operation.rotation(), Map.of(), "")
                .withMirrored(operation.mirrored());
        place(instance, alias);
    }

    private void place(Component component, String alias) {
        Netlist before = netlists.of(candidate);
        new AddElementsCommand(List.of(component)).apply(candidate);
        followWidths(before, Set.of(component.id()));
        nameElement(alias, component.id());
        warnAboutTouchingPins(component);
    }

    /** A part set down on a wire or on another pin joins it at once; the AI should know. */
    private void warnAboutTouchingPins(Component component) {
        Netlist netlist = netlists.of(candidate);
        ComponentType type = registry.typeOf(component);
        for (int pinIndex = 0; pinIndex < type.pinCount(); pinIndex++) {
            PinRef pin = new PinRef(component.id(), pinIndex);
            Net net = netlist.netForPin(pin).orElseThrow();
            List<PinReference> others = routing.references(net).stream()
                    .filter(other -> !other.elementId().equals(component.id().value()))
                    .toList();
            if (!others.isEmpty() || !net.wires().isEmpty()) {
                warnings.add(at() + component.id() + "." + type.pin(pinIndex).name() + " was set down touching "
                        + others + " " + net.wires().stream().map(ElementId::value).sorted().toList());
            }
        }
    }

    private void setParameters(SetParameters operation) {
        Component component = requireComponent(operation.target());
        ComponentType type = registry.require(component.typeId());
        requireKnownParameters(type, operation.parameters());
        requireNotMemoryFiles(type, operation.parameters());
        requireNotTerminalOutputFile(type, operation.parameters());
        Map<String, Object> merged = keepingConstantBits(type, component,
                busGroupsFor(type, component, operation.parameters()));
        BusGroupsProblems.require(type, merged, component.id().value());
        requireNoWrongJoin(component, merged);
        // the wires on pins the change moves follow them, as in the inspector (a wider Teclado carries AV and D)
        ChangeParametersWithWiresCommand.of(candidate, registry, component.id(), merged).apply(candidate);
    }

    /**
     * {@code merged} with a Constante's value written again in its new «Mostrar como» when the edit changes only the
     * format, as the inspector does ({@link ConstantFormatChange}): the bits it drives stay.
     */
    private static Map<String, Object> keepingConstantBits(ComponentType type, Component component,
                                                           Map<String, Object> merged) {
        Map<String, Object> resolved;
        try {
            resolved = type.resolveParameters(merged);
        } catch (IllegalArgumentException invalid) {
            return merged; // refused below with the usual message
        }
        Map<String, Object> kept = ConstantFormatChange.keepingTheBits(type.id(),
                type.resolveParameters(component.parameters()), resolved);
        if (kept == resolved) {
            return merged;
        }
        Map<String, Object> rewritten = new HashMap<>(merged);
        rewritten.put(StandardComponentTypes.VALUE, kept.get(StandardComponentTypes.VALUE));
        return rewritten;
    }

    /**
     * {@code component}'s parameters with {@code changed} over them. A bus splitter or joiner follows the editor: given
     * only a new «Ancho» its groups are regrouped for it, as in Propiedades, and its groups are stored in their
     * canonical text ({@code 0|1|2|3} on a 4-bit bus is {@code ""}).
     */
    private static Map<String, Object> busGroupsFor(ComponentType type, Component component,
                                                    Map<String, Object> changed) {
        Map<String, Object> merged = new HashMap<>(component.parameters());
        merged.putAll(changed);
        if (!StandardComponentTypes.hasBitGroups(type.id())) {
            return merged;
        }
        Map<String, Object> regrouped = changed.containsKey(StandardComponentTypes.GROUPS) ? merged
                : StandardComponentTypes.regroupedForWidth(component.parameters(), merged);
        return StandardComponentTypes.withCanonicalGroups(regrouped);
    }

    /**
     * A pin that appears (Q̅ shown) over a wire or a pin would short silently, and a bus part's pin that lands on a
     * wire of its own width would take another signal with no warning ({@link PinJoinCheck}, the editor's rule): the AI
     * is told to move the wire.
     */
    private void requireNoWrongJoin(Component component, Map<String, Object> rawParameters) {
        Optional<PinJoinCheck.PinJoin> join = PinJoinCheck.find(candidate, registry, component.id(), rawParameters);
        if (join.isEmpty()) {
            return;
        }
        String pinName = join.get().pinName();
        throw new AutomationException(AutomationError.INVALID_PARAMETER, switch (join.get().kind()) {
            case NEW_PIN_TOUCHES -> "The new pin " + pinName + " of " + component.id() + " would land on a wire or a "
                    + "pin and join it silently; move that wire or part first (nothing was changed)";
            case JOINS_ANOTHER_NET -> "The pin " + pinName + " of " + component.id() + " would land on a wire or pin "
                    + "of the same width it was not joined to, and its signal would go elsewhere silently; move that "
                    + "wire first or choose other groups (a touch of another width is allowed and shows as a width "
                    + "mismatch; nothing was changed)";
        });
    }

    /** A memory's contents and link are the user's (spec §9): the AI writes words with SetMemoryContents only. */
    private static void requireNotMemoryFiles(ComponentType type, Map<String, Object> parameters) {
        if (MemoryTypes.kindOf(type.id()).isPresent() && (parameters.containsKey(MemoryTypes.CONTENTS)
                || parameters.containsKey(MemoryTypes.LINK))) {
            throw new AutomationException(AutomationError.NOT_ALLOWED, "The contents and the link of a memory are not "
                    + "parameters the AI sets: write words with SetMemoryContents; linking a file is for the user "
                    + "(ask the user to do it)");
        }
    }

    /**
     * «Guardar salida» writes a file of the user's (it starts it over): the user turns it on and picks the file with
     * the editor's chooser; the AI never sets either.
     */
    private static void requireNotTerminalOutputFile(ComponentType type, Map<String, Object> parameters) {
        if (type.id().equals(StandardComponentTypes.TERMINAL) && (parameters.containsKey(TerminalTypes.SAVE_OUTPUT)
                || parameters.containsKey(TerminalTypes.OUTPUT_FILE))) {
            throw new AutomationException(AutomationError.NOT_ALLOWED, "A Terminal's " + TerminalTypes.SAVE_OUTPUT
                    + " and " + TerminalTypes.OUTPUT_FILE + " are not parameters the AI sets: saving the output "
                    + "writes a file of the user's, so the user turns it on and chooses the file in the editor (ask "
                    + "the "
                    + "user to do it)");
        }
    }

    private void setMemoryContents(SetMemoryContents operation) {
        Component component = requireComponent(operation.component());
        ComponentType type = registry.require(component.typeId());
        if (MemoryTypes.kindOf(type.id()).isEmpty()) {
            throw new AutomationException(AutomationError.INVALID_REFERENCE, operation.component() + " is a "
                    + type.id() + ", not a ram or rom");
        }
        Map<String, Object> resolved = type.resolveParameters(component.parameters());
        if (!((String) resolved.get(MemoryTypes.LINK)).isBlank()) {
            throw new AutomationException(AutomationError.NOT_ALLOWED, operation.component() + " is linked to the file "
                    + resolved.get(MemoryTypes.LINK) + ", which is the user's: ask the user to change the file or "
                    + "to unlink the memory");
        }
        long words = MemoryTypes.words(resolved);
        int width = ((Number) resolved.get(MemoryTypes.WIDTH)).intValue();
        if (operation.words().isEmpty() || operation.words().size() > MAXIMUM_MEMORY_WORDS) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "Give between 1 and "
                    + MAXIMUM_MEMORY_WORDS + " words per operation");
        }
        if (operation.firstAddress() < 0 || operation.firstAddress() > words - operation.words().size()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "Words " + operation.firstAddress() + ".."
                    + (operation.firstAddress() + operation.words().size() - 1) + " do not fit: the memory has "
                    + words + " words (addresses 0.." + (words - 1) + ")");
        }
        TreeMap<Long, Long> values = new TreeMap<>();
        long address = operation.firstAddress();
        for (String text : operation.words()) {
            values.put(address, wordOf(text, width, address));
            address++;
        }
        MemoryContents base = ownContents.apply(operation.component())
                .orElseGet(() -> MemoryContents.decode((String) resolved.get(MemoryTypes.CONTENTS)));
        MemoryContents contents = base.withAll(values);
        Map<String, Object> merged = new HashMap<>(component.parameters());
        merged.put(MemoryTypes.CONTENTS, contents.encode());
        new ChangeParametersCommand(component.id(), type, merged).apply(candidate);
    }

    private static long wordOf(String text, int width, long address) {
        String digits = text.trim().replaceFirst("^0[xX]", "");
        long value;
        try {
            value = Long.parseUnsignedLong(digits, 16);
        } catch (NumberFormatException invalid) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "Word at address " + address + " (\""
                    + text + "\") is not hexadecimal of up to 16 digits");
        }
        if (width < Long.SIZE && Long.compareUnsigned(value, (1L << width) - 1) > 0) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "Word at address " + address + " (\""
                    + text + "\") does not fit in " + width + " bits; nothing was written");
        }
        return value;
    }

    private static void requireKnownParameters(ComponentType type, Map<String, Object> parameters) {
        List<String> known = type.parameters().stream().map(ParameterSpec::name).toList();
        for (String name : parameters.keySet()) {
            if (!known.contains(name)) {
                throw new AutomationException(AutomationError.INVALID_PARAMETER, type.id() + " has no parameter "
                        + name + "; it has " + known, Map.of("parameters", known));
            }
        }
    }

    private void setLabel(SetLabel operation) {
        DocumentElement element = requireElement(operation.target());
        if (element instanceof Wire) {
            throw new AutomationException(AutomationError.INVALID_REFERENCE, element.id() + " is a wire: wires have "
                    + "no label");
        }
        if (operation.text().isEmpty() && operation.style().isEmpty()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "SetLabel needs a text, a style or "
                    + "both");
        }
        if (operation.style().isPresent() && !(element instanceof TextLabel)) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, element.id() + " is not a note: only "
                    + "notes have a style");
        }
        operation.text().ifPresent(text -> new SetLabelCommand(element.id(), text).apply(candidate));
        if (element instanceof TextLabel note) {
            operation.style().ifPresent(change -> restyle(note, change));
        }
    }

    /** Gives {@code note} the colours {@code change} names; nothing when they are the ones it has. */
    private void restyle(TextLabel note, NoteStyleChange change) {
        NoteStyle style = change.applyTo(note.style());
        if (!style.equals(note.style())) {
            new SetNoteStyleCommand(Map.of(note.id(), style)).apply(candidate);
        }
    }

    // --- wires ---

    private void connect(Connect operation) {
        PinRef from = resolvePin(operation.from());
        PinRef to = resolvePin(operation.to());
        if (from.equals(to)) {
            throw new AutomationException(AutomationError.INVALID_PIN, "A pin cannot be connected to itself");
        }
        Netlist before = netlists.of(candidate);
        ConnectRouting.Outcome outcome = routing.connect(from, to, operation.via());
        followWidths(before, Set.of());
        if (outcome.widthRefusal().isPresent()
                && netlists.of(candidate).netForPin(from).orElseThrow().widthMismatch()) {
            throw outcome.widthRefusal().get();
        }
        outcome.warnings().forEach(warning -> warnings.add(at() + warning));
        connections.add(new ConnectionReport(operationIndex, reference(from), reference(to), outcome.wireIds(),
                outcome.joinedNets().stream().map(routing::references).toList(), outcome.alreadyConnected()));
    }

    private void addWire(AddWire operation) {
        List<GridPoint> points = operation.points();
        if (points.size() < 2) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "A wire needs at least two points");
        }
        for (int index = 1; index < points.size(); index++) {
            GridPoint previous = points.get(index - 1);
            GridPoint next = points.get(index);
            boolean straight = previous.x() == next.x() ^ previous.y() == next.y();
            if (!straight) {
                throw new AutomationException(AutomationError.INVALID_PARAMETER, "Each stretch of a wire goes straight "
                        + "across or down: " + previous + " to " + next + " does not");
            }
        }
        Netlist before = netlists.of(candidate);
        for (int index = 1; index < points.size(); index++) {
            new AddWireCommand(new Wire(candidate.newWireId(), points.get(index - 1), points.get(index)))
                    .apply(candidate);
        }
        followWidths(before, Set.of());
    }

    /**
     * «Anchos que siguen lo conectado», as in the editor: the parts the operation placed or moved ({@code placedIds}),
     * or joined by wire (none named), take the width of what they now touch when the rule allows it; the receipt
     * says which. {@code before} is the candidate's netlist before the operation.
     */
    private void followWidths(Netlist before, Set<ElementId> placedIds) {
        if (!ConnectedWidths.mayFollow(candidate, registry, placedIds)) {
            return;
        }
        ConnectedWidths.follow(candidate, registry, before, placedIds).changes().forEach(change ->
                warnings.add(at() + change.componentId().value() + " (" + change.typeId() + ") took the width of "
                        + "what it was connected to: " + change.previousWidth() + " -> " + change.newWidth()
                        + " bits"));
    }

    // --- shapes ---

    /**
     * «Cambiar forma» for the AI: the same {@link SymbolDraft} the dialog edits and the same
     * {@link ChangeAppearanceCommand} it applies, refused whole (spec §10) when the draft is not acceptable or a wire
     * could not follow a pin without touching another net; the dialog would ask «Aplicar y conectar a mano» there,
     * and the AI never loosens a pin.
     */
    private void setComponentShape(SetComponentShape operation) {
        if (operation.instance().isPresent() == operation.definition().isPresent()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER,
                    "Name exactly one of instance (a placed user component) and definition (its circuit copy)");
        }
        if (operation.template().isEmpty() && operation.pins().isEmpty() && !operation.clear()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER,
                    "Give a template, pins to move, or clear");
        }
        ChangeAppearanceCommand command = operation.instance().isPresent()
                ? shapeOfInstance(operation, operation.instance().get())
                : shapeOfDefinition(operation, editableDefinition(operation.definition().get()));
        requireWiresFollow(command.plan());
        command.apply(candidate);
    }

    private ChangeAppearanceCommand shapeOfInstance(SetComponentShape operation, String target) {
        DocumentElement element = requireElement(target);
        if (!(element instanceof Component instance)
                || SubcircuitTypes.definitionIdOf(instance.typeId()).isEmpty()) {
            throw new AutomationException(AutomationError.INVALID_REFERENCE, target + " is not an instance of a "
                    + "user component; read the circuit to see which parts are");
        }
        ComponentDefinition definition = candidate.definition(SubcircuitTypes.definitionIdOf(instance.typeId())
                .orElseThrow()).orElseThrow(() -> new AutomationException(AutomationError.INVALID_REFERENCE,
                target + " has no definition in the circuit"));
        if (operation.clear()) {
            requireNothingElse(operation);
            return ChangeAppearanceCommand.forInstance(candidate, registry, instance.id(), Optional.empty());
        }
        SymbolDraft draft = draftOf(operation, definition, instance.appearance()
                .orElseGet(() -> ComponentAppearance.of(definition)), List.of());
        return ChangeAppearanceCommand.forInstance(candidate, registry, instance.id(),
                Optional.of(draft.storedAppearance()));
    }

    private ChangeAppearanceCommand shapeOfDefinition(SetComponentShape operation, ComponentDefinition definition) {
        List<String> parents = DefinitionUpdateSafety.containingNames(candidate, definition.id());
        SetComponentShape effective = operation.clear()
                ? new SetComponentShape(operation.instance(), operation.definition(),
                Optional.of(SymbolTemplates.Template.DEFAULT_BOX), List.of(), false) : operation;
        if (operation.clear()) {
            requireNothingElse(operation);
        }
        SymbolDraft draft = draftOf(effective, definition, ComponentAppearance.of(definition), parents);
        try {
            return ChangeAppearanceCommand.forDefinition(candidate, registry, definition.id(),
                    draft.storedAppearance());
        } catch (UnsafeDefinitionUpdateException unsafe) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, definition.name() + " is used inside "
                    + String.join(", ", unsafe.containingNames()) + ": its pins and size cannot change; the "
                    + "drawing can");
        }
    }

    private static void requireNothingElse(SetComponentShape operation) {
        if (operation.template().isPresent() || !operation.pins().isEmpty()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER,
                    "clear goes alone: without a template and without pins");
        }
    }

    /** The draft after the template and the pin moves, or the refusal the dialog would show as a blocked Aceptar. */
    private static SymbolDraft draftOf(SetComponentShape operation, ComponentDefinition definition,
                                       ComponentAppearance starting, List<String> containingNames) {
        if (!containingNames.isEmpty() && !operation.pins().isEmpty()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, definition.name() + " is used inside "
                    + String.join(", ", containingNames) + ": its pins cannot move; the drawing can");
        }
        SymbolDraft draft = SymbolDraft.of(starting, definition.pinout(), !containingNames.isEmpty())
                .withDefinitionName(definition.name());
        if (operation.template().isPresent()) {
            draft = draft.applyTemplate(operation.template().get());
        }
        for (SetComponentShape.PinPosition position : operation.pins()) {
            DefinitionPin pin = definitionPin(definition, position.name());
            GridSize size = draft.appearance().size();
            if (position.x() < 0 || position.y() < 0 || position.x() > size.width() || position.y() > size.height()) {
                throw new AutomationException(AutomationError.INVALID_PARAMETER, "Pin " + position.name()
                        + " would be outside the box, which is " + size.width() + " × " + size.height()
                        + " grid units");
            }
            draft = draft.movePin(pin.source(), new GridPoint(position.x(), position.y()));
        }
        for (DraftProblem problem : draft.problems()) {
            if (problem.blocksAccept()) {
                throw new AutomationException(AutomationError.INVALID_PARAMETER, "These pins would share a point: "
                        + problem.pins() + "; give each pin its own place");
            }
        }
        return draft;
    }

    private static DefinitionPin definitionPin(ComponentDefinition definition, String name) {
        List<DefinitionPin> named = definition.pinout().stream().filter(pin -> pin.spec().name().equals(name)).toList();
        if (named.size() != 1) {
            throw new AutomationException(AutomationError.INVALID_PIN, named.isEmpty()
                    ? definition.name() + " has no pin " + name + "; its pins are "
                    + definition.pinout().stream().map(pin -> pin.spec().name()).toList()
                    : "The pin name " + name + " repeats in " + definition.name() + "; rename a pin first");
        }
        return named.getFirst();
    }

    private void requireWiresFollow(ShapeChangePlan plan) {
        if (plan.disconnected().isEmpty() && plan.keptOldShape().isEmpty()) {
            return;
        }
        List<String> loose = plan.disconnected().stream().map(this::reference)
                .map(pin -> pin.elementId() + "." + pin.pinName()).toList();
        List<String> kept = plan.keptOldShape().stream()
                .map(contact -> contact.instanceName() + "." + contact.pinName() + " would touch "
                        + contact.touchedNetName()).toList();
        throw new AutomationException(AutomationError.INVALID_PARAMETER, "A wire could not follow the moved pins "
                + "without touching another net, so the user would have to connect by hand (the AI never loosens a "
                + "pin). Loose pins: " + loose + (kept.isEmpty() ? "" : "; pieces that would keep their old shape: "
                + kept) + ". Choose other pin places");
    }

    /**
     * The circuit component {@code reference} names, refused plainly when it is a state machine: its shape and pins
     * follow its diagram.
     */
    private ComponentDefinition editableDefinition(String reference) {
        ComponentDefinition definition = circuitDefinition(reference);
        if (definition.isMachine()) {
            throw new AutomationException(AutomationError.NOT_ALLOWED, definition.name() + " is a state machine: "
                    + "its pins and shape follow its diagram. Change the diagram with the machine operations "
                    + "(EditMachine); place, move, connect and delete its pieces as a whole");
        }
        return definition;
    }

    private ComponentDefinition circuitDefinition(String reference) {
        if (reference.startsWith(ALIAS_PREFIX)) {
            return requireDefinition(reference);
        }
        return MachineReferences.byIdOrName(candidate.definitions(), reference).orElseThrow(() ->
                new AutomationException(AutomationError.INVALID_REFERENCE,
                "The circuit has no component " + reference + "; its own are "
                + candidate.definitions().stream().map(ComponentDefinition::name).toList()));
    }

    private void tidyWires(TidyWires operation) {
        Set<ElementId> scope = new LinkedHashSet<>();
        if (operation.targets().isEmpty()) {
            List<? extends DocumentElement> all = operation.movesParts() ? candidate.elements()
                    : candidate.wires();
            all.stream().filter(element -> !(element instanceof Frame)).forEach(element -> scope.add(element.id()));
        }
        for (String target : operation.targets()) {
            DocumentElement element = requireElement(target);
            if (element instanceof Frame frame) {
                FrameContents.of(candidate, registry, frame).stream()
                        .filter(id -> operation.movesParts() || candidate.wire(id).isPresent())
                        .forEach(scope::add);
            } else if (operation.movesParts() || element instanceof Wire) {
                scope.add(element.id());
            }
        }
        if (operation.movesParts()) {
            separateAndTidy(scope, operation);
            return;
        }
        TidyPlan plan = WireTidy.plan(candidate, registry, scope, TidyOptions.DEFAULTS);
        if (plan.isEmpty()) {
            warnings.add(at() + "the wires were tidy already");
            return;
        }
        new TidyWiresCommand(plan).apply(candidate);
    }

    private void separateAndTidy(Set<ElementId> scope, TidyWires operation) {
        CircuitTidyPlan plan = CircuitTidy.plan(candidate, registry, scope,
                new CircuitTidyOptions(operation.separateOverlaps(), operation.alignColumns(),
                        operation.straighten(), TidyOptions.DEFAULTS), TextBoxes.NONE, () -> false, round -> { })
                .orElseThrow();
        if (!plan.notSeparated().isEmpty()) {
            warnings.add(at() + "could not be separated (no free place nearby that keeps the nets and the frames): "
                    + plan.notSeparated().stream().map(ElementId::value).sorted().toList());
        }
        if (plan.isEmpty()) {
            warnings.add(at() + "the circuit was tidy already");
            return;
        }
        if (plan.partsAligned() > 0 || plan.pairsStraightened() > 0) {
            warnings.add(at() + "aligned " + plan.partsAligned() + " parts in columns and straightened "
                    + plan.pairsStraightened() + " driver-to-input pairs; wire corners of the whole circuit: "
                    + plan.cornersBefore() + " -> " + plan.cornersAfter());
        }
        ReplaceContentCommand.between(candidate, plan.after(), "command.tidyCircuit").apply(candidate);
    }

    // --- moving and deleting ---

    private void move(Move operation) {
        Set<ElementId> ids = FrameContents.withLockedBlocks(candidate, registry, requireTargets(operation.targets()));
        if (operation.deltaX() == 0 && operation.deltaY() == 0) {
            warnings.add(at() + "a move by (0, 0) moves nothing");
            return;
        }
        requireMovedWithinLimit(ids, operation.deltaX(), operation.deltaY());
        Netlist before = netlists.of(candidate);
        MoveWithWiresCommand.of(candidate, registry, ids, operation.deltaX(), operation.deltaY()).apply(candidate);
        followWidths(before, ids);
    }

    /**
     * Moves add up (call after call): what would end past the limit is refused, so no position ever overflows, unless
     * the move brings that edge closer to the origin (a file may hold elements past the limit).
     */
    private void requireMovedWithinLimit(Set<ElementId> ids, int deltaX, int deltaY) {
        ElementBounds.union(ids.stream().flatMap(id -> candidate.element(id).stream()).toList(), registry)
                .ifPresent(bounds -> requireMovedBoundsWithinLimit(bounds, deltaX, deltaY));
    }

    private static void requireMovedBoundsWithinLimit(Bounds bounds, int deltaX, int deltaY) {
        requireMovedEdgeWithinLimit("the moved elements' x", bounds.x(), deltaX);
        requireMovedEdgeWithinLimit("the moved elements' x", bounds.maximumX(), deltaX);
        requireMovedEdgeWithinLimit("the moved elements' y", bounds.y(), deltaY);
        requireMovedEdgeWithinLimit("the moved elements' y", bounds.maximumY(), deltaY);
    }

    private static void requireMovedEdgeWithinLimit(String name, int edge, int delta) {
        long moved = (long) edge + delta;
        if (Math.abs(moved) > Math.abs((long) edge)) {
            requireWithinLimit(name, moved);
        }
    }

    private void delete(Delete operation) {
        Set<ElementId> ids = FrameContents.withLockedBlocks(candidate, registry, requireTargets(operation.targets()));
        new RemoveElementsCommand(ids, registry, naming).apply(candidate);
    }

    // --- frames, notes and guides ---

    private void makeFrame(MakeFrame operation) {
        String alias = newAlias(operation.alias());
        Frame frame = operation.bounds()
                .map(bounds -> new Frame(candidate.newFrameId(), new GridPoint(bounds.x(), bounds.y()), bounds.width(),
                        bounds.height(), operation.title(), FrameTint.NONE, operation.locked()))
                .orElseGet(() -> frameAround(operation));
        new CreateFrameCommand(frame).apply(candidate);
        nameElement(alias, frame.id());
    }

    private Frame frameAround(MakeFrame operation) {
        if (operation.targets().isEmpty()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "A frame needs targets to wrap or "
                    + "its bounds");
        }
        List<DocumentElement> elements = requireTargets(operation.targets()).stream()
                .map(id -> candidate.element(id).orElseThrow())
                .toList();
        // A note's every line and a part's label, as the editor draws them (core's bounds stop at a note's corner).
        Bounds around = MeasuredBounds.union(elements, registry, measure).orElseThrow();
        int top = FRAME_MARGIN + FRAME_TITLE_ROOM;
        return new Frame(candidate.newFrameId(), new GridPoint(around.x() - FRAME_MARGIN, around.y() - top),
                Math.max(Frame.MINIMUM_WIDTH, around.width() + 2 * FRAME_MARGIN),
                Math.max(Frame.MINIMUM_HEIGHT, around.height() + FRAME_MARGIN + top),
                operation.title(), FrameTint.NONE, operation.locked());
    }

    private void addNote(AddNote operation) {
        String alias = newAlias(operation.alias());
        if (operation.text().isBlank()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "A note needs a text");
        }
        TextLabel note = new TextLabel(candidate.newLabelId(), new GridPoint(operation.x(), operation.y()),
                operation.text(), operation.style());
        new AddElementsCommand(List.of(note)).apply(candidate);
        nameElement(alias, note.id());
    }

    private void addStickyNote(AddStickyNote operation) {
        String alias = newAlias(operation.alias());
        if (operation.text().isPresent() == operation.items().isPresent()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "A sticky note takes either text or "
                    + "items (a to-do list), not both and not neither");
        }
        StickyContent content = operation.text().<StickyContent>map(StickyText::new)
                .orElseGet(() -> new StickyChecklist(operation.items().orElseThrow().stream()
                        .map(item -> new StickyItem(item, false)).toList()));
        StickyNote note = new StickyNote(candidate.newStickyNoteId(), new GridPoint(operation.x(), operation.y()),
                operation.width().orElse(StickyNote.DEFAULT_WIDTH),
                operation.height().orElse(StickyNote.DEFAULT_HEIGHT),
                operation.color().orElse(StickyColor.YELLOW), content, operation.folded());
        new AddElementsCommand(List.of(note)).apply(candidate);
        nameElement(alias, note.id());
    }

    private void setStickyItem(SetStickyItem operation) {
        DocumentElement element = requireElement(operation.target());
        if (!(element instanceof StickyNote note) || !(note.content() instanceof StickyChecklist checklist)) {
            throw new AutomationException(AutomationError.INVALID_REFERENCE, element.id() + " is not a sticky note "
                    + "with a to-do list");
        }
        if (operation.index() < 0 || operation.index() >= checklist.items().size()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "The to-do list of " + element.id()
                    + " has " + checklist.items().size() + " items: no item " + operation.index() + " (from 0)",
                    Map.of("items", checklist.items().size()));
        }
        if (checklist.items().get(operation.index()).done() != operation.done()) {
            new ChangeStickyNoteCommand(note, note.withContent(checklist.toggled(operation.index())))
                    .apply(candidate);
        }
    }

    private void addGuide(AddGuide operation) {
        Guide guide = new Guide(operation.orientation(), operation.position());
        SetGuidesCommand.adding(candidate, guide).ifPresentOrElse(
                command -> applyAddedGuide(command, guide, operation.layoutOnly()),
                () -> warnings.add(at() + "that guide was there already"
                        + (operation.layoutOnly() ? " (it is not yours, so it stays when the task ends)" : "")));
    }

    private void applyAddedGuide(SetGuidesCommand command, Guide guide, boolean layoutOnly) {
        command.apply(candidate);
        if (layoutOnly) {
            layoutGuides.add(guide);
        }
    }

    private void removeGuide(RemoveGuide operation) {
        Guide guide = new Guide(operation.orientation(), operation.position());
        SetGuidesCommand command = SetGuidesCommand.removing(candidate, guide)
                .orElseThrow(() -> new AutomationException(AutomationError.INVALID_REFERENCE, "There is no "
                        + operation.orientation().name().toLowerCase(Locale.ROOT) + " guide at "
                        + operation.position()));
        command.apply(candidate);
    }

    // --- state machines ---

    /** Palette ▸ Memoria ▸ «Máquina de estados»: a new machine and one piece of it, both named by the alias. */
    private void createMachine(CreateMachine operation) {
        String name = PlainText.require(requireFreeName(operation.name()), "machine name");
        String alias = newAlias(operation.alias());
        ComponentDefinition definition = MachineDefinitions.create(DefinitionIds.slug(name, takenDefinitionIds()),
                name);
        new PutDefinitionsCommand(List.of(definition)).apply(candidate);
        placeDefinitionPiece(definition, name, alias, new GridPoint(operation.x(), operation.y()));
    }

    /**
     * Puts one piece of the new {@code definition} at {@code at}, named {@code alias} (empty: no alias was asked), and
     * reports it.
     */
    private void placeDefinitionPiece(ComponentDefinition definition, String name, String alias, GridPoint at) {
        Component piece = new Component(candidate.newComponentId(), SubcircuitTypes.typeIdOf(definition.id()),
                at, Rotation.R0, Map.of(), "");
        place(piece, alias);
        if (!alias.isEmpty()) {
            definitionAliases.put(alias, definition.id());
        }
        components.add(new CreatedComponent(operationIndex, alias.isEmpty() ? Optional.empty() : Optional.of(alias),
                definition.id(), name, pinNames(definition, PinDirection.INPUT),
                pinNames(definition, PinDirection.OUTPUT), Optional.of(piece.id().value())));
    }

    /** One change of a machine's diagram; the state or arrow it adds takes the change's alias. */
    private void editMachine(EditMachine operation) {
        ComponentDefinition definition = requireOwnMachine(operation.machine());
        String alias = newAlias(switch (operation.change()) {
            case MachineChange.AddState addState -> addState.alias();
            case MachineChange.AddArrow addArrow -> addArrow.alias();
            default -> Optional.<String>empty();
        });
        Optional<String> added = machines.edit(definition, operation.change(), warnings, at());
        if (!alias.isEmpty() && added.isPresent()) {
            machines.name(definition.id(), alias, added.get());
            aliases.put(alias, added.get());
        }
    }

    /**
     * Lógica ▸ «Convertir a circuito…»: the component built from the machine with the asked options, and one piece of
     * it, both named by the alias. The machine itself does not change.
     */
    private void convertMachine(ConvertMachine operation) {
        ComponentDefinition machineDefinition = requireOwnMachine(operation.machine());
        StateMachine machine = machineDefinition.machine().orElseThrow();
        machines.touch(machineDefinition.id());
        requireConvertible(machineDefinition);
        ConversionPlan plan = MachineConversion.plan(machine, new ConversionOptions(operation.encoding(),
                operation.flipFlops(), operation.gates()));
        if (!plan.available()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, machineDefinition.name()
                    + " is too big for " + operation.encoding() + ": binary and Gray need at most "
                    + TruthTableSpec.MAXIMUM_INPUTS + " state bits plus input bits, and at most "
                    + TruthTableSpec.MAXIMUM_OUTPUTS + " flip-flop inputs plus outputs. Use ONE_HOT",
                    Map.of("reason", plan.unavailableReason().orElse("")));
        }
        String name = PlainText.require(requireFreeName(operation.name()), "component name");
        String alias = newAlias(operation.alias());
        DefinitionBundle bundle = MachineConversion.build(machine, plan,
                DefinitionIds.slug(name, takenDefinitionIds()), name, machineDefinition.name(), registry);
        new PutDefinitionsCommand(bundle.all()).apply(candidate);
        ComponentDefinition converted = bundle.root();
        placeDefinitionPiece(converted, name, alias, new GridPoint(operation.x(), operation.y()));
        warnings.add(at() + checkSentence(MachineConversion.verify(machine, bundle, registry)));
    }

    /**
     * What step 5's check found, for the AI to tell the student: that VSim simulated the circuit beside the machine
     * and they agree, or where they differ (a VSim bug, said and never hidden).
     */
    private static String checkSentence(ConversionCheck check) {
        if (check.passed()) {
            return "VSim checked it: the circuit does what the machine does in its " + check.statesChecked()
                    + " states with " + (check.exhaustive() ? "every input" : "a sample of the inputs")
                    + ", on the machine's clock edge, after RST and from power-on";
        }
        return check.mismatch().map(mismatch -> "VSim checked it and it DIFFERS from the machine (please report it): "
                + "in state " + mismatch.stateId() + " with " + mismatch.inputs() + " output " + mismatch.output()
                + " should be " + Bit.number(mismatch.expected()) + " and is " + mismatch.actual()
                + (mismatch.fromPowerOn() ? ", from power-on without RST" : ""))
                .orElse("VSim could not check it against the machine (please report it)");
    }

    /** Refuses a machine with errors (a state with two «otherwise», arrows that hold at once…), naming them. */
    private static void requireConvertible(ComponentDefinition machineDefinition) {
        StateMachine machine = machineDefinition.machine().orElseThrow();
        if (MachineConversion.blockers(machine).isEmpty()) {
            return;
        }
        List<String> errors = MachineChecks.check(machine).stream().filter(finding -> !finding.isWarning())
                .map(finding -> MachineProblemViews.sentence(finding, machine)).toList();
        throw new AutomationException(AutomationError.NOT_ALLOWED, machineDefinition.name() + " has errors and "
                + "cannot be converted until they are fixed: " + String.join("; ", errors));
    }

    /** The circuit's own machine {@code reference} names: {@code new:<alias>}, its id or its name. */
    private ComponentDefinition requireOwnMachine(String reference) {
        if (!reference.startsWith(ALIAS_PREFIX)) {
            return MachineReferences.requireMachine(candidate, reference);
        }
        ComponentDefinition definition = requireDefinition(reference);
        if (!definition.isMachine()) {
            throw new AutomationException(AutomationError.INVALID_REFERENCE, reference + " is a component, not a "
                    + "state machine");
        }
        return definition;
    }

    /** The ids a new definition may not take: the circuit's and the library's (it would look like an old copy). */
    private Set<String> takenDefinitionIds() {
        Set<String> takenIds = new LinkedHashSet<>();
        candidate.definitions().forEach(definition -> takenIds.add(definition.id()));
        library.forEach(bundle -> bundle.all().forEach(definition -> takenIds.add(definition.id())));
        return takenIds;
    }

    // --- user components ---

    /**
     * «Crear componente desde selección» with every test part turned into pins, as the dialog proposes, but the
     * {@code keepInside} ones.
     */
    private void createComponent(CreateComponent operation) {
        String name = requireFreeName(operation.name());
        String alias = newAlias(operation.alias());
        // The AI names parts; the wires between them come along, as with the user's rectangle (Task 7).
        InnerWires.Scope scope = InnerWires.of(candidate, registry, requireTargets(operation.targets()));
        Set<ElementId> ids = new LinkedHashSet<>(scope.elements());
        if (!scope.mixedNetPins().isEmpty()) {
            warnings.add(at() + "these pins share a net with parts outside the targets and no wire of it was "
                    + "targeted, so they stay unconnected inside the component (target those wires to keep them): "
                    + scope.mixedNetPins().stream().map(this::reference)
                    .map(pin -> pin.elementId() + "." + pin.pinName()).toList());
        }
        List<TestParts.TestPart> testParts = TestParts.of(candidate, ids, registry);
        if (testParts.isEmpty() && !DefinitionBuilder.hasInterfacePins(candidate, ids)) {
            throw new AutomationException(AutomationError.INVALID_REFERENCE, "The targets have no interface pins "
                    + "(input-pin, output-pin) nor test parts (switches, LEDs…) to become the component's pins");
        }
        Set<ElementId> convertedParts = new LinkedHashSet<>();
        testParts.forEach(part -> convertedParts.add(part.id()));
        for (String target : operation.keepInside()) {
            ElementId keptId = requireElement(target).id();
            if (!convertedParts.remove(keptId)) {
                throw new AutomationException(AutomationError.INVALID_REFERENCE, "keepInside " + target
                        + " is not a test part (switch, constant, clock, LED, display, time diagram) of the targets");
            }
        }
        ConvertedSelection selection = ConvertedSelection.of(candidate, ids, convertedParts, Map.of(), registry);
        Map<ElementId, String> renamed = renamedPins(operation.pinNames(), selection);
        DefinitionBundle bundle = selection.definition(DefinitionIds.slug(name, takenDefinitionIds()), name,
                selection.defaultPinOrder(), renamed, registry);
        new PutDefinitionsCommand(bundle.all()).apply(candidate);
        Optional<String> instanceId = operation.replaceSelection() ? Optional.of(replace(selection, bundle))
                : Optional.empty();
        String definitionId = bundle.root().id();
        if (!alias.isEmpty()) {
            definitionAliases.put(alias, definitionId);
            aliases.put(alias, definitionId);
        }
        components.add(new CreatedComponent(operationIndex, operation.alias().map(EditPlanner::bare), definitionId,
                bundle.root().name(), pinNames(bundle.root(), PinDirection.INPUT),
                pinNames(bundle.root(), PinDirection.OUTPUT), instanceId));
    }

    /** Replaces the selection by one instance of the new definition, bridged to what was connected outside. */
    private String replace(ConvertedSelection selection, DefinitionBundle bundle) {
        GridPoint origin = selection.instanceOrigin(registry);
        PinBridges.Bridging bridging = selection.bridges(bundle.root(), origin, registry);
        if (!bridging.blockedPins().isEmpty()) {
            throw new AutomationException(AutomationError.ROUTE_REJECTED, "The instance's pins "
                    + bridging.blockedPins() + " would land on something outside the selection; create it without "
                    + "replacing, or move what is in the way", Map.of("blockedPins", bridging.blockedPins()));
        }
        List<String> splitTunnels = Tunnels.namesSplitBy(candidate, selection.replacedIds());
        Component instance = new Component(candidate.newComponentId(), SubcircuitTypes.typeIdOf(bundle.root().id()),
                origin, Rotation.R0, Map.of(), "");
        List<DocumentElement> added = new ArrayList<>(List.of(instance));
        added.addAll(bridging.wires());
        if (!selection.replacedIds().isEmpty()) {
            RemoveElementsCommand.replacedBy(selection.replacedIds(), added, registry, naming).apply(candidate);
        }
        new AddElementsCommand(added).apply(candidate);
        if (!bridging.unconnectedPins().isEmpty()) {
            warnings.add(at() + "pins left unconnected outside: " + bridging.unconnectedPins());
        }
        if (!splitTunnels.isEmpty()) {
            warnings.add(at() + "tunnel names now cut by the component's boundary: " + splitTunnels);
        }
        return instance.id().value();
    }

    private String requireFreeName(String requested) {
        String name = requested.strip();
        if (name.isEmpty()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "A component needs a name");
        }
        boolean taken = candidate.definitions().stream()
                .anyMatch(definition -> definition.name().equalsIgnoreCase(name));
        if (taken) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "The circuit has a component named "
                    + name + " already; choose another name");
        }
        return name;
    }

    /** The AI's new pin names by the pin they rename: an interface pin, or a test part that gives one pin. */
    private Map<ElementId, String> renamedPins(Map<String, String> pinNames, ConvertedSelection selection) {
        PinOrder order = selection.defaultPinOrder();
        Map<ElementId, String> renamed = new LinkedHashMap<>();
        pinNames.forEach((target, newName) -> renamePinOf(target, newName, selection, order, renamed));
        return renamed;
    }

    /** Names the pin {@code target} points at: an interface pin of the new component, or the only pin of a part. */
    private void renamePinOf(String target, String newName, ConvertedSelection selection, PinOrder order,
                             Map<ElementId, String> renamed) {
        ElementId id = requireElement(target).id();
        ConvertedSelection.PartPins partPins = selection.parts().get(id);
        if (order.inputs().contains(id) || order.outputs().contains(id)) {
            renamed.put(id, newName);
        } else if (partPins != null && partPins.pins().size() == 1) {
            renamed.put(partPins.pins().getFirst(), newName);
        } else {
            throw new AutomationException(AutomationError.INVALID_PIN, target + " does not give one pin of the "
                    + "component, so it cannot be renamed");
        }
    }

    private static List<String> pinNames(ComponentDefinition definition, PinDirection direction) {
        return definition.pinout().stream()
                .map(DefinitionPin::spec)
                .filter(spec -> spec.direction() == direction)
                .map(PinSpec::name)
                .toList();
    }

    private ComponentDefinition requireDefinition(String reference) {
        if (reference.startsWith(ALIAS_PREFIX)) {
            String definitionId = definitionAliases.get(bare(reference));
            if (definitionId == null) {
                throw new AutomationException(AutomationError.INVALID_REFERENCE, "No component was created as "
                        + reference + " earlier in this call");
            }
            return candidate.definition(definitionId).orElseThrow();
        }
        Optional<ComponentDefinition> byIdOrName = MachineReferences.byIdOrName(candidate.definitions(), reference);
        if (byIdOrName.isPresent()) {
            return byIdOrName.get();
        }
        Optional<DefinitionBundle> fromLibrary = libraryBundle(reference);
        if (fromLibrary.isPresent()) {
            new PutDefinitionsCommand(fromLibrary.get().all()).apply(candidate);
            return candidate.definition(fromLibrary.get().root().id()).orElseThrow();
        }
        List<String> known = new ArrayList<>(candidate.definitions().stream().map(ComponentDefinition::name).toList());
        library.forEach(bundle -> known.add(bundle.root().name()));
        throw new AutomationException(AutomationError.INVALID_REFERENCE, "Neither the circuit nor the user's library "
                + "has a component " + reference, Map.of("components", known.stream().distinct().toList()));
    }

    private Optional<DefinitionBundle> libraryBundle(String reference) {
        return MachineReferences.byIdOrName(library.stream().map(DefinitionBundle::root).toList(), reference)
                .flatMap(root -> library.stream().filter(bundle -> bundle.root() == root).findFirst());
    }

    /**
     * A {@code subcircuit:<id>} type the circuit lacks but the user's library has: its definitions come into the
     * candidate first, as the palette brings them when the user places one.
     */
    private void bringFromLibrary(String typeId) {
        if (registry.find(typeId).isPresent()) {
            return;
        }
        SubcircuitTypes.definitionIdOf(typeId)
                .flatMap(definitionId -> library.stream()
                        .filter(bundle -> bundle.root().id().equals(definitionId)).findFirst())
                .ifPresent(bundle -> new PutDefinitionsCommand(bundle.all()).apply(candidate));
    }

    // --- references ---

    /** The alias an operation gives (without {@code new:}), or "" when it gives none. */
    private String newAlias(Optional<String> alias) {
        if (alias.isEmpty()) {
            return "";
        }
        String bare = bare(alias.get());
        if (bare.isBlank()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "An alias is never blank");
        }
        if (aliases.containsKey(bare)) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "The alias " + bare + " is used twice "
                    + "in this call");
        }
        return bare;
    }

    private void nameElement(String alias, ElementId id) {
        if (!alias.isEmpty()) {
            elementAliases.put(alias, id);
            aliases.put(alias, id.value());
        }
    }

    private static String bare(String alias) {
        return alias.startsWith(ALIAS_PREFIX) ? alias.substring(ALIAS_PREFIX.length()) : alias;
    }

    private Set<ElementId> requireTargets(List<String> targets) {
        if (targets.isEmpty()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "The operation needs targets");
        }
        Set<ElementId> ids = new LinkedHashSet<>();
        targets.forEach(target -> ids.add(requireElement(target).id()));
        return ids;
    }

    private DocumentElement requireElement(String target) {
        Objects.requireNonNull(target, "target");
        if (target.startsWith(ALIAS_PREFIX)) {
            ElementId id = elementAliases.get(bare(target));
            if (id == null) {
                throw new AutomationException(AutomationError.INVALID_REFERENCE, "Nothing was placed as " + target
                        + " earlier in this call", Map.of("aliases", List.copyOf(elementAliases.keySet())));
            }
            return candidate.element(id).orElseThrow(() -> new AutomationException(AutomationError.INVALID_REFERENCE,
                    target + " was removed earlier in this call"));
        }
        Optional<DocumentElement> element = target.isBlank() || target.contains("/") ? Optional.empty()
                : candidate.element(new ElementId(target));
        return element.orElseThrow(() -> new AutomationException(AutomationError.INVALID_REFERENCE, "The circuit has "
                + "no element " + target + " (removed, or merged into another wire?); read the circuit again"));
    }

    private Component requireComponent(String target) {
        DocumentElement element = requireElement(target);
        if (element instanceof Component component) {
            return component;
        }
        throw new AutomationException(AutomationError.INVALID_REFERENCE, target + " is not a part");
    }

    private PinRef resolvePin(PinTarget target) {
        Component component = requireComponent(target.target());
        ComponentType type = registry.typeOf(component);
        List<String> pins = IntStream.range(0, type.pinCount())
                .mapToObj(index -> type.pin(index).name() + "#" + index)
                .toList();
        OptionalInt index = target.index();
        if (target.pinName().isEmpty()) {
            // No name: the index is the pin's place among the part's pins.
            if (index.isEmpty() || index.getAsInt() < 0 || index.getAsInt() >= type.pinCount()) {
                throw invalidPin(component, target, pins);
            }
            return new PinRef(component.id(), index.getAsInt());
        }
        String name = target.pinName().get();
        List<Integer> matches = IntStream.range(0, type.pinCount())
                .filter(candidateIndex -> type.pin(candidateIndex).name().equals(name))
                .boxed()
                .toList();
        // With a name, the index says which pin of that name (as in PinReference); a repeated name needs it.
        int occurrence = index.isPresent() ? index.getAsInt() : matches.size() == 1 ? 0 : -1;
        if (occurrence < 0 || occurrence >= matches.size()) {
            throw invalidPin(component, target, pins);
        }
        return new PinRef(component.id(), matches.get(occurrence));
    }

    private static AutomationException invalidPin(Component component, PinTarget target, List<String> pins) {
        String named = target.pinName().orElse("") + target.index().stream().mapToObj(index -> "#" + index)
                .findFirst().orElse("");
        return new AutomationException(AutomationError.INVALID_PIN, component.id() + " (" + component.typeId()
                + ") has no single pin " + named + "; its pins are " + pins, Map.of("pins", pins));
    }

    /** {@code pin} as the AI names it, with the pins the candidate gives its part now. */
    private PinReference reference(PinRef pin) {
        Component component = candidate.component(pin.componentId()).orElseThrow();
        return PinReference.of(pin.componentId().value(), registry.typeOf(component), pin.pinIndex());
    }

    private String at() {
        return "operation " + operationIndex + ": ";
    }

    /** Nets that join pins of different widths and did not before: legal to draw, wrong to simulate. */
    private void warnAboutNewWidthMismatches() {
        Set<Set<PinRef>> before = new LinkedHashSet<>();
        new NetlistCompiler(liveRegistry).compile(original).nets().stream()
                .filter(Net::widthMismatch)
                .forEach(net -> before.add(net.pins()));
        for (Net net : netlists.of(candidate).nets()) {
            if (net.widthMismatch() && !before.contains(net.pins())) {
                warnings.add("a net now joins pins of different widths: " + routing.references(net));
            }
        }
    }
}
