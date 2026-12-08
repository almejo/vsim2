package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.OnTheSwingThread;
import cl.almejo.vsim.ui.app.Application;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.library.LibraryService;
import cl.almejo.vsim.ui.library.SwingLibraryDialogs;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.LeftColumn;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Rectangle;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Muéstrame dónde»: each page's target is found in a full editor view, a target that is not on screen says why, and
 * the orange ring blinks three times on a fake clock and goes.
 */
@ExtendWith(OnTheSwingThread.class)
class TutorialTargetsTest {

    private static final int BLINK_MILLISECONDS = TutorialTargets.BLINK_MILLISECONDS;

    @TempDir
    Path directory;

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private LibraryService service;
    private OpenDocument document;
    private EditorView view;
    private JRootPane root;
    private boolean animations = true;
    private TutorialTargets targets;

    @BeforeEach
    void aFullViewInAWindowSizedRoot() {
        Messages.initialize(Messages.SPANISH);
        preferences.setLibraryDirectory(Optional.of(directory.resolve("library")));
        ComponentLibrary library = new ComponentLibrary();
        service = new LibraryService(preferences, library, StandardComponentTypes.registry(), Runnable::run);
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                preferences, library, Application.editorExtensions(service, SwingLibraryDialogs.INSTANCE));
        document = OpenDocument.createEmpty(StandardComponentTypes.registry());
        view = new EditorView(document, services, NO_WINDOW);
        root = new JRootPane();
        root.setJMenuBar(view.menuBar());
        JPanel content = new JPanel(new BorderLayout());
        content.add(view.toolBar(), BorderLayout.NORTH);
        content.add(view, BorderLayout.CENTER);
        root.setContentPane(content);
        root.setSize(1200, 800);
        UiTestSupport.layOut(root);
        targets = new TutorialTargets(() -> view, ticker, ticker::now, () -> animations);
    }

    @AfterEach
    void close() {
        targets.dispose();
        view.dispose();
        document.close();
        service.close();
    }

    private static TutorialPage page(int number) {
        return TutorialPages.ALL.get(number - 1);
    }

    private Optional<TutorialRing> ring() {
        for (Component child : root.getLayeredPane().getComponents()) {
            if (child instanceof TutorialRing ring) {
                return Optional.of(ring);
            }
        }
        return Optional.empty();
    }

    @Test
    void everyPagesTargetIsFoundAndOnScreenInAFullView() {
        for (TutorialPage each : TutorialPages.ALL) {
            assertThat(NewsTargets.find(view, each.targetId())).as(each.targetId()).isPresent();
            assertThat(targets.reasonWhyNot(each)).as(each.targetId()).isEmpty();
        }
    }

    @Test
    void theSimulationPageNamesTheStartPauseRestartAndStepButtons() {
        assertThat(NewsTargets.findAll(view, NewsTargets.TOOLBAR_SIMULATION)).hasSize(4);
    }

    @Test
    void aFoldedPaletteIsNotOnScreenAndTheReasonSaysHowToBringItBack() {
        view.leftColumn().setFolded(LeftColumn.Section.PALETTE, true);
        UiTestSupport.layOut(root);

        assertThat(targets.reasonWhyNot(page(1))).contains(Messages.text("tutorial.where.palette"));
        assertThat(Messages.text("tutorial.where.palette")).contains("Ver").contains("Paleta");
        assertThat(targets.reasonWhyNot(page(2))).isEmpty();
    }

    @Test
    void aTargetOutOfTheWindowSaysItIsNotShown() {
        root.getJMenuBar().setVisible(false);

        assertThat(targets.reasonWhyNot(page(5))).contains(Messages.text("tutorial.where.missing"));
    }

    @Test
    void simulationButtonsThatDoNotFitTheBarSayWhere() {
        view.toolBar().setVisible(false);

        assertThat(targets.reasonWhyNot(page(3))).contains(Messages.text("tutorial.where.toolbar"));
        assertThat(Messages.text("tutorial.where.toolbar")).contains("»");
    }

    @Test
    void theRingBlinksThreeTimesAndGoes() {
        targets.blink(page(2));
        assertThat(ring()).isPresent();
        assertThat(ring().orElseThrow().isLit()).isTrue();

        int risingEdges = 1;
        boolean lit = true;
        for (int step = 0; step < TutorialTargets.BLINKS * BLINK_MILLISECONDS / 16 - 2; step++) {
            ticker.advance(16);
            boolean now = ring().map(TutorialRing::isLit).orElse(false);
            if (now && !lit) {
                risingEdges++;
            }
            lit = now;
        }

        assertThat(risingEdges).isEqualTo(TutorialTargets.BLINKS);
        ticker.advance(2 * BLINK_MILLISECONDS);
        assertThat(ring()).isEmpty();
        assertThat(ticker.isRunning()).isFalse();
        assertThat(targets.isBlinking()).isFalse();
    }

    @Test
    void theRingGoesAroundTheTargetAndFollowsAllTheSimulationButtons() {
        targets.blink(page(3));

        assertThat(ring().orElseThrow().rings()).hasSize(4);
        NewsTargets.findAll(view, NewsTargets.TOOLBAR_SIMULATION).forEach(button ->
                assertThat(ring().orElseThrow().rings()).anyMatch(ringBounds ->
                        ringBounds.contains(javax.swing.SwingUtilities.convertRectangle(button.getParent(),
                                button.getBounds(), root.getLayeredPane()))));
    }

    @Test
    void anEmptyCanvasIsRingedWhole() {
        targets.blink(page(2));

        Rectangle canvas = SwingUtilities.convertRectangle(view.canvas(), view.canvas().getVisibleRect(),
                root.getLayeredPane());
        assertThat(ring().orElseThrow().rings()).singleElement()
                .satisfies(ringBounds -> assertThat(ringBounds.contains(canvas)).isTrue());
    }

    @Test
    void theCanvasPageRingsThePartsWhenThereAreAny() {
        CircuitDocument circuit = document.document();
        circuit.add(StandardComponentTypes.registry().require(StandardComponentTypes.SWITCH)
                .newComponent(circuit.newComponentId(), new GridPoint(2, 4), Rotation.R0, Map.of(), "A"));
        UiTestSupport.layOut(root);

        targets.blink(page(2));

        Rectangle canvas = SwingUtilities.convertRectangle(view.canvas(), view.canvas().getVisibleRect(),
                root.getLayeredPane());
        Rectangle ringBounds = ring().orElseThrow().rings().get(0);
        assertThat(canvas.contains(ringBounds)).as("inside the canvas").isTrue();
        assertThat(ringBounds.width).as("around the switch, not the whole canvas").isLessThan(canvas.width / 2);
    }

    @Test
    void withAnimationsOffTheRingStaysStillWhileItShowsAndThenGoes() {
        animations = false;
        targets.blink(page(1));

        for (int step = 0; step < 2 * BLINK_MILLISECONDS / 16; step++) {
            ticker.advance(16);
            assertThat(ring().orElseThrow().isLit()).isTrue();
        }
        ticker.advance(2 * BLINK_MILLISECONDS);
        assertThat(ring()).isEmpty();
    }

    @Test
    void pressingAgainRestartsTheRingInsteadOfAddingAnother() {
        targets.blink(page(2));
        ticker.advance(BLINK_MILLISECONDS);
        targets.blink(page(4));

        assertThat(root.getLayeredPane().getComponentsInLayer(TutorialTargets.LAYER))
                .filteredOn(TutorialRing.class::isInstance).hasSize(1);
    }

    @Test
    void aTargetThatIsNotOnScreenGetsNoRing() {
        view.leftColumn().setFolded(LeftColumn.Section.PALETTE, true);
        UiTestSupport.layOut(root);

        targets.blink(page(1));

        assertThat(ring()).isEmpty();
    }

    @Test
    void disposingTakesTheRingAway() {
        targets.blink(page(2));

        targets.dispose();

        assertThat(ring()).isEmpty();
        assertThat(ticker.isRunning()).isFalse();
    }
}
