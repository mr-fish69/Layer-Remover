package org.layerremover;

import org.pepsoft.worldpainter.WPContext;
import org.pepsoft.worldpainter.plugins.AbstractPlugin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Adds "remove multiple layers" and "remove all layers" to the Global Operations window.
 *
 * <p>WorldPainter has no official way for a plugin to extend that window, so this plugin waits for it to open and then
 * adds its options to it.
 */
public class LayerRemoverPlugin extends AbstractPlugin {
    public LayerRemoverPlugin() {
        super("Layer Remover", loadVersion());
    }

    @Override
    public void init(WPContext context) {
        if (GraphicsEnvironment.isHeadless()) {
            // Running a script from the command line; there are no windows
            return;
        }
        Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
            if ((event.getID() == WindowEvent.WINDOW_OPENED)
                    && event.getSource().getClass().getName().equals(GLOBAL_OPERATIONS_CLASS)) {
                extend((JDialog) event.getSource());
            }
        }, AWTEvent.WINDOW_EVENT_MASK);
    }

    private void extend(JDialog dialog) {
        try {
            GlobalOperationsExtension.install(dialog);
        } catch (ReflectiveOperationException | RuntimeException e) {
            logger.error("Could not add the Layer Remover options to Global Operations", e);
            if (! errorShown) {
                errorShown = true;
                JOptionPane.showMessageDialog(dialog, "The Layer Remover plugin does not work with this version of WorldPainter.\n"
                        + "The rest of Global Operations is not affected.", "Layer Remover", JOptionPane.WARNING_MESSAGE);
            }
        }
    }

    private static String loadVersion() {
        final Properties properties = new Properties();
        try (InputStream in = LayerRemoverPlugin.class.getResourceAsStream("/org.layerremover.properties")) {
            properties.load(in);
        } catch (IOException e) {
            throw new RuntimeException("Could not read the Layer Remover version", e);
        }
        return properties.getProperty("version");
    }

    private boolean errorShown;

    private static final String GLOBAL_OPERATIONS_CLASS = "org.pepsoft.worldpainter.FillDialog";
    private static final Logger logger = LoggerFactory.getLogger(LayerRemoverPlugin.class);
}
