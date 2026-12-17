package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.CanvasNotice;
import cl.almejo.vsim.ui.theme.ReadableColors;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** The strip over the canvas while a search goes on: where it sits, what it says, its button, light and dark. */
class SearchStripTest {

    private static final String TEXT = "Buscando el próximo cambio de «Lleno»… t = 12.345";

    private JRootPane frame;
    private JPanel canvasArea;
    private SearchStrip strip;
    private Font originalFont;

    @BeforeEach
    void create() throws Exception {
        // another test may have left its restored copy of the tooltip colours as a user default: it would win over
        // the dark theme's own
        UIManager.put("ToolTip.background", null);
        UIManager.put("ToolTip.foreground", null);
        UIManager.setLookAndFeel(new FlatLightLaf());
        originalFont = UIManager.getFont("Label.font");
        frame = new JRootPane();
        canvasArea = new JPanel();
        frame.setContentPane(canvasArea);
        frame.setSize(800, 600);
        frame.getLayeredPane().setSize(800, 600);
        canvasArea.setSize(800, 600);
        strip = new SearchStrip(canvasArea);
    }

    @AfterEach
    void restore() {
        strip.hide();
        Messages.initialize(Messages.SPANISH);
        UIManager.put("Label.font", originalFont);
        UIManager.put("Button.font", originalFont);
        UIManager.put("ToolTip.background", null); // the theme's own again, not a copy of it
        UIManager.put("ToolTip.foreground", null);
    }

    private int stripsShown() {
        int count = 0;
        for (Component component : frame.getLayeredPane().getComponents()) {
            if (component == strip.component()) {
                count++;
            }
        }
        return count;
    }

    private BufferedImage paint() {
        BufferedImage image = new BufferedImage(strip.component().getWidth(), strip.component().getHeight(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.GRAY);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        strip.component().paint(graphics);
        graphics.dispose();
        return image;
    }

    /** What the toolkit tells a canvas when its tab is hidden, shown or moved (no peer exists in a headless test). */
    private void hierarchyChanged(long flags) {
        canvasArea.dispatchEvent(new HierarchyEvent(canvasArea, HierarchyEvent.HIERARCHY_CHANGED, canvasArea,
                canvasArea.getParent(), flags));
    }

    private static void interfaceFont(float size) {
        Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 12).deriveFont(size);
        UIManager.put("Label.font", font);
        UIManager.put("Button.font", font);
    }

    @Test
    void itSitsAtTheTopCentreOfTheCanvasAndHidesAtOnce() {
        strip.show(TEXT, () -> { });

        assertThat(stripsShown()).isEqualTo(1);
        assertThat(strip.text()).isEqualTo(TEXT);
        assertThat(strip.component().getY()).isGreaterThan(0).isLessThan(60);
        assertThat(strip.component().getX() + strip.component().getWidth() / 2).isBetween(399, 401);

        strip.hide();

        assertThat(stripsShown()).isZero();
        strip.hide();
        assertThat(stripsShown()).as("hiding twice is hiding once").isZero();
    }

    @Test
    void showingAgainOnlyChangesTheTextAndTheTimeKeepsMoving() {
        strip.show(TEXT, () -> { });
        strip.show("Buscando el próximo cambio de «Lleno»… t = 12.346", () -> { });

        assertThat(stripsShown()).isEqualTo(1);
        assertThat(strip.text()).endsWith("t = 12.346");
    }

    @Test
    void theButtonStopsTheSearchOnceAndSaysEscToo() {
        AtomicInteger stops = new AtomicInteger();
        strip.show(TEXT, stops::incrementAndGet);

        assertThat(strip.stopButton().getText()).isEqualTo("Detener (Esc)");
        strip.stopButton().doClick();

        assertThat(stops).hasValue(1);
        assertThat(strip.stopButton().isFocusable()).as("the canvas keeps the keyboard").isFalse();
    }

    @Test
    void theButtonOfTheLatestShowIsTheOneThatRuns() {
        AtomicInteger first = new AtomicInteger();
        AtomicInteger second = new AtomicInteger();
        strip.show(TEXT, first::incrementAndGet);
        strip.show(TEXT, second::incrementAndGet);

        strip.stopButton().doClick();

        assertThat(first).hasValue(0);
        assertThat(second).hasValue(1);
    }

    @Test
    void theButtonSpeaksEnglishToo() {
        Messages.initialize(Locale.ENGLISH);
        strip = new SearchStrip(canvasArea);
        strip.show("Looking for the next change of “Lleno”… t = 12,345", () -> { });

        assertThat(strip.stopButton().getText()).isEqualTo("Stop (Esc)");
    }

    @Test
    void theTextReadsAgainstItsBackgroundInLightAndDark() throws Exception {
        for (boolean dark : new boolean[]{false, true}) {
            UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
            strip = new SearchStrip(canvasArea);
            strip.show(TEXT, () -> { });
            BufferedImage image = paint();

            Color inside = new Color(image.getRGB(image.getWidth() / 2, 3));
            assertThat(ReadableColors.contrast(CanvasNotice.toastForeground(), inside))
                    .as(dark ? "dark" : "light").isGreaterThanOrEqualTo(4.5);
            strip.hide();
        }
    }

