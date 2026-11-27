package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.app.RecordingKeyDispatchers;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.capture.CaptureButtonExtension;
import cl.almejo.vsim.ui.export.ExportChoice;
import cl.almejo.vsim.ui.export.ExportImageExtension;
import cl.almejo.vsim.ui.print.ExportPdfExtension;
import cl.almejo.vsim.ui.print.PdfExportDialog;
import cl.almejo.vsim.ui.sheets.SheetAnchors;
import cl.almejo.vsim.ui.window.EditorExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import javax.swing.Action;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.KeyEventDispatcher;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static cl.almejo.vsim.ui.UiTestSupport.layOut;
import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exportar imagen, Imprimir, Exportar PDF and Copiar captura on a machine's tab take the diagram only (no waves, no
 * test table, never the hidden pins-only body).
 */
class MachineExportToolsTest {

    @TempDir
    Path directory;

    private final List<BufferedImage> copied = new ArrayList<>();
    private final List<PdfExportDialog> presented = new ArrayList<>();
    private MachineViewFixture fixture;

    @BeforeEach
    void open() {
        ExportChoice choice = new ExportChoice(directory.resolve("diagram.png"), ExportChoice.Format.PNG, 1, false);
        fixture = new MachineViewFixture(directory, extensions -> {
            List<EditorExtension> adapted = new ArrayList<>(extensions.stream()
                    .filter(extension -> !(extension instanceof ExportImageExtension)
                            && !(extension instanceof ExportPdfExtension)
                            && !(extension instanceof CaptureButtonExtension)).toList());
            adapted.add(new ExportImageExtension((parent, start, name, scale, background, stickyNotes) ->
                    Optional.of(choice), (parent, message) -> { }));
            adapted.add(new ExportPdfExtension(new PdfExportDialog.Collaborators(
                    (pages, target, progress) -> CompletableFuture.completedFuture(null),
                    (parent, start, name) -> Optional.empty(), (parent, message) -> true, (parent, message) -> { },
                    action -> new Timer(Integer.MAX_VALUE, null), Runnable::run),
                    (parent, dialog) -> presented.add(dialog), Clock.systemUTC(), new SheetAnchors()));
            adapted.add(new CaptureButtonExtension(copied::add, ManualFrameTicker::new, () -> 1_000L,
                    candidate -> false, new RecordingKeyDispatchers(new ArrayList<KeyEventDispatcher>()),
                    (owner, source) -> false));
            return adapted;
        });
        layOut(fixture.view);
    }

    @AfterEach
    void close() {
        presented.forEach(PdfExportDialog::dispose);
        fixture.close();
    }

    private Action action(String id) {
        return fixture.view.shortcutActions().get(id);
    }

    private static int inkPixels(BufferedImage image, Color background) {
        int ink = 0;
        for (int pixelY = 0; pixelY < image.getHeight(); pixelY++) {
            for (int pixelX = 0; pixelX < image.getWidth(); pixelX++) {
                if (image.getRGB(pixelX, pixelY) != background.getRGB()) {
                    ink++;
                }
            }
        }
        return ink;
    }

    @Test
    void exportingTheImageWritesTheDiagramNotTheBody() throws IOException {
        assertThat(action("file.exportImage").isEnabled()).isTrue();

        perform(action("file.exportImage"));

        BufferedImage image = ImageIO.read(Files.newInputStream(directory.resolve("diagram.png")));
        // three states 160 apart, each 80 across: the diagram is over 400 px wide, a pins-only body is a few cells
        assertThat(image.getWidth()).isGreaterThanOrEqualTo(400);
        assertThat(image.getHeight()).isGreaterThanOrEqualTo(80);
        Color background = new Color(image.getRGB(0, 0));
        assertThat(inkPixels(image, background)).isGreaterThan(1_000);
    }

    @Test
    void exportingThePdfOpensTheDialogOnTheDiagram() {
        assertThat(action("file.exportPdf").isEnabled()).isTrue();

        perform(action("file.exportPdf"));

        assertThat(presented).hasSize(1);
    }

    @Test
    void theDiagramOfAnEmptyMachineHasNothingToExport() {
        fixture.canvas.edit(machine -> new StateMachine(List.of(), List.of(), Optional.empty(), machine.inputNames(),
                machine.outputNames(), false, false, StateMachine.EDGE_FALLING, List.of()));

        assertThat(action("file.exportImage").isEnabled()).isFalse();
        assertThat(action("file.exportPdf").isEnabled()).isFalse();
        assertThat(action("file.print").isEnabled()).isFalse();
    }

    @Test
    void copyingTheCaptureOfTheVisibleCircuitCopiesTheDiagram() {
        fixture.preferences.setSplitButtonMode("capture", "visibleCircuit");
        layOut(fixture.view);

        perform(action("edit.copyCapture"));

        assertThat(copied).hasSize(1);
        BufferedImage image = copied.get(0);
        assertThat(image.getWidth()).isEqualTo(fixture.canvas.getParent().getWidth());
        assertThat(inkPixels(image, new Color(image.getRGB(0, 0)))).isGreaterThan(1_000);
    }
}
