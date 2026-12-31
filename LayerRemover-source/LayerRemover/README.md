# Layer Remover

A [WorldPainter](https://www.worldpainter.net/) plugin that lets you remove several layers, or every layer, in one go.

WorldPainter's Global Operations window can only remove one layer at a time. Layer Remover adds two more options directly below it:

- **remove multiple layers:** tick the layers you want gone from a list of every layer used in the dimension
- **remove all layers:** clear every layer in the dimension at once

![The new options in the Global Operations window, and the list for choosing layers](images/screenshot.png)

## Features

- **One undo:** everything removed together comes back with a single Undo.
- **Works with filters:** use WorldPainter's own filters to remove layers only where you want, such as only on grass or below 45 degrees.
- **Keeps your custom layers:** layers are cleared from the map but stay in their palettes, so you can paint with them again.
- **Safe to cancel:** if you cancel part way through, the map goes back to how it was.

## Requirements

- WorldPainter 2.25.0 or later
- Dude's plugin loader, which you must use because this plugin is not signed by WorldPainter's author

## Installation

1. Download `LayerRemover-1.0.0.jar` from the Releases page.
2. Put it in your WorldPainter `plugins` folder.
3. Restart WorldPainter.

## How to use

1. Open **Edit > Global Operations** (Ctrl+G, or ⌘G on a Mac).
2. Select **remove multiple layers** and click **choose layers...** to tick the ones to remove, or select **remove all layers**.
3. Optional: set filters on the right of the window to limit where layers are removed.
4. Click **Go**.

To undo from the same window, tick **keep this window open** before you click Go.

### Filter examples

| To remove layers | Set these filters |
|---|---|
| Only on grass | **only on**: Grass |
| Only on gentle slopes | **below**: 45 degrees |
| On grass, but not on steep slopes | **only on**: Grass, and **below**: 45 degrees |
| Everywhere except where there is Frost | **except on**: Frost |

If you set more than one filter, a block has to match all of them.

## What gets removed

| Removed by "remove all layers" | Always kept |
|---|---|
| Built-in layers, such as Frost, Caves and trees | Biomes |
| Custom layers painted on the map | Terrain, water and lava |
| Annotations | Your selection |

Only the dimension you have open is changed.

## Compatibility

WorldPainter has no official way for plugins to add options to Global Operations, so Layer Remover adds them when the window opens. If a future WorldPainter version changes that window, you will see a message and WorldPainter's original options will keep working.

## Building from source

You need Java 17 or later and Maven.

```
mvn package
```

The finished jar is `target/LayerRemover-1.0.0.jar`.
