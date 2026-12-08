package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.io.importing.ImportNote;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Makes each input pin see exactly its bits: a pin whose bits are a whole output pin's, in order, is wired to it; a
 * part of an output pin comes out of a «Separador de bus» on that pin (one per output pin, a group per slice used);
 * constant bits come from a «Constante»; a pin whose bits come from several places gets a «Unión de bus» joining
 * them. Equal needs share one splitter group, one constant, one joiner. The result is a list of {@link Signal}s, each
 * one output pin and the input pins it feeds: what the layout draws as one wire (or one tunnel name).
 *
 * <p>Undefined bits ({@code x}) are taken as 0 and noted; high-impedance bits ({@code z}) and bits nothing drives are
 * left unconnected (noted, unless a cell left out was to drive them: its own note says so).
 */
final class BusGlue {

    private static final char UNDEFINED = 'x';
    private static final char HIGH_IMPEDANCE = 'z';
    private static final String CONSTANT_VALUE = "value";

    /** One pin of one part (by its index in the parts list and the pin's name). */
    record Endpoint(int part, String pin) {
    }

    /** An output pin, the input pins it feeds and the module bits it carries (for its name). */
    record Signal(Endpoint driver, List<Endpoint> consumers, List<YosysBit> bits) {
        Signal {
            consumers = List.copyOf(consumers);
            bits = List.copyOf(bits);
        }
    }

    /** A note about the part at index {@code part} of the parts list (the layout turns it into that part's element). */
    record GlueNote(ImportNote note, int part) {
    }

    /** The parts with the glue added after them, the signals and the glue's notes. */
    record Glued(List<VerilogPart> parts, List<Signal> signals, List<GlueNote> notes) {
        Glued {
            parts = List.copyOf(parts);
            signals = List.copyOf(signals);
            notes = List.copyOf(notes);
        }
    }

    /** Where one bit comes from: bit {@code index} of an output pin {@code width} bits wide. */
    private record Source(Endpoint endpoint, int index, int width) {
    }

    /** What one input pin (or one input of a joiner) is fed by. */
    private sealed interface Supply {
    }

    /** A whole output pin. */
    private record Whole(Endpoint driver) implements Supply {
    }

    /** Some bits of an output pin, in rising order: a group of its splitter. */
    private record Slice(Endpoint driver, List<Integer> indices) implements Supply {
    }

    /** Constant bits, least significant first ({@code '0'}/{@code '1'}). */
    private record Constant(String bits) implements Supply {
    }

    /** Nothing: the pin stays unconnected. */
    private record Nothing() implements Supply {
    }

    /** Several runs joined, each over consecutive positions of the needed bits. */
    private record Joined(List<YosysBit> bits, List<Run> runs) implements Supply {
    }

    /** Positions {@code from}..{@code to} of a joined need, fed by {@code supply}. */
    private record Run(int from, int to, Supply supply) {
    }

    private final ComponentTypeRegistry registry;
    private final VerilogNames names;
    private final String module;

    BusGlue(ComponentTypeRegistry registry, VerilogNames names, String module) {
        this.registry = registry;
        this.names = names;
        this.module = module;
    }

    /**
     * The glue for {@code parts}: {@code quiet} are bits a left-out cell was to drive (their absence is already
     * noted).
     */
    Glued glue(List<VerilogPart> parts, Set<YosysBit> quiet) {
        return new Gluing(parts, quiet).run();
    }

    /** The pins {@code part} has with its parameters, as placed unturned. */
    static List<PinSpec> pinsOf(ComponentTypeRegistry registry, VerilogPart part) {
        return VerilogLayout.pinsOf(registry, part.typeId(), part.parameters(), part.label());
    }

    /** One run of the glue. */
    private final class Gluing {
        private final List<VerilogPart> parts;
        private final Set<YosysBit> quiet;
        private final Map<YosysBit, Source> drivers = new HashMap<>();
        private final Map<Endpoint, Supply> needs = new LinkedHashMap<>();
        private final Map<Endpoint, Set<List<Integer>>> slicesByDriver = new LinkedHashMap<>();
        private final Map<Slice, Endpoint> splitterPins = new HashMap<>();
        private final Map<String, Endpoint> constants = new HashMap<>();
        private final Map<List<YosysBit>, Endpoint> joiners = new HashMap<>();
        private final Map<Endpoint, List<Endpoint>> consumers = new LinkedHashMap<>();
        private final Map<Endpoint, List<YosysBit>> driverBits = new HashMap<>();
        private final List<VerilogPart> all;
        private final List<GlueNote> notes = new ArrayList<>();

