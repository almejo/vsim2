package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.appearance.SymbolDrawing;
import cl.almejo.vsim.core.component.appearance.SymbolNode;
import cl.almejo.vsim.core.component.appearance.SymbolPath;
import cl.almejo.vsim.core.component.appearance.SymbolPoint;
import cl.almejo.vsim.core.component.appearance.SymbolText;
import cl.almejo.vsim.core.component.appearance.TextAlignment;
import cl.almejo.vsim.core.component.appearance.TextSize;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.LabelOffset;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Parts whose texts are drawn far from their box: moved and long labels, own shapes with texts that stick out. */
final class FarTexts {

    private static final String LONG = "una etiqueta que nadie corta, por larga que sea, porque no tiene límite";

    private FarTexts() {
    }

    static List<Component> labelled() {
        return List.of(gate("c1", 0, 0, "lejos", Optional.of(new LabelOffset(40, 6))),
                gate("c2", 0, 20, LONG, Optional.empty()),
                gate("c3", 0, 36, LONG, Optional.of(new LabelOffset(-36, -4))));
    }

    /** Free texts, a long one and one of narrow letters: those that are drawn widest for their measure. */
    static List<TextLabel> notes() {
        return List.of(new TextLabel(new ElementId("t1"), new GridPoint(0, 0), LONG),
                new TextLabel(new ElementId("t2"), new GridPoint(0, 20), "illi ".repeat(12).strip()));
    }

    static Component gate(String id, int x, int y, String label, Optional<LabelOffset> offset) {
        return StandardComponentTypes.registry().require(StandardComponentTypes.AND)
                .newComponent(new ElementId(id), new GridPoint(x, y), Rotation.R0, Map.of(), label)
                .withLabelOffset(offset);
    }

    /** An inverter with pins above and below named outside its box, and a text that starts at its right edge. */
    static ComponentDefinition ownShape() {
        ComponentDefinition inverter = ExampleDefinitions.inverter();
        List<DefinitionPin> pins = List.of(
                new DefinitionPin(PinSpec.input("entrada", 2, 0), inverter.pinout().get(0).source()),
                new DefinitionPin(PinSpec.output("salida", 2, 4), inverter.pinout().get(1).source()));
        SymbolText text = new SymbolText(new SymbolPoint(30, 16), Optional.of("un texto que se sale de la figura"),
                TextSize.LARGE, TextAlignment.LEFT);
        // lines across the box leave no clear room inside for the names of its pins
        SymbolDrawing drawing = new SymbolDrawing(new GridSize(4, 4), List.of(box(0, 32), box(3, 29), box(6, 26),
                box(9, 23), text), true);
        return new ComponentDefinition(inverter.id(), inverter.name(), "", new GridSize(4, 4), pins, inverter.body(),
                Optional.of(drawing), 1);
    }

    private static SymbolPath box(int from, int to) {
        return new SymbolPath(List.of(corner(0, from), corner(32, from), corner(32, to), corner(0, to)), true, false);
    }

    private static SymbolNode corner(int x, int y) {
        return new SymbolNode(new SymbolPoint(x, y), Optional.empty());
    }

    static List<Component> ownShapes() {
        List<Component> pieces = new ArrayList<>();
        for (Rotation rotation : Rotation.values()) {
            pieces.add(new Component(new ElementId("c" + (pieces.size() + 1)),
                    SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), new GridPoint(pieces.size() * 40, 10),
                    rotation, Map.of(), ""));
        }
        return pieces;
    }
}
