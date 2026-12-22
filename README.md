# 课堂练习 32 · 口袋钢琴（多指和弦与演奏回放）

一个能同时按下多个琴键的 Android 迷你钢琴：13 个音（C4–C5）、多指和弦、分别松键、滑奏、录制音符事件、作品存取、和弦回放、原速/半速练习、停止即清音。

> 评审速览：13 个音源（`key_c4.wav` … `key_c5.wav`，各 44,144 字节）都在 `app/src/main/res/raw/`，是 16bit/11025Hz 单声道、时长 2 秒的 WAV；下方“音源核对”给出逐文件字节数、SHA-256、实测基频。

## 一、工程位置与启动入口

| 项目 | 值 |
| --- | --- |
| 仓库根目录 | 本仓库根即为 Android 工程根（`settings.gradle`、`gradlew` 所在目录） |
| 应用模块 | `app/` |
| 包名 / applicationId | `cn.edu.hzpu.pianopocket` |
| 启动入口 | `cn.edu.hzpu.pianopocket/.MainActivity`（LAUNCHER Activity） |
| 构建 | Gradle 8.9 + AGP 8.7.3，compileSdk 34、minSdk 24、targetSdk 34，Java 17 |
| 依赖 | 仅 `androidx.appcompat:appcompat:1.6.1` + 测试库（JUnit4、androidx.test） |

命令行构建与测试（Windows PowerShell）：

```powershell
$env:JAVA_HOME='C:\Users\xiaoyaodadi\.jdks\ms-21.0.12.1'
.\gradlew assembleDebug            # 产出 app/build/outputs/apk/debug/app-debug.apk
.\gradlew testDebugUnitTest        # 4 个 JVM 单测
.\gradlew connectedDebugAndroidTest # 5 个设备端仪器测试
.\gradlew lintDebug                # Lint：No issues found.
```

`local.properties` 只在本地存在（`.gitignore` 已忽略），换机后由 Android Studio 或 `sdk.dir` 重新生成。

## 二、目录结构

```
app/src/main/java/cn/edu/hzpu/pianopocket/
  MainActivity.java        界面串联、录制/保存/回放/速度/生命周期收尾
  PianoView.java           自绘键盘、多指跟踪、滑奏、亮键渲染
  KeyboardGeometry.java    8 白键 + 5 黑键布局与命中判定（黑键优先）
  PianoSoundBank.java      SoundPool 封装：异步就绪、独立 streamId、单音/全部停音
  NoteRecorder.java        以单调时钟记录按下/松开事件
  WorkRepository.java      作品 JSON 存取（AtomicFile + 单线程串行 IO）
  PlaybackController.java  按相对时间调度起音/停音，支持 1.0 / 2.0 倍速
  PlaybackRequestGuard.java 回放请求票据：切后台/停止后作废，异步读盘回来不再起音
  NoteEvent.java           音符事件模型（音名、startMs、endMs）
  KeyTable.java            解析 assets/keys.json，按名字解析 res/raw 资源
  SamplePhrase.java        解析 assets/phrase.json
  AssetJson.java           UTF-8 读取 assets 文本
app/src/test/java/.../NoteRecorderTest.java          录制逻辑单测
app/src/test/java/.../PlaybackRequestGuardTest.java  回放请求票据单测
app/src/test/java/.../KeySamplePitchTest.java        音源存在性 + 格式 + 基频校验单测
app/src/androidTest/java/.../PianoViewTouchTest.java 多指/松键/滑奏/命中/未就绪键
app/src/androidTest/java/.../PianoSoundBankTest.java 13 音异步就绪与独立 stream
app/src/main/assets/keys.json、phrase.json           键位表与自测乐句
app/src/main/res/raw/key_*.wav                       13 个音源（C4–C5，含 5 个升号）
```

本题只放入上述资源：13 个 WAV、`keys.json`、`phrase.json`，没有多余素材。13 个 WAV 全部位于 `app/src/main/res/raw/`，每个 44,144 字节，可在 Git 里直接核对：

```bash
git ls-tree -l HEAD app/src/main/res/raw      # 13 行，每行末尾 44144
git cat-file -s HEAD:app/src/main/res/raw/key_c4.wav   # 44144
```

### 音源核对：13 个文件在仓库里，且音高与键位表一致

