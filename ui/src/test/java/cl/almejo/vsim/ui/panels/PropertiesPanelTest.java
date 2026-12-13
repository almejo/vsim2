package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.AddWireCommand;
import cl.almejo.vsim.core.command.ChangeFrameCommand;
import cl.almejo.vsim.core.command.CreateFrameCommand;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.FrameTint;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.command.RenameCircuitCommand;
import cl.almejo.vsim.core.command.SetLabelCommand;
import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.NoteColor;
import cl.almejo.vsim.core.document.NoteStyle;
import cl.almejo.vsim.core.document.StickyChecklist;
import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.StickyText;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.Selection;
import cl.almejo.vsim.ui.clipboard.FragmentTransferable;
import cl.almejo.vsim.ui.i18n.Descriptions;
import cl.almejo.vsim.ui.i18n.FrameTintNames;
import cl.almejo.vsim.ui.paint.ColorSchemes;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.wiring.SelectionMoves;
import cl.almejo.vsim.ui.theme.FlatLafInstaller;
import cl.almejo.vsim.ui.theme.ReadableColors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JFormattedTextField;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.LookAndFeel;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.text.JTextComponent;
import java.awt.Color;
import java.awt.datatransfer.StringSelection;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.layOut;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

class PropertiesPanelTest {

    private final OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
    private final Selection selection = new Selection();
    private PropertiesPanel panel;

    @BeforeEach
    void create() {
        panel = new PropertiesPanel(openDocument, selection);
    }

    @AfterEach
    void close() {
        panel.dispose();
        openDocument.close();
    }

    private Component gate(int x) {
        return place(openDocument, StandardComponentTypes.BUFFER, x, 0, Map.of(StandardComponentTypes.NEGATE, true));
    }

    private Component current(Component component) {
        return openDocument.document().component(component.id()).orElseThrow();
    }

    private static void typeInto(JSpinner spinner, String text) {
        ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().setText(text);
    }

    @Test
    void anExtensionsRowsComeAfterTheParametersUntilItTakesThemBack() {
        Component gate = gate(0);
        javax.swing.JLabel extra = new javax.swing.JLabel("extra");
        Runnable remove = panel.addComponentRows((component, rows) -> rows.add("Más", extra));
        selection.select(gate.id());
        java.util.List<java.awt.Component> children = java.util.List.of(panel.getComponents());
        assertThat(children).contains(extra);
        assertThat(children.indexOf(extra)).isGreaterThan(children.indexOf(panel.textField()));

        remove.run();
        panel.refresh();
        assertThat(panel.getComponents()).doesNotContain(extra);
    }

    /** A row placed before «Etiqueta» (a machine's name) stays first after the label's own edit (review focus 3). */
    @Test
    void aRowPlacedBeforeTheLabelStaysFirstAfterALabelEdit() {
        Component gate = gate(0);
        javax.swing.JLabel name = new javax.swing.JLabel("nombre");
        panel.addComponentRows(new PlacedRows(PropertiesPanel.RowsPlace.BEFORE_LABEL,
                (component, rows) -> rows.add("Nombre", name)));
        panel.addComponentRows((component, rows) -> rows.add("Más", new javax.swing.JLabel("extra")));
        selection.select(gate.id());

        panel.textField().setText("U1");
        panel.textField().postActionEvent();

        java.util.List<java.awt.Component> children = java.util.List.of(panel.getComponents());
        assertThat(current(gate).label()).isEqualTo("U1");
        assertThat(children).containsOnlyOnce(name);
        assertThat(children.indexOf(name)).isLessThan(children.indexOf(panel.textField()));
    }

    /** What a row before «Etiqueta» left pending still runs after the label's edit asked the other rows again. */
    @Test
    void aPendingCommitOfARowBeforeTheLabelSurvivesALabelEdit() {
        Component gate = gate(0);
        java.util.List<String> commits = new java.util.ArrayList<>();
        panel.addComponentRows(new PlacedRows(PropertiesPanel.RowsPlace.BEFORE_LABEL,
                (component, rows) -> rows.onCommit(() -> commits.add("before"))));
        panel.addComponentRows((component, rows) -> {
            rows.add("Más", new javax.swing.JLabel("extra"));
            rows.onCommit(() -> commits.add("after"));
        });
        selection.select(gate.id());
        panel.textField().setText("U1");
        panel.textField().postActionEvent();
        commits.clear();

        selection.clear();

        assertThat(commits).containsExactlyInAnyOrder("before", "after");
    }

    /** {@code rows} placed at {@code place}. */
    private record PlacedRows(PropertiesPanel.RowsPlace place, PropertiesPanel.ComponentRows rows)
            implements PropertiesPanel.ComponentRows {
        @Override
        public void addRows(Component component, PropertiesPanel.Rows target) {
            rows.addRows(component, target);
        }
    }

    @Test
    void aRefreshWhileTypingKeepsWhatIsTypedAndAppliesNothing() {
        Component gate = gate(0);
        selection.select(gate.id());
        long changes = openDocument.changeCount();
        javax.swing.JTextField typing = panel.textField();
        typing.setText("A1");
        panel.typingProbe(() -> true);

        panel.refresh();

        assertThat(panel.textField()).isSameAs(typing);
        assertThat(typing.getText()).isEqualTo("A1");
        assertThat(openDocument.changeCount()).isEqualTo(changes);
    }

    @Test
    void nothingSelectedSaysSo() {
        assertThat(panel.card().subtitle()).isEqualTo("Sin selección");
        assertThat(panel.textField()).isNull();
    }

    @Test
    void theCircuitNamePlaceholderFitsTheFieldAtTheDefaultInspectorWidth() {
        panel.setSize(cl.almejo.vsim.ui.window.InspectorPanel.PREFERRED_WIDTH, 600);
        layOut(panel);
        JTextField name = panel.circuitNameField();
        java.awt.FontMetrics metrics = name.getFontMetrics(name.getFont());
        String placeholder = (String) name.getClientProperty("JTextField.placeholderText");
        java.awt.Insets insets = name.getInsets();
        assertThat(metrics.stringWidth(placeholder)).isLessThanOrEqualTo(name.getWidth() - insets.left - insets.right);
    }

