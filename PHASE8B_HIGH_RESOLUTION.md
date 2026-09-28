# Phase 8B — Adaptive High Resolution OCR（V1 完成）

## Closeout 结论

- 正式 Resolution Mode 为 `AUTO`。候选尺寸来自当前后置 Camera 的实时 YUV 能力，不按品牌或宣传像素硬编码；优先尝试较高的实用分辨率，Preview + Analysis 无法绑定时逐档安全回退。Huawei P40 Pro 的 `4096×3072` 无法与当前用例组合绑定，回退后 `3840×2160` 稳定运行；这不意味着 `3840×2160` 适用于所有设备。
- 运行中以独立性能窗口检测持续过载，连续两个过载窗口才降档，降档后有 cooldown；同一 Search Session 不自动反复升档。Last Known Good 仅是按 Camera ID 保存的下次启动提示，每次仍重新查询真实候选；新 Session 可重新评估。Debug 可 Force Tier，Release 只使用 AUTO 且不展示 Tier 选择。
- Preview 与 ImageAnalysis 优先选择匹配的流宽高比，并在绑定后检查实际输出比例；这是此前 16:9 Analysis / 4:3 Preview 明显错位的修复。高分辨率 `3840×2160`、rotation `90°` 的中央目标红框已由 Huawei P40 Pro 人工确认落在目标区域。继续使用 CameraX 官方 `CoordinateTransform`；没有固定 offset、padding 或坐标矩阵调参。多个 Tier 的快速人工检查未再发现此前那种严重错位，但未逐档验证全部 23 个 Tier。
- 同一设备、相似实际 Far 条件下，旧 `640×480` 为 Match/No-match `11/91`、人工 `D`；本轮 AUTO `3840×2160` 独立 Segment 为 `217/0`、人工 `A`。测试者确认距离和屏幕字号大致相同，但没有测量物理距离或目标像素尺寸，且两段时长不同；这是强工程证据，不是严格实验室对照。结果支持低 ImageAnalysis 分辨率是此前 Far 瓶颈之一，不能证明它是唯一原因或推及所有手机。
- 保持 OCR interval `150 ms`、CameraX `KEEP_ONLY_LATEST`、AtomicBoolean 单 OCR Task；允许高分辨率 OCR 耗时较长，以可接受 Preview 和更好的远距离召回为优先。Small Text 未做 Phase 8B 正式复测，保留为后续真实场景回归；不能宣称已全部解决。此 V1 不逐档 Benchmark，也不实现 Multi-scale/Tiled OCR。

以下内容保留开发过程与原始证据；早期“候选”“待验证”描述是当时的阶段状态，以本 Closeout 结论及末尾真机复测为准。

Phase 8A 后续 Scenario 暂停。已有人工作用等级：`DISTANCE` Near `A`、Medium `A-`、Far `D`；`SMALL_TEXT` 约 `C-`（后者仅来自人工补充，尚无本轮可核实的独立 Segment 数值）。Far 的 Stop 后页面摘要为 OCR `102`、Match / No-match `11 / 91`、Failure `0`、Busy `0`。这些现象构成分辨率实验的动机，但不足以单独证明低分辨率是根因。

## 初版固定最高档候选的设备能力记录（历史）

- 查询对象：Huawei P40 Pro，当前默认后置 Camera 0；数据来自真机 `dumpsys media.camera` 的 Camera2 `availableStreamConfigurations` 和最小帧间隔，不依据宣传像素。
- 原实现未设置 ImageAnalysis 分辨率。CameraX 1.5.3 的 ImageAnalysis 默认目标为 `640×480`；既有真机 Frame 也为 `640×480`。
- Camera 0 的常规 `YUV_420_888`（format 35）输出尺寸包含 `640×480`、`1280×720`、`1280×960`、`1920×1080`、`2048×1536`、`3264×2448`、`3840×2160`、`4096×3072` 等；最高常规 YUV 输出为 `4096×3072`，该单流尺寸的报告最小帧间隔约 `33.33 ms`。该能力表**不保证**与 Preview 同时绑定时可取得同样尺寸或速率。
- JPEG still 输出最高 `8192×6144`。这不是连续 ImageAnalysis 候选；本阶段不使用 ImageCapture/JPEG 循环。
- 候选策略从当前后置 Camera2 `getOutputSizes(YUV_420_888)` 动态获取并按像素面积降序排列，首档请求 `4096×3072`。CameraX `ResolutionSelector` 使用常规输出模式、4:3 宽高比优先和 `ResolutionStrategy` 的目标尺寸及向下回退。实际尺寸必须以 `ImageAnalysis.resolutionInfo` 和收到的 `ImageProxy` 为准。
- 初版尚未显式修改 Preview 分辨率；后续已改为 Preview 跟随 Analysis Tier 的宽高比选择并检查实际输出，见 Closeout 结论。共享 ViewPort、CameraX CoordinateTransform、Bundled ML Kit、150 ms OCR 间隔、KEEP_ONLY_LATEST 与单 OCR Task 机制保持原状。

