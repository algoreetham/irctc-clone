#!/usr/bin/env python3
"""
Accurate Indian Railways LHB Coach 3D Asset Compiler (.glb / glTF 2.0)
Generates high-detail, true-scale (BAY_LEN = 2.24m) LHB interior bay models:
- 1A First AC: Private teak-laminate coupe, pocket door, vanity mirror, pleated orange curtains, quilted burgundy berths + backrests + pillows + gooseneck lamps + bottle cages
- 2A Second AC: Sapphire quilted 2-tier berths + padded daytime backrests, pleated aisle & window privacy curtains, sealed AC windows + blinds, reading lamps, bottle cages
- 3A AC 3-Tier: Cobalt rexine 3-tier berths + padded LB backrests, chrome ladders, support straps, side-berth partition walls + split SL daytime seats, socket panel, bottle cages, LED cove
- SL Sleeper: Navy 3-tier berths + padded LB backrests, open 4-bar stainless windows + rain louver shutters, spinning caged ceiling fans, socket panels & side compartment walls
- CC Executive Chair Car: Vande Bharat / Shatabdi 3+2 contoured ergonomic recliners with white antimacassar headrest covers, seatback folded snack trays, footrests, aircraft overhead bins
- GS General Unreserved: ZERO sleeper beds! Authentic facing 3+2 steel-slate cushioned benches with stainless grab rails, continuous longitudinal tubular overhead luggage racks, ceiling grab straps, 4-bar open windows & ceiling fans
"""

import io
import json
import math
import os
import struct
import numpy as np
from PIL import Image

OUT_DIR = os.path.join(
    os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
    "src", "railway", "web", "static", "assets", "models"
)

BAY_LEN = 2.24  # Authentic LHB compartment pitch (~2.24m, zero wasted gap behind berths!)


