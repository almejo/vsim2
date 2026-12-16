package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.TerminalTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Probe;
import cl.almejo.vsim.core.document.ProbeTarget;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.PassThroughCircuit;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

class ProbeActionsTest {

    private OpenDocument openDocument;
    private ProbeActions actions;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        actions = new ProbeActions(openDocument);
    }

    @AfterEach
    void close() {
        openDocument.close();
    }

    private List<Probe> probes() {
        return openDocument.document().probes();
    }

    /** What the rows show: the stored name, else the live default. */
    private List<String> names() {
        return probes().stream().map(probe -> ProbeNames.displayName(probe, openDocument.document(),
                openDocument.netlist(), openDocument.registry())).toList();
    }

    private List<String> storedNames() {
        return probes().stream().map(Probe::name).toList();
    }

    private List<String> ids() {
        return probes().stream().map(Probe::id).toList();
    }

    /** Switch c1 (out at 4,1) → NOT c2 (4,1 → 8,1) → NOT c3 (8,1 → 12,1) → LED c4 (in at 12,1). */
    private List<ElementId> chain() {
        return List.of(place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of()).id(),
                place(openDocument, StandardComponentTypes.BUFFER, 4, -1, Map.of(StandardComponentTypes.NEGATE, true))
                .id(),
                place(openDocument, StandardComponentTypes.BUFFER, 8, -1, Map.of(StandardComponentTypes.NEGATE, true))
                .id(), place(openDocument, StandardComponentTypes.LED, 11, -2, Map.of()).id());
    }

    private Wire addWire(int x1, int y1, int x2, int y2) {
        Wire wire = new Wire(openDocument.document().newWireId(), new GridPoint(x1, y1), new GridPoint(x2, y2));
        openDocument.execute(new AddElementsCommand(List.of(wire)));
        return wire;
    }

    @Test
    void aSelectedChainGivesOneChannelPerNetInDocumentOrder() {
        List<ElementId> chain = chain();
        List<ElementId> reversed = new ArrayList<>(chain);
        Collections.reverse(reversed);

        ProbeActions.AddResult result = actions.addSelection(reversed);

        assertThat(names()).containsExactly("c1.out", "c2.out", "c3.out");
        assertThat(storedNames()).as("new channels store no name: it stays live").containsExactly("", "", "");
        assertThat(result.addedIds()).isEqualTo(ids());
        assertThat(result.existingId()).isEmpty();
        assertThat(result.capReached()).isFalse();
        assertThat(openDocument.history().undoDescription()).contains("command.addProbes");
        assertThat(Messages.commandName("command.addProbes")).isEqualTo("agregar canales");
        openDocument.history().undo();
        assertThat(probes()).isEmpty();
    }

    @Test
    void aComponentsPinsComeInputsFirstInPinOrder() {
        Component flipFlop = place(openDocument, StandardComponentTypes.FLIP_FLOP_DATA, 20, 0, Map.of());

        actions.addComponentPins(flipFlop.id());

        assertThat(probes()).extracting(Probe::target).containsExactly(
                new ProbeTarget.PinTarget(flipFlop.id(), 0), new ProbeTarget.PinTarget(flipFlop.id(), 2),
                new ProbeTarget.PinTarget(flipFlop.id(), 1), new ProbeTarget.PinTarget(flipFlop.id(), 3));
        assertThat(names()).containsExactly("c1.d", "c1.clock", "c1.q", "c1.nQ");
    }

    @Test
    void aNetAlreadyShownAddsNothingAndNamesTheChannelToBlink() {
        place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());                    // out (4,1)
        Component gate = place(openDocument, StandardComponentTypes.BUFFER, 8, -1,
                Map.of(StandardComponentTypes.NEGATE, true));     // in (8,1)
        Wire wire = addWire(4, 1, 8, 1);
        actions.addComponentPins(gate.id());
        String gateInput = probes().get(0).id();

        ProbeActions.AddResult again = actions.addWire(wire.id());

        assertThat(again.addedAny()).isFalse();
        assertThat(again.existingId()).contains(gateInput);
        assertThat(probes()).hasSize(2);
    }

    @Test
    void aWireProbeAnchorsToItsDriverAndAPinlessWireIsNamedAfterTheWire() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());
        Wire driven = addWire(4, 1, 8, 1);
        Wire alone = addWire(20, 20, 24, 20);

        actions.addSelection(List.of(driven.id(), alone.id()));

        assertThat(probes()).extracting(Probe::target).containsExactly(new ProbeTarget.PinTarget(toggle.id(), 0),
                new ProbeTarget.WireTarget(alone.id()));
        assertThat(names()).containsExactly("c1.out", "cable " + alone.id().value());
    }

    @Test
    void theSixtyFifthChannelIsRefused() {
        List<ElementId> switches = new ArrayList<>();
        for (int index = 0; index < 70; index++) {
            switches.add(place(openDocument, StandardComponentTypes.SWITCH, index * 10, 0, Map.of()).id());
        }

        ProbeActions.AddResult result = actions.addSelection(switches);

        assertThat(probes()).hasSize(ProbeActions.MAXIMUM_CHANNELS);
        assertThat(result.capReached()).isTrue();
        assertThat(result.addedIds()).hasSize(ProbeActions.MAXIMUM_CHANNELS);
        assertThat(actions.addComponentPins(switches.get(69)).capReached()).isTrue();
        assertThat(Messages.format("waveform.capReached", ProbeActions.MAXIMUM_CHANNELS))
                .isEqualTo("Se alcanzó el máximo de 64 canales");
    }

    @Test
    void removingSeveralChannelsIsOneUndoStepThatBringsBackTheSameChannels() {
        actions.addSelection(chain());
        actions.rename(ids().get(2), "salida");
        List<Probe> before = probes();

        actions.remove(List.of(before.get(2).id(), before.get(0).id()));

        assertThat(ids()).containsExactly(before.get(1).id());
        assertThat(openDocument.history().undoDescription()).contains("command.removeProbes|2");
        openDocument.history().undo();
        assertThat(probes()).as("one undo: the same ids, targets, names and formats, so their history comes back")
                .containsExactlyElementsOf(before);
    }

    @Test
    void removingOneChannelThroughTheListReadsLikeTheSingleRemove() {
        actions.addSelection(chain());
        List<String> before = ids();

        actions.remove(List.of(before.get(1)));
        assertThat(openDocument.history().undoDescription()).contains("command.removeProbe");

        Command last = openDocument.history().undoCommand().orElseThrow();
        actions.remove(List.of());
        actions.remove(List.of("p99"));
        assertThat(openDocument.history().undoCommand()).as("nothing to remove, no step").containsSame(last);
    }

    @Test
    void renamingMovingAndRemovingAreOneUndoStepEach() {
        actions.addSelection(chain());
        List<String> original = ids();
        String first = original.get(0);
        String second = original.get(1);

        actions.rename(first, "  reloj ");
        assertThat(names()).containsExactly("reloj", "c2.out", "c3.out");
        assertThat(openDocument.history().undoDescription()).contains("command.renameProbe");
        assertThat(storedNames()).containsExactly("reloj", "", "");
        actions.rename(first, " ");
        assertThat(names()).as("an empty name restores the default").containsExactly("c1.out", "c2.out", "c3.out");
        assertThat(storedNames()).containsExactly("", "", "");

        actions.moveDown(first);
        assertThat(ids()).containsExactly(second, first, original.get(2));
        assertThat(openDocument.history().undoDescription()).contains("command.moveProbe");
        actions.moveUp(second);
        assertThat(ids()).as("already first").containsExactly(second, first, original.get(2));
        openDocument.history().undo();
        assertThat(ids()).containsExactlyElementsOf(original);

        actions.remove(second);
        assertThat(ids()).containsExactly(first, original.get(2));
        assertThat(openDocument.history().undoDescription()).contains("command.removeProbe");
        actions.removeAll();
        assertThat(probes()).isEmpty();
        assertThat(openDocument.history().undoDescription()).contains("command.removeAllProbes");
        openDocument.history().undo();
        assertThat(ids()).containsExactly(first, original.get(2));
    }

    @Test
    void topLevelNetsJoinedThroughATemplateGetOneChannel() {
        PassThroughCircuit circuit = PassThroughCircuit.addTo(openDocument);

        ProbeActions.AddResult first = actions.addWire(circuit.left().id());
        ProbeActions.AddResult second = actions.addWire(circuit.rightAcross().id());

        assertThat(first.addedIds()).hasSize(1);
        assertThat(second.addedAny()).isFalse();
        assertThat(second.existingId()).contains(first.addedIds().get(0));
        assertThat(probes()).hasSize(1);
    }

    @Test
    void changingAChannelsFormatIsOneUndoStep() {
        ElementId pinId = place(openDocument, StandardComponentTypes.SWITCH, 0, 0,
                Map.of(StandardComponentTypes.WIDTH, 8)).id();
        actions.addComponentPins(pinId);
        String probeId = probes().get(0).id();
        assertThat(probes().get(0).format()).isEqualTo("hex");

        actions.setFormat(probeId, "ascii");
        assertThat(probes().get(0).format()).isEqualTo("ascii");
        assertThat(probes().get(0).name()).isEmpty();
        openDocument.history().undo();
        assertThat(probes().get(0).format()).isEqualTo("hex");
        openDocument.history().redo();
        assertThat(probes().get(0).format()).isEqualTo("ascii");
        actions.setFormat(probeId, "ascii");
        openDocument.history().undo();
        assertThat(probes().get(0).format()).isEqualTo("hex");
    }

    @Test
    void aChannelTakesEveryFormatAsOneUndoStepEach() {
        ElementId pinId = place(openDocument, StandardComponentTypes.SWITCH, 0, 0,
                Map.of(StandardComponentTypes.WIDTH, 8)).id();
        actions.addComponentPins(pinId);
        String probeId = probes().get(0).id();
        for (String format : List.of("binary", "octal", "decimal", "signed", "float", "fixed:4", "ascii")) {
            actions.setFormat(probeId, format);
            assertThat(probes().get(0).format()).isEqualTo(format);
            openDocument.history().undo();
            assertThat(probes().get(0).format()).isEqualTo("hex");
        }
    }

    @Test
    void renamingKeepsTheFormat() {
        ElementId pinId = place(openDocument, StandardComponentTypes.SWITCH, 0, 0,
                Map.of(StandardComponentTypes.WIDTH, 8)).id();
        actions.addComponentPins(pinId);
        actions.setFormat(probes().get(0).id(), "ascii");
        actions.rename(probes().get(0).id(), "dato");
        assertThat(probes().get(0).format()).isEqualTo("ascii");
    }

    @Test
    void theDataPinOfATeclado() {
        ElementId keyboard = place(openDocument, StandardComponentTypes.KEYBOARD, 0, 0, Map.of()).id();
        actions.addComponentPins(keyboard);
        assertThat(probes()).extracting(Probe::format).containsOnly("ascii", "hex");
        Probe data = probes().stream().filter(probe -> probe.format().equals("ascii")).findFirst().orElseThrow();
        assertThat(((ProbeTarget.PinTarget) data.target()).pinIndex()).isEqualTo(4);
    }

    @Test
    void theDataPinOfATerminalIsAsciiUnlessItsWaveformFormatSaysHex() {
        Component characters = place(openDocument, StandardComponentTypes.TERMINAL, 0, 0, Map.of());
        assertThat(characters.parameters()).as("a new Terminal's default")
                .containsEntry(TerminalTypes.WAVEFORM_FORMAT, "chars");
        ElementId hexOnly = place(openDocument, StandardComponentTypes.TERMINAL, 0, 60,
                Map.of(TerminalTypes.WAVEFORM_FORMAT, "hex")).id();
        actions.addComponentPins(characters.id());
        actions.addComponentPins(hexOnly);
        assertThat(probes()).extracting(Probe::format).containsOnlyOnce("ascii");
        Probe data = probes().stream().filter(probe -> probe.format().equals("ascii")).findFirst().orElseThrow();
        assertThat(((ProbeTarget.PinTarget) data.target()).componentId()).isEqualTo(characters.id());
        assertThat(((ProbeTarget.PinTarget) data.target()).pinIndex()).as("D").isZero();
    }

    @Test
    void aNormalPartsPinsStayHex() {
        actions.addComponentPins(chain().get(0));
        assertThat(probes()).extracting(Probe::format).containsOnly("hex");
    }

    private ElementId constant(int y, Map<String, Object> parameters) {
        return place(openDocument, StandardComponentTypes.CONSTANT, 0, y, parameters).id();
    }

    @Test
    void aFixedPointConstantStartsItsChannelFixedWithItsFractionBits() {
        ElementId constant = constant(0, Map.of("width", 16, "value", "584.0", "format", "fixed", "fraction", 5));
        actions.addComponentPins(constant);
        assertThat(probes()).extracting(Probe::format).containsExactly(Probe.fixedFormat(5));
    }

    @Test
    void aWireOnAFixedPointConstantsNetStartsFixedToo() {
        ElementId constant = constant(0, Map.of("width", 16, "value", "584.0", "format", "fixed", "fraction", 5));
        Component placed = openDocument.document().component(constant).orElseThrow();
        var pin = openDocument.registry().findTypeOf(placed).orElseThrow().pin(0);
        Wire wire = addWire(placed.position().x() + pin.position().x(), placed.position().y() + pin.position().y(),
                placed.position().x() + pin.position().x() + 4, placed.position().y() + pin.position().y());
        actions.addWire(wire.id());
        assertThat(probes()).extracting(Probe::format).containsExactly(Probe.fixedFormat(5));
    }

    @Test
    void anOutputPinInHexStartsItsChannelInHexAndInDecimalInDecimal() {
        ElementId hexPin = place(openDocument, StandardComponentTypes.OUTPUT_PIN, 0, 0,
                Map.of("width", 8, "format", "decimal")).id();
        actions.addComponentPins(hexPin);
        assertThat(probes()).extracting(Probe::format).containsExactly("decimal");
    }

    @Test
    void aSignedConstantAndAnAutoOneFollowTheirPart() {
        actions.addComponentPins(constant(0, Map.of("width", 8, "value", "-3", "format", "signed")));
        actions.addComponentPins(constant(20, Map.of("width", 8, "value", "3", "format", "auto")));
        assertThat(probes()).extracting(Probe::format).containsExactly("signed", "hex");
    }

    @Test
    void aFloatConstantAtAWidthWithoutFloatKeepsTheDefault() {
        actions.addComponentPins(constant(0, Map.of("width", 8, "value", "3", "format", "float")));
        actions.addComponentPins(constant(20, Map.of("width", 32, "value", "1.5", "format", "float")));
        assertThat(probes()).extracting(Probe::format).containsExactly("hex", "float");
    }

    @Test
    void aWireWithNoPartThatHasAFormatKeepsTheDefault() {
        Wire wire = addWire(0, 0, 4, 0);
        actions.addWire(wire.id());
        assertThat(probes()).extracting(Probe::format).containsExactly("hex");
    }

    @Test
    void aSavedChannelKeepsItsFormatWhenAnotherIsAddedOrTheFormatIsChosen() {
        ElementId constant = constant(0, Map.of("width", 16, "value", "584.0", "format", "fixed", "fraction", 5));
        actions.addComponentPins(constant);
        String probeId = probes().get(0).id();
        actions.setFormat(probeId, "binary");
        actions.addComponentPins(constant);
        assertThat(probes()).extracting(Probe::format).containsExactly("binary");
    }
}
