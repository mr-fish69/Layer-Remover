package org.layerremover;

import org.pepsoft.worldpainter.layers.CustomLayer;
import org.pepsoft.worldpainter.layers.Layer;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * A list of layers with a tickbox for each.
 */
final class ChooseLayersDialog extends JDialog {
    private ChooseLayersDialog(Window parent, List<Layer> layers, Set<Layer> ticked) {
        super(parent, "Choose Layers to Remove", ModalityType.APPLICATION_MODAL);
        this.layers = layers;
        this.ticked = new HashSet<>(ticked);
        this.ticked.retainAll(layers);

        list = new JList<>(layers.toArray(new Layer[0]));
        list.setCellRenderer(new Renderer());
        list.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        list.setVisibleRowCount(Math.max(6, Math.min(16, layers.size())));
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                final int index = list.locationToIndex(e.getPoint());
                if (SwingUtilities.isLeftMouseButton(e) && (! e.isShiftDown()) && (! e.isControlDown())
                        && (index != -1) && list.getCellBounds(index, index).contains(e.getPoint())) {
                    toggle(List.of(layers.get(index)));
                }
            }
        });
        list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "toggle");
        list.getActionMap().put("toggle", action(() -> toggle(list.getSelectedValuesList())));

        final JButton buttonAll = button("Select all", () -> setTicked(layers));
        final JButton buttonNone = button("Select none", () -> setTicked(List.of()));
        final JButton buttonOk = button("OK", () -> {
            confirmed = true;
            dispose();
        });
        final JButton buttonCancel = button("Cancel", this::dispose);

        final JPanel left = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        left.add(buttonAll);
        left.add(Box.createHorizontalStrut(5));
        left.add(buttonNone);
        final JPanel right = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 0));
        right.add(buttonOk);
        right.add(Box.createHorizontalStrut(5));
        right.add(buttonCancel);
        final JPanel buttons = new JPanel(new BorderLayout(20, 0));
        buttons.add(left, BorderLayout.WEST);
        buttons.add(right, BorderLayout.EAST);

        final JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        content.add(labelCount, BorderLayout.NORTH);
        content.add(new JScrollPane(list), BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        setContentPane(content);

        getRootPane().setDefaultButton(buttonOk);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancel");
        getRootPane().getActionMap().put("cancel", action(this::dispose));
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        updateCount();
        pack();
        setLocationRelativeTo(parent);
    }

    /**
     * Let the user tick layers.
     *
     * @return The ticked layers, or {@code null} if the user cancelled.
     */
    static Set<Layer> choose(Window parent, List<Layer> layers, Set<Layer> ticked) {
        final ChooseLayersDialog dialog = new ChooseLayersDialog(parent, layers, ticked);
        dialog.setVisible(true);
        return dialog.confirmed ? dialog.ticked : null;
    }

    /** Tick the layers, or untick them if they are all ticked already. */
    private void toggle(List<Layer> layersToToggle) {
        if (ticked.containsAll(layersToToggle)) {
            layersToToggle.forEach(ticked::remove);
        } else {
            ticked.addAll(layersToToggle);
        }
        updateCount();
    }

    private void setTicked(List<Layer> newTicked) {
        ticked.clear();
        ticked.addAll(newTicked);
        updateCount();
    }

    private void updateCount() {
        labelCount.setText(ticked.size() + " of " + layers.size() + " layers selected");
        list.repaint();
    }

    private static JButton button(String text, Runnable task) {
        final JButton button = new JButton(text);
        button.addActionListener(e -> task.run());
        return button;
    }

    private static Action action(Runnable task) {
        return new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                task.run();
            }
        };
    }

    private final List<Layer> layers;
    private final Set<Layer> ticked;
    private final JList<Layer> list;
    private final JLabel labelCount = new JLabel();
    private boolean confirmed;

    private final class Renderer extends JPanel implements ListCellRenderer<Layer> {
        Renderer() {
            super(new BorderLayout(4, 0));
            setBorder(BorderFactory.createEmptyBorder(1, 2, 1, 8));
            checkBox.setOpaque(false);
            add(checkBox, BorderLayout.WEST);
            add(label, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Layer> list, Layer layer, int index, boolean isSelected, boolean cellHasFocus) {
            final String palette = (layer instanceof CustomLayer) ? ((CustomLayer) layer).getPalette() : null;
            final BufferedImage icon = layer.getIcon();
            checkBox.setSelected(ticked.contains(layer));
            label.setText((palette != null) ? (layer.getName() + "  (" + palette + ")") : layer.getName());
            label.setIcon((icon != null) ? new ImageIcon(icon) : null);
            label.setFont(list.getFont());
            label.setForeground(isSelected ? list.getSelectionForeground() : list.getForeground());
            setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
            return this;
        }

        private final JCheckBox checkBox = new JCheckBox();
        private final JLabel label = new JLabel();
    }
}
