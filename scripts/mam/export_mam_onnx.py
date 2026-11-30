#!/usr/bin/env python3
"""Export official Matting-Anything ViT-B components for Vyora Android."""
from __future__ import annotations
import argparse, hashlib, json, os, sys, urllib.request, zipfile
from pathlib import Path
import numpy as np
import onnx
import onnxruntime as ort
from onnx import TensorProto, numpy_helper
import torch
from torch import nn

MAM_WEIGHTS = "https://huggingface.co/shi-labs/Matting-Anything/resolve/main/checkpoints/mam_sam_vitb.pth?download=true"
SAM_WEIGHTS = "https://dl.fbaipublicfiles.com/segment_anything/sam_vit_b_01ec64.pth"
DINO_ONNX = "https://huggingface.co/CardAnvilModels/grounding-dino-tiny-ONNX/resolve/main/onnx/model_fp16.onnx?download=true"
DINO_VOCAB = "https://huggingface.co/onnx-community/grounding-dino-tiny-ONNX/resolve/main/vocab.txt?download=true"

def download(url: str, path: Path, minimum: int) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.is_file() and path.stat().st_size >= minimum:
        return
    part = path.with_suffix(path.suffix + ".part")
    part.unlink(missing_ok=True)
    request = urllib.request.Request(url, headers={"User-Agent": "Vyora-MAM-Exporter/1.0"})
    with urllib.request.urlopen(request, timeout=120) as response, part.open("wb") as output:
        copied = 0
        total = int(response.headers.get("Content-Length", "0") or 0)
        while True:
            chunk = response.read(1024 * 1024)
            if not chunk:
                break
            output.write(chunk)
            copied += len(chunk)
            if copied % (64 * 1024 * 1024) < len(chunk):
                print(f"[download] {path.name}: {copied / 1e6:.0f} MB" +
                      (f" / {total / 1e6:.0f} MB" if total else ""), flush=True)
    if part.stat().st_size < minimum:
        raise RuntimeError(f"Download incomplete: {path}")
    part.replace(path)

def convert_fp16_to_fp32(source: Path, destination: Path) -> None:
    model = onnx.load(str(source), load_external_data=True)
    def convert_tensor(tensor):
        if tensor.data_type == TensorProto.FLOAT16:
            converted = numpy_helper.from_array(
                numpy_helper.to_array(tensor).astype(np.float32), name=tensor.name
            )
            tensor.CopyFrom(converted)
    def convert_graph(graph):
        for tensor in graph.initializer:
            convert_tensor(tensor)
        for tensor in graph.sparse_initializer:
            convert_tensor(tensor.values)
            convert_tensor(tensor.indices)
        for value in list(graph.input) + list(graph.output) + list(graph.value_info):
            if value.type.HasField("tensor_type") and value.type.tensor_type.elem_type == TensorProto.FLOAT16:
                value.type.tensor_type.elem_type = TensorProto.FLOAT
        for node in graph.node:
            for attribute in node.attribute:
                if attribute.type == onnx.AttributeProto.TENSOR:
                    convert_tensor(attribute.t)
                elif attribute.type == onnx.AttributeProto.TENSORS:
                    for tensor in attribute.tensors:
                        convert_tensor(tensor)
                elif attribute.type == onnx.AttributeProto.GRAPH:
                    convert_graph(attribute.g)
                elif attribute.type == onnx.AttributeProto.GRAPHS:
                    for nested in attribute.graphs:
                        convert_graph(nested)
                if attribute.name == "to" and attribute.type == onnx.AttributeProto.INT and attribute.i == TensorProto.FLOAT16:
                    attribute.i = TensorProto.FLOAT
    convert_graph(model.graph)
    onnx.checker.check_model(model)
    onnx.save_model(model, str(destination), save_as_external_data=False)
    print(f"[export] GroundingDINO FP32: {destination.stat().st_size / 1e6:.1f} MB")

