package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** The colour roles of the inspector faces, and the legend line each meaning of them has. */
class PanelColorTest {

    @Test
    void eachRoleHasItsColourOfTheScheme() {
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            assertThat(PanelColor.LIT.color(scheme)).isEqualTo(PartPanels.lit(scheme));
            assertThat(PanelColor.READ.color(scheme)).isEqualTo(PartPanels.read(scheme));
            assertThat(PanelColor.WRITE.color(scheme)).isEqualTo(PartPanels.write(scheme));
            assertThat(PanelColor.DIM.color(scheme)).isEqualTo(PartPanels.dim(scheme));
            assertThat(PanelColor.SIGNAL.color(scheme)).isEqualTo(scheme.wireOne());
            assertThat(PanelColor.STOPPED.color(scheme)).isEqualTo(PartPanels.stopped(scheme));
        }
    }

    @Test
    void eachMeaningCarriesTheColourOfItsRole() {
        assertThat(roles(Cpu6502InspectorFace.Meaning.values(), Cpu6502InspectorFace.Meaning::panelColor))
                .containsExactly("CHANGED=LIT", "READ=READ", "WRITE=WRITE", "UNUSED=DIM", "FLAG=SIGNAL",
                        "STOPPED=STOPPED");
        assertThat(roles(GameBoyCoreInspectorFace.Meaning.values(), GameBoyCoreInspectorFace.Meaning::panelColor))
                .containsExactly("CHANGED=LIT", "READ=READ", "WRITE=WRITE", "FLAG=SIGNAL", "STOPPED=STOPPED");
        assertThat(roles(RiscvCoreInspectorFace.Meaning.values(), RiscvCoreInspectorFace.Meaning::panelColor))
                .containsExactly("CHANGED=LIT", "READ=READ", "WRITE=WRITE", "REQUEST=SIGNAL", "STOPPED=STOPPED");
        assertThat(roles(GameBoyVideoFace.Meaning.values(), GameBoyVideoFace.Meaning::panelColor))
                .containsExactly("LINE_MARK=LIT", "READ=READ", "WRITE=WRITE", "BLOCKED=STOPPED", "REQUEST=SIGNAL");
        assertThat(roles(GameBoyCartridgeInspectorFace.Meaning.values(),
                GameBoyCartridgeInspectorFace.Meaning::panelColor))
                .containsExactly("BANK=LIT", "WRITE=WRITE", "FILE=READ", "PROBLEM=STOPPED");
        assertThat(roles(GameBoySystemInspectorFace.Meaning.values(), GameBoySystemInspectorFace.Meaning::panelColor))
                .containsExactly("FLAG=SIGNAL", "ACKNOWLEDGED=LIT", "READ=READ", "WRITE=WRITE",
                        "PROBLEM=STOPPED");
    }

    private static <M extends Enum<M>> List<String> roles(M[] meanings, Function<M, PanelColor> role) {
        return Stream.of(meanings).map(meaning -> meaning.name() + "=" + role.apply(meaning)).toList();
    }

    private static Stream<Arguments> legendKeys() {
        return Stream.of(
                        lowerCaseKeys("cpu6502.legend.", Cpu6502InspectorFace.Meaning.values()),
                        lowerCaseKeys("gameBoyCore.legend.", GameBoyCoreInspectorFace.Meaning.values()),
                        lowerCaseKeys("riscvCore.legend.", RiscvCoreInspectorFace.Meaning.values()),
                        lowerCaseKeys("gameBoyCartridge.legend.", GameBoyCartridgeInspectorFace.Meaning.values()),
                        lowerCaseKeys("gameBoySystem.legend.", GameBoySystemInspectorFace.Meaning.values()),
                        // The video's keys carry the constant's name as it is.
                        Stream.of(GameBoyVideoFace.Meaning.values())
                                .map(meaning -> "gameBoyVideo.legend." + meaning.name()))
                .flatMap(Function.identity())
                .map(Arguments::of);
    }

    private static Stream<String> lowerCaseKeys(String prefix, Enum<?>[] meanings) {
        return Stream.of(meanings).map(meaning -> PanelColor.legendKey(prefix, meaning));
    }

    @ParameterizedTest
    @MethodSource("legendKeys")
    void everyLegendKeyResolvesInBothLanguages(String key) {
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            assertThat(Messages.bundle(locale).containsKey(key)).as("%s in %s", key, locale).isTrue();
        }
    }
}