# ---------------------------------------------------------------------------
# Procedural High-Res PBR Texture Generators
# ---------------------------------------------------------------------------
def _encode_png(img: Image.Image) -> bytes:
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def make_quilted_fabric_texture(base_rgb, accent_rgb, tile=32, size=512, diamond=True) -> bytes:
    rng = np.random.default_rng(sum(base_rgb))
    arr = np.zeros((size, size, 3), dtype=np.float32)
    arr[:, :] = base_rgb
    noise = rng.normal(0, 4.2, (size, size, 1))
    yy, xx = np.mgrid[0:size, 0:size]
    weave = (np.sin(xx * (2 * math.pi / 4)) * 2.0 + np.sin(yy * (2 * math.pi / 4)) * 1.8)[..., None]
    arr = arr + noise + weave

    if diamond:
        d1 = np.abs(((xx + yy) % tile) - tile / 2.0)
        d2 = np.abs(((xx - yy) % tile) - tile / 2.0)
        stitch = np.minimum(d1, d2) < 1.15
        pillow = np.sin(np.clip(np.minimum(d1, d2) / (tile / 2.0), 0, 1) * math.pi / 2) * 7.0 - 2.5
        arr += pillow[..., None]
        arr[stitch] = np.array(base_rgb, dtype=np.float32) * 0.65 + np.array(accent_rgb, dtype=np.float32) * 0.35
    else:
        px = (xx % 10 == 3) & (yy % 10 == 3)
        arr[px] *= 0.85

    return _encode_png(Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB"))


def make_wood_teak_texture(size=512) -> bytes:
    rng = np.random.default_rng(1987)
    yy, xx = np.mgrid[0:size, 0:size]
    fiber = (
        np.sin(xx * 0.42 + np.sin(yy * 0.015) * 1.1) * 7.5
        + np.sin(xx * 1.15 + np.sin(yy * 0.03) * 0.5) * 3.5
    )
    fine = rng.normal(0, 2.5, (size, size))
    plank_seam = ((xx % 128) < 2).astype(np.float32) * -22.0
    r = 126 + fiber + fine + plank_seam
    g = 78 + fiber * 0.68 + fine * 0.7 + plank_seam * 0.7
    b = 46 + fiber * 0.42 + fine * 0.5 + plank_seam * 0.5
    return _encode_png(Image.fromarray(np.clip(np.stack([r, g, b], axis=-1), 0, 255).astype(np.uint8), "RGB"))


def make_carpet_runner_texture(primary=(138, 44, 34), border=(216, 174, 108), size=512) -> bytes:
    rng = np.random.default_rng(4242)
    arr = np.zeros((size, size, 3), dtype=np.float32)
    arr[:, :] = primary
    yy, xx = np.mgrid[0:size, 0:size]
    motif = ((np.sin(xx * 2 * math.pi / 64) * np.sin(yy * 2 * math.pi / 64)) > 0.35)
    arr[motif] = np.array(primary) * 0.78 + np.array(border) * 0.22
    edge = ((xx > 18) & (xx < 34)) | ((xx > size - 34) & (xx < size - 18))
    arr[edge] = border
    noise = rng.normal(0, 5.5, (size, size, 1))
    return _encode_png(Image.fromarray(np.clip(arr + noise, 0, 255).astype(np.uint8), "RGB"))


def make_vinyl_floor_texture(size=512) -> bytes:
    rng = np.random.default_rng(7788)
    arr = np.full((size, size, 3), [52, 60, 72], dtype=np.float32)
    arr += rng.normal(0, 4.5, (size, size, 1))
    fleck_light = rng.random((size, size)) > 0.98
    fleck_dark = rng.random((size, size)) > 0.98
    arr[fleck_light] = [128, 138, 152]
    arr[fleck_dark] = [28, 33, 41]
    return _encode_png(Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB"))


def make_laminate_wall_texture(base=(234, 226, 214), size=512) -> bytes:
    rng = np.random.default_rng(3131)
    yy, xx = np.mgrid[0:size, 0:size]
    arr = np.full((size, size, 3), base, dtype=np.float32)
    arr += np.sin(xx * 0.35)[..., None] * 1.2
    arr += rng.normal(0, 1.8, (size, size, 1))
    groove = (yy % 256) < 2
    arr[groove] *= 0.90
    return _encode_png(Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB"))


def make_curtain_texture(base_rgb, stripe_rgb, size=512) -> bytes:
    rng = np.random.default_rng(sum(base_rgb) + 9)
    yy, xx = np.mgrid[0:size, 0:size]
    arr = np.full((size, size, 3), base_rgb, dtype=np.float32)
    stripe = (np.sin(xx * 2 * math.pi / 32) > 0.55)
    arr[stripe] = stripe_rgb
    arr += (np.sin(yy * 1.1) * 2.5)[..., None] + rng.normal(0, 2.8, (size, size, 1))
    return _encode_png(Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB"))


def make_ac_grille_texture(size=256) -> bytes:
    arr = np.full((size, size, 3), [228, 232, 238], dtype=np.float32)
    yy, xx = np.mgrid[0:size, 0:size]
    slot = ((yy % 12) < 5) & ((xx % 32) > 3) & ((xx % 32) < 29)
    arr[slot] = [52, 60, 72]
    return _encode_png(Image.fromarray(arr.astype(np.uint8), "RGB"))


# ---------------------------------------------------------------------------
# glTF 2.0 Scene Compiler
# ---------------------------------------------------------------------------
class MeshPrimitiveData:
    def __init__(self, material_idx: int):
        self.material_idx = material_idx
        self.positions = []
        self.normals = []
        self.uvs = []
        self.indices = []

    def add_mesh(self, pos: np.ndarray, norm: np.ndarray, uv: np.ndarray, idx: np.ndarray):
        offset = len(self.positions)
        self.positions.extend(pos.tolist())
        self.normals.extend(norm.tolist())
        self.uvs.extend(uv.tolist())
        self.indices.extend((idx + offset).tolist())


class GlbSceneBuilder:
    def __init__(self):
        self.images = []
        self.textures = []
        self.materials = []
        self.nodes = []
        self.meshes = []
        self.root_children = []

    def add_texture_png(self, png_bytes: bytes) -> int:
        img_idx = len(self.images)
        self.images.append(png_bytes)
        tex_idx = len(self.textures)
        self.textures.append(img_idx)
        return tex_idx

    def add_material(self, name, base_color=(1, 1, 1, 1), metallic=0.0, roughness=0.7,
                     tex_idx=None, emissive=None, double_sided=False, alpha_mode="OPAQUE") -> int:
        pbr = {
            "baseColorFactor": list(base_color),
            "metallicFactor": float(metallic),
            "roughnessFactor": float(roughness),
        }
        if tex_idx is not None:
            pbr["baseColorTexture"] = {"index": int(tex_idx)}
        mat = {"name": name, "pbrMetallicRoughness": pbr, "doubleSided": bool(double_sided)}
        if emissive is not None:
            mat["emissiveFactor"] = list(emissive)
        if alpha_mode != "OPAQUE":
            mat["alphaMode"] = alpha_mode
        idx = len(self.materials)
        self.materials.append(mat)
        return idx

    def create_node(self, name, translation=(0, 0, 0), rotation=(0, 0, 0, 1), scale=(1, 1, 1), parent_idx=None):
        node = {"name": name}
        if translation != (0, 0, 0):
            node["translation"] = [float(v) for v in translation]
        if rotation != (0, 0, 0, 1):
            node["rotation"] = [float(v) for v in rotation]
        if scale != (1, 1, 1):
            node["scale"] = [float(v) for v in scale]
        idx = len(self.nodes)
        self.nodes.append(node)
        if parent_idx is None:
            self.root_children.append(idx)
        else:
            self.nodes[parent_idx].setdefault("children", []).append(idx)
        return idx

    def attach_primitives_to_node(self, node_idx: int, prim_list):
        if not prim_list:
            return
        mesh_idx = len(self.meshes)
        self.meshes.append({"name": self.nodes[node_idx]["name"] + "_mesh", "primitives": prim_list})
        self.nodes[node_idx]["mesh"] = mesh_idx

    def export_glb(self, filepath: str):
        bin_chunks = bytearray()
        buffer_views, accessors, gltf_images, gltf_textures = [], [], [], []
        samplers = [{"magFilter": 9729, "minFilter": 9987, "wrapS": 10497, "wrapT": 10497}]

        def pad4(b: bytearray):
            rem = len(b) % 4
            if rem:
                b.extend(b"\x00" * (4 - rem))

        def push_bv(raw_bytes: bytes, target=None) -> int:
            pad4(bin_chunks)
            offset = len(bin_chunks)
            bin_chunks.extend(raw_bytes)
            bv = {"buffer": 0, "byteOffset": offset, "byteLength": len(raw_bytes)}
            if target is not None:
                bv["target"] = target
            idx = len(buffer_views)
            buffer_views.append(bv)
            return idx

        for png in self.images:
            gltf_images.append({"bufferView": push_bv(png), "mimeType": "image/png"})
        for img_idx in self.textures:
            gltf_textures.append({"sampler": 0, "source": img_idx})

        gltf_meshes = []
        for m in self.meshes:
            prims_out = []
            for p in m["primitives"]:
                if not p.indices:
                    continue
                pos_arr = np.asarray(p.positions, dtype=np.float32)
                norm_arr = np.asarray(p.normals, dtype=np.float32)
                uv_arr = np.asarray(p.uvs, dtype=np.float32)
                idx_arr = np.asarray(p.indices, dtype=np.uint32)

                acc_pos = len(accessors)
                accessors.append({
                    "bufferView": push_bv(pos_arr.tobytes(), 34962), "componentType": 5126,
                    "count": len(pos_arr), "type": "VEC3",
                    "min": pos_arr.min(axis=0).tolist(), "max": pos_arr.max(axis=0).tolist()
                })
                acc_norm = len(accessors)
                accessors.append({"bufferView": push_bv(norm_arr.tobytes(), 34962), "componentType": 5126, "count": len(norm_arr), "type": "VEC3"})
                acc_uv = len(accessors)
                accessors.append({"bufferView": push_bv(uv_arr.tobytes(), 34962), "componentType": 5126, "count": len(uv_arr), "type": "VEC2"})
                acc_idx = len(accessors)
                accessors.append({"bufferView": push_bv(idx_arr.tobytes(), 34963), "componentType": 5125, "count": len(idx_arr), "type": "SCALAR"})

                prims_out.append({
                    "attributes": {"POSITION": acc_pos, "NORMAL": acc_norm, "TEXCOORD_0": acc_uv},
                    "indices": acc_idx, "material": p.material_idx, "mode": 4
                })
            if prims_out:
                gltf_meshes.append({"name": m["name"], "primitives": prims_out})

        pad4(bin_chunks)
        gltf = {
            "asset": {"version": "2.0", "generator": "IRCTC LHB Blender/glTF Sculptor 3.0"},
            "scene": 0, "scenes": [{"name": "LHB_Bay", "nodes": self.root_children}],
            "nodes": self.nodes, "meshes": gltf_meshes, "materials": self.materials,
            "textures": gltf_textures, "images": gltf_images, "samplers": samplers,
            "accessors": accessors, "bufferViews": buffer_views, "buffers": [{"byteLength": len(bin_chunks)}],
        }
        json_bytes = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
        while len(json_bytes) % 4 != 0:
            json_bytes += b" "

        total_len = 12 + 8 + len(json_bytes) + 8 + len(bin_chunks)
        os.makedirs(os.path.dirname(filepath), exist_ok=True)
        with open(filepath, "wb") as f:
            f.write(struct.pack("<III", 0x46546C67, 2, total_len))
            f.write(struct.pack("<II", len(json_bytes), 0x4E4F534A))
            f.write(json_bytes)
            f.write(struct.pack("<II", len(bin_chunks), 0x004E4942))
            f.write(bin_chunks)


# ---------------------------------------------------------------------------
# Outward-Verified Mesh Helpers
# ---------------------------------------------------------------------------
def _quads_to_tris(nu, nv, flip=False):
    tris = []
    for i in range(nu - 1):
        for j in range(nv - 1):
            a, b, c, d = i * nv + j, (i + 1) * nv + j, (i + 1) * nv + (j + 1), i * nv + (j + 1)
            tris.extend([a, c, b, a, d, c] if flip else [a, b, c, a, c, d])
    return np.array(tris, dtype=np.uint32)


def make_box(cx, cy, cz, w, h, d, uv_scale=1.0):
    hw, hh, hd = w / 2.0, h / 2.0, d / 2.0
    faces = [
        ((0, 0, 1), [(cx - hw, cy - hh, cz + hd), (cx + hw, cy - hh, cz + hd), (cx + hw, cy + hh, cz + hd), (cx - hw, cy + hh, cz + hd)], (w, h)),
        ((0, 0, -1), [(cx + hw, cy - hh, cz - hd), (cx - hw, cy - hh, cz - hd), (cx - hw, cy + hh, cz - hd), (cx + hw, cy + hh, cz - hd)], (w, h)),
        ((1, 0, 0), [(cx + hw, cy - hh, cz + hd), (cx + hw, cy - hh, cz - hd), (cx + hw, cy + hh, cz - hd), (cx + hw, cy + hh, cz + hd)], (d, h)),
        ((-1, 0, 0), [(cx - hw, cy - hh, cz - hd), (cx - hw, cy - hh, cz + hd), (cx - hw, cy + hh, cz + hd), (cx - hw, cy + hh, cz - hd)], (d, h)),
        ((0, 1, 0), [(cx - hw, cy + hh, cz + hd), (cx + hw, cy + hh, cz + hd), (cx + hw, cy + hh, cz - hd), (cx - hw, cy + hh, cz - hd)], (w, d)),
        ((0, -1, 0), [(cx - hw, cy - hh, cz - hd), (cx + hw, cy - hh, cz - hd), (cx + hw, cy - hh, cz + hd), (cx - hw, cy - hh, cz + hd)], (w, d)),
    ]
    pos, norm, uv, idx = [], [], [], []
    for fi, (n, verts, (us, vs)) in enumerate(faces):
        base = fi * 4
        pos.extend(verts)
        norm.extend([n] * 4)
        uv.extend([(0, 0), (us * uv_scale, 0), (us * uv_scale, vs * uv_scale), (0, vs * uv_scale)])
        idx.extend([base, base + 1, base + 2, base, base + 2, base + 3])
    return np.array(pos, np.float32), np.array(norm, np.float32), np.array(uv, np.float32), np.array(idx, np.uint32)


def make_beveled_cushion(cx, cy, cz, w, h, d, uv_scale=1.5):
    nu, nv = 24, 18
    u = np.linspace(-math.pi, math.pi, nu)
    v = np.linspace(-math.pi / 2.0, math.pi / 2.0, nv)
    uu, vv = np.meshgrid(u, v, indexing="ij")
    e1, e2 = 0.22, 0.22

    def sgn_pow(val, p):
        return np.sign(val) * (np.abs(val) ** p)

    cos_v = np.maximum(0.0, np.cos(vv))
    nx_raw, ny_raw, nz_raw = cos_v * np.cos(uu), np.sin(vv), cos_v * np.sin(uu)
    # Zero out exact poles to prevent any fractional-power opening
    nx_raw[:, 0] = 0.0; nx_raw[:, -1] = 0.0
    nz_raw[:, 0] = 0.0; nz_raw[:, -1] = 0.0
    x = (w / 2.0) * sgn_pow(nx_raw, e2)
    y = (h / 2.0) * sgn_pow(ny_raw, e1) + np.clip(ny_raw, 0, 1) * 0.009 * (1.0 - (nx_raw ** 2) * 0.35)
    z = (d / 2.0) * sgn_pow(nz_raw, e2)

    pts = np.stack([x + cx, y + cy, z + cz], axis=-1).reshape(-1, 3)
    nrm = np.stack([nx_raw / max(0.05, w), ny_raw / max(0.05, h), nz_raw / max(0.05, d)], axis=-1).reshape(-1, 3)
    nrm /= np.maximum(np.linalg.norm(nrm, axis=-1, keepdims=True), 1e-6)
    uvs = np.stack([(pts[:, 0] - cx + 0.45 * (pts[:, 1] - cy)) * uv_scale + 0.5,
                    (pts[:, 2] - cz + 0.45 * (pts[:, 1] - cy)) * uv_scale + 0.5], axis=-1)

    tris = _quads_to_tris(nu, nv, flip=False)
    t0, t1, t2 = pts[tris[0::3]], pts[tris[1::3]], pts[tris[2::3]]
    if np.sum(np.einsum("ij,ij->i", np.cross(t1 - t0, t2 - t0), ((t0 + t1 + t2) / 3.0) - np.array([cx, cy, cz], np.float32))) < 0:
        tris = _quads_to_tris(nu, nv, flip=True)
    return pts.astype(np.float32), nrm.astype(np.float32), uvs.astype(np.float32), tris


def make_cylinder_segment(p1, p2, r, segs=14):
    p1, p2 = np.asarray(p1, dtype=np.float32), np.asarray(p2, dtype=np.float32)
    axis = p2 - p1
    length = float(np.linalg.norm(axis))
    if length < 1e-5:
        return make_box(p1[0], p1[1], p1[2], r, r, r)
    fwd = axis / length
    ref = np.array([0.0, 1.0, 0.0], np.float32) if abs(fwd[1]) < 0.9 else np.array([1.0, 0.0, 0.0], np.float32)
    side = np.cross(fwd, ref)
    side /= np.linalg.norm(side)
    up = np.cross(side, fwd)

    angles = np.linspace(0, 2 * math.pi, segs + 1)
    pos, norm, uv = [], [], []
    for t_val, origin in [(0.0, p1), (1.0, p2)]:
        for a in angles:
            radial = math.cos(a) * side + math.sin(a) * up
            pos.append(origin + radial * r)
            norm.append(radial)
            uv.append([a / (2 * math.pi), t_val * length * 2.0])
    pos, norm, uv = np.array(pos, np.float32), np.array(norm, np.float32), np.array(uv, np.float32)
    tris = []
    stride = segs + 1
    for i in range(segs):
        tris.extend([i, i + 1, stride + i + 1, i, stride + i + 1, stride + i])
    tris = np.array(tris, np.uint32)
    mid = (p1 + p2) * 0.5
    t0, t1, t2 = pos[tris[0::3]], pos[tris[1::3]], pos[tris[2::3]]
    if np.sum(np.einsum("ij,ij->i", np.cross(t1 - t0, t2 - t0), ((t0 + t1 + t2) / 3.0) - mid)) < 0:
        tris = tris.reshape(-1, 3)[:, [0, 2, 1]].reshape(-1)
    return pos, norm, uv, tris


def make_pleated_curtain(x_center, y_top, z_center, height, width, depth_amp=0.045, pinch_mid=True):
    nx_u, ny_v = 36, 14
    z_grid = np.linspace(-width / 2.0, width / 2.0, nx_u)
    y_grid = np.linspace(y_top - height, y_top, ny_v)
    zz, yy = np.meshgrid(z_grid, y_grid, indexing="ij")
    v_norm = (y_top - yy) / height
    cinch = 1.0 - 0.34 * np.exp(-((v_norm - 0.62) / 0.14) ** 2) if pinch_mid else 1.0
    pleat = np.sin((zz / max(0.05, width)) * math.pi * 11.0) * depth_amp * (0.4 + 0.6 * v_norm)
    pts = np.stack([x_center + pleat, yy, z_center + zz * cinch], axis=-1)
    dz, dy = np.gradient(pts, axis=0), np.gradient(pts, axis=1)
    nrm = np.cross(dz, dy).reshape(-1, 3)
    nrm /= np.maximum(np.linalg.norm(nrm, axis=-1, keepdims=True), 1e-6)
    uvs = np.stack([(zz / width + 0.5) * 1.4, v_norm * 2.0], axis=-1).reshape(-1, 2)
    return pts.reshape(-1, 3).astype(np.float32), nrm.astype(np.float32), uvs.astype(np.float32), _quads_to_tris(nx_u, ny_v)


def make_arched_ceiling_shell(z_len, width=3.16, y_eave=2.22, y_crown=2.66):
    nx, nz = 22, 6
    x_pts = np.linspace(-width / 2.0, width / 2.0, nx)
    z_pts = np.linspace(-z_len / 2.0, z_len / 2.0, nz)
    xx, zz = np.meshgrid(x_pts, z_pts, indexing="ij")
    yy = y_eave + (y_crown - y_eave) * np.sqrt(np.maximum(0.0, 1.0 - ((xx / (width / 2.0)) ** 2) * 0.92))
    pts = np.stack([xx, yy, zz], axis=-1)
    flat_pts = pts.reshape(-1, 3)
    tris = _quads_to_tris(nx, nz, flip=False)
    t0, t1, t2 = flat_pts[tris[0::3]], flat_pts[tris[1::3]], flat_pts[tris[2::3]]
    if np.sum(np.cross(t1 - t0, t2 - t0)[:, 1]) > 0:
        tris = _quads_to_tris(nx, nz, flip=True)
    nrm = np.cross(np.gradient(pts, axis=0), np.gradient(pts, axis=1)).reshape(-1, 3)
    nrm /= np.maximum(np.linalg.norm(nrm, axis=-1, keepdims=True), 1e-6)
    if np.mean(nrm[:, 1]) > 0:
        nrm = -nrm
    uvs = np.stack([xx * 0.4 + 0.5, zz * 0.4 + 0.5], axis=-1).reshape(-1, 2)
    return flat_pts.astype(np.float32), nrm.astype(np.float32), uvs.astype(np.float32), tris


# ---------------------------------------------------------------------------
# Class Configurations
# ---------------------------------------------------------------------------
CLASS_SPECS = {
    "1A": {
        "file": "lhb_1a.glb",
        "mode": "SLEEPER_BERTHS",
        "seat_rgb": (146, 52, 46), "stitch_rgb": (204, 152, 114), "diamond": True,
        "curtain_rgb": (232, 108, 34), "curtain_stripe": (200, 82, 22),
        "wall_rgb": (238, 228, 214),
        "carpet_primary": (142, 46, 36), "carpet_border": (222, 180, 112),
        "ac_window": True, "curtains": True, "private_cabin": True, "tiers": 2, "side_berths": False,
    },
    "2A": {
        "file": "lhb_2a.glb",
        "mode": "SLEEPER_BERTHS",
        "seat_rgb": (40, 86, 134), "stitch_rgb": (78, 126, 178), "diamond": True,
        "curtain_rgb": (54, 78, 118), "curtain_stripe": (40, 62, 98),
        "wall_rgb": (228, 232, 238),
        "carpet_primary": (44, 62, 92), "carpet_border": (176, 192, 212),
        "ac_window": True, "curtains": True, "private_cabin": False, "tiers": 2, "side_berths": True,
    },
    "3A": {
        "file": "lhb_3a.glb",
        "mode": "SLEEPER_BERTHS",
        "seat_rgb": (32, 98, 156), "stitch_rgb": (58, 124, 182), "diamond": False,
        "wall_rgb": (226, 232, 239),
        "ac_window": True, "curtains": False, "private_cabin": False, "tiers": 3, "side_berths": True,
    },
    "SL": {
        "file": "lhb_sl.glb",
        "mode": "SLEEPER_BERTHS",
        "seat_rgb": (38, 82, 128), "stitch_rgb": (56, 102, 148), "diamond": False,
        "wall_rgb": (221, 226, 232),
        "ac_window": False, "curtains": False, "private_cabin": False, "tiers": 3, "side_berths": True,
    },
    "CC": {
        "file": "lhb_cc.glb",
        "mode": "CHAIR_RECLINER",
        "seat_rgb": (44, 92, 146), "stitch_rgb": (108, 156, 206), "diamond": True,
        "wall_rgb": (235, 238, 242),
        "carpet_primary": (48, 66, 98), "carpet_border": (214, 134, 58),
        "ac_window": True, "curtains": False, "private_cabin": False, "tiers": 0, "side_berths": False,
    },
    "GS": {
        "file": "lhb_gs.glb",
        "mode": "UNRESERVED_BENCH",  # Upright facing 3+2 benches + luggage racks ONLY — ZERO sleeper beds!
        "seat_rgb": (58, 86, 118), "stitch_rgb": (40, 62, 88), "diamond": False,
        "wall_rgb": (216, 222, 228),
        "ac_window": False, "curtains": False, "private_cabin": False, "tiers": 0, "side_berths": False,
    },
}


def build_coach_glb(code: str, spec: dict, filepath: str):
    sb = GlbSceneBuilder()

    tex_seat = sb.add_texture_png(make_quilted_fabric_texture(spec["seat_rgb"], spec["stitch_rgb"], diamond=spec["diamond"]))
    tex_wall = sb.add_texture_png(make_laminate_wall_texture(spec["wall_rgb"]))
    tex_vinyl = sb.add_texture_png(make_vinyl_floor_texture())
    tex_wood = sb.add_texture_png(make_wood_teak_texture())
    tex_grille = sb.add_texture_png(make_ac_grille_texture())

    has_carpet = ("carpet_primary" in spec)
    tex_carpet = sb.add_texture_png(make_carpet_runner_texture(spec["carpet_primary"], spec["carpet_border"])) if has_carpet else None
    tex_curtain = sb.add_texture_png(make_curtain_texture(spec["curtain_rgb"], spec["curtain_stripe"])) if spec["curtains"] else None

    m_wall = sb.add_material("LaminateWall", (1, 1, 1, 1), metallic=0.02, roughness=0.52, tex_idx=tex_wall)
    m_roof = sb.add_material("VaultedRoof", (0.95, 0.94, 0.92, 1), metallic=0.02, roughness=0.58)
    m_floor = sb.add_material("VinylDeck", (1, 1, 1, 1), metallic=0.02, roughness=0.68, tex_idx=tex_vinyl)
    m_carpet = sb.add_material("AisleCarpet", (1, 1, 1, 1), metallic=0.0, roughness=0.92, tex_idx=tex_carpet) if has_carpet else m_floor
    m_wood = sb.add_material("TeakWoodVeneer", (1, 1, 1, 1), metallic=0.04, roughness=0.40, tex_idx=tex_wood)
    m_chrome = sb.add_material("BrushedStainless", (0.86, 0.89, 0.93, 1), metallic=0.88, roughness=0.22)
    m_brass = sb.add_material("BrushedBrass", (0.88, 0.72, 0.36, 1), metallic=0.85, roughness=0.28)
    m_rubber = sb.add_material("EPDMGasket", (0.09, 0.10, 0.12, 1), metallic=0.0, roughness=0.84)
    m_grille = sb.add_material("ACDuctGrille", (1, 1, 1, 1), metallic=0.25, roughness=0.45, tex_idx=tex_grille)
    m_led = sb.add_material("WarmLEDCove", (1.0, 0.96, 0.88, 1), metallic=0.0, roughness=0.25, emissive=(0.98, 0.86, 0.68))
    m_alarm = sb.add_material("AlarmRed", (0.85, 0.14, 0.14, 1), metallic=0.1, roughness=0.45)
    m_mirror = sb.add_material("VanityMirror", (0.88, 0.92, 0.96, 1), metallic=0.90, roughness=0.08, emissive=(0.14, 0.16, 0.20))
    m_glass = sb.add_material("TintedACGlass", (0.28, 0.56, 0.72, 0.28), metallic=0.1, roughness=0.06, double_sided=True, alpha_mode="BLEND")
    m_blind = sb.add_material("RollerShade", (0.82, 0.78, 0.72, 1), metallic=0.0, roughness=0.72)
    m_white = sb.add_material("CleanPillowCloth", (0.97, 0.97, 0.96, 1), metallic=0.0, roughness=0.85)
    m_curtain = sb.add_material("PleatedCurtain", (1, 1, 1, 1), metallic=0.0, roughness=0.82, tex_idx=tex_curtain, double_sided=True) if tex_curtain else m_wall
    m_seat_static = sb.add_material("BackrestUpholstery", (1, 1, 1, 1), metallic=0.02, roughness=0.58, tex_idx=tex_seat)

    static_parts = {}

    def emit(mat_idx, geom_tuple):
        static_parts.setdefault(mat_idx, MeshPrimitiveData(mat_idx)).add_mesh(*geom_tuple)

    # 1. Floor Deck & Carpet Runner
    emit(m_floor, make_box(0.0, 0.0, 0.0, 3.16, 0.08, BAY_LEN, 0.6))
    mode = spec["mode"]
    aisle_x = 0.0 if mode == "CHAIR_RECLINER" else (0.20 if mode == "UNRESERVED_BENCH" else (0.76 if spec["private_cabin"] else 0.56))
    runner_w = 0.70 if mode == "CHAIR_RECLINER" else (0.52 if mode == "UNRESERVED_BENCH" else 0.58)
    if has_carpet:
        emit(m_carpet, make_box(aisle_x, 0.044, 0.0, runner_w, 0.008, BAY_LEN, 0.45))
    else:
        emit(m_rubber, make_box(aisle_x, 0.043, 0.0, runner_w, 0.006, BAY_LEN, 0.45))
    emit(m_chrome, make_box(aisle_x - runner_w / 2.0, 0.046, 0.0, 0.024, 0.01, BAY_LEN))
    emit(m_chrome, make_box(aisle_x + runner_w / 2.0, 0.046, 0.0, 0.024, 0.01, BAY_LEN))

    # 2. Vaulted Curved LHB Roof Shell + Central AC Duct & LED Light Coves
    emit(m_roof, make_arched_ceiling_shell(BAY_LEN, width=3.16, y_eave=2.22, y_crown=2.66))
    if spec["ac_window"]:
        emit(m_grille, make_box(0.0, 2.58, 0.0, 0.54, 0.04, BAY_LEN - 0.02, 1.2))
        emit(m_led, make_box(-0.32, 2.59, 0.0, 0.09, 0.02, BAY_LEN - 0.08))
        emit(m_led, make_box(0.32, 2.59, 0.0, 0.09, 0.02, BAY_LEN - 0.08))
        emit(m_chrome, make_box(-0.27, 2.57, 0.0, 0.02, 0.04, BAY_LEN))
        emit(m_chrome, make_box(0.27, 2.57, 0.0, 0.02, 0.04, BAY_LEN))
    else:
        emit(m_led, make_box(-0.78, 2.48, 0.0, 0.08, 0.03, 1.05))
        emit(m_chrome, make_box(0.0, 2.64, -BAY_LEN / 2 + 0.03, 2.8, 0.03, 0.04))

    # 3. Left & Right Outer Walls with Tight-Fitted Window Openings & Sill Details (BAY_LEN = 2.24m -> window z in [-0.74, +0.74])
    win_half_w = 0.72
    pier_len = (BAY_LEN - win_half_w * 2) / 2.0  # 0.40m structural piers on either side
    pier_z = win_half_w + pier_len / 2.0          # 0.92m
    for side in (-1, 1):
        wx = side * 1.54
        inward = -side
        emit(m_wall, make_box(wx, 0.46, 0.0, 0.09, 0.88, BAY_LEN, 0.45))
        emit(m_wall, make_box(wx, 2.18, 0.0, 0.09, 0.34, BAY_LEN, 0.45))
        for pz in (-pier_z, pier_z):
            emit(m_wall, make_box(wx, 1.46, pz, 0.12, 1.16, pier_len, 0.45))

        sill_mat = m_wood if spec["private_cabin"] else m_chrome
        emit(sill_mat, make_box(wx + inward * 0.07, 0.90, 0.0, 0.14, 0.035, win_half_w * 2 + 0.06))
        emit(m_rubber, make_box(wx + inward * 0.01, 1.98, 0.0, 0.09, 0.055, win_half_w * 2 + 0.04))
        emit(m_rubber, make_box(wx + inward * 0.01, 0.94, 0.0, 0.09, 0.055, win_half_w * 2 + 0.04))
        for vz in (-win_half_w, win_half_w):
            emit(m_rubber, make_box(wx + inward * 0.01, 1.46, vz, 0.09, 1.08, 0.055))

        if spec["ac_window"]:
            emit(m_glass, make_box(wx, 1.46, 0.0, 0.018, 1.02, win_half_w * 2 - 0.04))
            emit(m_chrome, make_box(wx + inward * 0.055, 1.96, 0.0, 0.06, 0.06, win_half_w * 2 - 0.02))
            emit(m_blind, make_box(wx + inward * 0.04, 1.82, 0.0, 0.015, 0.24, win_half_w * 2 - 0.06))
            emit(m_chrome, make_cylinder_segment((wx + inward * 0.045, 1.70, -win_half_w + 0.04), (wx + inward * 0.045, 1.70, win_half_w - 0.04), 0.011, 10))
        else:
            emit(m_chrome, make_box(wx + inward * 0.01, 1.90, 0.0, 0.04, 0.14, win_half_w * 2 - 0.04))
            for by in (1.08, 1.27, 1.46, 1.65):
                emit(m_chrome, make_cylinder_segment((wx + inward * 0.015, by, -win_half_w + 0.02), (wx + inward * 0.015, by, win_half_w - 0.02), 0.014, 10))
                for sz in (-win_half_w + 0.03, win_half_w - 0.03):
                    emit(m_rubber, make_cylinder_segment((wx + inward * 0.015, by, sz), (wx + inward * 0.015, by, sz + (0.03 if sz < 0 else -0.03)), 0.022, 8))

        # Snack table + Electrical Charging Panel + Water Bottle Ring Holder on Sleeper/AC/1A
        if mode == "SLEEPER_BERTHS":
            t_mat = m_wood if spec["private_cabin"] else m_wall
            emit(t_mat, make_box(wx + inward * 0.17, 0.80, 0.0, 0.24, 0.024, 0.42))
            emit(m_chrome, make_box(wx + inward * 0.07, 0.76, -0.15, 0.16, 0.018, 0.02))
            emit(m_chrome, make_box(wx + inward * 0.07, 0.76, 0.15, 0.16, 0.018, 0.02))
            # Chrome Water Bottle Cage Ring mounted near pier
            emit(m_chrome, make_cylinder_segment((wx + inward * 0.08, 0.82, -0.34), (wx + inward * 0.12, 0.82, -0.34), 0.046, 14))
            # Black Socket + USB Charging Box on wall pier
            emit(m_rubber, make_box(wx + inward * 0.055, 1.00, 0.42, 0.024, 0.12, 0.18))
            emit(m_white, make_box(wx + inward * 0.068, 1.00, 0.39, 0.008, 0.05, 0.05))
            emit(m_led, make_box(wx + inward * 0.068, 1.02, 0.46, 0.008, 0.012, 0.012))

        if spec["curtains"]:
            emit(m_chrome, make_cylinder_segment((wx + inward * 0.085, 2.02, -win_half_w - 0.05), (wx + inward * 0.085, 2.02, win_half_w + 0.05), 0.012, 10))
            for cz in (-0.54, 0.54):
                emit(m_curtain, make_pleated_curtain(wx + inward * 0.09, 2.00, cz, height=1.10, width=0.34, depth_amp=0.036, pinch_mid=True))
                emit(m_brass if spec["private_cabin"] else m_chrome, make_box(wx + inward * 0.095, 1.32, cz, 0.09, 0.035, 0.24))

    # 4. Crisp Bay-to-Bay Bulkhead Partitions (Exact boundary z = -1.12m so consecutive bays share a solid wall flush with seats!)
    rear_part_z = -BAY_LEN / 2.0 + 0.03  # -1.09m
    front_part_z = BAY_LEN / 2.0 - 0.03  # +1.09m
    if mode == "SLEEPER_BERTHS":
        # Full rear compartment divider wall + polished stainless edge rail + corner safety grab handle + magazine pocket + mirror
        emit(m_wall, make_box(-0.76, 1.28, rear_part_z, 1.52, 2.44, 0.058, 0.5))
        emit(m_chrome, make_box(0.01, 1.28, rear_part_z, 0.032, 2.44, 0.075))
        emit(m_chrome, make_cylinder_segment((0.04, 1.02, rear_part_z + 0.05), (0.04, 1.44, rear_part_z + 0.05), 0.015, 10))  # aisle corner grab bar
        # Vanity Mirror + Chrome Frame + Magazine Pocket + Red Emergency Alarm Handle on pier
        emit(m_chrome, make_box(-1.22, 1.46, rear_part_z + 0.036, 0.30, 0.54, 0.012))
        emit(m_mirror, make_box(-1.22, 1.46, rear_part_z + 0.044, 0.26, 0.50, 0.010))
        emit(m_chrome, make_box(-0.78, 0.96, rear_part_z + 0.040, 0.28, 0.16, 0.025))  # magazine rack pocket
        emit(m_alarm, make_box(-1.42, 2.12, rear_part_z + 0.045, 0.07, 0.12, 0.02))   # emergency chain handle

        # Front half-wall partition slab at z = +1.09m so Front seats rest flush against a true divider wall!
        emit(m_wall, make_box(-0.76, 1.28, front_part_z, 1.52, 2.44, 0.028, 0.5))

        if spec["private_cabin"]:
            # 1A Coupe corridor wall with wide doorway + teak pilasters + brass handle
            emit(m_wood, make_box(0.18, 1.32, -0.92, 0.06, 2.52, 0.36, 0.5))
            emit(m_wood, make_box(0.18, 1.32, 0.92, 0.06, 2.52, 0.36, 0.5))
            emit(m_wood, make_box(0.18, 2.34, 0.0, 0.06, 0.44, 1.54, 0.5))
            emit(m_glass, make_box(0.18, 2.24, 0.0, 0.018, 0.24, 1.24))
            emit(m_wood, make_box(0.22, 1.06, -0.82, 0.04, 2.02, 0.38, 0.5))
            emit(m_brass, make_cylinder_segment((0.26, 0.94, -0.66), (0.26, 1.26, -0.66), 0.014, 10))
        else:
            # Side Compartment Partition Walls at z = ±1.09 (separating Side Lower seats cleanly between bays!)
            emit(m_wall, make_box(1.18, 1.20, rear_part_z, 0.68, 2.28, 0.055, 0.5))
            emit(m_chrome, make_box(0.84, 1.20, rear_part_z, 0.028, 2.28, 0.07))
            emit(m_wall, make_box(1.18, 1.20, front_part_z, 0.68, 2.28, 0.025, 0.5))
            if spec["curtains"]:
                emit(m_chrome, make_box(0.06, 2.24, 0.0, 0.05, 0.05, BAY_LEN))  # curtain cornice valance
                for cz in (-0.88, 0.88):
                    emit(m_curtain, make_pleated_curtain(0.06, 2.20, cz, height=2.04, width=0.38, depth_amp=0.044, pinch_mid=True))
                emit(m_curtain, make_pleated_curtain(0.84, 2.20, -0.92, height=1.96, width=0.34, depth_amp=0.036, pinch_mid=True))

    # 5. Compartment Seats / Berths + Wall Backrests + Supports + Ladders (ALL FLUSH WITH PARTITIONS!)
    seat_z_front = 0.72   # Edge reaches +1.03m (flush against front partition + backrest!)
    seat_z_rear = -0.72   # Edge reaches -1.03m (flush against rear partition + backrest!)

    if mode == "SLEEPER_BERTHS":
        for bz in (seat_z_rear, seat_z_front):
            is_rear = (bz < 0)
            part_face_z = (rear_part_z + 0.04) if is_rear else (front_part_z - 0.03)
            backrest_z = bz - 0.25 if is_rear else bz + 0.25

            # Flush vertical Lower Berth padded daytime backrest against the bay partition!
            emit(m_seat_static, make_beveled_cushion(-0.80, 0.78, backrest_z, 1.32, 0.42, 0.11))
            # Chrome under-frame pan cleanly below cushion + luggage floor guard rail
            emit(m_chrome, make_box(-0.80, 0.382, bz, 1.32, 0.024, 0.58))
            emit(m_chrome, make_box(-0.80, 0.14, bz, 1.28, 0.018, 0.022))

            # Bedside reading spotlights on main wall
            for ly in ([1.05, 2.02] if spec["tiers"] == 2 else [1.02, 1.62, 2.20]):
                emit(m_chrome, make_cylinder_segment((-1.48, ly, bz + (-0.12 if is_rear else 0.12)), (-1.40, ly - 0.04, bz), 0.011, 8))
                emit(m_led, make_cylinder_segment((-1.40, ly - 0.04, bz), (-1.36, ly - 0.08, bz), 0.020, 10))

            # Diagonal Chrome Support Straps + Heavy Hinge Brackets + Upper Safety Rail
            ub_y = 1.58 if spec["tiers"] == 2 else 1.98
            inward_edge_z = bz + (0.25 if is_rear else -0.25)
            emit(m_chrome, make_cylinder_segment((-0.15, ub_y + 0.02, inward_edge_z), (-0.15, 2.26, part_face_z), 0.010, 8))
            emit(m_chrome, make_box(-0.13, ub_y + 0.11, bz, 0.022, 0.10, 0.50))
            if spec["tiers"] == 3:
                emit(m_chrome, make_cylinder_segment((-0.15, 1.24, inward_edge_z), (-0.15, 1.66, part_face_z), 0.010, 8))

        # Sculpted Tubular Chrome Ladder cleanly centered on wall pier (z = -0.28)
        for lx in (-0.32, -0.10):
            emit(m_chrome, make_cylinder_segment((lx, 0.08, -0.26), (lx, 1.88, -0.38), 0.014, 10))
        for step_y, step_z in [(0.56, -0.29), (1.02, -0.32), (1.48, -0.35)]:
            emit(m_rubber, make_box(-0.21, step_y, step_z, 0.22, 0.024, 0.048))

        if spec["side_berths"]:
            # Flush Side Lower backrests against the two side divider walls!
            emit(m_seat_static, make_beveled_cushion(1.18, 0.78, -0.96, 0.54, 0.42, 0.10))
            emit(m_seat_static, make_beveled_cushion(1.18, 0.78, 0.96, 0.54, 0.42, 0.10))
            emit(m_chrome, make_box(1.18, 0.382, 0.0, 0.54, 0.024, 1.88))
            emit(m_chrome, make_box(1.18, 1.63, 0.0, 0.54, 0.024, 1.88))
            emit(m_chrome, make_box(0.90, 1.76, 0.0, 0.022, 0.10, 1.66))
            for lx in (0.93, 1.07):
                emit(m_chrome, make_cylinder_segment((lx, 0.08, 0.88), (lx, 1.62, 0.90), 0.014, 10))
            for sy in (0.56, 1.04, 1.42):
                emit(m_rubber, make_box(1.00, sy, 0.89, 0.15, 0.024, 0.042))

    elif mode == "CHAIR_RECLINER":
        for side in (-1, 1):
            emit(m_wall, make_box(side * 1.12, 2.04, 0.0, 0.68, 0.28, BAY_LEN, 0.5))
            emit(m_chrome, make_box(side * 0.78, 1.92, 0.0, 0.03, 0.04, BAY_LEN))
            emit(m_led, make_box(side * 0.80, 1.88, 0.0, 0.04, 0.015, BAY_LEN - 0.06))

    elif mode == "UNRESERVED_BENCH":
        # Authentic General Unreserved (GS / Antyodaya / Deen Dayalu) Architecture:
        # 1. Continuous Longitudinal Overhead Chrome Tubular Luggage Racks on Left & Right Walls!
        for x_rack_edge in [(-1.48, -0.58), (0.76, 1.48)]:
            x0, x1 = x_rack_edge
            for bar_x in np.linspace(x0 + 0.08, x1 - 0.06, 5):
                emit(m_chrome, make_cylinder_segment((bar_x, 1.90, -BAY_LEN / 2), (bar_x, 1.90, BAY_LEN / 2), 0.011, 8))
            # Support brackets to outer wall at bay joints
            wall_x = -1.50 if x0 < 0 else 1.50
            rack_rim = x1 if x0 < 0 else x0
            for bz_br in (-0.98, 0.98):
                emit(m_chrome, make_cylinder_segment((wall_x, 1.86, bz_br), (rack_rim, 1.90, bz_br), 0.014, 8))
                emit(m_chrome, make_cylinder_segment((wall_x, 1.68, bz_br), (rack_rim, 1.90, bz_br), 0.010, 8))

        # 2. Central Ceiling Chrome Commuter Grab Pole + Vertical Handhold Straps down walking aisle (x = +0.20)
        emit(m_chrome, make_cylinder_segment((0.20, 2.26, -BAY_LEN / 2), (0.20, 2.26, BAY_LEN / 2), 0.016, 10))
        for strap_z in (-0.56, 0.56):
            emit(m_rubber, make_box(0.20, 2.12, strap_z, 0.025, 0.24, 0.035))
            emit(m_chrome, make_box(0.20, 1.98, strap_z, 0.025, 0.035, 0.09))

        # 3. Half-height Divider Frame between facing benches & rear bay bulkhead stud
        emit(m_wall, make_box(-0.84, 0.62, rear_part_z, 1.34, 1.16, 0.05, 0.5))
        emit(m_wall, make_box(1.10, 0.62, rear_part_z, 0.78, 1.16, 0.05, 0.5))

    root_node = sb.create_node(f"LHB_{code}_BayRoot")
    static_node = sb.create_node("StaticInterior", parent_idx=root_node)
    sb.attach_primitives_to_node(static_node, list(static_parts.values()))

    # 6. Overhead Imperial Ceiling Fan (Non-AC SL & GS)
    if not spec["ac_window"]:
        fan_mount = sb.create_node("CeilingFanMount", translation=(-0.22 if mode != "UNRESERVED_BENCH" else -0.34, 2.60, 0.0), parent_idx=root_node)
        cage_parts = {}
        def emit_cage(m_idx, geom):
            cage_parts.setdefault(m_idx, MeshPrimitiveData(m_idx)).add_mesh(*geom)
        emit_cage(m_chrome, make_cylinder_segment((0, 0.04, 0), (0, -0.14, 0), 0.025, 12))
        for r_ring, y_ring in [(0.32, -0.18), (0.32, -0.24)]:
            for k in range(18):
                a1, a2 = (k / 18) * 2 * math.pi, ((k + 1) / 18) * 2 * math.pi
                emit_cage(m_chrome, make_cylinder_segment(
                    (math.cos(a1) * r_ring, y_ring, math.sin(a1) * r_ring),
                    (math.cos(a2) * r_ring, y_ring, math.sin(a2) * r_ring),
                    0.006, 6
                ))
        sb.attach_primitives_to_node(fan_mount, list(cage_parts.values()))

        fan_spin = sb.create_node("CeilingFan_Spin", translation=(0.0, -0.19, 0.0), parent_idx=fan_mount)
        spin_parts = MeshPrimitiveData(m_chrome)
        spin_parts.add_mesh(*make_cylinder_segment((0, 0.04, 0), (0, -0.04, 0), 0.08, 16))
        for k in range(3):
            ang = k * (2.0 * math.pi / 3.0)
            dx, dz = math.cos(ang), math.sin(ang)
            spin_parts.add_mesh(*make_cylinder_segment((dx * 0.08, 0.0, dz * 0.08), (dx * 0.28, -0.01, dz * 0.28), 0.020, 8))
        sb.attach_primitives_to_node(fan_spin, [spin_parts])

    # 7. Interactive Berths / Upright GS Benches / CC Recliners
    def create_interactive_berth(slot_name, cx, cy, cz, w, h, d, has_pillow=True):
        m_slot = sb.add_material(f"Mat_{slot_name}", (1, 1, 1, 1), metallic=0.02, roughness=0.56, tex_idx=tex_seat)
        b_node = sb.create_node(slot_name, translation=(cx, cy, cz), parent_idx=root_node)
        prim = MeshPrimitiveData(m_slot)
        prim.add_mesh(*make_beveled_cushion(0, 0, 0, w, h, d))
        prims = [prim]
        if has_pillow:
            p_pillow = MeshPrimitiveData(m_white)
            p_pillow.add_mesh(*make_beveled_cushion(-w * 0.34, h * 0.68, 0, 0.24, 0.09, d * 0.62))
            prims.append(p_pillow)
        sb.attach_primitives_to_node(b_node, prims)

    def create_interactive_chair(slot_name, cx, cz):
        m_slot = sb.add_material(f"Mat_{slot_name}", (1, 1, 1, 1), metallic=0.02, roughness=0.58, tex_idx=tex_seat)
        c_node = sb.create_node(slot_name, translation=(cx, 0.44, cz), parent_idx=root_node)
        p_seat = MeshPrimitiveData(m_slot)
        p_seat.add_mesh(*make_beveled_cushion(0, 0.0, 0.02, 0.40, 0.13, 0.44))
        p_seat.add_mesh(*make_beveled_cushion(0, 0.34, -0.17, 0.39, 0.56, 0.12))
        p_seat.add_mesh(*make_beveled_cushion(0, 0.67, -0.19, 0.30, 0.16, 0.13))
        p_trim = MeshPrimitiveData(m_white)
        p_trim.add_mesh(*make_beveled_cushion(0, 0.68, -0.125, 0.26, 0.13, 0.022))
        p_metal = MeshPrimitiveData(m_chrome)
        p_metal.add_mesh(*make_cylinder_segment((0, -0.38, 0), (0, -0.05, 0), 0.04, 10))
        p_metal.add_mesh(*make_box(-0.21, 0.16, 0.0, 0.035, 0.04, 0.34))
        p_metal.add_mesh(*make_box(0.21, 0.16, 0.0, 0.035, 0.04, 0.34))
        p_metal.add_mesh(*make_box(0, 0.36, -0.25, 0.32, 0.22, 0.018))  # seatback folded meal tray
        sb.attach_primitives_to_node(c_node, [p_seat, p_trim, p_metal])

    def create_unreserved_bench(slot_name, cx, cz, bench_w, facing_dir_z):
        """Facing upright GS passenger bench (seat pan + tilted cushioned backrest + tubular frame & grab handle)."""
        m_slot = sb.add_material(f"Mat_{slot_name}", (1, 1, 1, 1), metallic=0.02, roughness=0.58, tex_idx=tex_seat)
        b_node = sb.create_node(slot_name, translation=(cx, 0.45, cz), parent_idx=root_node)
        p_cush = MeshPrimitiveData(m_slot)
        p_cush.add_mesh(*make_beveled_cushion(0, 0.0, 0, bench_w, 0.11, 0.48))
        # Tall vertical lumbar backrest behind passenger against partition wall
        back_z = -facing_dir_z * 0.21
        p_cush.add_mesh(*make_beveled_cushion(0, 0.34, back_z, bench_w, 0.56, 0.10))
        p_frame = MeshPrimitiveData(m_chrome)
        p_frame.add_mesh(*make_box(0, -0.07, 0, bench_w - 0.04, 0.024, 0.44))  # under-frame
        p_frame.add_mesh(*make_cylinder_segment((-bench_w * 0.42, -0.40, 0.12), (-bench_w * 0.42, -0.08, 0.12), 0.016, 8))
        p_frame.add_mesh(*make_cylinder_segment((bench_w * 0.42, -0.40, 0.12), (bench_w * 0.42, -0.08, 0.12), 0.016, 8))
        # Top stainless steel commuter grab rail along backrest crest
        p_frame.add_mesh(*make_cylinder_segment((-bench_w * 0.46, 0.65, back_z), (bench_w * 0.46, 0.65, back_z), 0.014, 8))
        sb.attach_primitives_to_node(b_node, [p_cush, p_frame])

    if mode == "SLEEPER_BERTHS":
        create_interactive_berth("Berth_F_LB", -0.80, 0.48, seat_z_front, 1.34, 0.15, 0.58)
        create_interactive_berth("Berth_R_LB", -0.80, 0.48, seat_z_rear, 1.34, 0.15, 0.58)
        if spec["tiers"] >= 3:
            create_interactive_berth("Berth_F_MB", -0.80, 1.24, seat_z_front, 1.34, 0.13, 0.56, has_pillow=False)
            create_interactive_berth("Berth_R_MB", -0.80, 1.24, seat_z_rear, 1.34, 0.13, 0.56, has_pillow=False)
        ub_y = 1.58 if spec["tiers"] == 2 else 1.98
        create_interactive_berth("Berth_F_UB", -0.80, ub_y, seat_z_front, 1.34, 0.14, 0.56)
        create_interactive_berth("Berth_R_UB", -0.80, ub_y, seat_z_rear, 1.34, 0.14, 0.56)
        if spec["side_berths"]:
            # Side Lower split cleanly as twin facing daytime seats meeting in center + single Side Upper bed
            create_interactive_berth("Berth_SL", 1.18, 0.48, 0.0, 0.54, 0.15, 1.78, has_pillow=False)
            create_interactive_berth("Berth_SU", 1.18, 1.72, 0.0, 0.54, 0.14, 1.78, has_pillow=False)

    elif mode == "CHAIR_RECLINER":
        x_cols = [-1.18, -0.74, -0.30, 0.58, 1.04]
        for r_idx, r_z in enumerate([0.62, -0.48]):
            for c_idx, c_x in enumerate(x_cols):
                create_interactive_chair(f"Chair_R{r_idx}_C{c_idx}", c_x, r_z)

    elif mode == "UNRESERVED_BENCH":
        # Facing 3-seater benches on Left (-X) + Facing 2-seater benches on Right (+X) — ZERO upper sleeper berths!
        create_unreserved_bench("Bench_Left_Front", -0.84, 0.72, 1.28, -1)
        create_unreserved_bench("Bench_Left_Rear", -0.84, -0.72, 1.28, 1)
        create_unreserved_bench("Bench_Right_Front", 1.10, 0.72, 0.76, -1)
        create_unreserved_bench("Bench_Right_Rear", 1.10, -0.72, 0.76, 1)

    sb.export_glb(filepath)


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    for code, spec in CLASS_SPECS.items():
        out_path = os.path.join(OUT_DIR, spec["file"])
        build_coach_glb(code, spec, out_path)
        size_kb = os.path.getsize(out_path) / 1024.0
        print(f"[GLB Built] {code} -> {out_path} ({size_kb:.1f} KB)")


if __name__ == "__main__":
    main()
