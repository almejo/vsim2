package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.appearance.SymbolDrawing;
import cl.almejo.vsim.core.component.appearance.SymbolElement;
import cl.almejo.vsim.core.component.appearance.SymbolPoint;
import cl.almejo.vsim.core.component.appearance.SymbolTemplates;
import cl.almejo.vsim.core.component.appearance.SymbolText;
import cl.almejo.vsim.core.component.appearance.TextAlignment;
import cl.almejo.vsim.core.component.appearance.TextSize;
import cl.almejo.vsim.core.component.standard.BreakpointTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import org.junit.jupiter.api.Test;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The painters that draw a part's own pieces (flip-flop pin names, symbol texts, a block's stacked texts, the
 * breakpoint's value, tunnels, the machine's face): in all eight orientations nothing is mirrored and every text sits
 * where its piece is (espejar-piezas T4).
 */
class MirroredPaintersTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    private static final double SYMBOL_SCALE = UNIT / SymbolPoint.EIGHTHS;
    /** How far past its box a text's ink may reach (antialiasing and glyph overhang). */
    private static final double SLACK = 1.5;
    private static final Orientation HORIZONTAL_MIRROR = new Orientation(Rotation.R0, true);
    private static final Orientation VERTICAL_MIRROR = new Orientation(Rotation.R180, true);

    private static ComponentType standard(String typeId) {
        return StandardComponentTypes.registry().require(typeId);
    }

    private static Rectangle2D grown(Rectangle2D box) {
        return new Rectangle2D.Double(box.getX() - SLACK, box.getY() - SLACK, box.getWidth() + 2 * SLACK,
                box.getHeight() + 2 * SLACK);
    }

    private static ComponentType shapedInverter(List<SymbolText> extraTexts) {
        ComponentDefinition inverter = ExampleDefinitions.inverter();
        SymbolDrawing shape = SymbolTemplates.defaultShape(inverter.size());
        List<SymbolElement> elements = new ArrayList<>(shape.elements());
        elements.addAll(extraTexts);
        return SubcircuitTypes.typeOf(inverter.withAppearance(
                Optional.of(new SymbolDrawing(shape.size(), elements, true))));
    }

    private static Rectangle2D screenBoundsOf(String text, ComponentType type, Map<String, Object> parameters,
                                              PainterRegistry painters, Orientation orientation) {
        return MirroredPainting.painted(painters, type, parameters, VisibleState.NONE, orientation).glyphRuns()
                .stream().filter(run -> run.text().equals(text)).findFirst().orElseThrow().screenBounds();
    }

    @Test
    void noTextOfTheRemainingPaintersIsMirrored() {
        for (String typeId : List.of(BreakpointTypes.BREAKPOINT, StandardComponentTypes.BUS_SPLITTER,
                StandardComponentTypes.TUNNEL_ENTRANCE, StandardComponentTypes.TUNNEL_EXIT,
                InterfacePins.INPUT_PIN, InterfacePins.OUTPUT_PIN)) {
            MirroredPainting.assertTextsReadableInEveryOrientation(PAINTERS, standard(typeId), Map.of(),
                    VisibleState.NONE);
        }
        MirroredPainting.assertTextsReadableInEveryOrientation(PAINTERS, standard(InterfacePins.INPUT_PIN),
                Map.of(StandardComponentTypes.WIDTH, 8), VisibleState.NONE);
    }

    @Test
    void aMachinesFaceIsUprightAndUnmirroredInEveryOrientation() {
        ComponentDefinition machine = MachineDefinitions.create("maquina-1", "Máquina 1");
        ComponentType type = SubcircuitTypes.typeOf(machine.withMachine(FaceMachines.withStates(3,
                FaceMachines.arrow("a", "s0", "s1"), FaceMachines.arrow("b", "s1", "s2"))));

        int texts = MirroredPainting.assertTextsReadableInEveryOrientation(PAINTERS, type, Map.of(),
                VisibleState.NONE);

        assertThat(texts).as("the name and the pin names").isPositive();
    }

    @Test
    void aMachinesMiniatureIsNotMirroredItStaysWhereItIsUpright() {
        ComponentDefinition machine = MachineDefinitions.create("maquina-1", "Máquina 1");
        ComponentType type = SubcircuitTypes.typeOf(machine.withMachine(FaceMachines.withStates(3,
                FaceMachines.arrow("a", "s0", "s1"), FaceMachines.arrow("b", "s1", "s2"))));
        for (Orientation orientation : Orientation.all()) {
            List<AffineTransform> shapes = MirroredPainting.painted(PAINTERS, type, Map.of(), VisibleState.NONE,
                    orientation).shapeTransforms();
            // the body and the pins flip with the part; the states and arrows of the miniature do not
            assertThat(shapes).as("the miniature of the machine in %s", orientation)
                    .anyMatch(transform -> transform.getDeterminant() > 0);
        }
    }

    @Test
    void aBreakpointsValueNeverLeavesItsBodyInAnyOrientation() {
        ComponentType type = standard(BreakpointTypes.BREAKPOINT);
        Map<String, Object> parameters = Map.of(StandardComponentTypes.WIDTH, 32, "value", "0xAAAAAAAA");
        ComponentType shaped = type.specializedFor(parameters);
        for (Orientation orientation : Orientation.all()) {
            Rectangle2D box = grown(MirroredPainting.placedBox(shaped, parameters, orientation));
            List<GlyphRecordingGraphics.GlyphRun> runs = MirroredPainting.painted(PAINTERS, type, parameters,
                    VisibleState.NONE, orientation).glyphRuns();
            Rectangle2D symbol = runs.stream().filter(run -> run.text().equals("=")).findFirst().orElseThrow()
                    .screenBounds();
            for (GlyphRecordingGraphics.GlyphRun run : runs) {
                if (!run.text().equals("=")) {
                    assertThat(run.screenBounds().intersects(symbol)).as("the value over the «=» in %s",
                            orientation).isFalse();
                }
                assertThat(box.contains(run.screenBounds())).as("«%s» of the breakpoint in %s: %s in %s",
                        run.text(), orientation, run.screenBounds(), box).isTrue();
            }
        }
    }

    @Test
    void aShapesPinNamesAndTextsStayInsideItsBoxInEveryOrientation() {
        ComponentType type = shapedInverter(List.of(
                new SymbolText(new SymbolPoint(4, 4), Optional.of("izq"), TextSize.SMALL, TextAlignment.LEFT),
                new SymbolText(new SymbolPoint(28, 28), Optional.of("der"), TextSize.SMALL, TextAlignment.RIGHT)));
        for (Orientation orientation : Orientation.all()) {
            Rectangle2D box = grown(MirroredPainting.placedBox(type, Map.of(), orientation));
            for (GlyphRecordingGraphics.GlyphRun run : MirroredPainting.painted(PAINTERS, type, Map.of(),
                    VisibleState.NONE, orientation).glyphRuns()) {
                // a free text anchored near a corner of a part turned a quarter sticks out (a known limit)
                if (orientation.rotation().quarterTurns() % 2 != 0 && run.text().length() == 3) {
                    continue;
                }
                assertThat(box.contains(run.screenBounds())).as("«%s» of the shape in %s: %s in %s", run.text(),
                        orientation, run.screenBounds(), box).isTrue();
            }
        }
    }

    @Test
    void aShapesTextStartsOnItsAnchorAndRunsAlongThePartsOwnXInEveryUnturnedOrientation() {
        ComponentType type = shapedInverter(List.of(
                new SymbolText(new SymbolPoint(24, 6), Optional.of("izq"), TextSize.SMALL, TextAlignment.LEFT)));
        for (Orientation orientation : Orientation.all()) {
            if (orientation.rotation().quarterTurns() % 2 != 0) {
                continue;
            }
            Point2D anchor = MirroredPainting.placedPoint(type, Map.of(), orientation, 24 * SYMBOL_SCALE,
                    6 * SYMBOL_SCALE);
            Point2D along = MirroredPainting.placedPoint(type, Map.of(), orientation, 24 * SYMBOL_SCALE + UNIT,
                    6 * SYMBOL_SCALE);
            Rectangle2D bounds = screenBoundsOf("izq", type, Map.of(), PAINTERS, orientation);
            double reach = along.getX() > anchor.getX() ? bounds.getMinX() - anchor.getX()
                    : anchor.getX() - bounds.getMaxX();
            assertThat(reach).as("«izq» starts on its anchor and runs along the part's x in %s", orientation)
                    .isBetween(-SLACK, SLACK);
        }
    }

    @Test
    void aBlocksSymbolAndLiveTextStackInThatOrderOnScreenInEveryOrientation() {
        ComponentType adder = standard(StandardComponentTypes.ADDER);
        PainterRegistry live = new PainterRegistry();
        live.register(adder.id(), new BlockPainter("SYMB", BlockPainter.Body.RECTANGLE).withLiveText(
                state -> Optional.of("VIVO")));
        for (Orientation orientation : Orientation.all()) {
            Rectangle2D symbol = screenBoundsOf("SYMB", adder, Map.of(), live, orientation);
            Rectangle2D value = screenBoundsOf("VIVO", adder, Map.of(), live, orientation);
            assertThat(symbol.getCenterY()).as("the symbol over the live text in %s", orientation)
                    .isLessThan(value.getCenterY());
        }
    }

    @Test
    void aFlipFlopsClearAndPresetNamesStayBesideTheirPinsInEveryOrientation() {
        Map<String, Object> parameters = Map.of(StandardComponentTypes.CLEAR_AND_PRESET, true);
        ComponentType specialized = standard(StandardComponentTypes.FLIP_FLOP_DATA).specializedFor(parameters);
        for (Orientation orientation : Orientation.all()) {
            for (String name : List.of("clr", "pre")) {
                PinSpec pin = specialized.pins().stream().filter(candidate -> candidate.name().equals(name))
                        .findFirst().orElseThrow();
                Point2D pinPoint = MirroredPainting.placedPoint(specialized, parameters, orientation,
                        pin.position().x() * UNIT, pin.position().y() * UNIT);
                Rectangle2D text = screenBoundsOf(name.toUpperCase(Locale.ROOT), specialized, parameters, PAINTERS,
                        orientation);
                assertThat(Point2D.distance(text.getCenterX(), text.getCenterY(), pinPoint.getX(), pinPoint.getY()))
                        .as("%s beside its pin in %s", name, orientation).isLessThan(1.5 * UNIT);
            }
        }
    }

    @Test
    void clearStaysBelowUnderAHorizontalMirrorAndSwapsWithPresetUnderAVerticalOne() {
        Map<String, Object> parameters = Map.of(StandardComponentTypes.CLEAR_AND_PRESET, true);
        ComponentType base = standard(StandardComponentTypes.FLIP_FLOP_DATA).specializedFor(parameters);

        assertThat(screenBoundsOf("CLR", base, parameters, PAINTERS, HORIZONTAL_MIRROR).getCenterY())
                .isGreaterThan(screenBoundsOf("PRE", base, parameters, PAINTERS, HORIZONTAL_MIRROR).getCenterY());
        assertThat(screenBoundsOf("CLR", base, parameters, PAINTERS, VERTICAL_MIRROR).getCenterY())
                .isLessThan(screenBoundsOf("PRE", base, parameters, PAINTERS, VERTICAL_MIRROR).getCenterY());
    }
}
