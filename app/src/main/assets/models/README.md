## Bundled in the APK

Gradle task `downloadSherpaAsrModel` runs before `preBuild` and downloads the archive into:

- `app/src/main/assets/models/sherpa-onnx-streaming-zipformer-small-bilingual-zh-en-2023-02-16.tar.bz2`

So the install package includes the compressed model without committing the large file to Git (see root `.gitignore`).

Source URL (official release):

- `https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-small-bilingual-zh-en-2023-02-16.tar.bz2`

## Manual override

You can place the same file by hand at the path above; if it already exists, the Gradle task skips the download.

## Runtime

When this file exists in assets, the app installs the model from bundled assets first. If it is missing, the app falls back to online download at runtime.
