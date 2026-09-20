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
- Phase 2：⏳ CameraX 实时摄像头预览
- Phase 3：⏳ On-device OCR
- Phase 4：⏳ Target Matching
- Phase 5：⏳ Bounding Box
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

当前版本没有接入 CameraX、Camera 权限、OCR 或网络功能。

## 项目结构

```text
app/src/
├── main/
│   ├── java/com/example/parcelfinder/
│   │   ├── MainActivity.kt
│   │   ├── domain/pickup/PickupCodeRules.kt
│   │   └── ui/
│   │       ├── ParcelFinderApp.kt
│   │       ├── home/HomeScreen.kt
│   │       ├── search/SearchScreen.kt
│   │       └── theme/Theme.kt
│   ├── AndroidManifest.xml
│   └── res/
├── test/
└── androidTest/
```

UI、页面状态和取件码规则保持适度分离，方便后续加入 CameraX、匹配、Overlay、Tracking 和可替换 OCR Engine，同时避免在项目早期过度设计。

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

核心识别功能计划全部在 Android 手机本地运行，不依赖云端 OCR。摄像头画面、快递标签、OCR 结果和取件码原则上不上传服务器。

本仓库必须保持 Private，除非项目所有者未来明确要求改为 Public。
