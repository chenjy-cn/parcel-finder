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

Phase 8A 在此暂停，后续 Scenario 尚未开始。上述现象不触发 CoordinateTransform、BoundingBoxStabilizer、OCR、Matcher 或 Padding 修改。
