package cl.almejo.vsim.mcp.tools;

import cl.almejo.vsim.automation.AutomationApi;
import cl.almejo.vsim.automation.edit.EditOperation;
import cl.almejo.vsim.automation.edit.MachineChange;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * State machines (spec 2026-11-14 §2.5, hito 7): read one whole, and edit its diagram with {@code vsim_edit_machine},
 * an edit call like {@code vsim_edit} (one undo step, all or nothing, validate-only, paced by «Presentar») whose
 * operations are the machine's.
 */
final class MachineTools {

    static final String READ_MACHINE = "vsim_read_machine";
    static final String EDIT_MACHINE = "vsim_edit_machine";

    private MachineTools() {
    }

    static List<Tool> tools(AutomationApi api) {
        return List.of(readMachine(api), editMachine(api));
    }

    private static Map<String, Object> name() {
        return Schema.nonEmptyString("");
    }

    private static Map<String, Object> outputs() {
        return Schema.mapOf("", Schema.integer("", 0, 1));
    }

    private static Schema.ObjectSchema change(String kind, String description) {
        return EditTools.operation(kind, description).property("machine", name());
    }

    private static Map<String, Object> operations() {
        List<Map<String, Object>> kinds = List.of(
                EditTools.operation("CreateMachine", "A machine (one initial state S0) and its piece at (x, y)")
                        .property("alias", EditTools.alias())
                        .property("name", name())
                        .property("x", Schema.integer(""))
                        .property("y", Schema.integer(""))
                        .required("name", "x", "y").build(),
                change("AddState", "Centre (x, y) in diagram units (radius 40: about 200 between centres)")
                        .property("alias", EditTools.alias())
                        .property("name", name())
                        .property("x", Schema.integer(""))
                        .property("y", Schema.integer(""))
                        .property("outputs", outputs())
                        .property("initial", Schema.bool(""))
                        .required("machine", "name", "x", "y").build(),
                change("SetState", "Changes what it gives; outputs replaces them all")
                        .property("state", name())
                        .property("name", name())
                        .property("x", Schema.integer(""))
                        .property("y", Schema.integer(""))
                        .property("outputs", outputs())
                        .property("initial", Schema.bool(""))
                        .required("machine", "state").build(),
                change("AddArrow", "From the same state: a loop. No condition: otherwise")
                        .property("alias", EditTools.alias())
                        .property("from", name())
                        .property("to", name())
                        .property("condition", Schema.string(""))
                        .property("outputs", outputs())
                        .required("machine", "from", "to").build(),
                change("SetArrow", "").property("arrow", name()).property("condition", Schema.string(""))
                        .property("outputs", outputs()).required("machine", "arrow").build(),
                change("Delete", "One state (with its arrows), arrow or saved test").property("state", name())
                        .property("arrow", name()).property("test", name()).required("machine").build(),
                change("SetTest", "Adds or replaces the saved test of that name; per pin one character per "
                        + "column: inputs and reset 0/1, expected 0/1/- (outputs just before each clock edge)")
                        .property("name", name())
                        .property("inputs", Schema.mapOf("", Schema.string("")))
                        .property("expected", Schema.mapOf("", Schema.string("")))
                        .property("reset", Schema.string(""))
                        .required("machine", "name").build());
        return Schema.array("In order on a copy, all or nothing. machine: its name, id or new:<alias>; a state: "
                + "its name, id or new:<alias>; an arrow: its id (t1) or new:<alias>; outputs: name → 0 or 1",
                Schema.oneOf("", kinds), 1, EditTools.MAXIMUM_OPERATIONS);
    }

    private static Tool editMachine(AutomationApi api) {
        return new Tool(EDIT_MACHINE, "Edit a state machine",
                "Creates a state machine and changes its diagram, as the user does in its tab: an edit call like "
                        + "vsim_edit (version, operationId, task step, one undo step, all or nothing, validateOnly, "
                        + "«Presentar»: one state or arrow per step). A name a condition reads becomes an input pin, "
                        + "a name given a value an output pin; the pieces and their wires follow. Conditions: x' "
                        + "not, a·b or a b and, a + b or, ^ xor. Refused (NOT_ALLOWED) while the user tests the "
                        + "machine; never touch their test. The receipt warns of the machine's errors.",
                EditTools.editInput(operations()).build(),
                EditTools.receiptSchema(),
                Tool.Hints.MAY_REMOVE_IDEMPOTENT,
                List.of(Map.of("document", "circuit-1", "version", 0, "operationId", "detector-1",
                        "taskId", "task-1", "stage", "Máquina", "step", "Creo la máquina", "operations", List.of(
                                Map.of("op", "CreateMachine", "alias", "m", "name", "Detector", "x", 10, "y", 10),
                                Map.of("op", "AddState", "machine", "new:m", "alias", "s1", "name", "S1",
                                        "x", 200, "y", 0, "outputs", Map.of("Z", 1)),
                                Map.of("op", "AddArrow", "machine", "new:m", "from", "S0", "to", "new:s1",
                                        "condition", "x"),
                                Map.of("op", "AddArrow", "machine", "new:m", "from", "new:s1", "to", "S0",
                                        "condition", "x'")))),
                arguments -> EditTools.editCall(api, arguments, MachineTools::operationOf));
    }

