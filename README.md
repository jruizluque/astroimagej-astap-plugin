# ASTAP Plate Solver for AstroImageJ

An AstroImageJ plugin that solves FITS images with ASTAP and writes the WCS astrometric solution to the original file's header.

## Features

- **Solve image(s)** lets you select one or more FITS files and solves them without opening the image data in AstroImageJ.
- **Solve image sequence** lets you select a directory and solves all its FITS images without creating or displaying a stack.
- **Advanced Settings** launches the ASTAP graphical application with `-debug`, following the mechanism used by CCDCiel.
- Configure the per-image timeout (60 seconds by default), ASTAP program folder/solver executable, maximum search radius (30 degrees), and downsample (0). The selected image-solving executable is shown in the plugin window.
- Settings persist between sessions.
- ASTAP is launched directly without a shell and is stopped if it exceeds the timeout.
- Solving updates the original FITS headers without opening the images, reducing memory use. If ASTAP cannot solve a file, that failure is reported while the remaining files continue processing.
- ASTAP's auxiliary `.wcs` and `.ini` files are written to a temporary directory and removed afterward, so they are not mixed with the images or mistaken for FITS files by AstroImageJ.

The file picker supports `.fits`, `.fit`, and `.fts`. ASTAP also supports other formats, but with `-update` it creates a new FITS file for non-FITS input. This plugin is limited to FITS files so the solution is written to the header of the original file.

## Requirements

- AstroImageJ
- `astap_cli` or `astap_cli.exe` installed with a compatible star database.
- The ASTAP graphical application (`astap` or `astap.exe`) is needed only for **Advanced Settings**.
- Tested with AstroImageJ v6.1.1.00 on Ubuntu 26.04 LTS and Windows 11.

## Build

```sh
mvn test package
```

You can also download the pre-built JAR from the [Releases](https://github.com/jruizluque/astroimagej-astap-plugin/releases) page.

The JAR is generated at `target/astroimagej_astap_plugin.jar`. Copy it to AstroImageJ's `plugins` folder and restart the application. The command appears directly under **Plugins > ASTAP Plate Solver**.

> [!IMPORTANT]
> Before updating the plugin, remove the previous version of the JAR from AstroImageJ's `plugins` directory, then copy the new JAR into the same directory.

In the plugin window, click **Browse for solver executable...** to select `astap_cli`; the **Program folder** field is set to its containing folder. Each image is solved with:

```text
astap_cli -f <image> -r <radius-in-degrees> -z <downsample> -update -o <temporary-base-path>
```

**Advanced Settings** always launches the graphical `astap` application. `-update` makes ASTAP write the solution to the input FITS header. `-o` redirects auxiliary output files to a temporary directory so AstroImageJ does not mistake them for images. See the [official ASTAP command-line documentation](https://www.hnsky.org/astap.htm#astap_command_line) for the available options.
