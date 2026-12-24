package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyMap;
import cl.almejo.vsim.core.simulation.GameBoyPartProblem;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.value.Value;

import java.util.List;

/**
 * The DMG-CPU chip against the four loose parts: the same cartridge in both consoles ({@link GameBoyConsoleRig}), the
 * same buttons and resets, and after every machine cycle everything compared (spec 2026-12-23-dmg-cpu §7): the four
 * machines' whole states, the pins, the sound frames, the problems, where the program is, the cartridge and the work
 * RAM. The first difference throws an {@link AssertionError} with the edge, the field and both values.
 *
 * <p>The loose parts are the reference. The pins that may differ, by the rule of spec §3: RD and WR are 1 only for the
 * cartridge's and the work RAM's addresses; RD is 1 while a DMA copies from them (the loose bus has RD in Z then); a
 * loose DO or WR in Z (the DMA has the bus) is a 0 of the chip; and A is not compared in the one cycle in which the bus
 * changes hands, when the loose A is in Z.
 *
 * <p>One difference is known and is not hidden here: a DMA from the cartridge. The chip reads it with RD = 1; on the
 * loose bus RD is in Z, so the cartridge does not answer and the OAM gets FF. A program that does one fails at its
 * first byte.
 *
 * <p>For any image: {@code DmgCpuComparison.of(bytes).run(1_000_000)}, with {@link #press} and {@link #reset} between
 * runs.
 */
public final class DmgCpuComparison {

    /** The memories are compared whole every so many edges, and at the end of each run. */
    private static final int EDGES_PER_MEMORY_CHECK = 4096;
    private static final int[] NO_FRAMES = {};

    private final GameBoyConsoleRig loose;
    private final GameBoyConsoleRig chip;
    private long edge;
    private boolean resetting;

    private DmgCpuComparison(byte[] cartridge, String unansweredRead) {
        loose = GameBoyConsoleRig.loose(cartridge, unansweredRead);
        chip = GameBoyConsoleRig.chip(cartridge, unansweredRead);
        compare();
    }

    /** Both consoles with {@code cartridge}, a whole image (any controller), and «Leer FF» as in the example. */
    public static DmgCpuComparison of(byte[] cartridge) {
        return new DmgCpuComparison(cartridge, GameBoyCoreTypes.READ_FF);
    }

    /** The same with «Detener y avisar». */
    public static DmgCpuComparison stoppingAtUnansweredReads(byte[] cartridge) {
        return new DmgCpuComparison(cartridge, GameBoyCoreTypes.STOP_AND_WARN);
    }

    /** Runs {@code edges} machine cycles, comparing after each one. */
    public DmgCpuComparison run(long edges) {
        for (long index = 0; index < edges; index++) {
            edge++;
            loose.edge();
            chip.edge();
            compare();
            if (edge % EDGES_PER_MEMORY_CHECK == 0) {
                compareMemories();
            }
        }
        compareMemories();
        return this;
    }

    /** The gamepad's bus from now on: bit 0 right, left, up, down, A, B, Select, bit 7 Start; 1 = held. */
    public DmgCpuComparison press(int buttons) {
        return set(GameBoyConsoleRig.BUTTONS, Value.of(8, buttons));
    }

    /** RST from now on. */
    public DmgCpuComparison reset(boolean on) {
        return set(GameBoyConsoleRig.RESET, Value.of(on));
    }

    /** Any input of both consoles from now on, {@code CLK} too. */
    DmgCpuComparison set(String input, Value value) {
        if (input.equals(GameBoyConsoleRig.RESET)) {
            resetting = value.equals(Value.ONE);
        }
        loose.set(input, value);
        chip.set(input, value);
        compare();
        return this;
    }

    /** How many edges ran so far. */
    public long edge() {
        return edge;
    }

    GameBoyConsoleRig chip() {
        return chip;
    }

    /** What the chip shows now. */
    DmgCpuState state() {
        return (DmgCpuState) chip.engine().snapshot().componentState(GameBoyConsoleRig.CHIP);
    }

