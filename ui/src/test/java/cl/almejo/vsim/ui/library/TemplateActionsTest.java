package cl.almejo.vsim.ui.library;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.core.memory.MemoryLinkPaths;
import cl.almejo.vsim.core.netlist.NetId;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.awt.geom.Point2D;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;

class TemplateActionsTest {

    /** An absolute link as VSim stores it: on Windows it has a drive («D:/home/…»). */
    private static final String LINKED_FILE = MemoryLinkPaths.storedLinkPath(
            Path.of("/home/curso/programas/datos.hex"), Optional.empty());

    @TempDir
    Path directory;

    private TemplateFixture fixture;

    @BeforeEach
    void create() {
        fixture = new TemplateFixture(directory.resolve("library"));
    }

    @AfterEach
    void close() {
        fixture.close();
    }

    static List<String> texts(JPopupMenu menu) {
        List<String> texts = new ArrayList<>();
        for (java.awt.Component child : menu.getComponents()) {
            texts.add(child instanceof JMenuItem item ? item.getText() : "---");
        }
        return texts;
    }

    static List<String> texts(JMenu menu) {
        List<String> texts = new ArrayList<>();
        for (int index = 0; index < menu.getItemCount(); index++) {
            texts.add(menu.getItem(index) == null ? "---" : menu.getItem(index).getText());
        }
        return texts;
    }

    private JPopupMenu contribute(DocumentElement target) {
        JPopupMenu menu = new JPopupMenu();
        fixture.features.actions().contributor().contribute(menu, Optional.of(target),
                fixture.view.canvas().selection(), new Point2D.Double());
        return menu;
    }

    @Test
    void aSelectionWithoutInterfacePinsExplainsWhyAndOpensNothing() {
        assertThat(fixture.features.actions().createComponent().isEnabled()).isFalse();
        Component gate = fixture.place(StandardComponentTypes.BUFFER, 0, 0, "");
        fixture.select(gate);
        assertThat(fixture.features.actions().createComponent().isEnabled()).isTrue();

        perform(fixture.features.actions().createComponent());

        assertThat(fixture.dialogs.messages).containsExactly(Messages.text("template.noInterfacePins"));
        assertThat(fixture.dialogs.forms).isEmpty();
        assertThat(fixture.openDocument.document().definitions()).isEmpty();
    }

    @Test
    void creatingReplacesTheSelectionInOneUndoStepAndWritesTheLibrary() {
        fixture.drawInverter(0, 0);
        fixture.dialogs.acceptForm(form -> form.setName("Negador"));

        perform(fixture.features.actions().createComponent());

        CircuitDocument document = fixture.openDocument.document();
        assertThat(fixture.dialogs.forms).singleElement().satisfies(form -> {
            assertThat(form.inputNames()).containsExactly("a");
            assertThat(form.outputNames()).containsExactly("y");
        });
        Component instance = document.components().get(0);
        assertThat(document.components()).hasSize(1);
        assertThat(instance.typeId()).isEqualTo("subcircuit:negador");
        assertThat(instance.position()).isEqualTo(GridPoint.ORIGIN);
        assertThat(fixture.view.canvas().selection().ids()).containsExactly(instance.id());
        assertThat(document.definition("negador")).isPresent();
        assertThat(fixture.library.find("negador")).isPresent();
        assertThat(directory.resolve("library").resolve("negador.vsimcomponent.json")).isRegularFile();

        fixture.openDocument.history().undo();
        assertThat(document.components()).hasSize(3);
        assertThat(document.definitions()).isEmpty();
        assertThat(fixture.library.find("negador")).isPresent();

        fixture.openDocument.history().redo();
        assertThat(document.components()).singleElement()
                .extracting(Component::typeId).isEqualTo("subcircuit:negador");
    }