## 初版候选安装时的验证边界（历史）

离线 Build、Unit Test、Lint、Android Test APK 编译已通过；未运行 `connectedDebugAndroidTest`。已用 `adb install -r` 安装候选 Debug APK。高分辨率对正常距离、Far 和 Small Text 的效果仍须分别真机验证，不得根据能力表或构建成功宣称改善。

安装后已通过 ADB 启动 MainActivity，ParcelFinder 进程存活；但设备处于锁屏状态（Keyguard `showingAndNotOccluded=true`），系统通知遮罩覆盖前台窗口。因此 Preview、CameraX 实际绑定尺寸、OCR 输出及初步 OCR 耗时尚未得到验证；需人工解锁并打开 Camera Search 后继续基础确认。

## Adaptive Resolution 方向调整

上一节记录的是已保存到 `codex/phase8b-high-resolution` 的固定最高档候选。后续要求改为自适应完整帧分辨率，当前开发分支为 `codex/phase8b-adaptive-resolution`，不能把 `4096×3072` 当成最终产品固定值。

- 动态 Tier 来自当前后置 Camera 的常规 YUV 输出；过滤明显非实时的单流帧时长及 CameraX 常见比例，并按像素面积降序。首会话从最高档尝试，Preview + Analysis bind 失败就逐档回退。
- AUTO 用 5 秒性能窗口观察 OCR p50/p90、实际频率、收到的帧、Busy/Interval skipped 与 OCR failures；连续两个过载窗口才降一档，降档后有 12 秒 cooldown。同一 Search Session 不自动升档。Match/No-match **不参与**性能决策。
- 上次确认稳定的实际尺寸保存在本 App 的本地偏好中，以当前 Camera ID 为键；每次启动前仍核对真实候选。新的 Search Session 通常从该档位启动，每 24 小时最多向上试探一档。
- Rebind 时清空旧红框、Found 显示及 Stabilizer，并使旧 ImageAnalysis Frame 的异步 OCR 结果失效；新帧继续走相同的 CameraX 官方 CoordinateTransform。OCR interval 仍为 150 ms，ML Kit、Matcher、KEEP_ONLY_LATEST 和单 OCR Task 均不变。
- Debug Build 可选择 AUTO 或按当前设备列表动态显示的 Force Tier；Release 不显示手动控件。阈值是第一版安全默认值，仍需 P40 Pro 真机评估，不宣称理论最优。

## Huawei P40 Pro 第一轮自动基础确认

