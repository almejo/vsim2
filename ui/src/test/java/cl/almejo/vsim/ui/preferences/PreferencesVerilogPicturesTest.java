package cl.almejo.vsim.ui.preferences;

import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.theme.FlatLafInstaller;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pictures of Preferencias ▸ Verilog, light and dark, in Spanish and English, to look at it (not a check of pixels):
 * {@code VSIM_VERILOG_PREFERENCES_PICTURES=/some/folder ./gradlew :ui:test --tests '*PreferencesVerilogPicturesTest'}
 * writes {@code preferencias-<language>-<theme>.png} there.
 */
class PreferencesVerilogPicturesTest {

    private static final String FOLDER_VARIABLE = "VSIM_VERILOG_PREFERENCES_PICTURES";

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

    private void take(Locale language, boolean dark) throws Exception {
        Messages.initialize(language);
        UIManager.setLookAndFeel(FlatLafInstaller.lookAndFeel("linux", dark));
        PreferencesPanel panel = PreferencesDialog.panel(AppPreferences.inMemory(),
                (parent, current) -> Optional.empty(), Optional.empty(), Optional.of("verilog"));
        try {
            Dimension size = panel.getPreferredSize();
            panel.setSize(size);
            layoutDeep(panel);
            BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = image.createGraphics();
            graphics.setColor(UIManager.getColor("Panel.background"));
            graphics.fillRect(0, 0, size.width, size.height);
            panel.paint(graphics);
            graphics.dispose();
            assertThat(panel.selectedGroupId()).isEqualTo("verilog");
            keep(language, dark, image);
        } finally {
            panel.dispose();
        }
    }

    private static void keep(Locale language, boolean dark, BufferedImage image) throws IOException {
        String folder = System.getenv(FOLDER_VARIABLE);
        if (folder != null && !folder.isBlank()) {
            Path directory = Files.createDirectories(Path.of(folder));
            ImageIO.write(image, "png", directory.resolve("preferencias-" + language.getLanguage() + "-"
                    + (dark ? "oscuro" : "claro") + ".png").toFile());
        }
    }

    @Test
    void picturesOfTheVerilogGroup() throws Exception {
        take(Messages.SPANISH, false);
        take(Messages.SPANISH, true);
        take(Locale.ENGLISH, false);
        take(Locale.ENGLISH, true);
    }
}
