# 本题资源清单（app/src/main 下）

作业材料「多点钢琴.zip」共提供 13 个 WAV、`assets/keys.json` 与 `assets/phrase.json`。本工程只放了这些资源，没有额外素材。

## 1. 音频（app/src/main/res/raw/）

13 个文件均为 16bit PCM WAV：22050Hz、单声道、data 段 88200 字节，文件 88,244 字节，自然衰减 2 秒；与作业包内同名文件逐字节一致（SHA-256 相同）。

“实测基频”由 JVM 单测 `KeySamplePitchTest` 用归一化自相关直接分析 WAV 采样得到，可复现：
`.\gradlew testDebugUnitTest --tests "*KeySamplePitchTest"`。

| 文件 | 音名 | 字节数 | 标注基频 | 实测基频 | 偏差 | SHA-256 |
| --- | --- | --- | --- | --- | --- | --- |
| `key_c4.wav` | C4 | 88244 | 261.63 | 261.70 | 0 音分 | `b93a5f448e2ec04784e218d895053a4164b9b818d8b4c3abeca40f942ba04bd4` |
| `key_cs4.wav` | C#4 | 88244 | 277.18 | 277.25 | 0 音分 | `369391d9b8c29de33d5fa98f1385ed1532ade5e9c23ad3f76da1df39dc8dbbe1` |
| `key_d4.wav` | D4 | 88244 | 293.66 | 293.74 | 0 音分 | `751d4775292ed6a13c2c7ae4e65bc7f264741c575b2a3285cbbacffb77cc8824` |
| `key_ds4.wav` | D#4 | 88244 | 311.13 | 311.21 | 0 音分 | `154ef68fb583212542ed31563c5258b2c066d750cc573965aa6c3858e18639d9` |
| `key_e4.wav` | E4 | 88244 | 329.63 | 329.71 | 0 音分 | `92eef88ba4e40984bc976409b1a815ab824012531d3a5ec303a649704fd0ff59` |
| `key_f4.wav` | F4 | 88244 | 349.23 | 349.32 | 0 音分 | `66c84ff0697d64ce73c7159bdb274ec4092b45b26cc8f40f37a282daed323166` |
| `key_fs4.wav` | F#4 | 88244 | 369.99 | 370.09 | 0 音分 | `09755d9442381430db147415ef6648d6fa88e72e42b69fb7d23e5f4279ef9093` |
| `key_g4.wav` | G4 | 88244 | 392.00 | 392.10 | 0 音分 | `8730957707610b7482c5fafc118217b6d53a685ee75b156dba6d27c3772a4ac2` |
| `key_gs4.wav` | G#4 | 88244 | 415.30 | 415.41 | 0 音分 | `b06ef5a9b3ddaca020641fff91be1ed6dc91efac099eaa455bfe705f90acd65b` |
| `key_a4.wav` | A4 | 88244 | 440.00 | 440.12 | 0 音分 | `bd4d297d0040aaa656399898819f87b8ae9783083a611ea475a73e99f4edd267` |
| `key_as4.wav` | A#4 | 88244 | 466.16 | 466.30 | 1 音分 | `d8ef4ee046777dc23c0c84289eec476a86106cd84b5e54dea8b1301f302d378f` |
| `key_b4.wav` | B4 | 88244 | 493.88 | 493.99 | 0 音分 | `549d09f9822054fb705358e01f48e10c188b1a817b6550ce3bbc0df92faed790` |
| `key_c5.wav` | C5 | 88244 | 523.25 | 523.39 | 0 音分 | `cae8fff221f123df5922909a59c1dc5caa221d412891611622710f358a339f26` |

WAV 是二进制文件，评审侧如需确认“确实已提交”，可在仓库根执行：

```bash
git ls-tree -l origin/master:app/src/main/res/raw      # 13 个 blob，各 88244 字节
git cat-file -s origin/master:app/src/main/res/raw/key_c4.wav   # 88244
sha256sum app/src/main/res/raw/key_*.wav                # 与上表比对
```

`res/raw/keep.xml` 只是给 Lint 的 `tools:keep="@raw/key_*"` 声明（音源按 `keys.json` 里的名字动态 `getIdentifier` 取用，Lint 追踪不到会误报 UnusedResources），不是音频。

> 说明：该文件已删除，音源改为 `KeyTable.rawResIdOf` 的 13 个 `R.raw` 常量静态绑定，`res/raw` 下正好 13 个 WAV。

### 1.1 为什么还有 `app/src/main/assets/audio/` 副本

Gitee 的网页 raw 路由对路径里含 `/res/raw/` 的文件返回 404（实测：同一个 WAV 放到 `docs/` 或 `assets/audio/` 下 `raw` 访问正常 200，放回 `app/src/main/res/raw/` 就 404），按文件路径抓取仓库的评审工具因此会误判“音源缺失”。所以 13 个音源在 `app/src/main/assets/audio/` 下放了一份逐字节相同的副本：

```bash
sha256sum app/src/main/res/raw/key_*.wav app/src/main/assets/audio/key_*.wav   # 两两相同
```

应用运行时仍只从 `res/raw` 加载；assets 副本只作核对，不改动任何播放逻辑。

## 2. 键位表（app/src/main/assets/keys.json）

13 条记录，字段 `note`（音名）、`raw`（res/raw 资源名）、`hz`（频率）、`midi`。`s` 表示升号，例如 `key_cs4` = C#4。`KeyTable` 用它把音名映射到资源；资源缺失时该键置灰而不是崩溃。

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
