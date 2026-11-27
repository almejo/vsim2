package cl.almejo.vsim.ui.print;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.export.ContentPicture;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.TextFont;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a view shows instead of its circuit (a machine's diagram) goes to the PDF and the printer as the circuit does:
 * the capture holds its picture, «Todo» is its area, and the sheets paint it (in black and white when asked).
 */
class PrintContentPictureTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-20T15:30:00Z"), ZoneOffset.UTC);
    private static final int WIDTH_UNITS = 40;
    private static final int HEIGHT_UNITS = 20;

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final List<Boolean> monochromePaints = new ArrayList<>();

    /** A picture 40 × 20 grid units (320 × 160 pixels) that fills its left half in black. */
    private final ContentPicture picture = new ContentPicture() {
        @Override
        public Bounds gridBounds() {
            return new Bounds(0, 0, WIDTH_UNITS, HEIGHT_UNITS);
        }

        @Override
        public void paint(Graphics2D graphics, ColorScheme scheme, boolean monochrome) {
            monochromePaints.add(monochrome);
            graphics.setColor(Color.BLACK);
            graphics.fill(new Rectangle2D.Double(0, 0, WIDTH_UNITS * 4, HEIGHT_UNITS * 8));
        }
    };

    private PrintInput capture(Optional<ContentPicture> content) {
        CircuitDocument document = new CircuitDocument();
        Netlist netlist = new NetlistCompiler(registry).compile(document);
        SimulationSnapshot snapshot = new SimulationSnapshot(1, document.revision(), 0, true, java.util.Map.of(),
                java.util.Map.of(), List.of(), Optional.empty());
        return PrintInput.capture(new PrintInput.LiveCircuit(document, registry, netlist, document.revision(),
                snapshot, "Detector", Optional.empty()), Set.of(), ColorScheme.LIGHT, TextFont.DEFAULT, CLOCK, true,
                Optional.empty(), content);
    }

    private static PrintOptions options(boolean blackAndWhite) {
        return new PrintOptions(new PrintScope.WholeCircuit(), Paper.A4, PageOrientation.PORTRAIT,
                new ScaleMode.FitToOnePage(), false, blackAndWhite, false, "Detector");
    }

    private static PagePainter painter(PrintInput input, PrintOptions options) {
        PrintArea area = PrintScopes.area(input, options.scope()).orElseThrow();
        PageGeometry geometry = PageGeometry.standard(options, PageGeometry.CENTIMETRE_POINTS);
        return new PagePainter(input, area, options, PageLayout.of(area.gridArea(), geometry, options.scaleMode()));
    }

    private static int ink(BufferedImage image) {
        int ink = 0;
        for (int pixelY = 0; pixelY < image.getHeight(); pixelY++) {
            for (int pixelX = 0; pixelX < image.getWidth(); pixelX++) {
                Color color = new Color(image.getRGB(pixelX, pixelY));
                if (color.getRed() + color.getGreen() + color.getBlue() < 3 * 128) {
                    ink++;
                }
            }
        }
        return ink;
    }

    private static BufferedImage render(PagePainter painter) {
        PdfPages.PageSize size = painter.pages().get(0).size();
        BufferedImage image = new BufferedImage((int) size.widthPoints(), (int) size.heightPoints(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        painter.paint(graphics, 0);
        graphics.dispose();
        return image;
    }

    @Test
    void theCaptureKeepsThePictureAndAnEmptyDocumentStillHasAnAreaToPrint() {
        PrintInput withPicture = capture(Optional.of(picture));

        assertThat(withPicture.picture()).contains(picture);
        PrintArea area = PrintScopes.area(withPicture, new PrintScope.WholeCircuit()).orElseThrow();
        assertThat(area.gridArea().getWidth()).isEqualTo(WIDTH_UNITS);
        assertThat(area.gridArea().getHeight()).isEqualTo(HEIGHT_UNITS);
        assertThat(PrintScopes.area(capture(Optional.empty()), new PrintScope.WholeCircuit())).isEmpty();
    }

    @Test
    void theSheetPaintsThePictureAndThePageIsOne() {
        PagePainter painter = painter(capture(Optional.of(picture)), options(false));

        assertThat(painter.pages()).hasSize(1);
        assertThat(ink(render(painter))).isGreaterThan(5_000);
    }

    @Test
    void blackAndWhiteAsksThePictureForItsMonochromeLook() {
        PagePainter painter = painter(capture(Optional.of(picture)), options(true));

        render(painter);

        assertThat(monochromePaints).isNotEmpty().containsOnly(true);
    }

    @Test
    void theSheetIsPrintedAsOnePageOfThePrintJob() {
        PagePainter painter = painter(capture(Optional.of(picture)), options(false));
        PrintPageable pageable = new PrintPageable(painter,
                new PrintSetup(Paper.A4, PageOrientation.PORTRAIT, PageGeometry.CENTIMETRE_POINTS),
                new PdfExporter.ProgressListener() {
                    @Override
                    public void pageDone(int done, int total) {
                    }

                    @Override
                    public boolean cancelled() {
                        return false;
                    }
                }, () -> { });

        assertThat(pageable.getNumberOfPages()).isEqualTo(1);
    }
}
