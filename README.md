# Parcel Finder

## 项目简介

Parcel Finder 用于解决快递驿站中包裹数量较多、用户难以快速找到自己包裹的问题。

用户输入取件码，例如：

```text
2432
```

未来可以使用 Android 手机摄像头扫描大量包裹。App 会在手机本地实时执行 OCR；如果识别到 `8-5-2432` 等包含目标号码的文字，将快速定位目标并提供：

- Bounding Box
- 箭头提示
- 震动反馈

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
- Phase 6：⏳ 性能优化
- Phase 7：⏳ Tracking 和稳定性优化
- Phase 8：⏳ Multi-target Search
- Phase 9：⏳ Screenshot Import

Phase 1 已完成以下内容：

- Kotlin + Jetpack Compose Android 工程
- Pickup Code 输入
- 前后空格清理和字符校验
- Search 页面
- Unit Test
- Android Emulator UI Test
- Android Lint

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

Phase 3 仍未整体完成。PP-OCR 对比、识别策略选择，以及不同 OCR 间隔下的正式性能 Benchmark 仍待后续阶段验证；当前 Emulator 和 P40 Pro 数据仅用于开发验证。

当前 Camera 页面主要按竖屏布局设计，但没有锁定屏幕方向。Camera Preview 上方和下方使用独立 Overlay，当前已实现基础目标匹配和红色 Bounding Box V1；箭头、Tracking 和 Smoothing 尚未实现。

## 项目结构

```text
app/src/
├── main/
│   ├── java/com/example/parcelfinder/
│   │   ├── MainActivity.kt
│   │   ├── camera/
│   │   │   ├── CameraController.kt
│   │   │   └── FrameAnalyzer.kt
│   │   ├── ocr/
│   │   │   ├── OcrEngine.kt
│   │   │   └── mlkit/MlKitOcrEngine.kt
│   │   ├── domain/pickup/
│   │   │   ├── PickupCodeMatcher.kt
│   │   │   └── PickupCodeRules.kt
│   │   └── ui/
│   │       ├── ParcelFinderApp.kt
│   │       ├── ParcelFinderViewModel.kt
│   │       ├── camera/
│   │       │   ├── BoundingBoxCoordinateMapper.kt
│   │       │   ├── BoundingBoxOverlay.kt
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
- Multi-target Search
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