    @Test
    void theNewComponentSimulatesLikeItsParts() {
        fixture.drawInverter(0, 0);
        fixture.dialogs.acceptForm(form -> form.setName("Negador"));
        perform(fixture.features.actions().createComponent());

        fixture.place(StandardComponentTypes.SWITCH, -4, 1, Map.of("value", "1"));
        Component led = fixture.place(StandardComponentTypes.LED, 5, -1, Map.of());

        waitUntil(() -> fixture.stateOf(led).equals(new VisibleState.LedState(Value.ZERO)));
    }

    @Test
    void wiresThatCrossedTheSelectionEdgeEndOnTheInstancePins() {
        fixture.drawInverter(0, 0);
        Component source = fixture.place(StandardComponentTypes.SWITCH, -2, -5, Map.of("value", "0"));
        Component led = fixture.place(StandardComponentTypes.LED, 9, -1, Map.of());
        List<Wire> outside = List.of(
                new Wire(fixture.openDocument.document().newWireId(), new GridPoint(2, -4), new GridPoint(2, 2)),
                new Wire(fixture.openDocument.document().newWireId(), new GridPoint(6, 2), new GridPoint(10, 2)));
        fixture.openDocument.execute(new AddElementsCommand(outside));
        waitUntil(() -> fixture.stateOf(led).equals(new VisibleState.LedState(Value.ONE)));
        fixture.dialogs.acceptForm(form -> form.setName("Negador"));

        perform(fixture.features.actions().createComponent());

        CircuitDocument document = fixture.openDocument.document();
        ComponentType switchType = fixture.openDocument.registry().require(StandardComponentTypes.SWITCH);
        assertThat(document.components()).extracting(Component::typeId)
                .containsExactlyInAnyOrder(StandardComponentTypes.SWITCH, StandardComponentTypes.LED,
                        "subcircuit:negador");
        assertThat(document.wires()).hasSize(3); // the two outside wires and the bridge to the instance input
        assertThat(fixture.dialogs.messages).isEmpty();
        assertThat(netOf(outside.get(0))).isNotEqualTo(netOf(outside.get(1)));
        fixture.openDocument.execute(new ChangeParametersCommand(source.id(), switchType, Map.of("value", "1")));
        waitUntil(() -> fixture.stateOf(led).equals(new VisibleState.LedState(Value.ZERO)));
        fixture.openDocument.execute(new ChangeParametersCommand(source.id(), switchType, Map.of("value", "0")));
        waitUntil(() -> fixture.stateOf(led).equals(new VisibleState.LedState(Value.ONE)));

        fixture.openDocument.history().undo(); // the two switch changes
        fixture.openDocument.history().undo();
        fixture.openDocument.history().undo(); // the creation, bridges included
        assertThat(document.wires()).hasSize(2);
        assertThat(document.components()).hasSize(5);
    }

    @Test
    void aPinThatWouldLandOnAnOutsideWireKeepsThePartsAndOnlyAddsTheComponent() {
        Component input = fixture.place(InterfacePins.INPUT_PIN, 0, 0, "a");
        Component first = fixture.place(InterfacePins.OUTPUT_PIN, 6, 3, "y1");   // point (6,4)
        Component second = fixture.place(InterfacePins.OUTPUT_PIN, 6, 5, "y2");  // point (6,6) → instance pin (6,4)
        List<Wire> outside = List.of(
                new Wire(fixture.openDocument.document().newWireId(), new GridPoint(6, 4), new GridPoint(12, 4)),
                new Wire(fixture.openDocument.document().newWireId(), new GridPoint(6, 6), new GridPoint(12, 6)));
        fixture.openDocument.execute(new AddElementsCommand(outside));
        fixture.select(input, first, second);
        fixture.dialogs.acceptForm(form -> form.setName("Doble salida"));

        perform(fixture.features.actions().createComponent());

        assertNotReplaced(List.of(input, first, second), outside, "doble-salida");
        assertThat(netOf(outside.get(0))).isNotEqualTo(netOf(outside.get(1)));
        assertThat(fixture.dialogs.messages).containsExactly("No se reemplazó la selección: el pin y2 quedaría sobre "
                + "otro cable o pin. El componente quedó en Mis componentes.");
        fixture.openDocument.history().undo();
        assertThat(fixture.openDocument.document().definitions()).isEmpty();
        assertThat(fixture.openDocument.document().components()).hasSize(3);
    }

