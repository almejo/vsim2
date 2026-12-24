package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.tunnel.Tunnels;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** How every sheet of the ALU is drawn: cleanly, of a size a student can take in, and with its wires in sight. */
class AluInnerSheetsTest {

    private static final int MOST_PARTS = 25;

    static Stream<Named<Supplier<CircuitBuilder>>> sheets() {
        return Stream.of(Named.of("ALU", AluSheet::body), Named.of("Operands", OperandsSheet::body),
                Named.of("DAA correction", DecimalCorrectionSheet::body),
                Named.of("Which operation", OperationSheet::body), Named.of("Eight bits", EightBitsSheet::body),
                Named.of("One bit", OneBitSheet::body), Named.of("Rotations", RotationsSheet::body),
                Named.of("Bits", BitsSheet::body), Named.of("Carries", CarriesSheet::body),
                Named.of("Flags", FlagsSheet::body));
    }

    @ParameterizedTest
    @MethodSource("sheets")
    void isDrawnCleanlyWithoutTunnelsAndIsNotTooBig(Supplier<CircuitBuilder> sheet) {
        CircuitBuilder body = sheet.get();
        ExampleChecks.assertCleanBody(body);
        assertThat(body.document().components()).extracting(Component::typeId).noneMatch(Tunnels::isTunnel);
        assertThat(body.document().components().stream()
                .filter(component -> !InterfacePins.isInterface(component.typeId())).count())
                .isLessThanOrEqualTo(MOST_PARTS);
    }
}
