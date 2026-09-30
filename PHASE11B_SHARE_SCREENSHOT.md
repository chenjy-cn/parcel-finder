# Phase 11B — Share Screenshot(s) to ParcelFinder V1 ✅

Phase 11A 的本地 Screenshot Import 是唯一的 OCR／提取 Pipeline。Phase 11B 让 Gallery 等外部 App 通过 Android Share Sheet 送入图片：单图 `ACTION_SEND image/*`，多图 `ACTION_SEND_MULTIPLE image/*`。Huawei P40 Pro／Huawei Gallery 的 M1–M7 人工测试已全部 PASS，当前未发现阻塞性问题；不据此声称所有 Android 厂商 Share Sheet 已验证。

正式用户流程：Gallery／截图应用 → 选择 1–10 张图片 → Share → ParcelFinder → 逐张离线 OCR → 全局 Candidate Merge → 一次 Candidate Review → Add to Targets → Camera Search。V1 一次分享上限保持 10 张。

## 输入与批次边界

- 只接受 1–10 个不同的 `content://` 图片 Uri；超过 10 个整体拒绝并提示 `You can import up to 10 images at a time.`，不暗中截断。`EXTRA_STREAM` 的单 Uri／`ArrayList<Uri>` 与 `ClipData` 项按顺序去重合并；拒绝缺失、非图片 MIME 和非 content URI。只依赖分享方的临时读取权限，不依赖文件路径或永久授权。
- `MainActivity` 冷启动与 `onNewIntent` 热启动均将投递转为一个 transient `SharedImageBatchRequest`。Intent consumed gate 防止同一次投递重放；新的 request ID、Screen generation gate 和取消旧 Job／Recovery 防止上一 Batch 的迟到回调覆盖新 Review。Back 离开后不重放旧 Intent；Target List 不被分享清空。
- Picker 仍是单图 `PickVisualMedia`，与单图 Share 共用批次处理函数；没有独立的多图 OCR 实现。进程重建后不会持久化或自动重试分享 URI，失效时显示可恢复错误。

## 处理与显示

- 串行地逐张执行 `PhotoBitmapLoader`（受控解码、EXIF 旋正）→ Bundled Latin／Chinese OCR Ensemble → ROI Recovery → `PickupCodeExtractor` → 图片内候选合并。每张 OCR 完成后 Bitmap 由现有 Recovery 释放，下一张才开始解码；不同时保留 10 张 Bitmap。
- 全部处理结束后使用 `ScreenshotCandidateMerger` 依 Target 全局去重，HIGH 优先于 POSSIBLE；仅显示一次统一 Candidate Review，HIGH 默认勾选，POSSIBLE 待人工确认。部分图片 decode／OCR 失败时继续后续图片，并显示 `N of M images processed successfully`；全部失败才显示 `Unable to open shared images`（单图为 `Unable to open shared image`）。Processing 显示当前图片序号。
- 仅 Debug 页面展示 Batch 总张数、总耗时、逐张耗时、成功／失败数及 Image 序号来源。多图不会保留各张 OCR 原文诊断。Release 不展示这些性能信息。真实图片、URI、文件名、OCR 原文、Target Code 不写入 Logcat、Benchmark History 或持久化存储，也不上传。
- 用户确认后才按既有去重／`MAX_TARGETS = 20` 规则加入 Target List，并可进入 Camera Search。Camera 实时 OCR 参数与 Phase 11A 提取规则未修改。

## 权限和证据限制

Manifest 仅注册 `image/*` 的 `SEND` 与 `SEND_MULTIPLE`，不注册视频、文本或 PDF；不增加 `READ_MEDIA_IMAGES`、`READ_EXTERNAL_STORAGE`、`INTERNET`、`ACCESS_NETWORK_STATE`。Huawei Gallery 单图和多图 Share Sheet 均已由用户在 P40 Pro 上实际确认显示 ParcelFinder。截图 OCR 全在本机进行；不上传图片，不持久保存图片或 URI，不把 OCR 原文写入 Logcat，也不把取件码写入 Benchmark History。自动化仪器测试按要求只编译 APK，不运行 `connectedDebugAndroidTest`。

## M1–M7 Huawei P40 Pro 人工结果

| 项目 | 场景 | 用户实际结果 |
| --- | --- | --- |
| M1 | Gallery 单图 Share | PASS；单图导入正常 |
| M2 | Gallery 同时 Share 2 张 | PASS；Share Sheet 显示 ParcelFinder，两张均被处理 |
| M3 | 3–5 张 Batch Share | PASS；统一处理，最终只进入一次 Candidate Review |
| M4 | 跨图片重复 Target | PASS；重复取件码正确去重，无重复 Target |
| M5 | 后台 App 收到新 Batch | PASS；新 Batch 正常处理，不混入旧 Candidate，无旧 OCR 结果回写 |
| M6 | Batch Review → Add to Targets → Camera Search | PASS；Candidate 可加入，已有 Target 保留，Camera Search 正常启动 |
| M7 | Home → Import Screenshot／Photo Picker | PASS；Phase 11A 单图 Picker 入口正常 |

边界说明：超过 10 张时的拒绝提示、单张失败后的部分成功、HIGH 覆盖 POSSIBLE 由代码及单元测试覆盖；本次人工 M1–M7 没有单独验证这些边界。原 Photo Picker 仍只选一张。Camera 继续使用单 Latin OCR；Screenshot 保留 Bundled Latin + Chinese OCR、ROI Recovery、Format Families、HIGH／POSSIBLE 和人工确认，Closeout 不修改核心 Pipeline。
