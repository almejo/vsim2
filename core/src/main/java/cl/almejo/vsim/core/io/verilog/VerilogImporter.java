package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

/**
 * Turns one module of a Yosys netlist into a VSim circuit (spec 2026-12-01 «Importar Verilog» §3.2, §3.4): each port
 * a Pin de entrada / salida labelled with its name, each cell its VSim parts ({@link VerilogPartMapper}), the bus
 * glue between them ({@link BusGlue}), all drawn by {@link VerilogLayout}. A cell VSim has no part for is a note and,
 * on the canvas, a text where it would be ({@code untranslatedText} writes it: core has no user texts; the default
 * writes the cell's type alone). The document is named after the module.
 */
public final class VerilogImporter {

    /** More copies in a chain than this means the aliases loop (they never do in Yosys's output). */
    private static final int LONGEST_ALIAS_CHAIN = 10_000;
    /**
     * Cells that are Yosys's bookkeeping, not logic, left out without a note: {@code $scopeinfo} says where a
     * submodule was once {@code flatten} has merged it into its parent (its name and source).
     */
    private static final Set<String> BOOKKEEPING_CELLS = Set.of("$scopeinfo");

    private VerilogImporter() {
    }

    /**
     * Module {@code top} of {@code netlist} as a circuit, with the notes of what could not be taken as it is.
     * {@code sourceTexts} are the Verilog files' texts (the state machines' names are read from them).
     *
     * @throws IllegalArgumentException when the netlist has no module {@code top}
     */
    public static ImportResult importModule(YosysNetlist netlist, String top, ComponentTypeRegistry registry,
                                            List<String> sourceTexts) {
        return importModule(netlist, top, registry, sourceTexts, UnaryOperator.identity());
    }

    /**
     * Like {@link #importModule(YosysNetlist, String, ComponentTypeRegistry, List)}, with the canvas text for a
     * cell that could not be translated written by {@code untranslatedText} from the cell's type (the UI gives
     * «No se pudo traducir: $xyz», key {@link VerilogNotes#UNTRANSLATED_TEXT}).
     */
    public static ImportResult importModule(YosysNetlist netlist, String top, ComponentTypeRegistry registry,
                                            List<String> sourceTexts, UnaryOperator<String> untranslatedText) {
        return importModule(netlist, top, registry, sourceTexts, untranslatedText, () -> false);
    }

    /**
     * Like {@link #importModule(YosysNetlist, String, ComponentTypeRegistry, List, UnaryOperator)}, checking
     * {@code cancelled} as it goes (between the sweeps, signals and wires of the layout), so a cancelled import
     * frees its thread at once.
     *
     * @throws java.util.concurrent.CancellationException as soon as {@code cancelled} says so
     */
    public static ImportResult importModule(YosysNetlist netlist, String top, ComponentTypeRegistry registry,
                                            List<String> sourceTexts, UnaryOperator<String> untranslatedText,
                                            BooleanSupplier cancelled) {
        Objects.requireNonNull(sourceTexts, "sourceTexts");
        return imported(netlist, top, registry, sourceTexts, untranslatedText, VerilogLayout.TunnelRule.DEFAULT,
                cancelled).result();
    }

    /** The import with what the tests check besides ({@link Imported}), with a given tunnel rule. */
    static Imported imported(YosysNetlist netlist, String top, ComponentTypeRegistry registry,
                             List<String> sourceTexts, UnaryOperator<String> untranslatedText,
                             VerilogLayout.TunnelRule tunnelRule) {
        return imported(netlist, top, registry, sourceTexts, untranslatedText, tunnelRule, () -> false);
    }

    /** The same, stopped with a {@code CancellationException} at the layout's next check once {@code cancelled}. */
    static Imported imported(YosysNetlist netlist, String top, ComponentTypeRegistry registry,
                             List<String> sourceTexts, UnaryOperator<String> untranslatedText,
                             VerilogLayout.TunnelRule tunnelRule, BooleanSupplier cancelled) {
        Objects.requireNonNull(netlist, "netlist");
        Objects.requireNonNull(registry, "registry");
        Objects.requireNonNull(untranslatedText, "untranslatedText");
        Objects.requireNonNull(cancelled, "cancelled");
        YosysModule module = netlist.modules().get(top);
        if (module == null) {
            throw new IllegalArgumentException("no module " + top + " in the netlist");
        }
        return new Run(module, registry, sourceTexts, untranslatedText, tunnelRule, cancelled).run();
    }

