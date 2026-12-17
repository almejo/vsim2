package cl.almejo.vsim.mcp.tools;

import cl.almejo.vsim.automation.AutomationApi;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the tools cost the AI (the user's «fewer tokens», 2026-10-22). The part of each tool a model reads (name,
 * description with its example, input schema) and a typical {@code vsim_edit} answer stay within a budget: the sizes
 * measured after the IA.3 fix round plus about 10 %, so a change that bloats them shows here. ≈ tokens = characters /
 * 4. Before the fix round: 49,084 characters for the 31 tools, 14,782 for {@code vsim_edit}, 1,157 for the answer.
 */
class ToolBudgetTest {

    /**
     * 40,961 characters after the fix round; 45,535 with the 32nd tool (vsim_read_memory) and SetMemoryContents, so the
     * budget is 45,600; 45,671 with the gates (the NAND example places «and» with negate, the catalogue hint on
     * «inputs»), so 45,700; 45,764 with set_inputs saying a switch keeps its value, so 45,800 (still enough when it
     * says instead that the values are the simulation's only); about 45,850 with vsim_step's NEXT_CLOCK_CYCLE and
     * clockEdge, so 45,900; 46,116 with the presets listed in vsim_edit (generated, about 216), so 46,150; 47,326 with
     * the two Terminal tools (vsim_read_terminal and vsim_type_text, about 590 each), so 47,350; 47,371 with
     * SetParameters saying wires follow pins that move, so 47,375; 47,412 with the SHOW_SHEETS editor setting, so
     * 47,425; 47,535 with TidyWires' separateOverlaps (about 110), so 47,540; 47,645 with TidyWires' alignColumns and
     * straighten (about 105), so 47,650; with the places (vsim_list_places, vsim_open_place and `place` on six tools,
     * about 2,600) and every Problemas kind (pestanas), so 50,300; 50,504 with vsim_export's window scope, so 50,525;
     * 50,658 with CreateComponent's keepInside (about 130), so 50,675; 56,401 with the state machine tools
     * (vsim_read_machine about 970, vsim_edit_machine about 5,300: its edit envelope and seven operations, hito 7), so
     * 56,425; 58,196 with vsim_run_machine_test (about 1,000) and the Convert operation of vsim_edit_machine (about
     * 800), so 58,225.; 58,246 with vsim_run_machine_test saying a compared component's differences also fail, so
     * 58,250; 58,574 with `mirrored` on PlacePart and PlaceInstance (about 330), so 58,600; 59,088 with the history of
     * volver atrás (vsim_simulation's history and status, vsim_step's PREVIOUS_* kinds, the history in the receipt
     * schema; about 515), so 59,100; 60,203 with the wire-change kinds of vsim_step (its
     * pin and `place`, the receipt's wireChange; about 1,115), so 60,225.
     */
    private static final int ALL_TOOLS_BUDGET = 60_225;
    /**
     * 10,371 characters after the fix round; 12,244 with SetComponentShape (the shape editor, about 1,000); 13,474 with
     * the sticky notes (AddStickyNote, SetStickyItem and their rule, about 1,240); 13,425 with those descriptions
     * shortened; the budget is 13,470; 13,959 with SetMemoryContents (about 530), so the budget is 14,000; 14,037 with
     * the NAND example as «and» + negate, so 14,050; 14,266 with the presets list, so 14,300; 14,416 with TidyWires'
     * separateOverlaps, so 14,420; 14,525 with its alignColumns and straighten, so 14,530; plus the `place` input
     * (pestanas, about 281), so 14,850; 14,943 with CreateComponent's keepInside, so 14,950; 15,271 with `mirrored` on
     * PlacePart and PlaceInstance, so 15,300.
     */
    private static final int EDIT_BUDGET = 15_300;
    /** The answer to four parts and three Connects: 590 characters after the fix round. */
    private static final int TYPICAL_EDIT_ANSWER_BUDGET = 650;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ToolTestHost host = new ToolTestHost();
    private final AutomationApi api = new AutomationApi(host);
    private final List<McpSchema.Tool> tools = VsimTools.specifications(api, new JacksonMcpJsonMapper(objectMapper))
            .stream().map(McpServerFeatures.SyncToolSpecification::tool).toList();

    @Test
    void theToolDefinitionsStayWithinTheirBudget() {
        int total = 0;
        for (McpSchema.Tool tool : tools) {
            total += modelVisible(tool);
        }

        assertThat(total).as("the 39 tools as a model reads them").isLessThanOrEqualTo(ALL_TOOLS_BUDGET);
        assertThat(modelVisible(tool("vsim_edit"))).as("vsim_edit").isLessThanOrEqualTo(EDIT_BUDGET);
    }

    @Test
    void aTypicalEditAnswerStaysWithinItsBudget() {
        host.open("circuit-1");
        ToolRunner runner = new ToolRunner(new JacksonMcpJsonMapper(objectMapper),
                McpJsonDefaults.getSchemaValidator());
        List<Tool> definitions = VsimTools.tools(api);
        Tool beginTask = definitions.stream().filter(tool -> tool.name().equals("vsim_begin_task")).findFirst()
                .orElseThrow();
        Tool edit = definitions.stream().filter(tool -> tool.name().equals("vsim_edit")).findFirst().orElseThrow();
        Map<?, ?> task = (Map<?, ?>) runner.call(beginTask, Map.of("document", "circuit-1", "title", "AND",
                "stages", List.of(Map.of("title", "Compuerta")))).structuredContent();
        String taskId = (String) task.get("taskId");

        McpSchema.CallToolResult answer = runner.call(edit, Map.of("document", "circuit-1", "version", 0,
                "operationId", "and-1", "taskId", taskId, "operations", List.of(
                        Map.of("op", "PlacePart", "alias", "a", "typeId", "switch", "x", 0, "y", 0, "label", "A"),
                        Map.of("op", "PlacePart", "alias", "b", "typeId", "switch", "x", 0, "y", 8, "label", "B"),
                        Map.of("op", "PlacePart", "alias", "and", "typeId", "and", "x", 12, "y", 2),
                        Map.of("op", "PlacePart", "alias", "y", "typeId", "led", "x", 24, "y", 3, "label", "Y"),
                        Map.of("op", "Connect", "from", Map.of("target", "new:a", "pinName", "out"),
                                "to", Map.of("target", "new:and", "pinName", "in0")),
                        Map.of("op", "Connect", "from", Map.of("target", "new:b", "pinName", "out"),
                                "to", Map.of("target", "new:and", "pinName", "in1")),
                        Map.of("op", "Connect", "from", Map.of("target", "new:and", "pinName", "out"),
                                "to", Map.of("target", "new:y", "pinName", "in")))));

        assertThat(answer.isError()).as("%s", answer.content()).isFalse();
        String text = ((McpSchema.TextContent) answer.content().getFirst()).text();
        System.out.println("Typical vsim_edit answer: " + text.length() + " characters: " + text);
        assertThat(text.length()).isLessThanOrEqualTo(TYPICAL_EDIT_ANSWER_BUDGET);
    }

    private McpSchema.Tool tool(String name) {
        return tools.stream().filter(tool -> tool.name().equals(name)).findFirst().orElseThrow();
    }

    private int modelVisible(McpSchema.Tool tool) {
        return tool.name().length() + tool.description().length() + json(tool.inputSchema()).length();
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
