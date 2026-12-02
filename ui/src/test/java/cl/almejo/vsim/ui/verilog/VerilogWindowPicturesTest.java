package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.theme.FlatLafInstaller;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import javax.swing.JRootPane;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pictures of the import window in its states, to look at it (not a check of pixels):
 * {@code VSIM_VERILOG_WINDOW_PICTURES=/some/folder ./gradlew :ui:test --tests '*VerilogWindowPicturesTest'} writes
 * {@code ventana-<state>.png} there.
 */
class VerilogWindowPicturesTest {

    private static final String FOLDER_VARIABLE = "VSIM_VERILOG_WINDOW_PICTURES";
    private static final Function<String, Optional<Path>> FINDS_YOSYS = name -> name.equals("yowasp-yosys")
            ? Optional.of(Path.of("/home/ana/.local/bin/yowasp-yosys")) : Optional.empty();
    private static final Function<String, Optional<Path>> FINDS_NOTHING = name -> Optional.empty();

    private LookAndFeel original;

    @BeforeEach
    void lightLook() throws Exception {
        Messages.initialize(Messages.SPANISH);
        original = UIManager.getLookAndFeel();
        UIManager.setLookAndFeel(FlatLafInstaller.lookAndFeel("linux", false));
    }

    @AfterEach
    void restore() throws Exception {
        UIManager.setLookAndFeel(original);
    }

    private static VerilogImportPanel panel(Function<String, Optional<Path>> which) {
        YosysProbe probe = new YosysProbe(which,
                new FakeYosysLauncher((command, directory) -> "Yosys 0.71 (git sha1 b4c586fd3)\n"), Runnable::run,
                Runnable::run);
        VerilogImportPanel.Actions actions = new VerilogImportPanel.Actions() {
            @Override
            public Optional<List<Path>> chooseSources(Component parent) {
                return Optional.empty();
            }

            @Override
            public Optional<Path> chooseJson(Component parent) {
                return Optional.empty();
            }

            @Override
            public void changeYosys(Component parent, Runnable afterwards) {
            }

            @Override
            public void copy(String text) {
            }
        };
        return new VerilogImportPanel(AppPreferences.inMemory(), probe, actions, request -> { }, () -> { });
    }

    /** The panel in a root pane, as in its window: that is what makes the primary button look like one. */
    private static JRootPane inWindow(VerilogImportPanel panel) {
        JRootPane root = new JRootPane();
        root.setContentPane(panel);
        return root;
    }

    private static void layoutDeep(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container inner) {
                layoutDeep(inner);
            }
        }
    }

    private static BufferedImage picture(Container content) {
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

    private static boolean hasInk(BufferedImage image) {
        int background = image.getRGB(0, 0);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != background) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void keep(String state, BufferedImage image) throws IOException {
        String folder = System.getenv(FOLDER_VARIABLE);
        if (folder != null && !folder.isBlank()) {
            Path directory = Files.createDirectories(Path.of(folder));
            ImageIO.write(image, "png", directory.resolve("ventana-" + state + ".png").toFile());
        }
    }

    @Test
    void theWindowWithYosysFound() throws IOException {
        BufferedImage image = picture(inWindow(panel(FINDS_YOSYS)));

        assertThat(hasInk(image)).isTrue();
        keep("con-yosys", image);
    }

    @Test
    void theWindowWithYosysMissing() throws IOException {
        BufferedImage image = picture(inWindow(panel(FINDS_NOTHING)));

        assertThat(hasInk(image)).isTrue();
        keep("sin-yosys", image);
    }

    @Test
    void theWindowWithYosysMissingAndTheInstallTextAndTheHelpOpen() throws IOException {
        VerilogImportPanel window = panel(FINDS_NOTHING);
        window.installLink().doClick();
        window.foldToggle().doClick();
        window.gatesRadio().doClick();

        BufferedImage image = picture(inWindow(window));

        assertThat(hasInk(image)).isTrue();
        keep("sin-yosys-ayuda", image);
    }

    @Test
    void theWindowWithYosysFoundAndTheHelpOpen() throws IOException {
        VerilogImportPanel window = panel(FINDS_YOSYS);
        window.foldToggle().doClick();

        BufferedImage image = picture(inWindow(window));

        assertThat(hasInk(image)).isTrue();
        keep("con-yosys-ayuda", image);
    }

    @Test
    void theCommandPanelAfterATest() throws IOException {
        YosysProbe probe = new YosysProbe(FINDS_YOSYS, new FakeYosysLauncher((command, directory) -> "Yosys 0.71\n"),
                Runnable::run, Runnable::run);
        YosysCommandPanel command = new YosysCommandPanel(probe, "docker run --rm yosys", Runnable::run,
                Runnable::run);
        command.testButton().doClick();

        BufferedImage image = picture(command);

        assertThat(hasInk(image)).isTrue();
        keep("cambiar", image);
    }
}