        Gluing(List<VerilogPart> parts, Set<YosysBit> quiet) {
            this.parts = parts;
            this.quiet = quiet;
            this.all = new ArrayList<>(parts);
        }

        Glued run() {
            for (int part = 0; part < parts.size(); part++) {
                registerDrivers(part);
            }
            for (int part = 0; part < parts.size(); part++) {
                for (Map.Entry<String, List<YosysBit>> pin : inputPins(part).entrySet()) {
                    Endpoint consumer = new Endpoint(part, pin.getKey());
                    needs.put(consumer, supplyFor(consumer, pin.getValue()));
                }
            }
            makeSplitters();
            needs.forEach(this::connect);
            List<Signal> signals = consumers.entrySet().stream()
                    .map(entry -> new Signal(entry.getKey(), entry.getValue(), driverBits.get(entry.getKey())))
                    .toList();
            return new Glued(all, signals, notes);
        }

        // --- what each pin needs ---

        private void registerDrivers(int part) {
            for (Map.Entry<String, List<YosysBit>> pin : pinsOfDirection(part, false).entrySet()) {
                Endpoint endpoint = new Endpoint(part, pin.getKey());
                List<YosysBit> bits = pin.getValue();
                driverBits.put(endpoint, bits);
                for (int index = 0; index < bits.size(); index++) {
                    if (!(bits.get(index) instanceof YosysBit.Net)) {
                        continue;
                    }
                    Source previous = drivers.putIfAbsent(bits.get(index), new Source(endpoint, index, bits.size()));
                    if (previous != null) {
                        note(ImportNote.Kind.DIFFERENT, VerilogNotes.TWO_DRIVERS, names.nameOf(bits), endpoint);
                    }
                }
            }
        }

        private Map<String, List<YosysBit>> inputPins(int part) {
            return pinsOfDirection(part, true);
        }

        private Map<String, List<YosysBit>> pinsOfDirection(int part, boolean input) {
            VerilogPart verilogPart = parts.get(part);
            Map<String, Boolean> isInput = pinsOf(registry, verilogPart).stream()
                    .collect(Collectors.toMap(PinSpec::name, PinSpec::isInput));
            Map<String, List<YosysBit>> pins = new LinkedHashMap<>();
            for (Map.Entry<String, List<YosysBit>> pin : verilogPart.pinBits().entrySet()) {
                Boolean pinIsInput = isInput.get(pin.getKey());
                if (pinIsInput == null) {
                    throw new IllegalStateException(verilogPart.typeId() + " has no pin " + pin.getKey());
                }
                if (pinIsInput == input) {
                    pins.put(pin.getKey(), pin.getValue());
                }
            }
            return pins;
        }

        /** What feeds the pin {@code consumer}, which needs {@code bits}. */
        private Supply supplyFor(Endpoint consumer, List<YosysBit> bits) {
            noteOddBits(consumer, bits);
            List<Run> runs = runs(bits);
            if (runs.size() == 1) {
                return runs.getFirst().supply();
            }
            if (runs.stream().allMatch(run -> run.supply() instanceof Nothing)) {
                return new Nothing();
            }
            return new Joined(bits, runs);
        }

        /** The needed bits cut where their source changes: an output pin's rising bits, constants, nothing. */
        private List<Run> runs(List<YosysBit> bits) {
            List<Run> runs = new ArrayList<>();
            int from = 0;
            while (from < bits.size()) {
                int to = from;
                while (to + 1 < bits.size() && continues(bits.get(to), bits.get(to + 1))) {
                    to++;
                }
                runs.add(new Run(from, to, supplyOfRun(bits.subList(from, to + 1))));
                from = to + 1;
            }
            return runs;
        }

        /** Whether {@code next} can share a run with {@code previous}: the same pin, a higher bit; or both constant. */
        private boolean continues(YosysBit previous, YosysBit next) {
            if (isConstant(previous) || isConstant(next)) {
                return isConstant(previous) && isConstant(next);
            }
            Optional<Source> first = source(previous);
            Optional<Source> second = source(next);
            if (first.isEmpty() || second.isEmpty()) {
                return first.isEmpty() && second.isEmpty();
            }
            return first.get().endpoint().equals(second.get().endpoint())
                    && second.get().index() > first.get().index();
        }