class SamImageEncoder(nn.Module):
    def __init__(self, sam):
        super().__init__()
        self.encoder = sam.image_encoder
    def forward(self, image):
        return self.encoder(image)

class SamBoxDecoder(nn.Module):
    def __init__(self, sam):
        super().__init__()
        self.sam = sam
    def forward(self, image_embeddings, boxes):
        sparse, dense = self.sam.prompt_encoder(points=None, boxes=boxes, masks=None)
        masks, scores = self.sam.mask_decoder(
            image_embeddings=image_embeddings,
            image_pe=self.sam.prompt_encoder.get_dense_pe(),
            sparse_prompt_embeddings=sparse,
            dense_prompt_embeddings=dense,
            multimask_output=True,
        )
        return masks, scores

class MamM2M(nn.Module):
    def __init__(self, m2m):
        super().__init__()
        self.m2m = m2m
    def forward(self, image_embeddings, image, mask):
        prediction = self.m2m(image_embeddings, image, mask)
        return prediction["alpha_os1"], prediction["alpha_os4"], prediction["alpha_os8"]

def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()

def export_models(mam_root: Path, output: Path) -> None:
    sys.path.insert(0, str(mam_root))
    sys.path.insert(0, str(mam_root / "segment-anything"))
    os.chdir(mam_root)
    import networks
    import utils
    checkpoints = mam_root / "checkpoints"
    sam_path = mam_root / "segment-anything" / "checkpoints" / "sam_vit_b_01ec64.pth"
    mam_path = checkpoints / "mam_sam_vitb.pth"
    download(SAM_WEIGHTS, sam_path, 300_000_000)
    download(MAM_WEIGHTS, mam_path, 300_000_000)
    torch.set_num_threads(2)
    generator = networks.get_generator_m2m(seg="sam_vit_b", m2m="sam_decoder_deep")
    checkpoint = torch.load(str(mam_path), map_location="cpu", weights_only=False)
    raw_state = utils.remove_prefix_state_dict(checkpoint["state_dict"])
    # The published HF checkpoint stores the complete generator state under
    # "m2m.*" and "seg_model.*". The SAM weights are supplied separately from
    # the official SAM ViT-B checkpoint, so load only the MAM decoder section.
    if any(key.startswith("m2m.") for key in raw_state):
        m2m_state = {
            key[len("m2m."):]: value
            for key, value in raw_state.items()
            if key.startswith("m2m.")
        }
    else:
        m2m_state = raw_state
    generator.m2m.load_state_dict(m2m_state, strict=True)
    generator.eval()
    sam = generator.seg_model.eval()
    output.mkdir(parents=True, exist_ok=True)

    image = torch.zeros((1, 3, 1024, 1024), dtype=torch.float32)
    encoder_path = output / "sam_encoder.onnx"
    with torch.no_grad():
        torch.onnx.export(
            SamImageEncoder(sam).eval(), image, str(encoder_path),
            input_names=["image"], output_names=["image_embeddings"],
            opset_version=17, do_constant_folding=True,
        )

    embeddings = torch.zeros((1, 256, 64, 64), dtype=torch.float32)
    boxes = torch.tensor([[120.0, 100.0, 820.0, 900.0]], dtype=torch.float32)
    decoder_path = output / "sam_box_decoder.onnx"
    with torch.no_grad():
        torch.onnx.export(
            SamBoxDecoder(sam).eval(), (embeddings, boxes), str(decoder_path),
            input_names=["image_embeddings", "boxes"],
            output_names=["masks", "iou_predictions"],
            opset_version=17, do_constant_folding=True,
        )

    guide = torch.zeros((1, 1, 256, 256), dtype=torch.float32)
    m2m_path = output / "mam_m2m.onnx"
    with torch.no_grad():
        torch.onnx.export(
            MamM2M(generator.m2m).eval(), (embeddings, image, guide), str(m2m_path),
            input_names=["image_embeddings", "image", "mask"],
            output_names=["alpha_os1", "alpha_os4", "alpha_os8"],
            opset_version=17, do_constant_folding=True,
        )
    for path in (encoder_path, decoder_path, m2m_path):
        onnx.checker.check_model(onnx.load(str(path), load_external_data=True))
        print(f"[verified] {path.name}: {path.stat().st_size / 1e6:.1f} MB", flush=True)

