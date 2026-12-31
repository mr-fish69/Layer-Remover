package org.layerremover;

import org.pepsoft.util.ProgressReceiver;
import org.pepsoft.util.ProgressReceiver.OperationCancelled;
import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.Tile;
import org.pepsoft.worldpainter.layers.*;
import org.pepsoft.worldpainter.operations.Filter;
import org.pepsoft.worldpainter.selection.SelectionBlock;
import org.pepsoft.worldpainter.selection.SelectionChunk;

import java.util.*;

import static org.pepsoft.worldpainter.Constants.TILE_SIZE;
import static org.pepsoft.worldpainter.Constants.TILE_SIZE_BITS;

/**
 * Removes several layers from a dimension in one pass.
 */
final class LayerClearer {
    private LayerClearer() {
        // Prevent instantiation
    }

    /**
     * Get the layers which are painted somewhere in the dimension, sorted by name. Leaves out the same internal layers
     * (biomes, lava, the selection, missing chunks) that WorldPainter's own "remove a layer" option leaves out.
     */
    static List<Layer> getRemovableLayers(Dimension dimension) {
        final List<Layer> layers = new ArrayList<>(dimension.getAllLayers(false));
        layers.removeAll(INTERNAL_LAYERS);
        layers.sort(Comparator.comparing(Layer::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(Layer::getId));
        return layers;
    }

    /**
     * Remove layers from a dimension.
     *
     * @param filter The filter set in the Global Operations window, or {@code null} to clear the entire dimension.
     */
    static void clear(Dimension dimension, Collection<Layer> layers, Filter filter, ProgressReceiver progressReceiver) throws OperationCancelled {
        if (filter == null) {
            int count = 0;
            for (Layer layer: layers) {
                dimension.clearLayerData(layer);
                if (progressReceiver != null) {
                    progressReceiver.setProgress((float) ++count / layers.size());
                }
            }
        } else {
            // Not using forFilter(), since that skips entire tiles if an "except on" layer occurs anywhere on them
            dimension.visitTilesForEditing().andDo(tile -> clearTile(tile, layers, filter), progressReceiver);
        }
    }

    private static void clearTile(Tile tile, Collection<Layer> layers, Filter filter) {
        final List<Layer> layersOnTile = layers.stream().filter(tile::hasLayer).toList();
        if (layersOnTile.isEmpty()) {
            return;
        }

        // Evaluate the filter for the entire tile before changing anything. The filter may refer to one of the layers
        // being removed ("only on Frost"), and would otherwise stop matching as soon as that one was gone.
        final int worldX = tile.getX() << TILE_SIZE_BITS, worldY = tile.getY() << TILE_SIZE_BITS;
        final float[] strengths = new float[TILE_SIZE * TILE_SIZE];
        final boolean[] clear = new boolean[TILE_SIZE * TILE_SIZE];
        for (int y = 0; y < TILE_SIZE; y++) {
            for (int x = 0; x < TILE_SIZE; x++) {
                final float strength = filter.modifyStrength(worldX | x, worldY | y, 1.0f);
                strengths[x | (y << TILE_SIZE_BITS)] = strength;
                clear[x | (y << TILE_SIZE_BITS)] = (strength > 0.95f) || (Math.random() < strength);
            }
        }

        for (Layer layer: layersOnTile) {
            if (! clearLayer(tile, layer, strengths, clear)) {
                // Nothing left on this tile; remove the layer entirely so that it is no longer listed as in use
                tile.clearLayerData(layer);
            }
        }
    }

    /**
     * Clear one layer from one tile.
     *
     * @return {@code true} if any of the layer is left on the tile.
     */
    private static boolean clearLayer(Tile tile, Layer layer, float[] strengths, boolean[] clear) {
        final Layer.DataSize dataSize = layer.getDataSize();
        final boolean bitLayer = (dataSize == Layer.DataSize.BIT) || (dataSize == Layer.DataSize.BIT_PER_CHUNK);
        final int step = (dataSize == Layer.DataSize.BIT_PER_CHUNK) ? 16 : 1;
        boolean anyLeft = false;
        for (int y = 0; y < TILE_SIZE; y += step) {
            for (int x = 0; x < TILE_SIZE; x += step) {
                final int index = x | (y << TILE_SIZE_BITS);
                if (bitLayer) {
                    if (tile.getBitLayerValue(layer, x, y)) {
                        if (clear[index]) {
                            tile.setBitLayerValue(layer, x, y, false);
                        } else {
                            anyLeft = true;
                        }
                    }
                } else {
                    final int oldValue = tile.getLayerValue(layer, x, y);
                    final int newValue;
                    if (dataSize == Layer.DataSize.NIBBLE) {
                        // Partial strength (e.g. a feathered slope filter) thins the layer out
                        newValue = Math.min(oldValue, 15 - (int) (strengths[index] * 15));
                    } else {
                        newValue = clear[index] ? layer.getDefaultValue() : oldValue;
                    }
                    if (newValue != oldValue) {
                        tile.setLayerValue(layer, x, y, newValue);
                    }
                    anyLeft |= (newValue != layer.getDefaultValue());
                }
            }
        }
        return anyLeft;
    }

    private static final Set<Layer> INTERNAL_LAYERS = Set.of(Biome.INSTANCE, FloodWithLava.INSTANCE, SelectionBlock.INSTANCE,
            SelectionChunk.INSTANCE, NotPresent.INSTANCE, NotPresentBlock.INSTANCE);
}
