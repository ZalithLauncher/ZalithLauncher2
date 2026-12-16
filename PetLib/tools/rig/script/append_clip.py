"""把 clip-samples.json 中的剪辑追加到内置模型，保留全部既有内容。

用法：python -I script/append_clip.py <repo-root>
"""
import base64
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from merge_channels import (decompose, load_glb, mat_inv, matmul, node_maps,
                            save_glb, trs, write_accessor)


def sampled_animations(doc, bin_chunk, samples):
    names, parents = node_maps(doc)
    root_mat = trs(samples["root"]["t"], samples["root"]["q"])
    joints = [name for name in ("Orbit", "Body", "Head", "Left_Arm", "Right_Arm",
                                "Left_Leg", "Right_Leg", "Cape") if name in names]
    existing = {animation.get("name") for animation in doc.get("animations", [])}
    requested = {clip["name"] for clip in samples["clips"]}
    duplicate = sorted(existing & requested)
    if duplicate:
        raise SystemExit(f"clips already exist: {duplicate}")

    animations = []
    for clip in samples["clips"]:
        frames = clip["frames"]
        times = [frame["time"] for frame in frames]
        world = {joint: [trs(frame["joints"][joint]["t"], frame["joints"][joint]["q"])
                         for frame in frames] for joint in joints}
        channels, samplers = [], []
        for joint in joints:
            node = names[joint]
            parent = parents.get(node)
            parent_name = doc["nodes"][parent].get("name") if parent is not None else None
            translations, rotations = [], []
            for index in range(len(frames)):
                parent_world = world[parent_name][index] if parent_name in world else root_mat
                local_t, local_q = decompose(matmul(mat_inv(parent_world), world[joint][index]))
                translations.extend(local_t)
                rotations.extend(local_q)
            time_accessor = write_accessor(doc, bin_chunk, times, 1)
            translation_accessor = write_accessor(doc, bin_chunk, translations, 3)
            rotation_accessor = write_accessor(doc, bin_chunk, rotations, 4)
            for path, accessor in (("translation", translation_accessor),
                                   ("rotation", rotation_accessor)):
                samplers.append({"input": time_accessor, "output": accessor,
                                 "interpolation": "LINEAR"})
                channels.append({"sampler": len(samplers) - 1,
                                 "target": {"node": node, "path": path}})
        animations.append({"name": clip["name"], "channels": channels, "samplers": samplers})
    return animations


def append_samples(doc, bin_chunk, samples):
    animations = sampled_animations(doc, bin_chunk, samples)
    doc.setdefault("animations", []).extend(animations)
    doc["buffers"][0]["byteLength"] = len(bin_chunk)
    return [animation["name"] for animation in animations]


def save_gltf(path, doc, bin_chunk):
    doc["buffers"][0]["uri"] = "data:application/octet-stream;base64," + base64.b64encode(
        bin_chunk).decode("ascii")
    path.write_text(json.dumps(doc, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")


def main():
    if len(sys.argv) != 2:
        raise SystemExit(__doc__)
    root = Path(sys.argv[1]).resolve()
    samples = json.loads((root / "PetLib/tools/rig/out/clip-samples.json").read_text(
        encoding="utf-8"))
    classic_path = root / "PetLib/rust/src/assets/classic-player.glb"
    slim_path = root / "PetLib/rust/src/assets/slim-player.glb"
    classic_doc, classic_bin = load_glb(classic_path)
    slim_doc, slim_bin = load_glb(slim_path)
    classic_added = append_samples(classic_doc, classic_bin, samples)
    slim_added = append_samples(slim_doc, slim_bin, samples)
    save_glb(classic_path, classic_doc, bytes(classic_bin))
    save_glb(slim_path, slim_doc, bytes(slim_bin))
    save_gltf(root / "PetLib/tools/models/classic-player.gltf", classic_doc, classic_bin)
    print(f"appended {classic_added} to classic and {slim_added} to slim; existing clips preserved")
    return 0


if __name__ == "__main__":
    sys.exit(main())
