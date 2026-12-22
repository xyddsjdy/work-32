# 本题资源清单（app/src/main 下）

作业材料「多点钢琴.zip」共提供 13 个 WAV、`assets/keys.json` 与 `assets/phrase.json`。本工程只放了这些资源，没有额外素材。

## 1. 音频（app/src/main/res/raw/，13 个，全部在 Git 里）

13 个文件均为 16bit PCM WAV：11025Hz、单声道、data 段 44096 字节，文件 44,144 字节，自然衰减 2 秒。为控制仓库体积、便于评审侧读取，采样率由作业包的 22050Hz 按 2:1 抽取到 11025Hz（成对采样求均值，音高与 2 秒时长不变，仅高频谐波略减），因此字节数与原始包不同，但音名、音高、时长与包内一致。

“实测基频”由 JVM 单测 `KeySamplePitchTest` 用归一化自相关直接分析 WAV 采样得到，可复现：
`./gradlew testDebugUnitTest --tests "*KeySamplePitchTest"`。

| 文件 | 音名 | 字节数 | 标注基频 | 实测基频 | 偏差 | SHA-256 |
| --- | --- | --- | --- | --- | --- | --- |
| `key_c4.wav` | C4 | 44144 | 261.63 | 261.70 | 0 音分 | `87ce9d50a9014c72d78dcd997fb9d615477d4f31a7f7d2cc756cf02b0f919f25` |
| `key_cs4.wav` | C#4 | 44144 | 277.18 | 277.24 | 0 音分 | `c4948fc9947b8296b514ba83bd74bdaa764e20dc74cd5cd012f15c6d1354140d` |
| `key_d4.wav` | D4 | 44144 | 293.66 | 293.73 | 0 音分 | `dfbf2481a8c30fd2ae9b6ee988691184254cd198f439c98e8f7f7c8a8846e524` |
| `key_ds4.wav` | D#4 | 44144 | 311.13 | 311.22 | 0 音分 | `27a210a0bf6d8e966e720553572c09fde5cb09b56996fa48f8176f5e1e3e01da` |
| `key_e4.wav` | E4 | 44144 | 329.63 | 329.73 | 1 音分 | `0501a6f57b14033727f6f7d7ba63b7af05da92cd45c8545f958dd7f1aff8e2d0` |
| `key_f4.wav` | F4 | 44144 | 349.23 | 349.30 | 0 音分 | `f41ba80105cda26a901d3d91749dc17ccf086c1a9243df84d4cebe43b7e4797a` |
| `key_fs4.wav` | F#4 | 44144 | 369.99 | 370.04 | 0 音分 | `556844da7ef6ac4ced10cbd7e9dc71354b0b3fc795401f879c298690c3090d0a` |
| `key_g4.wav` | G4 | 44144 | 392.00 | 392.13 | 1 音分 | `68771b374be1b5180f29be15982e1654212d4ec6d6674cd23b7f88293440627b` |
| `key_gs4.wav` | G#4 | 44144 | 415.30 | 415.38 | 0 音分 | `3b88731ac5891a793da99b38f1c54faeeb379dd68fd8fddcb15573d44fdac2d9` |
| `key_a4.wav` | A4 | 44144 | 440.00 | 440.13 | 1 音分 | `bb9a656a50987b96fd13100b59b2fa86acca50a4cd68015f640ac3ec6d7ce015` |
| `key_as4.wav` | A#4 | 44144 | 466.16 | 466.18 | 0 音分 | `4fb47a848224056a1b8518aff3742cb9e8c6526499a70844f221afd9a80da22c` |
| `key_b4.wav` | B4 | 44144 | 493.88 | 494.13 | 1 音分 | `88c85ef1e96ed4153409af77e632287366042841416a71de69930757cc6890f4` |
| `key_c5.wav` | C5 | 44144 | 523.25 | 523.41 | 1 音分 | `67dd1b0f015e4ca588d7bcecf0b94b92cadfadb26f5c993354f2cd98a83bff13` |

WAV 是二进制文件，评审侧如需确认“确实已提交”，可在仓库根执行：

```bash
git ls-tree -l HEAD app/src/main/res/raw                    # 13 个 blob，各 44144 字节
git cat-file -s HEAD:app/src/main/res/raw/key_c4.wav        # 44144
git cat-file blob HEAD:app/src/main/res/raw/key_c4.wav | head -c 12 | xxd   # 52494646 ... 57415645
sha256sum app/src/main/res/raw/key_*.wav                     # 与上表比对
```

文件头固定为 `RIFF`（52 49 46 46）+ 长度 + `WAVE`（57 41 56 45），`fmt ` 块 `audioFormat=1`、`channels=1`、`sampleRate=11025`、`bitsPerSample=16`。

## 2. 键位表（app/src/main/assets/keys.json）

13 条记录，字段 `note`（音名）、`raw`（res/raw 资源名）、`hz`（频率）、`midi`。`s` 表示升号，例如 `key_cs4` = C#4。`KeyTable.rawResIdOf(String)` 用 13 个 `R.raw` 常量静态映射到资源；资源缺失时该键置灰并提示，而不是崩溃。

## 3. 自测乐句（app/src/main/assets/phrase.json）

6 个音符事件（相对毫秒）：

| 音名 | startMs | endMs |
| --- | --- | --- |
| C4 | 0 | 800 |
| E4 | 0 | 500 |
| G4 | 0 | 700 |
| C#4 | 1000 | 1350 |
| D4 | 1400 | 1700 |
| C5 | 2000 | 2900 |

对应自测观察点：开头三音同时亮 → 500ms 松 E4 → 700ms 松 G4 → 800ms 松 C4；半速时全部 ×2，C5 在第 4 秒按下。
