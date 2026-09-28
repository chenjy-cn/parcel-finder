# Phase 8A — Real-world Robustness Benchmark

本文件只记录合成测试码、性能数字和人工评价；不记录相机画面或真实包裹上的个人信息。各场景发生失败时先记录，不据此直接修改 OCR、Matcher 或坐标算法。

## Test 1 — BASELINE

- Segment ID：`150-BASELINE-502529346900369`
- Scenario / Type：`BASELINE` / `STATIC`
- 合成目标：`2432`；清晰大字、正面、正常距离和光线
- 来源：Huawei P40 Pro 上 Stop 后保留的 Debug Benchmark UI；人工观察由测试者提供
- Duration：页面显示 `33 s`（整数显示，非精确毫秒）
- OCR processed：`205`；Actual OCR rate：约 `6.2/s`
- Match / No-match：`205 / 0`；OCR failures：`0`
- OCR processing median：`76 ms`
- Visible Box Age median：`137 ms`
- Busy / Interval skipped：`0 / 539`
- 人工评价：**A — 稳定识别，体验良好**。Preview 较流畅；Found Feedback 正常；红框持续显示、目标定位基本正确。红框有轻微上下左右 jitter，但当前 V1 使用体验可接受。

当前 Logcat 缓冲区未找到本 Segment 的 `SEGMENT_STOP`。因此 Frames received、OCR processing 平均值/最小值/最大值、Publish Box Age 和 Visible Box Age 的完整分布等字段**无法从本次日志核实，不能推算或补写**。以上是已核实的正式 Baseline 结果，不应表述为“完整 Logcat Summary”。

## Test 2 — FULL_CODE（人工观察）

- Scenario：`FULL_CODE`；合成目标：`2432`；Camera 显示：`8-5-2432`
- 人工评价：**B+ ～ A-**。识别总体较稳定，Preview 较流畅；红框能正确定位目标区域。
- 已知表现：红框有轻微 jitter，大致覆盖 `5-2432` 一带，未完整覆盖最前面的 `8`。测试者仍能明确判断目标包裹的位置，目前不认为阻塞 V1。
- 本条仅记录人工观察；未提供可核实的 Segment ID 或性能数值，不推断 Match 比例、OCR 耗时或 Box Age。

上述现象不触发 CoordinateTransform、BoundingBoxStabilizer、OCR、Matcher 或 Padding 修改。

## Test 3 — NEGATIVE_BOUNDARY Case A

- Segment ID：`150-NEGATIVE_BOUNDARY-505511333152518`
- Scenario / Type：`NEGATIVE_BOUNDARY` / `STATIC`
- 合成目标：`2432`；Camera 显示：`12432`
- 来源：Huawei P40 Pro 上 Stop 后保留的 Debug Benchmark UI；OCR 原文和用户观察由测试者报告
- Duration：页面显示 `16 s`（整数显示，非精确毫秒）
- OCR processed：`103`；Actual OCR rate：约 `6.2/s`
- Match / No-match：`0 / 103`；OCR failures：`0`
- OCR processing median：`57 ms`
- Visible Box Age：无样本（测试中无目标红框），不能写成 `0 ms`
- Busy / Interval skipped：`0 / 305`
- 人工结果：**PASS**。OCR 能识别 `12432`；Matcher 没有误判为 `2432`，未显示 Found、无目标红框、无震动。

当前 Logcat 缓冲区未找到本 Segment 的 `SEGMENT_STOP`；上述数字仅来自 Stop 后页面摘要，未显示的平均值、极值、Publish Box Age 等字段不推算。

## Test 3 — NEGATIVE_BOUNDARY Case B

- Segment ID：`150-NEGATIVE_BOUNDARY-506524320440384`（与 Case A 独立）
- Scenario / Type：`NEGATIVE_BOUNDARY` / `STATIC`
- 合成目标：`2432`；Camera 显示：`24321`
- 来源：Huawei P40 Pro 上 Stop 后保留的 Debug Benchmark UI；OCR 原文和用户观察由测试者报告
- Duration：页面显示 `16 s`（整数显示，非精确毫秒）
- OCR processed：`99`；Actual OCR rate：约 `6.2/s`
- Match / No-match：`0 / 99`；OCR failures：`0`
- OCR processing median：`46 ms`
- Visible Box Age：无样本（测试中无目标红框），不能写成 `0 ms`
- Busy / Interval skipped：`0 / 288`
- 人工结果：**PASS**。OCR 能识别 `24321`；Matcher 没有误判为 `2432`，未显示 Found、无目标红框、无震动。

