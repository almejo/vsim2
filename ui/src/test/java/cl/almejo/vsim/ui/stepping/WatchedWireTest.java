package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.command.RemoveElementsCommand;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Probe;
import cl.almejo.vsim.core.document.ProbeTarget;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.ui.actions.StepReasons.WireChoice;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.Selection;
import cl.almejo.vsim.ui.canvas.TopLevelNets;
import cl.almejo.vsim.ui.stepping.WatchedWire.Chosen;
import cl.almejo.vsim.ui.stepping.WatchedWire.Missing;
import cl.almejo.vsim.ui.waveform.ProbeNames;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static cl.almejo.vsim.ui.UiTestSupport.addWire;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** Which wire a search watches: the selected one, else the last searched, and why there is none. */
class WatchedWireTest {

    private final OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
    private final Selection selection = new Selection();
    private final AtomicInteger mergedAsked = new AtomicInteger();
    /** The nets merged through templates, as the canvas keeps them cached: asked for through here, never worked out. */
    private final Supplier<TopLevelNets> mergedNets = () -> {
        mergedAsked.incrementAndGet();
        return TopLevelNets.of(openDocument.document(), openDocument.netlist(), openDocument.registry());
    };

    @AfterEach
    void closeTheDocument() {
        openDocument.close();
    }

    /** A switch whose output pin has a wire on it: a net with a driver. */
    private Wire drivenWire() {
        Component source = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of("value", "1"));
        GridPoint pin = openDocument.registry().typeOf(source).pinLocation(source, 0);
        return addWire(openDocument, pin.x(), pin.y(), pin.x() + 6, pin.y());
    }

    /** A wire that touches nothing: its net has no driver. */
    private Wire looseWire() {
        return addWire(openDocument, 40, 40, 46, 40);
    }

    private String netOf(Wire wire) {
        return openDocument.netlist().netForWire(wire.id()).orElseThrow().id().value();
    }

    private WatchedWire watched(Optional<ElementId> lastSearched) {
        return WatchedWire.of(selection, lastSearched, openDocument, mergedNets);
    }

    @Test
    void withNothingSelectedAndNothingSearchedThereIsNoWire() {
        assertThat(watched(Optional.empty())).isEqualTo(new Missing(WireChoice.NO_WIRE));
    }

    @Test
    void aSelectedWireGivesItsNetItsWaveformNameAndWhetherSomethingDrivesIt() {
        Wire driven = drivenWire();
        selection.select(driven.id());

        Chosen chosen = (Chosen) watched(Optional.empty());

        assertThat(chosen.wire()).isEqualTo(driven.id());
        assertThat(chosen.netId()).isEqualTo(netOf(driven));
        assertThat(chosen.name()).isEqualTo(ProbeNames.defaultName(new ProbeTarget.WireTarget(driven.id()),
                openDocument.document(), openDocument.netlist(), openDocument.registry()));
        assertThat(chosen.driven()).isTrue();
    }

    @Test
    void aWireNothingTouchesIsNotDriven() {
        Wire loose = looseWire();
        selection.select(loose.id());

        assertThat(((Chosen) watched(Optional.empty())).driven()).isFalse();
    }

    @Test
    void twoWiresOfOneNetCountAsOne() {
        Wire first = addWire(openDocument, 0, 20, 5, 20);
        Wire second = addWire(openDocument, 5, 20, 5, 25);
        selection.set(List.of(first.id(), second.id()));

        Chosen chosen = (Chosen) watched(Optional.empty());

        assertThat(chosen.netId()).isEqualTo(netOf(first)).isEqualTo(netOf(second));
    }

    @Test
    void wiresOfDifferentNetsAskForASingleWire() {
        selection.set(List.of(drivenWire().id(), looseWire().id()));

        assertThat(watched(Optional.empty())).isEqualTo(new Missing(WireChoice.DIFFERENT_NETS));
    }

    @Test
    void theNetsMergedThroughTemplatesComeFromTheCacheOnlyWhenSeveralNetsAreSelected() {
        Wire first = drivenWire();
        selection.select(first.id());
        watched(Optional.empty());
        assertThat(mergedAsked).as("one net needs no merging").hasValue(0);

        selection.set(List.of(first.id(), looseWire().id()));
        watched(Optional.empty());

        assertThat(mergedAsked).hasValue(1);
    }

    @Test
    void withNoWireSelectedTheLastSearchedOneStaysWatched() {
        Wire searched = drivenWire();
        Component other = place(openDocument, StandardComponentTypes.LED, 60, 60, Map.of());
        selection.select(other.id());

        Chosen chosen = (Chosen) watched(Optional.of(searched.id()));

        assertThat(chosen.wire()).isEqualTo(searched.id());
        assertThat(chosen.netId()).isEqualTo(netOf(searched));
    }

    @Test
    void aSelectedWireWinsOverTheLastSearchedOne() {
        Wire searched = drivenWire();
        Wire selected = looseWire();
        selection.select(selected.id());

        assertThat(((Chosen) watched(Optional.of(searched.id()))).wire()).isEqualTo(selected.id());
    }

    @Test
    void aLastSearchedWireThatWasDeletedLeavesNone() {
        Wire searched = drivenWire();
        openDocument.execute(new RemoveElementsCommand(List.of(searched.id()), openDocument.registry()));

        assertThat(watched(Optional.of(searched.id()))).isEqualTo(new Missing(WireChoice.NO_WIRE));
    }

    @Test
    void inABodyTabTheNetIsTheOneOfTheTabsInstance() {
        openDocument.execute(new PutDefinitionsCommand(List.of(ExampleDefinitions.inverter())));
        openDocument.execute(new AddElementsCommand(List.of(new Component(new ElementId("c5"),
                SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), new GridPoint(0, 0), Rotation.R0, Map.of(),
                ""))));
        OpenDocument body = openDocument.openBody(ExampleDefinitions.INVERTER, Optional.of("c5"));
        OpenDocument withoutValues = openDocument.openBody(ExampleDefinitions.INVERTER, Optional.empty());
        try {
            Wire inside = addWire(body, 20, 20, 26, 20);
            selection.select(inside.id());

            Chosen chosen = (Chosen) WatchedWire.of(selection, Optional.empty(), body, mergedNets);

            String own = body.netlist().netForWire(inside.id()).orElseThrow().id().value();
            assertThat(chosen.netId()).isEqualTo("c5/" + own);
            assertThat(WatchedWire.of(selection, Optional.empty(), withoutValues, mergedNets))
                    .as("a body with no instance chosen simulates nothing")
                    .isEqualTo(new Missing(WireChoice.NO_VALUES));
        } finally {
            withoutValues.close();
            body.close();
        }
    }

    @Test
    void theNameTheUserGaveTheSignalInTheWaveformsIsTheWiresName() {
        Wire driven = drivenWire();
        Wire loose = looseWire();
        ElementId source = openDocument.document().components().iterator().next().id();
        openDocument.document().setProbes(List.of(
                new Probe("p1", new ProbeTarget.WireTarget(loose.id()), "Otra"),
                new Probe("p2", new ProbeTarget.WireTarget(driven.id()), ""),
                new Probe("p3", new ProbeTarget.PinTarget(source, 0), "Lleno")));
        selection.select(driven.id());

        assertThat(((Chosen) watched(Optional.empty())).name())
                .as("the channel watches a pin of the same net; one without a name of its own does not count")
                .isEqualTo("Lleno");
    }
}
