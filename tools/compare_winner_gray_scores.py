#!/usr/bin/env python3
"""
Compara, sobre el MISMO gray RAW del winner, tres preprocesados y los dos
pipelines Python usados como referencia en DNPxIA.

Variantes de entrada:
  A_RAW              : gray sin tocar.
  B_TOP_BAND_NORM    : la franja superior SOLO mide la referencia fotométrica.
  C_TOP_PATCHES_NORM : dos parches superiores laterales SOLO miden la referencia.

Importante:
- Nunca se pinta un parche dentro de la imagen.
- Nunca se redimensiona.
- La normalización aplica una ganancia GLOBAL calculada desde la referencia.
- Se ejecutan ambos caminos:
    DIRECT  = |Sobel|/2 + Canny 60/150.
    MARCO   = Gaussian sigma=2 + Sobel normalizado + Canny relativo.

Uso:
  python tools/compare_winner_gray_scores.py BURST_WINNER_OD_GRAY_....png
  python tools/compare_winner_gray_scores.py BURST_WINNER_OD_GRAY_....png BURST_WINNER_OI_GRAY_....png

Salida:
  <carpeta_input>/score_compare/<stem>/
"""

from __future__ import annotations

import argparse
from pathlib import Path
from typing import Dict, Tuple

import cv2
import numpy as np


TARGET_GRAY = 180.0
GAIN_MIN = 0.65
GAIN_MAX = 1.65
LOW_GRAD_PERCENTILE = 60.0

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


def robust_reference_level(region: np.ndarray) -> float:
    """Mediana de píxeles tranquilos: evita que aro/pelo/reflejo dominen la referencia."""
    if region.size == 0:
        return 128.0

    f = region.astype(np.float32)
    gx = cv2.Sobel(f, cv2.CV_32F, 1, 0, ksize=3)
    gy = cv2.Sobel(f, cv2.CV_32F, 0, 1, ksize=3)
    mag = np.hypot(gx, gy)

    grad_limit = np.percentile(mag, LOW_GRAD_PERCENTILE)
    low_grad = mag <= grad_limit

    # También descartamos extremos fotométricos para no tomar negro profundo
    # ni reflejos saturados como referencia.
    lo = np.percentile(f, 5.0)
    hi = np.percentile(f, 95.0)
    valid = low_grad & (f >= lo) & (f <= hi)

    values = f[valid]
    if values.size < max(32, region.size // 100):
        values = f.reshape(-1)

    return float(np.median(values))


def apply_global_gain(gray: np.ndarray, ref_level: float) -> Tuple[np.ndarray, float]:
    gain = TARGET_GRAY / max(ref_level, 1.0)
    gain = float(np.clip(gain, GAIN_MIN, GAIN_MAX))
    out = np.clip(gray.astype(np.float32) * gain, 0, 255).astype(np.uint8)
    return out, gain


def variant_raw(gray: np.ndarray) -> Tuple[np.ndarray, Dict[str, float]]:
    return gray.copy(), {"ref": float(np.median(gray)), "gain": 1.0}


def variant_top_band(gray: np.ndarray) -> Tuple[np.ndarray, Dict[str, float]]:
    h, w = gray.shape
    y1 = max(8, int(round(h * 0.12)))
    region = gray[:y1, :]
    ref = robust_reference_level(region)
    out, gain = apply_global_gain(gray, ref)
    return out, {"ref": ref, "gain": gain, "y1": float(y1), "w": float(w)}


def variant_top_patches(gray: np.ndarray) -> Tuple[np.ndarray, Dict[str, float]]:
    h, w = gray.shape
    y1 = max(8, int(round(h * 0.14)))

    margin = int(round(w * 0.04))
    patch_w = max(12, int(round(w * 0.22)))

    lx0 = min(max(0, margin), max(0, w - 1))
    lx1 = min(w, lx0 + patch_w)

    rx1 = max(1, w - margin)
    rx0 = max(0, rx1 - patch_w)

    left = gray[:y1, lx0:lx1]
    right = gray[:y1, rx0:rx1]

    ref_left = robust_reference_level(left)
    ref_right = robust_reference_level(right)

    # Mediana de ambos parches: si uno cae sobre pelo/reflejo, el otro ayuda.
    ref = float(np.median([ref_left, ref_right]))
    out, gain = apply_global_gain(gray, ref)

    return out, {
        "ref": ref,
        "gain": gain,
        "left_ref": ref_left,
        "right_ref": ref_right,
        "y1": float(y1),
        "patch_w": float(patch_w),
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
        "B_TOP_BAND_NORM": variant_top_band(gray),
        "C_TOP_PATCHES_NORM": variant_top_patches(gray),
    }

    out_dir = path.parent / "score_compare" / path.stem
    out_dir.mkdir(parents=True, exist_ok=True)

    report_lines = [
        f"input={path}",
        f"shape={gray.shape[1]}x{gray.shape[0]}",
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

        direct_edge_nz = int(np.count_nonzero(direct["EDGE"]))
        marco_edge_nz = int(np.count_nonzero(marco["EDGE"]))

        report_lines.append(
            f"{name}: "
            + " ".join(f"{k}={v:.4f}" for k, v in meta.items())
            + f" directEdgeNZ={direct_edge_nz}"
            + f" marcoEdgeNZ={marco_edge_nz}"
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
