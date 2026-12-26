package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Puts the CPU made of parts in the place of the «Núcleo Game Boy (SM83)» of a circuit file, and saves the result as
 * another file with a name of its own, the {@link StartRom} and the {@link ResetRegister} added and the sound silenced:
 * {@code java … PartsCpuFile <source.vsim> <target.vsim> <circuit name> [--replace]}. The source is only read.
 */
final class PartsCpuFile {

    /** The argument that allows writing over a file. */
    static final String REPLACE = "--replace";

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

    /**
     * {@code arguments}: the file to read, the one to write and the new circuit's name. A file that exists is not
     * written over unless {@link #REPLACE} is the fourth, and the source never is.
     */
    public static void main(String[] arguments) throws IOException, CircuitFormatException {
        Path source = Path.of(arguments[0]).toRealPath();
        Path target = Path.of(arguments[1]).toAbsolutePath().normalize();
        boolean replaces = arguments.length > 3 && arguments[3].equals(REPLACE);
        if (Files.exists(target)) {
            if (Files.isSameFile(source, target)) {
                throw new IllegalArgumentException("The source is never written: " + source);
            }
            if (!replaces) {
                throw new IllegalArgumentException(target + " exists; add " + REPLACE + " to write over it");
            }
        }
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        CircuitDocument document = new CircuitFormat(registry).read(Files.readString(source));
        convert(document, registry);
        document.setName(arguments[2]);
        Path written = Files.createTempFile(target.getParent(), "parts-cpu", ".vsim");
        Files.writeString(written, new CircuitFormat(registry).write(document));
        Files.move(written, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Everything that changes in the circuit but its name; one it was not drawn for is refused. */
    static void convert(CircuitDocument document, ComponentTypeRegistry registry) {
        registry.addResolver(SubcircuitTypes.resolverFor(document));
        Component processor = replaceCore(new CircuitEdit(document, registry));
        slowClock(document);
        silence(document);
        StartRom.addTo(document, registry, processor);
        ResetRegister.addTo(document, registry);
        labelInEnglish(document);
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
    private static Component replaceCore(CircuitEdit edit) {
        Component core = edit.only(StandardComponentTypes.GAME_BOY_CORE);
        DefinitionBundle bundle = PartsCpu.bundle();
        List<PinSpec> pins = bundle.root().pinout().stream().map(DefinitionPin::spec).toList();
        if (!edit.registry().typeOf(core).specializedFor(core.parameters()).pins().equals(pins)) {
            throw new IllegalArgumentException("The core's pins are not where the CPU made of parts has them");
        }
        bundle.all().forEach(edit.document()::putDefinition);
        Component processor = edit.registry().require(SubcircuitTypes.typeIdOf(bundle.root().id()))
                .newComponent(core.id(), core.position(), core.rotation(), Map.of(), bundle.root().name());
        edit.document().remove(core.id());
        edit.document().add(processor);
        return processor;
    }
}
