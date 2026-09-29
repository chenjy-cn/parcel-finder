# Phase 10B — Preliminary / Proxy Real Parcel Validation

当前阶段结果：**PASS（静态真实货架图片代理验证）**。用户使用当前 ParcelFinder 对一张真实驿站／包裹货架场景图片进行了人工测试，认为系统在高密度真实包裹视觉场景中能够初步实现目标取件码搜索。没有逐项执行现场 R1–R9，也没有提供可核实的独立 Segment 数值；不能将本结果表述为“R1–R9 全部通过”。

## 本次代理验证的证据范围

- 一张静态图片含大量真实纸箱、快递标签、其他文字与数字、条码／二维码、胶带、多种包装材质、不同标签尺寸、画面中的不同表观距离与位置，以及一定程度的透视／角度差异。上述特征来自**同一张图片**，并非分别执行的现场场景测试。
- 用户人工结论为 **PASS**，当前产品在该画面中初步达到预期；未报告可核实的 OCR rate、p50／p90、Busy、误匹配率或其他 Benchmark Segment 数值，因此不补写。
- 既有合成 Dense Shelf 证据：`20` Targets + `50` Labels Static **A-**、Moving **B**、Negative Stress **A-**。合成压力测试和本轮真实图片代理测试相互补充，但不是严格的真实现场运动、反光或遮挡验证。
- 现阶段没有必须阻止继续开发的已知 blocker；接受当前 V1 性能，暂不进行 Tiled OCR、新 OCR Engine、Resolution、Matcher 或 Smoothing 专项优化。

## Deferred：后续有真实现场条件时补测

- R2：真机与标签的真实距离动态变化；图片中的大小／表观距离不等于该测试。
- R3：真机连续角度变化；图片里的透视差异不等于该测试。
- R4：真实动态 glare／reflection。
- R7：真实货架移动扫描。
- R8：人工控制的 partial occlusion。
- R9：严格的真实 Negative Segment。
- R6：多个真实包裹目标的完整现场 Benchmark。
- R1、R5 所对应的正常现场和干扰现场亦未作为独立、可量化的 Segment 完成；本次只能说明静态图片对这些视觉特征有初步覆盖。

以下 R1–R9 方法与空白模板保留供将来回归，**不是本阶段的完成记录**。

## 安全与操作约定

- 只测试有权接触的包裹和标签。不上传或记录照片、OCR 原文、目标码、姓名、地址、电话、运单号或订单号。
- Debug Camera 顶部选择对应的 `REAL_*` Scenario，确认分辨率为 `AUTO`，按场景选择 `STATIC` 或 `MOVING`，点击 `START`；每项结束时点击 `STOP`。不要将不同场景混入同一 Segment。
- `STOP` 同时将聚合 Summary 写入 `ParcelBenchmark` Logcat 和 App 私有 `Results` 历史。历史仅保留最近 20 条，可在 Camera 顶部点 `Results` 查看；记录 Segment ID 即可，不要抄写任何真实标签文字。
- 每个场景给 A / A- / B / C / D：A=真实使用稳定，A-=轻微问题但体验良好，B=问题可感知但仍可用，C=明显影响使用，D=基本不可用。遇到发热、明显卡顿或安全风险可提前停止并注明。
- 一个 Segment 记录整个场景。R3 可在同一 Segment 中连续覆盖轻、中、较大倾斜；无需逐角度建段。R6 若条件不允许 5–10 个包裹，请记录实际可用规模，不要凑数。

## 一次性人工测试 R1–R9

| 编号 | Scenario / Type | 做法（每项独立 Start → Stop） | 观察重点 |
|---|---|---|---|
| R1 | `REAL_BASELINE` / `STATIC` | 有权测试的真实包裹标签，正常距离、正面、正常光线，静止 15–20 秒。 | FOUND 连续性、红框位置、Preview、延迟、首次震动。 |
| R2 | `REAL_DISTANCE` / `MOVING` | 同一标签，从正常距离缓慢移至明显更远、但仍现实可用的距离；不用记录精确距离。 | 远距离能否持续识别，漏检从何时变明显。 |
| R3 | `REAL_ANGLE` / `MOVING` | 同一标签逐渐从轻微、中等到较大倾斜；一个连续 Segment。 | 哪个倾斜程度开始明显漏识别或错框。 |
| R4 | `REAL_GLARE` / `STATIC` | 用塑料袋、透明胶带或光面标签的自然反光；勿制造危险强光。 | OCR/FOUND 是否频繁丢失。 |
| R5 | `REAL_CLUTTER` / `STATIC` | 目标周围有真实印刷文字、其他数字、条码、二维码或 Logo。 | 正确 FOUND、误匹配、错框。 |
| R6 | `REAL_MULTI_PARCEL` / `STATIC` | 让多个有权测试的包裹/标签同时入镜；如条件允许，覆盖 5–10 个包裹区域并配置多个目标。 | 多目标发现、多框、漏掉明显目标、UI 可用性。 |
| R7 | `REAL_MOVING` / `MOVING` | 以正常偏慢速度左右扫描真实包裹区域 15–20 秒。 | Preview、延迟、红框跟随、新目标 FOUND、是否漏过目标。 |
| R8 | `REAL_PARTIAL_OCCLUSION` / `STATIC` | 让标签小部分被包裹边缘、胶带或其他包裹轻微遮挡。 | 识别能力边界；不要求严重遮挡仍识别。 |
| R9 | `REAL_NEGATIVE` / `STATIC` | Target List 有目标，但镜头里只有不含目标的其他真实数字标签。 | 应无错误 FOUND、无错误目标红框、无 Found Haptic。 |

## 一次性反馈模板

请只填写场景标签、Segment ID、汇总指标和主观观察。**不要填写实际取件码或个人信息，也不需要上传包裹照片。**

| 场景 | Segment ID | 人工等级 | FOUND/漏检/误匹配 | 红框/Preview/震动与延迟 | OCR rate、p50/p90；Matcher p50/p90；Busy/Failure；Tier/Analysis（可从 Results 抄） |
|---|---|---|---|---|---|
| R1 REAL_BASELINE |  |  |  |  |  |
| R2 REAL_DISTANCE |  |  |  |  |  |
| R3 REAL_ANGLE |  |  |  |  |  |
| R4 REAL_GLARE |  |  |  |  |  |
| R5 REAL_CLUTTER |  |  |  |  |  |
| R6 REAL_MULTI_PARCEL |  |  |  |  |  |
| R7 REAL_MOVING |  |  |  |  |  |
| R8 REAL_PARTIAL_OCCLUSION |  |  |  |  |  |
| R9 REAL_NEGATIVE |  |  |  |  |  |

另请总体说明：R6 实际同框包裹区域数量、出现的主要 Failure Mode、哪些场景达到可实际使用水平、是否提前终止任何 Segment。未取得的指标写“不可取得”，不要推算。
