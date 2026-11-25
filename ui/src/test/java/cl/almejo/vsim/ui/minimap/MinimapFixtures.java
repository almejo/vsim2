package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The five sample circuits of the minimap (spec §5), laid out like the mockup's worlds: size and layout samples with
 * real parts and a few wires, never working circuits (real CPUs come later). The mockup's pixels become grid units
 * dividing by eight, except for the sparse sample, which is in grid units already.
 */
final class MinimapFixtures {

    private static final int GATE_STEP_X = 10;
    private static final int GATE_STEP_Y = 8;
    private static final int GRID_COLUMNS = 16;
    private static final int GRID_ROWS = 15;
    private static final String[] GATE_TYPES = {StandardComponentTypes.AND, StandardComponentTypes.OR,
            StandardComponentTypes.XOR, StandardComponentTypes.BUFFER};

    private MinimapFixtures() {
    }

    /** The file name (without extension) of each sample, with what builds it. */
    static Map<String, Supplier<FixtureCircuit>> builders() {
        Map<String, Supplier<FixtureCircuit>> builders = new LinkedHashMap<>();
        builders.put("cpu-8-bits", MinimapFixtures::cpuEightBits);
        builders.put("alu-por-dentro", MinimapFixtures::aluInside);
        builders.put("semaforo", MinimapFixtures::trafficLight);
        builders.put("cpu-grande", MinimapFixtures::bigCpu);
        builders.put("enorme-casi-vacio", MinimapFixtures::hugeAndAlmostEmpty);
        return builders;
    }

    /** Four titled frames, an ALU with its second input open, a gate in short circuit and a «Prueba:» note. */
    static FixtureCircuit cpuEightBits() {
        FixtureCircuit circuit = new FixtureCircuit("CPU de 8 bits");
        for (int index = 0; index < 8; index++) {
            circuit.switchPart(4, 20 + index * 6, "In" + index);
        }
        Component clock = circuit.part(StandardComponentTypes.CLOCK, 4, 80, Map.of(), "Reloj");
        Component counter = circuit.part(StandardComponentTypes.REGISTER, 27, 17, Map.of(), "PC");
        Component instructions = circuit.part(StandardComponentTypes.ROM, 58, 13, Map.of(), "Memoria de instrucciones");
        Component decoder = circuit.part(StandardComponentTypes.DECODER, 98, 11, Map.of(), "Decodificador");
        Component registers = circuit.part(StandardComponentTypes.REGISTER, 136, 16, Map.of(), "Banco de registros");
        Component alu = circuit.part(StandardComponentTypes.ALU, 176, 27, Map.of(), "ALU");
        Component memory = circuit.part(StandardComponentTypes.RAM, 213, 20, Map.of(), "RAM");
        circuit.part(StandardComponentTypes.TERMINAL, 253, 8, Map.of(), "Terminal");
        Component control = circuit.part(StandardComponentTypes.COUNTER, 100, 72, Map.of(), "Unidad de control");
        Component output = circuit.led(345, 36, "Out");
        circuit.link(clock, 0, counter, 0);
        circuit.link(counter, circuit.lastPin(counter), instructions, 0);
        circuit.link(instructions, circuit.lastPin(instructions), decoder, 0);
        circuit.link(registers, circuit.lastPin(registers), alu, 0);
        circuit.link(alu, circuit.lastPin(alu), memory, 0);
        circuit.link(decoder, circuit.lastPin(decoder), control, 0);
        circuit.link(control, circuit.lastPin(control), registers, 0);
        circuit.link(memory, circuit.lastPin(memory), output, 0);
        for (int index = 0; index < 6; index++) {
            circuit.gate(GATE_TYPES[index % 3], 165 + (index % 3) * 10, 75 + (index / 3) * 9);
        }
        circuit.shortedGate(185, 86);
        circuit.text(255, 70, "Prueba: pon In0=1 y avanza el reloj");
        circuit.frame(22, 6, 104, 46, "Búsqueda y decodificación");
        circuit.frame(130, 9, 114, 54, "Camino de datos");
        circuit.frame(90, 65, 125, 31, "Control");
        circuit.frame(249, 4, 120, 60, "Entrada y salida");
        return circuit;
    }