- 当前设备经上述过滤得到 `23` 个 YUV Tier，降序为：`4096×3072`、`3840×2160`、`3264×2448`、`3120×2340`、`3008×2256`、`3264×1840`、`2688×2016`、`2592×1952`、`2048×1536`、`1920×1080`、`1440×1080`、`1536×864`、`1280×960`、`1280×720`、`960×720`、`960×540`、`720×540`、`640×480`、`736×412`、`640×360`、`544×408`、`480×360`、`320×240`。这些来自后置 Camera 0 的 YUV 表，不包含 JPEG still 的 `8192×6144`。
- Debug Force Tier 0 的绑定日志明确显示 `4096×3072` 与当前 Preview + ImageAnalysis 组合无受支持 Surface Combination；Controller 安全回退到 Tier 1，并绑定 `3840×2160` Analysis、`1440×1080` Preview。没有将 `4096×3072` 误称为该组合下可用。
- 随后的 AUTO 新 Search Session 从本地 last-known-good Tier 1 启动。Debug UI 显示 Requested = Actual = `3840×2160`，Frame `3840×2160`、rotation `90°`，Camera status `Streaming`，Controller `STABLE`。一段页面读数：OCR p50/p90 `72/85 ms`、实际 OCR rate 约 `5.3/s`、Busy `0%`、Frames/OCR `48/16`。这些是非人工 Benchmark 的即时调试读数，不能替代 Far/Small Text Recall 对照。
- OCR Task 持续完成、页面显示 `OCR: Running` 与处理耗时；因设备当前未对准合成文字，Latest recognition 为无文本，不能据此宣称已验证非空 OCR 文本。Preview 持续出帧，尚无立即 Crash/ANR 证据；主观流畅度和发热需人工判断。
- 最终自适应 Debug APK 再次 `adb install -r` 后，AUTO 仍在 Tier 1/23（页面按 1 起算显示 `Tier 2/23`），Requested / Actual 均为 `3840×2160`，Preview `Streaming`，Frame rotation `90°`，Controller `STABLE`。一段即时 UI 读数为 OCR p50/p90 `79/88 ms`、rate `5.5/s`、Busy `0%`；ParcelFinder 进程存活，未发现其即时 FATAL/ANR。上述数据不是正式人工 Benchmark。

## 高分辨率坐标回归：中央真机复测通过

- Huawei P40 Pro 人工确认：`3840×2160`、rotation `90°` 时，OCR/Matcher 能持续找到 `2432`，但红框明显偏下且偏小。Far / Small Text 等后续 Benchmark 暂停；先不把本次错框归因于 OCR、Matcher 或分辨率性能。
- 已检查当前代码：Preview 与 ImageAnalysis 在同一个 `UseCaseGroup` / `ViewPort`；`PreviewView` 为 `FILL_CENTER`；每帧获取 `ImageProxy` 的 source transform，每次 Match 获取当前 `PreviewView.outputTransform`。Rebind 时清框，并用 generation 丢弃旧 OCR 回调。主坐标映射路径没有硬编码 `640×480`；该尺寸仅出现在测试、分辨率候选示例和首页的 `480.dp` 宽度限制中。
- 已知该 Analysis 档先前记录的 `ImageProxy.cropRect` 为 `[0,153,3840,2007]`，说明 16:9 帧相对共享 ViewPort 的裁剪不可忽略。`ImageProxyTransformFactory.isUsingCropRect=false` 表示其输入按完整 buffer 坐标解释；CameraX 实现仍会用实际 crop rect 建立 ViewPort 基准。直接改成 `true` 可能把完整图像 OCR 坐标误当成 crop-local 坐标，尚不能作为已验证修复。
- 已在 Debug 路径增加同一匹配帧的 Frame sequence / resolution generation、ImageProxy 与 `media.Image` cropRect、旋转、ML Kit 匹配 Element 原始框、映射框、PreviewView 尺寸/ScaleType/ViewPort 比例，以及低频最终 `CoordinateTransform` 矩阵日志。尚需真机把单独的 `2432` 静止放在画面中，读取这些数据并人工确认红框位置，才能判定是 ML Kit 坐标基准、ViewPort/crop 语义还是其他映射问题。当前**不能宣称错框已修复**。

### 同帧实测与修复候选