    private static void layOut(java.awt.Container container) {
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof java.awt.Container inner) {
                layOut(inner);
            }
        }
    }

    @Test
    void nothingSelectedShowsTheCircuitNameAndEditingItIsOneUndoStep() {
        openDocument.document().setName("Sumador");
        panel.refresh();
        JTextField name = panel.circuitNameField();
        assertThat(name.getText()).isEqualTo("Sumador");
        assertThat(captionOf(name)).isEqualTo("Nombre del circuito");

        name.setText("Sumador de 4 bits");
        name.postActionEvent();

        assertThat(openDocument.document().name()).isEqualTo("Sumador de 4 bits");
        assertThat(openDocument.isModified()).isTrue();
        assertThat(openDocument.history().undoDescription()).contains("command.renameCircuit");
        openDocument.history().undo();
        assertThat(openDocument.document().name()).isEqualTo("Sumador");
        assertThat(panel.circuitNameField().getText()).isEqualTo("Sumador");
        openDocument.history().redo();
        assertThat(panel.circuitNameField().getText()).isEqualTo("Sumador de 4 bits");
    }

    @Test
    void theCircuitCardFollowsTheCircuitNameOnRenameUndoAndRedo() {
        assertThat(panel.card().title()).isEqualTo("Circuito sin nombre");
        JTextField name = panel.circuitNameField();

        name.setText("Sumador 4 bits");
        name.postActionEvent();
        assertThat(panel.card().title()).isEqualTo("Sumador 4 bits");
        openDocument.history().undo();
        assertThat(panel.card().title()).isEqualTo("Circuito sin nombre");
        openDocument.history().redo();
        assertThat(panel.card().title()).isEqualTo("Sumador 4 bits");
    }

    @Test
    void theCircuitCardFollowsANameTheAiGives() {
        openDocument.execute(RenameCircuitCommand
                .renaming(openDocument.document(), "Contador").orElseThrow());

        assertThat(panel.card().title()).isEqualTo("Contador");
    }

    @Test
    void aBlankCircuitNameIsRefusedWithAMessage() {
        openDocument.document().setName("Sumador");
        panel.refresh();
        long changes = openDocument.changeCount();

        panel.circuitNameField().setText("   ");
        panel.circuitNameField().postActionEvent();

        assertThat(openDocument.document().name()).isEqualTo("Sumador");
        assertThat(openDocument.changeCount()).isEqualTo(changes);
        assertThat(panel.error()).isEqualTo("El nombre del circuito no puede quedar vacío");
    }

    @Test
    void selectingSomethingHidesTheCircuitName() {
        Component gate = gate(0);
        selection.select(gate.id());

        assertThat(panel.circuitNameField()).isNull();
    }

    private String captionOf(java.awt.Component editor) {
        return Arrays.stream(panel.getComponents())
                .filter(child -> child instanceof javax.swing.JLabel label && label.getLabelFor() == editor)
                .map(child -> ((javax.swing.JLabel) child).getText()).findFirst().orElse(null);
    }

    @Test
    void severalElementsShowTheirCount() {
        Component first = gate(0);
        Component second = gate(10);
        selection.set(List.of(first.id(), second.id()));
        assertThat(panel.card().title()).isEqualTo("2 elementos");
    }

    @Test
    void aWireShowsItsLength() {
        Wire wire = new Wire(openDocument.document().newWireId(), new GridPoint(0, 0), new GridPoint(6, 0));
        openDocument.execute(new AddWireCommand(wire));
        selection.select(wire.id());
        assertThat(panel.card().title()).isEqualTo("Cable · largo 6");
    }

    @Test
    void aSubcircuitInstanceIsHeadedByItsDefinitionName() {
        openDocument.execute(new PutDefinitionsCommand(List.of(ExampleDefinitions.inverter())));
        Component instance = place(openDocument, SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), 0, 0,
                Map.of());
        selection.select(instance.id());
        assertThat(panel.card().title()).isEqualTo("Inversor");
    }

    @Test
    void aComponentShowsTypeLabelAndParameters() {
        Component gate = gate(0);
        selection.select(gate.id());
        assertThat(panel.card().title()).isEqualTo("NOT");
        assertThat(panel.textField().getText()).isEmpty();
        assertThat(((JSpinner) panel.parameterForm().editor("delay")).getValue()).isEqualTo(1);
    }

    @Test
    void turningNegateOnRenamesAnAndToNandInOneUndoStep() {
        Component andGate = place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of());
        selection.select(andGate.id());
        assertThat(panel.card().title()).isEqualTo("AND");

        ((javax.swing.JCheckBox) panel.parameterForm().editor(StandardComponentTypes.NEGATE)).doClick();

        assertThat(current(andGate).parameters()).containsEntry(StandardComponentTypes.NEGATE, true);
        assertThat(panel.card().title()).isEqualTo("NAND");
        openDocument.history().undo();
        assertThat(current(andGate).parameters().get(StandardComponentTypes.NEGATE)).isNotEqualTo(true);
        assertThat(panel.card().title()).isEqualTo("AND");
    }

    @Test
    void theDescriptionAtTheBottomExplainsThePartAndFollowsItsParameters() {
        Component andGate = place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of());
        selection.select(andGate.id());
        cl.almejo.vsim.core.component.ComponentType and = openDocument.registry().require(StandardComponentTypes.AND);

        DescriptionBox box = panel.descriptionBox().orElseThrow();
        assertThat(box.text()).isEqualTo(Descriptions.of(and, Map.of())).isNotBlank();
        java.awt.Component[] children = panel.getComponents();
        assertThat(children[children.length - 1]).isSameAs(box);

        ((javax.swing.JCheckBox) panel.parameterForm().editor(StandardComponentTypes.NEGATE)).doClick();

        assertThat(panel.descriptionBox().orElseThrow().text()).contains("NAND");
        openDocument.history().undo();
        assertThat(panel.descriptionBox().orElseThrow().text()).isEqualTo(Descriptions.of(and, Map.of()));
    }

    @Test
    void severalPartsAWireOrNothingSelectedShowNoDescription() {
        Component first = gate(0);
        Component second = gate(10);
        assertThat(panel.descriptionBox()).isEmpty();

        selection.set(List.of(first.id(), second.id()));
        assertThat(panel.descriptionBox()).isEmpty();

        Wire wire = new Wire(openDocument.document().newWireId(), new GridPoint(0, 20), new GridPoint(6, 20));
        openDocument.execute(new AddWireCommand(wire));
        selection.select(wire.id());
        assertThat(panel.descriptionBox()).isEmpty();
    }

    @Test
    void aUserComponentShowsTheDescriptionItsAuthorWroteAndNoneWithoutOne() {
        openDocument.execute(new PutDefinitionsCommand(List.of(
                ExampleDefinitions.inverter().withDescription("Invierte la entrada."),
                ExampleDefinitions.doubleInverter())));
        Component described = place(openDocument, SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), 0, 0,
                Map.of());
        Component plain = place(openDocument, SubcircuitTypes.typeIdOf(ExampleDefinitions.DOUBLE_INVERTER), 10, 0,
                Map.of());

        selection.select(described.id());
        assertThat(panel.descriptionBox()).hasValueSatisfying(box -> assertThat(box.text())
                .isEqualTo("Invierte la entrada."));
        selection.select(plain.id());
        assertThat(panel.descriptionBox()).isEmpty();
    }

    @Test
    void theDescriptionTakesAllTheHeightLeftUnderTheParameters() {
        Component gate = gate(0);
        selection.select(gate.id());
        panel.setSize(280, 900);
        layOut(panel);

        DescriptionBox box = panel.descriptionBox().orElseThrow();
        assertThat(box.getY() + box.getHeight()).isGreaterThanOrEqualTo(panel.getHeight() - 30);
        assertThat(box.getHeight()).isGreaterThan(box.headerHeight() + 300);
        int heightInTallPanel = box.getHeight();

        panel.setSize(280, 1200);
        layOut(panel);
        assertThat(panel.descriptionBox().orElseThrow().getHeight()).isGreaterThan(heightInTallPanel);
    }

    @Test
    void aLongDescriptionIsNotCappedInPropertiesAndScrollsOnlyWhenTheSpaceIsShort() {
        Component ram = place(openDocument, StandardComponentTypes.RAM, 0, 0, Map.of());
        selection.select(ram.id());
        panel.setSize(280, 3000);
        layOut(panel);

        DescriptionBox box = panel.descriptionBox().orElseThrow();
        assertThat(box.getWidth()).isLessThanOrEqualTo(280);
        assertThat(box.bodyHeightAt(box.getWidth())).isLessThanOrEqualTo(box.getHeight());
        assertThat(box.bodyHeightAt(260)).isGreaterThan(300);

        panel.setSize(280, 300);
        layOut(panel);
        assertThat(panel.descriptionBox().orElseThrow().getHeight())
                .isLessThan(box.bodyHeightAt(box.getWidth()));
    }

    @Test
    void theDescriptionHasAPlainHeadingAndNoFoldingButton() {
        selection.select(gate(0).id());
        DescriptionBox box = panel.descriptionBox().orElseThrow();

        assertThat(allOf(box, javax.swing.AbstractButton.class)).extracting(javax.swing.AbstractButton::getText)
                .allMatch(text -> text == null || text.isEmpty());
        assertThat(allOf(box, SectionHeader.class)).extracting(SectionHeader::text)
                .containsExactly("Descripción");
    }

    @Test
    void nothingSelectedShowsTheCircuitCardWithItsCountsAndTheyFollowTheDocument() {
        openDocument.document().setName("Sumador");
        panel.refresh();
        assertThat(panel.card().title()).isEqualTo("Sumador");
        assertThat(panel.card().subtitle()).isEqualTo("Sin selección");
        assertThat(panel.card().parts()).isZero();
        assertThat(panel.sectionTitles()).containsExactly("General");

        gate(0);
        gate(10);

        assertThat(panel.card().parts()).isEqualTo(2);
        assertThat(panel.card().wires()).isZero();
    }

    @Test
    void aSelectedComponentShowsItsLabelAsTitleAndItsTypeAsSubtitle() {
        Component andGate = place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of());
        selection.select(andGate.id());
        assertThat(panel.card().title()).isEqualTo("AND");
        assertThat(panel.card().subtitle()).isEmpty();

        panel.textField().setText("Q1");
        panel.commitEdits();

        assertThat(panel.card().title()).isEqualTo("Q1");
        assertThat(panel.card().subtitle()).isEqualTo("AND");
    }

    @Test
    void sectionsComeInOrderAndAnEmptyOneIsAbsent() {
        Component andGate = place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of());
        selection.select(andGate.id());
        assertThat(panel.sectionTitles()).containsExactly("General", "Configuración", "Descripción");

        selection.select(place(openDocument, StandardComponentTypes.BUFFER, 10, 0, Map.of()).id());
        assertThat(panel.sectionTitles()).first().isEqualTo("General");
        assertThat(panel.sectionTitles()).doesNotHaveDuplicates();

        selection.clear();
        assertThat(panel.sectionTitles()).doesNotContain("Configuración", "Descripción");
    }

    private SectionHeader headerNamed(String text) {
        return allOf(panel, SectionHeader.class).stream().filter(header -> header.text().equals(text)).findFirst()
                .orElseThrow();
    }

    @Test
    void everySectionHeaderSpansTheWholePanelWidthFromTheLeftEdge() {
        Component andGate = place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of());
        selection.select(andGate.id());
        panel.setSize(300, 700);
        layOut(panel);
        SectionHeader general = headerNamed("General");
        SectionHeader config = headerNamed("Configuración");
        assertThat(config.getX()).isEqualTo(general.getX());
        assertThat(config.getWidth()).isEqualTo(general.getWidth());
    }

    @Test
    void theCaptionsFormOneColumnAtTheLeft() {
        Component andGate = place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of());
        selection.select(andGate.id());
        panel.setSize(300, 700);
        layOut(panel);
        List<javax.swing.JLabel> captions = allOf(panel, javax.swing.JLabel.class).stream()
                .filter(label -> label.getLabelFor() != null).toList();
        assertThat(captions).hasSizeGreaterThan(2);
        assertThat(captions.stream().map(javax.swing.JLabel::getX).distinct().toList()).hasSize(1);
    }

    @Test
    void theTextFieldOfAFreeTextFitsThePanelWidth() {
        TextLabel label = new TextLabel(openDocument.document().newLabelId(), new GridPoint(3, 3),
                "a very long line of a note that never wraps by itself and keeps going and going and going");
        openDocument.execute(new AddElementsCommand(List.of(label)));
        selection.select(label.id());
        panel.setSize(260, 700);
        layOut(panel);
        assertThat(panel.noteArea().getX() + panel.noteArea().getWidth()).isLessThanOrEqualTo(260);
    }

    @Test
    void theFieldsShowTheStartOfTheirTextWhenFilled() {
        openDocument.document().setName("sumador-y-semisumador de cuatro bits y mas");
        panel.refresh();
        assertThat(panel.circuitNameField().getCaretPosition()).isZero();
        // typed, then the focus leaves: the start shows again; a trimmed name put back too
        panel.circuitNameField().setText("  sumador-y-semisumador de cuatro bits y mas ");
        panel.circuitNameField().postActionEvent();
        assertThat(panel.circuitNameField().getText()).startsWith("sumador");
        assertThat(panel.circuitNameField().getCaretPosition()).isZero();
        panel.circuitNameField().setText("otro nombre bastante largo del circuito de prueba");
        panel.circuitNameField().setCaretPosition(panel.circuitNameField().getText().length());
        for (java.awt.event.FocusListener listener : panel.circuitNameField().getFocusListeners()) {
            listener.focusLost(new java.awt.event.FocusEvent(panel.circuitNameField(), java.awt.event.FocusEvent.FOCUS_LOST));
        }
        assertThat(panel.circuitNameField().getCaretPosition()).isZero();
        Component andGate = place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of());
        openDocument.execute(new SetLabelCommand(andGate.id(), "una etiqueta muy larga para un campo corto"));
        selection.select(andGate.id());
        assertThat(panel.textField().getCaretPosition()).isZero();
    }

    @Test
    void aTemporaryFocusLossLeavesTheCaretWhereItWas() {
        JTextField name = panel.circuitNameField();
        name.setText("un nombre bastante largo del circuito de prueba");
        name.setCaretPosition(10);
        for (java.awt.event.FocusListener listener : name.getFocusListeners()) {
            // a menu, a popup or Alt+Tab to another application: the focus comes back to the same place
            listener.focusLost(new java.awt.event.FocusEvent(name, java.awt.event.FocusEvent.FOCUS_LOST, true));
        }

        assertThat(name.getCaretPosition()).isEqualTo(10);
    }

    private static <T extends java.awt.Component> List<T> allOf(java.awt.Container root, Class<T> type) {
        List<T> found = new java.util.ArrayList<>();
        for (java.awt.Component child : root.getComponents()) {
            if (type.isInstance(child)) {
                found.add(type.cast(child));
            }
            if (child instanceof java.awt.Container container) {
                found.addAll(allOf(container, type));
            }
        }
        return found;
    }

    @Test
    void enterThenFocusLossAddsOneUndoStep() {
        Component gate = gate(0);
        selection.select(gate.id());
        panel.textField().setText(" U7 ");
        panel.textField().postActionEvent();
        panel.textField().postActionEvent();
        panel.commitEdits();
        assertThat(current(gate).label()).isEqualTo("U7");
        assertThat(openDocument.history().undoDescription()).contains("command.label");
        openDocument.history().undo();
        assertThat(current(gate).label()).isEmpty();
        assertThat(openDocument.history().undoDescription()).contains("command.add");
    }

    @Test
    void aSpinnerStepAppliesTheParameter() {
        Component gate = gate(0);
        selection.select(gate.id());
        ((JSpinner) panel.parameterForm().editor("delay")).setValue(5);
        assertThat(current(gate).parameters()).containsEntry("delay", 5);
        assertThat(openDocument.history().undoDescription()).contains("command.configure");
    }

    @Test
    void choosingATunnelSwatchRecoloursTheEntradaInOneStep() {
        Component entrance = place(openDocument, StandardComponentTypes.TUNNEL_ENTRANCE, 0, 0,
                Map.of(Tunnels.NAME, "CLK"));
        selection.select(entrance.id());
        ColorSwatches<?> swatches = (ColorSwatches<?>) panel.parameterForm().editor(Tunnels.COLOR);
        assertThat(swatches.selectedValue()).isEqualTo(0);

        swatches.swatch(5).doClick();

        assertThat(current(entrance).parameters()).containsEntry(Tunnels.COLOR, 5);
        assertThat(openDocument.history().undoDescription()).contains("command.configure");
        openDocument.history().undo();
        assertThat(current(entrance).parameters()).containsEntry(Tunnels.COLOR, 0);
        assertThat(openDocument.history().undoDescription()).contains("command.add");
    }

    @Test
    void choosingAnLedSwatchRecoloursTheLedInOneStep() {
        Component led = place(openDocument, StandardComponentTypes.LED, 0, 0, Map.of());
        selection.select(led.id());
        ColorSwatches<?> swatches = (ColorSwatches<?>) panel.parameterForm().editor("color");
        assertThat(swatches.selectedValue()).isEqualTo("red");

        swatches.swatch(swatches.values().indexOf("green")).doClick();

        assertThat(current(led).parameters()).containsEntry("color", "green");
        assertThat(openDocument.history().undoDescription()).contains("command.configure");
        openDocument.history().undo();
        assertThat(current(led).parameters()).containsEntry("color", "red");
        assertThat(openDocument.history().undoDescription()).contains("command.add");
    }

    @Test
    void theFrameColourSwatchesOfferEveryTintNamedAndFollowAnUndo() {
        Frame frame = frame(false);
        ColorSwatches<FrameTint> swatches = panel.frameColor();
        assertThat(swatches.values()).containsExactly(FrameTint.values());
        assertThat(swatches.swatch(0).getToolTipText()).isEqualTo(FrameTintNames.of(FrameTint.NONE));

        swatches.swatch(FrameTint.GREEN.ordinal()).doClick();
        openDocument.history().undo();

        assertThat(current(frame).tint()).isEqualTo(FrameTint.BLUE);
        assertThat(panel.frameColor().selectedValue()).isEqualTo(FrameTint.BLUE);
    }

    @Test
    void theFrameSwatchesPaintWithTheColourSchemeTheCanvasUses() {
        panel.dispose();
        panel = new PropertiesPanel(openDocument, selection, SelectionMoves.detached(), () -> ColorSchemes.DARK);
        frame(false);

        Color veil = ColorSchemes.DARK.frameTint(FrameTint.GREEN);
        assertThat(SwatchPixels.centre(panel.frameColor().swatch(FrameTint.GREEN.ordinal())))
                .isEqualTo(new Color(veil.getRed(), veil.getGreen(), veil.getBlue()).getRGB());
    }

    @Test
    void theCardDrawsAComponentWithTheEditorsOwnPainters() {
        panel.dispose();
        PainterRegistry painters = PainterRegistry.standard();
        java.util.concurrent.atomic.AtomicInteger painted = new java.util.concurrent.atomic.AtomicInteger();
        painters.register(StandardComponentTypes.AND, (graphics, type, parameters, state, colours) ->
                painted.incrementAndGet());
        panel = new PropertiesPanel(openDocument, selection, SelectionMoves.detached(), () -> ColorSchemes.LIGHT,
                painters);
        selection.select(place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of()).id());

        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(64, 64,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = image.createGraphics();
        try {
            panel.card().tileIcon().paintIcon(panel, graphics, 0, 0);
        } finally {
            graphics.dispose();
        }

        assertThat(painted).hasValue(1);
    }

    @Test
    void renamingAnEntradaInTheInspectorRenamesItsSalidasInOneStep() {
        Component entrance = place(openDocument, StandardComponentTypes.TUNNEL_ENTRANCE, 0, 0,
                Map.of(Tunnels.NAME, "CLK"));
        Component exit = place(openDocument, StandardComponentTypes.TUNNEL_EXIT, 20, 0, Map.of(Tunnels.NAME, "CLK"));
        selection.select(entrance.id());
        JTextField name = (JTextField) panel.parameterForm().editor(Tunnels.NAME);

        name.setText("RELOJ");
        name.postActionEvent();

        assertThat(current(entrance).parameters()).containsEntry(Tunnels.NAME, "RELOJ");
        assertThat(current(exit).parameters()).containsEntry(Tunnels.NAME, "RELOJ");
        assertThat(openDocument.history().undoDescription()).contains("command.renameTunnel");
        openDocument.history().undo();
        assertThat(current(exit).parameters()).containsEntry(Tunnels.NAME, "CLK");
    }

    @Test
    void renamingAndRecolouringAnEntradaTogetherIsOneStep() {
        Component entrance = place(openDocument, StandardComponentTypes.TUNNEL_ENTRANCE, 0, 0,
                Map.of(Tunnels.NAME, "CLK"));
        Component exit = place(openDocument, StandardComponentTypes.TUNNEL_EXIT, 20, 0, Map.of(Tunnels.NAME, "CLK"));
        selection.select(entrance.id());
        JTextField name = (JTextField) panel.parameterForm().editor(Tunnels.NAME);
        name.setText("RELOJ");
        ColorSwatches<?> swatches = (ColorSwatches<?>) panel.parameterForm().editor(Tunnels.COLOR);

        swatches.swatch(4).doClick();

        assertThat(current(entrance).parameters()).containsEntry(Tunnels.NAME, "RELOJ")
                .containsEntry(Tunnels.COLOR, 4);
        assertThat(current(exit).parameters()).containsEntry(Tunnels.NAME, "RELOJ");
        openDocument.history().undo();
        assertThat(current(entrance).parameters()).containsEntry(Tunnels.NAME, "CLK").containsEntry(Tunnels.COLOR, 0);
        assertThat(current(exit).parameters()).containsEntry(Tunnels.NAME, "CLK");
    }

    @Test
    void aTunnelSalidaHasNoColourToChoose() {
        Component exit = place(openDocument, StandardComponentTypes.TUNNEL_EXIT, 0, 0, Map.of(Tunnels.NAME, "CLK"));
        selection.select(exit.id());
        assertThat(panel.parameterForm().editor(Tunnels.COLOR)).isNull();
    }

    @Test
    void anInvalidValueShowsTheErrorAndAddsNoStep() {
        Component gate = gate(0);
        selection.select(gate.id());
        typeInto((JSpinner) panel.parameterForm().editor("delay"), "0");
        panel.commitEdits();
        assertThat(panel.error()).contains("Retardo");
        assertThat(current(gate).parameters()).containsEntry("delay", 1);
        assertThat(openDocument.history().undoDescription()).contains("command.add");
    }

    @Test
    void turningQBarOnOverAQWireShowsTheErrorAndAddsNoStep() {
        Component flipFlop = place(openDocument, StandardComponentTypes.FLIP_FLOP_DATA, 0, 0,
                Map.of(StandardComponentTypes.SHOW_INVERTED, false));
        openDocument.execute(new AddWireCommand(new Wire(openDocument.document().newWireId(), new GridPoint(4, 2),
                new GridPoint(4, 6))));
        selection.select(flipFlop.id());
        Optional<String> undoBefore = openDocument.history().undoDescription();

        ((javax.swing.JCheckBox) panel.parameterForm().editor(StandardComponentTypes.SHOW_INVERTED)).doClick();

        assertThat(panel.error()).contains("Q̅").isNotBlank();
        assertThat(current(flipFlop).parameters()).containsEntry(StandardComponentTypes.SHOW_INVERTED, false);
        assertThat(openDocument.history().undoDescription()).isEqualTo(undoBefore);
    }

    /**
     * Fix round 3: a long error on one line widened the whole sidebar (its preferred width) and ate the canvas; it
     * wraps within the panel's width instead.
     */
    @Test
    void aLongErrorWrapsWithinThePanelInsteadOfWideningIt() throws Exception {
        Component flipFlop = place(openDocument, StandardComponentTypes.FLIP_FLOP_DATA, 0, 0,
                Map.of(StandardComponentTypes.SHOW_INVERTED, false));
        openDocument.execute(new AddWireCommand(new Wire(openDocument.document().newWireId(), new GridPoint(4, 2),
                new GridPoint(4, 6))));
        int narrow = 240;
        // on the EDT: the Q̅ texts lay out through Swing's shared FlowView strategy, which a concurrent EDT layout breaks
        int[] widthWithoutError = new int[1];
        int[] widthWithError = new int[1];
        java.awt.Rectangle[] errorBounds = new java.awt.Rectangle[1];
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            selection.select(flipFlop.id());
            widthWithoutError[0] = panel.getPreferredSize().width;

            ((javax.swing.JCheckBox) panel.parameterForm().editor(StandardComponentTypes.SHOW_INVERTED)).doClick();

            panel.invalidate();
            widthWithError[0] = panel.getPreferredSize().width;
            panel.setSize(narrow, 900);
            layOut(panel);
            panel.setSize(narrow, panel.getPreferredSize().height);
            layOut(panel);
            errorBounds[0] = panel.errorLabel().getBounds();
        });

        assertThat(panel.error()).contains("Q̅");
        assertThat(widthWithError[0]).isLessThanOrEqualTo(widthWithoutError[0]);
        java.awt.Component error = panel.errorLabel();
        int lineHeight = error.getFontMetrics(error.getFont()).getHeight();
        assertThat(errorBounds[0].x + errorBounds[0].width).isLessThanOrEqualTo(narrow);
        assertThat(errorBounds[0].height).isGreaterThanOrEqualTo(2 * lineHeight);
    }

    @Test
    void turningClearAndPresetOnAJkFlipFlopIsOneUndoStep() {
        Component flipFlop = place(openDocument, SequentialTypes.FLIP_FLOP_JK, 0, 0, Map.of());
        selection.select(flipFlop.id());

        ((javax.swing.JCheckBox) panel.parameterForm().editor(StandardComponentTypes.CLEAR_AND_PRESET)).doClick();

        assertThat(current(flipFlop).parameters()).containsEntry(StandardComponentTypes.CLEAR_AND_PRESET, true);
        openDocument.history().undo();
        assertThat(current(flipFlop).parameters()).containsEntry(StandardComponentTypes.CLEAR_AND_PRESET, false);
    }

    @Test
    void turningClearAndPresetOnOverAWireShowsTheErrorAndAddsNoStep() {
        Component flipFlop = place(openDocument, SequentialTypes.FLIP_FLOP_T, 0, 0, Map.of());
        openDocument.execute(new AddWireCommand(new Wire(openDocument.document().newWireId(), new GridPoint(0, 0),
                new GridPoint(4, 0))));
        selection.select(flipFlop.id());
        Optional<String> undoBefore = openDocument.history().undoDescription();

        ((javax.swing.JCheckBox) panel.parameterForm().editor(StandardComponentTypes.CLEAR_AND_PRESET)).doClick();

        assertThat(panel.error()).isNotBlank();
        assertThat(current(flipFlop).parameters()).containsEntry(StandardComponentTypes.CLEAR_AND_PRESET, false);
        assertThat(openDocument.history().undoDescription()).isEqualTo(undoBefore);
    }

    @Test
    void turningQBarOnOnACleanFlipFlopIsOneUndoStep() {
        Component flipFlop = place(openDocument, StandardComponentTypes.FLIP_FLOP_DATA, 0, 0,
                Map.of(StandardComponentTypes.SHOW_INVERTED, false));
        selection.select(flipFlop.id());

        ((javax.swing.JCheckBox) panel.parameterForm().editor(StandardComponentTypes.SHOW_INVERTED)).doClick();

        assertThat(current(flipFlop).parameters()).containsEntry(StandardComponentTypes.SHOW_INVERTED, true);
        openDocument.history().undo();
        assertThat(current(flipFlop).parameters()).containsEntry(StandardComponentTypes.SHOW_INVERTED, false);
    }

    @Test
    void selectionChangeCommitsThePendingEditToThePreviousElement() {
        Component first = gate(0);
        Component second = gate(10);
        selection.select(first.id());
        panel.textField().setText("A1");
        selection.select(second.id());
        assertThat(current(first).label()).isEqualTo("A1");
        assertThat(current(second).label()).isEmpty();
        assertThat(panel.textField().getText()).isEmpty();
    }

    @Test
    void undoRefreshesTheFieldsAndAStaleFieldCannotReapply() {
        Component gate = gate(0);
        selection.select(gate.id());
        panel.textField().setText("U1");
        panel.textField().postActionEvent();
        JTextField stale = panel.textField();
        openDocument.history().undo();
        assertThat(panel.textField()).isNotSameAs(stale);
        assertThat(panel.textField().getText()).isEmpty();
        stale.postActionEvent();
        assertThat(current(gate).label()).isEmpty();
        assertThat(openDocument.history().canRedo()).isTrue();
    }

    @Test
    void blankTextInPropertiesShowsAnErrorAndKeepsTheText() {
        TextLabel label = new TextLabel(openDocument.document().newLabelId(), new GridPoint(3, 3), "nota");
        openDocument.execute(new AddElementsCommand(List.of(label)));
        selection.select(label.id());
        assertThat(panel.card().title()).isEqualTo("Texto libre");
        panel.noteArea().setText("   ");
        panel.noteArea().confirm();
        assertThat(panel.error()).isEqualTo("El texto no puede quedar vacío");
        assertThat(openDocument.document().label(label.id()).orElseThrow().text()).isEqualTo("nota");
        panel.noteArea().setText("otra");
        panel.noteArea().confirm();
        assertThat(openDocument.document().label(label.id()).orElseThrow().text()).isEqualTo("otra");
        assertThat(panel.error()).isEqualTo(" ");
    }

    /** Controller ruling R8: documents outlive windows (M3-C), so a disposed panel must stop listening. */
    @Test
    void aDisposedPanelNoLongerFollowsTheDocument() {
        Component gate = gate(0);
        selection.select(gate.id());
        JTextField shown = panel.textField();
        panel.dispose();
        openDocument.execute(new SetLabelCommand(gate.id(), "U5"));
        assertThat(panel.textField()).isSameAs(shown);
        assertThat(panel.textField().getText()).isEmpty();
    }

    @Test
    void editorsDoNothingOnceThePanelIsDisposed() {
        Component gate = gate(0);
        selection.select(gate.id());
        JTextField field = panel.textField();
        String before = openDocument.history().undoDescription().toString();
        panel.dispose();
        field.setText("U9");
        field.postActionEvent();
        panel.commitEdits();
        assertThat(current(gate).label()).isEmpty();
        assertThat(openDocument.history().undoDescription().toString()).isEqualTo(before);
    }

    /** Review I1: a drag out released over the label field must not write the fragment JSON into it. */
    @Test
    void editorFieldsRefuseCircuitFragmentsButAcceptPlainText() {
        Component gate = gate(0);
        selection.select(gate.id());
        JFormattedTextField delayField =
                ((JSpinner.DefaultEditor) ((JSpinner) panel.parameterForm().editor("delay")).getEditor()).getTextField();
        for (JTextComponent field : List.of(panel.textField(), delayField)) {
            TransferHandler handler = field.getTransferHandler();
            FragmentTransferable fragment = new FragmentTransferable("{\"formatVersion\":2,\"kind\":\"fragment\"}");
            assertThat(handler.canImport(new TransferHandler.TransferSupport(field, fragment))).isFalse();
            assertThat(handler.importData(new TransferHandler.TransferSupport(field, fragment))).isFalse();
            assertThat(handler.canImport(new TransferHandler.TransferSupport(field, new StringSelection("U7"))))
                    .isTrue();
        }
        panel.commitEdits();
        assertThat(current(gate).label()).isEmpty();
    }

    @Test
    void aLabelAndAParameterChangedTogetherAreOneUndoStep() {
        Component gate = gate(0);
        selection.select(gate.id());
        panel.textField().setText("U7");
        typeInto((JSpinner) panel.parameterForm().editor("delay"), "4");

        panel.commitEdits(); // what a selection change or closing the window does with both edits pending

        assertThat(current(gate).label()).isEqualTo("U7");
        assertThat(current(gate).parameters()).containsEntry("delay", 4);
        assertThat(openDocument.history().undoDescription()).contains("command.configure");
        openDocument.history().undo();
        assertThat(current(gate).label()).isEmpty();
        assertThat(current(gate).parameters()).containsEntry("delay", 1);
        assertThat(openDocument.history().undoDescription()).contains("command.add");
    }

    @Test
    void aSelectionChangeWithBothEditsPendingIsOneUndoStepToo() {
        Component first = gate(0);
        Component second = gate(10);
        selection.select(first.id());
        panel.textField().setText("A1");
        typeInto((JSpinner) panel.parameterForm().editor("delay"), "3");

        selection.select(second.id());

        assertThat(current(first).label()).isEqualTo("A1");
        assertThat(current(first).parameters()).containsEntry("delay", 3);
        openDocument.history().undo();
        assertThat(current(first).label()).isEmpty();
        assertThat(current(first).parameters()).containsEntry("delay", 1);
    }

    // --- styled notes (Pulido T5)

    private TextLabel note(int y, NoteStyle style) {
        TextLabel note = new TextLabel(openDocument.document().newLabelId(), new GridPoint(0, y), "nota " + y, style);
        openDocument.execute(new AddElementsCommand(List.of(note)));
        return note;
    }

    private NoteStyle styleOf(TextLabel note) {
        return openDocument.document().label(note.id()).orElseThrow().style();
    }

    @Test
    void aNoteShowsItsBackgroundTextAndBorderAndEachPickIsOneUndoStep() {
        TextLabel note = note(0, new NoteStyle(NoteColor.NONE, NoteColor.BLUE, NoteColor.NONE));
        selection.select(note.id());

        assertThat(panel.noteStyle(NoteStyle.Role.BACKGROUND).selectedValue()).isEqualTo(NoteColor.NONE);
        assertThat(panel.noteStyle(NoteStyle.Role.TEXT).selectedValue()).isEqualTo(NoteColor.BLUE);
        assertThat(panel.noteStyle(NoteStyle.Role.TEXT).swatch(0).getToolTipText()).isEqualTo("Automático");
        assertThat(panel.noteStyle(NoteStyle.Role.BORDER).swatch(0).getToolTipText()).isEqualTo("Ninguno");

        panel.noteStyle(NoteStyle.Role.BACKGROUND).swatch(NoteColor.YELLOW.ordinal()).doClick();
        panel.noteStyle(NoteStyle.Role.BORDER).swatch(NoteColor.RED.ordinal()).doClick();

        assertThat(styleOf(note)).isEqualTo(new NoteStyle(NoteColor.YELLOW, NoteColor.BLUE, NoteColor.RED));
        assertThat(openDocument.history().undoDescription()).contains("command.noteStyle");
        openDocument.history().undo();
        assertThat(styleOf(note)).isEqualTo(new NoteStyle(NoteColor.YELLOW, NoteColor.BLUE, NoteColor.NONE));
        openDocument.history().undo();
        assertThat(styleOf(note)).isEqualTo(note.style());
        assertThat(panel.noteStyle(NoteStyle.Role.BACKGROUND).selectedValue()).isEqualTo(NoteColor.NONE);
    }

    /** The nine note colours must not widen a narrow Propiedades panel: no wider than a frame's seven tints. */
    @Test
    void theNoteColourRowsAreNoWiderThanTheFrameColourRow() {
        TextLabel note = note(0, NoteStyle.PLAIN);
        selection.select(note.id());
        int frameRow = new ColorSwatches<>(List.of(FrameTint.values()), FrameTint.NONE, Enum::name,
                tint -> Optional.<Color>empty()).getPreferredSize().width;

        for (NoteStyle.Role role : NoteStyle.Role.values()) {
            assertThat(panel.noteStyle(role).getPreferredSize().width).as(role.name())
                    .isLessThanOrEqualTo(frameRow);
        }
    }

    @Test
    void severalNotesShareTheirRowsAndOnePickColoursThemAllAsOneUndoStep() {
        TextLabel plain = note(0, NoteStyle.PLAIN);
        TextLabel yellow = note(4, new NoteStyle(NoteColor.YELLOW, NoteColor.NONE, NoteColor.NONE));
        selection.set(List.of(plain.id(), yellow.id()));

        assertThat(panel.noteStyle(NoteStyle.Role.BACKGROUND).showsNoChoice()).as("the backgrounds differ").isTrue();
        assertThat(panel.noteStyle(NoteStyle.Role.TEXT).selectedValue()).isEqualTo(NoteColor.NONE);

        panel.noteStyle(NoteStyle.Role.BACKGROUND).swatch(NoteColor.YELLOW.ordinal()).doClick();

        assertThat(styleOf(plain).background()).isEqualTo(NoteColor.YELLOW);
        assertThat(styleOf(yellow).background()).isEqualTo(NoteColor.YELLOW);
        openDocument.history().undo();
        assertThat(styleOf(plain)).isEqualTo(NoteStyle.PLAIN);
        assertThat(styleOf(yellow)).isEqualTo(yellow.style());
    }

    @Test
    void aSelectionOfANoteAndAPartHasNoStyleRows() {
        TextLabel note = note(0, NoteStyle.PLAIN);
        Component gate = gate(10);
        selection.set(List.of(note.id(), gate.id()));

        assertThat(panel.noteStyle(NoteStyle.Role.BACKGROUND)).isNull();
    }

    // --- frames (M6.3)

    private Frame frame(boolean locked) {
        Frame frame = new Frame(openDocument.document().newFrameId(), new GridPoint(2, 3), 20, 12, "Sumador",
                FrameTint.BLUE, locked);
        openDocument.execute(new CreateFrameCommand(frame));
        selection.select(frame.id());
        return frame;
    }

    private Frame current(Frame frame) {
        return openDocument.document().frame(frame.id()).orElseThrow();
    }

    @Test
    void aSelectedFrameShowsItsProperties() {
        frame(false);
        assertThat(panel.card().title()).isEqualTo("Marco");
        assertThat(panel.textField().getText()).isEqualTo("Sumador");
        assertThat(panel.frameColor().selectedValue()).isEqualTo(FrameTint.BLUE);
        assertThat(Arrays.stream(panel.frameSpinners()).map(JSpinner::getValue).toList())
                .containsExactly(2, 3, 20, 12);
        assertThat(panel.frameSpinners()[2].isEnabled()).isTrue();
    }

    @Test
    void titleAndColourEditsAreOneUndoStepEach() {
        Frame frame = frame(false);
        panel.textField().setText("Lógica");
        panel.commitEdits();
        assertThat(current(frame).title()).isEqualTo("Lógica");
        panel.frameColor().swatch(FrameTint.RED.ordinal()).doClick();
        assertThat(current(frame).tint()).isEqualTo(FrameTint.RED);
        openDocument.history().undo();
        assertThat(current(frame).tint()).isEqualTo(FrameTint.BLUE);
        openDocument.history().undo();
        assertThat(current(frame)).isEqualTo(frame);
    }

    @Test
    void theFrameTitleIsStrippedLikeTheTitleEditorDoes() {
        Frame frame = frame(false);
        panel.textField().setText("  Lógica  ");
        panel.commitEdits();
        assertThat(current(frame).title()).isEqualTo("Lógica");
    }

    @Test
    void sizeAndPositionEditsOfAnUnlockedFrameAreOneUndoStepEach() {
        Frame frame = frame(false);
        panel.frameSpinners()[2].setValue(30);
        assertThat(current(frame).width()).isEqualTo(30);
        panel.frameSpinners()[0].setValue(10);
        assertThat(current(frame).topLeft()).isEqualTo(new GridPoint(10, 3));
        // the same move the canvas drag makes, so the undo item says «mover»
        assertThat(openDocument.history().undoDescription()).contains("command.move");
        openDocument.history().undo();
        assertThat(current(frame).topLeft()).isEqualTo(new GridPoint(2, 3));
        assertThat(current(frame).width()).isEqualTo(30);
        openDocument.history().undo();
        assertThat(current(frame)).isEqualTo(frame);
    }

    @Test
    void movingALockedFrameByItsXStretchesTheWiresCrossingItsBorder() {
        Frame frame = frame(true);
        place(openDocument, StandardComponentTypes.BUFFER, 6, 6, Map.of(StandardComponentTypes.NEGATE, true));
        Wire inside = new Wire(openDocument.document().newWireId(), new GridPoint(4, 8), new GridPoint(6, 8));
        openDocument.execute(new AddWireCommand(inside));
        Wire crossing = new Wire(openDocument.document().newWireId(), new GridPoint(10, 8), new GridPoint(30, 8));
        openDocument.execute(new AddWireCommand(crossing));
        place(openDocument, StandardComponentTypes.LED, 29, 5, Map.of());
        selection.select(frame.id());

        panel.frameSpinners()[0].setValue(7);

        assertThat(current(frame).topLeft()).isEqualTo(new GridPoint(7, 3));
        assertThat(openDocument.document().wire(inside.id()).orElseThrow()).isEqualTo(inside.translate(5, 0));
        assertThat(openDocument.document().wire(crossing.id()).orElseThrow())
                .isEqualTo(new Wire(crossing.id(), new GridPoint(15, 8), new GridPoint(30, 8)));
        openDocument.history().undo();
        assertThat(openDocument.document().wire(crossing.id()).orElseThrow()).isEqualTo(crossing);
    }

    @Test
    void aSelectedLockedFrameShowsTitleColourPositionAndSizeButNoLockCheckbox() {
        frame(true);
        place(openDocument, StandardComponentTypes.BUFFER, 6, 6, Map.of(StandardComponentTypes.NEGATE, true));
        assertThat(panel.card().title()).isEqualTo("Marco");
        assertThat(panel.textField().getText()).isEqualTo("Sumador");
        assertThat(panel.frameColor().selectedValue()).isEqualTo(FrameTint.BLUE);
        assertThat(Arrays.stream(panel.frameSpinners()).map(JSpinner::getValue).toList())
                .containsExactly(2, 3, 20, 12);
        assertThat(checkBoxesIn(panel)).isEmpty();
    }

    @Test
    void anUnlockedFrameHasNoLockCheckboxEither() {
        frame(false);
        assertThat(checkBoxesIn(panel)).isEmpty();
    }

    @Test
    void lockingTheFrameElsewhereDisablesTheSize() {
        Frame frame = frame(false);
        openDocument.execute(new ChangeFrameCommand(frame, frame.withLocked(true)));
        assertThat(panel.frameSpinners()[2].isEnabled()).isFalse();
        assertThat(panel.frameSpinners()[3].isEnabled()).isFalse();
    }

    private static List<javax.swing.JCheckBox> checkBoxesIn(java.awt.Container container) {
        List<javax.swing.JCheckBox> found = new java.util.ArrayList<>();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof javax.swing.JCheckBox checkBox) {
                found.add(checkBox);
            }
            if (child instanceof java.awt.Container inner) {
                found.addAll(checkBoxesIn(inner));
            }
        }
        return found;
    }

    @Test
    void aLockedFrameCannotBeResizedFromThePanel() {
        frame(true);
        assertThat(panel.frameSpinners()[2].isEnabled()).isFalse();
        assertThat(panel.frameSpinners()[3].isEnabled()).isFalse();
        assertThat(panel.frameSpinners()[0].isEnabled()).isTrue();
    }

    @Test
    void movingALockedFrameFromThePanelMovesItsContentsInOneUndoStep() {
        Frame frame = frame(true);
        Component inside = place(openDocument, StandardComponentTypes.BUFFER, 6, 6, Map.of(StandardComponentTypes.NEGATE, true));
        selection.select(frame.id());
        panel.frameSpinners()[1].setValue(8);
        assertThat(current(frame).topLeft()).isEqualTo(new GridPoint(2, 8));
        assertThat(current(inside).position()).isEqualTo(new GridPoint(6, 11));
        openDocument.history().undo();
        assertThat(current(frame)).isEqualTo(frame);
        assertThat(current(inside)).isEqualTo(inside);
    }

    @Test
    void theFieldsFollowTheFrameWhenItChangesElsewhere() {
        Frame frame = frame(false);
        openDocument.execute(new ChangeFrameCommand(frame, frame.withRectangle(new GridPoint(5, 6), 24, 9)));
        assertThat(Arrays.stream(panel.frameSpinners()).map(JSpinner::getValue).toList())
                .containsExactly(5, 6, 24, 9);
        openDocument.history().undo();
        assertThat(Arrays.stream(panel.frameSpinners()).map(JSpinner::getValue).toList())
                .containsExactly(2, 3, 20, 12);
    }

    private Component constant(int width, String value) {
        return place(openDocument, StandardComponentTypes.CONSTANT, 0, 0,
                Map.of("width", width, "value", value));
    }

    private static void typeValue(PropertiesPanel panel, String text) {
        ((JTextField) panel.parameterForm().editor("value")).setText(text);
        panel.commitEdits();
    }

    @Test
    void choosingAnotherFormatForAConstantKeepsItsBitsAndRewritesItsValueInOneStep() {
        Component constant = constant(16, "10");
        selection.select(constant.id());

        ((javax.swing.JComboBox<?>) panel.parameterForm().editor("format")).setSelectedItem("float");

        assertThat(current(constant).parameters()).containsEntry("format", "float")
                .containsEntry("value", cl.almejo.vsim.core.component.standard.ConstantValue.display(10, 16, "float"));
        assertThat(((JTextField) panel.parameterForm().editor("value")).getText())
                .isEqualTo(current(constant).parameters().get("value"));

        openDocument.history().undo();

        assertThat(current(constant).parameters()).containsEntry("value", "10").containsEntry("format", "auto");
    }

    @Test
    void aValueThatDoesNotFitShowsTheMessageMarksTheFieldAndChangesNothing() {
        Component constant = constant(4, "0b1");
        selection.select(constant.id());
        typeValue(panel, "0x1F");
        assertThat(panel.error()).isEqualTo("No cabe en 4 bits");
        assertThat(((JTextField) panel.parameterForm().editor("value")).getClientProperty("JComponent.outline"))
                .isEqualTo("error");
        assertThat(current(constant).parameters()).containsEntry("value", "0b1");
        assertThat(openDocument.history().undoDescription()).contains("command.add");
    }

    @Test
    void garbageInTheValueIsRefusedWithTheNotationHint() {
        Component constant = constant(8, "1");
        selection.select(constant.id());
        typeValue(panel, "12a");
        assertThat(panel.error()).isEqualTo("Valor no válido (usa 0b…, 0x… o un número)");
        assertThat(current(constant).parameters()).containsEntry("value", "1");
    }

    @Test
    void aFixedValueClearsTheMessageAndTheMark() {
        Component constant = constant(4, "1");
        selection.select(constant.id());
        typeValue(panel, "0x1F");
        typeValue(panel, "0xF");
        assertThat(panel.error()).isEqualTo(" ");
        assertThat(((JTextField) panel.parameterForm().editor("value")).getClientProperty("JComponent.outline"))
                .isNull();
        assertThat(current(constant).parameters()).containsEntry("value", "0xF");
    }

    @Test
    void aValueIsStoredNormalizedInOneUndoStepAndTheFieldShowsIt() {
        Component constant = constant(8, "1");
        selection.select(constant.id());
        typeValue(panel, "0x00ff");
        assertThat(current(constant).parameters()).containsEntry("value", "0xFF");
        assertThat(((JTextField) panel.parameterForm().editor("value")).getText()).isEqualTo("0xFF");
        assertThat(openDocument.history().undoDescription()).contains("command.configure");
        openDocument.history().undo();
        assertThat(current(constant).parameters()).containsEntry("value", "1");
    }

    @Test
    void narrowingTheWidthBelowTheValueIsRefusedNotTruncated() {
        Component constant = constant(8, "0b111");
        selection.select(constant.id());
        ((JSpinner) panel.parameterForm().editor("width")).setValue(2);
        assertThat(panel.error()).isEqualTo("No cabe en 2 bits");
        assertThat(current(constant).parameters()).containsEntry("width", 8).containsEntry("value", "0b111");
        assertThat(openDocument.history().undoDescription()).contains("command.add");
    }

    @Test
    void widthAndValueTogetherAreOneEditWhenTheyFit() {
        Component constant = constant(8, "0xFF");
        selection.select(constant.id());
        ((JTextField) panel.parameterForm().editor("value")).setText("3");
        ((JSpinner) panel.parameterForm().editor("width")).setValue(2);
        assertThat(current(constant).parameters()).containsEntry("width", 2).containsEntry("value", "3");
    }

    // --- one column layout (M6.8)

    /** Every caption with its field, laid out at a sidebar's size, as rectangles in the panel's coordinates. */
    private List<java.awt.Rectangle[]> laidOutRows() {
        panel.setSize(320, 600);
        layOut(panel);
        List<java.awt.Rectangle[]> rows = new java.util.ArrayList<>();
        collectRows(panel, rows);
        return rows;
    }

    private void collectRows(java.awt.Container container, List<java.awt.Rectangle[]> rows) {
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof javax.swing.JLabel label && label.getLabelFor() != null && label.isVisible()) {
                java.awt.Component field = label.getLabelFor();
                rows.add(new java.awt.Rectangle[]{
                        javax.swing.SwingUtilities.convertRectangle(container, label.getBounds(), panel),
                        javax.swing.SwingUtilities.convertRectangle(field.getParent(), field.getBounds(), panel)});
            }
            if (child instanceof java.awt.Container inner) {
                collectRows(inner, rows);
            }
        }
    }

    /** The left edge of the caption column: the widest caption starts there. */
    private static int captionColumnLeft(List<java.awt.Rectangle[]> rows) {
        return rows.stream().mapToInt(row -> row[0].x).min().orElseThrow();
    }

    private static void assertOneGrid(List<java.awt.Rectangle[]> rows, int expectedRows) {
        assertThat(rows).hasSize(expectedRows);
        assertThat(rows.stream().map(row -> row[0].x).distinct().toList())
                .as("caption left edges").hasSize(1);
        assertThat(rows.stream().map(row -> row[1].x).distinct().toList()).as("field left edges").hasSize(1);
    }

    @Test
    void everyElementLaysItsCaptionsAndFieldsInTheSameColumns() {
        frame(false);
        List<java.awt.Rectangle[]> frameRows = laidOutRows();
        assertOneGrid(frameRows, 6);
        int captionLeft = captionColumnLeft(frameRows);

        Component andGate = place(openDocument, StandardComponentTypes.AND, 30, 0, Map.of());
        Component constant = place(openDocument, StandardComponentTypes.CONSTANT, 40, 0, Map.of());
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 50, 0, Map.of());
        for (Component component : List.of(andGate, constant, toggle)) {
            selection.select(component.id());
            int parameterCount = (int) openDocument.registry().typeOf(component).parameters().stream()
                    .filter(parameter -> !parameter.hidden()).count();
            if (component == toggle) {
                parameterCount--; // «Números» only shows from two bits on
            }
            if (component == constant) {
                parameterCount--; // «Bits de fracción» only shows with the fixed format
            }
            List<java.awt.Rectangle[]> rows = laidOutRows();
            assertOneGrid(rows, 1 + parameterCount);
            assertThat(captionColumnLeft(rows)).as(component.typeId()).isEqualTo(captionLeft);
        }
    }

    @Test
    void theErrorLineFollowsALiveThemeChangeInTheReadableErrorRed() throws Exception {
        LookAndFeel previous = UIManager.getLookAndFeel();
        try {
            UIManager.setLookAndFeel(FlatLafInstaller.lookAndFeel("linux", true));

            assertThat(panel.errorLabel().getForeground()).isEqualTo(ReadableColors.errorText());
        } finally {
            UIManager.setLookAndFeel(previous);
        }
    }

    /** IA.3: a note of several lines keeps them in Propiedades, and Shift+Enter adds one there too. */
    @Test
    void aNoteOfSeveralLinesKeepsThemAndShiftEnterAddsOne() {
        TextLabel label = new TextLabel(openDocument.document().newLabelId(), new GridPoint(3, 3), "uno\ndos");
        openDocument.execute(new AddElementsCommand(List.of(label)));
        String before = openDocument.history().undoDescription().toString();
        selection.select(label.id());
        assertThat(panel.noteArea().getText()).isEqualTo("uno\ndos");
        panel.commitEdits();
        selection.clear();
        assertThat(openDocument.document().label(label.id()).orElseThrow().text()).isEqualTo("uno\ndos");
        assertThat(openDocument.history().undoDescription().toString()).isEqualTo(before);

        selection.select(label.id());
        NoteTextArea area = panel.noteArea();
        area.setCaretPosition(area.getDocument().getLength());
        area.deliver(new java.awt.event.KeyEvent(area, java.awt.event.KeyEvent.KEY_PRESSED, 0,
                java.awt.event.InputEvent.SHIFT_DOWN_MASK, java.awt.event.KeyEvent.VK_ENTER,
                java.awt.event.KeyEvent.CHAR_UNDEFINED));
        area.append("tres");
        assertThat(openDocument.document().label(label.id()).orElseThrow().text()).isEqualTo("uno\ndos");
        area.deliver(new java.awt.event.KeyEvent(area, java.awt.event.KeyEvent.KEY_PRESSED, 0, 0,
                java.awt.event.KeyEvent.VK_ENTER, java.awt.event.KeyEvent.CHAR_UNDEFINED));
        assertThat(openDocument.document().label(label.id()).orElseThrow().text()).isEqualTo("uno\ndos\ntres");
    }

    // --- sticky notes

    private StickyNote stickyNote() {
        StickyNote note = new StickyNote(
                openDocument.document().newStickyNoteId(), new GridPoint(10, 10), 8, 6,
                StickyColor.YELLOW,
                new StickyText("uno\ndos"), false);
        openDocument.execute(new AddElementsCommand(List.of(note)));
        selection.select(note.id());
        return note;
    }

    private StickyNote current(StickyNote note) {
        return openDocument.document().stickyNote(note.id()).orElseThrow();
    }

    @Test
    void aStickyNoteShowsItsColourAndKindAndEachChangeIsOneUndoStep() {
        StickyNote note = stickyNote();
        assertThat(panel.card().title()).isEqualTo("Nota adhesiva");
        assertThat(panel.stickyColor().values())
                .containsExactly(StickyColor.values());
        assertThat(panel.stickyColor().selectedValue()).isEqualTo(StickyColor.YELLOW);
        assertThat(panel.stickyKind()[0].isSelected()).isTrue();

        panel.stickyColor().swatch(StickyColor.GREEN.ordinal()).doClick();
        assertThat(current(note).color()).isEqualTo(StickyColor.GREEN);
        assertThat(openDocument.history().undoDescription()).contains("command.colorStickyNote");

        panel.stickyKind()[1].doClick();
        assertThat(current(note).content()).isInstanceOf(StickyChecklist.class);
        assertThat(openDocument.history().undoDescription()).contains("command.stickyNoteKind");

        openDocument.history().undo();
        assertThat(current(note).content()).isEqualTo(new StickyText("uno\ndos"));
        assertThat(panel.stickyKind()[0].isSelected()).isTrue();
    }

    @Test
    void aStickyNoteInALockedFrameCannotBeChangedFromHere() {
        openDocument.execute(new CreateFrameCommand(new Frame(openDocument.document().newFrameId(),
                new GridPoint(5, 5), 30, 20, "Bloque", FrameTint.NONE, true)));
        StickyNote note = stickyNote();
        assertThat(panel.stickyColor().swatch(0).isEnabled()).isFalse();
        assertThat(panel.stickyKind()[0].isEnabled()).isFalse();
        assertThat(panel.stickyKind()[1].isEnabled()).isFalse();
        panel.stickyKind()[1].doClick();
        assertThat(current(note)).isEqualTo(note);
    }

    /**
     * Records what asks Swing to lay out and to paint again, so a test sees whether a rebuilt panel would show on
     * screen (headless, nothing is painted; removing children alone leaves their old pixels behind).
     */
    private static final class RecordingRepaintManager extends javax.swing.RepaintManager {

        // written on the event thread (and by any repaint still queued from an earlier test) while the test thread
        // reads them: concurrent sets; components keep Object's identity equals, so no identity map is needed
        private final java.util.Set<java.awt.Component> invalidated =
                java.util.concurrent.ConcurrentHashMap.newKeySet();
        private final java.util.Set<java.awt.Component> repainted = java.util.concurrent.ConcurrentHashMap.newKeySet();

        @Override
        public synchronized void addInvalidComponent(javax.swing.JComponent invalidComponent) {
            invalidated.add(invalidComponent);
        }

        @Override
        public void addDirtyRegion(javax.swing.JComponent component, int x, int y, int width, int height) {
            if (x <= 0 && y <= 0 && width >= component.getWidth() && height >= component.getHeight()) {
                repainted.add(component);
            }
        }

        void forget() {
            invalidated.clear();
            repainted.clear();
        }
    }

    /** Runs {@code change} on the event thread, as the app does (off it, revalidate only queues itself). */
    private static void onEventThread(Runnable change) {
        try {
            javax.swing.SwingUtilities.invokeAndWait(change);
        } catch (InterruptedException | java.lang.reflect.InvocationTargetException exception) {
            throw new AssertionError(exception);
        }
    }

    /**
     * After every change of what is shown the whole panel is laid out and painted again: going from a placed Switch
     * (or a gate, a register, a RAM with its long description) to nothing or to several parts left the old rows
     * painted under «Sin selección», without their captions, until something else repainted the panel.
     */
    @Test
    void everyChangeOfWhatIsShownLaysOutAndRepaintsTheWholePanel() {
        javax.swing.JPanel parent = new javax.swing.JPanel(new java.awt.BorderLayout());
        parent.add(panel);
        parent.setSize(300, 700);
        RecordingRepaintManager recorder = new RecordingRepaintManager();
        javax.swing.RepaintManager previous = javax.swing.RepaintManager.currentManager(panel);
        javax.swing.RepaintManager.setCurrentManager(recorder);
        try {
            for (String typeId : List.of(StandardComponentTypes.SWITCH, StandardComponentTypes.AND,
                    StandardComponentTypes.REGISTER, StandardComponentTypes.RAM)) {
                Component part = place(openDocument, typeId, 0, 0, Map.of());
                Component other = gate(20);
                onEventThread(() -> selection.select(part.id()));
                layOut(parent);

                recorder.forget();
                onEventThread(selection::clear);
                assertThat(panel.card().subtitle()).isEqualTo("Sin selección");
                // the card, the «General» header, «Nombre del circuito» with its field, and the error line
                assertThat(panel.getComponents()).hasSize(5);
                assertThat(recorder.invalidated).as("laid out again after %s", typeId).contains(panel);
                assertThat(recorder.repainted).as("painted again after %s", typeId).contains(panel);

                onEventThread(() -> selection.select(part.id()));
                recorder.forget();
                onEventThread(() -> selection.set(List.of(part.id(), other.id())));
                assertThat(panel.card().title()).isEqualTo("2 elementos");
                assertThat(recorder.invalidated).as("laid out again after %s", typeId).contains(panel);
                assertThat(recorder.repainted).as("painted again after %s", typeId).contains(panel);
                onEventThread(selection::clear);
            }
        } finally {
            javax.swing.RepaintManager.setCurrentManager(previous);
        }
    }

    @Test
    void changingATunnelsDirectionSaysSoInTheStatusAndUndoIsOneStep() {
        List<String> notices = new java.util.ArrayList<>();
        panel.onNotice(notices::add);
        Component entrance = place(openDocument, StandardComponentTypes.TUNNEL_ENTRANCE, 0, 0,
                Map.of(Tunnels.NAME, "BUS"));
        selection.select(entrance.id());

        ((javax.swing.JComboBox<?>) panel.parameterForm().editor(Tunnels.DIRECTION)).setSelectedItem(Tunnels.UNDIRECTED);

        assertThat(notices).containsExactly("El túnel «BUS» ahora no tiene dirección. Ctrl+Z para deshacer.");
        assertThat(current(entrance).parameters()).containsEntry(Tunnels.DIRECTION, Tunnels.UNDIRECTED);

        ((javax.swing.JComboBox<?>) panel.parameterForm().editor(Tunnels.DIRECTION)).setSelectedItem(Tunnels.DIRECTED);

        assertThat(notices).hasSize(2).last()
                .isEqualTo("El túnel «BUS» ahora es una entrada. Ctrl+Z para deshacer.");
    }

    @Test
    void anOtherChangeToATunnelSaysNothing() {
        List<String> notices = new java.util.ArrayList<>();
        panel.onNotice(notices::add);
        Component entrance = place(openDocument, StandardComponentTypes.TUNNEL_ENTRANCE, 0, 0,
                Map.of(Tunnels.NAME, "BUS"));
        selection.select(entrance.id());
        JTextField name = (JTextField) panel.parameterForm().editor(Tunnels.NAME);

        name.setText("RELOJ");
        name.postActionEvent();

        assertThat(notices).isEmpty();
    }

    @Test
    void theCircuitCardShowsTheProblemsTheControllerReportsAndASelectionKeepsThemForTheNextCircuitCard() {
        assertThat(panel.card().isCircuit()).isTrue();
        panel.setProblems(2, 1);
        assertThat(panel.card().problemErrors()).isEqualTo(2);
        assertThat(panel.card().problemsText()).isEqualTo("2 problemas");

        panel.setProblems(0, 3);
        assertThat(panel.card().problemsText()).isEqualTo("3 problemas");

        Component gate = place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of());
        selection.select(gate.id());
        assertThat(panel.card().isCircuit()).isFalse();
        panel.setProblems(1, 0);
        selection.clear();
        assertThat(panel.card().problemsText()).as("the new circuit card has them at once").isEqualTo("1 problema");
    }
}
