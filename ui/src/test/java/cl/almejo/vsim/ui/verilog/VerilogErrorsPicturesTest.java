package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.YosysMessage;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.DialogButtons;
import cl.almejo.vsim.ui.theme.FlatLafInstaller;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pictures of the Yosys errors dialog, to look at it (not a check of pixels):
 * {@code VSIM_VERILOG_ERRORS_PICTURES=/some/folder ./gradlew :ui:test --tests '*VerilogErrorsPicturesTest'} writes
 * {@code errores-<language>-<theme>-<state>.png} there.
 */
class VerilogErrorsPicturesTest {

    private static final String FOLDER_VARIABLE = "VSIM_VERILOG_ERRORS_PICTURES";
    private static final String LOG = String.join("\n", "-- Executing script file `<inline>' --",
            "1. Executing Verilog-2005 frontend: con-error.v", "Parsing SystemVerilog input from `con-error.v' to AST representation.",
            "con-error.v:5: ERROR: syntax error, unexpected ';'", "", "ERROR: Parser error in line con-error.v:5", "");

    private LookAndFeel original;

    @AfterEach
    void restore() throws Exception {
        if (original != null) {
            UIManager.setLookAndFeel(original);
        }
    }

    private static List<YosysMessage> errors(int count) {
        return List.of(new YosysMessage(Optional.of("con-error.v"), OptionalInt.of(5), "syntax error, unexpected ';'"),
                new YosysMessage(Optional.of("semaforo.v"), OptionalInt.of(12),
                        "Module `\\hoja' referenced in module `\\cruce' in cell `\\h' is not part of the design."),
                new YosysMessage(Optional.empty(), OptionalInt.empty(), "Parser error in the design")).subList(0, count);
    }

    private static void layoutDeep(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container inner) {
                layoutDeep(inner);
            }
        }
    }

    /** The panel as the dialog has it: scrolling content over the «Cerrar» row. */
    private static BufferedImage picture(VerilogErrorsPanel panel) {
        JPanel content = new JPanel(new BorderLayout());
        content.add(DialogButtons.scrolling(panel), BorderLayout.CENTER);
        content.add(DialogButtons.row(new JButton(Messages.text(VerilogImportTexts.ERRORS_CLOSE))), BorderLayout.SOUTH);
        Dimension size = content.getPreferredSize();
        content.setSize(size);
        layoutDeep(content);
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(UIManager.getColor("Panel.background"));
        graphics.fillRect(0, 0, size.width, size.height);
        content.paint(graphics);
        graphics.dispose();
        return image;
    }

    private void keep(Locale language, boolean dark, int count) throws Exception {
        keep(language, dark, errors(count), LOG, String.valueOf(count));
    }

    private void keep(Locale language, boolean dark, List<YosysMessage> messages, String log, String name)
            throws Exception {
        Messages.initialize(language);
        original = UIManager.getLookAndFeel();
        UIManager.setLookAndFeel(FlatLafInstaller.lookAndFeel("linux", dark));
        VerilogErrorsPanel panel = new VerilogErrorsPanel(messages, log);
        BufferedImage folded = picture(panel);
        panel.showOutputButton().doClick();
        BufferedImage unfolded = picture(panel);
        assertThat(unfolded.getHeight()).isGreaterThan(folded.getHeight());
        String folder = System.getenv(FOLDER_VARIABLE);
        if (folder != null && !folder.isBlank()) {
            Path directory = Files.createDirectories(Path.of(folder));
            String base = "errores-" + language.getLanguage() + "-" + (dark ? "oscuro" : "claro") + "-" + name;
            ImageIO.write(folded, "png", directory.resolve(base + "-plegado.png").toFile());
            ImageIO.write(unfolded, "png", directory.resolve(base + "-abierto.png").toFile());
        }
    }

    @Test
    void oneErrorLightAndDarkInBothLanguages() throws Exception {
        keep(Messages.SPANISH, false, 1);
        keep(Messages.SPANISH, true, 1);
        keep(Locale.ENGLISH, false, 1);
    }

    @Test
    void threeErrorsLightAndDark() throws Exception {
        keep(Messages.SPANISH, false, 3);
        keep(Locale.ENGLISH, true, 3);
    }

    private static final String MISSING_LOG = String.join("\n", "1. Executing Slang frontend.",
            "factorial.sv:17: ERROR: unknown module 'serial_multiplier'",
            "ERROR: Design elaboration failed; see full log for details", "");
    private static final String CRASH_LOG = String.join("\n", "wasmtime._trap.Trap: error while executing at wasm backtrace:",
            "   14: 0x101d469 - yosys.wasm!slang_frontend::Switch::lower(slang_frontend::NetlistContext&)",
            "note: using the `WASMTIME_BACKTRACE_DETAILS=1` environment variable may show more debugging information",
            "", "Caused by:", "    wasm trap: call stack exhausted", "");

    @Test
    void theMissingModuleAndTheCrashInBothLanguagesAndThemes() throws Exception {
        List<YosysMessage> missing = List.of(YosysMessage.missingModule(Optional.of("factorial.sv"),
                OptionalInt.of(17), "serial_multiplier"));
        List<YosysMessage> crash = List.of(YosysMessage.crashed());
        for (Locale language : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            for (boolean dark : List.of(false, true)) {
                keep(language, dark, missing, MISSING_LOG, "modulo-que-falta");
                keep(language, dark, crash, CRASH_LOG, "se-cayo");
            }
        }
    }
}
