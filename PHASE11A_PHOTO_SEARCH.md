# Phase 11A — Screenshot Pickup Code Import V1（已完成）

旧「已知 Target → 导入货架照片画框」P1–P8 计划已暂停，不作为当前主要用户功能。本阶段正式产品流程为：短信截图 → 设备本地 OCR → 多格式取件码提取 → Candidate Review 人工确认 → 加入 Target List → Camera Search。F1／F2 早期成功及 F3、R1–R4 Latin-only 失败均保留为历史证据。针对截图导入加入随 APK 打包的 Latin + Chinese 双模型 Ensemble 后，用户使用多张真实短信截图（包括此前最困难的完整多短信截图）人工测试，最终判定 **PASS，无阻塞性问题**。这是一组真实样本下的 V1 结论，不代表所有快递公司、驿站、未知格式或所有 OCR 帧都正确。

## 实现与边界

- `Import Screenshot · 从截图识别取件码` 不要求事先有 Target。系统 `PickVisualMedia` 选择一张图；Huawei P40 Pro 已用多张真实短信截图人工验证当前 V1，未知新格式仍需用真实样本扩展。
- 保留受控 Bitmap 解码与 EXIF 旋正：最长边约 `4608` 像素、约 `13 MP`，仅在内存中处理；旋转时可能短暂存在第二份受控 Bitmap。全图先串行执行 Bundled Latin OCR、再执行 Bundled Chinese OCR；两套 Block／Line／Element 结果**分别**进入同一个 `PickupCodeExtractor`，随后按 Target 合并。未解决的疑似码形区域可从两套 OCR 几何结果中选取，先去除重复／已由完整 HIGH 结构解决的区域，再从已旋正 Bitmap 裁剪。裁剪按框宽／高分别扩边约 15%／25%，再以约 2×（小 ROI 可 3×）放大；每个 ROI 依次用 Latin、Chinese OCR，**整张图合计最多 8 个 ROI**，单 ROI 输出最长边 1200 像素、至多约 100 万像素。ROI 坐标不套用 Camera 坐标变换，截图及 ROI Bitmap 在 OCR 完成或取消清理后释放。
- 真实失败帧的 OCR Block／Line 均含完整三段码，后面紧跟 OCR 噪声字母。旧 detector 使用 `(?<![0-9A-Za-z])`、`(?![0-9A-Za-z])`：并非 `matches()`、整行锚定或 `\b`，且已使用 `findAll`；但末段后紧跟字母会触发过严的负向边界。现统一使用 `(?<![0-9])` 与 `(?![0-9])`，即只禁止紧邻额外数字。没有号码特判。所有 Exact Line／Full Block／Element Sequence／Cross-line 策略共用同一个 detector，继续完整遍历所有 Block／Line／Element，不按首个结果停止。Camera 输入继续原扁平结果路径，模型未更换。
- HIGH 支持三个结构族：`NUMERIC_THREE_PART`（1–2 位数字／1–2 位数字／4 位数字）、`ALPHANUMERIC_THREE_PART`（英文字母开头、总长 2–5 位且含数字的货架段／1–2 位且包含数字的位置段／4 位数字）、`ALPHANUMERIC_SHELF_PLUS_TARGET`（同样的字母开头货架段／4 位数字）。例如 `4-3-6011` → Target `6011`、Shelf `4-3`；`A1-7-0253` → `0253`、`A1-7`；`F102-3103` → `3103`、`F102`。数字贴在字母货架段左侧可能是 OCR 污染，只能进入 Screenshot-only POSSIBLE 恢复，不直接视为 HIGH。前导零以 String 保留，不从 OCR 中臆造遗漏的字母。纯数字两段式和独立四位数字不自动提取。兼容 `-`、`–`、`—`、`－`、`−`、全角数字和横线周围空白。Full Block 可识别分隔符与数字之间的换行，但跨行必须同 Block 且相邻 Line 几何接近。Element Sequence 依据行内顺序、基线、间距和高度重建。`_`、`/`、`|`、`.`、`·` 或有严格几何证据的数字三段式分隔符丢失仅为 **POSSIBLE**，默认不勾选；长连写数字不自动拆分。相同 Target 只显示一个候选，HIGH 覆盖 POSSIBLE；同图可提取多个不同格式族。
- 日期／电话过滤改为结构和局部语境：长手机号、普通四位数字、年-月-日结构本身不符合三段目标格式；带「电话／订单号／日期」局部语境的相似结构拒绝。普通「订单」文字不否决其后明确的三段码。没有再按目标数字值或年份范围排除，避免误伤合法号码。**无上下文且外形完全相同的三段日期／电话无法确定性区分，须由用户审核**。
- 按 `targetCode` 只显示一个候选：完整结构的 HIGH 优先于 POSSIBLE；同置信度时优先结构更完整、格式族更明确的证据。Latin 与 Chinese 都得到同一 Target 时不能重复展示；若只是带噪声 fallback，即使两模型都有类似噪声，也**不得**自动升级 HIGH。Debug-only 可标注 LATIN、CHINESE、BOTH、ROI_LATIN、ROI_CHINESE 等来源；Release 不需要展示模型来源。
- Debug 页默认关闭的 `OCR Diagnostics` 显示两模型的 Block／Line／Element；`Candidate Diagnostics` 显示 Strategy、Format Family、Matched substring、归一化结构、Target、Shelf、Accepted／Rejected、原因及 Confidence。性能诊断仅记 Latin 全图、Chinese 全图、ROI 恢复和总处理耗时的数值，不把 OCR 文本或个人信息写入性能日志。最多保留当前屏幕内 250 条决策，换图或离页清空。Release 使用 `BuildConfig.DEBUG` 移除入口且不持有原 OCR Result／诊断。内容不写 Logcat、文件、偏好设置、Benchmark History 或 Git。
- F3 的 Debug OCR Element 为 `3A302-40128`，与截图可见的 `A302-4012` 不同；R2 中视觉 `F102-3103` 在 Latin 全图与 ROI 中均出现严重的首尾额外数字污染。这是进入 Extractor **之前**的 OCR 不稳定，不能仅靠扩大 HIGH Regex、ROI padding 或噪声子串规则解决。Chinese OCR 只用于截图，不加到 Camera。若所有全图和局部 OCR 仍只提供带额外数字的证据，保守 fallback 最多给出默认不勾选的 **POSSIBLE**，不得把带额外数字的近似码直接判为 HIGH，也不得从长数字串任意截取四位。
- Review 页面优先显示最后四位 Target，小字显示 `Shelf … · 原码`。High 候选默认勾选，Possible 默认不勾选；均可手动选择或取消。点击 `Add to Targets` 后**只添加 targetCode**，调用现有 `SearchTargetList.add` 的规范化、去重和 `MAX_TARGETS = 20` 检查；显示已添加／重复／超上限数量。成功后可直接 `Start Camera Search`，不自动提交 Home 未完成的输入草稿。无候选时显示 `No pickup codes found` 并可重选。
- `Choose another screenshot` 清空上一张候选和确认状态；generation gate 拒绝迟到的 decode、Latin OCR、Chinese OCR 或 ROI 回调覆盖新图。普通 Compose 重组不重新选图或 OCR。Activity 重建后 V1 可能需要重新选图。旧静态照片红框搜索纯代码暂留但无用户入口，不参与此流程。
- 两个 Text Recognizer 都使用随 APK 打包的 on-device ML Kit 模型；**仅开发构建依赖可能需要一次下载，App 运行时不请求模型动态下载**。不复制、缓存或上传截图／ROI；不记录 OCR 全文、候选码、电话、地址、URI 到 Logcat／Benchmark History。原文和决策仅可在当前 Debug 屏幕临时查看；Release 不显示。只将**用户确认**的目标码存入原有 Search Session 的 SavedStateHandle。无相册读取、`INTERNET`、`ACCESS_NETWORK_STATE` 权限。Camera Pipeline、Matcher、OCR interval 和 Adaptive Resolution 均未更改；不能把截图双模型的耗时当成 Camera 实时 OCR 耗时。
- Chinese OCR 使用 `com.google.mlkit:text-recognition-chinese:16.0.1` bundled artifact；APK 中已核对含 `Hani_ctc` 中文模型资源，Debug 权限清单无 `INTERNET`／`ACCESS_NETWORK_STATE`。开发期依赖获取后，Debug／Release 均已在 `--offline` 模式构建通过。同一变体 APK 相比本轮 Ensemble 代码和依赖加入前分别增加约 619 KB（Debug）和 661 KB（Release unsigned）；差值同时包含新代码与依赖，不能归因于依赖单项，也不代表所有设备的安装体积。