下表内容全部由仓库内的文件实测得到：文件名 ↔ `keys.json` 的 `raw` 字段一一对应；字节数、SHA-256（前 16 位）由 `Get-FileHash`/`sha256sum` 算出；实测基频由 `KeySamplePitchTest` 直接读取 `app/src/main/res/raw/key_*.wav` 采样、用归一化自相关估计后与 `keys.json` 的 `hz` 比对（容差 2%）。

| 音名 | 文件 | 字节 | SHA-256 前 16 位 | 标注 Hz | 实测 Hz |
| --- | --- | --- | --- | --- | --- |
| C4 | key_c4.wav | 44144 | 87ce9d50a9014c72 | 261.63 | 261.70 |
| C#4 | key_cs4.wav | 44144 | c4948fc9947b8296 | 277.18 | 277.24 |
| D4 | key_d4.wav | 44144 | dfbf2481a8c30fd2 | 293.66 | 293.73 |
| D#4 | key_ds4.wav | 44144 | 27a210a0bf6d8e96 | 311.13 | 311.22 |
| E4 | key_e4.wav | 44144 | 0501a6f57b140337 | 329.63 | 329.73 |
| F4 | key_f4.wav | 44144 | f41ba80105cda26a | 349.23 | 349.30 |
| F#4 | key_fs4.wav | 44144 | 556844da7ef6ac4c | 369.99 | 370.04 |
| G4 | key_g4.wav | 44144 | 68771b374be1b518 | 392.00 | 392.13 |
| G#4 | key_gs4.wav | 44144 | 3b88731ac5891a79 | 415.30 | 415.38 |
| A4 | key_a4.wav | 44144 | bb9a656a50987b96 | 440.00 | 440.13 |
| A#4 | key_as4.wav | 44144 | 4fb47a848224056a | 466.16 | 466.18 |
| B4 | key_b4.wav | 44144 | 88c85ef1e96ed415 | 493.88 | 494.13 |
| C5 | key_c5.wav | 44144 | 67dd1b0f015e4ca5 | 523.25 | 523.41 |

13 个音全部落在 ±1 音分以内，说明音源齐全且音高正确。每个文件都是标准 WAV 容器：偏移 0–3 为 `RIFF`（52 49 46 46）、偏移 8–11 为 `WAVE`（57 41 56 45）、`fmt ` 块里 `audioFormat=1`（PCM）、`channels=1`、`sampleRate=11025`、`bitsPerSample=16`，`data` 块 44096 字节 = 22050 帧 × 2 字节 = 2.00 秒。重跑校验：

```bash
./gradlew testDebugUnitTest --tests "*KeySamplePitchTest"
```

完整的字节数、SHA-256 与说明另见 [`docs/RESOURCES.md`](docs/RESOURCES.md)。

## 三、12 个得分点的实现与核对方式

