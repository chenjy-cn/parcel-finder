# Parcel Finder

## 项目简介

Parcel Finder 用于解决快递驿站中包裹数量较多、用户难以快速找到自己包裹的问题。

用户输入取件码，例如：

```text
2432
```

目前可以使用 Android 手机摄像头扫描包裹。App 在手机本地实时执行 OCR；如果识别到 `8-5-2432` 等包含目标号码的文字，会用红色 Bounding Box 标出目标，并在首次找到时提供一次短震动。后续仍可能增加：

- 箭头提示

目标体验是：正常情况下，目标号码进入清晰画面后，尽量在约 1 秒以内完成识别和标记。第一版可以接受 1～2 秒。

## 核心设计原则

- Offline First
- On-device
- Android 本地推理
- 不依赖云端 OCR
- 核心寻找功能不依赖服务器
- 用户快递图片和取件码尽量不离开设备
- OCR Engine 可替换
- 未来支持自定义模型

## 当前开发环境

- MacBook Pro
- Apple M4
- 24 GB RAM
- macOS
- Android Studio
- Kotlin
- Jetpack Compose

未来可能增加一台搭载 RTX 5080 的电脑，主要用于：

- Python、PyTorch 和 CUDA
- Computer Vision 模型训练
- Fine-tuning
- Quantization
- 自定义 Parcel OCR

训练后的模型仍然部署到 Android 手机，进行 On-device Offline Inference。

## 当前项目进度

- Phase 1：✅ Android 基础工程、Pickup Code 输入与页面跳转
- Phase 2：✅ CameraX 基础实现完成（含 Huawei P40 Pro 真机验证）
- Phase 3：⏳ On-device OCR Evaluation（3A 已完成，整体尚未完成）
- Phase 3A：✅ ML Kit Bundled OCR 基础接入及 Huawei P40 Pro 真机验证完成
- Phase 4：✅ Target Matching 基础实现完成
- Phase 5：✅ Bounding Box Overlay V1 完成
- Phase 6：⏳ 性能与显示稳定性优化（Phase 6A、6B 已完成）
- Phase 6A：✅ OCR interval Benchmark 完成，当前 V1 使用 `150 ms`
- Phase 6B：✅ Bounding Box Stabilization V1 完成
- Phase 7：⏳ 寻找反馈与后续体验优化（Phase 7A 已完成）
- Phase 7A：✅ Found Feedback UX V1 完成
- Phase 8A：✅ Real-world Robustness Benchmark，发现远距离与小字的主要失败场景
- Phase 8B：✅ Adaptive High Resolution OCR V1，华为 P40 Pro 远距离回归达到当前可用标准
- Phase 9A：✅ Multi-target Search V1，Huawei P40 Pro 人工 Test A–H 全部通过
- Phase 10A：✅ Dense Shelf / Multi-target Stress Benchmark V1，Huawei P40 Pro 人工 A/B/C/C2/D 已完成
- Phase 10B：✅ Preliminary / Proxy Real Parcel Validation；真实包裹货架静态图片代理测试 PASS，完整现场 R1–R9 待补
- Phase 11A：✅ Screenshot Pickup Code Import V1；截图专用 Bundled Latin + Chinese OCR Ensemble 已通过多张真实短信截图人工验证，包括此前困难的中文多短信场景；原 Latin-only R1–R4 失败记录保留为历史证据。未知新格式仍需按真实样本扩展。
- Phase 11B：✅ Share Screenshot(s) to ParcelFinder V1；Huawei P40 Pro／Huawei Gallery 单图与多图 Share 的 M1–M7 人工测试全部 PASS。一次 1–10 张，串行复用 Phase 11A OCR，统一候选去重／确认；原单图 Share 与 Photo Picker 入口保留。尚未人工验证所有 Android 厂商的 Share Sheet。
- Phase 12A：✅ Shelf-aware Targets V1 完成；Huawei P40 Pro 人工 SA1–SA6 全部 PASS。截图／多图分享确认后的短 Shelf Hint 随 Target 保留，手动目标继续无 Shelf，同码导入可补全 Shelf，Home／Camera／Back 后不丢失；Camera 仍只按取件码搜索。`MAX_TARGETS = 20`；同码不同 Shelf 的 V1 限制仍为一个 Camera Target 并提示冲突。详见 [PHASE12A_SHELF_AWARE_TARGETS.md](PHASE12A_SHELF_AWARE_TARGETS.md)。
- Phase 12B：✅ Chinese UX & IME-friendly UI V1 完成；Huawei P40 Pro 人工 UX1–UX8 全部 PASS。Home 主要操作在键盘展开时仍可点击，最多 20 个目标时列表可滚动；正式 Home／Camera／截图导入／分享确认文案以简体中文呈现，用户可见名称为“快递找件”。保持 `KeyboardType.Text`，不改 OCR、Camera、Share 或 Shelf Target 算法。详见 [PHASE12B_CHINESE_UX.md](PHASE12B_CHINESE_UX.md)。

Phase 1 已完成以下内容：

- Kotlin + Jetpack Compose Android 工程
- Pickup Code 输入
- 前后空格清理和字符校验
- Search 页面
- Unit Test
- Android Emulator UI Test
- Android Lint

取件码输入框使用通用的 `KeyboardType.Text`，不再使用 `KeyboardType.Ascii` 向 IME 请求 ASCII／英文布局；仍保持单行输入和 `ImeAction.Done`，最终有效取件码仍由原有规则限制为数字与普通连字符。Huawei P40 Pro 人工 IME Test A–E 已通过：中文九键可保持，`2432` 与 `8-5-2432` 均能正常输入和开始搜索，Camera → Back 与切换其他 App 后再次聚焦也未被 App 主动切回英文键盘。具体键盘布局最终仍由用户使用的 Android IME 决定，不能保证所有输入法表现相同。

Phase 2 已完成以下内容：

- 后置摄像头实时 Preview
- Camera 运行时权限、拒绝说明和系统设置入口
- `ImageAnalysis` 实时获取 Camera Frame
- `STRATEGY_KEEP_ONLY_LATEST` 帧背压策略
- Back 后重新进入 Camera
- App Background → Foreground 生命周期恢复
- Medium Phone API 35 Emulator Virtual Scene 验证

Camera Frame 只在内存中交给本地 OCR 分析，每个 `ImageProxy` 都会在异步识别完成后及时关闭。当前版本不会保存照片、视频或帧数据，也没有申请 INTERNET 权限。

✅ Huawei P40 Pro CameraX 真机验证完成：ELS-AN00（Android 12 / API 31，arm64-v8a）后置摄像头 Preview 和 `ImageAnalysis` 正常，真实 Frame 为 `640 × 480`、rotation `90°`。

