package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.FrameTint;
import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.StickyText;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.minimap.MapItem;
import cl.almejo.vsim.ui.minimap.MapLine;
import org.junit.jupiter.api.Test;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class ElementBoxesTest {

    /* The collector may need a few rounds before it clears a weak reference. */
    private static final int COLLECTION_ATTEMPTS = 20;

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final OpenDocument open = OpenDocument.createEmpty(registry);
    private final CircuitDocument document = open.document();

    private void addGate(String id, int x, int y, String label) {
        document.add(registry.require(StandardComponentTypes.AND).newComponent(new ElementId(id),
                new GridPoint(x, y), Rotation.R0, Map.of(), label));
    }

    private static ElementBoxes boxesOf(OpenDocument shown) {
        return new ElementBoxes(() -> shown);
    }

    @Test
    void anEmptyDocumentHasNoItemsLinesOrExtent() {
        ElementBoxes boxes = boxesOf(open);

        assertThat(boxes.items()).isEmpty();
        assertThat(boxes.lines()).isEmpty();
        assertThat(boxes.extent()).isEmpty();
    }

    @Test
    void partsAreNamedByLabelOrElseByTypeName() {
        addGate("c1", 0, 0, "suma");
        addGate("c2", 20, 0, "");

        List<MapItem> items = boxesOf(open).items();

        assertThat(items).extracting(MapItem::kind).containsOnly(MapItem.Kind.PART);
        assertThat(items).extracting(MapItem::name).containsExactly("suma", "AND");
    }

    @Test
    void anUnlabeledPartIsNamedByItsLocalizedTypeName() {
        document.add(registry.require(StandardComponentTypes.SWITCH).newComponent(new ElementId("c1"),
                new GridPoint(0, 0), Rotation.R0, Map.of(StandardComponentTypes.VALUE, "0"), ""));
        document.add(registry.require(StandardComponentTypes.AND).newComponent(new ElementId("c2"),
                new GridPoint(20, 0), Rotation.R0, Map.of(StandardComponentTypes.NEGATE, true), ""));

        assertThat(boxesOf(open).items()).extracting(MapItem::name).containsExactly("Interruptor", "NAND");
    }

    @Test
    void framesNotesAndFreeTextsAreItemsAndWiresAreLines() {
        document.add(new Frame(new ElementId("f1"), new GridPoint(0, 0), 20, 10, "Entradas", FrameTint.NONE, false));
        document.add(new StickyNote(new ElementId("s1"), new GridPoint(30, 0), 8, 6, StickyColor.YELLOW,
                new StickyText("hola"), false));
        document.add(new TextLabel(new ElementId("t1"), new GridPoint(40, 0), "texto"));
        document.add(new Wire(new ElementId("w1"), new GridPoint(0, 20), new GridPoint(10, 20)));

        ElementBoxes boxes = boxesOf(open);

        assertThat(boxes.items()).extracting(MapItem::kind)
                .containsExactlyInAnyOrder(MapItem.Kind.FRAME, MapItem.Kind.NOTE, MapItem.Kind.NOTE);
        assertThat(boxes.items()).filteredOn(item -> item.kind() == MapItem.Kind.FRAME)
                .extracting(MapItem::name).containsExactly("Entradas");
        assertThat(boxes.lines()).containsExactly(new MapLine(new GridPoint(0, 20), new GridPoint(10, 20)));
    }

    @Test
    void aFreeTextIsABoxOfItsRealSizeAndCountsInTheExtent() {
        TextLabel label = new TextLabel(new ElementId("t1"), new GridPoint(40, 0), "una anotación bastante larga");
        document.add(label);
        document.add(new Wire(new ElementId("w1"), new GridPoint(0, 20), new GridPoint(10, 20)));
        Bounds drawn = DrawnBounds.of(label, registry);

        ElementBoxes boxes = boxesOf(open);

        assertThat(drawn.width()).as("the text is wider than its anchor").isGreaterThan(8);
        assertThat(boxes.items()).extracting(MapItem::bounds).containsExactly(drawn);
        assertThat(boxes.extent().orElseThrow().contains(drawn)).isTrue();
    }

    @Test
    void theExtentIsTheBoxAroundEverythingIncludingWires() {
        document.add(new Frame(new ElementId("f1"), new GridPoint(0, 0), 20, 10, "", FrameTint.NONE, false));
        document.add(new Wire(new ElementId("w1"), new GridPoint(5, 5), new GridPoint(50, 5)));

        assertThat(boxesOf(open).extent()).contains(new Bounds(0, 0, 50, 10));
    }

    @Test
    void theSameRevisionAnswersTheSameListsAndAMoveRebuildsThem() {
        addGate("c1", 0, 0, "");
        ElementBoxes boxes = boxesOf(open);
        List<MapItem> before = boxes.items();
        long revisionBefore = boxes.revision();

        assertThat(boxes.items()).isSameAs(before);

        document.replace(document.component(new ElementId("c1")).orElseThrow().withPosition(new GridPoint(30, 0)));

        assertThat(boxes.revision()).isGreaterThan(revisionBefore);
        assertThat(boxes.items()).isNotSameAs(before);
        assertThat(boxes.items().getFirst().bounds().x()).isEqualTo(30);
    }

    @Test
    void anotherDocumentInThePaneRebuildsEvenAtTheSameRevision() {
        OpenDocument other = OpenDocument.createEmpty(registry);
        other.document().add(new Wire(new ElementId("w1"), new GridPoint(0, 0), new GridPoint(10, 0)));
        addGate("c1", 0, 0, "");
        AtomicReference<OpenDocument> shown = new AtomicReference<>(open);
        ElementBoxes boxes = new ElementBoxes(shown::get);
        long revisionBefore = boxes.revision();

        shown.set(other);

        assertThat(boxes.revision()).isNotEqualTo(revisionBefore);
        assertThat(boxes.items()).isEmpty();
        assertThat(boxes.lines()).hasSize(1);
    }

    @Test
    void liveValueChangesDoNotRebuild() {
        addGate("c1", 0, 0, "");
        ElementBoxes boxes = boxesOf(open);
        List<MapItem> before = boxes.items();

        document.changeLiveValues(() -> document.replace(
                document.component(new ElementId("c1")).orElseThrow().withLabel("x")));

        assertThat(boxes.items()).isSameAs(before);
    }

    @Test
    void aClosedDocumentIsCollectedAfterItsBoxesWereBuilt() {
        WeakReference<OpenDocument> closed = boxesOfAThrowawayDocument();

        for (int attempt = 0; attempt < COLLECTION_ATTEMPTS && closed.get() != null; attempt++) {
            System.gc();
        }

        assertThat(closed.get()).as("the closed document stays in memory").isNull();
    }

    private WeakReference<OpenDocument> boxesOfAThrowawayDocument() {
        OpenDocument throwaway = OpenDocument.createEmpty(registry);
        throwaway.document().add(registry.require(StandardComponentTypes.AND).newComponent(new ElementId("c1"),
                new GridPoint(0, 0), Rotation.R0, Map.of(), ""));
        assertThat(new ElementBoxes(() -> throwaway).items()).hasSize(1);
        throwaway.close();
        return new WeakReference<>(throwaway);
    }
}