    private static EditOperation operationOf(Arguments operation) {
        String kind = operation.string("op");
        if (kind.equals("CreateMachine")) {
            return new EditOperation.CreateMachine(operation.optionalString("alias"), operation.string("name"),
                    operation.integer("x"), operation.integer("y"));
        }
        return new EditOperation.EditMachine(operation.string("machine"), changeOf(kind, operation));
    }

    private static MachineChange changeOf(String kind, Arguments operation) {
        return switch (kind) {
            case "AddState" -> new MachineChange.AddState(operation.optionalString("alias"),
                    operation.string("name"), operation.integer("x"), operation.integer("y"),
                    operation.bitMap("outputs"), operation.bool("initial", false));
            case "SetState" -> new MachineChange.SetState(operation.string("state"), operation.optionalString("name"),
                    optionalInteger(operation, "x"), optionalInteger(operation, "y"),
                    optionalOutputs(operation), operation.bool("initial", false));
            case "AddArrow" -> new MachineChange.AddArrow(operation.optionalString("alias"),
                    operation.string("from"), operation.string("to"), operation.string("condition", ""),
                    operation.bitMap("outputs"));
            case "SetArrow" -> new MachineChange.SetArrow(operation.string("arrow"),
                    operation.has("condition") ? Optional.of(operation.string("condition")) : Optional.empty(),
                    optionalOutputs(operation));
            case "Delete" -> deletion(operation);
            case "SetTest" -> new MachineChange.SetTest(operation.string("name"), operation.stringMap("inputs"),
                    operation.stringMap("expected"), operation.optionalString("reset"));
            default -> throw operation.invalid("op", "is not a machine operation VSim knows: " + kind);
        };
    }

    /** {@code Delete} names exactly one state, arrow or test. */
    private static MachineChange deletion(Arguments operation) {
        int named = (operation.has("state") ? 1 : 0) + (operation.has("arrow") ? 1 : 0)
                + (operation.has("test") ? 1 : 0);
        if (named != 1) {
            throw operation.invalid("state", "Delete names exactly one of state, arrow and test");
        }
        if (operation.has("state")) {
            return new MachineChange.DeleteState(operation.string("state"));
        }
        return operation.has("arrow") ? new MachineChange.DeleteArrow(operation.string("arrow"))
                : new MachineChange.DeleteTest(operation.string("test"));
    }

    private static OptionalInt optionalInteger(Arguments operation, String name) {
        return operation.has(name) ? OptionalInt.of(operation.integer(name)) : OptionalInt.empty();
    }

    private static Optional<Map<String, Boolean>> optionalOutputs(Arguments operation) {
        return operation.has("outputs") ? Optional.of(operation.bitMap("outputs")) : Optional.empty();
    }

    private static Tool readMachine(AutomationApi api) {
        return new Tool(READ_MACHINE, "Read a state machine",
                "A state machine of the circuit whole: kind, edge, pins (besides CLK and RST), the initial state, "
                        + "states (id, name, centre, Moore outputs), arrows (id, from, to, condition, Mealy "
                        + "outputs), saved tests with their verdict, problems, its pieces, and underTest (the user "
                        + "is testing it: no edits until they leave)." + Common.DATA_NOTE,
                Schema.object("")
                        .property("document", Common.document())
                        .property("machine", Schema.nonEmptyString("Its name or id"))
                        .required("document", "machine").build(),
                Schema.result("The machine")
                        .property("id", Schema.string(""))
                        .property("name", Schema.string(""))
                        .property("kind", Schema.string("MOORE, MEALY, MIXED or NONE"))
                        .property("states", Schema.array("", Schema.anyObject()))
                        .property("arrows", Schema.array("", Schema.anyObject()))
                        .property("tests", Schema.array("", Schema.anyObject()))
                        .property("problems", Schema.array("", Schema.anyObject()))
                        .property("underTest", Schema.bool(""))
                        .required("id", "name", "states", "arrows").build(),
                Tool.Hints.READS,
                List.of(Map.of("document", "circuit-1", "machine", "Detector")),
                arguments -> Tool.Output.of(api.readMachine(arguments.document(), arguments.string("machine"))));
    }
}
