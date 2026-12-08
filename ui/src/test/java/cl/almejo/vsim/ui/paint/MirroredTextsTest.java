package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.appearance.SymbolDrawing;
import cl.almejo.vsim.core.component.appearance.SymbolElement;
import cl.almejo.vsim.core.component.appearance.SymbolPoint;
import cl.almejo.vsim.core.component.appearance.SymbolTemplates;
import cl.almejo.vsim.core.component.appearance.SymbolText;
import cl.almejo.vsim.core.component.appearance.TextAlignment;
import cl.almejo.vsim.core.component.appearance.TextSize;
import cl.almejo.vsim.core.component.standard.ArithmeticTypes;
import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.WiringTypes;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * No text of a gate, block, flip-flop or component (default box or own shape) is ever drawn mirrored, in any of the
 * eight orientations, while the part's body is (espejar-piezas T3; the screen and table painters are checked by
 * their own tests).
 */
class MirroredTextsTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();

    private static ComponentType standard(String typeId) {
        return StandardComponentTypes.registry().require(typeId);
    }

    @Test
    void gatesAreDrawnMirroredInEveryMirroredOrientation() {
        for (String typeId : List.of(StandardComponentTypes.AND, StandardComponentTypes.OR,
                StandardComponentTypes.XOR, StandardComponentTypes.BUFFER, StandardComponentTypes.TRI_STATE)) {
            MirroredPainting.assertTextsReadableInEveryOrientation(PAINTERS, standard(typeId), Map.of(),
                    VisibleState.NONE);
        }
    }

    @Test
    void noTextOfABlockIsMirrored() {
        List<String> blocks = List.of(StandardComponentTypes.ADDER, StandardComponentTypes.ALU,
                StandardComponentTypes.COMPARATOR, StandardComponentTypes.MUX, StandardComponentTypes.DECODER,
                "demux", "priority-encoder", StandardComponentTypes.REGISTER, StandardComponentTypes.COUNTER,
                ArithmeticTypes.SUBTRACTOR, ArithmeticTypes.MULTIPLIER, ArithmeticTypes.DIVIDER,
                ArithmeticTypes.SHIFTER, ArithmeticTypes.BIT_COUNTER, WiringTypes.BIT_EXTENDER,
                WiringTypes.BIT_SELECTOR);
        for (String typeId : blocks) {
            int texts = MirroredPainting.assertTextsReadableInEveryOrientation(PAINTERS, standard(typeId),
                    Map.of(), VisibleState.NONE);
            assertThat(texts).as("%s writes its symbol", typeId).isPositive();
        }
    }

    @Test
    void noTextOfAFlipFlopIsMirroredWithOrWithoutClearAndPreset() {
        for (String typeId : SequentialTypes.FLIP_FLOPS) {
            for (boolean clearAndPreset : new boolean[] {false, true}) {
                int texts = MirroredPainting.assertTextsReadableInEveryOrientation(PAINTERS, standard(typeId),
                        Map.of(StandardComponentTypes.CLEAR_AND_PRESET, clearAndPreset), VisibleState.NONE);
                assertThat(texts).as("%s writes its pin letters", typeId).isPositive();
            }
        }
    }

    @Test
    void noTextOfAComponentInItsDefaultBoxIsMirrored() {
        ComponentType inverter = SubcircuitTypes.typeOf(ExampleDefinitions.inverter());

        int texts = MirroredPainting.assertTextsReadableInEveryOrientation(PAINTERS, inverter, Map.of(),
                VisibleState.NONE);

        assertThat(texts).as("the name and the pin names").isPositive();
    }

    @Test
    void noTextOfAComponentWithItsOwnShapeIsMirrored() {
        ComponentDefinition inverter = ExampleDefinitions.inverter();
        SymbolDrawing shape = SymbolTemplates.defaultShape(inverter.size());
        List<SymbolElement> elements = new ArrayList<>(shape.elements());
        elements.add(new SymbolText(new SymbolPoint(4, 4), Optional.of("izq"), TextSize.SMALL, TextAlignment.LEFT));
        elements.add(new SymbolText(new SymbolPoint(28, 28), Optional.of("der\nabajo"), TextSize.SMALL,
                TextAlignment.RIGHT));
        ComponentType shaped = SubcircuitTypes.typeOf(inverter.withAppearance(
                Optional.of(new SymbolDrawing(shape.size(), elements, true))));

        int texts = MirroredPainting.assertTextsReadableInEveryOrientation(PAINTERS, shaped, Map.of(),
                VisibleState.NONE);

        assertThat(texts).as("the name, the pin names and the free texts").isPositive();
    }
}