✅ Huawei P40 Pro ML Kit Bundled OCR 真机验证完成：真实 Camera 可以完整识别 `2432` 和 `8-5-2432`，没有发现 Google Play Services 动态模型下载或 Huawei 特有兼容问题。Back 后重新进入、Background → Foreground 均能恢复 Camera 和 OCR。

✅ Camera + OCR 核心 Pipeline 可离线运行：在系统飞行模式开启状态下，Camera Preview、`ImageAnalysis` 和 Bundled OCR 仍然正常，真实 Camera 再次识别出 `2432`。

真机连续非空 OCR 开发样本为 `54、32、40、48、48、43、29、62、64、48 ms`，中位数约 `48 ms`，平均值约 `46.8 ms`，范围 `29～64 ms`；首次安装启动时观察到 `25 ms`。这些数据只是当前 P40 Pro 上的 OCR processing time，不是 Target-to-highlight 延迟，也不代表最终 1 秒性能目标已经验证完成。

Phase 3A 已完成以下内容：

- 接入 ML Kit Text Recognition V2 Latin Bundled Model，在设备本地执行 OCR
- 模型随 APK 打包，不依赖 Google Play Services 动态下载
- 定义独立 `OcrEngine`、`OcrInput` 和 `OcrResult`，Camera 与 UI 不直接依赖 ML Kit，后续可以替换为 PP-OCR 或自定义 ParcelOCR
- CameraX Frame 通过异步 OCR 流水线处理；同一时间最多执行一个任务，并继续使用 `STRATEGY_KEEP_ONLY_LATEST` 避免积压
- OCR 完成后再关闭对应 `ImageProxy`，失败和同步异常路径也会释放资源
- Camera 页面增加最小调试信息：运行状态、最近识别文字、耗时和已处理帧数
- 使用运行时生成的小型位图验证 `2432` 与 `8-5-2432`，测试素材不写入仓库
- Medium Phone API 35 Emulator 已完成基本流水线、Back 重进和前后台恢复验证
- Huawei P40 Pro 已完成真实 Camera、Bundled OCR、生命周期和飞行模式离线验证

Phase 4 已完成以下内容：

- 实现实时取件码目标匹配，并在 Camera 页面显示寻找状态、命中状态和匹配耗时
- 支持 `2432` ↔ `2432` 精确匹配
- 支持从 `8-5-2432` 中匹配目标 `2432`
- 使用数字边界感知匹配，`12432` 不会误匹配目标 `2432`
- 相近但不同的号码 `2431` 不会误匹配目标 `2432`
- 使用 `ViewModel` + `SavedStateHandle` 保存 Search Session；从桌面或其他 App 返回时可恢复 Search 页面和目标号码
- APP 内 Back 会明确结束当前 Search Session 并返回首页
- Huawei P40 Pro 真机已验证 Camera、OCR、Matcher 和 Search Session restoration 正常

Phase 5 已完成以下内容：

- Camera → OCR → Matcher → Bounding Box 完整链路已经工作
- 使用 ML Kit 匹配 Element 的 Bounding Box 作为红框数据来源，不使用整段 OCR 文本推算坐标
- 使用 CameraX 官方 `ImageProxyTransformFactory`、`PreviewView.outputTransform` 和 `CoordinateTransform` 完成图像坐标到 Preview 坐标的转换
- Preview 与 ImageAnalysis 使用同一个 CameraX `ViewPort`，Preview 使用 `FILL_CENTER`
- Huawei P40 Pro 已完成 rotation `90°` 真机验证，红框能够定位目标区域
- 最终真机 Smoke Test：`2432` → `2432` 正确显示找到目标与红框；`2432` → `12432` 显示继续寻找且无红框
- 最终验证：32 项 Unit Test 与 Huawei P40 Pro 上 12 项 Android/UI Test 全部通过，Build、Lint、Offline Build 成功
- Bounding Box Hold 为 `400 ms`，Found Hold 为 `800 ms`
- 未加入固定坐标 Offset，也未加入 Bounding Box visual padding
- Huawei P40 Pro 的典型 Box age 约为 `200～300 ms`；手持移动时可观察到轻微视觉滞后
- 近距离或手持运动时红框可能存在轻微位置误差，部分距离或 Frame 下更偏向覆盖 `432`、未必完整覆盖第一个 `2`；在接近真实使用距离时整体表现更合理
- Tracking、Smoothing 尚未实现，Phase 6 将专门评估实时性、稳定性和小比例对称 visual padding
- 当前结果不能宣称最终约 1 秒目标或最终产品性能已经完成

Phase 6A 已完成以下内容：

- 将 OCR 最小启动间隔集中在 `OcrRuntimeConfig.MIN_START_INTERVAL_MS`，依次测试 `300 ms`、`200 ms`、`150 ms`；未测试 `100 ms`
- 保持 CameraX `STRATEGY_KEEP_ONLY_LATEST`、`AtomicBoolean` 单 OCR Task、Bounding Box Hold `400 ms` 和 Found Hold `800 ms` 不变
- 使用独立 Benchmark Segment 记录 OCR 处理频率、耗时、Match/No-match、Busy、失败，以及 Publish Box Age 与 Visible Box Age；两种 Box age 均从 ImageAnalysis 收到对应帧时起算，不等于完整的目标到高亮延迟
- 正常 Camera Debug 页面默认隐藏 Benchmark 控件，不启动 Segment 就不会持续输出 Benchmark 汇总日志

Huawei P40 Pro 的静止场景对照如下；不同轮次的光照、取景和测试窗口并非完全相同，不能把差异全部归因于 interval：

| OCR interval | 实际 OCR 频率 | OCR 耗时中位数 | Visible Box Age 中位数 | 数据来源 |
| --- | ---: | ---: | ---: | --- |
| `300 ms` | 约 `3.1 次/秒` | `68.5 ms` | `197 ms` | 静止 Baseline，约 30 秒，前 5 秒预热后统计 |
| `200 ms` | 约 `4.5 次/秒` | `84 ms` | `193 ms` | 静止测试约 34 秒时的 Debug UI 截图；最终 Segment 延续到 259 秒，不能将其全段平均值当作静止测试结果 |
| `150 ms` | `6.2 次/秒` | `61 ms` | `150.5 ms` | 完整 `150-STATIC-482937451224712` Segment，31.7 秒，196 次 OCR、Match/No-match `193/3`、Busy `0`、OCR 失败 `0` |

`200 ms` 的另一轮完整 Moving Segment（`200-MOVING-468723238135735`）持续 31.2 秒：OCR `4.5 次/秒`、OCR 耗时中位数 `76 ms`、Visible Box Age 中位数 `186.5 ms`、Busy `0`、失败 `0`。`300 ms` Moving 只有人工体感记录，没有可独立核对的 Segment 统计；最后额外一轮人工测试未确认点击的是 Static 还是 Moving，**不作为正式的 `150 ms` Moving Benchmark 证据**。因此目前没有可靠的 `150 ms` Moving Segment 数据，也不能宣称 `150 ms` 在所有设备上或理论上最优。

