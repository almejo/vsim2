package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.StickyText;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.LoopSide;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.core.machine.MachineNote;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTests;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CLOCK;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.LED;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.SWITCH;

/**
 * The state machine examples that show the two sides of the conversion's «Máquinas grandes» rule: «Portón» (four
 * states and three inputs: 2 + 3 = 5 variables, so «Convertir a circuito…» draws each Karnaugh map in two halves) and
 * «Cerradura» (five states and three inputs: 3 + 3 = 6 variables, so it shows the explained equations without maps).
 * Both are Moore machines with their saved tests. Inputs, reset and clock sit on the left, wired in a staircase so no
 * cable crosses another; the outputs go to LEDs on the right. Machine piece at (30, 20), the pins every 2 units.
 */
public final class BigMachineExamples {

    private static final int SOURCE_X = 18;
    private static final int STAIRCASE_FIRST_X = 28;
    private static final int STAIRCASE_FIRST_ROW = 4;
    private static final int ROW_STEP = 6;
    private static final int PIN_FIRST_ROW = 22;
    private static final int MACHINE_TOP = 20;
    private static final int LED_X = 54;

    private BigMachineExamples() {
    }

    /**
     * Portón: a garage door. «Orden» opens it, «Tope» says it reached the end, «Auto» (something under the door)
     * keeps it from closing. Outputs: «Sube» and «Baja», the motor.
     */
    static CircuitBuilder porton() {
        CircuitBuilder builder = new CircuitBuilder("Portón");
        Component machine = place(builder, "porton", "Portón", portonMachine(), 7);
        wireInputs(builder, machine, List.of("Orden", "Auto", "Tope"));
        led(builder, machine, 5, "Sube", "green", 20, 46);
        led(builder, machine, 6, "Baja", "red", 30, 48);

        builder.text(2, 0, "Portón");
        builder.text(2, 37,
                "Prueba: pulsa «Orden» (pon la tecla en 1 y bájala) y mira el motor con cada bajada del reloj");
        builder.document().add(new StickyNote(builder.document().newStickyNoteId(), new GridPoint(2, 40), 66, 19,
                StickyColor.YELLOW, new StickyText("""
                        Qué probar
                        1. Pon «Orden» en 1 hasta una bajada del reloj: el portón empieza a subir («Sube»). Con «Tope» \
                        en 1 llega arriba y se detiene.
                        2. Otra «Orden» lo baja («Baja»), pero con «Auto» en 1 (algo bajo el portón) no empieza a \
                        bajar: «Orden Auto'» es «Orden y no Auto».
                        3. Doble clic en la máquina; con «Lógica ▸ Convertir a circuito…» son 5 variables (2 bits de \
                        estado y 3 entradas): cada mapa de Karnaugh se dibuja en dos mitades.
                        4. Con «Probar…» arriba ves sus dos pruebas, todas ✓."""),
                false));
        return builder;
    }