def smoke_test_onnx(model_dir: Path) -> None:
    """Load and execute all exported graphs with ONNX Runtime CPU EP."""
    import gc

    options = ort.SessionOptions()
    options.intra_op_num_threads = 2
    options.inter_op_num_threads = 1

    def create_session(filename: str):
        return ort.InferenceSession(
            str(model_dir / filename),
            sess_options=options,
            providers=["CPUExecutionProvider"],
        )

    print("[smoke] GroundingDINO session", flush=True)
    dino = create_session("grounding_dino.onnx")
    dtype_map = {
        "tensor(float)": np.float32,
        "tensor(float16)": np.float16,
        "tensor(double)": np.float64,
        "tensor(int64)": np.int64,
        "tensor(int32)": np.int32,
        "tensor(bool)": np.bool_,
    }
    dino_inputs = {}
    for item in dino.get_inputs():
        dtype = dtype_map.get(item.type)
        if dtype is None:
            raise RuntimeError(f"Unsupported GroundingDINO input type: {item.name} {item.type}")
        if item.name == "pixel_values":
            value = np.zeros((1, 3, 800, 800), dtype=dtype)
        elif item.name == "pixel_mask":
            value = np.ones((1, 800, 800), dtype=dtype)
        elif item.name == "input_ids":
            value = np.asarray([[101, 1045, 2293, 102]], dtype=dtype)
        elif item.name == "token_type_ids":
            value = np.zeros((1, 4), dtype=dtype)
        elif item.name == "attention_mask":
            value = np.ones((1, 4), dtype=dtype)
        else:
            raise RuntimeError(f"Unexpected GroundingDINO input: {item.name}")
        dino_inputs[item.name] = value
    dino_outputs = {item.name for item in dino.get_outputs()}
    if not {"logits", "pred_boxes"}.issubset(dino_outputs):
        raise RuntimeError(f"Unexpected GroundingDINO outputs: {sorted(dino_outputs)}")
    logits, boxes = dino.run(["logits", "pred_boxes"], dino_inputs)
    if logits.shape != (1, 900, 256) or boxes.shape != (1, 900, 4):
        raise RuntimeError(f"Unexpected GroundingDINO output shapes: {logits.shape}, {boxes.shape}")
    del dino, dino_inputs, logits, boxes
    gc.collect()
    print("[smoke] GroundingDINO passed", flush=True)

    print("[smoke] SAM ViT-B encoder session", flush=True)
    encoder = create_session("sam_encoder.onnx")
    if [item.name for item in encoder.get_inputs()] != ["image"]:
        raise RuntimeError("Unexpected SAM encoder inputs")
    if "image_embeddings" not in {item.name for item in encoder.get_outputs()}:
        raise RuntimeError("SAM encoder image_embeddings output is missing")
    encoder_result = encoder.run(
        ["image_embeddings"],
        {"image": np.zeros((1, 3, 1024, 1024), dtype=np.float32)},
    )[0]
    if encoder_result.shape != (1, 256, 64, 64):
        raise RuntimeError(f"Unexpected SAM embedding shape: {encoder_result.shape}")
    del encoder
    gc.collect()
    print("[smoke] SAM encoder passed", flush=True)

    print("[smoke] SAM box decoder session", flush=True)
    decoder = create_session("sam_box_decoder.onnx")
    decoder_result = decoder.run(
        ["masks", "iou_predictions"],
        {
            "image_embeddings": encoder_result,
            "boxes": np.asarray([[120.0, 100.0, 820.0, 900.0]], dtype=np.float32),
        },
    )
    masks, iou_scores = decoder_result
    if masks.shape != (1, 3, 256, 256) or iou_scores.shape != (1, 3):
        raise RuntimeError(f"Unexpected SAM decoder outputs: {masks.shape}, {iou_scores.shape}")
    del decoder, masks, iou_scores
    gc.collect()
    print("[smoke] SAM decoder passed", flush=True)

    print("[smoke] MAM M2M session", flush=True)
    m2m = create_session("mam_m2m.onnx")
    alpha_os1, alpha_os4, alpha_os8 = m2m.run(
        ["alpha_os1", "alpha_os4", "alpha_os8"],
        {
            "image_embeddings": encoder_result,
            "image": np.zeros((1, 3, 1024, 1024), dtype=np.float32),
            "mask": np.zeros((1, 1, 256, 256), dtype=np.float32),
        },
    )
    expected = (1, 1, 1024, 1024)
    if alpha_os1.shape != expected or alpha_os4.shape != expected or alpha_os8.shape != expected:
        raise RuntimeError(
            f"Unexpected MAM alpha outputs: {alpha_os1.shape}, {alpha_os4.shape}, {alpha_os8.shape}"
        )
    for name, alpha in (("alpha_os1", alpha_os1), ("alpha_os4", alpha_os4), ("alpha_os8", alpha_os8)):
        if not np.isfinite(alpha).all():
            raise RuntimeError(f"MAM output {name} contains non-finite values")
    del m2m, encoder_result, alpha_os1, alpha_os4, alpha_os8
    gc.collect()
    print("[smoke] MAM M2M passed", flush=True)
    print("[smoke] All ONNX Runtime CPU tests passed", flush=True)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--mam-root", required=True, type=Path)
    parser.add_argument("--output", default=Path("mam-pack"), type=Path)
    parser.add_argument("--work", default=Path(".mam-cache"), type=Path)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    args.work.mkdir(parents=True, exist_ok=True)
    dino_fp16 = args.work / "grounding_dino_fp16.onnx"
    download(DINO_ONNX, dino_fp16, 300_000_000)
    convert_fp16_to_fp32(dino_fp16, args.output / "grounding_dino.onnx")
    download(DINO_VOCAB, args.output / "vocab.txt", 100_000)
    export_models(args.mam_root.resolve(), args.output.resolve())
    smoke_test_onnx(args.output.resolve())

    names = ["grounding_dino.onnx", "vocab.txt", "sam_encoder.onnx", "sam_box_decoder.onnx", "mam_m2m.onnx"]
    minimums = {"grounding_dino.onnx": 300_000_000, "vocab.txt": 100_000,
                "sam_encoder.onnx": 250_000_000, "sam_box_decoder.onnx": 1_000_000,
                "mam_m2m.onnx": 1_000_000}
    for name in names:
        path = args.output / name
        if not path.is_file() or path.stat().st_size < minimums[name]:
            raise RuntimeError(f"Missing or undersized model component: {path}")
    manifest = {
        "format": "vyora-mam-onnx-v1",
        "model": "Matting-Anything MAM ViT-B + GroundingDINO Tiny",
        "pipeline": ["grounding_dino", "sam_encoder", "sam_box_decoder", "mam_m2m"],
        "files": {name: sha256(args.output / name) for name in names},
    }
    (args.output / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    archive_path = args.output.parent / "vyora-mam-onnx-v1.zip"
    with zipfile.ZipFile(archive_path, "w", compression=zipfile.ZIP_STORED, allowZip64=True) as archive:
        for name in names + ["manifest.json"]:
            archive.write(args.output / name, arcname=name)
    print(f"[done] {archive_path} ({archive_path.stat().st_size / 1e9:.2f} GB)", flush=True)

if __name__ == "__main__":
    main()