        private Supply supplyOfRun(List<YosysBit> run) {
            if (isConstant(run.getFirst())) {
                return new Constant(run.stream().map(bit -> ((YosysBit.Constant) bit).value() == '1' ? "1" : "0")
                        .collect(Collectors.joining()));
            }
            Optional<Source> first = source(run.getFirst());
            if (first.isEmpty()) {
                return new Nothing();
            }
            Endpoint driver = first.get().endpoint();
            List<Integer> indices = run.stream().map(bit -> source(bit).orElseThrow().index()).toList();
            if (indices.size() == first.get().width() && indices.equals(IntStream.range(0, indices.size())
                    .boxed().toList())) {
                return new Whole(driver);
            }
            slicesByDriver.computeIfAbsent(driver, key -> new LinkedHashSet<>()).add(indices);
            return new Slice(driver, indices);
        }

        /**
         * Undefined bits (as 0) and bits nothing drives (left loose) are noted, each about the part {@code consumer}
         * belongs to: two places with the same bits are two notes.
         */
        private void noteOddBits(Endpoint consumer, List<YosysBit> bits) {
            if (bits.stream().anyMatch(bit -> bit instanceof YosysBit.Constant constant
                    && constant.value() == UNDEFINED)) {
                note(ImportNote.Kind.APPROXIMATED, VerilogNotes.UNDEFINED_BITS, "", consumer);
            }
            List<YosysBit> undriven = bits.stream().filter(bit -> bit instanceof YosysBit.Net
                    && !drivers.containsKey(bit) && !quiet.contains(bit)).toList();
            if (!undriven.isEmpty()) {
                note(ImportNote.Kind.DIFFERENT, VerilogNotes.UNDRIVEN, names.nameOf(undriven), consumer);
            }
        }

        private boolean isConstant(YosysBit bit) {
            return bit instanceof YosysBit.Constant constant && constant.value() != HIGH_IMPEDANCE;
        }

        private Optional<Source> source(YosysBit bit) {
            return Optional.ofNullable(drivers.get(bit));
        }

        // --- the glue's parts ---

        /**
         * One splitter per output pin with slices used, a group per distinct slice in bus order (bit 0 on top, as
         * VSim's own splitter); slices that share a bit go to another splitter of the same pin (a splitter's groups
         * never share bits).
         */
        private void makeSplitters() {
            slicesByDriver.forEach(this::makeSplitters);
        }

        private void makeSplitters(Endpoint driver, Set<List<Integer>> slices) {
            List<List<List<Integer>>> splitters = new ArrayList<>();
            List<List<Integer>> inBusOrder = slices.stream()
                    .sorted(Comparator.comparing((List<Integer> slice) -> slice.getFirst()).thenComparing(List::size))
                    .toList();
            for (List<Integer> slice : inBusOrder) {
                Optional<List<List<Integer>>> home = splitters.stream()
                        .filter(groups -> groups.stream().noneMatch(group -> shares(group, slice))).findFirst();
                if (home.isPresent()) {
                    home.get().add(slice);
                } else {
                    splitters.add(new ArrayList<>(List.of(slice)));
                }
            }
            int width = driverBits.get(driver).size();
            splitters.forEach(groups -> addSplitter(driver, width, groups));
        }

        private void addSplitter(Endpoint driver, int width, List<List<Integer>> groups) {
            String text = groups.stream().map(BusGlue::rangesText).collect(Collectors.joining("|"));
            List<YosysBit> bus = driverBits.get(driver);
            Map<String, List<YosysBit>> pinBits = new LinkedHashMap<>();
            pinBits.put("bus", bus);
            int splitter = all.size();
            VerilogPart part = new VerilogPart(StandardComponentTypes.BUS_SPLITTER,
                    VerilogPart.inOrder(Map.entry(StandardComponentTypes.WIDTH, width),
                    Map.entry(StandardComponentTypes.GROUPS, text)), Map.of(), "");
            List<PinSpec> pins = pinsOf(registry, part);
            for (int group = 0; group < groups.size(); group++) {
                String pinName = pins.get(group + 1).name();
                List<YosysBit> groupBits = groups.get(group).stream().map(bus::get).toList();
                pinBits.put(pinName, groupBits);
                Endpoint output = new Endpoint(splitter, pinName);
                splitterPins.put(new Slice(driver, groups.get(group)), output);
                driverBits.put(output, groupBits);
            }
            all.add(new VerilogPart(part.typeId(), part.parameters(), pinBits, ""));
            consume(driver, new Endpoint(splitter, "bus"));
        }

        /** Joins {@code consumer} to what {@code supply} says. */
        private void connect(Endpoint consumer, Supply supply) {
            Optional<Endpoint> driver = driverFor(supply);
            driver.ifPresent(endpoint -> consume(endpoint, consumer));
        }

