# Third-party notices

## Vosk

The application uses `com.alphacephei:vosk-android` and the official `vosk-model-small-pt-0.3`, `vosk-model-small-en-us-0.15`, and `vosk-model-small-es-0.42` speech-recognition models. They are distributed by Alpha Cephei under the Apache License 2.0. Portuguese is bundled; English and Spanish are downloaded on first selection and stored privately on the device.

- Runtime: https://github.com/alphacep/vosk-api
- Model: https://alphacephei.com/vosk/models
- License: https://www.apache.org/licenses/LICENSE-2.0

## whisper.cpp and Whisper small

The application vendors `whisper.cpp` v1.9.1 under the MIT License and downloads the multilingual `ggml-small-q5_1.bin` model from the official whisper.cpp model repository. The model is stored privately on the device and inference is local.

- Runtime: https://github.com/ggml-org/whisper.cpp
- Model: https://huggingface.co/ggerganov/whisper.cpp
- License: `third_party/whisper.cpp/LICENSE`
