# Phase 9A — Huawei P40 Pro 人工测试记录

本文件记录测试者提供的 Huawei P40 Pro 真实设备观察；没有保存相机画面，也不把人工结论扩展为未执行的 20 Target 满载性能测试。

## Test A — Single Target Compatibility：PASS

- Target List：`2432`。
- 人工观察：`2432` 正常识别；目标进入 FOUND，红框正常出现并跟随；首次找到时短震一次，持续 FOUND 没有重复震动；Preview 与 Adaptive Resolution 正常。
- 持续对准约 10 秒时红框仍有非常轻微的 jitter，但测试者认为实际使用完全可接受，不构成阻塞。
- 人工等级：**A**。结论：单目标行为与 Phase 8B 基本兼容。
- 来源：测试者本轮 Huawei P40 Pro 人工报告；没有把该观察扩展为其他设备或长期稳定性结论。

## Test B–H — 人工结论

以下均为测试者本轮报告的最终人工结果。除 Test A 外，本次汇总没有提供逐帧日志、时长或数值性能摘要，因此只记录场景、PASS 结论及测试者给出的总体观察，不补写未经报告的细节。

| 测试 | 场景 | 结果 |
| --- | --- | --- |
| Test B | 两个目标顺序识别 | **PASS** |
| Test C | 两个目标同时识别 | **PASS** |
| Test D | 数字边界负例 | **PASS** |
| Test E | 完整取件码 | **PASS** |
| Test F1 | 三个目标顺序识别 | **PASS** |
| Test F2 | 三个目标同时识别 | **PASS** |
| Test G | Back 后目标列表保留／删除 | **PASS** |
| Test H | 重复目标拒绝 | **PASS** |

测试者最终确认：少量目标下，各 Target 独立 FOUND／SEARCHING、Bounding Box、Found/Box Hold、Stabilizer、Found Feedback 均正常；同一批次多个首次 FOUND 的震动合并逻辑正常。单目标兼容、边界匹配及完整取件码均通过。Phase 9A Multi-target Search V1 的 Huawei P40 Pro 总体人工等级为 **A**。

限制：当前只对少量目标完成上述人工验证；`20` 个 Target 加大量真实货架标签时的识别率、匹配耗时、Preview 流畅度与稳定性尚未正式测量。后续应独立进行 Dense Shelf / Stress Benchmark，不能把本次 PASS 解释为满载验证。