当前 Logcat 缓冲区未找到本 Segment 的 `SEGMENT_STOP`；上述数字仅来自 Stop 后页面摘要，未显示的平均值、极值、Publish Box Age 等字段不推算。

## Test 3 — NEGATIVE_BOUNDARY Case C

- Scenario：`NEGATIVE_BOUNDARY`；合成目标：`2432`；Camera 显示：`124321`
- 来源：测试者提供的 Huawei P40 Pro 人工观察
- 人工结果：**PASS**。OCR 能识别 `124321`；Matcher 没有误判为 `2432`，未显示 Found、无目标红框、无震动。
- 本次查询时 Logcat 中未找到 `SEGMENT_STOP`，页面也未提供可读取的 Stop 摘要；因此不记录未经核实的 Segment ID、耗时或 Match/No-match 计数。

NEGATIVE_BOUNDARY 三个独立负例的人工结果：`12432`、`24321`、`124321` **均 PASS**。三个字符串虽含有 `2432` 字符序列，但都未被错误判定为目标；其中 Case A/B 的 Stop 后页面分别显示 Match/No-match `0/103`、`0/99`，Case C 仅有人工观察证据。未据此修改 OCR、Matcher 或红框算法。

## Test 4 — DISTANCE Near

- Scenario：`DISTANCE`；人工子场景：`Near`；合成目标：`2432`
- 距离：较近，但仍属于现实使用中合理的近距离；未测量具体厘米数
- 来源：测试者提供的 Huawei P40 Pro 人工观察
- 人工评价：**A — 稳定识别，体验良好**。OCR 识别稳定，Found 正常持续且无明显丢失；Preview 较流畅。红框有轻微跳动，但目标位置正确，不影响寻找。
- 结论：从顾客实际使用角度，当前 Near 距离体验可接受；不据此调整任何核心算法。
- 本次查询时 Logcat 未找到 `SEGMENT_STOP`，当前页面也无可读取的 Stop 摘要；因此不记录未经核实的 Segment ID、OCR 频率、Match 比例或 Box Age。

## Test 4 — DISTANCE Medium

- Segment ID：`150-DISTANCE-556334024077055`（与 Near 独立）
- Scenario / Type：`DISTANCE` / `STATIC`；人工子场景：`Medium`；合成目标：`2432`
- 距离：比 Near 更远，接近正常寻找包裹时的使用距离；未测量具体厘米数
- 来源：Huawei P40 Pro 上 Stop 后保留的 Debug Benchmark UI；人工观察由测试者提供
- Duration：页面显示 `16 s`（整数显示，非精确毫秒）
- OCR processed：`99`；Actual OCR rate：约 `6.1/s`
- Match / No-match：`99 / 0`；OCR failures：`0`
- OCR processing median：`71 ms`
- Visible Box Age median：`154 ms`
- Busy / Interval skipped：`0 / 280`
- 人工评价：**A- — 整体稳定，体验良好**。识别比较稳定，Found 正常持续且无明显丢失；Preview 较流畅。红框仍有轻微 jitter，但定位正常、整体可接受。
- 结论：从真实顾客使用角度，当前 Medium 距离表现可接受；不据此调整任何核心算法。

当前 Logcat 缓冲区未找到本 Segment 的 `SEGMENT_STOP`；上述数字仅来自 Stop 后页面摘要。Frames received、OCR processing 平均值/极值、Publish Box Age 和 Visible Box Age 完整分布等未显示字段不推算。

## Test 4 — DISTANCE Far

