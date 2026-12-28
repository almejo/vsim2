package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.export.CircuitImage;
import cl.almejo.vsim.ui.export.ImageExport;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.paint.PixelScreens;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.jfree.pdf.PDFDocument;
import org.jfree.pdf.PDFGraphics2D;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cl.almejo.vsim.ui.UiTestSupport.onEventThread;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.canvas.CanvasDragSupport.paint;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A view keeps the picture of each pixel screen it shows and lets go of it with the part or when it is hidden; an
 * export keeps none and has the image in it, pixel by pixel.
 */
class CircuitRendererPixelScreenTest {

    private static final int WHITE = 0xFFFFFF;
    private static final int BLACK = 0x000000;
    private static final int COLOUR = 0xFFFFFF;
    /** A pixel is 4 document pixels with 2 in a grid unit. */
    private static final int PIXEL = 4;

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final OpenDocument openDocument = OpenDocument.createEmpty(registry);
    private final PainterRegistry painters = PainterRegistry.standard();
    private final CircuitRenderer renderer = new CircuitRenderer(openDocument.registry(), painters,
            ColorScheme.LIGHT);
    private final CircuitCanvas canvas = new CircuitCanvas(openDocument, renderer, new CanvasHost() {
        @Override
        public void showContextMenu(CircuitCanvas source, Optional<DocumentElement> target, Point2D screenPosition) {
        }

        @Override
        public void configure(Component component) {
        }
    });
    private final PixelScreens screen = PixelScreens.of(32, 32, 1, 2).write(0, 0, 1).write(31, 5, 1);
    private Component component;
    private SimulationSnapshot snapshot;

    @BeforeEach
    void showAScreenWithTwoPixels() {
        canvas.setSize(800, 600);
        component = place(openDocument, StandardComponentTypes.PIXEL_SCREEN, 4, 4, Map.of(PixelScreenTypes.SCALE,
                "2"));
        show(screen.state());
    }

    @AfterEach
    void close() {
        canvas.dispose();
        openDocument.close();
    }

    private void show(VisibleState state) {
        snapshot = new SimulationSnapshot(1, openDocument.netlistToken(), 0, true, Map.of(),
                Map.of(component.id().value(), state), List.of(), Optional.empty());
        canvas.display(snapshot);
    }

    private CircuitImage export() {
        return CircuitImage.of(openDocument.document(), openDocument.netlist(), openDocument.netlistToken(), snapshot,
                openDocument.registry(), painters, ColorScheme.LIGHT, Optional.empty()).orElseThrow();
    }

    /** The colour in the middle of pixel ({@code column}, {@code row}) of an export at {@code scale}. */
    private static int colourAt(BufferedImage image, CircuitImage export, int column, int row, double scale) {
        double left = (4 + 1 - export.gridBounds().x()) * 8 + (column + 0.5) * PIXEL;
        double top = (4 + 1 - export.gridBounds().y()) * 8 + (row + 0.5) * PIXEL;
        return image.getRGB((int) (left * scale), (int) (top * scale)) & COLOUR;
    }

    private static void assertTheTwoPixels(BufferedImage image, CircuitImage export, double scale) {
        assertThat(colourAt(image, export, 0, 0, scale)).isEqualTo(WHITE);
        assertThat(colourAt(image, export, 31, 5, scale)).isEqualTo(WHITE);
        assertThat(colourAt(image, export, 1, 0, scale)).isEqualTo(BLACK);
        assertThat(colourAt(image, export, 31, 26, scale)).as("not upside down").isEqualTo(BLACK);
        assertThat(colourAt(image, export, 0, 31, scale)).isEqualTo(BLACK);
    }

    @Test
    void theViewKeepsOnePictureAndADeletedScreenFreesIt() {
        paint(canvas);
        show(screen.write(4, 4, 1).state());
        paint(canvas);
        assertThat(renderer.pixelScreenPictures()).isEqualTo(1);
        openDocument.document().remove(component.id());
        paint(canvas);
        assertThat(renderer.pixelScreenPictures()).isZero();
    }

    @Test
    void aHiddenTabFreesItsPicturesAndPaintsThemAgainWhenShown() {
        onEventThread(() -> { // where the canvas's own frames cannot come in between
            paint(canvas);
            canvas.addNotify();
            canvas.display(snapshot); // added, it took the simulation's own, which may have no image yet
            canvas.showingChanged(false);
            assertThat(renderer.pixelScreenPictures()).isZero();
            paint(canvas);
            assertThat(renderer.pixelScreenPictures()).isEqualTo(1);
        });
    }

    @Test
    void aPngHasTheImageAndKeepsNoPicture() throws IOException {
        CircuitImage export = export();
        assertTheTwoPixels(ImageExport.pngPixels(export, 1), export, 1);
        assertTheTwoPixels(ImageExport.pngPixels(export, 3), export, 3);
        assertThat(renderer.pixelScreenPictures()).isZero();
    }

    @Test
    void anSvgHasTheImageInIt() throws IOException {
        Matcher image = Pattern.compile("<image[^>]*data:image/png;base64,([^']*)'[^>]*>")
                .matcher(ImageExport.svgDocument(export()));
        assertThat(image.find()).isTrue();
        BufferedImage embedded = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(image.group(1))));
        int side = embedded.getWidth() / 32;
        assertThat(side).as("drawn larger, so a viewer that smooths it keeps its edges").isGreaterThanOrEqualTo(4);
        assertThat(embedded.getRGB(side - 1, side - 1) & COLOUR).isEqualTo(WHITE);
        assertThat(embedded.getRGB(side, 0) & COLOUR).isEqualTo(BLACK);
        assertThat(embedded.getRGB(31 * side, 5 * side) & COLOUR).isEqualTo(WHITE);
    }

    @Test
    void aPdfHasTheImageTheRightWayUp() throws IOException {
        CircuitImage export = export();
        PDFDocument document = new PDFDocument();
        PDFGraphics2D graphics = document.createPage(new Rectangle(export.width(1), export.height(1)))
                .getGraphics2D();
        export.paint(graphics, 1, PaintPolicy.print(false));
        try (org.apache.pdfbox.pdmodel.PDDocument read = Loader.loadPDF(document.getPDFBytes())) {
            assertTheTwoPixels(new PDFRenderer(read).renderImage(0, 2), export, 2);
        }
    }
}