## F1–F5 人工结果

以下是用户在 Huawei P40 Pro 上对 Recovery 之前版本的人工结果，不应改写为 Recovery 的验证结果。真实短信和截图无需上传。

| 测试 | 截图内容 | 人工结果 |
| --- | --- | --- |
| F1 | 同图 `4-3-6011` 与 `10-6-7252` | **PASS**：一次得到 `6011`、`7252`，Shelf 分别为 `4-3`、`10-6` |
| F2 | `A1-7-0253` | **核心 PASS**：得到 `0253`；OCR 偶尔丢失 `A`，不臆造字母 |
| F3 | `A302-4012` | **FAIL**：OCR Element 为 `3A302-40128`，未生成 `4012` 候选 |
| F4 | `F102-3103` | **未稳定通过**：同类字母货架码提取仍不稳定 |
| F5 | 含多条字母货架码的完整短信 | **未稳定通过**：不能声称所有目标均已提取 |

F3 的证据指向 OCR corruption，不证明 Parser 对干净的 `A302-4012` 不支持。F4／F5 不补写未观察到的逐码统计。

## R1–R4 Latin 全图／ROI Recovery 人工结果（不足以通过）

这些是加入 Chinese OCR **之前**的 Huawei P40 Pro 真实结果，保留为失败证据；不能改写为 Ensemble 的测试结果。

