package org.layerremover;

import org.pepsoft.util.ProgressReceiver;
import org.pepsoft.util.ProgressReceiver.OperationCancelled;
import org.pepsoft.util.swing.ProgressDialog;
import org.pepsoft.util.swing.ProgressTask;
import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.WorldPainterView;
import org.pepsoft.worldpainter.layers.Layer;
import org.pepsoft.worldpainter.operations.Filter;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionListener;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.List;

/**
 * The options this plugin adds to one instance of the Global Operations window, directly below its own "remove a
 * layer" option.
 *
 * <p>The window's fields and methods are private, so they are accessed through reflection. All of them are looked up
 * before anything is changed, so that the window is left intact if a future WorldPainter version is different.
 */
final class GlobalOperationsExtension {
    private GlobalOperationsExtension(JDialog dialog) throws ReflectiveOperationException {
        this.dialog = dialog;
        dimension = get("dimension", Dimension.class);
        view = get("view", WorldPainterView.class);
        buttonGo = get("buttonFill", JButton.class);
        buttonCancel = get("buttonCancel", JButton.class);
        buttonUndo = get("buttonUndo", JButton.class);
        checkBoxKeepOpen = get("checkBoxKeepOpen", JCheckBox.class);
        buttonGroup = get("buttonGroup1", ButtonGroup.class);
        radioButtonRemoveOne = get("radioButtonClearLayer", JRadioButton.class);
        comboBoxRemoveOne = get("comboBoxClearLayer", JComboBox.class);
        buttonSelectOnMap = get("buttonRemoveLayerSelectOnMap", JButton.class);
        layout = (GroupLayout) radioButtonRemoveOne.getParent().getLayout();
        filterField = findField("filter");
        setControlStates = findMethod("setControlStates");
        initClearLayer = findMethod("initClearLayer");
        ok = findMethod("ok");
        cancel = findMethod("cancel");
    }

    static void install(JDialog dialog) throws ReflectiveOperationException {
        new GlobalOperationsExtension(dialog).install();
    }

    private void install() {
        radioButtonMultiple.setToolTipText("Remove several layers at once from the entire map, or from wherever the filter applies");
        radioButtonAll.setToolTipText("Remove every layer at once, including annotations; biomes, water and lava are kept");

        // GroupLayout cannot insert rows, so swap the three components of the "remove a layer" row for columns which
        // contain the original component with ours beneath it
        final int[] rowHeights = {
                maxHeight(radioButtonRemoveOne, comboBoxRemoveOne, buttonSelectOnMap),
                maxHeight(radioButtonMultiple, buttonChoose),
                maxHeight(radioButtonAll)
        };
        replaceWithColumn(radioButtonRemoveOne, rowHeights, radioButtonMultiple, radioButtonAll);
        replaceWithColumn(comboBoxRemoveOne, rowHeights, buttonChoose);
        replaceWithColumn(buttonSelectOnMap, rowHeights);

        buttonGroup.add(radioButtonMultiple);
        buttonGroup.add(radioButtonAll);
        radioButtonMultiple.addItemListener(e -> optionChanged());
        radioButtonAll.addItemListener(e -> optionChanged());
        buttonChoose.addActionListener(e -> chooseLayers());

        // Handle the Go button ourselves when one of our options is selected
        final ActionListener[] originalListeners = buttonGo.getActionListeners();
        for (ActionListener listener: originalListeners) {
            buttonGo.removeActionListener(listener);
        }
        buttonGo.addActionListener(event -> {
            if (isOurOptionSelected()) {
                removeLayers();
            } else {
                for (ActionListener listener: originalListeners) {
                    listener.actionPerformed(event);
                }
            }
        });

        // The window doesn't know about our options, so it disables the Go button when one of them is selected. Correct
        // that afterwards rather than immediately, since Swing is still in the middle of disabling the button here
        buttonGo.addPropertyChangeListener("enabled", event -> SwingUtilities.invokeLater(this::updateGoButton));
        // The window refreshes this list whenever the layers in use may have changed, including after an undo
        comboBoxRemoveOne.addPropertyChangeListener("model", event -> refresh());

        refresh();
        dialog.pack();
        dialog.setLocationRelativeTo(dialog.getOwner());
    }

    private void replaceWithColumn(JComponent original, int[] rowHeights, JComponent... additions) {
        final JPanel column = new JPanel(new GridBagLayout()) {
            @Override
            public java.awt.Dimension getMaximumSize() {
                // Don't let the layout stretch the column, which would misalign the rows
                return getPreferredSize();
            }
        };
        column.setOpaque(false);
        layout.replace(original, column);
        final GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = 0;
        constraints.anchor = GridBagConstraints.LINE_START;
        constraints.weightx = 1.0;
        for (int row = 0; row < rowHeights.length; row++) {
            constraints.gridy = row;
            constraints.insets = new Insets((row == 0) ? 0 : ROW_GAP, 0, 0, 0);
            // An invisible strut in the same cell gives the row the same height in all three columns
            column.add(Box.createVerticalStrut(rowHeights[row]), constraints);
            if (row == 0) {
                column.add(original, constraints);
            } else if (row <= additions.length) {
                column.add(additions[row - 1], constraints);
            }
        }
    }

