<p align="center">
  <img src="icon.png" width="96" alt="Tabterm icon">
</p>

# Tabterm

Terminal tabs inside Xed-Editor, next to your code. Recreated from the Tabbed Terminal extension by RohitKushvaha01.

## Features

- Open several terminal sessions as editor tabs (Tab 1, Tab 2, ...)
- Replaces the built-in **Terminal** button
- Uses your Xed terminal font, font size, cursor style, theme colors, and extra keys
- Pinch to zoom the text
- A tab closes when its shell exits cleanly

## Requirements

- Xed-Editor with version code 115 or newer
- The Xed terminal already installed (open the built-in terminal once)

## Usage

1. Tap **Terminal** to open a new tab.
2. Type `exit` to end the session, or close the tab.

If the shell ends with an error, the tab stays open. Press Enter to close it.

## Known limitations

Right after Xed-Editor starts, tapping Terminal may open the built-in terminal instead of a tab, because extensions load in the background. Wait a few seconds, then tap Terminal again.

The welcome screen may keep showing the old label or icon until it is redrawn.

## Building

Requires JDK 21 and the Android SDK.

```sh
./compileDebug
```

The `.xed` file is written to the `output/` folder.

## License

[Apache License 2.0](LICENSE)
