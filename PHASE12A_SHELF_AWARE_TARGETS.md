# Phase 12A — Shelf-aware Targets V1（✅ 完成）

在 Phase 11B 稳定基线 `ac6b090` 上开发。Screenshot Candidate Review 已有 `targetCode` 与 `shelfHint`；本阶段仅将用户确认的 Shelf 作为 Target metadata 保留。Camera Matcher、OCR、坐标映射、分辨率、间隔、Hold、Smoothing、Haptic 均不改。

## V1 数据和去重

- `SearchTarget.id` 与 `code` 继续是规范化的 Camera 取件码；`shelfHint` 可为空。手动添加 `2432` 没有 Shelf。Screenshot／Share 确认后可显示 `F102 · 3103`、`4-3 · 6011` 等；前导零保持原样。
- 同码是同一个 Camera Target。原目标没有 Shelf 时，导入带 Shelf 的候选会补全，而不是新增 Target。手动重复输入仍按原规则提示重复。删除 Target 会连同 Shelf metadata 一起删除。`MAX_TARGETS = 20` 不变，已有 20 个目标时仍允许给现有目标补充 Shelf。
- 同码出现不同 Shelf：V1 不制造两个 Camera 无法区分的目标。保留先保存的 Shelf，并设置持久的 `Shelf conflict` 标记；Home／Camera 显示警示，导入结果显示冲突计数，要求用户核对原短信。跨图同置信度的 Shelf 证据在确认时保留用于冲突判断；较弱 POSSIBLE 不覆盖 HIGH。**V1 不保存第二个 Shelf，也不尝试让 Camera 区分两个同末四位包裹。**若 Phase 11A 单图 OCR 内部已把不同 Shelf 合并为一个候选，当前阶段不改变该 Merge，因而无法恢复被其丢弃的另一 Shelf；这仍是已知限制。
- Camera OCR 和 Matcher 继续只接收 `code`，如 `3103`；不要求画面出现 `F102`。Found count、红框和反馈状态仍以稳定 `id` 工作。Camera 顶部轻量状态行显示 Shelf 标签与冲突警示，不扩大 Debug 卡片。

## SavedState 和隐私

- 原 `target_codes` 字符串列表继续写入；新增 versioned `target_records_v1` 仅保存规范化 code、短 Shelf hint 和冲突标记。恢复时优先新记录；旧 `target_codes` 列表、旧单目标搜索状态及可读取的旧 SearchTarget 列表均以无 Shelf 的目标兼容恢复。无须清除 App Data。
- 只在现有 Target SavedState 中存找件所需的短 Shelf。完整短信、OCR 原文、图片、URI、手机号和地址不进入 Target Model，也不写 Logcat 或 Benchmark History。分享批次仍为临时内存状态。
- 当前仍沿用项目已有 SavedStateHandle 生命周期语义；不宣称这是独立的长期数据库或跨卸载备份。

## SA1–SA6 Huawei P40 Pro 人工验证

| 测试 | 验证范围 | 人工结果 |
| --- | --- | --- |
| SA1 | 手动 `2432` 无 Shelf；Camera 对准 `2432` 正常 Found | PASS |
| SA2 | 截图确认 `F102-3103` 后保留 `F102 · 3103` | PASS |
| SA3 | 截图／分享导入 `4-3-6011`、`10-6-7252`，保留对应 Shelf | PASS |
| SA4 | 手动 `3103` 导入 `F102-3103` 后，同码目标补全 Shelf、不重复新增 | PASS |
| SA5 | 带 Shelf Target 跨 Home／Camera／Back 保留，Found 正常 | PASS |
| SA6 | 多图 Share 的多个 Shelf 候选加入目标后，Camera 按末四位找到目标 | PASS |

用户已报告 SA1–SA6 全部 PASS，总体达到预期标准，无阻塞性问题。此结论限于当前 Huawei P40 Pro 的人工测试；同码不同 Shelf 在 V1 仍只保留一个 Camera Target，并需用户核对冲突警示。
