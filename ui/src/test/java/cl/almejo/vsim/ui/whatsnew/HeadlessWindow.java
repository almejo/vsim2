package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.DocumentWindows;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.WindowCommands;
import cl.almejo.vsim.ui.window.WindowMenu;
import cl.almejo.vsim.ui.window.WindowTabs;
import cl.almejo.vsim.ui.window.panes.SplitLayoutStore;

import javax.swing.JMenuBar;
import javax.swing.JRootPane;
import java.awt.Point;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A circuit window without its frame (a frame cannot be built headless): the real {@link WindowTabs} in a root pane of
 * 1200 × 800, and the application's bookkeeping of which window holds which document ({@link DocumentWindows}).
 * {@link #showUntitled} does what {@code Application.openUntitled} does: the new tab, then the untouched documents of
 * the window it replaces ({@link DocumentWindows#closeReplaced}). When the window is left without tabs it records it
 * ({@link #emptied}): in the application the window closes, and with the last one VSim quits.
 */
final class HeadlessWindow implements WindowTabs.Host, WindowCommands {

    private final DocumentWindows<HeadlessWindow> windows;
    private final WindowTabs tabs;
    private final JRootPane root = new JRootPane();
    private final List<OpenDocument> opened = new ArrayList<>();
    private int emptied;

    HeadlessWindow(DocumentWindows<HeadlessWindow> windows, EditorServices services, AppPreferences preferences) {
        this.windows = windows;
        this.tabs = new WindowTabs(this, place -> new EditorView(place, services, this),
                new SplitLayoutStore(preferences), () -> false);
        root.setContentPane(tabs);
        root.setSize(1200, 800);
    }

    /** A first launch: one empty «Sin título» tab nobody touched. */
    EditorView openUntouched() {
        OpenDocument document = OpenDocument.createEmpty(StandardComponentTypes.registry());
        opened.add(document);
        EditorView view = tabs.addTab(document, Optional.empty());
        layOut();
        return view;
    }

    /** A tab on the user's saved circuit at {@code file} (a session keeps it). */
    EditorView openSaved(Path file) {
        OpenDocument saved = new OpenDocument(new CircuitDocument(), StandardComponentTypes.registry(), file, false);
        opened.add(saved);
        EditorView view = tabs.addTab(saved, Optional.empty());
        layOut();
        return view;
    }

    WindowTabs tabs() {
        return tabs;
    }

    /** How many times the window was left without tabs (it would have closed). */
    int emptiedCount() {
        return emptied;
    }

    void layOut() {
        UiTestSupport.layOut(root);
    }

    /** The window made {@code width} pixels wide (the user drags its edge), laid out again. */
    void resize(int width) {
        root.setSize(width, root.getHeight());
        layOut();
    }

    /** Closes every tab and the documents this window opened (the test's end). */
    void dispose() {
        tabs.disposeAll();
        opened.forEach(OpenDocument::close);
    }

    // --- WindowCommands ---

    @Override
    public Optional<EditorView> showUntitled(CircuitDocument document, String windowName) {
        OpenDocument shown = new OpenDocument(document, StandardComponentTypes.registry(), null, false);
        opened.add(shown);
        shown.showUntitledAs(windowName);
        EditorView view = tabs.addTab(shown, Optional.empty());
        windows.closeReplaced(this, List.of(shown), (window, replaced) -> window.tabs.closeGroup(replaced));
        layOut();
        return Optional.of(view);
    }

    @Override
    public void refreshTitles() {
        tabs.refreshTitles();
    }

    @Override
    public boolean closeGroup(OpenDocument document) {
        return tabs.closeGroup(document);
    }

    @Override
    public boolean isShown(EditorView view) {
        return tabs.isShown(view);
    }

    @Override public void newDocument() { }
    @Override public void open() { }
    @Override public void save() { }
    @Override public void saveAs() { }
    @Override public void closeWindow() { }
    @Override public void exit() { }

    // --- WindowTabs.Host ---

    @Override
    public void showMenuBar(JMenuBar menuBar) {
        root.setJMenuBar(menuBar);
    }

    @Override
    public boolean isMaximized() {
        return false;
    }

    @Override
    public boolean isLastHolder(OpenDocument document) {
        return windows.isLastHolder(document, this);
    }

    @Override
    public boolean confirmSave(OpenDocument document) {
        return true;
    }

    @Override
    public void tabsChanged(OpenDocument document) {
        windows.add(document, this);
    }

    @Override
    public void groupClosing(OpenDocument document) {
    }

    @Override
    public void groupClosed(OpenDocument document) {
        windows.remove(document, this);
    }

    @Override
    public void emptied() {
        emptied++;
        tabs.disposeAll(); // the frame closes and its tabs go with it
    }

    @Override
    public void activeTabChanged() {
    }

    @Override
    public int viewNumber(OpenDocument document, int mainTabIndex) {
        return 0;
    }

    @Override
    public void droppedOutside(OpenDocument document, Point screenPoint) {
    }

    @Override
    public List<WindowMenu.Entry> everyTab() {
        return List.of();
    }

    @Override
    public void newTab() {
    }
}