    private static int maxHeight(JComponent... components) {
        return Arrays.stream(components).mapToInt(component -> component.getPreferredSize().height).max().orElse(0);
    }

    private boolean isOurOptionSelected() {
        return radioButtonMultiple.isSelected() || radioButtonAll.isSelected();
    }

    private void optionChanged() {
        invoke(setControlStates);
        updateControls();
    }

    private void refresh() {
        layersInUse = LayerClearer.getRemovableLayers(dimension);
        updateControls();
    }

    private void updateControls() {
        radioButtonMultiple.setEnabled(! layersInUse.isEmpty());
        radioButtonAll.setEnabled(! layersInUse.isEmpty());
        buttonChoose.setEnabled(radioButtonMultiple.isSelected() && (! layersInUse.isEmpty()));
        final int count = getChosenLayers().size();
        buttonChoose.setText((count == 0) ? "choose layers..." : (count + " of " + layersInUse.size() + " chosen..."));
        updateGoButton();
    }

    private void updateGoButton() {
        if (isOurOptionSelected()) {
            buttonGo.setEnabled(! getLayersToRemove().isEmpty());
        }
    }

    private void chooseLayers() {
        final Set<Layer> newChosen = ChooseLayersDialog.choose(dialog, layersInUse, chosen);
        if (newChosen != null) {
            chosen = newChosen;
            updateControls();
            dialog.pack();
        }
    }

    /** The chosen layers that are still in use. */
    private List<Layer> getChosenLayers() {
        return layersInUse.stream().filter(chosen::contains).toList();
    }

    private List<Layer> getLayersToRemove() {
        return radioButtonAll.isSelected() ? layersInUse : getChosenLayers();
    }

    /**
     * Perform the operation. This follows the same steps as the window's own operations, so that it can be cancelled,
     * is undone in one step and honours "keep this window open".
     */
    private void removeLayers() {
        final List<Layer> layers = getLayersToRemove();
        final Filter filter;
        try {
            filter = (Filter) filterField.get(dialog);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        dimension.setEventsInhibited(true);
        dimension.rememberChanges();
        view.setInhibitUpdates(true);
        boolean completed = false;
        try {
            completed = ProgressDialog.executeTask(dialog, new ProgressTask<Boolean>() {
                @Override
                public String getName() {
                    return "Removing " + layers.size() + ((layers.size() == 1) ? " layer" : " layers");
                }

                @Override
                public Boolean execute(ProgressReceiver progressReceiver) throws OperationCancelled {
                    LayerClearer.clear(dimension, layers, filter, progressReceiver);
                    return true;
                }
            }) != null;
        } finally {
            try {
                if (completed) {
                    dimension.armSavePoint();
                } else if (dimension.undoChanges()) {
                    // Cancelled or failed; don't leave the layers half removed
                    dimension.clearRedo();
                }
            } finally {
                view.setInhibitUpdates(false);
                dimension.setEventsInhibited(false);
            }
        }
        if (! checkBoxKeepOpen.isSelected()) {
            invoke(completed ? ok : cancel);
        } else {
            if (completed) {
                buttonCancel.setText("Close");
                buttonUndo.setEnabled(true);
            }
            invoke(initClearLayer);
            invoke(setControlStates);
        }
    }

    private <T> T get(String name, Class<T> type) throws ReflectiveOperationException {
        final T value = type.cast(findField(name).get(dialog));
        if (value == null) {
            throw new NoSuchFieldException(name + " is not set");
        }
        return value;
    }

    private Field findField(String name) throws NoSuchFieldException {
        final Field field = dialog.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private Method findMethod(String name) throws NoSuchMethodException {
        for (Class<?> type = dialog.getClass(); type != null; type = type.getSuperclass()) {
            try {
                final Method method = type.getDeclaredMethod(name);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException e) {
                // Try the superclass
            }
        }
        throw new NoSuchMethodException(name);
    }

    private void invoke(Method method) {
        try {
            method.invoke(dialog);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException("Could not invoke " + method.getName(), e);
        }
    }

    private final JDialog dialog;
    private final Dimension dimension;
    private final WorldPainterView view;
    private final JButton buttonGo, buttonCancel, buttonUndo, buttonSelectOnMap;
    private final JCheckBox checkBoxKeepOpen;
    private final ButtonGroup buttonGroup;
    private final JRadioButton radioButtonRemoveOne;
    private final JComboBox<?> comboBoxRemoveOne;
    private final GroupLayout layout;
    private final Field filterField;
    private final Method setControlStates, initClearLayer, ok, cancel;

    private final JRadioButton radioButtonMultiple = new JRadioButton("remove multiple layers:");
    private final JRadioButton radioButtonAll = new JRadioButton("remove all layers");
    private final JButton buttonChoose = new JButton("choose layers...");

    private List<Layer> layersInUse = List.of();
    private Set<Layer> chosen = Set.of();

    private static final int ROW_GAP = 6;
}