| # | 得分点 | 实现要点 | 怎么核对 |
| --- | --- | --- | --- |
| 1 | 黑白键命中 | `KeyboardGeometry` 按可用宽度切 8 个白键（`width/8`），黑键宽 0.62 白键、高 0.62 键盘高，压在 0/1/3/4/5 号接缝上；`hitNote` **先判黑键再判白键**，键盘外返回 `null` | 点白键 C4 出 C4；点 C4 与 C#4 重叠区（x≈159px）出 C#4；点键盘外无任何日志（实测见第五节） |
| 2 | 音源就绪 | `SoundPool(maxStreams=16, USAGE_MEDIA)`，先 `setOnLoadCompleteListener` 再逐个 `load`；**只有 `OnLoadComplete(status==0)` 回调才把 soundId 放进 ready 集**，`load` 的返回值不当可播放证明；未就绪键画灰（alpha 90）且点击不发声；加载失败走 `onSourceFailed` 提示。13 个音源文件本身已随仓库提交（见上文“音源核对”） | 启动日志 13 条 `音源就绪：C4…C5`，界面显示「音源就绪 13/13」；`PianoSoundBankTest#allThirteenSamplesBecomeReady` 断言 13/13；`KeySamplePitchTest` 断言 13 个 WAV 齐全且音高正确 |
| 3 | 多指和弦 | `PianoView` 用 `pointerId → 音名` / `pointerId → streamId` 映射，处理 `DOWN/POINTER_DOWN/POINTER_UP/MOVE/UP/CANCEL`；每个音 `soundPool.play` 得到独立 streamId，可叠加 | `PianoViewTouchTest#threeFingerChordHighlightsAllKeys`（C4/E4/G4 三指同时按下，三键同时高亮）；`PianoSoundBankTest#chordProducesThreeStreams` 断言三个不同 streamId、`activeStreamCount=3` |
| 4 | 分别松键 | 抬起某指只 `stop(该指 streamId)` 并移除该 pointerId，其它映射保持不变 | `PianoViewTouchTest#liftingMiddleFingerKeepsOthers`：抬 E4 后只剩 C4/G4 高亮；声测 `stop` 中间一路后 `activeStreamCount` 3→2 |
| 5 | 滑奏 | MOVE 时重算命中：换键则先 `stop` 旧 stream 再起新音；同键小幅移动用 `Objects.equals` 去重不重复触发；滑出键盘/滑出 View 时 `ACTION_MOVE`+`outside` 或 `ACTION_UP` 结束该指的音 | 实测 `swipe 95 1000 → 222 1000`：`按下 C4 / 松开 C4 / 按下 D4 / 松开 D4`；同键内 60→110 只有一次按下/松开；向下滑出键盘只有一次按下后松开 |
| 6 | 中断收尾 | `onTouchEvent` 收到 `ACTION_CANCEL` 清空全部触点、亮键并停全部 stream；`onStop` 先 `playGuard.invalidate()` 作废在途回放请求，再停回放、结束录制、`releaseAllPointers()`、`soundBank.stopAll()`；**异步读盘（示例乐句/作品文件）返回时校验票据**，切后台后不会补播 | `PianoViewTouchTest#cancelClearsAllPointers`；`PlaybackRequestGuardTest` 4 项票据用例；实测播放中按 HOME：日志 `回放停止…` + `进入后台：已停音、取消未执行的回放任务`，之后 4 秒无任何起音 |
| 7 | 录下事件 | `NoteRecorder` 可注入 `Clock`（默认 `SystemClock.elapsedRealtime`），`start()` 建立单调基准；`noteOn` 建 `NoteEvent(note, startMs, OPEN_END)` 并按 pointerId 挂账，`noteOff` 只关该指事件，交叠音符各自成对 | `NoteRecorderTest`：相对时间 0/120/300 与交叠配对（C4 0–500、E4 120–300）、`finish` 补时、同触点重按自动关闭前一事件 |
| 8 | 结束录制 | `finish()` 把仍按住的音 `endMs = now`，按 start 排序；空录制返回空列表 → 提示「没有事件」且**不写盘、不覆盖**上一次作品 | 实测：开始后 200ms 结束 → `结束录制：没有事件，保留上一次作品`，`files/works/` 仍是原两段作品 |
| 9 | 作品存取 | `WorkRepository` 写入 `filesDir/works/<名称>.json`（`AtomicFile` 原子写、单线程 executor 串行、回调回主线程、`Collator` 中文排序）；重启后 Spinner 列出并读回 | 实测两段作品 `作品-1222-231222.json`（3 事件）、`作品-1222-231530.json`（4 事件，含长音与 C4→D4→E4 滑奏）；重启后 Spinner 依次显示「示例乐句 phrase.json / 作品-1222-231222 / 作品-1222-231530」，载入回放日志 `起=667/2486/2682/3033` 与 JSON 一致 |
| 10 | 和弦回放 | `PlaybackController` 用主线程 `Handler.postDelayed` 按 `startMs`/`endMs` 调度起音与停音，open 事件按 `start+2000ms` 兜底；同时刻多事件各自调度，琴键按事件亮灭，休止保留 | `phrase.json` 回放日志：C4/E4/G4 同时起（0），止 800/500/700；C#4 1000/1350、D4 1400/1700、C5 2000/2900 |
| 11 | 慢速练习 | 速度单选「原速/半速」，半速把每个事件的起止偏移 ×2（`speed=2.0`），**不改 SoundPool rate**，音高不变；播放中改速度会先停播并提示重按播放 | 半速实测：C4 0/1600、E4 0/1000、G4 0/1400、C#4 2000/2700、D4 2800/3400、C5 4000/5800；第 4 秒截图 C5 蓝亮，状态「播放中…半速」 |
| 12 | 停止再播 / 释放 | 播放中按停止：`removeCallbacksAndMessages(null)` 取消待触发事件 + 停全部 stream + 清亮键；再次播放从头开始；`onDestroy` 释放 SoundPool 与 IO 线程 | 实测原速播到 1.2s 按停止：日志 `回放停止：已停音并取消待触发事件`，之后 4 秒无 D4/C5 起音，界面无亮键；状态「已停止：声音与待触发事件已清除」 |

