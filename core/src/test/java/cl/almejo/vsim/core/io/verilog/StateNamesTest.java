package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StateNamesTest {

    /** The codes of the fixtures' three-state machines, in {@code STATE_TABLE} order. */
    private static final List<Long> CODES = List.of(0L, 2L, 1L);

    private static List<String> names(String jsonFile, List<String> sources) {
        YosysCell fsm = FsmFixtures.fsm(FsmFixtures.module(jsonFile));
        return StateNames.names(fsm, sources, 2, CODES);
    }

    @Test
    void enumAttributesWin() {
        // read_verilog -sv writes enum_value_00 = \S0…; the localparams of this source would say otherwise.
        String misleading = "localparam A = 2'd0; localparam B = 2'd1; localparam C = 2'd2;";

        assertThat(names("detector-101-sv.read-verilog.json", List.of(misleading)))
                .containsExactly("S0", "S2", "S1");
    }

    @Test
    void typedefEnumInsideTheModuleIsScanned() {
        // slang's JSON has no enum attributes: the names come from the typedef of the register's type.
        assertThat(names("detector-101-sv.bloques.json", List.of(FsmFixtures.source("detector-101-sv.sv"))))
                .containsExactly("S0", "S2", "S1");
    }

    @Test
    void typedefEnumInAPackageIsScanned() {
        assertThat(names("paquete-sv.bloques.json", List.of(FsmFixtures.source("paquete-sv.sv"))))
                .containsExactly("IDLE", "DONE", "RUN");
    }

    @Test
    void localparamsMatchingTheCodesNameTheStates() {
        assertThat(names("detector-101.bloques.json", List.of(FsmFixtures.source("detector-101.v"))))
                .containsExactly("S0", "S2", "S1");
        assertThat(names("semaforo.bloques.json", List.of(FsmFixtures.source("semaforo.v"))))
                .containsExactly("VERDE", "ROJO", "AMARILLO");
    }

    @Test
    void implicitEnumValuesCountUpFromThePreviousOne() {
        String source = """
                typedef enum logic [1:0] {A, B = 2'b10, C} t;
                t state;
                """;
        YosysCell fsm = FsmFixtures.fsm(FsmFixtures.module("detector-101.bloques.json"));

        assertThat(StateNames.names(fsm, List.of(source), 2, List.of(0L, 2L, 3L))).containsExactly("A", "B", "C");
    }

    @Test
    void theRegisterTypeChoosesAmongSeveralEnums() {
        String source = """
                typedef enum logic [1:0] {ROJO, VERDE, AZUL} color_t;
                typedef enum logic [1:0] {QUIETO, ANDA, PARA} modo_t;
                color_t pintura;
                modo_t state, next_state;
                """;

        assertThat(names("detector-101.bloques.json", List.of(source))).containsExactly("QUIETO", "PARA", "ANDA");
    }

    @Test
    void duplicateValuesFallBackToNumberedNames() {
        String source = """
                localparam S0 = 2'd0;
                localparam IDLE = 2'd0;
                localparam S1 = 2'd1;
                localparam S2 = 2'd2;
                """;

        assertThat(StateNames.find(FsmFixtures.fsm(FsmFixtures.module("detector-101.bloques.json")),
                List.of(source), 2, CODES)).isEmpty();
        assertThat(names("detector-101.bloques.json", List.of(source))).containsExactly("S0", "S2", "S1");
    }

    @Test
    void withoutLocalparamsTheStatesAreNumberedInCodeOrder() {
        assertThat(names("semaforo.bloques.json", List.of("module semaforo; endmodule")))
                .containsExactly("S0", "S2", "S1");
    }

    @Test
    void aParameterOfAnotherWidthDoesNotSpoilSizedOnes() {
        String source = """
                parameter ANCHO = 2;
                localparam [1:0] UNO = 0, DOS = 1, TRES = 2;
                """;

        assertThat(names("detector-101.bloques.json", List.of(source))).containsExactly("UNO", "TRES", "DOS");
    }

    @Test
    void commentsAreNotScanned() {
        String source = """
                // localparam VIEJO = 2'd0;
                /* localparam OTRO = 2'd1; */
                localparam A = 2'd0, B = 2'd1, C = 2'd2;
                """;

        assertThat(names("detector-101.bloques.json", List.of(source))).containsExactly("A", "C", "B");
    }
}