当前 V1 选择 `150 ms`：在 Huawei P40 Pro 的现有测试下，OCR 频率、Box age、任务稳定性和主观流畅度达到可接受平衡。真机 Preview 整体较流畅，红框仍有轻微跳动与可感知滞后；较大幅度晃动时偶尔丢失目标，近距离部分 Frame 的框仍可能偏向覆盖 `432`。Phase 6A 测量时尚未加入 Smoothing；这些数据也不代表最终约 1 秒产品目标已经达成。

Phase 6B 已完成 Bounding Box Stabilization V1：

- 采用独立、轻量的 Adaptive Bounding Box Smoothing，仅处理 CameraX `CoordinateTransform` 之后的 Preview-space 目标框；小幅抖动较强平滑，中等移动快速跟随，大幅跳变直接采用新框
- ML Kit OCR 原始 Bounding Box、Matcher 和 CoordinateTransform 均未修改；未加入固定坐标 Offset、visual padding 或更复杂的 Tracking 算法
- Smoothing 正式默认 `ON`；Box Hold 仍为 `400 ms`、Found Hold 仍为 `800 ms`、OCR interval 仍为 `150 ms`
- Huawei P40 Pro 已完成静止与正常左右移动的人工 A/B：ON 相比 OFF 只有小幅稳定性改善，静止时仍有轻微 jitter；移动与晃动时红框跟随、Preview 流畅度处于当前 V1 可接受范围，未观察到明显不可接受的拖尾
- 最终真机负例 `2432` → `12432`：OCR 可读到 `12432`，页面未显示找到目标 `2432`，也没有目标红框
- Debug A/B 开关保留在代码中但默认隐藏，普通 Debug Camera 页面不显示；Release 不显示测试控件
- 当前结论仅适用于本次 Huawei P40 Pro 实测，不能宣称红框完全稳定，也不能保证所有设备表现相同

Phase 7A 已完成 Found Feedback UX V1：

- `SEARCHING → FOUND` 首次转换时执行一次 `45 ms` 短震动；连续 Match 不会重复震动
- Found Hold `800 ms` 内短暂 OCR 漏检不重新触发；真正 Lost → Searching → Found 后允许再次震动
- 新 Target 或新 Search Session 会重新待命；反馈状态由 `ViewModel` + `SavedStateHandle` 保存，避免同一持续 Found 因 Activity 重建或 Camera rebind 重复震动
- Camera 页面突出显示“正在寻找 2432”或“✅ 找到 2432”，保留红色 Bounding Box；OCR 时间、最近识别内容、帧数和匹配耗时仅在 Debug 构建中以较低视觉层级显示
- Huawei P40 Pro 已完成 Test A–E 人工验证：首次命中、持续命中、短暂 OCR 波动、真正丢失后再次命中，以及 `2432` → `12432` 负例均通过；Found Visual 与红框工作正常
- 没有加入 Direction Arrow：现有 Bounding Box 已承担目标位置指示；不同 Android 设备的震动体验尚未逐一验证

Phase 8A / 8B 真实场景与分辨率验证：

- Phase 8A 在 Huawei P40 Pro 的旧 `640×480` ImageAnalysis 下记录：Near `A`、Medium `A-`、Far `D`；Far 独立测试 OCR Match/No-match 为 `11/91`，Small Text 人工约 `C-`（没有可核实的独立 Segment 数值）。原始证据及限制见 [PHASE8A_BENCHMARK.md](PHASE8A_BENCHMARK.md)。
- Phase 8B 使用 `AUTO` 自适应 Analysis 分辨率：从当前 Camera 实际连续 YUV 输出动态生成候选，优先尝试较高实用分辨率；Preview + Analysis 绑定失败时安全回退，运行持续过载时通过连续窗口、cooldown 逐级降档，同一 Search Session 不自动频繁升级。Last Known Good 仅是下次启动提示，每次仍核对真实设备能力，新 Session 可重新评估。
- P40 Pro 的 `4096×3072` 与当前 Preview + Analysis 组合无法绑定，安全回退到 `3840×2160` 并稳定运行。Debug 可 Force Tier 并查看请求/实际分辨率、OCR p50/p90、速率和 Busy；Release 只用 AUTO，不显示 23 个 Tier 的选择 UI。
- 高分辨率坐标回归通过协调 Preview 与 Analysis 的实际流宽高比修复；`3840×2160`、rotation `90°` 的红框已在真机中央位置人工确认落在目标区域。继续使用 CameraX 官方 `CoordinateTransform`，没有固定 offset 或 padding。部分 Tier 已快速人工检查，未逐档 Benchmark 全部 23 个 Tier。
- Phase 8B AUTO Far 独立 Segment 约 `35.3 s`、OCR `217` 次、约 `6.2/s`，Match/No-match `217/0`、Busy `0`、失败 `0`、OCR processing median `146 ms`、Publish Box Age median `148 ms`、Visible Box Age median `233 ms`，人工等级 `A`。相比旧 Far `D`，是同机相似实际条件下明显改善的工程证据；距离和目标像素尺寸未精确量测，两轮时长不同，不是严格实验室对照。详细记录见 [PHASE8B_HIGH_RESOLUTION.md](PHASE8B_HIGH_RESOLUTION.md)。
- 保持 OCR interval `150 ms`、CameraX `KEEP_ONLY_LATEST` 和 AtomicBoolean 单 OCR Task。较高分辨率允许 OCR 耗时增加，以可接受 Preview 与远距离识别为先；不能宣称分辨率是唯一瓶颈、`3840×2160` 适用于所有设备，或所有 Small Text 问题已解决。Small Text 保留为后续真实场景回归，暂不实现 Multi-scale/Tiled OCR。

Phase 9A 已完成 Multi-target Search V1：