    @Test
    void aPinThatWouldLandOnAnUnrelatedWireKeepsTheParts() {
        List<Component> parts = fixture.drawInverter(10, 10);
        Wire unrelated = new Wire(fixture.openDocument.document().newWireId(), new GridPoint(10, 12),
                new GridPoint(10, 20)); // where the instance input will be; nothing touched "a" before
        fixture.openDocument.execute(new AddElementsCommand(List.of(unrelated)));
        fixture.select(parts.toArray(Component[]::new));
        fixture.dialogs.acceptForm(form -> form.setName("Negador"));

        perform(fixture.features.actions().createComponent());

        assertNotReplaced(parts, List.of(unrelated), "negador");
        assertThat(fixture.dialogs.messages).singleElement().asString()
                .startsWith("No se reemplazó la selección: el pin a ");
    }

    @Test
    void pinsWithoutAClearRouteAreNamedAfterTheReplace() {
        Component first = fixture.place(InterfacePins.INPUT_PIN, 0, 0, "a");   // point (2,1)
        Component second = fixture.place(InterfacePins.INPUT_PIN, 0, 4, "b");  // point (2,5)
        Component output = fixture.place(InterfacePins.OUTPUT_PIN, 6, 0, "y");
        fixture.openDocument.execute(new AddElementsCommand(List.of(
                new Wire(fixture.openDocument.document().newWireId(), new GridPoint(2, -4), new GridPoint(2, 1)),
                new Wire(fixture.openDocument.document().newWireId(), new GridPoint(2, 5), new GridPoint(2, 10)))));
        fixture.select(first, second, output);
        fixture.dialogs.acceptForm(form -> {
            form.setName("Par");
            form.moveInput(0, 1); // b first: every route of a then crosses b's bridge
        });

        perform(fixture.features.actions().createComponent());

        assertThat(fixture.openDocument.document().components()).singleElement()
                .extracting(Component::typeId).isEqualTo("subcircuit:par");
        assertThat(fixture.openDocument.document().wires()).hasSize(4); // two outside wires and b's two-piece bridge
        assertThat(fixture.dialogs.messages)
                .containsExactly("Estos pines quedaron sin conectar: a. Conéctalos a mano.");
    }

    @Test
    void replacingASelectionThatSplitsATunnelNameSaysWhichNames() {
        List<Component> parts = new java.util.ArrayList<>(fixture.drawInverter(0, 0));
        parts.add(fixture.place(StandardComponentTypes.TUNNEL_ENTRANCE, 0, 10, Map.of("name", "CLK")));
        parts.add(fixture.place(StandardComponentTypes.TUNNEL_ENTRANCE, 0, 14, Map.of("name", "SEL")));
        parts.add(fixture.place(StandardComponentTypes.TUNNEL_EXIT, 10, 14, Map.of("name", "SEL")));
        fixture.place(StandardComponentTypes.TUNNEL_EXIT, 40, 40, Map.of("name", "CLK"));
        fixture.select(parts.toArray(Component[]::new));
        fixture.dialogs.acceptForm(form -> form.setName("Negador"));

        perform(fixture.features.actions().createComponent());

        assertThat(fixture.dialogs.messages).containsExactly(Messages.format("template.tunnelsSplit", "CLK"));
    }

    private void assertNotReplaced(List<Component> parts, List<Wire> wires, String definitionId) {
        CircuitDocument document = fixture.openDocument.document();
        assertThat(document.components()).containsExactlyInAnyOrderElementsOf(parts);
        assertThat(document.wires()).containsExactlyInAnyOrderElementsOf(wires);
        assertThat(document.definition(definitionId)).isPresent();
        assertThat(fixture.library.find(definitionId)).isPresent();
    }