| 复测 | 内容 | 实际结果 |
| --- | --- | --- |
| R1 | 单条 `A302-4012` | 出现 `4012`，但仅为 **POSSIBLE**、默认不勾选；尚未稳定达到 HIGH |
| R2 | 单条 `F102-3103` | **FAIL：无 Candidate**；Latin 全图及 Latin ROI 均严重污染码边界 |
| R3 | 含 `A302-4012`、`F102-3103`、`F203-4101`、`E204-5009` 的完整多短信截图 | 四个期望 Target 中仅出现 `3103`，其他三项遗漏；同一格式的效果受截图布局／邻近中文影响明显 |
| R4 | 同图 `4-3-6011` 与 `10-6-7252` | 数字三段式回归 **PASS**：仍得到 `6011`、`7252`，Shelf 分别为 `4-3`、`10-6` |

上述结果指向 Screenshot OCR 的稳定性瓶颈，并不证明扩大 Regex、增加固定 ROI padding 或放宽 HIGH 边界能安全解决。不要发送完整短信、手机号、地址或截图。

## Bundled Latin + Chinese Ensemble 最终人工结论

用户使用多张真实短信截图完成最终人工测试，并明确判定 Phase 11A **PASS**。实际覆盖简单与困难样本：同图两个数字三段式码、保留前导零的字母数字三段式码、`A302-4012`／`F102-3103` 等字母货架格式，以及包含多条短信 Bubble、中文正文、手机号、日期、时间、普通包裹尾号和多个英文字母 Shelf Code 的困难完整截图。该困难截图当前达到用户认可的可接受提取效果。用户未提供每一张截图的逐目标 HIGH／POSSIBLE、默认勾选或完整四目标计数，因此**不补写逐项 E1–E5 的虚构数值或 4/4 结论**。

| 已确认能力 | 真实人工结论 |
| --- | --- |
| `4-3-6011` 与 `10-6-7252` | 同一 Screenshot 可同时提取 `6011`／`7252`，Shelf 为 `4-3`／`10-6` |
| `A1-7-0253` | 提取 `0253`，保留前导零 |
| `A302-4012`、`F102-3103` | 分别可提取 Target `4012`、`3103` |
| 多条字母货架格式的完整短信截图 | 当前实际提取效果可接受；总体 PASS，未记录逐码置信度和完整计数 |

Candidate Review 继续作为必要的误报防线：HIGH 默认勾选，POSSIBLE 默认不勾选，用户确认后才将 Target 加入列表。普通包裹尾号、电话和日期不因独立数字而自动构成已支持的结构化取件码；但不能据本轮汇总断言所有未知干扰格式均被排除。真实短信和截图无需上传。

## 原一次性 S1–S6 计划（历史方案，未作为本轮验收清单）

下表仅留存原测试方案；本轮最终 PASS 来自用户对多张真实短信截图的人工结论，不把未逐项执行的 S2–S6 写成通过。真实短信和截图无需发送给开发者。

| 项目 | 操作 | 预期 |
| --- | --- | --- |
| S1 单条短信 | Home 点 `Import Screenshot`，选择一张含清晰三段取件码的短信截图。 | 系统 Picker 可选图，展示一个候选；最后数字段正确，未确认前不进 Target List。 |
| S2 多个码 | 选同一张包含两个不同三段码的截图。 | 出现两个去重候选；可分别勾选／取消；只添加选中项。 |
| S3 横线与空格 | 用含 Unicode 横线或 `4 - 3 - 6011` 类格式的截图。 | 候选完整码统一显示普通 `-`，目标为最后一段。 |
| S4 普通数字干扰 | 选有日期、时间、电话、订单号及普通四位数字的截图。 | 普通数字不因四位而自动导入；如有误候选，记录具体类型并取消勾选。 |
| S5 更换截图 | 先选有候选截图，再点 `Choose another screenshot` 选择不同图片或取消。 | 旧候选立即清除，迟到 OCR 不回写；无候选图显示 `No pickup codes found`。 |
| S6 端到端 | 从空或已有目标列表导入并确认候选，点 `Start Camera Search`。 | Target List 正确去重、最多 20 个；Camera 用刚添加的码搜索，原有目标也保留。 |

测试如遇 OCR 漏字、格式不支持、Picker 失败或手机性能异常，请标明「未通过／未测」，不要以单元测试代替真机结论。
