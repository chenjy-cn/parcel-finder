# Phase 10A — Dense Shelf / Multi-target Stress Benchmark

状态：✅ Phase 10A Dense Shelf / Multi-target Stress Benchmark V1 完成。Huawei P40 Pro 人工 Test A/B/C/C2/D 及 Compact UI 5-target Smoke Test 已完成；客观 Segment 数据须按下面的可取得性限制解读。本阶段未修改 OCR、Matcher、坐标映射、稳定器或自适应分辨率策略。

## 固定合成测试资料

用 Mac 浏览器直接打开 [tools/dense_shelf_fixture.html](tools/dense_shelf_fixture.html)；例如在终端执行 `open /Users/chenjunyu/Documents/Codex/2026-09-20/files-pasted-by-the-user-android/tools/dense_shelf_fixture.html`。页面完全离线，不属于 App UI，也不包含真实包裹信息。选择 Fixture A/B/C/D，字号滑块或浏览器缩放可调，但同组对照测试应尽量固定字号、屏幕亮度、手机距离和浏览器缩放。点击“隐藏控件”可只显示标签；按 Escape 恢复控件，或按 A/B/C/D 键切换 Fixture。每次打开的标签和排列均固定。

固定 Target Pool（按 App 添加顺序）：

`2432, 5821, 7356, 4187, 9064, 2715, 6438, 1594, 8246, 3907, 5173, 2684, 7415, 9362, 1847, 6259, 3571, 8024, 4693, 7138`

固定 Distractor Pool（按 Fixture 截取顺序；全部为合成码）：

`12432, 24321, 58210, 17356, 41870, 90640, 1048, 2159, 3760, 4812, 5903, 6072, 7184, 8295, 9306, 1460, 2579, 3681, 4792, 5804, 6915, 7026, 8139, 9240, 1358, 2469, 3570, 4681, 5792, 6803`

Fixture A：前 5 个 Target + 前 10 个 Distractor，共 15 标签。

Fixture B：前 10 个 Target + 前 20 个 Distractor，共 30 标签。

Fixture C：全部 20 个 Target + 30 个 Distractor，共 50 标签；`2432` 显示为 `8-5-2432`，`5821` 显示为 `9-2-5821`，验证完整取件码语境。

Fixture D：App 仍配置全部 20 个 Target，但页面仅显示 30 个 Distractor，不显示任何真正 Target，用于负例压力测试。Distractor 含 `12432`、`24321`、`58210` 等边界近似值；均不等于 Target，且不应按边界感知规则命中。

## 分段操作

App Camera Debug 页面在顶部紧凑控制条选择与页面 Fixture 相同的 `DENSE_*` Scenario；目标数量不符时 Start 按钮禁用。Type 选择 STATIC 或 MOVING，点击 START；完成后点击 STOP。默认仅显示用户 Found 状态、紧凑 Benchmark 控制和 AUTO/分辨率/状态；按 Details 才展开全部统计，再按 Close details 收起。Segment Stop 在 Logcat 的 `ParcelBenchmark` 输出完整 `SEGMENT_STOP`，只含数量与性能统计，不含目标码或 OCR 原文。

| Test | App Target List | Fixture | Type | 时长 | 人工观察重点 |
| --- | --- | --- | --- | --- | --- |
| A | 前 5 个 | A | STATIC | 15–20 s | 5 个能否最终 FOUND、多红框位置、Preview、误框、震动 |
| B | 前 10 个 | B | STATIC | 15–20 s | 10 个能否最终 FOUND、相对 A 的卡顿、遮挡、AUTO Tier |
| C | 全部 20 个 | C | STATIC | 20–30 s | 累计 FOUND 数、持续漏识别、红框、OCR/Matcher 性能、降档、震动/UI |
| C2 | 全部 20 个 | C | MOVING | 约 15 s | 正常偏慢速度左右移动；发现新目标、目标状态、跟随和 Preview |
| D | 全部 20 个 | D | STATIC | 15–20 s | 应为 0 FOUND、无目标红框、无 Found 震动；特别关注近似值 |

## 最终人工结果

