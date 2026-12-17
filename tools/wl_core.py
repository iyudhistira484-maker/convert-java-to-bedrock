"""
Weapons Legends - Java resource pack -> Bedrock converter (core library).

Reads an unpacked Java (ItemsAdder / ModelEngine / MMOItems style) resource pack
and indexes:  item models, overlay priority, ItemsAdder sprite atlas (ia:N ids),
texture files, sound files.
"""
from __future__ import annotations

import glob
import json
import os
import re

# ----------------------------------------------------------------------------- helpers

def read_json(path):
    try:
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return None


class JavaPack:
    def __init__(self, root):
        self.root = os.path.abspath(root)
        self.model_files = {}        # "ns:path" -> abs file  (already merged by priority)
        self.texture_files = {}      # "ns:path" -> abs file
        self.ia_atlas = {}           # "ia:N" -> "ns:path" (texture, not including textures/ prefix)
        self.sound_files = {}        # "ns:path" -> abs file (ogg, without .ogg)
        self._model_cache = {}
        self._scan()

    # -- scan ---------------------------------------------------------------
    def _layer_dirs(self):
        """Return asset roots in increasing priority order."""
        dirs = [os.path.join(self.root, "assets")]
        overlays = []
        mcmeta = read_json(os.path.join(self.root, "pack.mcmeta")) or {}
        entries = (mcmeta.get("overlays") or {}).get("entries") or []
        for e in entries:
            d = e.get("directory")
            if not d:
                continue
            key = e.get("min_format", e.get("formats", [0])[0] if isinstance(e.get("formats"), list) else 0)
            overlays.append((key, os.path.join(self.root, d, "assets")))
        overlays.sort(key=lambda t: t[0])
        for _, d in overlays:
            if os.path.isdir(d):
                dirs.append(d)
        return dirs

    def _scan(self):
        for assets in self._layer_dirs():
            for f in glob.glob(os.path.join(assets, "*", "textures", "**", "*.png"), recursive=True):
                rel = os.path.relpath(f, assets)
                ns, rest = rel.split(os.sep, 1)
                path = rest[len("textures/"):-len(".png")].replace(os.sep, "/")
                self.texture_files[f"{ns}:{path}"] = f
            for f in glob.glob(os.path.join(assets, "*", "models", "**", "*.json"), recursive=True):
                rel = os.path.relpath(f, assets)
                ns, rest = rel.split(os.sep, 1)
                path = rest[len("models/"):-len(".json")].replace(os.sep, "/")
                self.model_files[f"{ns}:{path}"] = f
            for f in glob.glob(os.path.join(assets, "*", "sounds", "**", "*.ogg"), recursive=True):
                rel = os.path.relpath(f, assets)
                ns, rest = rel.split(os.sep, 1)
                path = rest[len("sounds/"):-len(".ogg")].replace(os.sep, "/")
                self.sound_files[f"{ns}:{path}"] = f
            for f in glob.glob(os.path.join(assets, "minecraft", "atlases", "*.json")):
                d = read_json(f) or {}
                for s in d.get("sources", []):
                    sp, res = s.get("sprite"), s.get("resource")
                    if sp and res and sp.startswith("ia:"):
                        self.ia_atlas[sp] = res

    # -- models -------------------------------------------------------------
    def model(self, key):
        """Load a model json by resource location (namespace optional -> minecraft)."""
        if not key or not isinstance(key, str):
            return None
        if key.startswith("#"):
            return None
        if ":" not in key:
            key = "minecraft:" + key
        if key in self._model_cache:
            return self._model_cache[key]
        path = self.model_files.get(key)
        d = read_json(path) if path else None
        self._model_cache[key] = d
        return d

    def chain(self, key, depth=0):
        """Return (textures, display, gui_light) merged along the parent chain (child wins)."""
        if depth > 8:
            return {}, {}, "side"
        d = self.model(key)
        if d is None:
            # vanilla parents we do not ship: emulate the important defaults
            base = (key or "").split(":")[-1]
            if base.startswith("item/handheld"):
                return {}, {"gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                            "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
                            "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4.0, 0.5], "scale": [0.85, 0.85, 0.85]}}, "side"
            if base.startswith("item/generated"):
                return {}, {"gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}, "side"
            return {}, {}, "side"
        textures = {}
        display = {}
        gui_light = d.get("gui_light")
        if "textures" in d:
            textures.update({k: v for k, v in d["textures"].items() if isinstance(v, str)})
        if "display" in d:
            display.update(d["display"])
        parent = d.get("parent")
        if parent:
            pt, pd, pg = self.chain(parent, depth + 1)
            for k, v in pt.items():
                textures.setdefault(k, v)
            for k, v in pd.items():
                display.setdefault(k, v)
            if gui_light is None:
                gui_light = pg
        return textures, display, gui_light or "side"

    def elements(self, key, depth=0):
        d = self.model(key)
        if d is None or depth > 8:
            return [], None
        if "elements" in d:
            return d["elements"], d.get("texture_size")
        parent = d.get("parent")
        if parent:
            return self.elements(parent, depth + 1)
        return [], None

    # -- textures -----------------------------------------------------------
    def texture_path(self, ref, textures):
        """Resolve a model texture reference to an absolute png path (or None)."""
        seen = set()
        while isinstance(ref, str) and ref.startswith("#") and ref not in seen:
            seen.add(ref)
            ref = textures.get(ref[1:])
        if not isinstance(ref, str):
            return None
        if ref in self.ia_atlas:
            ref = self.ia_atlas[ref]
        if ref.startswith("ia:") and not re.match(r"^[a-z0-9_.\-]+:", ref.split("_")[0]):
            pass
        key = ref if ":" in ref else "minecraft:" + ref
        f = self.texture_files.get(key)
        if f is None and ":" in ref:
            # ItemsAdder sometimes omits the duplicate folder name
            ns, path = ref.split(":", 1)
            alt = f"{ns}:{ns}/{path}" if "/" in path else None
            if alt:
                f = self.texture_files.get(alt)
        return f
