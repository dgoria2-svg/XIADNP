#!/usr/bin/env python3
"""
Compara el MISMO gray RAW del winner contra una variante con un parche gris
LITERAL pintado en el borde superior del ROI.

Objetivo: reproducir la idea visual de la muestra y medir qué le hace ese
parche a H/V y a los bordes, sin tocar Android todavía.

Variantes:
  A_RAW             : gray sin tocar.
  B_TOP_PATCH_182   : franja superior pintada a gris 182.

El parche ocupa el 18% superior del ROI y cubre todo el ancho.
No hay resize.

A cada variante se le aplican los dos pipelines de referencia:
  DIRECT = |Sobel|/2 + Canny 60/150.
  MARCO  = Gaussian sigma=2 + Sobel normalizado + Canny relativo.

Uso:
  python tools/compare_winner_gray_scores.py BURST_WINNER_OD_GRAY_....png
  python tools/compare_winner_gray_scores.py BURST_WINNER_OD_GRAY_....png BURST_WINNER_OI_GRAY_....png
"""

from __future__ import annotations

import argparse
from pathlib import Path
from typing import Dict, Tuple

import cv2
import numpy as np


PATCH_GRAY = 182
PATCH_HEIGHT_FRAC = 0.18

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


def variant_raw(gray: np.ndarray) -> Tuple[np.ndarray, Dict[str, float]]:
    return gray.copy(), {"patch_gray": -1.0, "patch_h": 0.0}


def variant_top_patch(gray: np.ndarray) -> Tuple[np.ndarray, Dict[str, float]]:
    out = gray.copy()
    h, w = out.shape
    patch_h = max(1, int(round(h * PATCH_HEIGHT_FRAC)))

    # Parche REAL: se pinta dentro del ROI, desde el borde superior.
    out[:patch_h, :] = PATCH_GRAY

    return out, {
        "patch_gray": float(PATCH_GRAY),
        "patch_h": float(patch_h),
        "patch_frac": float(PATCH_HEIGHT_FRAC),
        "width": float(w),
    }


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


def contact_sheet(rows):
    row_imgs = []
    for row in rows:
        target_h = max(x.shape[0] for x in row)
        padded = []
        for x in row:
            if x.shape[0] < target_h:
                p = np.zeros((target_h, x.shape[1], 3), dtype=np.uint8)
                p[:x.shape[0], :x.shape[1]] = x
                x = p
            padded.append(x)
        row_imgs.append(cv2.hconcat(padded))

    target_w = max(x.shape[1] for x in row_imgs)
    final_rows = []
    for x in row_imgs:
        if x.shape[1] < target_w:
            p = np.zeros((x.shape[0], target_w, 3), dtype=np.uint8)
            p[:, :x.shape[1]] = x
            x = p
        final_rows.append(x)

    return cv2.vconcat(final_rows)


def process_one(path: Path) -> None:
    gray = load_gray(path)

    variants = {
        "A_RAW": variant_raw(gray),
        "B_TOP_PATCH_182": variant_top_patch(gray),
    }

    out_dir = path.parent / "score_compare" / path.stem
    out_dir.mkdir(parents=True, exist_ok=True)

    report_lines = [
        f"input={path}",
        f"shape={gray.shape[1]}x{gray.shape[0]}",
        f"patchGray={PATCH_GRAY}",
        f"patchHeightFrac={PATCH_HEIGHT_FRAC:.3f}",
        "",
    ]

    sheet_rows = []

    for name, (g, meta) in variants.items():
        cv2.imwrite(str(out_dir / f"{name}_GRAY.png"), g)

        direct = direct_pipeline(g)
        marco = marco_pipeline(g)

        for key, img in direct.items():
            cv2.imwrite(str(out_dir / f"{name}_DIRECT_{key}.png"), img)

        for key, img in marco.items():
            cv2.imwrite(str(out_dir / f"{name}_MARCO_{key}.png"), img)

        report_lines.append(
            f"{name}: "
            + " ".join(f"{k}={v:.4f}" for k, v in meta.items())
            + f" directEdgeNZ={int(np.count_nonzero(direct['EDGE']))}"
            + f" marcoEdgeNZ={int(np.count_nonzero(marco['EDGE']))}"
        )

        sheet_rows.append([
            labelled(g, f"{name} GRAY"),
            labelled(direct["V"], "DIRECT V"),
            labelled(direct["H"], "DIRECT H"),
            labelled(direct["EDGE"], "DIRECT EDGE"),
            labelled(marco["V"], "MARCO V"),
            labelled(marco["H"], "MARCO H"),
            labelled(marco["EDGE"], "MARCO EDGE"),
        ])

    sheet = contact_sheet(sheet_rows)
    cv2.imwrite(str(out_dir / "COMPARE_CONTACT_SHEET.png"), sheet)

    report = "\n".join(report_lines) + "\n"
    (out_dir / "REPORT.txt").write_text(report, encoding="utf-8")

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
