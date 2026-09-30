#!/usr/bin/env python3
"""
Prueba de control para los GRAY RAW del winner.

Se agrega una banda gris de referencia de 10 px PEGADA por arriba del ROI,
sin reemplazar ningún píxel del ROI y sin dejar que participe del score.

La imagen de control queda así:

    [ banda gris 128, 10 px ]   <- referencia solamente
    [ ROI gray original      ]   <- esto es lo único que procesan Sobel/Canny

Por lo tanto la banda NO cumple ninguna otra función: no normaliza, no cambia
ganancia, no entra en Sobel y no entra en Canny.

Sobre el ROI original se ejecutan los dos pipelines de referencia:
  DIRECT = |Sobel|/2 + Canny 60/150.
  MARCO  = Gaussian sigma=2 + Sobel normalizado + Canny relativo.

Uso:
  python tools/compare_winner_gray_scores.py BURST_WINNER_OD_GRAY_....png
  python tools/compare_winner_gray_scores.py BURST_WINNER_OD_GRAY_....png BURST_WINNER_OI_GRAY_....png
"""

from __future__ import annotations

import argparse
from pathlib import Path
from typing import Dict

import cv2
import numpy as np


REFERENCE_GRAY = 128
REFERENCE_BAND_PX = 10

DIRECT_CANNY_LOW = 60
DIRECT_CANNY_HIGH = 150

MARCO_SIGMA = 2.0
MARCO_LOW_FRAC = 0.40
MARCO_HIGH_FRAC = 0.80


def load_gray(path: Path) -> np.ndarray:
    gray = cv2.imread(str(path), cv2.IMREAD_GRAYSCALE)
    if gray is None:
        raise FileNotFoundError(path)
    return gray


def attach_reference_band(gray: np.ndarray) -> np.ndarray:
    """Agrega la referencia POR ENCIMA del ROI. No pisa el ROI."""
    band = np.full(
        (REFERENCE_BAND_PX, gray.shape[1]),
        REFERENCE_GRAY,
        dtype=np.uint8,
    )
    return np.vstack([band, gray])


def roi_from_control(control: np.ndarray) -> np.ndarray:
    """Devuelve únicamente el ROI; la banda nunca participa del procesamiento."""
    return control[REFERENCE_BAND_PX:, :]


def direct_pipeline(gray: np.ndarray) -> Dict[str, np.ndarray]:
    g = gray.astype(np.float32)
    gx = cv2.Sobel(g, cv2.CV_32F, 1, 0, ksize=3)
    gy = cv2.Sobel(g, cv2.CV_32F, 0, 1, ksize=3)

    v = np.clip(np.abs(gx) / 2.0, 0, 255).astype(np.uint8)
    h = np.clip(np.abs(gy) / 2.0, 0, 255).astype(np.uint8)

    edge = cv2.Canny(
        gray,
        DIRECT_CANNY_LOW,
        DIRECT_CANNY_HIGH,
        L2gradient=True,
    )

    return {"V": v, "H": h, "EDGE": edge}


def norm255(a: np.ndarray) -> np.ndarray:
    m = float(a.max())
    if m <= 1e-6:
        return np.zeros_like(a, dtype=np.uint8)
    return np.clip(255.0 * a / m, 0, 255).astype(np.uint8)


def marco_pipeline(gray: np.ndarray) -> Dict[str, np.ndarray]:
    suave = cv2.GaussianBlur(gray, (0, 0), MARCO_SIGMA).astype(np.float32)

    gx = cv2.Sobel(suave, cv2.CV_32F, 1, 0, ksize=3)
    gy = cv2.Sobel(suave, cv2.CV_32F, 0, 1, ksize=3)

    v = norm255(np.abs(gx))
    h = norm255(np.abs(gy))

    mag = np.hypot(gx, gy)
    m = float(mag.max())

    low = MARCO_LOW_FRAC * m / 4.0
    high = MARCO_HIGH_FRAC * m / 4.0

    edge = cv2.Canny(
        np.uint8(np.clip(suave, 0, 255)),
        low,
        high,
        L2gradient=True,
    )

    return {"V": v, "H": h, "EDGE": edge}