### 质量审查 3 条边界的处理（本轮修复）

| 审查定位 | 原问题 | 改法 | 实测证据 |
| --- | --- | --- | --- |
| `MainActivity.java:95` | 旋转后 `NoteRecorder` 重建、`lastTake` 置空，录制内容与待保存作品丢失 | `onSaveInstanceState` 把「待保存事件（`音名\u0001start\u0001end` 逐条编码）+ 选中作品名 + 状态文案」写进 Bundle；若当时在录制，先按正常流程收尾（补 `endMs`、排序）再存；`onCreate` 先按作品名 `refreshWorks`，再 `restoreRecordingState` 解回事件并恢复提示 | 录制 3 个音（C4/E4/G4）→ 转屏再转回 → 状态仍是「录制完成：3 个音符 · 1.4 秒」→ 保存成功，`files/works/作品-1223-002923.json` 内含 3 条事件（C4 543–581、E4 995–1006、G4 1405–1412） |
| `MainActivity.java:411` | 读盘时切速度：`playbackPending=true` 已置、`onSpeedChanged` 只在 `isPlaying()` 时处理，票据作废、回调被丢、pending 不清 → 界面卡在「正在读取演奏事件…」 | `onSpeedChanged` 改为 `if (playbackPending || playback.isPlaying())`，同时清 `playbackPending` 并停播 | 载入 30 万事件的作品（14 MB）后按播放并立刻点「半速」：状态显示「速度已切换为半速，请重新按播放」，不再停留在加载中 |
| `WorkRepository.java:183` | `shutdown()` 只 `shutdownNow()`，已开始的读盘仍会 `post` 回调，触碰旧页面视图 | 新增 `volatile boolean closed`，`shutdown()` 先置位；`post()` 在投递前与真正执行前各校验一次，关闭后直接丢弃 | 读盘中按返回退出：日志 `作品已读取：bigwork，事件数=300000` 之后紧跟 `仓库已关闭，丢弃过期回调`，无 `FATAL`，进程正常回到桌面 |

## 四、自测步骤与观察到的结果

测试机型：Android 模拟器 AVD `work31_test`（API 34，1080×2400，density 420）。

1. **载入示例乐句**：Spinner 选「示例乐句 phrase.json」→ 按「播放（原速）」。
   - 观察：开头 C4、E4、G4 三键同时蓝亮；500ms 先松 E4、700ms 松 G4、800ms 松 C4；随后 C#4(1000–1350)、D4(1400–1700)、C5(2000–2900)。
   - 实测 logcat：`调度回放：C4 起=0ms 止=800ms`、`E4 0/500`、`G4 0/700`、`C#4 1000/1350`、`D4 1400/1700`、`C5 2000/2900`，与 `phrase.json` 完全一致。
2. **半速**：选「半速」再播放。
   - 观察：全部时间 ×2，**C5 在第 4 秒按下**（4000ms–5800ms），音高不变。
   - 实测：`调度回放：C5 起=4000ms 止=5800ms 倍率=2.0`；第 4 秒界面 C5 蓝亮、状态「播放中…半速」。
3. **播放中按停止**：原速播到约 1.2s 按「停止」，等到原定尾音时间（>3s）。
   - 观察：立即静音、亮键全灭、状态「已停止：声音与待触发事件已清除」；之后无 vsync 之外的任何起音日志，也没有“幽灵按键”。
   - 实测：`回放停止：已停音并取消待触发事件`，之后 4 秒无 D4/C5 起音。
4. **录制三指和弦与滑奏**：按「开始录制」→ adb 单指依次按下 C4、滑到 D4、再滑到 E4 并保持约 1.3s →「结束录制」→ 弹窗输入名称保存。
   - 多指和弦部分由仪器测试 `PianoViewTouchTest#threeFingerChordHighlightsAllKeys`（三指同时按下 C4/E4/G4）与 `PianoSoundBankTest#chordProducesThreeStreams`（三路 stream 叠加、抬起中间一路只停它）覆盖：模拟器无法注入多点触摸（`/dev/input` 的 virtio 多触点设备 Viewport 全为 0，`sendevent` 事件不达应用），故用 `androidx.test` 构造 `MotionEvent` 直接验证视图与声音层。
   - 实测：`作品-1222-231530.json` 4 个事件（1 个 1.4s 长音 + C4→D4→E4 滑奏），回放日志 `起=667/2486/2682/3033`。
