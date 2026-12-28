package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCartridgeState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyVideoPartState;
import cl.almejo.vsim.core.component.VisibleState.RiscvCoreState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Cycle;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoOutput;
import cl.almejo.vsim.core.computer.riscv.Rv32Access;
import cl.almejo.vsim.core.computer.riscv.Rv32Disassembler;
import cl.almejo.vsim.core.computer.riscv.Rv32Inputs;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.w65c02.W65c02Access;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A face and its legend say the same with a colour: for every meaning of every face with a legend, what the legend
 * shows (its {@code panelColor}) is what the face draws that mark with, a text darkened as far as it needs to be read.
 * Each {@code switch} has no default, so a new meaning does not compile until it is checked here. Every face paints
 * every meaning of its legend, so none is left out.
 */
class FaceLegendColourTest {

    private static final List<ColorScheme> SCHEMES = List.of(ColorScheme.LIGHT, ColorSchemes.DARK);
    private static final int SIDE = 800;
    /** Wider than a cycle dot, no wider than the smallest flag lamp. */
    private static final double NARROWEST_LAMP = 9.5;
    private static final int PROGRAM_CYCLES = 60;
    private static final String GAME_FILE = "game.gb";
    /** LDA #$05 · STA $2000 · TAX (its second cycle reads a byte it does not use) · NOP. */
    private static final int[] CPU_6502_PROGRAM = {0xA9, 0x05, 0x8D, 0x00, 0x20, 0xAA, 0xEA, 0xEA};
    /** LD A,48 · CP 48 · LD (C000),A · NOP. */
    private static final int[] SM83_PROGRAM = {0x3E, 0x48, 0xFE, 0x48, 0xEA, 0x00, 0xC0, 0x00, 0x00};
    /** li x1,5 · sw x1,256(x0) · lw x2,256(x0). */
    private static final int[] RISCV_PROGRAM = {0x00500093, 0x10102023, 0x10002103};