    /** A cell left out and the text standing for it. */
    private record LeftOut(YosysCell cell, List<ImportNote> notes) {
    }

    /** One import. */
    private static final class Run {
        private final YosysModule module;
        private ComponentTypeRegistry registry;
        private final List<String> sourceTexts;
        private final UnaryOperator<String> untranslatedText;
        private final VerilogLayout.TunnelRule tunnelRule;
        private final BooleanSupplier cancelled;
        private final VerilogNames names;
        private final List<VerilogPart> parts = new ArrayList<>();
        private final Map<YosysBit.Net, YosysBit> aliases = new HashMap<>();
        private final List<LeftOut> leftOut = new ArrayList<>();
        private final List<ImportNote> notes = new ArrayList<>();

        Run(YosysModule module, ComponentTypeRegistry registry, List<String> sourceTexts,
            UnaryOperator<String> untranslatedText, VerilogLayout.TunnelRule tunnelRule, BooleanSupplier cancelled) {
            this.cancelled = cancelled;
            this.module = module;
            this.registry = registry;
            this.sourceTexts = List.copyOf(sourceTexts);
            this.untranslatedText = untranslatedText;
            this.tunnelRule = tunnelRule;
            this.names = new VerilogNames(module);
        }

        /** The layout's notes, its one note per tunnel made one informational line (the count and the first names). */
        private void addLayoutNotes(List<ImportNote> layoutNotes) {
            List<String> tunnels = new ArrayList<>();
            for (ImportNote note : layoutNotes) {
                if (note.messageKey().equals(VerilogNotes.TUNNEL)) {
                    tunnels.add(note.arguments().getFirst());
                } else {
                    notes.add(note);
                }
            }
            if (!tunnels.isEmpty()) {
                boolean more = tunnels.size() > VerilogNotes.MOST_TUNNEL_NAMES;
                String listed = String.join(", ", tunnels.subList(0, Math.min(tunnels.size(),
                        VerilogNotes.MOST_TUNNEL_NAMES))) + (more ? ", …" : "");
                notes.add(ImportNote.about(ImportNote.Kind.INFORMATION, module.name(), VerilogNotes.TUNNELS,
                        String.valueOf(tunnels.size()), listed));
            }
        }

        Imported run() {
            addPorts();
            notes.addAll(VerilogInitialValues.notes(module));
            VerilogPartMapper mapper = new VerilogPartMapper(module, names, sourceTexts);
            for (YosysCell cell : module.cells().values()) {
                if (BOOKKEEPING_CELLS.contains(cell.type())) {
                    continue;
                }
                CellMapping mapping = mapper.map(cell);
                if (mapping.unsupported()) {
                    leftOut.add(new LeftOut(cell, mapping.notes()));
                } else {
                    notes.addAll(mapping.notes());
                    parts.addAll(mapping.parts());
                    aliases.putAll(mapping.aliases());
                }
            }
            registry = withMachines(mapper.machines());
            List<VerilogPart> resolved = parts.stream().map(part -> part.withBitsResolved(this::resolve)).toList();
            BusGlue.Glued glued = new BusGlue(registry, names, module.name()).glue(resolved, quietBits());
            List<VerilogLayout.Placeholder> placeholders = leftOut.stream()
                    .map(cell -> placeholder(cell.cell(), glued)).toList();
            VerilogLayout.Result layout = new VerilogLayout(registry, names, module.name(), tunnelRule, cancelled)
                    .layOut(glued.parts(), glued.signals(), placeholders);
            addLayoutNotes(layout.notes());
            glued.notes().forEach(glueNote -> notes.add(glueNote.note()
                    .withElement(Optional.of(layout.partIds().get(glueNote.part())))));
            mapper.machines().forEach(layout.document()::putDefinition);
            for (int index = 0; index < leftOut.size(); index++) {
                Optional<ElementId> text = Optional.of(layout.placeholderIds().get(index));
                leftOut.get(index).notes().forEach(note -> notes.add(note.withElement(text)));
            }
            List<ImportNote> sorted = notes.stream().sorted(Comparator.comparing(ImportNote::kind)).toList();
            return new Imported(new ImportResult(layout.document(), sorted), layout.intendedNets(),
                    layout.statistics());
        }

