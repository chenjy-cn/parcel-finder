# Phase 8B — High Resolution OCR Recovery（候选版）

Phase 8A 后续 Scenario 暂停。已有人工作用等级：`DISTANCE` Near `A`、Medium `A-`、Far `D`；`SMALL_TEXT` 约 `C-`（后者仅来自人工补充，尚无本轮可核实的独立 Segment 数值）。Far 的 Stop 后页面摘要为 OCR `102`、Match / No-match `11 / 91`、Failure `0`、Busy `0`。这些现象构成分辨率实验的动机，但不足以单独证明低分辨率是根因。

## 设备能力与当前选择

- 查询对象：Huawei P40 Pro，当前默认后置 Camera 0；数据来自真机 `dumpsys media.camera` 的 Camera2 `availableStreamConfigurations` 和最小帧间隔，不依据宣传像素。
- 原实现未设置 ImageAnalysis 分辨率。CameraX 1.5.3 的 ImageAnalysis 默认目标为 `640×480`；既有真机 Frame 也为 `640×480`。
- Camera 0 的常规 `YUV_420_888`（format 35）输出尺寸包含 `640×480`、`1280×720`、`1280×960`、`1920×1080`、`2048×1536`、`3264×2448`、`3840×2160`、`4096×3072` 等；最高常规 YUV 输出为 `4096×3072`，该单流尺寸的报告最小帧间隔约 `33.33 ms`。该能力表**不保证**与 Preview 同时绑定时可取得同样尺寸或速率。
- JPEG still 输出最高 `8192×6144`。这不是连续 ImageAnalysis 候选；本阶段不使用 ImageCapture/JPEG 循环。
- 候选策略从当前后置 Camera2 `getOutputSizes(YUV_420_888)` 动态获取并按像素面积降序排列，首档请求 `4096×3072`。CameraX `ResolutionSelector` 使用常规输出模式、4:3 宽高比优先和 `ResolutionStrategy` 的目标尺寸及向下回退。实际尺寸必须以 `ImageAnalysis.resolutionInfo` 和收到的 `ImageProxy` 为准。
- Preview 未显式修改分辨率。共享 ViewPort、CameraX CoordinateTransform、Bundled ML Kit、150 ms OCR 间隔、KEEP_ONLY_LATEST 与单 OCR Task 机制保持原状。

## 验证边界

离线 Build、Unit Test、Lint、Android Test APK 编译已通过；未运行 `connectedDebugAndroidTest`。已用 `adb install -r` 安装候选 Debug APK。高分辨率对正常距离、Far 和 Small Text 的效果仍须分别真机验证，不得根据能力表或构建成功宣称改善。

安装后已通过 ADB 启动 MainActivity，ParcelFinder 进程存活；但设备处于锁屏状态（Keyguard `showingAndNotOccluded=true`），系统通知遮罩覆盖前台窗口。因此 Preview、CameraX 实际绑定尺寸、OCR 输出及初步 OCR 耗时尚未得到验证；需人工解锁并打开 Camera Search 后继续基础确认。
