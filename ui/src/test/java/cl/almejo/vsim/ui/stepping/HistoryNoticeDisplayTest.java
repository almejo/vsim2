package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.panels.CanvasNotice;
import cl.almejo.vsim.ui.panels.StatusBar;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.Timer;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The notices of «volver atrás»: in the status bar, kept there, and as a banner over the circuit. Never a window. */
class HistoryNoticeDisplayTest {

    private static final String DISCARDED = "Cambiaste una entrada: se descartó la historia posterior";

    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private final List<Runnable> statusExpirations = new ArrayList<>();
    private final StatusBar statusBar = new StatusBar(expire -> {
        statusExpirations.add(expire);
        return new Timer(Integer.MAX_VALUE, event -> expire.run());
    });
    private final JRootPane root = new JRootPane();
    private final JPanel canvasArea = new JPanel();
    private boolean areaShown = true;
    private HistoryNoticeDisplay display;

    @BeforeEach
    void create() {
        root.setContentPane(canvasArea);
        root.setSize(800, 600);
        root.doLayout();
        root.getLayeredPane().setSize(800, 600);
        canvasArea.setSize(800, 600);
        display = new HistoryNoticeDisplay(statusBar, canvasArea, () -> areaShown, () -> ticker, ticker::now,
                () -> true);
    }

    @AfterEach
    void dispose() {
        display.dispose();
        statusBar.dispose();
    }

    private Optional<CanvasNotice> banner() {
        for (Component component : root.getLayeredPane().getComponents()) {
            if (component instanceof CanvasNotice notice) {
                return Optional.of(notice);
            }
        }
        return Optional.empty();
    }

    @Test
    void aNoticeIsSaidInTheStatusBarWhereTheSelectionDoesNotHideItAndAsABannerAtTheTopOfTheCircuit() {
        display.show(DISCARDED);
        statusBar.showSelection(1);

        assertThat(statusBar.text()).isEqualTo(DISCARDED);
        assertThat(banner()).map(CanvasNotice::text).contains(DISCARDED);
        CanvasNotice banner = banner().orElseThrow();
        assertThat(banner.getY()).as("at the top").isLessThan(canvasArea.getHeight() / 2);
        int centre = banner.getX() + banner.getWidth() / 2;
        assertThat(centre).as("centred").isBetween(canvasArea.getWidth() / 2 - 1, canvasArea.getWidth() / 2 + 1);
        assertThat(banner.isFocusable()).as("it never takes the keyboard").isFalse();
    }

    @Test
    void theBannerGoesByItselfAfterAboutFourSeconds() {
        display.show(DISCARDED);

        ticker.advance(StatusBar.NOTICE_MILLISECONDS - 100);
        assertThat(banner()).isPresent();
        ticker.advance(200);

        assertThat(banner()).isEmpty();
    }

    @Test
    void aNewerNoticeReplacesTheBannerAndDisposeTakesItAway() {
        display.show(DISCARDED);
        display.show("Editaste el circuito: se borró la historia para volver atrás");

        assertThat(banner()).map(CanvasNotice::text).contains("Editaste el circuito: se borró la historia para volver"
                + " atrás");
        display.dispose();
        assertThat(banner()).isEmpty();
    }

    @Test
    void aCircuitNotOnScreenSaysItInItsStatusBarOnly() {
        areaShown = false;

        display.show(DISCARDED);

        assertThat(banner()).isEmpty();
        assertThat(statusBar.text()).isEqualTo(DISCARDED);
    }
}