def labelled(img: np.ndarray, title: str) -> np.ndarray:
    if img.ndim == 2:
        out = cv2.cvtColor(img, cv2.COLOR_GRAY2BGR)
    else:
        out = img.copy()

    pad = 28
    canvas = np.zeros((out.shape[0] + pad, out.shape[1], 3), dtype=np.uint8)
    canvas[pad:, :] = out
    cv2.putText(
        canvas,
        title,
        (6, 20),
        cv2.FONT_HERSHEY_SIMPLEX,
        0.50,
        (255, 255, 255),
        1,
        cv2.LINE_AA,
    )
    return canvas


def contact_sheet(images):
    target_h = max(x.shape[0] for x in images)
    padded = []
    for x in images:
        if x.shape[0] < target_h:
            p = np.zeros((target_h, x.shape[1], 3), dtype=np.uint8)
            p[:x.shape[0], :x.shape[1]] = x
            x = p
        padded.append(x)
    return cv2.hconcat(padded)


def process_one(path: Path) -> None:
    raw = load_gray(path)

    # Control visual/fotométrico: banda de 10 px por arriba del ROI.
    control = attach_reference_band(raw)

    # Procesamiento real: se recorta la banda antes de TODO operador.
    gray = roi_from_control(control)

    direct = direct_pipeline(gray)
    marco = marco_pipeline(gray)

    out_dir = path.parent / "score_compare" / path.stem
    out_dir.mkdir(parents=True, exist_ok=True)

    cv2.imwrite(str(out_dir / "CONTROL_GRAY_WITH_10PX_REFERENCE.png"), control)
    cv2.imwrite(str(out_dir / "ROI_GRAY_PROCESSED.png"), gray)

    for key, img in direct.items():
        cv2.imwrite(str(out_dir / f"DIRECT_{key}.png"), img)

    for key, img in marco.items():
        cv2.imwrite(str(out_dir / f"MARCO_{key}.png"), img)

    # Verificación explícita de que el control no alteró el ROI.
    roi_diff = cv2.absdiff(raw, gray)
    roi_diff_nz = int(np.count_nonzero(roi_diff))
    roi_diff_max = int(roi_diff.max()) if roi_diff.size else 0

    report = (
        f"input={path}\n"
        f"roiShape={raw.shape[1]}x{raw.shape[0]}\n"
        f"referenceGray={REFERENCE_GRAY}\n"
        f"referenceBandPx={REFERENCE_BAND_PX}\n"
        f"controlShape={control.shape[1]}x{control.shape[0]}\n"
        f"roiDiffNZ={roi_diff_nz}\n"
        f"roiDiffMax={roi_diff_max}\n"
        f"directEdgeNZ={int(np.count_nonzero(direct['EDGE']))}\n"
        f"marcoEdgeNZ={int(np.count_nonzero(marco['EDGE']))}\n"
    )

    (out_dir / "REPORT.txt").write_text(report, encoding="utf-8")

    sheet = contact_sheet([
        labelled(control, "CONTROL + REF 10px (128)"),
        labelled(gray, "ROI PROCESSED"),
        labelled(direct["V"], "DIRECT V"),
        labelled(direct["H"], "DIRECT H"),
        labelled(direct["EDGE"], "DIRECT EDGE"),
        labelled(marco["V"], "MARCO V"),
        labelled(marco["H"], "MARCO H"),
        labelled(marco["EDGE"], "MARCO EDGE"),
    ])
    cv2.imwrite(str(out_dir / "COMPARE_CONTACT_SHEET.png"), sheet)

    print(report, end="")
    print(f"salida={out_dir}")
    print(f"contact_sheet={out_dir / 'COMPARE_CONTACT_SHEET.png'}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("images", nargs="+", type=Path)
    args = parser.parse_args()

    for image in args.images:
        process_one(image)


if __name__ == "__main__":
    main()
