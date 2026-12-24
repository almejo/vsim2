package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Puts the CPU made of parts in the place of the «Núcleo Game Boy (SM83)» of a circuit file, and saves the result as
 * another file with a name of its own, the {@link StartRom} added and the sound silenced:
 * {@code java … PartsCpuFile <source.vsim> <target.vsim> <circuit name>}. The source is only read.
 */
final class PartsCpuFile {

    /** The labels of the circuit the CPU goes into, as this example says them. */
    private static final Map<String, String> ENGLISH_LABELS = Map.of("Reloj", "Clock", "Reinicio", "Reset",
            "Sistema", "System", "Pantalla", "Screen", "Control", "Game pad", "RAM de trabajo", "Work RAM",
            "Sonido", "Sound", "Cartucho", "Cartridge");

    /**
     * The clock's times: the Java core answers in one unit, but here a cycle goes through the ROMs, the ALU and the
     * registers before the next edge.
     */
    static final int CLOCK_HIGH = 10;
    static final int CLOCK_LOW = 50;

    private PartsCpuFile() {
    }

    /** {@code arguments}: the file to read, the one to write (never the same) and the new circuit's name. */
    public static void main(String[] arguments) throws IOException, CircuitFormatException {
        Path source = Path.of(arguments[0]).toRealPath();
        Path target = Path.of(arguments[1]).toAbsolutePath().normalize();
        if (Files.exists(target) && Files.isSameFile(source, target)) {
            throw new IllegalArgumentException("The source is never written: " + source);
        }
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        CircuitDocument document = new CircuitFormat(registry).read(Files.readString(source));
        registry.addResolver(SubcircuitTypes.resolverFor(document));
        replaceCore(document, registry);
        slowClock(document);
        silence(document);
        StartRom.addTo(document, registry);
        labelInEnglish(document);
        document.setName(arguments[2]);
        Files.writeString(target, new CircuitFormat(registry).write(document));
    }

    private static void slowClock(CircuitDocument document) {
        for (Component component : List.copyOf(document.components())) {
            if (component.typeId().equals(StandardComponentTypes.CLOCK)) {
                Map<String, Object> parameters = new HashMap<>(component.parameters());
                parameters.put("time-up", CLOCK_HIGH);
                parameters.put("time-down", CLOCK_LOW);
                document.replace(component.withParameters(parameters));
            }
        }
    }

    /**
     * At the speed of a CPU made of parts the sound is only noise; «Sonido continuo» would also hold the simulation at
     * a whole step of 2 % of the real speed, below what it reaches.
     */
    private static void silence(CircuitDocument document) {
        for (Component component : List.copyOf(document.components())) {
            if (component.typeId().equals(StandardComponentTypes.GAME_BOY_SOUND)) {
                Map<String, Object> parameters = new HashMap<>(component.parameters());
                parameters.put(GameBoySoundTypes.MUTED, true);
                parameters.put(GameBoySoundTypes.CONTINUOUS, false);
                document.replace(component.withParameters(parameters));
            }
        }
    }

    private static void labelInEnglish(CircuitDocument document) {
        for (Component component : List.copyOf(document.components())) {
            String english = ENGLISH_LABELS.get(component.label());
            if (english != null) {
                document.replace(component.withLabel(english));
            }
        }
    }

    /** The core's component becomes the CPU made of parts, at the same place: its wires end on the same pins. */
    static void replaceCore(CircuitDocument document, ComponentTypeRegistry registry) {
        Component core = document.components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.GAME_BOY_CORE))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The circuit has no Game Boy core"));
        DefinitionBundle bundle = PartsCpu.bundle();
        bundle.all().forEach(document::putDefinition);
        document.remove(core.id());
        document.add(registry.require(SubcircuitTypes.typeIdOf(bundle.root().id())).newComponent(core.id(),
                core.position(), core.rotation(), Map.of(), bundle.root().name()));
    }
}
