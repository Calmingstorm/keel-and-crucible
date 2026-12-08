# Client evidence for PR #5

The new in-world captures use the `bf5e780da` build of `8.0.0-kc.2` in disposable Minecraft 1.21.1 / NeoForge 21.1.248 clients. The tested JAR's SHA-256 is `8d5c42efc72c7c2374fe5170121b2d65cf255011b01ab1eed610eb4d5594d064`; `tools/check-release.py` verified all 901 replacement resources. The earlier development-client screenshot is identified separately below.

## The original machine screenshot

[Full `latest.log`](original-client.log) from the client that produced [the original in-world screenshot](../in-world.png). [Line 4621](original-client.log#L4621) records `2026-11-24_16.03.54.png`; its SHA-256 (`1b2405ba2037039e8e53e14c3c773b4fa5dd1a0073b50a7c17be0ae61c112974`) matches the checked-in PNG. The log has 4,640 lines, SHA-256 `c4d880b7c237013f8adf0f0c831e1212cec91a47000091806f2ce17e203ba2ae`. This was a development-client snapshot; all 11 GLSL files in its processed resources match the PR.

```sh
grep -niE 'shader|glsl|could(n.t| not) (compile|link)|program link' original-client.log
```

One result, [line 298](original-client.log#L298): Minecraft's `rendertype_entity_translucent_emissive` could not find sampler `Sampler2`. That is a vanilla sampler warning, not a compiler or linker failure, and not GT's `rendertype_entity_bloom`. There are no shader compilation, link or post-chain load errors. The original run initialized OpenAL on `No Output`; it is **not** the audibility test.

## Bloom on a lit overlay

All four lamps are lit. The **left** blocks opt into bloom; the **right** blocks are the same colors with per-block bloom switched off. The bordered orange lamp uses `orange_on` plus the `orange_bloom` overlay. Three separate client launches used the same world, camera and lighting; only `client.bloom.type` changed. Click the frames to compare the full native captures.

| UNREAL | UNITY | DISABLED (control) |
| --- | --- | --- |
| [![Unreal bloom](unreal-on.png)](unreal-on.png) | [![Unity bloom](unity-on.png)](unity-on.png) | [![Global bloom disabled](disabled-off.png)](disabled-off.png) |
| [Client log](bloom-unreal.log) | [Client log](bloom-unity.log) | [Client log](bloom-disabled.log) |

On the left orange face, mean green in the same 45 × 46 pixel patch rose from **119** (disabled) to **168** (Unity) and **205** (Unreal). The matching patch on the right stayed **116** in all three frames. Unity's glow is mostly on the face at this scale. Unreal runs the eight blur passes and Unreal composite; Unity runs downsampling, upsampling and its own composite. These are final frames, not individual pass readbacks. Both core shaders loaded without a compile or link error; the lamps exercise the block draw path, not a separate entity draw.

## Standalone black-hole fragment

There is a `black_hole.fsh` in the JAR, but no matching reference in this fork's runtime source, shader JSON or generated resources. It is not a pass of either bloom chain. To test the file rather than claim a gameplay effect, we extracted it from the `bf5e780da` release build unchanged and linked it with a GLSL 1.40 fullscreen-triangle vertex stage. The offscreen OpenGL 3.3 draw on an RTX 4070 Ti returned `GL_NO_ERROR`. With a flat RGB `(38,52,70)` input, the corner retained that color, the central pixel was black, and the rim reached red 255. This is the framebuffer readback, **not** a Minecraft screenshot.

![Standalone black-hole fragment: dark center, orange rim and a tilted accretion belt](black-hole.png)

## Material sets in daylight

**Columns:** lead (dull), nickel (metallic), platinum (shiny), ruby (gem). **Rows:** storage block, raw ore block, ore in ordinary stone. Native client screenshot in clear, fixed daylight (time 2000).

![Daylight material comparison with each storage block directly above its raw block and its ore](material-sets-daylight.png)

The similarities are real. Nickel storage inherits the dull model, but raw nickel uses the metallic `raw_ore_block_secondary`. Platinum storage and raw platinum use the shiny secondary. Ruby storage inherits emerald, raw ruby inherits shiny, and its ore uses diamond layers. The [resolved models and textures](resolved-models.tsv) identify the files actually used by each block.

![In the foreground: GT iron, copper and gold ores above their vanilla equivalents, with plain stone at right](iron-copper-gold-daylight.png)

In the foreground, left to right: iron, copper, gold, plain stone. The upper three ores are `gtceu:` blocks; the lower three are vanilla controls. The fork uses vanilla storage and raw blocks for those three metals, so they would not test the replacement layers. No missing-texture checkerboard was visible in either lineup.

## A running machine, not a sound preview

[Listen to the LV macerator (FLAC, 11 seconds)](macerator.flac): 2 seconds idle, 7 seconds working, 2 seconds idle again. Those are excerpts of the client's actual OpenAL output, not the `.ogg` asset played separately. No `/playsound` or physical microphone was used. The [full client log](macerator-client.log) records the wave output device at [line 177](macerator-client.log#L177), `WORKING` at [line 262](macerator-client.log#L262), and `IDLE` with eight obsidian dust in the output at [lines 274–275](macerator-client.log#L274-L275).

The working window measured **−25.07 dBFS RMS** (peak −10.25); both idle controls were digital silence. A half-second segment of the packaged `macerator.ogg` matched the recorded loop at **r = 0.9993**. Separately, Minecraft's `JOrbisAudioStream` decoded [all 40 packaged Vorbis files](sound-decode.tsv) through end-of-stream into finite, non-silent mono PCM. That includes `pump.ogg`, which has no standalone entry in `gtceu:sounds.json`.

```sh
grep -niE 'failed to load sound|cannot (load|play).*sound|unable to (load|play).*sound|\b(ogg|vorbis)\b|failed to decode' macerator-client.log
```

No matches. This is not a claim of a warning-free client: the log also contains two vanilla missing-event warnings and 39 missing GT subtitle translations. The subtitle keys in `sounds.json` start with `subtitle.gtceu.`; the English translations start with `gtceu.subtitle.`. That mismatch predates the asset replacement and concerns the captions, not decoding or playback.
