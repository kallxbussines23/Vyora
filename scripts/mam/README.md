# Vyora MAM model pack

This folder contains a reproducible exporter for the official Matting-Anything (MAM) ViT-B pipeline adapted for on-device Android inference.

The generated archive includes:
- grounding_dino.onnx: GroundingDINO Tiny text-conditioned detector converted to FP32 for Android CPU execution.
- vocab.txt: BERT WordPiece vocabulary.
- sam_encoder.onnx: official SAM ViT-B image encoder.
- sam_box_decoder.onnx: SAM box prompt encoder and mask decoder.
- mam_m2m.onnx: official MAM Mask-to-Matte decoder with three alpha scales.
- manifest.json: SHA-256 for every model asset.

All image inference takes place on the Android device. The text prompt is processed locally by GroundingDINO, the detected box is passed to SAM, and MAM M2M predicts the alpha matte. No image is uploaded to a server.

## Build the pack

1. Open the repository Actions tab.
2. Run the workflow named "Export Matting-Anything model pack".
3. Download the vyora-mam-onnx-v1 artifact after it completes.
4. Extract vyora-mam-onnx-v1.zip from that artifact.
5. In Vyora Poster Maker, choose "Import paket MAM" and select that ZIP.

The export downloads the official MAM ViT-B checkpoint, official SAM ViT-B checkpoint, and GroundingDINO Tiny ONNX weights. The pack is large (roughly 1–2 GB). Keep several GB free while exporting and importing.

Sources and licenses:
- Matting-Anything: SHI-Labs/Matting-Anything (MIT).
- GroundingDINO Tiny ONNX: CardAnvilModels/grounding-dino-tiny-ONNX (Apache-2.0).
- GroundingDINO vocabulary: onnx-community/grounding-dino-tiny-ONNX.
- SAM ViT-B weights: official Segment Anything checkpoint.

The exporter keeps MAM and SAM weights at full precision. It does not shrink the MAM decoder to reduce package size. The first local run can be memory-intensive and slower on midrange hardware.
