package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.automation.PinReference;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.io.LibraryProblem;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.KeptOldShape;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.simulation.DisplayBusOverride;
import cl.almejo.vsim.core.simulation.ConnectivityProblem;
import cl.almejo.vsim.core.simulation.DriverRef;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.simulation.LinkedFileProblem;
import cl.almejo.vsim.core.simulation.ListedProblems;
import cl.almejo.vsim.core.simulation.OutdatedPieceChecks;
import cl.almejo.vsim.core.simulation.Cpu6502Problem;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.simulation.GameBoySoundProblem;
import cl.almejo.vsim.core.simulation.GameBoySystemProblem;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;
import cl.almejo.vsim.core.simulation.RiscvCoreProblem;
import cl.almejo.vsim.core.simulation.Problem;
import cl.almejo.vsim.core.simulation.ShortCircuit;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.TunnelProblem;
import cl.almejo.vsim.core.simulation.WidthMismatch;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProblemsReaderTest {

    @TempDir
    Path folder;

    private final ReadFixture fixture = new ReadFixture();

    @Test
    void aMemoryLinkedToAMissingFileIsAWarningNamingItAndItsPath() throws IOException {
        fixture.useCircuitFile(folder.resolve("cpu.vsim"));
        Component rom = fixture.place(StandardComponentTypes.ROM, 0, 0, Rotation.R0,
                Map.of(MemoryTypes.LINK, "programas/rom.hex"), "Programa");

        ProblemsView missing = ProblemsReader.read(fixture.source());

        assertThat(missing.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.kind()).isEqualTo("LINKED_FILE_MISSING");
            assertThat(problem.warning()).isTrue();
            assertThat(problem.elementIds()).containsExactly(rom.id().value());
            assertThat(problem.message()).contains("Programa", "programas/rom.hex");
        });

        Files.createDirectories(folder.resolve("programas"));
        Files.writeString(folder.resolve("programas/rom.hex"), "01\n");
        assertThat(ProblemsReader.read(fixture.source()).problems()).isEmpty();
    }

    @Test
    void aShortCircuitNamesItsDriversAsPinReferences() {
        Component first = fixture.place(StandardComponentTypes.SWITCH, 0, 0);
        Component second = fixture.place(StandardComponentTypes.SWITCH, 0, 4);
        publish(1234, new ShortCircuit("n:1", List.of(new DriverRef(first.id().value(), 0, Value.ONE),
                new DriverRef(second.id().value(), 0, Value.ZERO)), 1200));

        ProblemsView problems = ProblemsReader.read(fixture.source());

        assertThat(problems.document()).isEqualTo(ReadFixture.ID);
        assertThat(problems.simulationTime()).isEqualTo("1234");
        assertThat(problems.upToDate()).isTrue();
        assertThat(problems.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.kind()).isEqualTo("SHORT_CIRCUIT");
            assertThat(problem.warning()).isFalse();
            assertThat(problem.netId()).isEqualTo("n:1");
            assertThat(problem.elementIds()).containsExactly(first.id().value(), second.id().value());
            assertThat(problem.pins()).containsExactly(new PinReference(first.id().value(), "out", 0),
                    new PinReference(second.id().value(), "out", 0));
            assertThat(problem.insidePaths()).isEmpty();
            assertThat(problem.message()).contains("1200");
        });
    }

    /** A loose pin of a part is no problem any more (the checks report it apart): the AI never receives one. */
    @Test
    void aLooseInnerPinIsNeverAProblemTheAiReceives() {
        Component gate = fixture.place(StandardComponentTypes.AND, 0, 0, Rotation.R0,
                Map.of(StandardComponentTypes.GATE_INPUTS, 3), "");
        publish(0);

        assertThat(ProblemsReader.read(fixture.source()).problems()).isEmpty();
        publish(0, new ConnectivityProblem("n:pin", gate.id().value(), 2, GridPoint.ORIGIN));
        assertThatThrownBy(() -> ProblemsReader.read(fixture.source()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("never published");
    }

    @Test
    void aProblemInsideAUserComponentPointsAtTheInstanceThatHoldsIt() {
        fixture.document.putDefinition(ExampleDefinitions.inverter());
        Component inverter = fixture.place(SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), 10, 10);
        String inside = inverter.id().value() + "/c2";
        publish(0, new WidthMismatch(inverter.id().value() + "/n:3", List.of(new FlatPinRef(inside, 0),
                new FlatPinRef(inverter.id().value(), 1))));

        ProblemView problem = ProblemsReader.read(fixture.source()).problems().get(0);

        assertThat(problem.kind()).isEqualTo("WIDTH_MISMATCH");
        assertThat(problem.elementIds()).containsExactly(inverter.id().value());
        assertThat(problem.pins()).containsExactly(new PinReference(inverter.id().value(), "y", 0));
        assertThat(problem.insidePaths()).containsExactly(inside);
    }

    @Test
    void theSofterKindsAreWarningsAndEveryKindHasItsName() {
        Component display = fixture.place(StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY, 0, 0);
        publish(0, new TunnelProblem("n:5", TunnelProblem.Kind.ENTRANCE_WITHOUT_EXITS, "CLK", List.of("c9")),
                new DisplayBusOverride("n:6", display.id().value()));

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems();

        assertThat(problems).extracting(ProblemView::kind)
                .containsExactly("TUNNEL_ENTRANCE_WITHOUT_EXITS", "DISPLAY_BUS_OVERRIDE");
        assertThat(problems).extracting(ProblemView::warning).containsExactly(true, true);
        assertThat(problems.get(0).message()).contains("CLK");
        assertThat(problems.get(1).elementIds()).containsExactly(display.id().value());
    }

    @Test
    void aRiscVsProblemsArePointedAtThePartAndOnlyAStopIsAnError() {
        Component processor = fixture.place(StandardComponentTypes.RISCV_CORE, 0, 0);
        publish(0, RiscvCoreProblem.stopped(processor.id().value(), RiscvCoreProblem.Cause.UNANSWERED_LOAD, 0x20,
                        0x2004, 5),
                RiscvCoreProblem.ofInput(processor.id().value(), RiscvCoreProblem.Cause.UNDEFINED_TIMER));

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems();

        assertThat(problems).extracting(ProblemView::kind)
                .containsExactly("RISCV_UNANSWERED_LOAD", "RISCV_UNDEFINED_TIMER");
        assertThat(problems).extracting(ProblemView::warning).containsExactly(false, true);
        assertThat(problems.get(0).elementIds()).containsExactly(processor.id().value());
        assertThat(problems.get(0).message()).contains("2004").contains("00000020");
        assertThat(problems.get(1).message()).contains("TMR");
    }

    @Test
    void theDmgCpuGivesTheProblemsOfItsFourBlocksPointingAtTheChip() {
        Component chip = fixture.place(StandardComponentTypes.DMG_CPU, 0, 0);
        String id = chip.id().value();
        publish(0, GameBoyCoreProblem.of(id, GameBoyCoreProblem.Cause.ILLEGAL_OPCODE, 0x0150),
                GameBoyVideoProblem.of(id, GameBoyVideoProblem.Cause.BLOCKED_ACCESS, 0x8010),
                GameBoySystemProblem.of(id, GameBoySystemProblem.Cause.UNDEFINED_RESET),
                GameBoySoundProblem.of(id, GameBoySoundProblem.Cause.UNDEFINED_DIVIDER));

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems();

        assertThat(problems).extracting(ProblemView::kind).containsExactlyInAnyOrder("GAME_BOY_CORE_ILLEGAL_OPCODE",
                "GAME_BOY_VIDEO_BLOCKED_ACCESS", "GAME_BOY_SYSTEM_UNDEFINED_RESET",
                "GAME_BOY_SOUND_UNDEFINED_DIVIDER");
        assertThat(problems).allSatisfy(problem -> assertThat(problem.elementIds()).containsExactly(id));
    }

    /** The chip has its high RAM inside and no parameter for it: the advice names the part that has it. */
    @Test
    void theBusDuringDmaAdviceSaysTheHighRamParameterIsTheLooseCores() {
        Component chip = fixture.place(StandardComponentTypes.DMG_CPU, 0, 0);
        publish(0, GameBoyCoreProblem.of(chip.id().value(), GameBoyCoreProblem.Cause.BUS_DURING_DMA, 0xC000));

        ProblemView problem = ProblemsReader.read(fixture.source()).problems().getFirst();

        assertThat(problem.message()).contains("on a loose \"game-boy-core\"").contains("\"internal-high-ram\"");
    }

    @Test
    void aGameBoySystemsProblemsAreWarningsOnThePart() {
        Component system = fixture.place(StandardComponentTypes.GAME_BOY_SYSTEM, 0, 0);
        publish(0, GameBoySystemProblem.of(system.id().value(), GameBoySystemProblem.Cause.UNDEFINED_RESET),
                GameBoySystemProblem.of(system.id().value(), GameBoySystemProblem.Cause.UNDEFINED_ACCESS));

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems();

        assertThat(problems).extracting(ProblemView::kind)
                .containsExactly("GAME_BOY_SYSTEM_UNDEFINED_RESET", "GAME_BOY_SYSTEM_UNDEFINED_ACCESS");
        assertThat(problems).extracting(ProblemView::warning).containsExactly(true, true);
        assertThat(problems.get(0).elementIds()).containsExactly(system.id().value());
        assertThat(problems.get(1).message()).contains("RD or WR");
    }

    @Test
    void aGameBoySoundsProblemsAreWarningsOnThePart() {
        Component sound = fixture.place(StandardComponentTypes.GAME_BOY_SOUND, 0, 0);
        publish(0, GameBoySoundProblem.of(sound.id().value(), GameBoySoundProblem.Cause.UNDEFINED_DIVIDER),
                GameBoySoundProblem.of(sound.id().value(), GameBoySoundProblem.Cause.UNDEFINED_ACCESS));

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems();

        assertThat(problems).extracting(ProblemView::kind)
                .containsExactly("GAME_BOY_SOUND_UNDEFINED_DIVIDER", "GAME_BOY_SOUND_UNDEFINED_ACCESS");
        assertThat(problems).extracting(ProblemView::warning).containsExactly(true, true);
        assertThat(problems.get(0).elementIds()).containsExactly(sound.id().value());
        assertThat(problems.get(0).message()).contains("DIV");
    }

    @Test
    void aGameBoyVideosProblemsAreWarningsOnThePartWithTheAddress() {
        Component video = fixture.place(StandardComponentTypes.GAME_BOY_VIDEO, 0, 0);
        publish(0, GameBoyVideoProblem.of(video.id().value(), GameBoyVideoProblem.Cause.BLOCKED_ACCESS, 0x8010),
                GameBoyVideoProblem.of(video.id().value(), GameBoyVideoProblem.Cause.DMA_UNANSWERED, 0xC003));

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems();

        assertThat(problems).extracting(ProblemView::kind)
                .containsExactly("GAME_BOY_VIDEO_BLOCKED_ACCESS", "GAME_BOY_VIDEO_DMA_UNANSWERED");
        assertThat(problems).extracting(ProblemView::warning).containsExactly(true, true);
        assertThat(problems.get(0).elementIds()).containsExactly(video.id().value());
        assertThat(problems.get(0).message()).contains("8010");
        assertThat(problems.get(1).message()).contains("C003");
    }

    @Test
    void aStoppedGameBoyCoreIsAnErrorAndAnUndefinedClockAWarning() {
        Component core = fixture.place(StandardComponentTypes.GAME_BOY_CORE, 0, 0);
        publish(0, GameBoyCoreProblem.of(core.id().value(), GameBoyCoreProblem.Cause.CONFLICT_READ, 0x0150),
                GameBoyCoreProblem.of(core.id().value(), GameBoyCoreProblem.Cause.UNDEFINED_CLOCK,
                GameBoyCoreProblem.NO_ADDRESS));

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems();

        assertThat(problems).extracting(ProblemView::kind)
                .containsExactly("GAME_BOY_CORE_CONFLICT_READ", "GAME_BOY_CORE_UNDEFINED_CLOCK");
        assertThat(problems).extracting(ProblemView::warning).containsExactly(false, true);
        assertThat(problems.get(0).elementIds()).containsExactly(core.id().value());
        assertThat(problems.get(0).message()).contains("0150");
    }

    @Test
    void aStopped6502IsAnErrorAndALooseInputAWarningThatNamesThePin() {
        String cpu = fixture.place(StandardComponentTypes.CPU_6502, 0, 0).id().value();
        publish(0, Cpu6502Problem.at(cpu, Cpu6502Problem.Cause.UNANSWERED_READ, 0x9000),
                Cpu6502Problem.ofInput(cpu, Cpu6502Problem.Cause.LOOSE_INPUT, "RDY"));

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems();

        assertThat(problems).extracting(ProblemView::kind)
                .containsExactly("CPU_6502_UNANSWERED_READ", "CPU_6502_LOOSE_INPUT");
        assertThat(problems).extracting(ProblemView::warning).containsExactly(false, true);
        assertThat(problems.get(0).elementIds()).containsExactly(cpu);
        assertThat(problems.get(0).message()).contains("9000");
        assertThat(problems.get(1).message()).contains("RDY");
    }

    @Test
    void anUnansweredReadSaysHowToReadFfInTheAisOwnWords() {
        Component core = fixture.place(StandardComponentTypes.GAME_BOY_CORE, 0, 0);
        publish(0, GameBoyCoreProblem.of(core.id().value(), GameBoyCoreProblem.Cause.UNANSWERED_READ, 0xC000));

        ProblemView problem = ProblemsReader.read(fixture.source()).problems().getFirst();

        assertThat(problem.message()).contains("at address C000").contains("\"unanswered-read\"")
                .contains("\"read-ff\"").doesNotContain("«");
    }

    @Test
    void theBusUsedDuringDmaIsAnErrorWithItsAddressAndALostOneAWarning() {
        Component core = fixture.place(StandardComponentTypes.GAME_BOY_CORE, 0, 0);
        publish(0, GameBoyCoreProblem.of(core.id().value(), GameBoyCoreProblem.Cause.BUS_DURING_DMA, 0xFFFF));

        ProblemView stopped = ProblemsReader.read(fixture.source()).problems().getFirst();

        assertThat(stopped.kind()).isEqualTo("GAME_BOY_CORE_BUS_DURING_DMA");
        assertThat(stopped.warning()).isFalse();
        assertThat(stopped.message()).contains("at address FFFF").contains("\"internal-high-ram\"")
                .contains("\"read-ff\"").doesNotContain("«");

        publish(0, GameBoyCoreProblem.of(core.id().value(), GameBoyCoreProblem.Cause.BUS_DURING_DMA_LOST, 0xC000));

        ProblemView lost = ProblemsReader.read(fixture.source()).problems().getFirst();

        assertThat(lost.kind()).isEqualTo("GAME_BOY_CORE_BUS_DURING_DMA_LOST");
        assertThat(lost.warning()).isTrue();
        assertThat(lost.message()).contains("at address C000");
    }

    @Test
    void aLoneTunnelWithoutDirectionIsAWarningThatSaysSo() {
        publish(0, new TunnelProblem("n:5", TunnelProblem.Kind.LONE_TUNNEL, "BUS", List.of("c9")));

        ProblemView problem = ProblemsReader.read(fixture.source()).problems().getFirst();

        assertThat(problem.kind()).isEqualTo("TUNNEL_LONE_TUNNEL");
        assertThat(problem.warning()).isTrue();
        assertThat(problem.message()).contains("\"BUS\"").contains("without direction");
    }

    @Test
    void aSnapshotOfAnOlderCircuitIsNotUpToDate() {
        fixture.place(StandardComponentTypes.BUFFER, 0, 0);
        fixture.useSnapshot(new SimulationSnapshot(0, fixture.document.revision() - 1, 0, true, Map.of(), Map.of(),
                List.of(), Optional.empty()));

        assertThat(ProblemsReader.read(fixture.source()).upToDate()).isFalse();
    }

    @Test
    void anOuterTerminalWhoseInterfaceElementIsUnconnectedInsideHasItsOwnKindThatNamesThePiece() {
        fixture.document.putDefinition(ExampleDefinitions.inverter());
        Component instance = fixture.place(SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), 10, 10);
        publish(0, new ConnectivityProblem("n:interface", instance.id().value(), 0, GridPoint.ORIGIN,
                ConnectivityProblem.Cause.UNCONNECTED_INTERFACE));

        ProblemView problem = ProblemsReader.read(fixture.source()).problems().getFirst();

        assertThat(problem.kind()).isEqualTo("INTERFACE_UNCONNECTED_INSIDE");
        assertThat(problem.warning()).isTrue();
        assertThat(problem.elementIds()).containsExactly(instance.id().value());
        assertThat(problem.message()).contains(instance.id().value()).contains("inside");
    }

    @Test
    void aDrawingVSimCannotReadIsAWarningNamingThePieceThatUsesIt() {
        fixture.document.putDefinition(new ComponentDefinition("dibujo", "Dibujo", "", new GridSize(4, 4), List.of(),
                new CircuitFragment(List.of(), List.of(), List.of())));
        Component piece = fixture.place(SubcircuitTypes.typeIdOf("dibujo"), 10, 10, Rotation.R0, Map.of(), "");
        fixture.document.noteUnsupportedDrawing("dibujo");
        publish(0);

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems().stream()
                .filter(problem -> problem.kind().equals("UNSUPPORTED_DRAWING")).toList();

        assertThat(problems).hasSize(1);
        assertThat(problems.getFirst().elementIds()).containsExactly(piece.id().value());
        assertThat(problems.getFirst().message()).contains("Dibujo", "default box");
    }

    @Test
    void aDrawingVSimCannotReadOfADefinitionNoPieceUsesIsAWarningWithNoElement() {
        fixture.document.putDefinition(new ComponentDefinition("dibujo", "Dibujo", "", new GridSize(4, 4), List.of(),
                new CircuitFragment(List.of(), List.of(), List.of())));
        fixture.document.noteUnsupportedDrawing("dibujo");
        publish(0);

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems().stream()
                .filter(problem -> problem.kind().equals("UNSUPPORTED_DRAWING")).toList();

        assertThat(problems).hasSize(1);
        assertThat(problems.getFirst().elementIds()).isEmpty();
        assertThat(problems.getFirst().message()).contains("Dibujo", "no piece uses it");
    }

    /**
     * Fix round D (5o): a piece's own memory contents that do not do what they seem — kept over a linked file, or for
     * a memory no longer in its component — are in the Problemas list, so the AI reads them too (never hidden).
     */
    @Test
    void aPieceOwnMemoryContentsThatDoNotApplyAreWarningsNamingThePieceAndTheMemory() {
        Component linkedMemory = fixture.registry.require(StandardComponentTypes.RAM).newComponent(
                new ElementId("c10"), GridPoint.ORIGIN, Rotation.R0, Map.of(MemoryTypes.LINK, "programa.hex"),
                "Programa");
        fixture.document.putDefinition(new ComponentDefinition("memoria-chica", "Memoria chica", "",
                new GridSize(4, 4), List.of(), new CircuitFragment(List.of(linkedMemory), List.of(), List.of())));
        Component piece = fixture.place(SubcircuitTypes.typeIdOf("memoria-chica"), 10, 10, Rotation.R0, Map.of(),
                "Memoria 1");
        fixture.document.replace(piece.withMemoryContents(Map.of("c10", "@0 9", "c99", "@0 8")));
        publish(0);

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems().stream()
                .filter(problem -> problem.kind().startsWith("OWN_CONTENTS")).toList();

        String pieceId = piece.id().value();
        assertThat(problems).extracting(ProblemView::kind)
                .containsExactly("OWN_CONTENTS_OVER_LINK", "OWN_CONTENTS_FOR_NOTHING");
        assertThat(problems).extracting(ProblemView::warning).containsExactly(true, true);
        assertThat(problems).allSatisfy(problem -> assertThat(problem.elementIds()).containsExactly(pieceId));
        assertThat(problems.get(0).insidePaths()).containsExactly(pieceId + "/c10");
        assertThat(problems.get(0).netId()).isEqualTo("ownContents:" + pieceId + "/c10");
        assertThat(problems.get(0).message()).contains("Memoria 1", "Programa", pieceId + "/c10", "linked file");
        assertThat(problems.get(1).insidePaths()).isEmpty();
        assertThat(problems.get(1).netId()).isEqualTo("ownContents:" + pieceId + "/c99");
        assertThat(problems.get(1).message()).contains("Memoria 1", "c99", "no longer");
    }

    /**
     * Fix round D (5p): the rows the editor lists beyond the simulation — this session's loose pins, pins placed
     * elsewhere and wires of removed pins, and the pieces a library update would break — reach the AI with their own
     * kinds, naming the piece and its pins.
     */
    @Test
    void theEditorsSessionRowsAndOutdatedPiecesHaveTheirOwnKinds() {
        fixture.document.putDefinition(ExampleDefinitions.inverter());
        Component piece = fixture.place(SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), 10, 10,
                Rotation.R0, Map.of(), "U1");
        String pieceId = piece.id().value();
        ConnectivityProblem removedPinWire = new ConnectivityProblem(
                ConnectivityProblem.REMOVED_PIN_PREFIX + pieceId + ":b", pieceId, -1, new GridPoint(8, 12),
                ConnectivityProblem.Cause.WIRE_OF_REMOVED_PIN);
        ConnectivityProblem wouldBreak = outdated(pieceId, ConnectivityProblem.Cause.OUTDATED_WOULD_BREAK);
        ConnectivityProblem cannotUpdate = outdated(pieceId, ConnectivityProblem.Cause.OUTDATED_CANNOT_UPDATE);
        fixture.useEditorProblems(new ListedProblems.Sources(List.of(), List.of(removedPinWire),
                Set.of(new PinRef(piece.id(), 0)),
                List.of(new KeptOldShape(piece.id(), ExampleDefinitions.INVERTER, List.of("y"))),
                List.of(wouldBreak, cannotUpdate), List.of()), List.of());

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems();

        assertThat(problems).extracting(ProblemView::kind).containsExactly("WIRE_OF_REMOVED_PIN",
                "PIN_LOOSENED_BY_SHAPE_CHANGE", "PIN_PLACED_ELSEWHERE", "OUTDATED_WOULD_BREAK",
                "OUTDATED_CANNOT_UPDATE");
        assertThat(problems).extracting(ProblemView::warning).containsOnly(true);
        assertThat(problems).allSatisfy(problem -> assertThat(problem.elementIds()).containsExactly(pieceId));
        assertThat(problems.get(0).message()).contains("U1", "\"b\"", "removed", "(8, 12)");
        assertThat(problems.get(1).pins()).containsExactly(new PinReference(pieceId, "a", 0));
        assertThat(problems.get(1).message()).contains("U1", "\"a\"", "this session");
        assertThat(problems.get(2).pins()).containsExactly(new PinReference(pieceId, "y", 0));
        assertThat(problems.get(2).message()).contains("U1", "\"y\"", "another spot");
        assertThat(problems.get(3).message()).contains("U1", "Inversor", "older version");
        assertThat(problems.get(4).message()).contains("U1", "Inversor", "cannot be updated");
    }

    /** M6 (fix round E): a wire end at a piece's edge where no pin is, found from the circuit, reaches the AI too. */
    @Test
    void aWireAtAPiecesEdgeWhereNoPinIsHasItsOwnKind() {
        fixture.document.putDefinition(ExampleDefinitions.inverter());
        Component piece = fixture.place(SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), 10, 10,
                Rotation.R0, Map.of(), "U1");
        String pieceId = piece.id().value();
        publish(0, new ConnectivityProblem(ConnectivityProblem.EDGE_WIRE_PREFIX + pieceId + ":10,11", pieceId, -1,
                new GridPoint(10, 11), ConnectivityProblem.Cause.WIRE_AT_PIECE_EDGE));

        assertThat(ProblemsReader.read(fixture.source()).problems()).singleElement().satisfies(problem -> {
            assertThat(problem.kind()).isEqualTo("WIRE_AT_PIECE_EDGE");
            assertThat(problem.warning()).isTrue();
            assertThat(problem.elementIds()).containsExactly(pieceId);
            assertThat(problem.message()).contains("(10, 11)", "U1", "no pin", "loose");
        });
    }

    /** A pin loosened inside a component another edit changed points at the piece on the canvas and its inner path. */
    @Test
    void aPinLoosenedInsideAComponentKeepsItsInnerPath() {
        fixture.document.putDefinition(ExampleDefinitions.inverter());
        Component piece = fixture.place(SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), 10, 10);
        String inside = piece.id().value() + "/c3";
        fixture.useEditorProblems(new ListedProblems.Sources(List.of(), List.of(new ConnectivityProblem(
                "n:inside", inside, 2, GridPoint.ORIGIN, ConnectivityProblem.Cause.LOOSENED_BY_SHAPE_CHANGE)),
                Set.of(), List.of(), List.of(), List.of()), List.of());

        ProblemView problem = ProblemsReader.read(fixture.source()).problems().getFirst();

        assertThat(problem.kind()).isEqualTo("PIN_LOOSENED_BY_SHAPE_CHANGE");
        assertThat(problem.elementIds()).containsExactly(piece.id().value());
        assertThat(problem.insidePaths()).containsExactly(inside);
    }

    /** A state machine's problems reach the AI as the editor lists them: its model's, and a running copy's. */
    @Test
    void aMachinesProblemsAreTheEditorsRows() {
        fixture.document.putDefinition(MachineDefinitions.create("maquina-1", "Detector")
                .withMachine(StateMachine.initial().withInitialStateId(Optional.empty())));
        Component copy = fixture.place(SubcircuitTypes.typeIdOf("maquina-1"), 0, 0);
        VisibleState.MachineVisibleState running = new VisibleState.MachineVisibleState("s0", "S0",
                Optional.empty(), Optional.empty(), List.of(), true);
        fixture.useSnapshot(new SimulationSnapshot(0, 0, 0, true, Map.of(), Map.of(copy.id().value(), running),
                List.of(), Optional.empty()));

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems();

        assertThat(problems).extracting(ProblemView::kind)
                .containsExactly("MACHINE_NO_INITIAL_STATE", "MACHINE_CLOCK_UNDEFINED");
        assertThat(problems).extracting(ProblemView::warning).containsExactly(false, true);
        assertThat(problems).allSatisfy(problem -> {
            assertThat(problem.elementIds()).containsExactly(copy.id().value());
            assertThat(problem.message()).contains("Detector");
        });
        assertThat(problems.get(0).message()).contains("initial");
        assertThat(problems.get(1).message()).contains("CLK");
    }

    /** The editor's linked-file rows are its watcher's, the unreadable ones too, not a look at the files. */
    @Test
    void theEditorsLinkedFileRowsAreTheWatchersOnes() {
        fixture.useCircuitFile(folder.resolve("cpu.vsim"));
        Component rom = fixture.place(StandardComponentTypes.ROM, 0, 0, Rotation.R0,
                Map.of(MemoryTypes.LINK, "rom.hex"), "Programa");
        LinkedFileProblem unreadable = new LinkedFileProblem(rom.id().value(), "rom.hex",
                LinkedFileProblem.Kind.UNREADABLE, "line 3");
        fixture.useEditorProblems(new ListedProblems.Sources(List.of(), List.of(), Set.of(), List.of(), List.of(),
                List.of(unreadable)), List.of());

        assertThat(ProblemsReader.read(fixture.source()).problems()).singleElement().satisfies(problem -> {
            assertThat(problem.kind()).isEqualTo("LINKED_FILE_UNREADABLE");
            assertThat(problem.message()).contains("Programa", "line 3");
        });
    }

    /**
     * The component library's load problems are rows of every circuit's Problemas list: the AI reads them too, after
     * the circuit's, and is told when a broken file can be deleted because the library has its component.
     */
    @Test
    void theLibrarysLoadProblemsAreReadAfterTheCircuitsWithTheirKinds() {
        Path broken = folder.resolve("inverter.vsimcomponent.json");
        fixture.useLibrary(List.of(new DefinitionBundle(ExampleDefinitions.inverter(), List.of())));
        fixture.useEditorProblems(new ListedProblems.Sources(List.of(), List.of(), Set.of(), List.of(), List.of(),
                List.of()), List.of(
                new LibraryProblem(broken, LibraryProblem.Kind.INVALID,
                        Optional.of(CircuitFormatException.Reason.INVALID_JSON), "line 1"),
                new LibraryProblem(folder.resolve("otro.vsimcomponent.json"), LibraryProblem.Kind.DUPLICATE_ID,
                        Optional.empty(), "inverter"),
                new LibraryProblem(folder.resolve("roto.vsimcomponent.json"), LibraryProblem.Kind.UNREADABLE,
                        Optional.empty(), "Is a directory"),
                LibraryProblem.directoryGone(folder)));

        List<ProblemView> problems = ProblemsReader.read(fixture.source()).problems();

        assertThat(problems).extracting(ProblemView::kind).containsExactly("LIBRARY_INVALID",
                "LIBRARY_DUPLICATE_ID", "LIBRARY_UNREADABLE", "LIBRARY_DIRECTORY_GONE");
        assertThat(problems).allSatisfy(problem -> assertThat(problem.elementIds()).isEmpty());
        assertThat(problems.get(0).netId()).isEqualTo("library:" + broken);
        assertThat(problems.get(0).message()).contains("inverter.vsimcomponent.json", "INVALID_JSON", "line 1",
                "can be deleted", "Inversor");
        assertThat(problems.get(1).message()).contains("otro.vsimcomponent.json", "\"inverter\"");
        assertThat(problems.get(2).message()).contains("roto.vsimcomponent.json", "Is a directory")
                .doesNotContain("deleted");
        assertThat(problems.get(3).message()).contains(folder.toString(), "no longer exists");
    }

    private static ConnectivityProblem outdated(String pieceId, ConnectivityProblem.Cause cause) {
        return new ConnectivityProblem(OutdatedPieceChecks.VERSION_PREFIX + ExampleDefinitions.INVERTER, pieceId,
                -1, GridPoint.ORIGIN, cause);
    }

    private void publish(long time, Problem... problems) {
        fixture.useSnapshot(new SimulationSnapshot(0, fixture.document.revision(), time, true, Map.of(), Map.of(),
                List.of(problems), Optional.empty()));
    }
}
