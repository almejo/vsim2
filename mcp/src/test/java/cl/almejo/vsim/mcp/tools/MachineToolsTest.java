package cl.almejo.vsim.mcp.tools;

import cl.almejo.vsim.automation.AutomationApi;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper;
import io.modelcontextprotocol.json.schema.JsonSchemaValidator;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The state machine tools (hito 7, spec 2026-11-14 §2.5): {@code vsim_edit_machine} creates a machine and builds it
 * state by state as edit calls, {@code vsim_read_machine} reads it whole, and a machine the user is testing is
 * refused with the reason.
 */
class MachineToolsTest {

    private static final JsonSchemaValidator VALIDATOR = McpJsonDefaults.getSchemaValidator();

    private final ToolTestHost host = new ToolTestHost();
    private final AutomationApi api = new AutomationApi(host);
    private final ToolRunner runner = new ToolRunner(new JacksonMcpJsonMapper(new ObjectMapper()), VALIDATOR);
    private final List<Tool> tools = VsimTools.tools(api);
    private ToolTestHost.Circuit circuit;
    private String taskId;
    private int nextOperation = 1;

    @BeforeEach
    void beginATask() {
        circuit = host.open("circuit-1");
        taskId = (String) call("vsim_begin_task", Map.of("document", "circuit-1", "title", "Detector",
                "stages", List.of(Map.of("title", "Máquina")))).get("taskId");
    }

    @Test
    void aMachineIsCreatedWithItsStatesAndArrowsAndReadWhole() {
        Map<String, Object> receipt = editMachine(List.of(
                Map.of("op", "CreateMachine", "alias", "m", "name", "Detector", "x", 10, "y", 10),
                Map.of("op", "AddState", "machine", "new:m", "alias", "one", "name", "S1", "x", 200, "y", 0,
                        "outputs", Map.of("Z", 1)),
                Map.of("op", "AddArrow", "machine", "new:m", "from", "S0", "to", "new:one", "condition", "x"),
                Map.of("op", "AddArrow", "machine", "new:m", "from", "new:one", "to", "S0")));

        assertThat(receipt.get("aliases").toString()).contains("m=", "one=s1");
        Map<String, Object> machine = call("vsim_read_machine", Map.of("document", "circuit-1",
                "machine", "Detector"));
        assertThat(machine).containsEntry("name", "Detector").containsEntry("kind", "MOORE")
                .containsEntry("inputs", List.of("x")).containsEntry("outputs", List.of("Z"))
                .containsEntry("initialState", "S0").containsEntry("underTest", false);
        assertThat((List<?>) machine.get("states")).hasSize(2);
        assertThat((List<?>) machine.get("arrows")).hasSize(2);
        assertThat((List<?>) machine.get("parts")).hasSize(1);
    }

    @Test
    void aMachineTheUserIsTestingIsRefusedWithTheReason() {
        editMachine(List.of(Map.of("op", "CreateMachine", "alias", "m", "name", "M", "x", 0, "y", 0)));
        circuit.underTest.add(circuit.document.definitions().getFirst().id());

        McpSchema.CallToolResult result = runner.call(tool("vsim_edit_machine"), editArguments(List.of(
                Map.of("op", "SetState", "machine", "M", "state", "S0", "name", "Inicio"))));

        assertThat(result.isError()).isTrue();
        Map<?, ?> error = (Map<?, ?>) result.structuredContent();
        assertThat(error.get("error")).isEqualTo("NOT_ALLOWED");
        assertThat((String) error.get("message")).contains("testing");
    }

    @Test
    void aTestIsSavedRunAndTheMachineIsConvertedToACircuit() {
        editMachine(List.of(
                Map.of("op", "CreateMachine", "alias", "m", "name", "Detector", "x", 10, "y", 10),
                Map.of("op", "AddState", "machine", "new:m", "name", "S1", "x", 200, "y", 0, "outputs", Map.of("Z", 1)),
                Map.of("op", "AddArrow", "machine", "new:m", "from", "S0", "to", "S1", "condition", "x"),
                Map.of("op", "AddArrow", "machine", "new:m", "from", "S1", "to", "S0"),
                Map.of("op", "SetTest", "machine", "new:m", "name", "Uno", "inputs", Map.of("x", "100"),
                        "expected", Map.of("Z", "010"))));

        Map<String, Object> saved = call("vsim_run_machine_test", Map.of("document", "circuit-1",
                "machine", "Detector", "test", "Uno"));
        Map<String, Object> given = call("vsim_run_machine_test", Map.of("document", "circuit-1",
                "machine", "Detector", "inputs", Map.of("x", "11"), "expected", Map.of("Z", "00")));

        assertThat(saved.toString()).contains("verdict=PASS", "states=[S0, S1, S0]", "Z=010");
        assertThat(given.toString()).contains("verdict=FAIL", "column=1", "output=Z");

        Map<String, Object> converted = editMachine(List.of(Map.of("op", "Convert", "machine", "Detector",
                "alias", "c", "name", "Detector · circuito", "x", 40, "y", 10, "encoding", "ONE_HOT",
                "flipFlops", "JK")));
        assertThat(converted.get("aliases").toString()).contains("c=");
        assertThat(circuit.document.definitions()).extracting(definition -> definition.name())
                .contains("Detector · circuito");
    }

    private Map<String, Object> editMachine(List<Map<String, Object>> operations) {
        return call("vsim_edit_machine", editArguments(operations));
    }

    private Map<String, Object> editArguments(List<Map<String, Object>> operations) {
        return Map.of("document", "circuit-1", "version", circuit.version().value(),
                "operationId", "machine-" + nextOperation++, "taskId", taskId, "operations", operations);
    }

    private Tool tool(String name) {
        return tools.stream().filter(tool -> tool.name().equals(name)).findFirst().orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> call(String name, Map<String, Object> arguments) {
        McpSchema.CallToolResult result = runner.call(tool(name), arguments);
        assertThat(result.isError()).as("%s answered %s", name, result.content()).isNotEqualTo(Boolean.TRUE);
        JsonSchemaValidator.ValidationResponse validation = VALIDATOR.validate(tool(name).outputSchema(),
                result.structuredContent());
        assertThat(validation.valid()).as("%s output: %s", name, validation.errorMessage()).isTrue();
        return (Map<String, Object>) result.structuredContent();
    }
}
