# LedgerLite 发布与签名规范

## 当前正式版

| 字段 | 值 |
|---|---|
| versionName | `1.2.0` |
| versionCode | `4` |
| 应用包名 | `com.ledgerlite.app` |
| APK | `dist/LedgerLite-1.2.0.apk` |
| APK 大小 | 1,920,781 bytes |
| APK SHA-256 | `B55315A74FACA0B3477336282B4871ACD1BEC70679075E5DD063C1DB58FB3741` |
| Room schema | version 2（v1 → v2：`transactions` 新增 `isArchived`，迁移自动执行） |
| 构建类型 | `release`：R8 代码压缩 / 资源压缩，`isDebuggable=false`，不含调试工具 Activity |
| 签名 | 独立 release 密钥，APK Signature Scheme v2，RSA 4096 |
| 签名证书 DN | `CN=LedgerLite, OU=Mobile, O=LedgerLite, L=Unknown, ST=Unknown, C=CN` |
| 签名证书 SHA-256 | `f30a343a8c6e80a47af746f814b1c346ec5c60f8de43fe78540a412210308929` |
| 公开证书 | `dist/LedgerLite-release-cert.pem`（仅公钥） |

验证命令：

```bash
apksigner verify --verbose --print-certs dist/LedgerLite-1.2.0.apk
sha256sum dist/LedgerLite-1.2.0.apk
```

Windows 环境可使用 `Get-FileHash dist\LedgerLite-1.2.0.apk -Algorithm SHA256`。`apksigner` 位于 Android SDK 的 `build-tools/35.0.0/`。

## 历史版本

| 版本 | versionCode | Room schema | APK | SHA-256 |
|---|---:|---:|---|---|
| 1.2.0 | 4 | 2 | `dist/LedgerLite-1.2.0.apk` | `B55315A74FACA0B3477336282B4871ACD1BEC70679075E5DD063C1DB58FB3741` |
| 1.1.0 | 3 | 1 | `dist/LedgerLite-1.1.0.apk` | `9723CA62A9B3EE0061D494A20F1FEBA59F98C886E72D8F0FFAA57927ED92997B` |
| 1.0.1 | 2 | 1 | `dist/LedgerLite-1.0.1.apk` | `5087317F37F88B0B3850BA61C7B6D42C439167135D268450531C2A7625BF8846` |
| 1.0.0 | 1 | 1 | `dist/LedgerLite-1.0.0.apk` | `F160D2123CC9F17697428318456E44F585D911DEA6C1C3FB5D26B7C1BA07086F` |

全部版本使用同一 release 证书，已安装任一旧版本的设备都可以直接覆盖安装 1.2.0（`adb install -r`，不要先卸载）。从 schema v1 升级时 Room 自动执行 `MIGRATION_1_2`：仅给 `transactions` 追加 `isArchived INTEGER NOT NULL DEFAULT 0`，所有旧行保持原样并视为在用流水。覆盖安装后 `MY_PACKAGE_REPLACED` 会自动重新拉起后台常驻保护。历史 APK 保留在 `dist/` 供回退使用（回退到更低的 versionCode 需要先卸载，会清除本机账本；1.1.0 及更早版本无法识别已归档的流水，会把它们当作在用流水显示）。

## 版本号规则

每个对外发布的构建必须同时递增 `versionCode` 与 `versionName`，不能只改代码而不改版本号。

| 字段 | 规则 |
|---|---|
| `versionCode` | 单调整数；每个对外发布的构建 +1，不得重复或回退，即使 `versionName` 未变化。 |
| `versionName` | `MAJOR.MINOR.PATCH` 语义化版本。 |
| 记录 | 在 [CHANGELOG.md](../CHANGELOG.md) 中新增对应版本的日期、变更、兼容性说明与验证结果，并同步更新本文档及 `dist/SHA256SUMS.txt`。 |

语义化版本建议：

- **PATCH**（如 `1.0.0 → 1.0.1`）：缺陷修复、文案 / 兼容性小改动；
- **MINOR**（如 `1.0.0 → 1.1.0`）：向后兼容的新功能或体验改进；
- **MAJOR**（如 `1.0.0 → 2.0.0`）：数据结构 / 存储语义、统计口径或已有功能行为发生不兼容变化。

两个字段位于 [app/build.gradle.kts](../app/build.gradle.kts) 的 `defaultConfig`。当前值：

