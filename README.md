# Tabterm

This is a extension for xed-editor that adds tabbed terminal support in the app
recreated from the Tabbed Terminal extension

## Known limitation

Right after Xed-Editor starts, tapping Terminal may open the built-in
terminal instead of a tab. Xed loads extensions in the background after
the app has started, and the extension cannot change anything until it
is loaded. Wait a few seconds, then tap Terminal again.

The welcome screen may also keep showing the old label or icon until it
is redrawn.

## COMPILING FROM SOURCE

### 1. Clone the Template

```bash
git clone https://github.com/iyjaa/Taberm Ekstension-Template
cd Extension-Template
```

### 3. Build the Extension

To build the extension in **debug mode**, run:

```bash
./compileDebug
```

---

### 4. Find the Output

After a successful build, the extension package will be created here:

```
output/YourExtensionName.zip
```

This ZIP file is what you load into **Xed-Editor** as a extension.

This includes guides, API references, examples, and best practices for developing your extensions.
