# `:core:ocr`

100% Pure FOSS on-device Japanese **Manga-OCR (ONNX Runtime ARM64)** & Open Resource Catalog Manager:

* **`MangaOcrEngine`** — Runs quantized `Manga-OCR` VisionEncoderDecoder (`encoder_model_quantized.onnx` + `decoder_model_quantized.onnx` + `vocab.txt`) completely offline via `com.microsoft.onnxruntime:onnxruntime-android`. Performs ViT `224×224` grayscale→RGB normalization and greedy autoregressive Japanese decoding with repetition-loop early-exit guards (upstream ONNX export omits KV-cache inputs).
* **`ModelCatalogManager`** — Progress-tracked on-demand downloader for open-source ONNX models (`onnx-community/manga-ocr-base-ONNX`) with **pinned SHA-256 verification** on every artifact and extra Public Domain Aozora Bunko works directly from `www.aozora.gr.jp`. Zero background downloads; runs strictly when explicitly triggered by the user.