- Home 可逐个添加、删除取件码，最多 `20` 个目标；复用原有数字／连字符校验、去除前后空格，规范化后相同的目标不能重复加入。Back 结束本次搜索，但保留目标列表供编辑与再次搜索；单目标仍是同一流程的 `N=1` 特例。
- 每个 Camera Frame 仍只运行一次 Bundled ML Kit OCR；Matcher 对同一个 OCR Result 与目标集合做轻量比较，可返回 `0..N` 个命中，并保留每个命中自身的 OCR Element Bounding Box。各目标分别经过原 CameraX `CoordinateTransform` 映射；每个目标具有独立的 Stabilizer、`400 ms` Box Hold、`800 ms` Found Hold 与 FOUND／SEARCHING 状态。
- 每个目标首次 FOUND 可触发一次 `45 ms` 震动；同一 Frame 多个目标同时首次 FOUND 时合并为一次物理震动请求。Camera 页显示各目标状态、多目标红框以及全部找到状态。目标列表及 Found 状态由 SavedStateHandle 保存；Camera/OCR Runtime 和旧坐标框不会持久化，rebind 后旧结果失效。
- Huawei P40 Pro 人工 Test A、B、C、D、E、F1、F2、G、H 均报告 **PASS**，总体人工等级 **A**；覆盖单目标兼容、双／三目标顺序与同时识别、边界负例、完整取件码、Back 后列表保留及删除、重复目标拒绝。单目标持续约 10 秒时仍有极轻微红框 jitter，测试者认为可接受。逐项记录见 [PHASE9A_TEST_RESULTS.md](PHASE9A_TEST_RESULTS.md)。
- 这些 Phase 9A 结果证明了少量目标下的架构与基础真机行为；后续 Phase 10A 才在 Huawei P40 Pro 上进行 `20` 目标／`50` 合成标签压力测试，不把 Phase 9A 结果本身当作满载证据。

Phase 10A 已完成 Dense Shelf / Multi-target Stress Benchmark V1：

- 使用固定、离线的合成货架标签 Fixture：A 为 `5` 目标／`15` 标签，B 为 `10` 目标／`30` 标签，C 为 `20` 目标／`50` 标签（其中两项采用完整取件码形式），D 为配置 `20` 目标但画面只显示 `30` 个干扰码。现有产品上限继续为 `MAX_TARGETS = 20`，每帧仍只执行一次 OCR。
- Huawei P40 Pro 人工结论：A、B 均“整体表现良好、可接受”（用户未给正式等级）；Compact UI 的 5-target Smoke Test **PASS，等级 A**；C Static **A-**，C2 Moving **B**，D Negative Stress **A-**。在当前测试规模下未发现阻塞性问题，20-target Dense Moving 有可感知延迟，仍可完成寻找任务；不宣称完美实时或所有 Android 设备表现相同。
- Camera Debug 页面默认只保留预览、红框、Found 数、紧凑 Benchmark 控制和一行 AUTO 状态；详细 OCR、Matcher、Resolution、Frames、Busy 等信息移到可展开的 Details 和数值 Logcat。Release 不显示 Benchmark/Details。PreviewView 仍全屏，CameraX `CoordinateTransform` 未修改。
- 当前设备 Logcat 环形缓冲区未保留本轮 A/B/C/C2/D 的完整 `SEGMENT_STOP`；OCR rate、OCR／Matcher p50/p90、Busy、AUTO Tier、实际 Analysis 分辨率等**没有可靠数值，不能补写**。因此尚不能用本轮实测量化判断 20-target Matcher 与 OCR 哪个是主要耗时，也不以缺失数据为由调参。逐项证据限制见 [PHASE10A_BENCHMARK.md](PHASE10A_BENCHMARK.md)。

Phase 10B 当前完成 **Preliminary / Proxy Real Parcel Validation**，不是完整真实包裹现场验证：

- 用户使用当前 ParcelFinder 对一张真实驿站／包裹货架场景静态图片进行了代理测试，人工结论 **PASS**：系统在该高密度真实包裹视觉场景中初步达到目标取件码搜索预期。没有提供独立 `SEGMENT_STOP` 数值，因此不虚构 OCR rate、延迟或误匹配率。
- 同一张图片初步覆盖真实纸箱及多种包装材质、多包裹、多标签、其他文字和数字、条码／二维码干扰、不同标签尺寸、画面中的不同表观距离与位置，以及一定的透视／角度差异。这些是**静态图片中的视觉特征**，不能替代真实手机距离变化、连续角度变化或移动扫描。
- 现场 R1–R9 未逐项完成。动态距离、连续角度、真实动态反光、真实货架移动扫描、受控部分遮挡、严格真实负例 Segment，以及多真实包裹目标的完整现场 Benchmark 均 **Deferred**；当前不作为继续开发的 blocker，也不宣称全部现场条件已验证。
- 与此前合成 Dense Shelf 的 `20` 目标／`50` 标签 Static **A-**、Moving **B**、Negative Stress **A-** 一并看，当前 V1 先接受现有性能，不立即开展 Tiled OCR、新 OCR Engine、分辨率／Matcher／Smoothing 调参。上述合成压力结果与静态真实图片代理测试属于不同证据，不能混为同一项现场测试。
- Debug-only `Benchmark Result History` 保存最近 `20` 个已停止 Segment 的聚合摘要至 App 私有本地存储，并保留 Logcat Summary；Release 无入口。历史及 Benchmark 日志不保存 Camera 图片、OCR 原文、目标码或真实包裹个人信息。后续现场测试方法及 Deferred 清单见 [PHASE10B_REAL_PARCEL.md](PHASE10B_REAL_PARCEL.md)。

Phase 11A 的正式用户流程为 `Import Screenshot · 从截图识别取件码` → 本地 OCR → 提取候选 → 人工确认 → 加入 Target List → Camera Search；不再将旧 Shelf Photo Search 作为本阶段主功能。从空 Target List 也能进入系统 `PickVisualMedia`。提取 Pipeline 遍历 OCR Block／Line／Element，支持 `NUMERIC_THREE_PART`（如 `4-3-6011` → Target `6011`、Shelf `4-3`）、`ALPHANUMERIC_THREE_PART`（如 `A1-7-0253` → `0253`，保留前导零）和 `ALPHANUMERIC_SHELF_PLUS_TARGET`（如 `A302-4012`、`F102-3103`）；最后四位数字为 Camera Search Target，前段为货架提示。截图专用 Bundled Latin + Chinese 模型串行全图识别，分别经过相同的提取器后按 Target 合并；未解决的可疑区域再进行有上限的双模型 ROI Recovery。HIGH 默认勾选，POSSIBLE 默认不勾选，只有用户确认后才加入现有 Target List（最多 20 个）。此前仅 Latin OCR 的 F3／R1–R4 真实失败记录仍保留；加入 Ensemble 后，用户使用多张真实短信截图（包括中文正文、多短信 Bubble、日期／电话／普通包裹尾号混杂的困难完整截图）人工测试，最终判定 **PASS，无阻塞问题**，同一截图可提取多个候选。Camera 仍仅运行原有 Latin OCR 实时 Pipeline。截图与 ROI 不上传、不落盘；OCR 原文和候选不写 Logcat／Benchmark History，Debug 诊断仅暂存于当前界面，Release 无入口。现有证据不代表支持所有快递公司、驿站或未知格式，OCR 错误仍需由 Candidate Review 把关。详见 [PHASE11A_PHOTO_SEARCH.md](PHASE11A_PHOTO_SEARCH.md)。