    /** Fits one screen: two gates in two stages and two outputs (the sample that needs neither arrows nor map). */
    static FixtureCircuit aluInside() {
        FixtureCircuit circuit = new FixtureCircuit("ALU (por dentro)");
        List<Component> inputs = new ArrayList<>();
        for (String label : List.of("A0", "A1", "B0", "B1")) {
            inputs.add(circuit.switchPart(2, 4 + inputs.size() * 6, label));
        }
        Component firstXor = circuit.gate(StandardComponentTypes.XOR, 17, 4);
        Component firstAnd = circuit.gate(StandardComponentTypes.AND, 17, 14);
        Component secondXor = circuit.gate(StandardComponentTypes.XOR, 32, 8);
        Component secondAnd = circuit.gate(StandardComponentTypes.AND, 32, 19);
        Component carryOr = circuit.gate(StandardComponentTypes.OR, 47, 15);
        Component sum = circuit.led(62, 8, "S0");
        Component carry = circuit.led(62, 16, "C");
        circuit.link(inputs.get(0), 0, firstXor, 0);
        circuit.link(inputs.get(1), 0, firstXor, 1);
        circuit.link(inputs.get(2), 0, firstAnd, 0);
        circuit.link(inputs.get(3), 0, firstAnd, 1);
        circuit.link(firstXor, 2, secondXor, 0);
        circuit.link(secondXor, 2, sum, 0);
        circuit.link(firstAnd, 2, carryOr, 0);
        circuit.link(secondAnd, 2, carryOr, 1);
        circuit.link(carryOr, 2, carry, 0);
        circuit.text(2, 0, "ALU (por dentro)");
        return circuit;
    }

    /**
     * The «Semáforo» machine: 8 states spread over a wide diagram, the last one («Falla») with no arrow into it. The
     * circuit around it is small; what does not fit a pane is the diagram.
     */
    static FixtureCircuit trafficLight() {
        FixtureCircuit circuit = new FixtureCircuit("Semáforo");
        String machineId = "semaforo-ancho";
        circuit.define(MachineDefinitions.create(machineId, "Semáforo").withMachine(trafficLightMachine()));
        Component machine = circuit.part(SubcircuitTypes.typeIdOf(machineId), 30, 10, Map.of(), "");
        Component pedestrian = circuit.switchPart(18, 8, "Peatón");
        Component night = circuit.switchPart(18, 14, "Noche");
        Component reset = circuit.switchPart(18, 20, "Reiniciar");
        Component clock = circuit.part(StandardComponentTypes.CLOCK, 18, 26, Map.of(), "Reloj");
        circuit.link(pedestrian, 0, machine, 0);
        circuit.link(night, 0, machine, 1);
        circuit.link(reset, 0, machine, 2);
        circuit.link(clock, 0, machine, 3);
        circuit.link(machine, 4, circuit.led(60, 8, "Rojo"), 0);
        circuit.link(machine, 5, circuit.led(60, 14, "Ámbar"), 0);
        circuit.link(machine, 6, circuit.led(60, 20, "Verde"), 0);
        circuit.text(2, 0, "Semáforo");
        return circuit;
    }

    /** The diagram's states: the mockup's names and spots (in diagram pixels), with the lights each one turns on. */
    static StateMachine trafficLightMachine() {
        List<MachineState> states = List.of(
                state("rojo", "Rojo", 150, 150, "R"), state("rojo-ambar", "Rojo-ámbar", 550, 120, "R", "A"),
                state("verde", "Verde", 950, 160, "V"), state("verde-parpadeo", "Verde parpadeo", 1350, 140, "V"),
                state("ambar", "Ámbar", 1550, 520, "A"), state("peaton", "Peatón", 1050, 620, "R"),
                state("noche", "Noche", 500, 640, "A"), state("falla", "Falla", 1900, 900, "R"));
        List<MachineTransition> transitions = List.of(
                arrow("t1", "rojo", "rojo-ambar", "N'"), arrow("t2", "rojo-ambar", "verde", ""),
                arrow("t3", "verde", "verde-parpadeo", "P'"), arrow("t4", "verde-parpadeo", "ambar", ""),
                arrow("t5", "ambar", "rojo", ""), arrow("t6", "verde", "peaton", "P"),
                arrow("t7", "peaton", "rojo", ""), arrow("t8", "noche", "rojo", "N'"),
                arrow("t9", "rojo", "noche", "N"));
        return new StateMachine(states, transitions, Optional.of("rojo"), List.of("P", "N"), List.of("R", "A", "V"),
                false, false, StateMachine.EDGE_FALLING, List.of());
    }

    private static MachineState state(String id, String name, int x, int y, String... lights) {
        return new MachineState(id, name, new DiagramPoint(x, y),
                Arrays.stream(lights).map(light -> new OutputAssignment(light, true)).toList());
    }