    private NetId netOf(Wire wire) {
        return new NetlistCompiler(fixture.openDocument.registry()).compile(fixture.openDocument.document())
                .netForWire(wire.id()).orElseThrow().id();
    }

    @Test
    void aLinkedMemoryWithTheChoiceUncheckedGoesWithItsWordsButWithoutItsLink() {
        List<Component> parts = new java.util.ArrayList<>(fixture.drawInverter(0, 0));
        parts.add(fixture.place(StandardComponentTypes.RAM, 0, 20, Map.of(MemoryTypes.CONTENTS, "@0 3A",
                MemoryTypes.LINK, LINKED_FILE)));
        fixture.select(parts.toArray(Component[]::new));
        fixture.dialogs.acceptForm(form -> {
            form.setName("Con memoria");
            form.setKeepMemoryLinks(false);
        });

        perform(fixture.features.actions().createComponent());

        Component inner = fixture.openDocument.document().definition("con-memoria").orElseThrow().body().components()
                .stream().filter(component -> component.typeId().equals(StandardComponentTypes.RAM)).findFirst()
                .orElseThrow();
        assertThat(inner.parameters()).containsEntry(MemoryTypes.CONTENTS, "@0 3A").containsEntry(MemoryTypes.LINK, "");
        assertThat(fixture.dialogs.messages).containsExactly(
                "El enlace a datos.hex no viaja dentro del componente; se guardó una copia");
    }

    private List<Component> inverterWithLinkedRam() {
        List<Component> parts = new ArrayList<>(fixture.drawInverter(0, 0));
        parts.add(fixture.place(StandardComponentTypes.RAM, 0, 20, Map.of(MemoryTypes.CONTENTS, "@0 3A",
                MemoryTypes.LINK, LINKED_FILE)));
        fixture.select(parts.toArray(Component[]::new));
        return parts;
    }

