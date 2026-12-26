---
license: cc-by-4.0
language:
- el
- es
- fr
- de
- it
pipeline_tag: text-to-speech
tags:
- text-to-speech
- onnx
- int8
- on-device
base_model:
- kyutai/pocket-tts-without-voice-cloning
- myned-ai/pocket-tts-greek
---

# Pocket TTS voices for Greek, Spanish, French, German and Italian (ONNX, int8)

Offline text-to-speech voices that run on a phone's CPU. Each folder holds one
language in the layout that sherpa-onnx 2.0.4 loads for its Pocket TTS engine,
and short speaker recordings that the model copies.

| folder | language | model size | speakers |
|---|---|---|---|
| `el/` | Greek | 165 MB | Athina, Eleni, Giorgos, Katerina, Kostas, Nikos, Sophia, Spyros |
| `es/` | Spanish | 165 MB | Andrea, Enrique |
| `fr/` | French | 165 MB | Estelle, Fabien |
| `de/` | German | 165 MB | Kim, Jonas |
| `it/` | Italian | 165 MB | Lorenzo, Chiara |

## Files in each folder

| file | contents |
|---|---|
| `text_conditioner.onnx` | text token embeddings |
| `lm_main.int8.onnx` | the main transformer, 6 layers, int8 weights |
| `lm_flow.int8.onnx` | the flow head, int8 weights |
| `encoder.onnx` | the voice encoder, which turns a speaker recording into the voice prompt |
| `decoder.int8.onnx` | the audio decoder, 24 kHz |
| `vocab.json`, `token_scores.json` | the tokenizer, in the form sherpa-onnx reads |
| `speakers/*.wav` | speaker recordings, 24 kHz mono 16-bit, 10 to 15 seconds each |

## Sources

All model files are derivatives of Pocket TTS by Kyutai, licensed CC BY 4.0.

- Spanish, French, German and Italian: language model weights and tokenizers
  from
  [kyutai/pocket-tts-without-voice-cloning](https://huggingface.co/kyutai/pocket-tts-without-voice-cloning),
  commit `0fc18535ef60b43603130f82832a2b6dbbe6b04b`, folders
  `languages/spanish`, `languages/french`, `languages/german` and
  `languages/italian` (CC BY 4.0).
- Greek: [myned-ai/pocket-tts-greek](https://huggingface.co/myned-ai/pocket-tts-greek),
  commit `36607e4c41841942cae57369f3fa17f4ba620f86`, a fine-tune of
  kyutai/pocket-tts (CC BY 4.0).
- Voice encoder: the Greek model's own. Spanish, French, German and Italian use
  the voice encoder weights of myned-ai/pocket-tts-greek at the commit above,
  with each language's own speaker projection, because the Kyutai language
  release ships without voice encoder weights.
- Audio decoder: the int8 decoder graph of sherpa-onnx's English Pocket TTS
  export (`sherpa-onnx-pocket-tts-int8-2026-01-26`, from the k2-fsa/sherpa-onnx
  `tts-models` release, made with KevinAHM/pocket-tts-onnx-export, weights
  CC BY 4.0 from kyutai/pocket-tts), with each language's own latent mean and
  scale.

## Changes made

- Converted from PyTorch safetensors to ONNX, in the graph layout that
  sherpa-onnx 2.0.4 expects.
- `lm_main` and `lm_flow`: dynamic int8 quantization of the MatMul and Gemm
  weights with ONNX Runtime.
- Tokenizers: SentencePiece models converted to `vocab.json` and
  `token_scores.json`.
- Speaker recordings: the Greek ones trimmed to end on a pause and padded to
  whole 80 ms frames, as the Pocket TTS reference code prepares a voice. The
  Spanish and French ones resampled to 24 kHz mono 16-bit. The German and
  Italian ones unchanged.

## Speakers

- Greek: the eight voices of myned-ai/pocket-tts-greek (`voices/`), cut from
  Mozilla Common Voice recordings (CC0). Please do not attempt to identify the
  contributors.
- Spanish: Andrea and Enrique, from the Unmute Voice Donation Project, in
  [kyutai/tts-voices](https://huggingface.co/kyutai/tts-voices) at commit
  `323332d33f997de8394f24a193e1a76df720e01a`:
  `voice-donations/Andrea_(Spanish)_enhanced.wav` and
  `voice-donations/Enrique_(Spanish)_enhanced.wav` (CC0).
- French: Estelle and Fabien, Kyutai's own recordings in kyutai/tts-voices at
  the same commit: `unmute-prod-website/developpeuse-3.wav` and
  `unmute-prod-website/fabieng-enhanced-v2.wav` (CC0).
- German and Italian: Kim, Jonas, Lorenzo and Chiara, names given here, are
  clips of LibriVox volunteers reading public domain books, from the CML-TTS
  dataset (Oliveira et al., 2023, "CML-TTS A Multilingual Dataset for Speech
  Synthesis in Low-Resource Languages", arXiv:2306.10097), licensed CC BY 4.0,
  as published in [ylacombe/cml-tts](https://huggingface.co/datasets/ylacombe/cml-tts)
  at commit `48aedd7a8ea08efc75cae3e81fbefa9720df0812`, test split. The
  dataset asks that no one attempt to identify its speakers.

## Use

As the upstream authors ask: do not use these voices to impersonate people or
to present generated audio as genuine recordings of real people or events.

## Licence

The model files are licensed
[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The speaker
recordings are CC0 (Greek, Spanish, French) or CC BY 4.0 (German, Italian), as
listed above.