```kotlin
versionCode = 4
versionName = "1.2.0"
```

### 每次发布的检查清单

1. 确认变更范围与缺陷记录；涉及金额、通知解析、统计口径、Room schema、权限或导出的改动必须补充对应测试。
2. 递增 `versionCode`，按语义化版本更新 `versionName`，更新 `CHANGELOG.md`。
3. 如修改 Room 实体或查询结构：递增数据库版本，编写非破坏性迁移与迁移测试；生产构建不得使用 `fallbackToDestructiveMigration()` 清除数据。
4. 执行 `:app:testDebugUnitTest`、`:app:connectedDebugAndroidTest`，并检查测试结果与本次改动相符。
5. 构建 release APK，并核对：
   - `versionCode` / `versionName`；
   - 不包含 `android:debuggable`；
   - 不包含 `INTERNET`；权限仅为 `POST_NOTIFICATIONS`、`RECEIVE_BOOT_COMPLETED`、`SYSTEM_ALERT_WINDOW`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE` 及 AndroidX 生成的本地签名级接收器权限；
   - 不包含 `PreviewActivity`、`androidx.activity.ComponentActivity` 等调试组件；`ListenerGuardService` 不导出且 `foregroundServiceType="specialUse"`；
   - `apksigner verify` 通过；证书 SHA-256 与本文档一致。
6. 在 Android 12 及以上模拟器或目标设备上覆盖安装，完成首次启动、权限引导、记账、统计、通知入队与确认流程；记录结果到 [TEST_REPORT.md](TEST_REPORT.md)。
7. 复制发布文件为 `dist/LedgerLite-<versionName>.apk`，重新生成 `dist/SHA256SUMS.txt`，并更新本文档、README 与测试报告。
8. 不在仓库、压缩包或聊天中提供 `keystore/`、`keystore.properties`。

## 签名材料

- 密钥库：`keystore/ledgerlite-release.jks`（PKCS12，alias `ledgerlite`，RSA 4096，有效期 10000 天）
- 口令与别名：根目录 `keystore.properties`（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`）
- 两者已被 `.gitignore` 排除，必须分别安全备份（如密码管理器与离线备份）。密钥库不能提交到公开仓库，也不能提交到任何公开的源代码归档。
- `keystore.properties` 不存在时，`assembleRelease` / `bundleRelease` 构建任务会明确失败，不会生成未签名包；`assembleDebug` 不需要 release 签名材料。
- 丢失 release 密钥后，不能用新签名覆盖已安装的正式版。用户只能卸载旧版后重新安装，而 LedgerLite 不提供云备份或导出，卸载会清除本机账本。因此密钥与账本的备份同等重要。