    @Test
    void itFollowsTheThemeWhenItPaintsNotWhenItWasBuilt() {
        UIManager.put("ToolTip.background", new Color(250, 250, 250));
        strip.show(TEXT, () -> { });
        Color before = new Color(paint().getRGB(strip.component().getWidth() / 2, 3));

        UIManager.put("ToolTip.background", new Color(30, 30, 30));
        Color after = new Color(paint().getRGB(strip.component().getWidth() / 2, 3));

        assertThat(before).isNotEqualTo(after);
    }

    @Test
    void itGrowsWithTheInterfaceSizeAndStaysInsideTheCanvas() {
        interfaceFont(9);
        strip = new SearchStrip(canvasArea);
        strip.show(TEXT, () -> { });
        int smallHeight = strip.component().getHeight();
        int smallWidth = strip.component().getWidth();
        strip.hide();

        interfaceFont(26);
        strip = new SearchStrip(canvasArea);
        strip.show(TEXT, () -> { });

        assertThat(strip.component().getHeight()).isGreaterThan(smallHeight * 2);
        assertThat(strip.component().getWidth()).as("up to the canvas width").isGreaterThan(smallWidth * 3 / 2);
        assertThat(strip.component().getX()).isGreaterThanOrEqualTo(0);
        assertThat(strip.component().getX() + strip.component().getWidth()).isLessThanOrEqualTo(800);
        assertThat(strip.stopButton().getHeight()).isLessThanOrEqualTo(strip.component().getHeight());
    }

    @Test
    void whenTheTextDoesNotFitItWrapsSoTheTimeIsNeverCut() {
        interfaceFont(26);
        canvasArea.setSize(2000, 400);
        strip = new SearchStrip(canvasArea);
        strip.show(TEXT, () -> { });
        int oneLine = strip.component().getHeight();
        strip.hide();

        canvasArea.setSize(900, 400);
        strip = new SearchStrip(canvasArea);
        strip.show(TEXT, () -> { });

        assertThat(strip.component().getHeight()).isGreaterThan(oneLine);
        assertThat(strip.component().getWidth()).isLessThanOrEqualTo(900);
    }

    @Test
    void inANarrowCanvasItNeverRunsPastItsEdges() {
        canvasArea.setSize(300, 400);
        interfaceFont(26);
        strip = new SearchStrip(canvasArea);
        strip.show(TEXT, () -> { });

        assertThat(strip.component().getX()).isGreaterThanOrEqualTo(0);
        assertThat(strip.component().getX() + strip.component().getWidth()).isLessThanOrEqualTo(300);
        assertThat(strip.stopButton().getX() + strip.stopButton().getWidth()).as("the button stays whole")
                .isLessThanOrEqualTo(strip.component().getWidth());
    }

    @Test
    void itIsOverTheCanvasOnlyWhileItsTabIsShownAndComesBackWithIt() {
        strip.show(TEXT, () -> { });
        assertThat(stripsShown()).isEqualTo(1);

        canvasArea.setVisible(false); // another tab was chosen
        hierarchyChanged(HierarchyEvent.SHOWING_CHANGED);
        assertThat(stripsShown()).as("not painted over another circuit").isZero();

        canvasArea.setVisible(true);
        hierarchyChanged(HierarchyEvent.SHOWING_CHANGED);
        assertThat(stripsShown()).isEqualTo(1);
        assertThat(strip.text()).isEqualTo(TEXT);
    }

    @Test
    void shownForTheFirstTimeWhileItsTabIsHiddenItWaitsForTheTab() {
        canvasArea.setVisible(false);
        strip.show(TEXT, () -> { });
        assertThat(stripsShown()).isZero();

        canvasArea.setVisible(true);
        hierarchyChanged(HierarchyEvent.SHOWING_CHANGED);

        assertThat(stripsShown()).isEqualTo(1);
        strip.hide();
        assertThat(stripsShown()).isZero();
    }

    @Test
    void whenItsTabMovesToAnotherWindowTheStripFollowsItsCanvas() {
        strip.show(TEXT, () -> { });
        JRootPane otherWindow = new JRootPane();
        otherWindow.setSize(800, 600);
        otherWindow.getLayeredPane().setSize(800, 600);

        otherWindow.setContentPane(canvasArea);
        hierarchyChanged(HierarchyEvent.PARENT_CHANGED);

        assertThat(frame.getLayeredPane().getComponents()).doesNotContain(strip.component());
        assertThat(otherWindow.getLayeredPane().getComponents()).contains(strip.component());
        strip.hide();
        assertThat(otherWindow.getLayeredPane().getComponents()).doesNotContain(strip.component());
    }
}
