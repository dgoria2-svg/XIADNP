# ManualFilFit3250

Simple Windows desktop tool to manually transform a FIL polyline over an
`ARCFIL_GRAY_FIT` debug image. It is not a box annotation tool: it moves,
rotates, and scales the full FIL shape in ROI-local image pixels.

## Install

Use Python 3 and install Pillow:

```powershell
python -m pip install Pillow
```

Tkinter is included with the standard Windows Python installer.

## Run

From the repository root:

```powershell
python tools\ManualFilFit3250\manual_filfit_3250.py
```

## Workflow

1. Open a PNG/JPG debug image with `Open Image` or `Ctrl+O`.
2. Load FIL points with `Load FIL JSON` or `Ctrl+L`, or extract the red fit
   already rasterized in the debug PNG with `Extract Red Fit` / `Ctrl+R`.
   Red extraction keeps all relevant red components, so disconnected top/bottom
   pieces of the rasterized fit move together as one FIL.
   The debug PNG is only the background; it does not contain editable FIL
   coordinates by itself until the red trace is extracted.
3. Paste JSON in this format:

```json
{
  "points": [
    {"x": 120.0, "y": 80.0},
    {"x": 130.0, "y": 82.0}
  ]
}
```

The loader also accepts:

```json
{"pointsRoiLocal": [{"x": 120.0, "y": 80.0}]}
```

or a direct list:

```json
[{"x": 120.0, "y": 80.0}]
```

4. Move, rotate, or scale the FIL over the image.
5. Copy JSON with `Copy JSON` or `C`.
6. Export JSON with `Export JSON` or `Ctrl+S`.

## Shortcuts

- `Ctrl+O`: open image
- `Ctrl+L`: load/paste FIL JSON
- `Ctrl+R`: extract red fit from current image
- `Ctrl+S`: export JSON
- `C`: copy JSON
- `F`: reset transform
- Arrow keys: move 1 px
- Shift + arrow keys: move 10 px
- `A` / `D`: rotate in small steps
- `+` / `-`: scale in small steps

## Output

The exported JSON contains ROI-local coordinates in original image pixels:

```json
{
  "tool": "ManualFilFit3250",
  "imageName": "ARCFIL3250_OD_GRAY_FIT.png",
  "eye": "OD",
  "transformRoiLocal": {
    "dx": 0.0,
    "dy": 0.0,
    "rotDeg": 0.0,
    "scale": 1.0
  },
  "fitBoxRoiLocal": {
    "left": 0.0,
    "top": 0.0,
    "right": 0.0,
    "bottom": 0.0,
    "width": 0.0,
    "height": 0.0,
    "centerX": 0.0,
    "centerY": 0.0
  },
  "pointsRoiLocal": [
    {"x": 0.0, "y": 0.0}
  ]
}
```
