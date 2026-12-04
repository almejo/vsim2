package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JRootPane;
import javax.swing.text.JTextComponent;
import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class VerilogImportPanelTest {

    /**
     * A 768 px screen, less its title bar and panel, plus the three lines of the files hint: with the install text and
     * the help both open the window may be a little taller than that and then scrolls (DialogButtons.fitToScreen).
     */
    private static final int MAXIMUM_WINDOW_HEIGHT = 740;
    private static final Function<String, Optional<Path>> FINDS_YOSYS = name -> name.equals("yowasp-yosys")
            ? Optional.of(Path.of("/home/ana/.local/bin/yowasp-yosys")) : Optional.empty();
    private static final Function<String, Optional<Path>> FINDS_NOTHING = name -> Optional.empty();

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final List<VerilogImportPanel.Request> started = new ArrayList<>();
    private final List<String> copied = new ArrayList<>();
    private final List<Runnable> workerQueue = new ArrayList<>();
    private int closed;
    private int changeRequests;
    private Optional<List<Path>> chosenSources = Optional.empty();
    private Optional<Path> chosenJson = Optional.empty();

    private final VerilogImportPanel.Actions actions = new VerilogImportPanel.Actions() {
        @Override
        public Optional<List<Path>> chooseSources(Component parent) {
            return chosenSources;
        }

        @Override
        public Optional<Path> chooseJson(Component parent) {
            return chosenJson;
        }

        @Override
        public void changeYosys(Component parent, Runnable afterwards) {
            changeRequests++;
            afterwards.run();
        }

        @Override
        public void copy(String text) {
            copied.add(text);
        }
    };

    @BeforeEach
    void language() {
        Messages.initialize(Messages.SPANISH);
    }

    private static YosysProbe probe(Function<String, Optional<Path>> which, Executor worker) {
        return new YosysProbe(which, new FakeYosysLauncher((command, directory) -> "Yosys 0.71 (git sha1 x)\n"),
                worker, Runnable::run);
    }

    private VerilogImportPanel panel(YosysProbe probe) {
        return new VerilogImportPanel(preferences, probe, actions, started::add, () -> closed++);
    }

    private VerilogImportPanel withYosys() {
        return panel(probe(FINDS_YOSYS, Runnable::run));
    }

    private VerilogImportPanel withoutYosys() {
        return panel(probe(FINDS_NOTHING, Runnable::run));
    }

    private static List<AbstractButton> buttons(Container container) {
        List<AbstractButton> found = new ArrayList<>();
        for (Component child : container.getComponents()) {
            if (child instanceof AbstractButton button) {
                found.add(button);
            }
            if (child instanceof Container inner) {
                found.addAll(buttons(inner));
            }
        }
        return found;
    }

    private static String allText(Container container) {
        StringBuilder text = new StringBuilder();
        for (Component child : container.getComponents()) {
            if (child instanceof JTextComponent field) {
                text.append(field.getText()).append('\n');
            } else if (child instanceof JLabel label) {
                text.append(label.getText()).append('\n');
            } else if (child instanceof AbstractButton button) {
                text.append(button.getText()).append('\n');
            }
            if (child instanceof Container inner) {
                text.append(allText(inner));
            }
        }
        return text.toString();
    }

    @Test
    void withYosysTheFilesButtonIsOnAndTheLineShowsProgramAndVersion() {
        VerilogImportPanel panel = withYosys();

        assertThat(panel.sourcesButton().isEnabled()).isTrue();
        assertThat(panel.statusLine().getText()).isEqualTo("Yosys: yowasp-yosys 0.71 ✓");
        assertThat(panel.statusLine().tone()).isEqualTo(StatusLabel.Tone.OK);
        assertThat(panel.changeLink().isVisible()).isTrue();
        assertThat(panel.installLink().isVisible()).isFalse();
        assertThat(panel.jsonButton().isEnabled()).isTrue();
    }

    @Test
    void anOldYosysKeepsTheFilesButtonOffAndTheRedLineSaysBothVersionsWithTheInstallHelp() {
        VerilogImportPanel panel = panel(new YosysProbe(FINDS_YOSYS,
                new FakeYosysLauncher((command, directory) -> "Yosys 0.50 (git sha1 x)\n"), Runnable::run,
                Runnable::run));

        assertThat(panel.sourcesButton().isEnabled()).isFalse();
        assertThat(panel.statusLine().getText()).isEqualTo("Tu Yosys es la 0.50; VSim necesita la 0.67 o más nueva.");
        assertThat(panel.statusLine().tone()).isEqualTo(StatusLabel.Tone.PROBLEM);
        assertThat(panel.installLink().isVisible()).isTrue();
        assertThat(panel.jsonButton().isEnabled()).isTrue();
    }

    @Test
    void whileLookingTheButtonIsOffAndTheLineSaysSo() {
        List<Runnable> queue = new ArrayList<>();
        VerilogImportPanel panel = panel(probe(FINDS_YOSYS, queue::add));

        assertThat(panel.sourcesButton().isEnabled()).isFalse();
        assertThat(panel.statusLine().getText()).isEqualTo("Buscando Yosys…");

        queue.forEach(Runnable::run);

        assertThat(panel.sourcesButton().isEnabled()).isTrue();
    }

    @Test
    void withoutYosysTheButtonIsOffNotHiddenAndTheRedLineSaysWhyWithInstallAndChange() {
        VerilogImportPanel panel = withoutYosys();

        assertThat(panel.sourcesButton().isVisible()).isTrue();
        assertThat(panel.sourcesButton().isEnabled()).isFalse();
        assertThat(panel.statusLine().getText()).isEqualTo("No encontré Yosys");
        assertThat(panel.statusLine().tone()).isEqualTo(StatusLabel.Tone.PROBLEM);
        assertThat(panel.installLink().isVisible()).isTrue();
        assertThat(panel.installLink().getText()).isEqualTo("Cómo instalarlo");
        assertThat(panel.changeLink().isVisible()).isTrue();
        assertThat(panel.jsonButton().isEnabled()).isTrue();
    }

    @Test
    void aCommandThatFailedShowsItsReasonInTheRedLine() {
        preferences.setYosysCommand(Optional.of("no-existe"));
        YosysProbe probe = new YosysProbe(FINDS_NOTHING, (command, directory) -> {
            throw new IOException("no se pudo");
        }, Runnable::run, Runnable::run);

        VerilogImportPanel panel = panel(probe);

        assertThat(panel.statusLine().getText())
                .isEqualTo("No pude ejecutar Yosys: ese comando no existe o no se puede ejecutar.");
        assertThat(panel.sourcesButton().isEnabled()).isFalse();
    }

    @Test
    void theButtonThatWorksIsTheDefaultOneOfTheWindowThatHoldsThePanel() {
        JRootPane withYosys = new JRootPane();
        withYosys.setContentPane(withYosys());
        JRootPane without = new JRootPane();
        without.setContentPane(withoutYosys());

        assertThat(withYosys.getDefaultButton().getName()).isEqualTo(VerilogImportPanel.SOURCES_NAME);
        assertThat(without.getDefaultButton().getName()).isEqualTo(VerilogImportPanel.JSON_NAME);
    }

    @Test
    void theDefaultButtonMovesToTheFilesWhenYosysAnswersLate() {
        List<Runnable> queue = new ArrayList<>();
        VerilogImportPanel panel = panel(probe(FINDS_YOSYS, queue::add));
        JRootPane root = new JRootPane();
        root.setContentPane(panel);
        assertThat(root.getDefaultButton()).isSameAs(panel.jsonButton());

        queue.forEach(Runnable::run);

        assertThat(root.getDefaultButton()).isSameAs(panel.sourcesButton());
    }

    @Test
    void theInstallLinkUnfoldsTheInstallText() {
        VerilogImportPanel panel = withoutYosys();
        assertThat(panel.installTextShown()).isFalse();

        panel.installLink().doClick();

        assertThat(panel.installTextShown()).isTrue();
        assertThat(allText(panel)).contains("pipx install yowasp-yosys").contains("OSS CAD Suite")
                .contains("apt install yosys").contains("si tu Yosys no lee");
        panel.installLink().doClick();
        assertThat(panel.installTextShown()).isFalse();
    }

    @Test
    void theLevelIsBlocksAtFirstFollowsThePreferenceAndIsRemembered() {
        VerilogImportPanel first = withYosys();
        assertThat(first.blocksRadio().isSelected()).isTrue();
        assertThat(first.gatesRadio().isSelected()).isFalse();

        first.gatesRadio().doClick();

        assertThat(preferences.verilogLevel()).isEqualTo(VerilogLevel.BASIC_GATES);
        assertThat(withYosys().gatesRadio().isSelected()).isTrue();
    }

    @Test
    void theHelpIsFoldedAtFirstAndItsCommandFollowsTheLevel() {
        VerilogImportPanel panel = withYosys();
        assertThat(panel.helpPanel().isVisible()).isFalse();
        assertThat(panel.foldToggle().getText()).startsWith("▸").contains("¿Cómo genero el JSON a mano?");

        panel.foldToggle().doClick();

        assertThat(panel.helpPanel().isVisible()).isTrue();
        assertThat(panel.foldToggle().getText()).startsWith("▾");
        assertThat(allText(panel.helpPanel())).contains("fsm -expand").doesNotContain("synth -flatten");
        panel.gatesRadio().doClick();
        assertThat(allText(panel.helpPanel())).contains("synth -flatten").doesNotContain("fsm -expand");
    }

    @Test
    void theHelpCopiesTheShownCommand() {
        VerilogImportPanel panel = withYosys();
        buttons(panel.helpPanel()).stream().filter(button -> "Copiar".equals(button.getText())).findFirst()
                .orElseThrow().doClick();

        assertThat(copied).singleElement().satisfies(command -> assertThat(command).startsWith("yowasp-yosys -p '"));
    }

    @Test
    void chosenFilesCloseTheWindowAndStartTheRunWithTheLevel() {
        VerilogImportPanel panel = withYosys();
        panel.gatesRadio().doClick();
        chosenSources = Optional.of(List.of(Path.of("a.v"), Path.of("b.sv")));

        panel.sourcesButton().doClick();

        assertThat(closed).isEqualTo(1);
        assertThat(started).containsExactly(new VerilogImportPanel.Request(VerilogImportPanel.Kind.SOURCES,
                VerilogLevel.BASIC_GATES, List.of(Path.of("a.v"), Path.of("b.sv"))));
    }

    @Test
    void aCancelledChooserKeepsTheWindowOpenAndStartsNothing() {
        VerilogImportPanel panel = withYosys();

        panel.sourcesButton().doClick();
        panel.jsonButton().doClick();

        assertThat(closed).isZero();
        assertThat(started).isEmpty();
    }

    @Test
    void aChosenJsonClosesTheWindowAndStartsTheJsonImport() {
        VerilogImportPanel panel = withoutYosys();
        chosenJson = Optional.of(Path.of("circuito.json"));

        panel.jsonButton().doClick();

        assertThat(closed).isEqualTo(1);
        assertThat(started).containsExactly(new VerilogImportPanel.Request(VerilogImportPanel.Kind.JSON,
                VerilogLevel.BLOCKS, List.of(Path.of("circuito.json"))));
    }

    @Test
    void changeAsksTheOutsideAndLooksAgain() {
        VerilogImportPanel panel = withYosys();

        panel.changeLink().doClick();

        assertThat(changeRequests).isEqualTo(1);
    }

    @Test
    void onlyCancelAtTheBottomAndItJustCloses() {
        VerilogImportPanel panel = withYosys();

        panel.cancelButton().doClick();

        assertThat(closed).isEqualTo(1);
        assertThat(started).isEmpty();
        assertThat(buttons(panel).stream().map(AbstractButton::getText)).contains("Cancelar", "Importar JSON de Yosys…",
                "Importar archivos .v / .sv…");
    }

    @Test
    void theWindowAnswersToTheEnglishBundleToo() {
        Messages.initialize(Locale.ENGLISH);

        VerilogImportPanel panel = withoutYosys();

        assertThat(panel.sourcesButton().getText()).isEqualTo("Import .v / .sv files…");
        assertThat(panel.statusLine().getText()).isEqualTo("Yosys not found");
        assertThat(panel.cancelButton().getText()).isEqualTo("Cancel");
        assertThat(panel.installLink().getText()).isEqualTo("How to install it");
    }

    @Test
    void theWindowIsNotTallerThanASmallScreenEvenWithTheHelpOpenAndYosysMissing() {
        VerilogImportPanel panel = withoutYosys();
        panel.foldToggle().doClick();
        panel.installLink().doClick();

        assertThat(panel.getPreferredSize().height).isLessThanOrEqualTo(MAXIMUM_WINDOW_HEIGHT);
        assertThat(buttons(panel).stream().filter(JButton.class::isInstance)).isNotEmpty();
    }

    @Test
    void aHintUnderTheFilesButtonSaysToChooseAllFilesButNoTestbench() {
        VerilogImportPanel panel = withYosys();

        assertThat(allText(panel)).contains("Elige todos los archivos del circuito (puedes marcar varios). "
                + "No incluyas el testbench: VSim dibuja el circuito, no lo simula desde Verilog.");
        Messages.initialize(Locale.ENGLISH);
        assertThat(allText(withYosys())).contains("Choose all the circuit's files (you can select several). "
                + "Leave out the testbench: VSim draws the circuit, it does not simulate it from Verilog.");
    }
}
