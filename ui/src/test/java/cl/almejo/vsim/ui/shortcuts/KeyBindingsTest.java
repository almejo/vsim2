package cl.almejo.vsim.ui.shortcuts;

import cl.almejo.vsim.ui.app.AppPreferences;
import org.junit.jupiter.api.Test;

import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KeyBindingsTest {

    private static final int CONTROL = InputEvent.CTRL_DOWN_MASK;

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final KeyBindings bindings = new KeyBindings(preferences);
    private final AtomicInteger changes = new AtomicInteger();

    private static KeyStroke control(int keyCode) {
        return KeyStroke.getKeyStroke(keyCode, CONTROL);
    }

    private static KeyStroke plain(int keyCode) {
        return KeyStroke.getKeyStroke(keyCode, 0);
    }

    private String stored(String id) {
        return preferences.shortcutsNode().get(id, null);
    }

    @Test
    void defaultsComeFromTheCatalog() {
        assertThat(bindings.strokeFor("file.save")).contains(control(KeyEvent.VK_S));
        assertThat(bindings.strokeFor("edit.delete")).contains(plain(KeyEvent.VK_DELETE));
        assertThat(bindings.strokeFor("window.newView")).isEmpty();
        assertThat(bindings.strokeFor("not.an.action")).isEmpty();
    }

    @Test
    void aShortcutSavedForTheRetiredCloseIdMovesToCloseWindow() {
        preferences.shortcutsNode().put("file.close", "ctrl pressed J");

        KeyBindings restarted = new KeyBindings(preferences);

        assertThat(restarted.strokeFor("window.closeWindow")).contains(control(KeyEvent.VK_J));
        assertThat(stored("file.close")).isNull();
        assertThat(restarted.strokeFor("window.closeTab")).contains(control(KeyEvent.VK_W));
    }

    @Test
    void aClearedRetiredCloseStaysClearedOnCloseWindow() {
        preferences.shortcutsNode().put("file.close", "");

        assertThat(new KeyBindings(preferences).strokeFor("window.closeWindow")).isEmpty();
        assertThat(stored("file.close")).isNull();
    }

    @Test
    void aRetiredShortcutThatCollidesOrWasAlreadyReplacedIsDroppedAndNeverTakesAnotherActionsKey() {
        preferences.shortcutsNode().put("file.close", "ctrl pressed S"); // Guardar's
        new KeyBindings(preferences);
        assertThat(stored("file.close")).isNull();
        assertThat(new KeyBindings(preferences).strokeFor("file.save")).contains(control(KeyEvent.VK_S));
        assertThat(new KeyBindings(preferences).strokeFor("window.closeWindow"))
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_W, CONTROL | InputEvent.SHIFT_DOWN_MASK));

        preferences.shortcutsNode().put("window.closeWindow", "ctrl pressed J");
        preferences.shortcutsNode().put("file.close", "ctrl pressed U");
        KeyBindings alreadyCustom = new KeyBindings(preferences);
        assertThat(alreadyCustom.strokeFor("window.closeWindow")).contains(control(KeyEvent.VK_J));
        assertThat(stored("file.close")).isNull();
    }

    @Test
    void anAssignedStrokeIsStoredInKeyStrokeFormNotifiesOnceAndSurvivesARestart() {
        preferences.addListener(changes::incrementAndGet);
        bindings.assign("file.save", control(KeyEvent.VK_G));
        assertThat(bindings.strokeFor("file.save")).contains(control(KeyEvent.VK_G));
        assertThat(stored("file.save")).isEqualTo("ctrl pressed G");
        assertThat(changes).hasValue(1);
        assertThat(new KeyBindings(preferences).strokeFor("file.save")).contains(control(KeyEvent.VK_G));
    }

    @Test
    void aKeyWithOnlyAnExtendedCodeSurvivesARestart() {
        KeyStroke masculine = KeyStroke.getKeyStroke(0x010000BA, 0); // º on a Spanish layout on Linux
        KeyStroke shiftedCedilla = KeyStroke.getKeyStroke(0x010000E7, InputEvent.SHIFT_DOWN_MASK);
        bindings.assign("view.lens", masculine);
        bindings.assign("view.zoomTool", shiftedCedilla);

        KeyBindings restarted = new KeyBindings(preferences);

        assertThat(restarted.strokeFor("view.lens")).contains(masculine);
        assertThat(restarted.strokeFor("view.zoomTool")).contains(shiftedCedilla);
    }

    @Test
    void assigningTheDefaultAgainStoresNoOverride() {
        bindings.assign("file.save", control(KeyEvent.VK_G));
        bindings.assign("file.save", control(KeyEvent.VK_S));
        assertThat(stored("file.save")).isNull();
        assertThat(bindings.strokeFor("file.save")).contains(control(KeyEvent.VK_S));
    }

    @Test
    void clearingLeavesNoShortcutAndResetBringsTheDefaultBack() {
        bindings.clear("file.save");
        assertThat(bindings.strokeFor("file.save")).isEmpty();
        assertThat(stored("file.save")).isEmpty();
        bindings.reset("file.save");
        assertThat(bindings.strokeFor("file.save")).contains(control(KeyEvent.VK_S));
        assertThat(stored("file.save")).isNull();
        bindings.clear("window.newView");
        assertThat(stored("window.newView")).isNull();
        assertThat(bindings.strokeFor("window.newView")).isEmpty();
    }

    @Test
    void conflictsNameTheOtherActionAndAssignReassigns() {
        assertThat(bindings.conflictFor(control(KeyEvent.VK_S), "edit.selectAll"))
                .hasValueSatisfying(entry -> assertThat(entry.id()).isEqualTo("file.save"));
        assertThat(bindings.conflictFor(control(KeyEvent.VK_S), "file.save")).isEmpty();
        assertThat(bindings.conflictFor(plain(KeyEvent.VK_F12), "file.save")).isEmpty();
        preferences.addListener(changes::incrementAndGet);
        bindings.assign("edit.selectAll", control(KeyEvent.VK_S));
        assertThat(bindings.strokeFor("edit.selectAll")).contains(control(KeyEvent.VK_S));
        assertThat(bindings.strokeFor("file.save")).isEmpty();
        assertThat(changes).hasValue(1);
    }

    @Test
    void resetGivesTheDefaultBackEvenWhenAnotherActionTookIt() {
        bindings.assign("edit.selectAll", control(KeyEvent.VK_S));
        bindings.reset("file.save");
        assertThat(bindings.strokeFor("file.save")).contains(control(KeyEvent.VK_S));
        assertThat(bindings.strokeFor("edit.selectAll")).isEmpty();
    }

    @Test
    void resetAllForgetsEveryOverride() throws Exception {
        bindings.assign("file.save", control(KeyEvent.VK_G));
        bindings.assign("view.selectTool", KeyStroke.getKeyStroke(KeyEvent.VK_W, InputEvent.ALT_DOWN_MASK));
        bindings.clear("edit.undo");
        preferences.addListener(changes::incrementAndGet);
        bindings.resetAll();
        assertThat(preferences.shortcutsNode().keys()).isEmpty();
        assertThat(bindings.strokeFor("file.save")).contains(control(KeyEvent.VK_S));
        assertThat(bindings.strokeFor("view.selectTool")).isEmpty();
        assertThat(bindings.strokeFor("edit.undo")).contains(control(KeyEvent.VK_Z));
        assertThat(changes).hasValue(1);
    }

    @Test
    void reservedStrokesAreRefused() {
        int shift = InputEvent.SHIFT_DOWN_MASK;
        assertThat(KeyBindings.isReserved(plain(KeyEvent.VK_ESCAPE))).isTrue();
        assertThat(KeyBindings.isReserved(plain(KeyEvent.VK_ENTER))).isTrue();
        assertThat(KeyBindings.isReserved(plain(KeyEvent.VK_SPACE))).isTrue();
        assertThat(KeyBindings.isReserved(plain(KeyEvent.VK_TAB))).isTrue();
        assertThat(KeyBindings.isReserved(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, shift))).isTrue();
        assertThat(KeyBindings.isReserved(plain(KeyEvent.VK_BACK_SPACE))).isTrue();
        assertThat(KeyBindings.isReserved(control(KeyEvent.VK_PLUS))).isTrue();
        assertThat(KeyBindings.isReserved(control(KeyEvent.VK_ADD))).isTrue();
        assertThat(KeyBindings.isReserved(control(KeyEvent.VK_SUBTRACT))).isTrue();
        assertThat(KeyBindings.isReserved(control(KeyEvent.VK_NUMPAD0))).isTrue();
        assertThat(KeyBindings.isReserved(KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, CONTROL | shift))).isTrue();
        assertThat(KeyBindings.isReserved(control(KeyEvent.VK_S))).isFalse();
        assertThat(KeyBindings.isReserved(plain(KeyEvent.VK_R))).isFalse();
        assertThat(KeyBindings.isReserved(plain(KeyEvent.VK_F2))).isFalse();
        assertThatThrownBy(() -> bindings.assign("file.save", plain(KeyEvent.VK_SPACE)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(bindings.strokeFor("file.save")).contains(control(KeyEvent.VK_S));
    }

    @Test
    void badStoredValuesFallBackToTheDefault() {
        preferences.shortcutsNode().put("file.save", "not a stroke");
        preferences.shortcutsNode().put("file.open", "pressed SPACE");
        preferences.shortcutsNode().put("unknown.id", "ctrl pressed J");
        assertThat(bindings.strokeFor("file.save")).contains(control(KeyEvent.VK_S));
        assertThat(bindings.strokeFor("file.open")).contains(control(KeyEvent.VK_O));
        assertThat(bindings.conflictFor(control(KeyEvent.VK_J), "file.save")).isEmpty();
    }

    @Test
    void aStoredStrokeThatIsNotAKeyPressIsInvalid() {
        preferences.shortcutsNode().put("file.save", "typed a");
        preferences.shortcutsNode().put("file.open", "ctrl released K");
        assertThat(bindings.strokeFor("file.save"))
                .isEqualTo(ShortcutCatalog.find("file.save").orElseThrow().defaultStroke());
        assertThat(bindings.strokeFor("file.open"))
                .isEqualTo(ShortcutCatalog.find("file.open").orElseThrow().defaultStroke());
    }

    /** «Paso a paso» went away (pausing is that state): a key someone gave it is free, and nothing breaks. */
    @Test
    void aShortcutSavedForTheRemovedStepModeIsIgnoredAndItsKeyIsFree() {
        preferences.shortcutsNode().put("simulation.stepMode", "ctrl pressed J");

        KeyBindings loaded = new KeyBindings(preferences);

        KeyStroke key = KeyStroke.getKeyStroke("ctrl pressed J");
        assertThat(loaded.strokeFor("simulation.stepMode")).isEmpty();
        assertThat(loaded.conflictFor(key, "simulation.pause")).isEmpty();
        loaded.assign("simulation.pause", key);
        assertThat(loaded.strokeFor("simulation.pause")).contains(key);
    }

    @Test
    void unknownIdsAreRefusedForWriting() {
        assertThatThrownBy(() -> bindings.assign("not.an.action", plain(KeyEvent.VK_F12)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bindings.clear("not.an.action")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aMenuActionRefusesAKeyWithoutCtrlAltOrMeta() {
        int shift = InputEvent.SHIFT_DOWN_MASK;
        for (KeyStroke bare : java.util.List.of(plain(KeyEvent.VK_W), KeyStroke.getKeyStroke(KeyEvent.VK_W, shift),
                plain(KeyEvent.VK_DELETE), plain(KeyEvent.VK_1))) {
            assertThatThrownBy(() -> bindings.assign("view.selectTool", bare))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(KeyBindings.isAllowedFor(ShortcutCatalog.find("view.selectTool").orElseThrow(), bare)).isFalse();
        }
        assertThat(bindings.strokeFor("view.selectTool")).isEmpty();
    }

    @Test
    void aMenuActionAcceptsModifiedKeysAndFunctionKeys() {
        bindings.assign("view.frameTool", KeyStroke.getKeyStroke(KeyEvent.VK_W, InputEvent.ALT_DOWN_MASK));
        assertThat(bindings.strokeFor("view.frameTool"))
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_W, InputEvent.ALT_DOWN_MASK));
        bindings.assign("view.panTool", KeyStroke.getKeyStroke(KeyEvent.VK_P, InputEvent.META_DOWN_MASK));
        bindings.assign("view.selectTool", KeyStroke.getKeyStroke(KeyEvent.VK_Q, InputEvent.ALT_GRAPH_DOWN_MASK));
        bindings.assign("simulation.start", plain(KeyEvent.VK_F5));
        bindings.assign("simulation.pause", KeyStroke.getKeyStroke(KeyEvent.VK_F24, InputEvent.SHIFT_DOWN_MASK));
        bindings.assign("simulation.step", plain(KeyEvent.VK_F13));
        assertThat(bindings.strokeFor("simulation.start")).contains(plain(KeyEvent.VK_F5));
        assertThat(bindings.strokeFor("simulation.step")).contains(plain(KeyEvent.VK_F13));
    }

    @Test
    void aCanvasActionStillTakesAPlainKey() {
        bindings.assign("edit.rotateClockwise", plain(KeyEvent.VK_T));
        assertThat(bindings.strokeFor("edit.rotateClockwise")).contains(plain(KeyEvent.VK_T));
    }

    @Test
    void aStoredPlainKeyOnAMenuActionFallsBackToTheDefault() {
        preferences.shortcutsNode().put("file.save", "pressed W");
        preferences.shortcutsNode().put("view.selectTool", "shift pressed W");
        preferences.shortcutsNode().put("edit.rotateClockwise", "pressed T");
        assertThat(bindings.strokeFor("file.save")).contains(control(KeyEvent.VK_S));
        assertThat(bindings.strokeFor("view.selectTool")).isEmpty();
        assertThat(bindings.strokeFor("edit.rotateClockwise")).contains(plain(KeyEvent.VK_T));
    }
}