    private Component innerRam(String definitionId) {
        return fixture.openDocument.document().definition(definitionId).orElseThrow().body().components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.RAM)).findFirst().orElseThrow();
    }

    @Test
    void theKeepLinksChoiceIsOfferedOnlyWithALinkedMemoryAtTheFirstLevel() {
        fixture.drawInverter(0, 0);
        fixture.dialogs.acceptForm(form -> form.setName("Sin memoria"));
        perform(fixture.features.actions().createComponent());
        assertThat(fixture.dialogs.forms.get(0).offersMemoryLinks()).isFalse();

        inverterWithLinkedRam();
        fixture.dialogs.acceptForm(form -> form.setName("Con memoria"));
        perform(fixture.features.actions().createComponent());
        assertThat(fixture.dialogs.forms.get(1).offersMemoryLinks()).isTrue();
        assertThat(fixture.dialogs.forms.get(1).keepMemoryLinks()).isTrue();
    }

    @Test
    void aLinkedMemoryOnlyInsideANestedPieceDoesNotOfferTheChoice() {
        Component innerRam = fixture.openDocument.registry().require(StandardComponentTypes.RAM).newComponent(
                new cl.almejo.vsim.core.document.ElementId("c1"), new GridPoint(0, 0),
                cl.almejo.vsim.core.geometry.Rotation.R0, Map.of(MemoryTypes.LINK, LINKED_FILE),
                "");
        fixture.openDocument.execute(new cl.almejo.vsim.core.command.PutDefinitionsCommand(List.of(
                new ComponentDefinition("memoria", "Memoria", "", new cl.almejo.vsim.core.geometry.GridSize(4, 4),
                        List.of(), new cl.almejo.vsim.core.io.CircuitFragment(List.of(innerRam), List.of(),
                        List.of())))));
        Component nest = fixture.place(cl.almejo.vsim.core.library.SubcircuitTypes.typeIdOf("memoria"), 30, 0,
                Map.of());
        List<Component> parts = new ArrayList<>(fixture.drawInverter(0, 0));
        parts.add(nest);
        fixture.select(parts.toArray(Component[]::new));
        fixture.dialogs.acceptForm(form -> form.setName("Envoltura"));

        perform(fixture.features.actions().createComponent());

        assertThat(fixture.dialogs.forms).hasSize(1);
        assertThat(fixture.dialogs.forms.get(0).offersMemoryLinks()).isFalse();
        assertThat(fixture.dialogs.messages).isEmpty();
    }

    @Test
    void keepingTheLinksPutsTheLinkInTheDefinitionAndItSurvivesSaveAndReopen() throws Exception {
        inverterWithLinkedRam();
        fixture.dialogs.acceptForm(form -> {
            form.setName("Con memoria");
            assertThat(form.keepMemoryLinks()).isTrue();
        });

        perform(fixture.features.actions().createComponent());

        assertThat(innerRam("con-memoria").parameters()).containsEntry(MemoryTypes.CONTENTS, "@0 3A")
                .containsEntry(MemoryTypes.LINK, LINKED_FILE);
        assertThat(fixture.dialogs.messages).isEmpty();
        assertThat(fixture.library.find("con-memoria").orElseThrow().root().body().components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.RAM))
                .map(component -> component.parameters().get(MemoryTypes.LINK))).containsExactly(
                LINKED_FILE);
        Path circuit = directory.resolve("curso/cpu.vsim");
        Files.createDirectories(circuit.getParent());
        fixture.openDocument.save(circuit);
        OpenDocument reopened = OpenDocument.open(circuit, fixture.openDocument.registry());
        try {
            Component inner = reopened.document().definition("con-memoria").orElseThrow().body().components()
                    .stream().filter(component -> component.typeId().equals(StandardComponentTypes.RAM))
                    .findFirst().orElseThrow();
            assertThat(inner.parameters()).containsEntry(MemoryTypes.LINK, LINKED_FILE);
        } finally {
            reopened.close();
        }
    }

    @Test
    void keepingTheLinksIsOneUndoStep() {
        inverterWithLinkedRam();
        fixture.dialogs.acceptForm(form -> form.setName("Con memoria"));
        perform(fixture.features.actions().createComponent());

        fixture.openDocument.history().undo();

        assertThat(fixture.openDocument.document().definitions()).isEmpty();
        assertThat(fixture.openDocument.document().components()).hasSize(4);
    }

    @Test
    void uncheckingTheLinksDropsThemWithTheNotice() {
        inverterWithLinkedRam();
        fixture.dialogs.acceptForm(form -> {
            form.setName("Con memoria");
            form.setKeepMemoryLinks(false);
        });

        perform(fixture.features.actions().createComponent());

        assertThat(innerRam("con-memoria").parameters()).containsEntry(MemoryTypes.CONTENTS, "@0 3A")
                .containsEntry(MemoryTypes.LINK, "");
        assertThat(fixture.dialogs.messages).containsExactly(
                "El enlace a datos.hex no viaja dentro del componente; se guardó una copia");
    }

    /** A «Negador» definition made from an inverter elsewhere, then an inverter with a linked RAM selected. */
    private void negadorDefinedAndAnInverterWithLinkedRamSelected() {
        fixture.drawInverter(60, 0);
        fixture.dialogs.acceptForm(form -> form.setName("Negador"));
        perform(fixture.features.actions().createComponent());
        inverterWithLinkedRam();
    }

    @Test
    void aMachinesContextMenuShowsDesarmarDisabledWithItsReason() {
        Component machine = placedMachine();
        fixture.select(machine);

        JMenuItem disassemble = itemCalled(contribute(machine), Messages.text("action.disassemble"));

        assertThat(disassemble.isEnabled()).isFalse();
        assertThat(disassemble.getToolTipText()).isEqualTo(Messages.text("machine.refused.disassemble"));
        assertThat(cl.almejo.vsim.ui.actions.Actions.disabledReason(disassemble.getAction()))
                .contains(Messages.text("machine.refused.disassemble"));
    }

    @Test
    void disassemblingAMachineIsRefusedWithItsReasonAndNothingChanges() {
        Component machine = placedMachine();
        List<Component> before = fixture.openDocument.document().components();

        fixture.features.actions().disassemble(machine);

        assertThat(fixture.dialogs.messages).containsExactly(Messages.text("machine.refused.disassemble"));
        assertThat(fixture.openDocument.document().components()).isEqualTo(before);
    }

    @Test
    void updatingAComponentNeverOffersAMachineAsTheOneToReplace() {
        fixture.drawInverter(60, 0);
        fixture.dialogs.acceptForm(form -> form.setName("Negador"));
        perform(fixture.features.actions().createComponent());
        placedMachine();
        fixture.drawInverter(0, 40);
        fixture.dialogs.acceptForm(form -> { });

        perform(fixture.features.actions().updateComponent());

        assertThat(fixture.dialogs.forms.get(1).targets()).extracting(ComponentDefinition::id)
                .containsExactly("negador");
    }

    @Test
    void updatingWhenTheOnlyComponentsAreMachinesSaysWhyAndOpensNothing() {
        placedMachine();
        fixture.drawInverter(0, 40);

        perform(fixture.features.actions().updateComponent());

        assertThat(fixture.dialogs.messages).containsExactly(Messages.text("machine.refused.update"));
        assertThat(fixture.dialogs.forms).isEmpty();
    }

    /** A new state machine «Máquina 1» placed at (40, 0). */
    private Component placedMachine() {
        ComponentDefinition machine = MachineDefinitions.create("maquina-abc123", "Máquina 1");
        fixture.openDocument.execute(new PutDefinitionsCommand(List.of(machine)));
        return fixture.place(SubcircuitTypes.typeIdOf(machine.id()), 40, 0, "");
    }

    private static JMenuItem itemCalled(JPopupMenu menu, String text) {
        for (java.awt.Component child : menu.getComponents()) {
            if (child instanceof JMenuItem item && text.equals(item.getText())) {
                return item;
            }
        }
        throw new AssertionError("no item " + text + " in " + texts(menu));
    }

    @Test
    void updatingOffersTheKeepLinksChoiceCheckedOnlyWithALinkedMemoryAtTheFirstLevel() {
        fixture.drawInverter(60, 0);
        fixture.dialogs.acceptForm(form -> form.setName("Negador"));
        perform(fixture.features.actions().createComponent());
        fixture.drawInverter(0, 40);
        fixture.dialogs.acceptForm(form -> { });
        perform(fixture.features.actions().updateComponent());
        assertThat(fixture.dialogs.forms.get(1).offersMemoryLinks()).isFalse();

        inverterWithLinkedRam();
        fixture.dialogs.acceptForm(form -> { });
        perform(fixture.features.actions().updateComponent());
        assertThat(fixture.dialogs.forms.get(2).offersMemoryLinks()).isTrue();
        assertThat(fixture.dialogs.forms.get(2).keepMemoryLinks()).isTrue();
    }

    @Test
    void updatingWithTheLinksKeptPutsTheLinkInTheDefinitionWithoutANotice() {
        negadorDefinedAndAnInverterWithLinkedRamSelected();
        fixture.dialogs.acceptForm(form -> assertThat(form.keepMemoryLinks()).isTrue());

        perform(fixture.features.actions().updateComponent());

        assertThat(innerRam("negador").parameters()).containsEntry(MemoryTypes.CONTENTS, "@0 3A")
                .containsEntry(MemoryTypes.LINK, LINKED_FILE);
        assertThat(fixture.dialogs.messages).isEmpty();
        assertThat(fixture.library.find("negador").orElseThrow().root().body().components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.RAM))
                .map(component -> component.parameters().get(MemoryTypes.LINK))).containsExactly(
                LINKED_FILE);
    }

    @Test
    void updatingWithTheLinksUncheckedCopiesTheWordsWithTheNotice() {
        negadorDefinedAndAnInverterWithLinkedRamSelected();
        fixture.dialogs.acceptForm(form -> form.setKeepMemoryLinks(false));

        perform(fixture.features.actions().updateComponent());

        assertThat(innerRam("negador").parameters()).containsEntry(MemoryTypes.CONTENTS, "@0 3A")
                .containsEntry(MemoryTypes.LINK, "");
        assertThat(fixture.dialogs.messages).containsExactly(
                "El enlace a datos.hex no viaja dentro del componente; se guardó una copia");
    }

    @Test
    void keepingTheSelectionOnlyAddsTheDefinition() {
        List<Component> parts = fixture.drawInverter(0, 0);
        fixture.dialogs.acceptForm(form -> {
            form.setName("Negador");
            form.setReplaceSelection(false);
        });

        perform(fixture.features.actions().createComponent());

        CircuitDocument document = fixture.openDocument.document();
        assertThat(document.components()).containsExactlyElementsOf(parts);
        assertThat(document.definition("negador")).isPresent();
        fixture.openDocument.history().undo();
        assertThat(document.definitions()).isEmpty();
        assertThat(document.components()).hasSize(3);
    }

    @Test
    void cancellingChangesNothingAndATakenIdGetsANumber() throws Exception {
        ComponentDefinition inverter = ExampleDefinitions.inverter();
        fixture.service.save(new DefinitionBundle(new ComponentDefinition("negador", "Otro", "", inverter.size(),
                inverter.pinout(), inverter.body()), List.of()));
        fixture.drawInverter(0, 0);
        CircuitDocument document = fixture.openDocument.document();

        fixture.dialogs.cancelForm();
        perform(fixture.features.actions().createComponent());
        assertThat(document.definitions()).isEmpty();
        assertThat(document.components()).hasSize(3);

        fixture.dialogs.acceptForm(form -> form.setName("Negador"));
        perform(fixture.features.actions().createComponent());
        assertThat(document.definition("negador-2")).isPresent();
        assertThat(fixture.library.find("negador").orElseThrow().root().name()).isEqualTo("Otro");
    }

    @Test
    void aLibraryThatCannotBeWrittenIsReportedAndTheCircuitKeepsTheComponent() throws Exception {
        Path blocked = directory.resolve("blocked");
        Files.writeString(blocked, "a file where the library directory should be");
        try (TemplateFixture broken = new TemplateFixture(blocked)) {
            broken.drawInverter(0, 0);
            broken.dialogs.acceptForm(form -> form.setName("Negador"));

            perform(broken.features.actions().createComponent());

            assertThat(broken.dialogs.errors).singleElement().asString().contains("negador.vsimcomponent.json");
            assertThat(broken.openDocument.document().definition("negador")).isPresent();
            assertThat(broken.library.entries()).isEmpty();
        }
    }

    @Test
    void theEditMenuTheContextMenuAndTheExtensionOfferTheAction() {
        assertThat(texts(fixture.view.menu(MenuId.EDIT))).contains("Crear componente desde selección…");
        List<Component> parts = fixture.drawInverter(0, 0);
        assertThat(texts(contribute(parts.get(1)))).containsExactly("Crear componente desde selección…");
        Component lone = fixture.place(StandardComponentTypes.BUFFER, 20, 0, "");
        fixture.select(lone);
        assertThat(texts(contribute(lone))).isEmpty();
        // A single test part can become a component (it would be its pin), like from the Edit menu.
        Component clock = fixture.place(StandardComponentTypes.CLOCK, 20, 10, "");
        fixture.select(clock);
        assertThat(texts(contribute(clock))).containsExactly("Crear componente desde selección…");

        try (OpenDocument other = OpenDocument.createEmpty(StandardComponentTypes.registry())) {
            EditorView extended = new EditorView(other, fixture.services()
                    .withExtensions(List.of(new TemplatesExtension(fixture.service, fixture.dialogs))),
                    NO_WINDOW);
            assertThat(texts(extended.menu(MenuId.EDIT))).contains("Crear componente desde selección…");
            extended.dispose();
        }
    }
}