    private static MachineTransition arrow(String id, String from, String to, String condition) {
        return new MachineTransition(id, from, to, condition, List.of());
    }

    /**
     * «CPU grande»: six titled frames of 15 rows by 16 gates (1 440 parts), half of the neighbours wired, and two
     * gates in short circuit. The mockup's dense tab, without naming anything else.
     */
    static FixtureCircuit bigCpu() {
        FixtureCircuit circuit = new FixtureCircuit("CPU grande");
        String[] titles = {"Búsqueda (PC, memoria de instrucciones)", "Decodificador e inmediatos",
                "Banco de registros", "ALU y multiplicador", "Memoria de datos", "Control y saltos"};
        int frameWidth = GRID_COLUMNS * GATE_STEP_X + 12;
        int frameHeight = GRID_ROWS * GATE_STEP_Y + 20;
        for (int index = 0; index < titles.length; index++) {
            int frameLeft = (index % 3) * (frameWidth + 30);
            int frameTop = (index / 3) * (frameHeight + 30);
            circuit.frame(frameLeft, frameTop, frameWidth, frameHeight, titles[index]);
            fillWithGates(circuit, frameLeft + 4, frameTop + 8);
        }
        circuit.shortedGate(frameWidth + 40, frameHeight - 10);
        circuit.shortedGate(2 * (frameWidth + 30) + 20, frameHeight + 40 + GRID_ROWS * GATE_STEP_Y);
        return circuit;
    }

    private static void fillWithGates(FixtureCircuit circuit, int left, int top) {
        Component[][] gates = new Component[GRID_ROWS][GRID_COLUMNS];
        for (int row = 0; row < GRID_ROWS; row++) {
            for (int column = 0; column < GRID_COLUMNS; column++) {
                gates[row][column] = circuit.gate(GATE_TYPES[(row + column) % GATE_TYPES.length],
                        left + column * GATE_STEP_X, top + row * GATE_STEP_Y);
            }
        }
        for (int row = 0; row < GRID_ROWS; row++) {
            for (int column = 0; column + 1 < GRID_COLUMNS; column += 2) {
                circuit.link(gates[row][column], circuit.lastPin(gates[row][column]), gates[row][column + 1], 0);
            }
        }
    }

    /** 35 parts over 30 000 by 20 000 grid units, a problem in the farthest corner and one forgotten note. */
    static FixtureCircuit hugeAndAlmostEmpty() {
        FixtureCircuit circuit = new FixtureCircuit("Enorme y casi vacío");
        List<Component> inputs = new ArrayList<>();
        for (String label : List.of("A", "B", "C", "D", "E", "F")) {
            inputs.add(circuit.switchPart((inputs.size() % 3) * 12, (inputs.size() / 3) * 8, label));
        }
        List<Component> middle = new ArrayList<>();
        for (int index = 0; index < 9; index++) {
            middle.add(circuit.gate(GATE_TYPES[index % 3], 14000 + (index % 3) * 10, 9000 + (index / 3) * 8));
        }
        circuit.part(StandardComponentTypes.COUNTER, 14400, 8800, Map.of(), "Contador");
        for (int index = 0; index < 5; index++) {
            circuit.led(14500 + index * 6, 9100, "L" + index);
        }
        List<Component> outputs = new ArrayList<>();
        for (int index = 0; index < 6; index++) {
            outputs.add(circuit.led(28600 + (index % 3) * 6, 600 + (index / 3) * 6, "S" + index));
        }
        for (int index = 0; index < 3; index++) {
            circuit.gate(GATE_TYPES[index], 6000 + index * 10, 15500);
        }
        circuit.part(StandardComponentTypes.RAM, 22000, 14000, Map.of(), "RAM");
        circuit.gate(StandardComponentTypes.AND, 21000, 4200);
        circuit.shortedGate(29400, 19400);
        circuit.text(1500, 18800, "Nota olvidada en una esquina");
        for (int index = 0; index < 6; index++) {
            circuit.link(inputs.get(index), 0, middle.get(index), 0);
        }
        circuit.link(middle.get(8), 2, outputs.get(0), 0);
        circuit.link(middle.get(0), 2, middle.get(6), 0);
        GridPoint far = new GridPoint(22100, 8920);
        circuit.route(new GridPoint(14090, 9150), new GridPoint(14090, 15515), new GridPoint(6000, 15515));
        circuit.route(new GridPoint(14620, 8920), far, new GridPoint(22100, 14000));
        return circuit;
    }
}