Phase 11B 扩展 Android 分享入口：单张 `ACTION_SEND` 与多张 `ACTION_SEND_MULTIPLE` 均只接受 `image/*` 的临时授权 `content://` Uri，最多 10 张，超过上限明确提示。`EXTRA_STREAM`／`ClipData` 去重收集后一张一张复用 Phase 11A 的受控解码、Latin + Chinese OCR／ROI Recovery、Extractor；最终跨图按 Target 合并，HIGH 优先于 POSSIBLE，一次性人工确认后加入原 Target List。部分失败继续处理，其余全部失败才显示整体错误。原 Home → Import Screenshot／单图 Photo Picker 保留；已存在目标、去重和 20 个上限不变。不新增存储或网络权限，不持久化 URI、截图或 OCR 原文。Huawei P40 Pro／Huawei Gallery 的 **M1–M7 人工测试全部 PASS**：单图、多图、跨图去重、后台新 Batch、Add to Targets／Camera Search 与 Picker 回归均正常。此证据不代表所有 Android 厂商的 Share Sheet 已测试。详见 [PHASE11B_SHARE_SCREENSHOT.md](PHASE11B_SHARE_SCREENSHOT.md)。

Phase 3 仍未整体完成。PP-OCR 对比和最终识别策略选择仍待后续阶段验证；当前 Emulator 和 P40 Pro 数据仅用于开发验证。

当前 Camera 页面主要按竖屏布局设计，但没有锁定屏幕方向。Preview 保持全屏，顶部显示目标预览；完整清单使用底部弹层，Debug Dock 默认收起，详情仅在主动展开时显示。当前已实现基础目标匹配、红色 Bounding Box 与轻量 Adaptive Smoothing V1；箭头和更复杂的 Tracking 尚未实现。

## Phase 13A / 13B / 13C — UI 收尾记录

本节集中保存本轮累计 UI 工作及验收范围（2026-09-30），不另建重复的 Phase 13 文档。当前视觉方案冻结，停止新增功能、视觉调整和页面重构；这不是最终 V1.0 全量验收，也不创建 `v1.0.0` 标签或 GitHub Release。

### 最终界面行为

- 统一 `ParcelStyle`、`TargetLabel`、中文正式文案和系统栏视觉。取件码保留原值及前导零，货架信息为次级文字；不改变 Target / Shelf 数据含义。
- Camera 保持全屏 Preview 与原红框路径，采用高对比、略微透明的信息层。待寻找目标优先，已找到次之；1–6 个直接展示，7–10 个最多两行预览，11–20 个使用紧凑预览。完整清单通过可滚动底部弹层查看和关闭；小屏／大字体也可使用完整清单。
- Debug Dock 移到底部，默认收起；展开后才能操作 AUTO / Force Tier、Scenario、Benchmark、详情和测试记录。清单弹层与 Debug 面板互斥，收起面板不停止搜索或 Benchmark。Release 不显示调试入口。
- Home 的“添加”紧邻输入框下方，使用自适应通栏描边次按钮，与“从截图导入”对齐，复用 48 dp 最小高度、12 dp 圆角和共享字体。底部“摄像头找件／从截图导入”保持键盘展开时可操作；继续使用 `KeyboardType.Text`。
- 截图候选正文独立滚动，底部独立 Surface 操作区固定显示“添加到待找列表／重新选择截图”。操作区参与正常测量并预留空间，页面统一应用安全 Insets，不以浮层遮住末条候选。添加成功后主按钮沿用“开始摄像头找件”流程。
- HIGH 默认选中、POSSIBLE 默认未选中；全取消时添加按钮仍可见但禁用。确认时读取整份候选的当前选择，不局限于可见项；保留去重、Shelf 补充／冲突、20 个上限与批次隔离。处理中、失败或无候选时不能提交旧结果。

### 本次真实人工结果

来源：用户在 Huawei P40 Pro 上完成当前 Debug 版本人工验收并报告；整体等级 **A**。

| 项目 | 结果 | 用户确认的范围 |
| --- | --- | --- |
| T1 — Home 通栏添加按钮 | PASS | 整行显示，与输入框和其他操作按钮对齐；输入及添加正常 |
| T2 — 截图候选页固定添加按钮 | PASS | 候选较多时无需滚到底，即可点击底部添加按钮 |
| T3 — 候选列表与底部操作区 | PASS | 滚动、勾选及取消正常；末条候选完整可见；重新选择始终可用 |
| T4 — 键盘与流程回归 | PASS | Home 键盘展开时两个入口可点击；添加候选后返回 Home、进入 Camera 正常 |

以上结果不扩写为 V1–V10 全部重新通过、Release 真机通过或所有 Android 设备已验证。此前各阶段结果和失败记录继续按原文证据范围保留；本轮没有新增性能 Benchmark 或动态安全测试。

### 自动验证与静态审查

本轮以 `--offline --rerun-tasks` 实际执行：

- Debug / Release Build：通过。
- Debug Unit Test：**285** 项，失败 **0**、错误 **0**、跳过 **0**；包括目标展示排序、面板互斥、文字样式／对比度、完整候选选择等检查。
- Debug / Release Lint：各 **0 error、2 warning**，均为 `LastKnownGoodResolutionStore` 原有 `UseKtx` 建议，未为风格警告扩大修改。打包另提示 4 个依赖原生库无法 strip、按原样打包；不等同于运行故障或已完成原生兼容验收。
- Android Test APK：编译通过；本轮**未运行** `connectedDebugAndroidTest`。按钮位置、列表顶部／中间／底部固定操作、末条可见、取消／恢复选择及键盘入口等 UI 自动测试只有编译证据，不标记为本轮运行 PASS。
- 累计差异限定于 UI、主题、文案、相关测试和本节文档；未修改 Camera OCR、Adaptive Resolution、Matcher、坐标映射、Smoothing、Hold、Haptic、截图 OCR／ROI、Share 或 Target / Shelf 业务实现，未新增依赖、权限或后台任务。
- Release 生成配置为 `DEBUG=false`，最终 Manifest 无 `debuggable=true`。Camera 调试入口由 debuggable gate 隔离；Screenshot OCR / Candidate / Recovery Diagnostics 与来源信息由 Debug 开关隔离。代码检查未发现将真实 OCR 原文、目标码或货架信息写入日志的新增路径；现有帧尺寸、耗时、文本长度等开发日志不等于 OCR 原文。此为代码／产物检查，不替代 Release 真机隐私与视觉验收。
- 最终 Release 权限为 CAMERA、VIBRATE，以及 AndroidX Core 自动合并的 `com.example.parcelfinder.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`（signature 级，用于非导出动态广播接收器的兼容保护，不是媒体或网络访问权限）。无 INTERNET、ACCESS_NETWORK_STATE、READ_MEDIA_IMAGES、READ_EXTERNAL_STORAGE。保留 ACTION_SEND / ACTION_SEND_MULTIPLE 的 `image/*` 分享入口。

