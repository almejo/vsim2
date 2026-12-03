package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.theme.FlatLafInstaller;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import javax.swing.JPanel;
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
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pictures of the unfolded help, light and dark, in Spanish and English, to look at it (not a check of pixels):
 * {@code VSIM_VERILOG_HELP_PICTURES=/some/folder ./gradlew :ui:test --tests '*VerilogHelpPicturesTest'} writes
 * {@code ayuda-<language>-<theme>.png} there.
 */
class VerilogHelpPicturesTest {

    private static final String FOLDER_VARIABLE = "VSIM_VERILOG_HELP_PICTURES";

    private LookAndFeel original;

    @BeforeEach
    void remember() {
        original = UIManager.getLookAndFeel();
    }

    @AfterEach
    void restore() throws Exception {
        UIManager.setLookAndFeel(original);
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

    private void take(Locale language, boolean dark) throws Exception {
        Messages.initialize(language);
        UIManager.setLookAndFeel(FlatLafInstaller.lookAndFeel("linux", dark));
        JPanel margin = new JPanel(new java.awt.BorderLayout());
        margin.setBorder(javax.swing.BorderFactory.createEmptyBorder(16, 16, 16, 16));
        margin.add(new VerilogHelpPanel(text -> { }, VerilogLevel.BASIC_GATES));

        BufferedImage image = picture(margin);

        assertThat(image.getWidth()).isPositive();
        String folder = System.getenv(FOLDER_VARIABLE);
        if (folder != null && !folder.isBlank()) {
            Path directory = Files.createDirectories(Path.of(folder));
            ImageIO.write(image, "png", directory.resolve("ayuda-" + language.getLanguage() + "-"
                    + (dark ? "oscuro" : "claro") + ".png").toFile());
        }
    }

    @Test
    void picturesOfTheHelp() throws Exception {
        take(Messages.SPANISH, false);
        take(Messages.SPANISH, true);
        take(Locale.ENGLISH, false);
        take(Locale.ENGLISH, true);
    }
}