    private static StateMachine portonMachine() {
        // in a row: a long label sits beside a sloping or upright arrow, so the arrows that carry one run level
        List<MachineState> states = List.of(
                new MachineState("cerrado", "Cerrado", new DiagramPoint(0, 0), List.of()),
                new MachineState("subiendo", "Subiendo", new DiagramPoint(260, 0),
                        List.of(new OutputAssignment("Sube", true))),
                new MachineState("abierto", "Abierto", new DiagramPoint(520, 0), List.of()),
                new MachineState("bajando", "Bajando", new DiagramPoint(780, 0),
                        List.of(new OutputAssignment("Baja", true))));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "cerrado", "subiendo", "Orden", List.of()),
                new MachineTransition("t2", "cerrado", "cerrado", "", List.of(), Optional.of(LoopSide.TOP)),
                new MachineTransition("t3", "subiendo", "abierto", "Tope", List.of()),
                new MachineTransition("t4", "subiendo", "subiendo", "", List.of(), Optional.of(LoopSide.TOP)),
                new MachineTransition("t5", "abierto", "bajando", "Orden Auto'", List.of()),
                new MachineTransition("t6", "abierto", "abierto", "", List.of(), Optional.of(LoopSide.TOP)),
                new MachineTransition("t7", "bajando", "bajando", "Tope'", List.of(), Optional.of(LoopSide.TOP)),
                new MachineTransition("t8", "bajando", "cerrado", "", List.of()));
        List<String> inputs = List.of("Orden", "Auto", "Tope");
        // each column: the inputs that are 1 and what the motor shows (the state before that column's edge)
        MachineTest cycle = columns("p1", "Abrir y cerrar", inputs, List.of("Sube", "Baja"), new String[][]{
                {"Orden"}, {}, {"Tope"}, {}, {"Orden"}, {"Tope"}, {}},
                        new int[][]{{0, 0}, {1, 0}, {1, 0}, {0, 0}, {0, 0}, {0, 1}, {0, 0}});
        MachineTest safety = columns("p2", "Un auto impide cerrar", inputs, List.of("Sube", "Baja"),
                new String[][]{{"Orden"}, {"Tope"}, {"Orden", "Auto"}, {"Orden"}, {}},
                new int[][]{{0, 0}, {1, 0}, {0, 0}, {0, 0}, {0, 1}});
        MachineNote note = new MachineNote("n1", new DiagramPoint(260, 260), 330, 90, StickyColor.YELLOW,
                "Moore: «Sube» y «Baja» dependen del estado. "
                        + "«Orden Auto'» quiere decir «Orden y no Auto»: con algo bajo el portón (Auto en 1) la orden "
                        + "de bajar no hace nada.");
        return new StateMachine(states, transitions, Optional.of("cerrado"), inputs, List.of("Sube", "Baja"), false,
                false, StateMachine.EDGE_FALLING, List.of(cycle, safety)).withNotes(List.of(note));
    }

    /**
     * Cerradura: a combination lock with three buttons, code A B C A. A wrong button, or one that comes too soon,
     * starts over; with the lock open, C closes it. Output: «Abre», the lock's LED.
     */
    static CircuitBuilder cerradura() {
        CircuitBuilder builder = new CircuitBuilder("Cerradura");
        Component machine = place(builder, "cerradura", "Cerradura", cerraduraMachine(), 6);
        wireInputs(builder, machine, List.of("A", "B", "C"));
        led(builder, machine, 5, "Abre", "green", 22, 46);

        builder.text(2, 0, "Cerradura");
        builder.text(2, 37, "Prueba: la clave es A, B, C, A: un botón por cada bajada del reloj y «Abre» se enciende");
        builder.document().add(new StickyNote(builder.document().newStickyNoteId(), new GridPoint(2, 40), 66, 22,
                StickyColor.YELLOW, new StickyText("""
                        Qué probar
                        1. Pon un botón en 1 (A, B, C) y déjalo hasta la siguiente bajada del reloj: la máquina avanza \
                        si es el que toca; si no (otro botón, dos a la vez o ninguno), vuelve a empezar.
                        2. Con A, B, C, A seguidos se enciende «Abre»; con «C» se cierra de nuevo.
                        3. Doble clic en la máquina; con «Lógica ▸ Convertir a circuito…» son 6 variables (3 bits de \
                        estado y 3 entradas): sin mapas, solo las ecuaciones explicadas. Con «Un flip-flop por estado» \
                        son 8.
                        4. Con «Probar…» arriba ves sus dos pruebas, todas ✓."""),
                false));
        return builder;
    }

    private static StateMachine cerraduraMachine() {
        // in a row, for the same reason as the Portón; the arrows that go back to the start say nothing (otherwise)
        List<MachineState> states = List.of(
                new MachineState("cerrada", "Cerrada", new DiagramPoint(0, 0), List.of()),
                new MachineState("uno", "A", new DiagramPoint(240, 0), List.of()),
                new MachineState("dos", "A B", new DiagramPoint(480, 0), List.of()),
                new MachineState("tres", "A B C", new DiagramPoint(720, 0), List.of()),
                new MachineState("abierta", "Abierta", new DiagramPoint(960, 0),
                        List.of(new OutputAssignment("Abre", true))));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "cerrada", "uno", "A B' C'", List.of()),
                new MachineTransition("t2", "cerrada", "cerrada", "", List.of(), Optional.of(LoopSide.TOP)),
                new MachineTransition("t3", "uno", "dos", "A' B C'", List.of()),
                new MachineTransition("t4", "uno", "cerrada", "", List.of()),
                new MachineTransition("t5", "dos", "tres", "A' B' C", List.of()),
                new MachineTransition("t6", "dos", "cerrada", "", List.of()),
                new MachineTransition("t7", "tres", "abierta", "A B' C'", List.of()),
                new MachineTransition("t8", "tres", "cerrada", "", List.of()),
                new MachineTransition("t9", "abierta", "abierta", "C'", List.of(), Optional.of(LoopSide.TOP)),
                new MachineTransition("t10", "abierta", "cerrada", "", List.of()));
        List<String> inputs = List.of("A", "B", "C");
        MachineTest opens = columns("p1", "Abre con A B C A", inputs, List.of("Abre"), new String[][]{
                {"A"}, {"B"}, {"C"}, {"A"}, {"A"}, {"C"}, {}},
                new int[][]{{0}, {0}, {0}, {0}, {1}, {1}, {0}});
        MachineTest wrong = columns("p2", "Un botón equivocado empieza de nuevo", inputs, List.of("Abre"),
                new String[][]{{"A"}, {"B"}, {"A"}, {"B"}, {}},
                new int[][]{{0}, {0}, {0}, {0}, {0}});
        MachineNote note = new MachineNote("n1", new DiagramPoint(240, 220), 420, 90, StickyColor.YELLOW,
                "Cada estado recuerda cuántos botones del código van bien. En cada bajada del reloj solo vale el botón "
                        + "que toca, y solo ese: cualquier otra cosa, o ninguno, manda a «Cerrada».");
        return new StateMachine(states, transitions, Optional.of("cerrada"), inputs, List.of("Abre"), false, false,
                StateMachine.EDGE_FALLING, List.of(opens, wrong)).withNotes(List.of(note));
    }

    /** The machine piece placed at the usual place, with its definition. */
    private static Component place(CircuitBuilder builder, String id, String name, StateMachine machine, int pins) {
        builder.define(MachineDefinitions.create(id, name).withMachine(machine));
        return builder.placeByBox(SubcircuitTypes.typeIdOf(id), StateMachineExamples.MACHINE_LEFT,
                MACHINE_TOP, Rotation.R0, Map.of(), "");
    }

    /**
     * The three inputs (switches), the reset and the clock on the left, in the order of the machine's pins (inputs,
     * RST, CLK). Source {@code n} sits at row 4 + 6n and goes down a column of its own, one further left for each
     * next one, to its pin at row 22 + 2n: the cables never cross.
     */
    private static void wireInputs(CircuitBuilder builder, Component machine, List<String> inputs) {
        List<String> labels = new ArrayList<>(inputs);
        labels.add("Reiniciar");
        labels.add("Reloj");
        for (int index = 0; index < labels.size(); index++) {
            int sourceRow = STAIRCASE_FIRST_ROW + ROW_STEP * index;
            int pinRow = PIN_FIRST_ROW + 2 * index;
            int column = STAIRCASE_FIRST_X - 2 * index;
            boolean clock = index == labels.size() - 1;
            Component source = clock
                    ? builder.placeByPin(CLOCK, new GridPoint(SOURCE_X, sourceRow), 0, Rotation.R0,
                            StateMachineExamples.SLOW_CLOCK, labels.get(index))
                    : builder.placeByPin(SWITCH, new GridPoint(SOURCE_X, sourceRow), 0, Rotation.R0,
                            StateMachineExamples.OFF, labels.get(index));
            if (sourceRow == pinRow) {
                builder.route(new GridPoint(SOURCE_X, sourceRow),
                        new GridPoint(StateMachineExamples.MACHINE_LEFT, pinRow));
            } else {
                builder.route(new GridPoint(SOURCE_X, sourceRow), new GridPoint(column, sourceRow),
                        new GridPoint(column, pinRow), new GridPoint(StateMachineExamples.MACHINE_LEFT, pinRow));
            }
            builder.link(source, 0, machine, index);
        }
    }

    /** An LED on the right fed by output pin {@code pinIndex}, which leaves at row 22 + 2 (pinIndex - first output). */
    private static void led(CircuitBuilder builder, Component machine, int pinIndex, String label, String color,
                            int ledRow, int bendX) {
        int pinRow = PIN_FIRST_ROW + 2 * (pinIndex - 5);
        Component led = builder.placeByPin(LED, new GridPoint(LED_X, ledRow), 0, Rotation.R0,
                Map.of("color", color), label);
        if (pinRow == ledRow) {
            builder.route(new GridPoint(StateMachineExamples.OUTPUT_X, pinRow), new GridPoint(LED_X, ledRow));
        } else {
            builder.route(new GridPoint(StateMachineExamples.OUTPUT_X, pinRow), new GridPoint(bendX, pinRow),
                    new GridPoint(bendX, ledRow), new GridPoint(LED_X, ledRow));
        }
        builder.link(machine, pinIndex, led, 0);
    }

    /**
     * A saved test: per column, the inputs that are 1 ({@code pressed}, the rest are 0) and what each output is
     * expected to be ({@code expected}, 1 or 0, in the order of {@code outputs}).
     */
    private static MachineTest columns(String id, String name, List<String> inputs, List<String> outputs,
                                       String[][] pressed, int[][] expected) {
        MachineTest test = MachineTest.empty(id, name, pressed.length);
        for (int column = 0; column < pressed.length; column++) {
            for (String input : pressed[column]) {
                test = MachineTests.withInput(test, column, input, true);
            }
            for (int output = 0; output < outputs.size(); output++) {
                test = MachineTests.withExpected(test, column, outputs.get(output),
                        expected[column][output] == 1 ? LogicValue.ONE : LogicValue.ZERO);
            }
        }
        return test;
    }
}
