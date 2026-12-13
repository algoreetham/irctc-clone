"""
Blender (bpy) Parametric LHB Railway Coach Builder & GLB Exporter.
Run inside Blender:
    blender --background --python scripts/blender_lhb_coach_studio.py
Creates clean Subsurf + Bevel modified coach bays (1A, 2A, 3A, SL, CC, GS)
with Principled BSDF materials and exports them to src/railway/web/static/assets/models/.
"""

import os
import math

try:
    import bpy
    HAS_BPY = True
except ImportError:
    HAS_BPY = False


def create_principled_material(name, base_color, roughness=0.5, metallic=0.0, emission=(0, 0, 0), alpha=1.0):
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    if bsdf:
        bsdf.inputs["Base Color"].default_value = (*base_color, alpha)
        bsdf.inputs["Roughness"].default_value = roughness
        bsdf.inputs["Metallic"].default_value = metallic
        if "Emission Color" in bsdf.inputs:
            bsdf.inputs["Emission Color"].default_value = (*emission, 1.0)
            bsdf.inputs["Emission Strength"].default_value = 2.5 if max(emission) > 0 else 0.0
    if alpha < 1.0:
        mat.blend_method = "BLEND"
    return mat


def add_beveled_cube(name, location, scale, mat, bevel_width=0.025, segments=4):
    bpy.ops.mesh.primitive_cube_add(size=1.0, location=location)
    obj = bpy.context.active_object
    obj.name = name
    obj.scale = scale
    bpy.ops.object.transform_apply(scale=True)
    bev = obj.modifiers.new(name="Bevel", type="BEVEL")
    bev.width = bevel_width
    bev.segments = segments
    bpy.ops.object.shade_smooth()
    obj.data.materials.append(mat)
    return obj


def build_blender_coach(class_code: str, out_dir: str):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    m_wall = create_principled_material("LaminateWall", (0.91, 0.88, 0.84), roughness=0.45)
    m_chrome = create_principled_material("StainlessSteel", (0.85, 0.88, 0.92), roughness=0.2, metallic=0.9)
    m_berth = create_principled_material(
        "Upholstery",
        (0.55, 0.19, 0.16) if class_code == "1A" else (0.14, 0.34, 0.56),
        roughness=0.58,
    )
    m_led = create_principled_material("WarmLED", (1.0, 0.95, 0.84), roughness=0.2, emission=(1.0, 0.90, 0.72))

    # Structural floor & bay shell
    add_beveled_cube("Floor", (0, 0, 0), (3.16, 0.08, 3.20), m_wall, bevel_width=0.01, segments=2)
    add_beveled_cube("Roof", (0, 2.66, 0), (3.16, 0.12, 3.20), m_wall, bevel_width=0.04, segments=4)
    add_beveled_cube("CoveLED", (0, 2.58, 0), (0.28, 0.03, 2.80), m_led, bevel_width=0.01, segments=2)

    # Beveled upholstered berths
    tiers = [0.48, 1.58] if class_code in ("1A", "2A") else [0.48, 1.24, 1.98]
    for idx, y_val in enumerate(tiers):
        for tag, z_val in [("F", 0.96), ("R", -0.96)]:
            add_beveled_cube(f"Berth_{tag}_{idx}", (-0.80, y_val, z_val), (1.34, 0.14, 0.62), m_berth, bevel_width=0.035, segments=5)

    out_path = os.path.join(out_dir, f"lhb_{class_code.lower()}.glb")
    bpy.ops.export_scene.gltf(filepath=out_path, export_format="GLB", export_apply=True)
    print(f"Exported Blender LHB scene -> {out_path}")


if __name__ == "__main__":
    if not HAS_BPY:
        print("Notice: Run with `blender --background --python scripts/blender_lhb_coach_studio.py`.")
        print("Using `scripts/build_lhb_coach_glb.py` for standalone headless GLB compilation without Blender GUI.")
    else:
        models_dir = os.path.join(os.path.dirname(os.path.dirname(__file__)), "src/railway/web/static/assets/models")
        os.makedirs(models_dir, exist_ok=True)
        for cls in ["1A", "2A", "3A", "SL", "CC", "GS"]:
            build_blender_coach(cls, models_dir)