| Test | 人工结果 | 等级 | 证据边界 |
| --- | --- | --- | --- |
| A：5 Target／15 Label STATIC | 整体表现良好、可接受 | 未指定 | 保留原人工结论，不推断等级；未取得 Segment 数值 |
| B：10 Target／30 Label STATIC | 整体表现良好、可接受 | 未指定 | 保留原人工结论，不推断等级；未取得 Segment 数值 |
| Compact UI 5-target Smoke | Camera、红框位置、Found count、Benchmark Start/Stop 通过 | A | 用户人工报告 PASS |
| C：20 Target／50 Label STATIC | 多目标识别整体正常；Preview／操作有一定负担，但未妨碍正常使用 | A- | 用户人工报告通过；未报告 20/20 Unique FOUND，不能补写 |
| C2：20 Target／50 Label MOVING | 正常移动扫描有可感知延迟，跟随不如 Static；仍可完成寻找任务 | B | 当前 V1 已知限制，不据此调整性能参数 |
| D：20 Target／30 Distractor NEGATIVE | 负例压力场景总体无明显问题，误匹配控制与体验可接受 | A- | 用户未提供逐帧零误匹配计数，不补写绝对 0 值 |

### Segment 数值可取得性

完成后读取 Huawei P40 Pro 的普通及全部 Logcat 缓冲区，并在仓库中检索，均未找到本轮 A/B/C/C2/D 的 `ParcelBenchmark SEGMENT_STOP`。这些日志很可能已从环形缓冲区消失；没有保存的截图或独立导出记录可供核对。**以下“数据不可取得”不是数值零。**

| 指标 | A | B | C | C2 | D |
| --- | --- | --- | --- | --- | --- |
| 配置 Target 数／Fixture 设计标签数 | 5／15 | 10／30 | 20／50 | 20／50 | 20／30（全为干扰码） |
| OCR actual rate、p50／p90 | 数据不可取得 | 数据不可取得 | 数据不可取得 | 数据不可取得 | 数据不可取得 |
| 整批 Multi-target Matcher p50／p90 | 数据不可取得 | 数据不可取得 | 数据不可取得 | 数据不可取得 | 数据不可取得 |
| Match／No-match、Unique Targets Found | 数据不可取得 | 数据不可取得 | 数据不可取得 | 数据不可取得 | 数据不可取得 |
| Busy ratio、OCR failures | 数据不可取得 | 数据不可取得 | 数据不可取得 | 数据不可取得 | 数据不可取得 |
| AUTO Tier、实际 Analysis Resolution、Camera errors | 数据不可取得 | 数据不可取得 | 数据不可取得 | 数据不可取得 | 数据不可取得 |

配置数量来自固定 Fixture 设计，不等于系统从 Camera 实测数出的可见标签；D 的“20”指 App Target List。人工观察说明当前测试规模可用，但因缺少 C/C2 的 OCR 与 Matcher 同段时延，**无法用本轮真实数值判断主要成本或证明 20-target Matcher 显著快于 OCR**。之前少量目标的性能记录不能代替 20-target／50-label 同段对照。现阶段不优化 Matcher，也不声称 Matcher 已被量化排除为瓶颈。当前上限继续保持 `MAX_TARGETS = 20`；不提高到 50／100，也不为 C2 从 B 调到 A 而改 OCR interval、分辨率、Smoothing、Hold、Matcher 或坐标算法。

`uniqueTargets` 是本 Segment 内**至少匹配过一次**的不同 Target 数量；`matchFrames` 是有至少一个 Match 的 OCR 帧数，不是匹配目标总次数，也不要求所有红框每帧同时存在。`visibleLabels` 来自固定 Fixture 的设计数量，并非 Camera 自动数出的标签；必须确保实际对准对应 Fixture。`matchingUs` 测同一 OCR Result 对全部配置目标执行一次 Matcher 的耗时。`busyRatio` 为 Busy 跳过帧 / Analyzer 收到帧。`cameraErrors` 是该 Segment 内 CameraController 观察到的错误事件增量，可能包含 bind 失败或 CameraState 错误。OCR p50/p90 与 Matcher p50/p90 独立统计。AUTO Tier 与实际 Analysis 分辨率记录起始/结束值。

每个 Test 由用户单独给 A/A-/B/C/D 人工等级，与客观性能数据分开记录。无需每帧同时看到全部红框；重点是目标在该场景中是否最终能可靠找到。仅凭配置 20 个目标不能宣称真实货架满载性能已通过。

隐私限制：不保存 Camera 图片，不把 OCR 原文或目标码写入 Benchmark Logcat，不使用真实个人或快递资料。数值性能与 Resolution/Camera 错误仍由 `ParcelBenchmark`、Camera 对应 Debug 日志记录；Latest recognition 只在主动展开的 Debug Details 中临时查看，避免把可能含真实个人信息的 OCR 原文写入 Logcat。Benchmark 仅在 Debug UI 人工 Start 后积累当前 Segment 的有限样本；Stop 后可开始独立的新 Segment。