### 安装、交付准备与待验证项

- 本轮强制重建后仅使用 `adb install -r` 更新兼容的 Debug APK，结果 **Success**；MainActivity 已确认处于 **RESUMED**。不卸载、不清除数据、不读取或修改现有目标列表、不自动确认真实候选；不将启动成功当成再次完成 Camera 识别回归。
- `applicationId = com.example.parcelfinder`，`versionName = 1.0`，`versionCode = 1`，未调整版本或签名配置。
- Debug 输出：`app/build/outputs/apk/debug/app-debug.apk`，Android Debug 签名。
- Release 输出：`app/build/outputs/apk/release/app-release-unsigned.apk`，**未签名**，不是可直接安装的正式交付包。尚需用户决定正式签名及保留现有数据的安装方案；若未来采用不同正式证书，不能直接覆盖当前 Debug 签名安装。本轮没有生成或替换生产密钥，也没有以 Debug 包冒充 Release。
- Phase 13 收尾时，正式签名后的 Release 安装、调试入口隐藏的实际视觉确认及集中端到端回归尚待验证；后续正式包人工结果见下方 V1.0 最终记录。跨设备／大字体／不同屏幕实际表现不能由 P40 Pro 结果推定。
- 既有 V1 限制继续保留：密集移动扫描可能有可感知延迟；未知取件码格式和 OCR 误差仍需人工确认；同末段号码、不同货架仍合并为一个 Camera Target 并提示人工核对；完整真实现场 R1–R9 与跨设备验证仍有证据缺口，不补写 PASS。

## V1.0 Release Candidate — 验收收尾与本地交付归档

功能开发基线为 `ec0788b21c476497f38b7de8ff470c5f5d5cf883`，工作分支 `codex/v1-release-candidate`。准备、签名及人工验收阶段未提交；用户确认 RC1–RC5 全部 PASS 后，授权将必要构建配置、无秘密的签名脚本及验收文档归档提交并安全快进 main。本次不改 UI／业务逻辑，不重建、重签或更改版本，不创建版本标签或发布 GitHub Release。

### 变体与身份

| 产物 | applicationId | 名称 | versionName / code | 签名状态 |
| --- | --- | --- | --- | --- |
| Debug | `com.example.parcelfinder` | 快递找件 | `1.0` / `1` | 原 Android Debug 签名，不作为长期发布身份 |
| Release | `com.example.parcelfinder` | 快递找件 | `1.0` / `1` | 用户已手动安装正式 APK，并在 Huawei P40 Pro 完成下述人工验收，结果 PASS |
| RC | `com.example.parcelfinder.rc` | 快递找件·验收版 | `1.0-rc` / `1` | 已正式签名、核验并并存安装；P40 Pro 本轮 RC1–RC5 全部 PASS |

