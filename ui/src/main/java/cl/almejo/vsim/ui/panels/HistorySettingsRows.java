package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.simulation.history.HistoryOverride;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;

import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.awt.Container;
import java.util.Optional;

/**
 * «Historia para volver atrás» in the circuit's properties (nothing selected): the memory limit and the photo
 * interval of this circuit's history, or Preferencias' while «Usar los valores de Preferencias» is checked (the
 * spinners then show the preferences' values, following them live, and are disabled). Unchecking starts them with those
 * same values. Each change is one undo step of the circuit; undo and redo move the controls. Same bounds, labels and
 * tooltips as Preferencias ▸ Simulación.
 */
final class HistorySettingsRows {

    private static final int MEGABYTE_STEP = 8;
    private static final String FULL_WIDTH = "span 2, growx, wmin 0";

    private final OpenDocument openDocument;
    private final AppPreferences preferences;
    private final JCheckBox useDefaults = new JCheckBox(Messages.text("properties.history.useDefaults"));
    private final JSpinner megabytes = new JSpinner(new SpinnerNumberModel(AppPreferences.DEFAULT_HISTORY_MEGABYTES,
            AppPreferences.MINIMUM_HISTORY_MEGABYTES, AppPreferences.MAXIMUM_HISTORY_MEGABYTES, MEGABYTE_STEP));
    private final JSpinner eventsPerPhoto = new JSpinner(new SpinnerNumberModel(
            AppPreferences.DEFAULT_EVENTS_PER_PHOTO, AppPreferences.MINIMUM_EVENTS_PER_PHOTO,
            AppPreferences.MAXIMUM_EVENTS_PER_PHOTO, AppPreferences.MINIMUM_EVENTS_PER_PHOTO));
    private final Runnable preferenceListener = this::refresh;
    /** Set while the controls are moved to follow the circuit or the preferences: that is no edit of the user's. */
    private boolean following;

    HistorySettingsRows(OpenDocument openDocument, AppPreferences preferences) {
        this.openDocument = openDocument;
        this.preferences = preferences;
        useDefaults.setToolTipText(Messages.text("properties.history.useDefaults.tooltip"));
        megabytes.setToolTipText(Messages.text("preferences.historyMegabytes.tooltip"));
        megabytes.getAccessibleContext().setAccessibleName(Messages.text("properties.history.megabytes"));
        eventsPerPhoto.setToolTipText(Messages.text("preferences.eventsPerPhoto.tooltip"));
        eventsPerPhoto.getAccessibleContext().setAccessibleName(Messages.text("preferences.eventsPerPhoto") + " ("
                + Messages.text("preferences.eventsPerPhoto.unit") + ")");
        useDefaults.addActionListener(event -> choiceMade());
        megabytes.addChangeListener(event -> valueEdited());
        eventsPerPhoto.addChangeListener(event -> valueEdited());
        refresh();
        preferences.addListener(preferenceListener);
    }

    /** The section, the check box and the two rows, under what the panel shows already. */
    void addTo(Container panel) {
        panel.add(new SectionHeader(Messages.text("properties.history.section")), FULL_WIDTH + ", gaptop 6");
        panel.add(useDefaults, FULL_WIDTH);
        JLabel megabytesLabel = new JLabel(Messages.text("properties.history.megabytes"));
        megabytesLabel.setLabelFor(megabytes);
        panel.add(megabytesLabel);
        panel.add(megabytes, "growx, wmin 64lp");
        JLabel photoLabel = new JLabel(Messages.text("preferences.eventsPerPhoto"));
        photoLabel.setLabelFor(eventsPerPhoto);
        panel.add(photoLabel);
        panel.add(eventsPerPhoto, "growx, wmin 64lp");
        // the unit under the spinner, not beside it: a narrow panel never squeezes the number out of its box
        panel.add(new JLabel(Messages.text("preferences.eventsPerPhoto.unit")), "skip 1, gaptop 0");
    }

    /** Puts the controls on the circuit's own settings, or on the preferences' values while it follows them. */
    void refresh() {
        Optional<HistoryOverride> own = openDocument.historyOverride();
        boolean wasFollowing = following;
        following = true;
        try {
            useDefaults.setSelected(own.isEmpty());
            megabytes.setEnabled(own.isPresent());
            eventsPerPhoto.setEnabled(own.isPresent());
            megabytes.setValue(own.map(HistoryOverride::megabytes).orElseGet(preferences::historyMegabytes));
            eventsPerPhoto.setValue(own.map(HistoryOverride::eventsPerPhoto).orElseGet(preferences::eventsPerPhoto));
        } finally {
            following = wasFollowing;
        }
    }

    private void choiceMade() {
        if (following) {
            return;
        }
        choose(useDefaults.isSelected() ? Optional.empty()
                : Optional.of(new HistoryOverride(preferences.historyMegabytes(), preferences.eventsPerPhoto())));
    }

    private void valueEdited() {
        if (!following && !useDefaults.isSelected()) {
            choose(Optional.of(new HistoryOverride((Integer) megabytes.getValue(), (Integer) eventsPerPhoto.getValue())));
        }
    }

    private void choose(Optional<HistoryOverride> override) {
        following = true;
        try {
            openDocument.setHistoryOverride(override);
        } finally {
            following = false;
        }
        refresh();
    }

    JCheckBox useDefaults() {
        return useDefaults;
    }

    JSpinner megabytes() {
        return megabytes;
    }

    JSpinner eventsPerPhoto() {
        return eventsPerPhoto;
    }

    /** Stops following the preferences. */
    void dispose() {
        preferences.removeListener(preferenceListener);
    }
}