        /** The registry that also knows the machine instances: they are types of a document's definitions. */
        private ComponentTypeRegistry withMachines(List<ComponentDefinition> machines) {
            if (machines.isEmpty()) {
                return registry;
            }
            CircuitDocument definitions = new CircuitDocument();
            machines.forEach(definitions::putDefinition);
            return registry.extendedWith(SubcircuitTypes.resolverFor(definitions));
        }

        /** Inputs first, then outputs, each in the module's order, labelled with the port's name. */
        private void addPorts() {
            for (YosysPort port : module.ports().values()) {
                if (port.direction() == PortDirection.INOUT) {
                    notes.add(ImportNote.about(ImportNote.Kind.APPROXIMATED, module.name(), VerilogNotes.INOUT_PORT,
                            port.name()));
                }
                if (port.direction() != PortDirection.OUTPUT && !port.bits().isEmpty()) {
                    parts.add(new VerilogPart(StandardComponentTypes.INPUT_PIN,
                            Map.of(InterfacePins.WIDTH, port.bits().size()), Map.of("pin", port.bits()),
                            port.name()));
                }
            }
            for (YosysPort port : module.ports().values()) {
                if (port.direction() == PortDirection.OUTPUT && !port.bits().isEmpty()) {
                    parts.add(new VerilogPart(StandardComponentTypes.OUTPUT_PIN,
                            Map.of(InterfacePins.WIDTH, port.bits().size()), Map.of("pin", port.bits()),
                            port.name()));
                }
            }
        }

        /** The bit a copy stands for: followed through the aliases to a bit some part drives, or a constant. */
        private YosysBit resolve(YosysBit bit) {
            YosysBit current = bit;
            for (int step = 0; step < LONGEST_ALIAS_CHAIN && current instanceof YosysBit.Net net
                    && aliases.containsKey(net); step++) {
                current = aliases.get(net);
            }
            return current;
        }

        /** The bits the left-out cells were to drive: their absence is in those cells' notes already. */
        private Set<YosysBit> quietBits() {
            Set<YosysBit> quiet = new HashSet<>();
            for (LeftOut cell : leftOut) {
                outputBits(cell.cell()).forEach(bit -> quiet.add(resolve(bit)));
            }
            return quiet;
        }

        private static List<YosysBit> outputBits(YosysCell cell) {
            return portBits(cell, PortDirection.OUTPUT);
        }

        private static List<YosysBit> portBits(YosysCell cell, PortDirection direction) {
            List<YosysBit> bits = new ArrayList<>();
            cell.connections().forEach((port, connected) -> {
                if (cell.portDirections().get(port) == direction) {
                    bits.addAll(connected);
                }
            });
            return bits;
        }

        /** A left-out cell's text, placed between the parts that feed its inputs and the ones reading its outputs. */
        private VerilogLayout.Placeholder placeholder(YosysCell cell, BusGlue.Glued glued) {
            Set<YosysBit> inputs = new HashSet<>(portBits(cell, PortDirection.INPUT).stream().map(this::resolve)
                    .toList());
            Set<YosysBit> outputs = new HashSet<>(outputBits(cell).stream().map(this::resolve).toList());
            Set<Integer> feeders = new LinkedHashSet<>();
            Set<Integer> readers = new LinkedHashSet<>();
            for (int index = 0; index < glued.parts().size(); index++) {
                VerilogPart part = glued.parts().get(index);
                for (PinSpec pin : BusGlue.pinsOf(registry, part)) {
                    List<YosysBit> bits = part.pinBits().getOrDefault(pin.name(), List.of());
                    if (pin.isInput() && bits.stream().anyMatch(outputs::contains)) {
                        readers.add(index);
                    } else if (!pin.isInput() && bits.stream().anyMatch(inputs::contains)) {
                        feeders.add(index);
                    }
                }
            }
            return new VerilogLayout.Placeholder(untranslatedText.apply(cell.type()), feeders, readers);
        }
    }
}
