# Phase 12B — Chinese UX & IME-friendly UI V1（✅ 完成）

在 Phase 12A 稳定基线上完成正式界面的简体中文化与 Home 键盘交互优化；Camera、截图 OCR、Share Batch、Matcher、Shelf Target 数据规则均未改变。

## 实现范围

- Home 的“摄像头找件”和“从截图导入”置于独立的 IME-aware 底部操作区；目标列表可滚动，最多 20 个目标也不必滚到列表底部才能找操作按钮。使用 Compose Insets、`imePadding()`／`navigationBarsPadding()` 与系统 `adjustResize`，没有设备专属像素偏移。点击操作会清除输入焦点并收起键盘。
- 输入框继续使用 `KeyboardType.Text`，保留用户选择中文输入法布局的能力。最终键盘布局仍由实际 Android IME 决定。
- 用户可见 App Label 改为“快递找件”；Home、Camera 主状态、截图导入、候选确认、分享错误与常见校验提示统一为自然的简体中文。正式文案集中在 `strings.xml`，Debug-only 工程诊断可保留英文。Shelf Target 仍以 `F102 · 3103` 等紧凑形式显示。
- 删除目标和候选复选框补充中文可访问描述。Manifest 没有新增网络或存储权限，分享图片与 OCR 原文仍不持久保存或上传。

## Huawei P40 Pro 人工结果

用户一次性完成 UX1–UX8，全部 **PASS**，总体结论 **PASS**，未发现 Phase 12B 阻塞性 UX 问题。

| 用例 | 范围 | 结果 |
| --- | --- | --- |
| UX1 | 添加 `2432` 后键盘展开，直接点击“摄像头找件” | PASS |
| UX2 | 键盘展开，直接点击“从截图导入” | PASS |
| UX3 | Home 中文文案、目标和货架展示 | PASS |
| UX4 | Camera 中文主状态、Found／Searching／全部找到 | PASS |
| UX5 | 单图导入与 Candidate Review 中文文案 | PASS |
| UX6 | Huawei Gallery 单图／多图 Share 后 Review 中文文案 | PASS |
| UX7 | `F102 · 3103` 在 Home／Camera／Back 后保留 | PASS |
| UX8 | Camera、截图、多图 Share、Target 状态回归 | PASS |

本结论基于当前 Huawei P40 Pro 人工测试；不代表所有屏幕尺寸和输入法都已验证。`connectedDebugAndroidTest` 未在该设备运行，以避免测试流程卸载目标 App。