        private Optional<Endpoint> driverFor(Supply supply) {
            return switch (supply) {
                case Whole whole -> Optional.of(whole.driver());
                case Slice slice -> Optional.of(splitterPins.get(slice));
                case Constant constant -> Optional.of(constant(constant.bits()));
                case Joined joined -> Optional.of(joiner(joined));
                case Nothing nothing -> Optional.empty();
            };
        }

        private Endpoint constant(String bits) {
            return constants.computeIfAbsent(bits, this::newConstant);
        }

        /** A «Constante» of {@code bits} (least significant first), shown in decimal. */
        private Endpoint newConstant(String bits) {
            long value = 0;
            for (int bit = bits.length() - 1; bit >= 0; bit--) {
                value = value << 1 | (bits.charAt(bit) == '1' ? 1 : 0);
            }
            Endpoint output = new Endpoint(all.size(), "out");
            List<YosysBit> outputBits = bits.chars().mapToObj(digit -> (YosysBit) new YosysBit.Constant(
                    (char) digit)).toList();
            all.add(new VerilogPart(StandardComponentTypes.CONSTANT,
                    VerilogPart.inOrder(Map.entry(StandardComponentTypes.WIDTH, bits.length()),
                    Map.entry(CONSTANT_VALUE, Long.toString(value))), Map.of("out", outputBits), ""));
            driverBits.put(output, outputBits);
            return output;
        }

        private Endpoint joiner(Joined joined) {
            Endpoint existing = joiners.get(joined.bits());
            if (existing != null) {
                return existing;
            }
            int joiner = all.size();
            String text = joined.runs().stream().map(run -> run.from() == run.to() ? String.valueOf(run.from())
                    : run.from() + "-" + run.to()).collect(Collectors.joining("|"));
            VerilogPart part = new VerilogPart(StandardComponentTypes.BUS_JOINER,
                    VerilogPart.inOrder(Map.entry(StandardComponentTypes.WIDTH, joined.bits().size()),
                    Map.entry(StandardComponentTypes.GROUPS, text)),
                    Map.of(), "");
            List<PinSpec> pins = pinsOf(registry, part);
            Map<String, List<YosysBit>> pinBits = new LinkedHashMap<>();
            pinBits.put("bus", joined.bits());
            all.add(part);
            for (int run = 0; run < joined.runs().size(); run++) {
                Run current = joined.runs().get(run);
                String pinName = pins.get(run + 1).name();
                pinBits.put(pinName, joined.bits().subList(current.from(), current.to() + 1));
                Endpoint input = new Endpoint(joiner, pinName);
                driverFor(current.supply()).ifPresent(driver -> consume(driver, input));
            }
            all.set(joiner, new VerilogPart(part.typeId(), part.parameters(), pinBits, ""));
            Endpoint output = new Endpoint(joiner, "bus");
            driverBits.put(output, joined.bits());
            joiners.put(joined.bits(), output);
            return output;
        }

        private void consume(Endpoint driver, Endpoint consumer) {
            consumers.computeIfAbsent(driver, key -> new ArrayList<>()).add(consumer);
        }

        /**
         * A note about the part of {@code at}, naming {@code signal} (the bits' Verilog name), or the part when that
         * is empty. The same words about the same part are said once.
         */
        private void note(ImportNote.Kind kind, String key, String signal, Endpoint at) {
            String name = signal.isEmpty() ? partName(at) : signal;
            GlueNote note = new GlueNote(ImportNote.about(kind, module, key, name), at.part());
            if (!notes.contains(note)) {
                notes.add(note);
            }
        }

        /**
         * What the user calls the part of {@code at}: its label (a port's name, a register's), else the name of what
         * it drives, else the pin's own name.
         */
        private String partName(Endpoint at) {
            VerilogPart part = parts.get(at.part());
            if (!part.label().isEmpty()) {
                return part.label();
            }
            return pinsOfDirection(at.part(), false).values().stream().map(names::nameOf)
                    .filter(name -> !name.isEmpty()).findFirst().orElse(at.pin());
        }
    }

    private static boolean shares(List<Integer> first, List<Integer> second) {
        return first.stream().anyMatch(second::contains);
    }

    /** {@code [0, 1, 3]} as {@code 0-1,3}: the groups text of one pin. */
    private static String rangesText(List<Integer> indices) {
        List<String> ranges = new ArrayList<>();
        int start = 0;
        while (start < indices.size()) {
            int end = start;
            while (end + 1 < indices.size() && indices.get(end + 1) == indices.get(end) + 1) {
                end++;
            }
            ranges.add(start == end ? String.valueOf(indices.get(start))
                    : indices.get(start) + "-" + indices.get(end));
            start = end + 1;
        }
        return String.join(",", ranges);
    }
}
