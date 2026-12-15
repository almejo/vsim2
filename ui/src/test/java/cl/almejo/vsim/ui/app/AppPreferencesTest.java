package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.automation.present.PresentationPace;
import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.ui.minimap.MapCorner;
import cl.almejo.vsim.ui.minimap.MapPlacement;
import cl.almejo.vsim.ui.minimap.MapSize;
import cl.almejo.vsim.ui.paint.TextFont;
import cl.almejo.vsim.ui.print.PageGeometry;
import cl.almejo.vsim.ui.print.PageOrientation;
import cl.almejo.vsim.ui.print.Paper;
import cl.almejo.vsim.ui.print.PrintOptions;
import cl.almejo.vsim.ui.print.PrintScope;
import cl.almejo.vsim.ui.print.ScaleMode;
import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.prefs.AbstractPreferences;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AppPreferencesTest {

    private final MemoryPreferences node = new MemoryPreferences();
    private final AppPreferences preferences = new AppPreferences(node);
    private final AtomicInteger changes = new AtomicInteger();
    private final Path home = Path.of("/home/ana");

    @Test
    void theMinimapIsOnAndBottomRightMediumOpenUntilTheUserChangesIt() {
        assertThat(preferences.showMinimap()).isTrue();
        assertThat(preferences.minimapPlacement()).isEqualTo(MapPlacement.DEFAULT);

        MapPlacement moved = new MapPlacement(MapCorner.TOP_LEFT, 40, 7, MapSize.LARGE, true);
        preferences.setShowMinimap(false);
        preferences.setMinimapPlacement(moved);

        assertThat(preferences.showMinimap()).isFalse();
        assertThat(preferences.minimapPlacement()).isEqualTo(moved);
    }

    @Test
    void aNewMinimapPlacementIsOneChangeAndTheListenersSeeItWhole() {
        MapPlacement moved = new MapPlacement(MapCorner.TOP_LEFT, 40, 7, MapSize.LARGE, true);
        preferences.addListener(() -> {
            changes.incrementAndGet();
            assertThat(preferences.minimapPlacement()).isEqualTo(moved);
        });

        preferences.setMinimapPlacement(moved);
        preferences.setMinimapPlacement(moved);

        assertThat(changes).hasValue(1);
    }

    @Test
    void anUnreadableMinimapPlacementReadsAsTheDefault() {
        node.put("minimap.offsetX", "-3");
        assertThat(preferences.minimapPlacement()).isEqualTo(MapPlacement.DEFAULT);

        node.put("minimap.offsetX", "lejos");
        assertThat(preferences.minimapPlacement()).isEqualTo(MapPlacement.DEFAULT);
    }

    @Test
    void defaultsFollowTheSystem() {
        assertThat(preferences.theme()).isEqualTo(AppPreferences.Theme.SYSTEM);
        assertThat(preferences.colorScheme()).isEmpty();
        assertThat(preferences.language()).isEmpty();
        assertThat(preferences.usesDefaultLibraryDirectory()).isTrue();
    }

    @Test
    void theTextFontIsSansSerifTenUntilChosenAndOneChangeNotifiesOnce() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.textFont()).isEqualTo(TextFont.DEFAULT);

        preferences.setTextFont(new TextFont("Serif", 14));
        assertThat(preferences.textFont()).isEqualTo(new TextFont("Serif", 14));
        assertThat(node.get("textFontFamily", null)).isEqualTo("Serif");
        assertThat(node.get("textFontSize", null)).isEqualTo("14");
        assertThat(changes).hasValue(1);

        preferences.setTextFont(new TextFont("Serif", 14));
        assertThat(changes).hasValue(1);
    }

    @Test
    void theInterfaceSizesRoundTripAndAnUnofferedStoredSizeReadsAsTheDefault() {
        AppPreferences preferences = AppPreferences.inMemory();
        preferences.setInterfaceZoom(125);
        preferences.setPresentationInterfaceZoom(AppPreferences.PRESENTATION_ZOOM_UNCHANGED);
        preferences.setInterfaceFontFamily(Optional.of(" DejaVu Sans "));
        assertThat(preferences.interfaceZoom()).isEqualTo(125);
        assertThat(preferences.presentationInterfaceZoom()).isZero();
        assertThat(preferences.interfaceFontFamily()).contains("DejaVu Sans");
        preferences.setInterfaceFontFamily(Optional.empty());
        assertThat(preferences.interfaceFontFamily()).isEmpty();

        AppPreferences garbage = new AppPreferences(new FixedPreferences(
                Map.of("interface.zoom", "300", "interface.presentationZoom", "nada")));
        assertThat(garbage.interfaceZoom()).isEqualTo(100);
        assertThat(garbage.presentationInterfaceZoom()).isEqualTo(150);
    }

    @Test
    void theInterfaceSizesStartAt75AndTheDefaultIs100() {
        assertThat(AppPreferences.INTERFACE_ZOOMS).containsExactly(75, 100, 125, 150, 175, 200);
        AppPreferences preferences = AppPreferences.inMemory();
        assertThat(preferences.interfaceZoom()).isEqualTo(100);
        preferences.setInterfaceZoom(75);
        assertThat(preferences.interfaceZoom()).isEqualTo(75);
        assertThat(preferences.presentationInterfaceZoom()).isEqualTo(150);
        preferences.setPresentationInterfaceZoom(125);
        assertThat(preferences.presentationInterfaceZoom()).isEqualTo(125);
    }

    @Test
    void theLeftColumnWidthRoundTripsAndGarbageReadsAsEmpty() {
        AppPreferences preferences = AppPreferences.inMemory();
        assertThat(preferences.leftColumnWidth()).isEmpty();
        preferences.setLeftColumnWidth(260);
        assertThat(preferences.leftColumnWidth()).hasValue(260);
        preferences.setLeftColumnWidth(0);
        preferences.setLeftColumnWidth(-5);
        assertThat(preferences.leftColumnWidth()).hasValue(260);

        for (String garbage : new String[] {"nada", "-3", "0", "", "12.5"}) {
            AppPreferences stored = new AppPreferences(new FixedPreferences(Map.of("ui.leftColumn.width", garbage)));
            assertThat(stored.leftColumnWidth()).as(garbage).isEmpty();
        }
    }

    @Test
    void garbageStoredTreeHeightsReadAsEmpty() {
        for (String garbage : new String[] {"nada", "-3", "0", "", "12.5"}) {
            AppPreferences stored = new AppPreferences(new FixedPreferences(Map.of("ui.circuitTree.split", garbage)));
            assertThat(stored.circuitTreeSplit()).as(garbage).isEmpty();
        }
        AppPreferences stored = new AppPreferences(new FixedPreferences(Map.of("ui.circuitTree.split", "150")));
        assertThat(stored.circuitTreeSplit()).hasValue(150);
    }

    @Test
    void thePresentationSizeIsLargerThan100OrUnchanged() {
        AppPreferences preferences = AppPreferences.inMemory();
        for (int refused : new int[] {75, 100}) {
            assertThatThrownBy(() -> preferences.setPresentationInterfaceZoom(refused)).as("" + refused)
                    .isInstanceOf(IllegalArgumentException.class);
            AppPreferences stored = new AppPreferences(new FixedPreferences(
                    Map.of("interface.presentationZoom", Integer.toString(refused))));
            assertThat(stored.presentationInterfaceZoom()).as("" + refused).isEqualTo(150);
        }
        preferences.setPresentationInterfaceZoom(125);
        assertThat(preferences.presentationInterfaceZoom()).isEqualTo(125);
    }

    @Test
    void anUnreadableStoredTextFontSizeFallsBackToTheDefaultAndAMissingFamilyIsKept() {
        AppPreferences stored = new AppPreferences(new FixedPreferences(
                Map.of("textFontFamily", "Fuente De Otro Computador", "textFontSize", "99")));
        assertThat(stored.textFont()).isEqualTo(new TextFont("Fuente De Otro Computador", 10));
        AppPreferences garbage = new AppPreferences(new FixedPreferences(Map.of("textFontSize", "grande")));
        assertThat(garbage.textFont()).isEqualTo(TextFont.DEFAULT);
    }

    @Test
    void aStoredLibraryDirectoryThatIsNotAPathFallsBackToTheDefault() {
        AppPreferences unparseable = new AppPreferences(new FixedPreferences(
                Map.of(AppPreferences.LIBRARY_DIRECTORY, "components\u0000broken")));
        AppPreferences unset = new AppPreferences(new MemoryPreferences());
        assertThat(unparseable.libraryDirectory()).isEqualTo(unset.libraryDirectory());
    }

    @Test
    void theFindOptionsAreOffByDefaultRoundTripAndOnlyRealChangesNotify() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.findMatchCase()).isFalse();
        assertThat(preferences.findRegex()).isFalse();
        preferences.setFindMatchCase(false);
        preferences.setFindRegex(false);
        assertThat(changes).hasValue(0);

        preferences.setFindMatchCase(true);
        preferences.setFindRegex(true);

        assertThat(changes).hasValue(2);
        AppPreferences reread = new AppPreferences(node);
        assertThat(reread.findMatchCase()).isTrue();
        assertThat(reread.findRegex()).isTrue();
    }

    @Test
    void simplifyingExpressionsIsOnByDefaultAndOnlyRealChangesNotify() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.simplifyExpressions()).isTrue();
        preferences.setSimplifyExpressions(true);
        assertThat(changes).hasValue(0);

        preferences.setSimplifyExpressions(false);

        assertThat(changes).hasValue(1);
        assertThat(new AppPreferences(node).simplifyExpressions()).isFalse();
    }

    @Test
    void animatingViewMovesIsOnByDefaultAndOnlyRealChangesNotify() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.animateViewMoves()).isTrue();
        preferences.setAnimateViewMoves(true);
        assertThat(changes).hasValue(0);

        preferences.setAnimateViewMoves(false);
        assertThat(preferences.animateViewMoves()).isFalse();
        assertThat(node.get("animateViewMoves", null)).isEqualTo("false");
        assertThat(changes).hasValue(1);
        assertThat(new AppPreferences(node).animateViewMoves()).isFalse();

        preferences.setAnimateViewMoves(true);
        assertThat(preferences.animateViewMoves()).isTrue();
        assertThat(changes).hasValue(2);
    }

    @Test
    void animationsAreOnByDefaultStoredAndOnlyRealChangesNotify() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.animations()).isTrue();
        preferences.setAnimations(true);
        assertThat(changes).hasValue(0);

        preferences.setAnimations(false);

        assertThat(preferences.animations()).isFalse();
        assertThat(node.get("animations", null)).isEqualTo("false");
        assertThat(changes).hasValue(1);
        assertThat(new AppPreferences(node).animations()).isFalse();
    }

    @Test
    void turningAnimationsOffKeepsTheViewMovesChoiceForWhenTheyComeBack() {
        preferences.setAnimations(false);
        assertThat(preferences.animateViewMoves()).isTrue();
        preferences.setAnimateViewMoves(false);
        preferences.setAnimations(true);
        assertThat(preferences.animateViewMoves()).isFalse();
    }

    @Test
    void restoringTheSessionIsOnByDefaultAndOnlyRealChangesNotify() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.restoreSession()).isTrue();
        preferences.setRestoreSession(true);
        assertThat(changes).hasValue(0);

        preferences.setRestoreSession(false);
        assertThat(preferences.restoreSession()).isFalse();
        assertThat(node.get("restoreSession", null)).isEqualTo("false");
        assertThat(changes).hasValue(1);

        preferences.setRestoreSession(true);
        assertThat(preferences.restoreSession()).isTrue();
        assertThat(changes).hasValue(2);
    }

    @Test
    void theStepSizeIsTenByDefaultAndTakesOneToABillion() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.stepUnits()).isEqualTo(AppPreferences.DEFAULT_STEP_UNITS).isEqualTo(10);

        preferences.setStepUnits(1_000);
        assertThat(preferences.stepUnits()).isEqualTo(1_000);
        assertThat(node.get("simulation.stepUnits", null)).isEqualTo("1000");
        assertThat(changes).hasValue(1);
        preferences.setStepUnits(1_000);
        assertThat(changes).as("only real changes notify").hasValue(1);

        assertThatThrownBy(() -> preferences.setStepUnits(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> preferences.setStepUnits(AppPreferences.MAXIMUM_STEP_UNITS + 1))
                .isInstanceOf(IllegalArgumentException.class);
        node.put("simulation.stepUnits", "many");
        assertThat(preferences.stepUnits()).as("unreadable").isEqualTo(10);
        node.put("simulation.stepUnits", "0");
        assertThat(preferences.stepUnits()).as("out of range").isEqualTo(10);
    }

    @Test
    void aPhotoEveryHundredThousandEventsBetweenOneThousandAndAMillion() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.eventsPerPhoto()).isEqualTo(AppPreferences.DEFAULT_EVENTS_PER_PHOTO).isEqualTo(100_000);

        preferences.setEventsPerPhoto(50_000);

        assertThat(preferences.eventsPerPhoto()).isEqualTo(50_000);
        assertThat(preferences.historyLimits().eventsPerPhoto()).isEqualTo(50_000);
        assertThat(preferences.historyLimits().bytes()).isEqualTo(preferences.historyLimitBytes());
        assertThat(node.get("simulation.eventsPerPhoto", null)).isEqualTo("50000");
        assertThat(changes).hasValue(1);
        assertThatThrownBy(() -> preferences.setEventsPerPhoto(999)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> preferences.setEventsPerPhoto(1_000_001))
                .isInstanceOf(IllegalArgumentException.class);
        node.put("simulation.eventsPerPhoto", "often");
        assertThat(preferences.eventsPerPhoto()).as("unreadable").isEqualTo(100_000);
        node.put("simulation.eventsPerPhoto", "10");
        assertThat(preferences.eventsPerPhoto()).as("out of range").isEqualTo(100_000);
        node.put("simulation.eventsPerPhoto", "10000");
        assertThat(preferences.eventsPerPhoto()).as("a value saved with the old default stays").isEqualTo(10_000);
    }

    @Test
    void theHistoryLimitIsSixtyFourMegabytesBetweenEightAndOneThousandTwentyFour() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.historyMegabytes()).isEqualTo(AppPreferences.DEFAULT_HISTORY_MEGABYTES).isEqualTo(64);

        preferences.setHistoryMegabytes(256);
        assertThat(preferences.historyMegabytes()).isEqualTo(256);
        assertThat(preferences.historyLimitBytes()).isEqualTo(256L * 1024 * 1024);
        assertThat(node.get("simulation.historyMegabytes", null)).isEqualTo("256");
        assertThat(changes).hasValue(1);
        assertThat(AppPreferences.DEFAULT_HISTORY_LIMIT_BYTES).isEqualTo(64L * 1024 * 1024);

        assertThatThrownBy(() -> preferences.setHistoryMegabytes(7)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> preferences.setHistoryMegabytes(1_025)).isInstanceOf(IllegalArgumentException.class);
        node.put("simulation.historyMegabytes", "lots");
        assertThat(preferences.historyMegabytes()).as("unreadable").isEqualTo(64);
        node.put("simulation.historyMegabytes", "4096");
        assertThat(preferences.historyMegabytes()).as("out of range").isEqualTo(64);
    }

    @Test
    void theDataDirectoryIsTheParentOfTheDefaultLibraryOnEveryPlatform() {
        assertThat(AppPreferences.dataDirectory("Linux", Map.of(), home)).isEqualTo(home.resolve(".local/share/vsim2"));
        assertThat(AppPreferences.dataDirectory("Linux", Map.of("XDG_DATA_HOME", "/data"), home))
                .isEqualTo(Path.of("/data/vsim2"));
        assertThat(AppPreferences.dataDirectory("Mac OS X", Map.of(), home))
                .isEqualTo(home.resolve("Library/Application Support/VSim2"));
        assertThat(AppPreferences.dataDirectory("Windows 11", Map.of("APPDATA", "/appdata"), home))
                .isEqualTo(Path.of("/appdata/VSim2"));
    }

    @Test
    void theDataDirectoryIgnoresACustomLibraryFolder() {
        Path before = preferences.dataDirectory();
        preferences.setLibraryDirectory(Optional.of(Path.of("/elsewhere/components")));
        assertThat(preferences.dataDirectory()).isEqualTo(before);
        assertThat(before).isEqualTo(AppPreferences.dataDirectory(System.getProperty("os.name", ""), System.getenv(),
                Path.of(System.getProperty("user.home"))));
    }

    @Test
    void recentFilesAndTheSessionLiveInChildNodes() throws Exception {
        preferences.recentNode().node("0").put("path", "/a.vsim");
        preferences.sessionNode().node("0").node("0").put("x", "1");
        assertThat(node.childrenNames()).contains("recent", "session");
        assertThat(node.node("session").node("0").node("0").get("x", null)).isEqualTo("1");
    }

    @Test
    void settersRejectNull() {
        preferences.addListener(changes::incrementAndGet);
        assertThatThrownBy(() -> preferences.setTheme(null)).isInstanceOf(NullPointerException.class)
                .hasMessage("theme");
        assertThatThrownBy(() -> preferences.setColorScheme(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> preferences.setLanguage(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> preferences.setLibraryDirectory(null)).isInstanceOf(NullPointerException.class);
        assertThat(preferences.theme()).isEqualTo(AppPreferences.Theme.SYSTEM);
        assertThat(changes).hasValue(0);
    }

    /** Read-only values that {@link java.util.prefs.Preferences#put} would refuse to store (it rejects U+0000). */
    private static final class FixedPreferences extends AbstractPreferences {
        private final Map<String, String> values;

        FixedPreferences(Map<String, String> values) {
            super(null, "");
            this.values = values;
        }

        @Override protected void putSpi(String key, String value) { throw new UnsupportedOperationException(); }
        @Override protected String getSpi(String key) { return values.get(key); }
        @Override protected void removeSpi(String key) { throw new UnsupportedOperationException(); }
        @Override protected void removeNodeSpi() { throw new UnsupportedOperationException(); }
        @Override protected String[] keysSpi() { return values.keySet().toArray(String[]::new); }
        @Override protected String[] childrenNamesSpi() { return new String[0]; }
        @Override protected AbstractPreferences childSpi(String name) { throw new UnsupportedOperationException(); }
        @Override protected void syncSpi() { }
        @Override protected void flushSpi() { }
    }

    @Test
    void removedListenersAreCountedOutAndHearNothing() {
        Runnable listener = changes::incrementAndGet;
        preferences.addListener(listener);
        assertThat(preferences.listenerCount()).isEqualTo(1);
        preferences.removeListener(listener);
        assertThat(preferences.listenerCount()).isZero();
        preferences.setTheme(AppPreferences.Theme.DARK);
        assertThat(changes).hasValue(0);
    }

    @Test
    void aFailingListenerDoesNotKeepTheOthersFromHearingTheChange() {
        preferences.addListener(() -> {
            throw new IllegalStateException("broken listener");
        });
        preferences.addListener(changes::incrementAndGet);

        preferences.setTheme(AppPreferences.Theme.DARK);

        assertThat(changes).hasValue(1);
        assertThat(new AppPreferences(node).theme()).isEqualTo(AppPreferences.Theme.DARK);
    }

    @Test
    void valuesAreStoredAndListenersHearOnlyRealChanges() {
        preferences.addListener(changes::incrementAndGet);
        preferences.setTheme(AppPreferences.Theme.DARK);
        preferences.setTheme(AppPreferences.Theme.DARK);
        preferences.setColorScheme(Optional.of("classic"));
        preferences.setLanguage(Optional.of("en"));
        Path components = Path.of("/data/components").toAbsolutePath(); // absolute on every system (D:\data\… on Windows)
        preferences.setLibraryDirectory(Optional.of(components));

        AppPreferences reread = new AppPreferences(node);
        assertThat(reread.theme()).isEqualTo(AppPreferences.Theme.DARK);
        assertThat(reread.colorScheme()).contains("classic");
        assertThat(reread.language()).contains("en");
        assertThat(reread.libraryDirectory()).isEqualTo(components);
        assertThat(reread.usesDefaultLibraryDirectory()).isFalse();
        assertThat(changes).hasValue(4);

        preferences.setColorScheme(Optional.empty());
        preferences.setLibraryDirectory(Optional.empty());
        assertThat(preferences.colorScheme()).isEmpty();
        assertThat(preferences.usesDefaultLibraryDirectory()).isTrue();
        assertThat(changes).hasValue(6);
    }

    @Test
    void settingTheCurrentThemeStoresNothingAndNotifiesNoListener() {
        preferences.addListener(changes::incrementAndGet);
        preferences.setTheme(AppPreferences.Theme.SYSTEM);
        assertThat(node.get(AppPreferences.THEME, null)).isNull();
        assertThat(changes).hasValue(0);
    }

    @Test
    void anUnknownStoredThemeFallsBackToTheSystemOne() {
        node.put(AppPreferences.THEME, "NEON");
        assertThat(preferences.theme()).isEqualTo(AppPreferences.Theme.SYSTEM);
    }

    @Test
    void defaultLibraryDirectoryFollowsEachPlatform() {
        assertThat(AppPreferences.defaultLibraryDirectory("Linux", Map.of(), home))
                .isEqualTo(Path.of("/home/ana/.local/share/vsim2/components"));
        assertThat(AppPreferences.defaultLibraryDirectory("Linux", Map.of("XDG_DATA_HOME", "/xdg"), home))
                .isEqualTo(Path.of("/xdg/vsim2/components"));
        assertThat(AppPreferences.defaultLibraryDirectory("Mac OS X", Map.of(), home))
                .isEqualTo(Path.of("/home/ana/Library/Application Support/VSim2/components"));
        assertThat(AppPreferences.defaultLibraryDirectory("Windows 11", Map.of("APPDATA", "/appdata"), home))
                .isEqualTo(Path.of("/appdata/VSim2/components"));
        assertThat(AppPreferences.defaultLibraryDirectory("Windows 11", Map.of(), home))
                .isEqualTo(Path.of("/home/ana/AppData/Roaming/VSim2/components"));
        assertThat(AppPreferences.defaultLibraryDirectory("Darwin", Map.of("APPDATA", "/appdata"), home))
                .isEqualTo(Path.of("/home/ana/.local/share/vsim2/components"));
    }

    @Test
    void shortcutOverridesLiveInTheirOwnNodeAndAChangeNotifiesOnce() throws Exception {
        preferences.addListener(changes::incrementAndGet);
        preferences.shortcutsNode().put("file.save", "ctrl pressed G");
        assertThat(changes).hasValue(0);
        preferences.shortcutsChanged();
        assertThat(changes).hasValue(1);
        assertThat(node.nodeExists("shortcuts")).isTrue();
        assertThat(node.node("shortcuts").get("file.save", null)).isEqualTo("ctrl pressed G");
        assertThat(preferences.theme()).isEqualTo(AppPreferences.Theme.SYSTEM);
    }

    @Test
    void snapAndGuidePreferencesHaveTheirDefaultsAndRoundTripAndNotify() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.snapToAlignments()).isTrue();
        assertThat(preferences.snapToParts()).isTrue();
        assertThat(preferences.snapToGuides()).isTrue();
        assertThat(preferences.snapToGridLines()).isFalse();
        assertThat(preferences.showGuides()).isTrue();
        assertThat(preferences.gridStyle()).isEqualTo(AppPreferences.GridStyle.DOTS);

        preferences.setSnapToAlignments(false);
        preferences.setSnapToAlignments(false);
        preferences.setSnapToParts(false);
        preferences.setSnapToGuides(false);
        preferences.setSnapToGridLines(true);
        preferences.setShowGuides(false);
        preferences.setGridStyle(AppPreferences.GridStyle.LINES);
        preferences.setGridStyle(AppPreferences.GridStyle.LINES);
        assertThat(changes).hasValue(6);

        AppPreferences reloaded = new AppPreferences(node);
        assertThat(reloaded.snapToAlignments()).isFalse();
        assertThat(reloaded.snapToParts()).isFalse();
        assertThat(reloaded.snapToGuides()).isFalse();
        assertThat(reloaded.snapToGridLines()).isTrue();
        assertThat(reloaded.showGuides()).isFalse();
        assertThat(reloaded.gridStyle()).isEqualTo(AppPreferences.GridStyle.LINES);

        node.put("grid.style", "SQUARES");
        assertThat(preferences.gridStyle()).isEqualTo(AppPreferences.GridStyle.DOTS);
    }

    @Test
    void theGridLineSpacingIsTwoByDefaultRoundTripsNotifiesAndFallsBackToTwo() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.gridLineSpacing()).isEqualTo(2);
        assertThat(AppPreferences.GRID_LINE_SPACINGS).containsExactly(2, 4, 5, 10);

        preferences.setGridLineSpacing(5);
        preferences.setGridLineSpacing(5);
        assertThat(changes).hasValue(1);
        assertThat(new AppPreferences(node).gridLineSpacing()).isEqualTo(5);

        assertThatThrownBy(() -> preferences.setGridLineSpacing(3))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(preferences.gridLineSpacing()).isEqualTo(5);

        node.put("grid.lineSpacing", "3");
        assertThat(preferences.gridLineSpacing()).isEqualTo(2);
        node.put("grid.lineSpacing", "ten");
        assertThat(preferences.gridLineSpacing()).isEqualTo(2);
    }

    @Test
    void wiresFollowIsOnAndTheInvertKeyIsShiftByDefaultAndBothRoundTripAndNotify() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.wiresFollow()).isTrue();
        assertThat(preferences.invertModifier()).isEqualTo(AppPreferences.InvertModifier.SHIFT);

        preferences.setWiresFollow(false);
        preferences.setWiresFollow(false);
        preferences.setInvertModifier(AppPreferences.InvertModifier.ALT);
        assertThat(changes).hasValue(2);
        assertThat(new AppPreferences(node).wiresFollow()).isFalse();
        assertThat(new AppPreferences(node).invertModifier()).isEqualTo(AppPreferences.InvertModifier.ALT);

        preferences.setInvertModifier(AppPreferences.InvertModifier.NONE);
        assertThat(preferences.invertModifier()).isEqualTo(AppPreferences.InvertModifier.NONE);
    }

    @Test
    void theLensIsRoundAndMediumByDefaultAndShapeAndSizeRoundTripAndNotify() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.lensShape()).isEqualTo(AppPreferences.LensShape.ROUND);
        assertThat(preferences.lensSize()).isEqualTo(AppPreferences.LensSize.MEDIUM);

        preferences.setLensShape(AppPreferences.LensShape.RECTANGLE);
        preferences.setLensShape(AppPreferences.LensShape.RECTANGLE);
        preferences.setLensSize(AppPreferences.LensSize.LARGE);

        assertThat(changes).hasValue(2);
        assertThat(node.get("lens.shape", "")).isEqualTo("rectangle");
        assertThat(node.get("lens.size", "")).isEqualTo("large");
        assertThat(new AppPreferences(node).lensShape()).isEqualTo(AppPreferences.LensShape.RECTANGLE);
        assertThat(new AppPreferences(node).lensSize()).isEqualTo(AppPreferences.LensSize.LARGE);
        assertThat(AppPreferences.LensSize.SMALL.radius()).isEqualTo(70);
        assertThat(AppPreferences.LensSize.MEDIUM.radius()).isEqualTo(100);
        assertThat(AppPreferences.LensSize.LARGE.radius()).isEqualTo(140);
    }

    @Test
    void anUnknownStoredLensShapeOrSizeFallsBackToTheDefaults() {
        node.put("lens.shape", "star");
        node.put("lens.size", "huge");
        assertThat(preferences.lensShape()).isEqualTo(AppPreferences.LensShape.ROUND);
        assertThat(preferences.lensSize()).isEqualTo(AppPreferences.LensSize.MEDIUM);
    }

    @Test
    void theBusValuesAreShownByDefaultAndTheChoiceRoundTripsAndNotifies() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.showBusValues()).isTrue();

        preferences.setShowBusValues(false);
        preferences.setShowBusValues(false);

        assertThat(changes).hasValue(1);
        assertThat(node.get("view.busValues", "")).isEqualTo("false");
        assertThat(new AppPreferences(node).showBusValues()).isFalse();
    }

    @Test
    void thePrintSheetsAreHiddenByDefaultAndTheChoiceRoundTripsAndNotifies() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.showSheets()).isFalse();

        preferences.setShowSheets(true);
        preferences.setShowSheets(true);

        assertThat(changes).hasValue(1);
        assertThat(node.get("sheets.show", "")).isEqualTo("true");
        assertThat(new AppPreferences(node).showSheets()).isTrue();
    }

    @Test
    void theAiCanShowTheSheetsInOneWindowOnly() {
        AppPreferences window = preferences.layered();

        window.layer().orElseThrow().put(PreferenceLayer.Setting.SHOW_SHEETS, "true");

        assertThat(window.showSheets()).isTrue();
        assertThat(preferences.showSheets()).as("the saved value and the other windows").isFalse();
    }

    @Test
    void theRememberedPrintMarginIsOneCentimetreUntilAPrintSetsIt() {
        preferences.addListener(changes::incrementAndGet);
        assertThat(preferences.printMarginPoints()).isEqualTo(PageGeometry.CENTIMETRE_POINTS);

        preferences.setPrintMarginPoints(42.5);

        assertThat(changes).hasValue(1);
        assertThat(new AppPreferences(node).printMarginPoints()).isEqualTo(42.5);
    }

    @Test
    void aNarrowerStoredPrintMarginReadsAsOneCentimetre() {
        node.put("print.marginPoints", "14");
        assertThat(preferences.printMarginPoints()).isEqualTo(PageGeometry.CENTIMETRE_POINTS);
        node.put("print.marginPoints", "0");
        assertThat(preferences.printMarginPoints()).isEqualTo(PageGeometry.CENTIMETRE_POINTS);
    }

    @Test
    void anUnreadableRememberedPrintMarginIsOneCentimetre() {
        for (String stored : new String[] {"ancho", "-3", "NaN", "Infinity"}) {
            node.put("print.marginPoints", stored);
            assertThat(preferences.printMarginPoints()).as(stored).isEqualTo(PageGeometry.CENTIMETRE_POINTS);
        }
        assertThatThrownBy(() -> preferences.setPrintMarginPoints(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> preferences.setPrintMarginPoints(Double.NaN))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anUnknownStoredInvertKeyFallsBackToShift() {
        node.put("invertModifier", "HYPER");
        assertThat(preferences.invertModifier()).isEqualTo(AppPreferences.InvertModifier.SHIFT);
    }

    @Test
    void theInvertKeyIsHeldOnlyWhenItsOwnKeyIsDown() {
        AppPreferences.InvertModifier shift = AppPreferences.InvertModifier.SHIFT;
        AppPreferences.InvertModifier alt = AppPreferences.InvertModifier.ALT;
        AppPreferences.InvertModifier none = AppPreferences.InvertModifier.NONE;
        assertThat(shift.isHeld(true, false)).isTrue();
        assertThat(shift.isHeld(false, true)).isFalse();
        assertThat(shift.isHeld(false, false)).isFalse();
        assertThat(alt.isHeld(false, true)).isTrue();
        assertThat(alt.isHeld(true, false)).isFalse();
        assertThat(none.isHeld(true, true)).isFalse();
    }

    // --- Exportar a PDF e imprimir ---

    @Test
    void thePdfOptionsStartAsTheDefaultsWithTheGivenTitle() {
        assertThat(preferences.printOptions("Sumador")).isEqualTo(PrintOptions.defaults("Sumador"));
        assertThat(preferences.printDirectory()).isEmpty();
    }

    @Test
    void thePdfOptionsAreRememberedButNotTheScopeNorTheTitle() {
        preferences.setPrintOptions(new PrintOptions(new PrintScope.Selection(java.util.Set.of()), Paper.OFICIO,
                PageOrientation.LANDSCAPE, new ScaleMode.Percentage(75), false, true, true, "Mi título"));
        preferences.setPrintDirectory(home.resolve("pdf"));
        AppPreferences reread = new AppPreferences(node);
        assertThat(reread.printOptions("Otro")).isEqualTo(new PrintOptions(new PrintScope.WholeCircuit(),
                Paper.OFICIO, PageOrientation.LANDSCAPE, new ScaleMode.Percentage(75), false, true, true, "Otro"));
        assertThat(reread.printDirectory()).contains(home.resolve("pdf").toAbsolutePath());
        assertThat(node.get("print.paper", null)).isEqualTo("OFICIO");
        assertThat(node.get("print.scale", null)).isEqualTo("75");
    }

    @Test
    void skippingEmptySheetsStartsOnAndIsRemembered() {
        assertThat(preferences.printOptions("").skipEmptySheets()).isTrue();
        PrintOptions current = preferences.printOptions("");

        preferences.setPrintOptions(new PrintOptions(current.scope(), current.paper(), current.orientation(),
                current.scaleMode(), current.withValues(), current.blackAndWhite(), current.headerFooter(),
                current.title(), current.includeStickyNotes(), current.sheetGuides(), current.showDate(),
                current.showFileName(), current.showSheetNumber(), false));

        assertThat(new AppPreferences(node).printOptions("").skipEmptySheets()).isFalse();
        assertThat(node.get("print.skipEmptySheets", null)).isEqualTo("false");
    }

    @Test
    void fitToOnePageIsStoredAsFit() {
        preferences.setPrintOptions(new PrintOptions(new PrintScope.WholeCircuit(), Paper.A3,
                PageOrientation.PORTRAIT, new ScaleMode.FitToOnePage(), true, false, false, ""));
        assertThat(node.get("print.scale", null)).isEqualTo("fit");
        assertThat(preferences.printOptions("").scaleMode()).isEqualTo(new ScaleMode.FitToOnePage());
    }

    @Test
    void unknownOrCorruptPdfValuesFallBackToTheDefaults() {
        node.put("print.paper", "TABLOID");
        node.put("print.orientation", "SIDEWAYS");
        node.put("print.scale", "9000");
        node.put("print.withValues", "maybe");
        node.put("print.blackAndWhite", "maybe");
        node.put("print.headerFooter", "maybe");
        assertThat(preferences.printOptions("C")).isEqualTo(PrintOptions.defaults("C"));
        node.put("print.scale", "many");
        assertThat(preferences.printOptions("C").scaleMode()).isEqualTo(new ScaleMode.FitToOnePage());
    }

    @Test
    void theAiServerIsOffOnTheDefaultPortWithNoSecretUntilOneIsRemembered() {
        assertThat(preferences.aiStartWithVsim()).isFalse();
        assertThat(preferences.aiPort()).isEqualTo(47017);
        assertThat(preferences.aiSecret()).isEmpty();

        preferences.setAiPort(48000);
        preferences.setAiSecret("a-remembered-secret-value");
        preferences.setAiStartWithVsim(true);

        AppPreferences again = new AppPreferences(node);
        assertThat(again.aiPort()).isEqualTo(48000);
        assertThat(again.aiSecret()).contains("a-remembered-secret-value");
        assertThat(again.aiStartWithVsim()).isTrue();
    }

    @Test
    void anUnreadableOrOutOfRangeAiPortFallsBackToTheDefault() {
        node.put("ai.port", "many");
        assertThat(preferences.aiPort()).isEqualTo(47017);
        node.put("ai.port", "70000");
        assertThat(preferences.aiPort()).isEqualTo(47017);
        assertThatThrownBy(() -> preferences.setAiPort(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void presentingIsOffStepByStepWithASecondsPauseClampedAndRemembered() {
        assertThat(preferences.aiPresenting()).isFalse();
        assertThat(preferences.aiPace()).isEqualTo(PresentationPace.STEP_BY_STEP);
        assertThat(preferences.aiPauseMillis()).isEqualTo(1000);

        preferences.setAiPresenting(true);
        preferences.setAiPace(PresentationPace.CONTINUOUS);
        preferences.setAiPauseMillis(10);

        AppPreferences again = new AppPreferences(node);
        assertThat(again.aiPresenting()).isTrue();
        assertThat(again.aiPace()).isEqualTo(PresentationPace.CONTINUOUS);
        assertThat(again.aiPauseMillis()).isEqualTo(300);
        node.put("ai.pauseMillis", "60000");
        assertThat(again.aiPauseMillis()).isEqualTo(5000);
        node.put("ai.pace", "SIDEWAYS");
        assertThat(again.aiPace()).isEqualTo(PresentationPace.STEP_BY_STEP);
    }

    @Test
    void theTipOfTheDayShowsAtStartUntilTurnedOffAndRemembersItsDayAndTheSeenTips() {
        assertThat(preferences.showTipAtStart()).isTrue();
        assertThat(preferences.tipShownDay()).isEmpty();
        assertThat(preferences.seenTips()).isEmpty();

        preferences.setShowTipAtStart(false);
        preferences.setTipShownDay(LocalDate.of(2026, 11, 10));
        preferences.setSeenTips(Set.of("look-inside", "tidy-circuit"));

        AppPreferences again = new AppPreferences(node);
        assertThat(again.showTipAtStart()).isFalse();
        assertThat(again.tipShownDay()).contains(LocalDate.of(2026, 11, 10));
        assertThat(again.seenTips()).containsExactlyInAnyOrder("look-inside", "tidy-circuit");
        again.setSeenTips(Set.of());
        assertThat(again.seenTips()).isEmpty();
    }

    @Test
    void anUnreadableTipDayCountsAsNeverShown() {
        node.put("tip.shownDay", "yesterday");

        assertThat(preferences.tipShownDay()).isEmpty();
    }

    @Test
    void theLastPreferencesGroupIsEmptyUntilOneIsStoredAndThenRoundTrips() {
        AppPreferences preferences = AppPreferences.inMemory();
        assertThat(preferences.lastPreferencesGroup()).isEmpty();

        preferences.setLastPreferencesGroup("files");

        assertThat(preferences.lastPreferencesGroup()).contains("files");
    }

    @Test
    void theYosysCommandIsEmptyUntilStoredAndThenRoundTripsStripped() {
        AppPreferences preferences = AppPreferences.inMemory();
        assertThat(preferences.yosysCommand()).isEmpty();

        preferences.setYosysCommand(Optional.of("  docker run yosys "));
        assertThat(preferences.yosysCommand()).contains("docker run yosys");

        preferences.setYosysCommand(Optional.empty());
        assertThat(preferences.yosysCommand()).isEmpty();
    }

    @Test
    void theVerilogLevelIsBlocksUntilChosenAndIsRemembered() {
        AppPreferences preferences = AppPreferences.inMemory();
        assertThat(preferences.verilogLevel()).isEqualTo(VerilogLevel.BLOCKS);

        preferences.setVerilogLevel(VerilogLevel.BASIC_GATES);

        assertThat(preferences.verilogLevel()).isEqualTo(VerilogLevel.BASIC_GATES);
    }
}