    @ParameterizedTest
    @EnumSource(Cpu6502InspectorFace.Meaning.class)
    void the6502DrawsEachMeaningWithItsLegendColour(Cpu6502InspectorFace.Meaning meaning) {
        for (ColorScheme scheme : SCHEMES) {
            Color raw = meaning.panelColor().color(scheme);
            Color readable = PartPanels.readable(raw, scheme);
            switch (meaning) {
                case CHANGED -> assertThat(behind(cpu6502(state -> state.changed(Cpu6502State.Register.A), scheme),
                        "A")).isEqualTo(raw);
                case READ -> assertThat(accessColours(scheme, access -> access.used()
                        && access.kind() == W65c02Access.Kind.READ)).containsExactly(readable);
                case WRITE -> assertThat(accessColours(scheme, access -> access.used()
                        && access.kind() == W65c02Access.Kind.WRITE)).containsExactly(readable);
                case UNUSED -> assertUnusedAccess(scheme, raw);
                case FLAG -> assertThat(lampColours(cpu6502(state -> state.value(Cpu6502State.Register.FLAG_I) != 0
                        && !state.changed(Cpu6502State.Register.FLAG_I), scheme))).contains(raw);
                case STOPPED -> assertThat(textColours(painted(painter -> Cpu6502InspectorFace.paint(painter,
                        Cpu6502Samples.stopped(), scheme)), Messages.text("cpu6502.face.stopped")))
                        .containsExactly(readable);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(GameBoyCoreInspectorFace.Meaning.class)
    void theGameBoyCoreDrawsEachMeaningWithItsLegendColour(GameBoyCoreInspectorFace.Meaning meaning) {
        for (ColorScheme scheme : SCHEMES) {
            Color raw = meaning.panelColor().color(scheme);
            Color readable = PartPanels.readable(raw, scheme);
            switch (meaning) {
                case CHANGED -> assertThat(behind(core(state -> state.changed(GameBoyCoreState.Register.A), scheme),
                        "A")).isEqualTo(raw);
                case READ -> assertThat(busColours(scheme, Sm83Access.Kind.READ)).containsExactly(readable);
                case WRITE -> assertThat(busColours(scheme, Sm83Access.Kind.WRITE)).containsExactly(readable);
                case FLAG -> assertThat(lampColours(core(state -> state.value(GameBoyCoreState.Register.FLAG_Z) != 0
                        && !state.changed(GameBoyCoreState.Register.FLAG_Z), scheme))).contains(raw);
                case STOPPED -> assertThat(textColours(painted(painter -> GameBoyCoreInspectorFace.paint(painter,
                        GameBoyCoreSamples.stopped(), scheme)), Messages.text("gameBoyCore.face.stopped")))
                        .containsExactly(readable);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(RiscvCoreInspectorFace.Meaning.class)
    void theRiscvDrawsEachMeaningWithItsLegendColour(RiscvCoreInspectorFace.Meaning meaning) {
        for (ColorScheme scheme : SCHEMES) {
            Color raw = meaning.panelColor().color(scheme);
            Color readable = PartPanels.readable(raw, scheme);
            switch (meaning) {
                case CHANGED -> assertThat(behind(riscv(state -> state.state().progress().changedRegister() == 1,
                        scheme), Rv32Disassembler.register(1))).isEqualTo(raw);
                case READ -> assertThat(riscvBusColours(scheme, Rv32Access.Kind.READ)).containsExactly(readable);
                case WRITE -> assertThat(riscvBusColours(scheme, Rv32Access.Kind.WRITE)).containsExactly(readable);
                case REQUEST -> assertThat(lampColours(painted(painter -> RiscvCoreInspectorFace.paint(painter,
                        RiscvCoreSamples.after(2, new Rv32Inputs(true, false, false), RISCV_PROGRAM), scheme))))
                        .contains(raw);
                case STOPPED -> assertRiscvHeadline(scheme, readable);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(GameBoyVideoFace.Meaning.class)
    void theVideoDrawsEachMeaningWithItsLegendColour(GameBoyVideoFace.Meaning meaning) {
        GameBoyVideoPartState reading = GameBoyVideoSamples.readingLy();
        for (ColorScheme scheme : SCHEMES) {
            Color raw = meaning.panelColor().color(scheme);
            Color readable = PartPanels.readable(raw, scheme);
            switch (meaning) {
                case LINE_MARK -> assertThat(fillColours(video(reading, scheme))).contains(raw);
                case READ -> {
                    assertThat(lastEventColours(reading, scheme)).containsExactly(readable);
                    assertThat(fillColours(video(GameBoyVideoSamples.copying(), scheme))).contains(raw);
                }
                case WRITE -> assertThat(lastEventColours(GameBoyVideoSamples.off(), scheme))
                        .containsExactly(readable);
                case BLOCKED -> assertThat(lastEventColours(GameBoyVideoSamples.after(100,
                        GameBoyVideoEvent.of(GameBoyVideoEvent.Kind.BLOCKED_READ, 0x8000, 0xFF)), scheme))
                        .containsExactly(readable);
                case REQUEST -> assertThat(lampColours(video(new GameBoyVideoPartState(reading.last(),
                        GameBoyVideoOutput.FRAME_INTERRUPT, reading.video()), scheme))).contains(raw);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(GameBoyCartridgeInspectorFace.Meaning.class)
    void theCartridgeDrawsEachMeaningWithItsLegendColour(GameBoyCartridgeInspectorFace.Meaning meaning) {
        GameBoyCartridgeState busy = GameBoyCartridgeSamples.busy();
        for (ColorScheme scheme : SCHEMES) {
            Color raw = meaning.panelColor().color(scheme);
            Color readable = PartPanels.readable(raw, scheme);
            GlyphRecordingGraphics face = cartridge(busy, scheme);
            switch (meaning) {
                case BANK -> assertMarked(face, GameBoyCartridgeTexts.bank(busy.shown(),
                        busy.shown().switchableRomBank()), raw, readable);
                case WRITE -> assertMarked(face, GameBoyCartridgeTexts.lastWrite(busy.shown().registers()), raw,
                        readable);
                case FILE -> assertMarked(face, GameBoyCartridgeTexts.fileLine(GAME_FILE), raw, readable);
                case PROBLEM -> assertThat(textColours(cartridge(GameBoyCartridgeSamples.withNotes(busy, true, true,
                        true, true), scheme))).contains(raw);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(GameBoySystemInspectorFace.Meaning.class)
    void theSystemDrawsEachMeaningWithItsLegendColour(GameBoySystemInspectorFace.Meaning meaning) {
        GameBoySystemState busy = GameBoySystemSamples.busy();
        for (ColorScheme scheme : SCHEMES) {
            Color raw = meaning.panelColor().color(scheme);
            Color readable = PartPanels.readable(raw, scheme);
            switch (meaning) {
                case FLAG -> assertThat(lampColours(system(busy, scheme))).contains(raw);
                case ACKNOWLEDGED -> assertThat(textColours(system(busy, scheme),
                        Messages.text("gameBoySystem.acknowledged"))).containsExactly(readable);
                case READ -> assertThat(systemAccessColours(busy, scheme)).containsExactly(readable);
                case WRITE -> assertThat(systemAccessColours(written(), scheme)).containsExactly(readable);
                case PROBLEM -> assertThat(textColours(system(GameBoySystemSamples.withNotes(busy, true, true, true),
                        scheme))).contains(raw);
            }
        }
    }

    /** An access the 6502 makes and does not use: its line and the note that says so. */
    private static void assertUnusedAccess(ColorScheme scheme, Color raw) {
        Cpu6502State idle = first(cycles -> Cpu6502Samples.after(Cpu6502Samples.RESET + cycles, CPU_6502_PROGRAM),
                state -> state.state().sequence().cycle() > 0 && !state.state().lastAccess().used());
        GlyphRecordingGraphics face = painted(painter -> Cpu6502InspectorFace.paint(painter, idle, scheme));

        assertThat(textColours(face, Cpu6502Texts.access(idle.state().lastAccess()))).containsExactly(raw);
        assertThat(textColours(face, Messages.text("cpu6502.bus.unused"))).containsExactly(raw);
    }

    /** The headline of a stopped RISC-V, which may be wrapped: its first line. */
    private static void assertRiscvHeadline(ColorScheme scheme, Color readable) {
        RiscvCoreState stopped = RiscvCoreSamples.after(12, 0);
        String headline = RiscvCoreTexts.headline(stopped.state().problem().orElseThrow());
        GlyphRecordingGraphics face = painted(painter -> RiscvCoreInspectorFace.paint(painter, stopped, scheme));

        assertThat(face.glyphRuns().stream().filter(run -> headline.startsWith(run.text()))
                .map(GlyphRecordingGraphics.GlyphRun::color)).containsExactly(readable);
    }

    /** A marked line of the cartridge: its bar or icon, and its text. */
    private static void assertMarked(GlyphRecordingGraphics face, String text, Color raw, Color readable) {
        assertThat(textColours(face, text)).containsExactly(readable);
        assertThat(fillColours(face)).contains(raw);
    }

    /** The first of the states after 1, 2, 3… cycles that is {@code wanted}. */
    private static <S> S first(IntFunction<S> after, Predicate<S> wanted) {
        return IntStream.rangeClosed(1, PROGRAM_CYCLES).mapToObj(after).filter(wanted).findFirst().orElseThrow();
    }

    private static GlyphRecordingGraphics cpu6502(Predicate<Cpu6502State> wanted, ColorScheme scheme) {
        Cpu6502State shown = first(cycles -> Cpu6502Samples.after(Cpu6502Samples.RESET + cycles, CPU_6502_PROGRAM),
                wanted);
        return painted(painter -> Cpu6502InspectorFace.paint(painter, shown, scheme));
    }

    /** The colours of the bus line of the first cycle whose access is {@code wanted}. */
    private static List<Color> accessColours(ColorScheme scheme, Predicate<W65c02Access> wanted) {
        Cpu6502State shown = first(cycles -> Cpu6502Samples.after(Cpu6502Samples.RESET + cycles, CPU_6502_PROGRAM),
                state -> state.state().sequence().cycle() > 0 && wanted.test(state.state().lastAccess()));
        return textColours(painted(painter -> Cpu6502InspectorFace.paint(painter, shown, scheme)),
                Cpu6502Texts.access(shown.state().lastAccess()));
    }

    private static GlyphRecordingGraphics core(Predicate<GameBoyCoreState> wanted, ColorScheme scheme) {
        GameBoyCoreState shown = first(cycles -> GameBoyCoreSamples.after(cycles, SM83_PROGRAM), wanted);
        return painted(painter -> GameBoyCoreInspectorFace.paint(painter, shown, scheme));
    }

    private static List<Color> busColours(ColorScheme scheme, Sm83Access.Kind kind) {
        GameBoyCoreState shown = first(cycles -> GameBoyCoreSamples.after(cycles, SM83_PROGRAM),
                state -> state.access().kind() == kind);
        return textColours(painted(painter -> GameBoyCoreInspectorFace.paint(painter, shown, scheme)),
                GameBoyCoreTexts.access(shown.access()));
    }

    private static GlyphRecordingGraphics riscv(Predicate<RiscvCoreState> wanted, ColorScheme scheme) {
        RiscvCoreState shown = first(clocks -> RiscvCoreSamples.after(clocks, RISCV_PROGRAM), wanted);
        return painted(painter -> RiscvCoreInspectorFace.paint(painter, shown, scheme));
    }

    private static List<Color> riscvBusColours(ColorScheme scheme, Rv32Access.Kind kind) {
        RiscvCoreState shown = first(clocks -> RiscvCoreSamples.after(clocks, RISCV_PROGRAM),
                state -> state.last().taken().map(Rv32Access::kind).orElse(Rv32Access.Kind.NONE) == kind);
        return textColours(painted(painter -> RiscvCoreInspectorFace.paint(painter, shown, scheme)),
                RiscvCoreTexts.access(shown.last()));
    }

    private static GlyphRecordingGraphics video(GameBoyVideoPartState shown, ColorScheme scheme) {
        return painted(painter -> GameBoyVideoFace.paint(painter, shown, scheme));
    }

    private static List<Color> lastEventColours(GameBoyVideoPartState shown, ColorScheme scheme) {
        return textColours(video(shown, scheme), GameBoyVideoTexts.last(shown.last()));
    }

    private static GlyphRecordingGraphics cartridge(GameBoyCartridgeState shown, ColorScheme scheme) {
        return painted(painter -> GameBoyCartridgeInspectorFace.paint(painter, shown, GAME_FILE, scheme));
    }

    private static GlyphRecordingGraphics system(GameBoySystemState shown, ColorScheme scheme) {
        return painted(painter -> GameBoySystemInspectorFace.paint(painter, shown, scheme));
    }

    private static List<Color> systemAccessColours(GameBoySystemState shown, ColorScheme scheme) {
        return textColours(system(shown, scheme), GameBoySystemTexts.access(shown.registers().lastAccess()));
    }

    /** A system whose last access is a write of TMA. */
    private static GameBoySystemState written() {
        GameBoySystem system = new GameBoySystem();
        system.reset(false);
        system.step(new Cycle(GameBoySystemSamples.TMA, 0xC0, false, true, 0, 0));
        return new GameBoySystemState(system.state(), 0, false, false, false);
    }

    private static GlyphRecordingGraphics painted(Consumer<Graphics2D> face) {
        GlyphRecordingGraphics graphics = GlyphRecordingGraphics.onImage(SIDE, SIDE);
        face.accept(graphics);
        return graphics;
    }

    private static List<Color> textColours(GlyphRecordingGraphics face) {
        return face.glyphRuns().stream().map(GlyphRecordingGraphics.GlyphRun::color).toList();
    }

    private static List<Color> textColours(GlyphRecordingGraphics face, String text) {
        return face.glyphRuns().stream().filter(run -> run.text().equals(text))
                .map(GlyphRecordingGraphics.GlyphRun::color).toList();
    }

    private static List<Color> fillColours(GlyphRecordingGraphics face) {
        return face.fills().stream().map(GlyphRecordingGraphics.Fill::color).toList();
    }

    /** The colours of the discs of the flag lamps (not of the smaller cycle dots). */
    private static List<Color> lampColours(GlyphRecordingGraphics face) {
        return face.fills().stream()
                .filter(fill -> Ellipse2D.class.isAssignableFrom(fill.kind())
                        && fill.bounds().getWidth() >= NARROWEST_LAMP)
                .map(GlyphRecordingGraphics.Fill::color).toList();
    }

    /** The colour of the last shape filled behind the text {@code label}: its cell's. */
    private static Color behind(GlyphRecordingGraphics face, String label) {
        GlyphRecordingGraphics.GlyphRun run = face.glyphRuns().stream()
                .filter(candidate -> candidate.text().equals(label)).findFirst().orElseThrow();
        return face.fills().stream().filter(fill -> fill.bounds().contains(run.anchor()))
                .reduce((earlier, later) -> later).orElseThrow().color();
    }
}