## 构建与发布产物

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
# 输出：app/build/outputs/apk/release/app-release.apk
```

- 正式分发文件：`dist/LedgerLite-<versionName>.apk`
- 公开证书：`dist/LedgerLite-release-cert.pem`
- 校验和：`dist/SHA256SUMS.txt`
- 开发 / 自动化调试包：`dist/debug/LedgerLite-debug.apk`
- 通知测试夹具：`dist/fixtures/`（仅供干净测试环境）
- 不随正式 APK 分发：`fixture/`、`tools/seed_demo_data.py`、`keystore/`、`keystore.properties`

`dist/debug/LedgerLite-debug.apk` 使用调试证书且 `debuggable=true`，不属于正式分发版本。`dist/fixtures/` 的 APK 使用真实来源包名与调试签名，仅用于没有安装真实微信 / 支付宝的测试设备；不要在装有真实微信 / 支付宝的个人设备上安装，也不要在日常设备上安装。

## 面向缺陷反馈的迭代流程

1. 根据正式版收集的缺陷报告确定复现步骤、版本号、症状与预期结果；不要索取整机调试日志、数据库文件或未脱敏的支付通知。
2. 复现并分级，修复后补充测试。
3. 按版本规则递增 `versionCode` 与 `versionName`，更新 `CHANGELOG.md`。
4. 使用同一 release 密钥构建；重新执行签名、权限、调试组件检查与至少一条设备端功能验证。
5. 交付新的 APK 与 SHA-256。测试者通过覆盖安装保留本机账本，只有签名不同时才需要卸载。
6. 如缺陷与第三方通知模板相关：确认金额属于 LOW / 待填写、错误金额还是完全未入队，补充脱敏后的真实模板到 `NotificationParserTest`，再调整解析规则；不要针对单一文本硬编码「全版本支持」结论。

## 版本验证摘要

### 1.2.0 — 最近流水分页 / 修改 / 归档，同名已归档分区处理

- 最近流水每页 20 条（页数无上限）、点按修改、长按归档；统计页底部「查看已归档的流水记录」可恢复；已归档流水不计入任何统计。新建分区遇到只在已归档区存在的同名分区时询问「恢复分区 / 创建新分区」；被同名在用分区取代的旧分区可「彻底删除」，其历史流水先转移到新分区。
- 数据库：Room schema version 1 → 2（`transactions.isArchived`），迁移 `MIGRATION_1_2` 仅追加一列。
- 版本：versionName 1.2.0 / versionCode 4。
- 验证：JVM 56/56；Android 仪器测试 21/21（MuMu 模拟器，Android 12 / API 32，含 v1 → v2 迁移测试）；1.1.0 → 1.2.0 覆盖升级后 23 笔流水保留；分页、修改、归档、末页回退、统计排除、恢复、同名分区两条路径均通过验证。详见 [TEST_REPORT.md](TEST_REPORT.md)。

### 1.2.0 升级须知

- 覆盖安装后首次启动时自动执行数据库迁移，无需用户操作，时间可忽略。
- 没有新增权限。
- 归档与彻底删除都不会删除任何一笔流水；唯一的物理删除对象是被取代的已归档分区本身及其条目。

### 1.1.0 — 后台捕获、补捞与首页统计 / 分组

- 新增前台守护服务 `ListenerGuardService`（specialUse）、监听连接 / 回到前台 / 定时的补捞、断线后的 `requestRebind()`、权限页「后台常驻保护」卡片；新增首页净支出的今日 / 本周 / 本月切换与最近流水的年份 → 日期分组。
- 版本：versionName 1.1.0 / versionCode 3；Room schema 仍为 version 1。
- 验证：JVM 50/50；Android 仪器测试 14/14（MuMu 模拟器，Android 12 / API 32）；1.0.1 → 1.1.0 覆盖升级后账本数据与通知使用权授权保留；后台实时捕获、重连补捞（不重复入队）、进程被结束后自动恢复、覆盖更新后自动拉起守护、周期切换与日期分组均通过验证。详见 [TEST_REPORT.md](TEST_REPORT.md)。

### 1.1.0 升级须知

- 覆盖安装后新增两个普通级权限，无需用户额外授予。
- 后台常驻保护默认开启（仅当通知使用权已开启时才会实际运行），会在通知栏留下一条静音的常驻通知；可在「权限与隐私 → 后台常驻保护」或通知上的「关闭保护」停止。
- HyperOS / MIUI 设备需在系统设置中允许自启动并将省电策略设为「无限制」，守护的开机拉起与自动重启才会生效。

### 1.0.1 — 微信支付通知漏记修复

- 修复 `FLAG_GROUP_SUMMARY` 被无条件跳过的问题；扩展通知文本读取到 MessagingStyle 与其他公开 extras；归一化 NBSP / 全角空格；增加 ±15 秒同来源、同金额 PENDING 兄弟去重。
- 新增默认关闭的「权限与隐私 → 通知诊断」，用于反馈漏记场景。
- 版本：versionName 1.0.1 / versionCode 2。
- 验证：JVM 36/36；Android 仪器测试 13/13（Android 12 / API 32 模拟器）；1.0.0 → 1.0.1 覆盖升级后账本数据保留；精确文案、MessagingStyle、group summary 入队与通知诊断均通过验证。详见 [TEST_REPORT.md](TEST_REPORT.md)。

### 1.0.0 — 首个正式版

- 版本：versionName 1.0.0 / versionCode 1；Room schema version 1。
- 实现完全本机的通知监听、待记账队列、分区 / 条目、自定义记账键盘、统计图表、权限引导与开机检查。
- 正式版使用独立 release 密钥签名，启用 R8 与资源压缩；无 `INTERNET` 权限。
- 验证：JVM 29/29；Android 仪器测试 10/10；Android 12（API 32）与 Android 17（API 37）模拟器端到端功能验证。
- 详细结果与残余风险见 [TEST_REPORT.md](TEST_REPORT.md)。
