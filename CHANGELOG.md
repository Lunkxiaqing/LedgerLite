# Changelog

本文件记录 LedgerLite 的对外版本变更。版本号遵循语义化版本规则，并同时递增 `versionCode`；发布规则见 [docs/RELEASE.md](docs/RELEASE.md)。

## 1.0.1 — 2026-12-21

修复版本（versionCode 2；Room schema version 1；可从 1.0.0 覆盖升级并保留本机数据）。

### 修复

- 修复微信支付通知 `微信支付 / 已支付 4.00元` 在某些情况下未进入待记账队列的问题：
  - 不再无条件跳过 `FLAG_GROUP_SUMMARY` 通知；分组通知与普通通知适用相同的来源、关键词与金额规则；
  - 通知文本读取扩展到全部公开 extras 载体，包括 `EXTRA_TITLE_BIG`、`EXTRA_CONVERSATION_TITLE`、`EXTRA_SUB_TEXT`、`EXTRA_SUMMARY_TEXT`、`EXTRA_INFO_TEXT`、`EXTRA_TEXT_LINES`、`EXTRA_MESSAGES` / `EXTRA_HISTORIC_MESSAGES`（MessagingStyle）与 ticker；
  - 解析和关键词匹配前归一化 NBSP、窄空格、全角空格等不可见空白；
  - 增加 PENDING 兄弟去重：同一来源、相同金额、不同 notification key 且时间相差在 ±15 秒内的通知视为同一笔支付的子通知 / group summary，不会重复入队；窗口外或前一条已处理后的同金额通知仍可正常入队。

### 新增

- **权限与隐私 → 通知诊断**：默认关闭的本地诊断记录，用于排查「通知已显示但未进入队列」。启用后仅保存最近 24 条微信 / 支付宝通知的标题、正文、extras 字段名、flags / groupSummary 与处理决定，后可查看、复制到剪贴板、清空；不记录其他应用通知，不上传。
- 诊断界面显示监听服务的当前连接状态、最近连接时间与已记录条数。
- 新增 7 个 JVM 测试（真实支付文案、通知文本组合、诊断记录格式）与 3 个 Android 仪器测试（MessagingStyle-only 读取、group summary flags、±15 秒兄弟去重）。

### 验证

- JVM 单元测试：36 / 36 通过。
- Android 仪器测试：13 / 13 通过（Android 12 / API 32 模拟器）。
- 正式版 1.0.1 在 Android 12（API 32）模拟器上完成 1.0.0 → 1.0.1 覆盖升级（账本数据保留），并验证：
  - `微信支付 / 已支付 4.00元` 进入待记账队列并解析为 `¥4.00`；
  - MessagingStyle 通知（`已支付 5.60元`）与 group summary 通知（`已支付 6.70元`）均可入队；
  - 通知诊断可分别记录已入队、关键词未命中等处理结果。
- 发布 APK：`dist/LedgerLite-1.0.1.apk`，SHA-256 `5087317F37F88B0B3850BA61C7B6D42C439167135D268450531C2A7625BF8846`。

完整结果及残余风险见 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)。

## 1.0.0 — 2026-12-20

首个正式版（versionCode 1；Room schema version 1）。

### 功能

- 完全本机的记账应用：无 `INTERNET` 权限，无广告 / 统计 / 云同步 SDK。
- 微信 / 支付宝通知监听（用户手动授权）：来源包名与支付关键词双重过滤，品牌名不作为关键词。
- 确定性金额解析：`¥` 前缀、`元` 后缀、关键词附近小数三条规则；无匹配时金额留空并显示「金额待填写」。
- 待记账队列：通知先以 `PENDING` 入队；卡片展示来源、原文摘要、时间和金额；点按打开预填记账面板，左滑忽略；确认时与正式流水写入同一 Room 事务。
- 分区 → 条目 → 细则 → 金额 Bottom Sheet：横向 Chip 选择、自动记住上次分区 / 条目、Sheet 内新建分区或条目、自动 `其他` 兜底条目、自定义记账键盘。
- 统计页：本周 / 本月 / 上月 / 本年 / 自定义，分区与条目多选，环形图 / 柱状图 / 折线图，单分区自动按条目拆分，上期对比与移动平均；Room / SQLite 聚合下推。
- 分区与条目管理：仅支持软归档 / 恢复，不提供物理删除。
- 首次启动权限与隐私说明；Android 12+ Material 3 动态取色与深色模式；通知监听自检、HyperOS / MIUI 的 Intent 降级与悬浮窗回退指引；开机检查监听并视情况发送普通提醒。

### 发布工程化

- 正式版使用独立 release 密钥签名（RSA 4096，APK Signature Scheme v2），`debuggable=false`，启用 R8 与资源压缩；调试工具 Activity 不进入 release APK。
- 引入 `keystore/ledgerlite-release.jks` 与 `keystore.properties` 的签名配置（不纳入版本控制）；缺少签名材料时 release 构建会明确失败。
- 发布与版本管理规则见 [docs/RELEASE.md](docs/RELEASE.md)，当前 1.0.1 使用同一 release 证书。

### 验证

- JVM 单元测试 29 / 29 通过；Android 仪器测试 10 / 10 通过。
- 正式版 APK 在 Android 12（API 32）模拟器上完成了安装、首次启动说明、权限页 / 系统设置跳转、手工记账、统计查询与环形图、通知入队与确认入账验证。
- 1.0.0 阶段的 Android 17（API 37）模拟器兼容性验证与截图保存在 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)。

### 已知限制

- 关键词过滤不是语义理解；包含支付关键词的聊天或营销文案可能进入队列，需用户确认或左滑忽略。
- 原始通知文本（可能包含商户、订单信息）保存在本机未加密 SQLite 中，确认或忽略后不自动清理。
- 仅处理 `com.tencent.mm` 与 `com.eg.android.AlipayGphone`；其他包名不在处理范围。
- 不提供云备份、跨设备同步或应用内导出；卸载或清除应用数据会删除账本。
