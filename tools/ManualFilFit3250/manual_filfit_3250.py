#!/usr/bin/env python3
"""Manual FIL transform tool for ARCFIL_GRAY_FIT debug images.

The canvas works in ROI-local image pixels. The displayed image is kept at
1:1 scale, and scrollbars are used when the image is larger than the window.
"""

from __future__ import annotations

import json
import math
import os
import tkinter as tk
from collections import deque
from dataclasses import dataclass
from tkinter import filedialog, messagebox, ttk
from typing import Any

from PIL import Image, ImageTk


APP_NAME_3250 = "ManualFilFit3250"
ROT_STEP_DEG_3250 = 0.25
SCALE_STEP_3250 = 0.005


@dataclass
class Point3250:
    x: float
    y: float


@dataclass
class Transform3250:
    dx: float = 0.0
    dy: float = 0.0
    rot_deg: float = 0.0
    scale: float = 1.0


class ManualFilFitApp3250:
    def __init__(self, root: tk.Tk) -> None:
        self.root = root
        self.root.title(APP_NAME_3250)
        self.image_path: str | None = None
        self.image_name = ""
        self.eye_var = tk.StringVar(value="")
        self.image_pil: Image.Image | None = None
        self.image_tk: ImageTk.PhotoImage | None = None
        self.image_item: int | None = None
        self.points: list[Point3250] = []
        self.transform = Transform3250()
        self.drag_start: tuple[float, float] | None = None
        self.drag_transform = Transform3250()

        self._build_ui()
        self._bind_keys()
        self._update_status()

    def _build_ui(self) -> None:
        self.root.geometry("1100x760")

        toolbar = ttk.Frame(self.root, padding=6)
        toolbar.pack(side=tk.TOP, fill=tk.X)

        ttk.Button(toolbar, text="Open Image", command=self.open_image).pack(side=tk.LEFT, padx=(0, 6))
        ttk.Button(toolbar, text="Load FIL JSON", command=self.open_points_dialog).pack(side=tk.LEFT, padx=(0, 6))
        ttk.Button(toolbar, text="Extract Red Fit", command=self.extract_red_fit).pack(side=tk.LEFT, padx=(0, 6))
        ttk.Button(toolbar, text="Copy JSON", command=self.copy_json).pack(side=tk.LEFT, padx=(0, 6))
        ttk.Button(toolbar, text="Export JSON", command=self.export_json).pack(side=tk.LEFT, padx=(0, 12))
        ttk.Button(toolbar, text="Reset", command=self.reset_transform).pack(side=tk.LEFT, padx=(0, 12))

        ttk.Label(toolbar, text="Eye").pack(side=tk.LEFT)
        ttk.Entry(toolbar, textvariable=self.eye_var, width=5).pack(side=tk.LEFT, padx=(4, 12))

        self.status_var = tk.StringVar(value="")
        ttk.Label(toolbar, textvariable=self.status_var, anchor=tk.W).pack(side=tk.LEFT, fill=tk.X, expand=True)

        canvas_frame = ttk.Frame(self.root)
        canvas_frame.pack(side=tk.TOP, fill=tk.BOTH, expand=True)

        self.canvas = tk.Canvas(canvas_frame, bg="#202020", highlightthickness=0)
        xbar = ttk.Scrollbar(canvas_frame, orient=tk.HORIZONTAL, command=self.canvas.xview)
        ybar = ttk.Scrollbar(canvas_frame, orient=tk.VERTICAL, command=self.canvas.yview)
        self.canvas.configure(xscrollcommand=xbar.set, yscrollcommand=ybar.set)

        self.canvas.grid(row=0, column=0, sticky="nsew")
        ybar.grid(row=0, column=1, sticky="ns")
        xbar.grid(row=1, column=0, sticky="ew")
        canvas_frame.rowconfigure(0, weight=1)
        canvas_frame.columnconfigure(0, weight=1)

        self.canvas.bind("<ButtonPress-1>", self._on_mouse_down)
        self.canvas.bind("<B1-Motion>", self._on_mouse_drag)
        self.canvas.bind("<ButtonRelease-1>", self._on_mouse_up)

    def _bind_keys(self) -> None:
        self.root.bind_all("<Control-o>", lambda _event: self.open_image())
        self.root.bind_all("<Control-l>", lambda _event: self.open_points_dialog())
        self.root.bind_all("<Control-r>", lambda _event: self.extract_red_fit())
        self.root.bind_all("<Control-s>", lambda _event: self.export_json())
        self.root.bind_all("c", lambda _event: self.copy_json())
        self.root.bind_all("C", lambda _event: self.copy_json())
        self.root.bind_all("f", lambda _event: self.reset_transform())
        self.root.bind_all("F", lambda _event: self.reset_transform())

        self.root.bind_all("<Left>", lambda _event: self.nudge(-1, 0))
        self.root.bind_all("<Right>", lambda _event: self.nudge(1, 0))
        self.root.bind_all("<Up>", lambda _event: self.nudge(0, -1))
        self.root.bind_all("<Down>", lambda _event: self.nudge(0, 1))
        self.root.bind_all("<Shift-Left>", lambda _event: self.nudge(-10, 0))
        self.root.bind_all("<Shift-Right>", lambda _event: self.nudge(10, 0))
        self.root.bind_all("<Shift-Up>", lambda _event: self.nudge(0, -10))
        self.root.bind_all("<Shift-Down>", lambda _event: self.nudge(0, 10))

        self.root.bind_all("a", lambda _event: self.rotate(-ROT_STEP_DEG_3250))
        self.root.bind_all("A", lambda _event: self.rotate(-ROT_STEP_DEG_3250))
        self.root.bind_all("d", lambda _event: self.rotate(ROT_STEP_DEG_3250))
        self.root.bind_all("D", lambda _event: self.rotate(ROT_STEP_DEG_3250))
        self.root.bind_all("<plus>", lambda _event: self.scale_by(1.0 + SCALE_STEP_3250))
        self.root.bind_all("<KP_Add>", lambda _event: self.scale_by(1.0 + SCALE_STEP_3250))
        self.root.bind_all("<equal>", lambda _event: self.scale_by(1.0 + SCALE_STEP_3250))
        self.root.bind_all("<minus>", lambda _event: self.scale_by(1.0 - SCALE_STEP_3250))
        self.root.bind_all("<KP_Subtract>", lambda _event: self.scale_by(1.0 - SCALE_STEP_3250))

    def open_image(self) -> None:
        path = filedialog.askopenfilename(
            title="Open debug image",
            filetypes=[
                ("Images", "*.png *.jpg *.jpeg *.bmp"),
                ("PNG", "*.png"),
                ("JPEG", "*.jpg *.jpeg"),
                ("All files", "*.*"),
            ],
        )
        if not path:
            return
        try:
            img = Image.open(path).convert("RGB")
        except Exception as exc:
            messagebox.showerror(APP_NAME_3250, f"Could not open image:\n{exc}")
            return

        self.image_path = path
        self.image_name = os.path.basename(path)
        self.image_pil = img
        self.image_tk = ImageTk.PhotoImage(img)
        self.canvas.delete("all")
        self.image_item = self.canvas.create_image(0, 0, anchor=tk.NW, image=self.image_tk)
        self.canvas.configure(scrollregion=(0, 0, img.width, img.height))
        self.eye_var.set(self._infer_eye_from_name(self.image_name))
        self.redraw()

    def extract_red_fit(self) -> None:
        if self.image_pil is None:
            messagebox.showwarning(APP_NAME_3250, "Open an image first.")
            return
        pixels = self.image_pil.load()
        w, h = self.image_pil.size
        red_mask = bytearray(w * h)
        for y in range(h):
            for x in range(w):
                r, g, b = pixels[x, y]
                if r >= 150 and g <= 110 and b <= 110 and r > g * 1.45 and r > b * 1.45:
                    red_mask[y * w + x] = 1

        components = self._red_components(red_mask, w, h)
        if not components:
            messagebox.showerror(APP_NAME_3250, "Could not find a red FIL/Fit trace in the image.")
            return
        largest = max(len(comp) for comp in components)
        min_component_size = max(8, int(largest * 0.06))
        component: list[tuple[int, int]] = []
        for comp in components:
            if len(comp) >= min_component_size:
                component.extend(comp)
        if len(component) < 8:
            messagebox.showerror(APP_NAME_3250, "Could not find enough red FIL/Fit pixels in the image.")
            return

        cx = sum(x for x, _y in component) / len(component)
        cy = sum(y for _x, y in component) / len(component)
        ordered = sorted(
            component,
            key=lambda p: math.atan2(p[1] - cy, p[0] - cx),
        )
        max_points = 700
        step = max(1, len(ordered) // max_points)
        self.points = [Point3250(float(x), float(y)) for x, y in ordered[::step]]
        self.reset_transform(update_only=True)
        self.redraw()
        self.status_var.set(
            f"Extracted red fit: {len(self.points)} ROI-local points from "
            f"{sum(1 for comp in components if len(comp) >= min_component_size)} red components"
        )

    def open_points_dialog(self) -> None:
        dialog = tk.Toplevel(self.root)
        dialog.title("Load FIL JSON")
        dialog.geometry("720x460")
        dialog.transient(self.root)

        frame = ttk.Frame(dialog, padding=8)
        frame.pack(fill=tk.BOTH, expand=True)

        ttk.Label(frame, text='Paste JSON: { "points": [{"x":..., "y":...}, ...] }').pack(anchor=tk.W)
        text = tk.Text(frame, wrap=tk.NONE, height=18)
        text.pack(fill=tk.BOTH, expand=True, pady=(6, 8))

        buttons = ttk.Frame(frame)
        buttons.pack(fill=tk.X)

        def load_file() -> None:
            path = filedialog.askopenfilename(
                title="Open FIL JSON",
                filetypes=[("JSON", "*.json"), ("All files", "*.*")],
            )
            if not path:
                return
            try:
                with open(path, "r", encoding="utf-8") as f:
                    text.delete("1.0", tk.END)
                    text.insert("1.0", f.read())
            except Exception as exc:
                messagebox.showerror(APP_NAME_3250, f"Could not read JSON:\n{exc}")

        def apply_json() -> None:
            raw = text.get("1.0", tk.END).strip()
            if self.load_points_json(raw):
                dialog.destroy()

        ttk.Button(buttons, text="Open JSON File", command=load_file).pack(side=tk.LEFT, padx=(0, 6))
        ttk.Button(buttons, text="Apply", command=apply_json).pack(side=tk.RIGHT)
        ttk.Button(buttons, text="Cancel", command=dialog.destroy).pack(side=tk.RIGHT, padx=(0, 6))

    def load_points_json(self, raw: str) -> bool:
        try:
            data: Any = json.loads(raw)
            if isinstance(data, list):
                raw_points = data
            else:
                raw_points = data.get("points") or data.get("pointsRoiLocal")
            points = [
                Point3250(float(p["x"]), float(p["y"]))
                for p in raw_points
            ]
        except Exception as exc:
            messagebox.showerror(
                APP_NAME_3250,
                "Invalid FIL JSON. Expected one of:\n"
                '{ "points": [{"x":..., "y":...}, ...] }\n'
                '{ "pointsRoiLocal": [{"x":..., "y":...}, ...] }\n'
                '[{"x":..., "y":...}, ...]\n\n'
                f"{exc}",
            )
            return False
        if len(points) < 2:
            messagebox.showerror(APP_NAME_3250, "FIL JSON must contain at least 2 points.")
            return False
        self.points = points
        self.reset_transform(update_only=True)
        self.redraw()
        return True

    def reset_transform(self, update_only: bool = False) -> None:
        self.transform = Transform3250()
        if not update_only:
            self.redraw()

    def nudge(self, dx: float, dy: float) -> None:
        if not self._has_points_or_warn():
            return
        self.transform.dx += dx
        self.transform.dy += dy
        self.redraw()

    def rotate(self, delta_deg: float) -> None:
        if not self._has_points_or_warn():
            return
        self.transform.rot_deg += delta_deg
        self.redraw()

    def scale_by(self, factor: float) -> None:
        if not self._has_points_or_warn():
            return
        self.transform.scale = max(0.05, self.transform.scale * factor)
        self.redraw()

    def _on_mouse_down(self, event: tk.Event) -> None:
        if not self._has_points_or_warn(show_message=False):
            return
        self.canvas.focus_set()
        self.drag_start = (
            float(self.canvas.canvasx(event.x)),
            float(self.canvas.canvasy(event.y)),
        )
        self.drag_transform = Transform3250(
            dx=self.transform.dx,
            dy=self.transform.dy,
            rot_deg=self.transform.rot_deg,
            scale=self.transform.scale,
        )

    def _on_mouse_drag(self, event: tk.Event) -> None:
        if self.drag_start is None:
            return
        x = float(self.canvas.canvasx(event.x))
        y = float(self.canvas.canvasy(event.y))
        self.transform.dx = self.drag_transform.dx + (x - self.drag_start[0])
        self.transform.dy = self.drag_transform.dy + (y - self.drag_start[1])
        self.redraw()

    def _on_mouse_up(self, _event: tk.Event) -> None:
        self.drag_start = None

    def redraw(self) -> None:
        self.canvas.delete("overlay")
        if self.points:
            seed_coords = self._flat_coords(self.points)
            if len(seed_coords) >= 4:
                self.canvas.create_line(
                    *seed_coords,
                    fill="#00d8ff",
                    width=1,
                    dash=(5, 4),
                    tags="overlay",
                )
            transformed = self.transformed_points()
            fit_coords = self._flat_coords(transformed)
            if len(fit_coords) >= 4:
                self.canvas.create_line(
                    *fit_coords,
                    fill="#ff2020",
                    width=3,
                    tags="overlay",
                )
            box = self.fit_box(transformed)
            if box is not None:
                self.canvas.create_rectangle(
                    box["left"],
                    box["top"],
                    box["right"],
                    box["bottom"],
                    outline="#2d61ff",
                    width=2,
                    tags="overlay",
                )
                self.canvas.create_oval(
                    box["centerX"] - 3,
                    box["centerY"] - 3,
                    box["centerX"] + 3,
                    box["centerY"] + 3,
                    fill="#ffff00",
                    outline="",
                    tags="overlay",
                )
        elif self.image_pil is not None:
            self.canvas.create_text(
                24,
                24,
                anchor=tk.NW,
                text="No FIL polyline loaded. Use Ctrl+L / Load FIL JSON.",
                fill="#ff3030",
                font=("Segoe UI", 14, "bold"),
                tags="overlay",
            )
        self._update_status()

    def transformed_points(self) -> list[Point3250]:
        if not self.points:
            return []
        cx, cy = self.seed_center()
        theta = math.radians(self.transform.rot_deg)
        cos_t = math.cos(theta)
        sin_t = math.sin(theta)
        out: list[Point3250] = []
        for p in self.points:
            x = (p.x - cx) * self.transform.scale
            y = (p.y - cy) * self.transform.scale
            out.append(
                Point3250(
                    cx + x * cos_t - y * sin_t + self.transform.dx,
                    cy + x * sin_t + y * cos_t + self.transform.dy,
                )
            )
        return out

    def seed_center(self) -> tuple[float, float]:
        box = self.fit_box(self.points)
        if box is None:
            return 0.0, 0.0
        return box["centerX"], box["centerY"]

    def fit_box(self, points: list[Point3250] | None = None) -> dict[str, float] | None:
        pts = points if points is not None else self.transformed_points()
        if not pts:
            return None
        xs = [p.x for p in pts]
        ys = [p.y for p in pts]
        left = min(xs)
        top = min(ys)
        right = max(xs)
        bottom = max(ys)
        width = right - left
        height = bottom - top
        return {
            "left": left,
            "top": top,
            "right": right,
            "bottom": bottom,
            "width": width,
            "height": height,
            "centerX": left + width / 2.0,
            "centerY": top + height / 2.0,
        }

    def output_json_data(self) -> dict[str, Any]:
        points = self.transformed_points()
        box = self.fit_box(points) or {
            "left": 0.0,
            "top": 0.0,
            "right": 0.0,
            "bottom": 0.0,
            "width": 0.0,
            "height": 0.0,
            "centerX": 0.0,
            "centerY": 0.0,
        }
        return {
            "tool": APP_NAME_3250,
            "imageName": self.image_name,
            "eye": self.eye_var.get().strip(),
            "transformRoiLocal": {
                "dx": self._round(self.transform.dx),
                "dy": self._round(self.transform.dy),
                "rotDeg": self._round(self.transform.rot_deg),
                "scale": self._round(self.transform.scale, 6),
            },
            "fitBoxRoiLocal": {
                key: self._round(value)
                for key, value in box.items()
            },
            "pointsRoiLocal": [
                {"x": self._round(p.x), "y": self._round(p.y)}
                for p in points
            ],
        }

    def copy_json(self) -> None:
        raw = json.dumps(self.output_json_data(), indent=2)
        self.root.clipboard_clear()
        self.root.clipboard_append(raw)
        self.root.update_idletasks()
        self.status_var.set("JSON copied to clipboard")

    def export_json(self) -> None:
        default_name = self._default_export_name()
        path = filedialog.asksaveasfilename(
            title="Export transform JSON",
            defaultextension=".json",
            initialfile=default_name,
            filetypes=[("JSON", "*.json"), ("All files", "*.*")],
        )
        if not path:
            return
        try:
            with open(path, "w", encoding="utf-8") as f:
                json.dump(self.output_json_data(), f, indent=2)
                f.write("\n")
        except Exception as exc:
            messagebox.showerror(APP_NAME_3250, f"Could not export JSON:\n{exc}")
            return
        self.status_var.set(f"Exported {os.path.basename(path)}")

    def _update_status(self) -> None:
        box = self.fit_box()
        if box is None:
            box_text = "bbox: none"
            center_text = "center: none"
            prefix = "No FIL loaded | "
        else:
            prefix = ""
            box_text = (
                f"bbox: l={box['left']:.1f} t={box['top']:.1f} "
                f"r={box['right']:.1f} b={box['bottom']:.1f} "
                f"w={box['width']:.1f} h={box['height']:.1f}"
            )
            center_text = f"center: ({box['centerX']:.1f}, {box['centerY']:.1f})"
        self.status_var.set(
            f"{prefix}"
            f"dx={self.transform.dx:.1f} dy={self.transform.dy:.1f} "
            f"rotDeg={self.transform.rot_deg:.2f} scale={self.transform.scale:.4f} | "
            f"{box_text} | {center_text}"
        )

    def _has_points_or_warn(self, show_message: bool = True) -> bool:
        if self.points:
            return True
        self.status_var.set("No FIL loaded. Use Ctrl+L / Load FIL JSON before moving.")
        if show_message:
            self.root.bell()
        return False

    def _flat_coords(self, points: list[Point3250]) -> list[float]:
        coords: list[float] = []
        for p in points:
            coords.extend([p.x, p.y])
        return coords

    def _infer_eye_from_name(self, name: str) -> str:
        upper = name.upper()
        if "_OD_" in upper or upper.startswith("OD_") or upper.endswith("_OD.PNG"):
            return "OD"
        if "_OI_" in upper or upper.startswith("OI_") or upper.endswith("_OI.PNG"):
            return "OI"
        return self.eye_var.get().strip()

    def _red_components(self, mask: bytearray, w: int, h: int) -> list[list[tuple[int, int]]]:
        visited = bytearray(w * h)
        components: list[list[tuple[int, int]]] = []
        for start in range(w * h):
            if visited[start] or not mask[start]:
                continue
            q: deque[int] = deque([start])
            visited[start] = 1
            comp: list[tuple[int, int]] = []
            while q:
                idx = q.popleft()
                x = idx % w
                y = idx // w
                comp.append((x, y))
                for dy in (-1, 0, 1):
                    for dx in (-1, 0, 1):
                        if dx == 0 and dy == 0:
                            continue
                        nx = x + dx
                        ny = y + dy
                        if nx < 0 or ny < 0 or nx >= w or ny >= h:
                            continue
                        nidx = ny * w + nx
                        if not visited[nidx] and mask[nidx]:
                            visited[nidx] = 1
                            q.append(nidx)
            components.append(comp)
        return components

    def _default_export_name(self) -> str:
        base = os.path.splitext(self.image_name or "manual_filfit_3250")[0]
        return f"{base}_manual_filfit_3250.json"

    def _round(self, value: float, ndigits: int = 3) -> float:
        return round(float(value), ndigits)


def main() -> None:
    root = tk.Tk()
    ManualFilFitApp3250(root)
    root.mainloop()


if __name__ == "__main__":
    main()