- Segment ID：`150-DISTANCE-556627865083260`（与 Medium 独立）
- Scenario / Type：`DISTANCE` / `STATIC`；人工子场景：`Far`；合成目标：`2432`
- 距离：明显比 Medium 更远，但仍是现实寻找包裹时可能出现的距离；未测量具体厘米数
- 来源：Huawei P40 Pro 上 Stop 后保留的 Debug Benchmark UI；人工观察由测试者提供
- Duration：页面显示 `16 s`（整数显示，非精确毫秒）
- OCR processed：`102`；Actual OCR rate：约 `6.2/s`
- Match / No-match：`11 / 91`（Match 占约 `10.8%`）；OCR failures：`0`
- OCR processing median：`38 ms`
- Visible Box Age median：`165 ms`（仅针对有可见目标框时采集的样本）
- Busy / Interval skipped：`0 / 307`
- 人工评价：**D — 基本不可用**。识别明显不稳定，Found 和目标红框经常因目标未检出而消失；偶尔能重新识别 `2432`，但无法稳定依赖此距离寻找。Preview / 整体体感明显卡顿。
- 结论：记录为 Phase 8A Failure Matrix 的远距离失败条件；不立即调整 OCR、Matcher、OCR interval、CoordinateTransform、BoundingBoxStabilizer、Hold 或 Haptic。

当前 Logcat 缓冲区未找到本 Segment 的 `SEGMENT_STOP`；上述数字仅来自 Stop 后页面摘要。Frames received、OCR processing 平均值/极值、Publish Box Age 和 Visible Box Age 完整分布等未显示字段不推算。OCR 吞吐、失败数和 Busy 数未呈现任务堆积或 OCR Task 失败证据；但仅凭这些指标不能确定远距离漏检或 Preview 卡顿的具体根因。

## DISTANCE 汇总与 Failure Matrix

| 人工距离档位 | 人工等级 | 目标识别与使用结论 | 可核实的 Match / No-match |
| --- | --- | --- | --- |
| Near | A | 稳定识别、Found 持续；轻微红框跳动，体验良好 | 未取得 Stop 摘要 |
| Medium | A- | 识别较稳定；轻微红框跳动，正常使用距离可接受 | `99 / 0` |
| Far | D | 经常漏检，Found 和红框消失；不能稳定依赖，Preview 主观卡顿 | `11 / 91` |

**Failure Matrix：DISTANCE / Far。** 在本次设备和目标呈现条件下，可接受的测试范围包含 Near 与 Medium，而 Far 已跨过稳定识别边界。未量测距离或目标在画面中的像素尺寸，因此不能给出通用的厘米阈值，也不能推断所有设备都会出现同样边界。原计划下一场景为 `SMALL_TEXT`，现已暂停后续 Phase 8A Scenario。

## Test 5 — SMALL_TEXT（后续人工补充）

- 人工评价：约 **C-**。小字场景频繁漏检，Found 和目标红框会随检出失败消失；已影响寻找体验。
- 来源：测试者在启动 Phase 8B 前提供的综合人工观察。未取得本项可核实的独立 Segment ID、字号/像素尺寸或性能摘要，因此不写入数值 Recall，也不与 `DISTANCE` Far 的 `11 / 91` 混用。
- 状态：后续 Phase 8A Scenario 暂停；此结果作为 Phase 8B 的另一项 Failure Matrix 输入，不能单独证明低分辨率为唯一根因。

## Phase 8B 后续对照（不覆盖 Phase 8A 原始结果）

Phase 8B 在 Huawei P40 Pro 上使用 AUTO，实际稳定 Analysis 为 `3840×2160`。独立 Far Segment `150-DISTANCE-681868607568067` 持续 `35.3 s`，OCR `217` 次、约 `6.2/s`，Match/No-match `217/0`，Busy `0`、OCR failures `0`，OCR processing median `146 ms`、Publish Box Age median `148 ms`、Visible Box Age median `233 ms`；用户人工评价为 **A**。高分辨率中央目标的红框坐标回归也已人工通过。完整数据和适用边界见 [PHASE8B_HIGH_RESOLUTION.md](PHASE8B_HIGH_RESOLUTION.md)。

用户确认两次 Far 的距离和屏幕字号大致相同，但未量化距离和目标像素尺寸，且测试时长不同。因此旧 `640×480` 的 `11/91`、`D` 与新 `3840×2160` 的 `217/0`、`A` 是同机相似使用条件下的强工程对照，不是严格受控实验；低 Analysis 分辨率可视为主要瓶颈之一，但不能宣称是唯一原因。Phase 8A 的 Small Text `C-` 尚未在 Phase 8B 完成正式复测，仍是后续真实场景回归项目。
