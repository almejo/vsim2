package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySoundState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyVideoPartState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundFrame;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/**
 * The line each row of the «DMG-CPU» says about its block, open or not: what it is doing, or, in the problem colour,
 * what is wrong with it.
 */
final class DmgCpuSummaries {

    private static final String SEPARATOR = " · ";
    private static final int ADDRESS_DIGITS = 4;
    private static final int BYTE_DIGITS = 2;

    /** A row's text and its colour. */
    record Summary(String text, Color color) {
    }

    private DmgCpuSummaries() {
    }

    static Summary of(DmgCpuFace.Block block, DmgCpuState shown, Listening listening, ColorScheme scheme) {
        return switch (block) {
            case CORE -> core(shown.core(), scheme);
            case VIDEO -> video(shown.video(), scheme);
            case SOUND -> sound(shown.sound(), listening, scheme);
            case SYSTEM -> system(shown.system(), scheme);
        };
    }

    private static Summary problem(String text, ColorScheme scheme) {
        return new Summary(text, PartPanels.readable(PartPanels.stopped(scheme), scheme));
    }

    private static Summary core(GameBoyCoreState core, ColorScheme scheme) {
        Sm83State state = core.state();
        if (state.problem() != null) {
            return problem(Messages.format("dmgCpu.face.stopped",
                    GameBoyCoreTexts.hex(state.problem().address(), ADDRESS_DIGITS)), scheme);
        }
        List<String> notes = new ArrayList<>();
        if (core.clockUndefined()) {
            notes.add(Messages.text("gameBoyCore.face.clockUndefined"));
        }
        if (core.resetUndefined()) {
            notes.add(Messages.text("gameBoyCore.face.resetUndefined"));
        }
        if (!notes.isEmpty()) {
            return new Summary(String.join(SEPARATOR, notes), PartPanels.readable(scheme.warning(), scheme));
        }
        int address = state.instruction().cycles() == 0 ? state.registers().pc() : state.instruction().address();
        return new Summary(GameBoyCoreTexts.hex(address, ADDRESS_DIGITS) + "  " + GameBoyCoreFace.nameOf(state)
                + "  " + state.instruction().cycle() + "/" + state.instruction().cycles(), scheme.text());
    }

    private static Summary video(GameBoyVideoPartState video, ColorScheme scheme) {
        boolean copying = video.video().dma().isActive();
        String text = GameBoyVideoTexts.line(video.video()) + SEPARATOR
                + (copying ? GameBoyVideoTexts.dma(video.video()) : GameBoyVideoTexts.mode(video.video()));
        return new Summary(text, copying ? PartPanels.readable(PartPanels.read(scheme), scheme) : scheme.text());
    }

    private static Summary sound(GameBoySoundState sound, Listening listening, ColorScheme scheme) {
        List<String> notes = GameBoySoundTexts.notes(sound);
        if (!notes.isEmpty()) {
            return problem(String.join(SEPARATOR, notes), scheme);
        }
        if (listening.muted()) {
            return problem(Messages.text("gameBoySound.face.partSilenced"), scheme);
        }
        if (!sound.sound().power()) {
            return new Summary(Messages.text("gameBoySound.face.off"), PartPanels.dim(scheme));
        }
        StringJoiner sounding = new StringJoiner(" ");
        for (int channel = 0; channel < GameBoySoundFrame.CHANNELS; channel++) {
            if (sound.sound().isOn(channel)) {
                sounding.add(String.valueOf(channel + 1));
            }
        }
        String text = sounding.length() == 0 ? Messages.text("dmgCpu.face.quiet")
                : Messages.format("dmgCpu.face.sounding", sounding.toString());
        return new Summary(text + shareSuffix(listening), scheme.text());
    }

    /** « · ×0,76» while «Sonido continuo» sounds at a share of real speed. */
    private static String shareSuffix(Listening listening) {
        SteadySoundShown.Shown shown = SteadySoundShown.shown();
        if (!listening.continuous() || shown.setAside() || shown.share().isEmpty()) {
            return "";
        }
        return SEPARATOR + Messages.format("dmgCpu.face.share", shown.share().getAsDouble());
    }

    private static Summary system(GameBoySystemState system, ColorScheme scheme) {
        List<String> notes = GameBoySystemTexts.notes(system);
        if (!notes.isEmpty()) {
            return problem(String.join(SEPARATOR, notes), scheme);
        }
        GameBoySystem.State registers = system.registers();
        StringBuilder flags = new StringBuilder();
        for (int bit = GameBoySystem.FLAG_COUNT - 1; bit >= 0; bit--) {
            flags.append(registers.flags() >> bit & 1);
        }
        String text = Messages.format("dmgCpu.face.flags", flags.toString(),
                GameBoyCoreTexts.hex(registers.tima(), BYTE_DIGITS));
        List<String> held = GameBoySystemTexts.heldButtons(system.buttons());
        return new Summary(held.isEmpty() ? text : text + SEPARATOR + String.join(", ", held), scheme.text());
    }
}