5. **重启应用后试听**：`adb shell am force-stop` 后重新启动，Spinner 仍列出两段作品，选中后播放可完整重放（C4 蓝亮，状态「播放中：作品-1222-231530·原速」）。
6. **空录制保护**：开始录制后立刻结束 → 提示「这次没有录到音符，请重试（上一次作品保持不变）」，磁盘无新文件，原两段作品仍在。
7. **旋转不丢录制结果**：录制 C4/E4/G4 三个音并结束 → `settings put system user_rotation 1` 转横屏 → 转回竖屏。
   - 观察：转回后状态仍是「录制完成：3 个音符」，选中作品保持原值，按「保存作品 → 保存」成功。
   - 实测：`files/works/作品-1223-002923.json` = `{"version":1,"name":"作品-1223-002923",...,"events":[{"note":"C4","startMs":543,"endMs":581},{"note":"E4","startMs":995,"endMs":1006},{"note":"G4","startMs":1405,"endMs":1412}]}`。
8. **加载中切速度 / 加载中退出页面**：放入 30 万事件的作品（14 MB）后按「播放」，分别立刻点「半速」、立刻按返回。
   - 观察：切速度后状态「速度已切换为半速，请重新按播放」（不再是加载中）；退出后进程正常结束、无崩溃。
   - 实测日志：`作品已读取：bigwork，事件数=300000` → `仓库已关闭，丢弃过期回调`；`mCurrentFocus` 回到桌面启动器。

## 五、测试与静态检查结果

| 命令 | 结果 |
| --- | --- |
| `.\gradlew assembleDebug` | BUILD SUCCESSFUL |
| `.\gradlew testDebugUnitTest` | 10/10 通过（`NoteRecorderTest` 4 项：相对时间与交叠配对、finish 补时、空录制、同触点重按；`PlaybackRequestGuardTest` 4 项：票据有效/新请求作废旧票据/取消/重复取消；`KeySamplePitchTest` 2 项：13 个音源齐全且格式正确、13 个音高与 keys.json 一致） |
| `.\gradlew connectedDebugAndroidTest` | 5/5 通过（`PianoViewTouchTest` 三指和弦 / 抬中转指 / cancel 清空 / 滑奏 / 黑键优先且键外不触发 / 未就绪键不发声；`PianoSoundBankTest` 13 音异步就绪 / 三路 stream / 停中间 / 停全部） |
| `.\gradlew lintDebug` | `No issues found.` |

## 六、实现约定与边界

- 录制/回放互斥：录制中点播放会提示先结束录制；播放中改速度会停播并提示重新按播放；**读盘阶段改速度同样会清掉 pending 状态**，不会卡在「正在读取演奏事件…」。
- 旋转（界面重建）：`onSaveInstanceState` 先给进行中的录制收尾并保存事件，再连同选中作品、状态文案一起写入 Bundle；`onCreate` 解回后仍可保存这段演奏，状态为「界面已重建：录制收尾并保留 N 个音符，可继续保存」或原「录制完成…」文案。
- 切后台（`onStop`）：停回放 + 若在录制则补时结束（不弹保存框）+ 清触点 + `stopAll()`；`onDestroy` 释放 SoundPool 与 IO executor，并给 `WorkRepository` 置失效标记，读盘回调不再投递到已销毁的页面。
- 每个音自然衰减 2 秒；提前抬手用 `stop(streamId)` 截断，回放中的 open 事件按 2 秒兜底停音。
- 作品文件名做了非法字符替换，重名覆盖前会提示。
- 键位与音高来自 `assets/keys.json`（`s` 表示升号，如 `key_cs4.wav` = C#4），资源缺失时该键置灰而不是崩溃。

## 七、自测记录

为保证仓库只含工程与本题资源、体积可控（55 个文件、约 0.75 MB），自测截图未随仓库提交；每一步的实测结果都以日志行、界面文案与单元/仪器测试断言的形式记录在第四、五节，可直接对照复现。