- `3840×2160`、rotation `90°`、generation `1` 的多个匹配帧中，`media.Image.cropRect=[0,0,3840,2160]`，`ImageProxy.cropRect=[0,153,3840,2007]`。一帧 `matchedText=2432` 的 raw rect 为 `[899,1344,1194,1476]`，映射到 `1200×2486` Preview 为 `[482.8,870.1,673.8,955.6]`；最终矩阵约为 `x=0.647249x−99.029`、`y=0.647396y`。多帧矩阵相同、generation 未变化，但人工确认红框仍明显偏下且偏小。
- 同一手机同一目标切到高分辨率 4:3 的 `3264×2448`（Force Tier 2，仅诊断）后，generation 变成 `2`，`ImageProxy.cropRect=[0,436,3264,2012]`，持续识别 `2432`；人工确认红框基本包围完整文字。这排除了“只要是高像素就错框”的假设，并把问题指向 16:9 Analysis 与默认 4:3 Preview 的组合。Preview 先前实际输出为 `1440×1080`。
- CameraX 官方 `ResolutionSelector.Builder` 文档指出，若 ViewPort 与绑定 UseCase 的宽高比设置不匹配，输出可能从完整传感器视场再次裁剪。本轮采用最小修复候选：Preview 的 `ResolutionSelector` 跟随当前 Analysis Tier 优先选择相同比例；绑定成功后检查两路**实际**输出比例，不匹配则由原 Controller 尝试下一 Tier。原 `CoordinateTransform`、ML Kit、Matcher 与自适应性能阈值不改，也不加固定偏移或 padding。
- 修复候选通过离线 Build、82 项 Unit Test、Lint 与 Android Test APK 编译，已 `adb install -r`。安装后 MainActivity 进程可启动；设备当时重新进入锁屏状态，所以安装时未宣称视觉修复成功。后续人工解锁复测结果见下节。

### 修复版 Huawei P40 Pro 人工确认

- 用户在最终 Debug APK 的 `AUTO` 模式完成中央静止 `2432` 复测：Actual Analysis `3840×2160`、Tier `2/23`、Controller `STABLE`。OCR 持续识别、Found 持续、Preview 正常；红框重新落在目标文字区域，未再出现此前明显偏下且偏小的错位，视觉效果可接受。**高分辨率 Coordinate Mapping Regression 的这项中央位置人工测试通过。**
- 截图即时读数：OCR p50/p90 约 `135/168 ms`、OCR rate 约 `5.5/s`、Busy `0%`。这些是非独立 Benchmark Segment 的页面读数，不能用来推断 Far 或 Small Text 的识别率，也不能宣称所有位置/设备均已验证。
- `CoordinateTransform` 和 OCR 原始框处理保持不变；其后已完成与 Phase 8A 低分辨率 Far=`D`、Match/No-match=`11/91` 的独立 `DISTANCE` Segment 对照，结果见下节。之前的 Near/Medium/Far 等级和证据限制原样保留，不覆盖旧结果。

### DISTANCE — Far 高分辨率对照

- 独立 Segment ID：`150-DISTANCE-681868607568067`；Scenario / Type：`DISTANCE` / `STATIC`；OCR interval `150 ms`。实时 Logcat 已捕获该段完整 `SEGMENT_START` 与 `SEGMENT_STOP`，没有依赖被覆盖的环形缓冲区回推数据。
- `SEGMENT_STOP`：Duration `35.3 s`；Frames received `357`；OCR processed `217`，实际 `6.2/s`；Interval skipped `139`；Busy skipped `0`；OCR failures `0`；Match / No-match `217 / 0`。运行期间专用 Camera 日志显示 ImageAnalysis 为 `3840×2160`、rotation `90°`。
- OCR processing：median `146.0 ms`、average `145.3 ms`、min `116 ms`、max `203 ms`。Publish Box Age：median `148.0 ms`、average `147.9 ms`、min `118 ms`、max `206 ms`。Visible Box Age：median `233.0 ms`、average `210.5 ms`、min `129 ms`、max `366 ms`。Dropped detection / visible-age samples 均为 `0`。
- 用户对本次 Far 的主观反馈为“没有任何问题，可以给到 A”，人工等级记录为 **A**；不把用户未逐项描述的视觉细节补写成独立观察数据。
- 用户确认本次手机距离与屏幕字号**大致复现**了旧 Far 条件。Phase 8A 旧 Far 为 `16 s`、`102` OCR、Match / No-match `11 / 91`、人工等级 `D`；本次约同档 Far 为 `35.3 s`、`217` OCR、`217 / 0`、人工等级 `A`。这是同一设备、同一合成目标下的强实际使用对照，支持高分辨率候选改善了此前 Far Failure Mode；但两次未量化厘米数或目标像素尺寸、时长也不同，不能表述为严格受控的跨设备性能结论。