RC 使用 `initWith(release)`，显式 `isDebuggable=false`，继承 Release 专用依赖；两者共用 `main` 业务代码。RC 专用资源只有应用名称，namespace、Kotlin package、MainActivity 类名及仓库不变。Release 原有 `isMinifyEnabled=false` 未被调整，资源／原生库处理不变，不引入 Debug tooling，也不设置 Debug 签名回退。参考 [Android 构建变体说明](https://developer.android.com/build/build-variants)。

产物检查确认两者 `BuildConfig.DEBUG=false`、Manifest 非 debuggable，Camera Debug Dock／Benchmark 与截图 OCR、Candidate、Recovery Diagnostics 仍受原开关隔离。RC 与 Release 不是同一 APK；`BuildConfig.BUILD_TYPE`、ID／名称／版本及其派生产物存在预期差异，不能把 RC 验收当作正式 ID 原样 APK 已通过真机验收。

权限仍只有 CAMERA、VIBRATE 和各自 ID 派生的 AndroidX signature 级动态接收器保护权限，无 INTERNET、ACCESS_NETWORK_STATE、READ_MEDIA_IMAGES、READ_EXTERNAL_STORAGE。两者均保留 SEND／SEND_MULTIPLE 的 `image/*`。ML Kit／AndroidX provider authority 分别派生自各自 ID，无冲突。源码中的 `com.example.parcelfinder.MainActivity` 是共享类名；`EXTRA_SHARE_CONSUMED` 是 Intent 内部标记，不是全局注册 authority，无需为并存修改它。

### 准备阶段已完成的构建验证（本次归档未重跑）

- Offline Debug / Release / RC Build、Android Test APK compile：通过；没有运行 `connectedDebugAndroidTest`。
- Debug / Release / RC 三个变体各实际执行同一套 **285 项 Unit Test**，均 0 失败、0 错误、0 跳过；不是新增 855 个独立测试用例。
- 三种 Lint 均 0 error、2 条原有 UseKtx warning。RC 打包仍有 4 个依赖原生库无法 strip、原样打包的非阻断提示。
- Release / RC 已解析运行时依赖树一致，无 Debug tooling；46 项原生库及 bundled OCR 模型内容、压缩方式一致，包含 Latin 与 Chinese。构建生成的 `assets/dexopt/baseline.prof` 不同，不能据此宣称二者二进制相同。
- 正式中文页面、调试隔离及日志沿用原实现，没有新增用户数据日志或更改 Camera / Screenshot / Share / Target / Shelf 逻辑。以上为代码、自动测试与产物证据；随后 RC1–RC5 的用户人工结果单独记录如下，不混为自动测试证据。
- 初次未签名准备时只通过 `pm path` 确认旧包仍在、RC 尚未安装。2026-10-01 签名核验后仅安装 RC，详见下方记录；全过程未读取／复制旧 App 私有数据，未卸载、清数据、导入真实截图或修改目标列表。

### 未签名产物记录

以下是本轮构建的**未签名**产物，不可安装；再次构建或签名后应重新取校验和：

| 路径 | 大小（bytes） | 文件 SHA-256 |
| --- | --- | --- |
| `app/build/outputs/apk/release/app-release-unsigned.apk` | 52445876 | `be5b15bf741bde91df3d64cfecbb00561153cab2d3097493f7ed8a34bcd44ce9` |
| `app/build/outputs/apk/rc/app-rc-unsigned.apk` | 52445896 | `33e1f6e4aa42589b9cc9b4f04872efd5b62fa606e56fead43539c49b790de91f` |

上表原始文件的 `apksigner verify` 均报告未签名（Missing META-INF/MANIFEST.MF），签名输出另存于下方独立目录，不覆盖它们。Debug 输出仍为 `app/build/outputs/apk/debug/app-debug.apk`，本轮不安装它。

### 2026-10-01 签名与并存安装记录

用户在本地终端完成签名后，独立核验目录 `outputs/release-signing.Et3FN7` 内两个最终 APK：

| 已签名产物 | 文件 SHA-256 | 大小（bytes） | 安装情况 |
| --- | --- | --- | --- |
| `parcel-finder-release.apk` | `0e5bde8ce3679dd5431d19e74cf3f60edd41e386a8463ce72aee246d8b1a024f` | 52500175 | 签名核验阶段未安装；后续用户报告手动安装并人工验收 PASS |
| `parcel-finder-rc-acceptance.apk` | `ad05a42104b8b3112c1df6d7c51ea636da83ff9d68220130cf128da00116d8b1` | 52500175 | 仅此包安装到 P40 Pro，Success |

- 两包 `apksigner verify --verbose --print-certs` 均 Verifies，v2 / v3 签名通过，单一签名者 `CN=ParcelFinder Release`，RSA 3072。共同证书 SHA-256 为 `d790e2590299670651fe2d02d7ca2451a95f889908ade608f9e8ca5557a78e91`，与用户导出的公开证书一致，不是 Android Debug 证书。
- 两包签名后 zipalign 校验通过；非签名元数据的包内文件与已审查未签名产物内容一致。ID、版本、中文名称、非 debuggable 及权限符合上表预期。
- 安装使用已核验 ID 的 RC APK，没有安装正式包；只执行 RC MainActivity 基础启动，`am start -W` 返回 `Status: ok`，Activity 为 RESUMED。未自动进入 Camera、导入图片或添加目标，不能把启动确认当成 RC1–RC5 通过。
- 当次 RC 安装检查中，旧 `com.example.parcelfinder` 与新 `.rc` 同时存在；旧包路径、版本及 `lastUpdateTime=2026-09-30 23:24:22` 保持不变。没有访问旧私有数据。当时密钥备份未确认，尚未 Commit、Push、打标签或公开发布；不将这份历史设备状态当作正式包手动安装后的新检查。

### 用户本地签名流程及停止点

初次准备时只检查了本工程相关签名配置／文件，未找到可用正式密钥；没有搜索其他私人目录。密钥位置为 `$HOME/Library/Application Support/ParcelFinderSigning/parcel-finder-release.p12`，在两个 Git worktree 之外。2026-10-01 用户报告已在 Mac 本地成功创建；准备阶段仅核对文件存在、目录权限 700、文件权限 600 及所有者，没有读取密钥内容或索取密码，不再执行创建流程。用户现已确认签名密钥备份完成；未读取或独立验证备份内容。

**当前状态：V1.0 本地交付及本设备正式包人工验收完成。** RC1–RC5 与正式包四项人工检查均由用户报告 PASS，签名密钥备份已由用户确认完成。冻结归档 APK，停止功能、UI 与算法开发；本次仅更新记录，不构建、签名或操作设备。

1. 密钥创建步骤已由用户完成，**不要重复运行** `scripts/create-release-key.sh`。该流程先展示路径和非私人证书名称 `CN=ParcelFinder Release`，只有用户输入 `CREATE` 确认后才调用官方 JDK keytool；不擅自填写姓名、邮箱或家庭地址。
2. 密码只在 keytool 的本地隐藏提示中输入。脚本不生成、接收或保存密码参数，不写 Gradle／环境变量／聊天／shell history，不使用 Debug 密钥。目录权限 700，密钥文件 600；PKCS12、RSA 3072、10000 天有效期、别名 `parcel-finder-release`。`.p12` / `.pfx` 另加 Git 忽略保护，但正式密钥仍应留在仓库外。
3. **签名密钥备份已由用户确认完成**，不代表助手检查过备份或验证过恢复。继续保护密钥及密码，不发送密码、密钥文件或私钥内容，不将其放入仓库或交付目录。
4. 用户已在本地终端运行 `bash scripts/sign-release-apks.sh` 并完成签名。该脚本检查非调试包和正确 ID，导出公开证书核对确认过的身份，先 zipalign 再 apksigner，验证两包签名指纹一致、最终对齐和 ID，并输出公开指纹、大小及文件校验和。不会执行 adb；每次输出使用新的 Git 忽略目录 `outputs/release-signing.*`，正式和验收包分别命名，不覆盖旧产物。参考 [apksigner](https://developer.android.com/tools/apksigner) 与 [zipalign](https://developer.android.com/tools/zipalign) 官方说明。签名后不得再修改 APK。

只有签名、产物检查通过并再次核对 `.rc` ID 后才能安装验收包。正式包不覆盖现有 Debug 安装；签名不同不能绕过。届时仅启动 `.rc/com.example.parcelfinder.MainActivity`，不迁移旧私有数据。图库可能同时显示两个入口，应选择“快递找件·验收版”。验收版初始目标为空是预期行为。

### RC1–RC5 用户人工验收（2026-10-01）

设备为 Huawei P40 Pro，应用为“快递找件·验收版” `com.example.parcelfinder.rc`。结果由用户实际执行并报告：

| 项目 | 实际范围 | 结果 |
| --- | --- | --- |
| RC1 | 首页、键盘展开、完整目标清单、固定底部按钮；正式页面无调试入口 | PASS |
| RC2 | App 内截图导入、候选确认／添加／去重、Shelf、前导零 | PASS |
| RC3 | Huawei Gallery 单图／多图分享至验收版，新批次替换旧结果 | PASS |
| RC4 | Camera 正例、边界负例、多目标、红框与震动 | PASS |
| RC5 | 后台返回；使用本地图片进行离线截图识别与 Camera 搜索 | PASS |

用户另外明确执行了拔掉手机与 Mac 数据线、开启飞行模式并断开网络的使用检查，上述涉及功能仍正常，未发现阻塞性问题。没有补写性能数值或 A/B 等级。这只支持本设备、本轮签名验收包的结论，不等于所有设备、完整真实现场或正式 applicationId APK 的原样人工验收。

RC 收尾当时，正式包尚未原样安装验收，密钥备份也未确认；这两个状态已由下方用户最终反馈更新。此前 RC 结果本身仍不能替代正式包验收证据。

### V1.0 正式包最终人工验收与完成状态（2026-10-01）

**用户已手动安装正式 APK，并在 Huawei P40 Pro 完成以下人工验收，结果 PASS。** 用户明确测试应用为正式“快递找件” `com.example.parcelfinder`，不是 `.rc` 验收版。

| 项目 | 用户实际反馈 | 结果 |
| --- | --- | --- |
| 正式界面与键盘操作 | 首页正常，无开发调试入口，键盘展开时主要按钮可操作 | PASS |
| 截图导入与多图分享 | 候选确认、添加、去重、Shelf 和前导零正常 | PASS |
| Camera 搜索 | 正例、边界负例及多个目标的识别、红框与反馈正常 | PASS |
| 后台返回及离线使用 | 拔掉数据线、开启飞行模式并关闭 Wi-Fi 后，本地截图识别与 Camera 搜索仍正常 | PASS |

证据来源仅为本次用户手动安装与人工反馈；助手本轮没有重新执行 ADB、APK 校验和检查、签名检查或自动测试。此前构建／产物核验记录保持原有时间及范围，不将其写成本轮重新执行。没有补写性能数值、A/B 等级、跨设备或完整真实现场全部通过的结论。

用户同时确认**签名密钥备份已完成**；未索取、读取或独立检查密钥、密码或备份。V1.0 在上述本设备验收及本地交付范围内完成，不等于公开发布、上架、创建版本标签或所有未来场景验证完成。归档 APK、版本及签名保持冻结，本次仅更新 README 和本地交付说明，不安装、卸载或修改任何应用数据。

### 冻结产物、源码对应关系与本地交付

- 两份签名 APK 来自上述功能基线，加当时尚未提交的 RC 构建配置（`app/build.gradle.kts`）及名称资源（`app/src/rc/res/values/strings.xml`）。主业务源码相对功能基线无差异；准备阶段已对该配置执行构建／测试，用户随后本地签名并完成 RC 验收。
- 归档前逐项复核配置、资源、脚本与准备阶段内容一致；仅更新说明及验收文档。后续归档提交是保存上述构建配置和证据，**不是重新从归档提交构建、签名或验收的新 APK**。不声称仅检出功能基线就包含 RC 变体，也不把归档提交 SHA 冒充安装包构建时的 HEAD。
- 本次记录的配置 SHA-256：`app/build.gradle.kts` 为 `d1af27a7e527677fe575ad77fdefe80b2859af846e714b44b4096f23e0551b43`；RC 名称资源为 `668825c98872f5c97a3b09a00c9923d5c19e8441326911fb586f1a8a3ce5d17b`。这些是归档时的内容指纹，不是此前单独生成的可重现构建证明。
- 签名原件保留在 `outputs/release-signing.Et3FN7`。本次先复核上表文件 SHA-256 和签名，再原字节复制为 `outputs/delivery/v1.0/快递找件-v1.0.apk` 及 `outputs/delivery/v1.0/验收留档/快递找件-v1.0-rc.apk`；复制后校验和与原件完全一致，签名未变，不重新构建或签名。
- 交付目录仅含上述两包、`安装与使用说明.txt`、`SHA256SUMS.txt`，不制作 ZIP，不放密钥、密码、截图或私人日志。`/outputs/` 已被 Git 忽略；源码提交不含 APK。正式文件名中的 v1.0 只是便于识别，不是 Git 标签或 Release 发布。
- 正式 ID 包上述原样人工验收及签名密钥备份现均由用户确认完成；跨设备和完整真实现场证据边界仍保留，不列为本轮重新测试通过。

## 项目结构

```text
app/src/
├── main/
│   ├── java/com/example/parcelfinder/
│   │   ├── MainActivity.kt
│   │   ├── camera/
│   │   │   ├── CameraController.kt
│   │   │   ├── FrameAnalyzer.kt
│   │   │   ├── OcrRuntimeConfig.kt
│   │   │   ├── BenchmarkSegment.kt
│   │   │   └── OcrBenchmarkRecorder.kt
│   │   ├── ocr/
│   │   │   ├── OcrEngine.kt
│   │   │   └── mlkit/MlKitOcrEngine.kt
│   │   ├── domain/pickup/
│   │   │   ├── PickupCodeMatcher.kt
│   │   │   └── PickupCodeRules.kt
│   │   ├── domain/feedback/FoundFeedbackController.kt
│   │   └── ui/
│   │       ├── ParcelFinderApp.kt
│   │       ├── ParcelFinderViewModel.kt
│   │       ├── camera/
│   │       │   ├── BoundingBoxCoordinateMapper.kt
│   │       │   ├── BoundingBoxOverlay.kt
│   │       │   ├── BoundingBoxStabilizer.kt
│   │       │   ├── FoundHapticFeedback.kt
│   │       │   └── CameraScreen.kt
│   │       ├── home/HomeScreen.kt
│   │       └── theme/Theme.kt
│   ├── AndroidManifest.xml
│   └── res/
├── test/
└── androidTest/
```

UI、Camera 控制、帧分析、OCR 接口与实现、页面状态和取件码规则保持适度分离。当前 `MlKitOcrEngine` 只是 `OcrEngine` 的一个实现，方便后续加入 PP-OCR、自定义模型、匹配、Overlay 和 Tracking，同时避免在项目早期过度设计。

## 构建与测试

建议使用 Android Studio 内置 JDK。当前工程使用 Gradle Wrapper，不依赖系统全局安装 Gradle。

构建 Debug APK：

```bash
./gradlew :app:assembleDebug
```

运行单元测试：

```bash
./gradlew :app:testDebugUnitTest
```

运行 Lint：

```bash
./gradlew :app:lintDebug
```

连接 Android Emulator 或真实设备后运行 UI 测试：

```bash
./gradlew :app:connectedDebugAndroidTest
```

## 开发与版本管理规范

代码标识符使用英文，README、代码解释性注释、KDoc、TODO、FIXME、开发说明和 Git commit 描述尽量使用中文。注释重点解释设计原因、生命周期、性能、坐标转换和模型替换等不直观内容，不机械复述代码。

Commit message 使用“英文类型前缀 + 中文描述”，例如：

```text
feat: 完成 CameraX 实时摄像头预览
fix: 修复摄像头坐标映射错误
perf: 优化实时 OCR 处理延迟
docs: 更新中文项目说明
```

每完成一个 Phase，执行以下流程：

1. 完成代码。
2. Build。
3. Unit Test。
4. UI / Runtime Test。
5. Lint 并修复重要问题。
6. 更新中文 README 和必要的中文注释。
7. 检查 Git 状态与敏感文件。
8. 确认 GitHub 登录用户和 remote 均属于 `chenjy-cn/parcel-finder`。
9. 创建有意义的中文 commit。
10. Push 到 `origin/main` 并记录 commit hash。

## 长期规划

未来可能加入：

- Screenshot OCR
- Dense Shelf 性能回归与更多机型验证
- Notification Listener
- PaddleOCR / PP-OCR
- 自建快递图片 Dataset
- RTX 5080 模型训练
- PyTorch / CUDA
- Quantization
- Android On-device Deployment

## 隐私

当前 OCR 使用随 APK 打包的本地模型，核心识别流程不依赖网络，也没有申请 INTERNET 权限。摄像头画面、快递标签、OCR 结果和取件码不会由当前实现上传服务器。

本仓库必须保持 Private，除非项目所有者未来明确要求改为 Public。