    private void compare() {
        SimulationSnapshot looseNow = loose.engine().snapshot();
        SimulationSnapshot chipNow = chip.engine().snapshot();
        DmgCpuState shown = (DmgCpuState) chipNow.componentState(GameBoyConsoleRig.CHIP);
        check("core", looseNow.componentState(GameBoyConsoleRig.CORE), shown.core());
        check("video", looseNow.componentState(GameBoyConsoleRig.VIDEO), shown.video());
        check("system", looseNow.componentState(GameBoyConsoleRig.SYSTEM), shown.system());
        check("sound", looseNow.componentState(GameBoyConsoleRig.SOUND), shown.sound());
        comparePins();
        check("sound frames", frames(loose, GameBoyConsoleRig.SOUND), frames(chip, GameBoyConsoleRig.CHIP));
        check("instruction progress", loose.engine().instructionProgress(GameBoyConsoleRig.CORE),
                chip.engine().instructionProgress(GameBoyConsoleRig.CHIP));
        check("cartridge", looseNow.componentState(GameBoyConsoleRig.CARTRIDGE),
                chipNow.componentState(GameBoyConsoleRig.CARTRIDGE));
        check("problems", problems(looseNow), problems(chipNow));
    }

    private void comparePins() {
        Value address = loose.net("A");
        boolean copying = loose.net("DMA").equals(Value.ONE) && address.isFullyDefined();
        boolean outside = address.isFullyDefined() && isOutside((int) address.bits());
        if (address.isFullyDefined()) {
            check("A", address, chip.net("A"));
        }
        boolean reading = copying ? !resetting : loose.net("RD").equals(Value.ONE);
        check("RD", Value.of(reading && outside), chip.net("RD"));
        check("WR", Value.of(loose.net("WR").equals(Value.ONE) && outside), chip.net("WR"));
        Value written = loose.net("DO");
        check("DO", written.isFullyHighImpedance() ? Value.of(8, 0) : written, chip.net("DO"));
        for (String pin : List.of("D", "WE", "INI")) {
            check(pin, loose.net(pin), chip.net(pin));
        }
        if (address.isFullyDefined()) {
            check("CS", loose.net("CS"), chip.net("CS"));
        }
    }

    /** Whether the row of {@code address} is a part outside the chip: the cartridge or the work RAM. */
    static boolean isOutside(int address) {
        return GameBoyMap.rowsAt(address).stream().map(GameBoyMap.Row::owner).anyMatch(owner ->
                owner == GameBoyMap.Owner.CARTRIDGE || owner == GameBoyMap.Owner.WORK_RAM);
    }

    private void compareMemories() {
        if (!loose.ram().equals(chip.ram())) {
            for (int address = 0; address <= 0xFFFF; address++) {
                check("work RAM at " + Integer.toHexString(address), loose.ram().word(address),
                        chip.ram().word(address));
            }
        }
    }

    private static int[] frames(GameBoyConsoleRig rig, String part) {
        return rig.engine().takeSound().getOrDefault(part, NO_FRAMES);
    }

    /** The Game Boy parts' problems, without the part they are of: the chip is all of them. */
    private static List<String> problems(SimulationSnapshot snapshot) {
        if (snapshot.problems().isEmpty()) {
            return List.of();
        }
        return snapshot.problems().stream().filter(GameBoyPartProblem.class::isInstance)
                .map(GameBoyPartProblem.class::cast)
                .map(problem -> problem.toString().replaceAll("(netId|componentId)=[^,\\]]*", problem.block().name()))
                .sorted().toList();
    }

    private void check(String field, Object expected, Object actual) {
        StateDifference.between(field, expected, actual).ifPresent(difference -> {
            throw new AssertionError("edge " + edge + ", " + difference + " (" + where() + ")");
        });
    }

    /** Where both programs are, to find the case. */
    private String where() {
        VisibleState.GameBoyCoreState core = (VisibleState.GameBoyCoreState) loose.engine().snapshot()
                .componentState(GameBoyConsoleRig.CORE);
        return "loose core: " + core.state().instruction() + ", next " + core.next() + "; chip core: "
                + state().core().state().instruction() + ", next " + state().core().next();
    }
}
