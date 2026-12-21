# LedgerLite 测试与验证报告

- **产品版本**：1.0.1（versionCode 2）
- **报告日期**：2026-12-21
- **对应构建**：`dist/LedgerLite-1.0.1.apk`（1,868,961 bytes）
- **APK SHA-256**：`5087317F37F88B0B3850BA61C7B6D42C439167135D268450531C2A7625BF8846`
- **签名证书 SHA-256**：`f30a343a8c6e80a47af746f814b1c346ec5c60f8de43fe78540a412210308929`

## 1. 验证摘要

| 验证项目 | 结果 | 说明 |
|---|---|---|
| JVM 单元测试 | **36 / 36 通过** | 0 failures，0 errors，0 skipped |
| Android 仪器测试 | **13 / 13 通过** | Android 12（API 32）模拟器；Room、Repository 与通知提取 |
| Release 构建与签名 | **通过** | R8、资源压缩、非 debuggable、无 `INTERNET`；签名验证通过 |
| 1.0.0 → 1.0.1 覆盖升级 | **通过** | 同一证书覆盖安装；账本数据保留 |
| 正式版功能验证 | **通过** | Android 12（API 32）模拟器；详见第 4 节 |
| 实体设备 / 真实第三方通知 | **不在本次自动化验证范围** | 建议按第 6 节在目标设备复核；原因见第 5 节 |

本报告记录自动化测试、正式版构建检查与模拟器功能验证的结果。实体设备厂商的权限设置路径、真实微信 / 支付宝 App 的通知格式及重启后的行为与系统版本、应用版本相关，需在目标设备上单独确认。

## 2. 构建与静态检查

- 构建命令：`./gradlew :app:assembleRelease --console=plain --max-workers=2`。结果为 `BUILD SUCCESSFUL`，`lintVitalRelease` 通过。
- `aapt dump badging`：`package: com.ledgerlite.app versionCode='2' versionName='1.0.1'`；minSdk 26 / targetSdk 35。
- R8 与资源压缩开启；release 合并 Manifest 没有 `android:debuggable`，也没有 `androidx.compose.ui.tooling.PreviewActivity`、`androidx.activity.ComponentActivity` 等调试组件。
- `aapt dump permissions` 仅包含：
  - `POST_NOTIFICATIONS`
  - `RECEIVE_BOOT_COMPLETED`
  - `SYSTEM_ALERT_WINDOW`
  - `com.ledgerlite.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`（AndroidX 生成）
- 未声明 `android.permission.INTERNET`。
- release 合并 Manifest 的活动组件仅 `com.ledgerlite.app.MainActivity`（launcher 与 `ledgerlite://pending`）；通知监听服务由 `BIND_NOTIFICATION_LISTENER_SERVICE` 保护；`BootReceiver` 仅响应系统 `BOOT_COMPLETED`。无额外导出的调试组件。
- `apksigner verify --verbose --print-certs`：验证通过；APK Signature Scheme v2；单 signer，RSA 4096；证书 SHA-256 与上表一致，并与 `dist/LedgerLite-release-cert.pem` 一致。
- 版本与签名规则见 [RELEASE.md](RELEASE.md)。`keystore/`、`keystore.properties` 已由 `.gitignore` 排除。

### 2.1 R8 构建说明

构建过程出现多条如下警告：

```text
R8: An error occurred when parsing kotlin metadata. This normally happens when using
a newer version of kotlin than the kotlin version released when this version of R8
was created.
```

原因是 AGP 8.7.3 自带的 R8 与 Kotlin 2.2.21 的 metadata 版本差异。构建成功、`lintVitalRelease` 通过，且第 4 节的核心运行时路径已在 release APK 上验证。该警告仍列为残余工程风险（见第 5 节）。

## 3. 自动化测试

### 3.1 JVM 单元测试：36 / 36 通过

```bash
./gradlew :app:testDebugUnitTest --console=plain
```

结果位置：`app/build/test-results/testDebugUnitTest/`。

| 测试类 | 用例数 | 覆盖内容 |
|---|---:|---|
| `MoneyParserTest` | 6 | 元 → 分转换、千分位、非法格式、溢出、格式化、键盘往返、图表边界转换 |
| `NotificationParserTest` | 8 | 三种金额模板、LOW / 空值、订单号、优惠语境、关键词窗口、微信支付文案及特殊空格 |
| `PaymentNotificationFilterTest` | 3 | 包名过滤、关键词过滤、品牌名排除、来源显示名 |
| `AmountInputTest` | 3 | 记账键盘的数字、小数点、退格、长度限制 |
| `StatsCalculatorTest` | 5 | 周一起点、日 / 周 / 月桶、补零、上期对齐、移动平均、百分比 |
| `TimeRangeTest` | 5 | 本周 / 本月 / 上月 / 本年 / 自定义区间、上期日历区间、本地午夜 |
| `NotificationContentTest` | 3 | 微信支付标题与正文保留、MessagingStyle 与其他公开 extras、去重与空白处理 |
| `NotificationDiagnosticsFormatTest` | 3 | 24 条环形缓冲保留最新记录、时间戳头与长度限制、单行化 |
| **合计** | **36** | 0 failures，0 errors，0 skipped |

金额解析的关键断言：

| 输入 | 预期结果 | 测试结果 |
|---|---|---|
| `已支付¥35.50` | 3550 分，HIGH，`CURRENCY_PREFIX` | 通过 |
| `消费35.5元` / `支付100元` | 3550 / 10000 分，HIGH，`YUAN_SUFFIX` | 通过 |
| `微信支付\n已支付 4.00元` | 400 分，HIGH，`YUAN_SUFFIX` | 通过 |
| `微信支付\n已支付\u00A04.00\u00A0元`、`已支付\u30004.00元` | 400 分；特殊空格归一化 | 通过 |
| `订单号2026122012345` / `支付订单号2026122012345` | `null`，LOW | 通过 |
| `支付成功` / 空文本 | `null`，LOW | 通过 |
| `付款成功，实付 88.20` | 8820 分，MEDIUM，`KEYWORD_ANCHORED` | 通过 |
| 优惠 5.00 + 已支付 35.50（两种顺序） | 3550 分，HIGH | 通过 |
| 仅 `支付立减¥5.00` | `null`，LOW | 通过 |
| 关键词后 40 字符外的 35.50 / 24 字符窗口内的 35.50 | `null` / 3550 分 | 通过 |

金额运算约束：所有 `amountCents` 的求和、筛选、均值、百分比均为 `Long` 或 `BigDecimal`；仅 `MoneyParser.centsToChartFloat()` 在图表绘制边界转为 `Float`。存储与聚合不使用浮点数。

### 3.2 Android 仪器测试：13 / 13 通过

环境：Android 12（API 32）模拟器。

```bash
./gradlew :app:connectedDebugAndroidTest --console=plain
```

结果位置：`app/build/outputs/androidTest-results/connected/debug/`。

| 测试类 | 用例数 | 验证点 |
|---|---:|---|
| `StatsDaoTest` | 6 | 真实 Room + SQLite 的日 × 分区聚合、汇总、过滤、日 / 周 / 月桶、归档后统计保留 |
| `LedgerRepositoryTest` | 5 | 通知只入队、确认事务、已处理队列不可再确认、忽略、软归档保留历史、名称校验、PENDING 去重、±15 秒同金额兄弟去重 |
| `NotificationContentAndroidTest` | 2 | Android `Notification.Builder` 的 MessagingStyle-only 文本读取；group summary / group key flags 的观察 |
| **合计** | **13** | 0 failures，0 errors，0 skipped |

#### 统计固定账本与期望对照

`StatsDaoTest` 在 Android 设备的本地时区下构造固定账本：

- 分区：饮食、生活、旧分区；条目：早饭、午饭、日用品、旧条目。
- 查询区间：`2026-12-01 00:00 ≤ occurredAt < 2027-01-01 00:00`；另设 11-30 23:59 与 2027-01-01 00:00 两条区间外流水，必须排除。
- 流水（分，带符号）：12-01 08:00 饮食·早饭 +1200；12-01 19:00 饮食·午饭 +800；12-01 12:00 生活·日用品 +350；12-02 09:00 生活·日用品 +500；12-02 10:00 饮食·午饭 −200（退款）；12-02 12:00 旧分区·旧条目 +900；12-08 10:00 生活·日用品 +1100。

| 查询 | 预期 | 结果 |
|---|---|---|
| 全部分区 / 条目汇总 | `totalCents=4650`，`count=7` | 一致 |
| `observeCategorySums`（带符号） | 饮食 1800、生活 1950、旧分区 900 | 一致 |
| `observeCategoryExpenseSums`（仅正支出） | 饮食 2000、生活 1950、旧分区 900 | 一致 |
| `observeItemExpenseSums` | 早饭 1200、午饭 800、日用品 1950、旧条目 900 | 一致 |
| 筛选 `{饮食, 生活}` 汇总 | total 3750，count 6 | 一致 |
| 再筛选 `{午饭}` | total 600，count 2 | 一致 |
| 日桶 | 12-01 2350；12-02 1200；12-08 1100 | 一致 |
| 周桶 | 2026-11-30 当周 3550；2026-12-07 当周 1100 | 一致 |
| 月桶 | 2026-12-01 月桶 4650 | 一致 |
| 分区 + 条目筛选后周桶 | 2026-11-30 当周 2650；2026-12-07 当周 1100 | 一致 |
| 归档旧分区后 | 旧分区 `isArchived=true`，活跃列表不含它；统计合计仍 4650 且含 900 | 一致 |

`LedgerRepositoryTest` 的其他结论：

- 非来源包、无关键词文案不入队；`已支付¥35.50` 只生成 PENDING，此时 `transactions` 行数为 0。
- 同包名 + notification key + 文案：相同 `postTime` 与变化后的 `postTime` 在 PENDING 期间不会产生第二条；确认后相同文案可再次入队。
- 确认：待记账行变为 `RESOLVED`，流水 `pendingEntryId` 指向原队列 ID，`occurredAt` 等于原 `receivedAt`；同一待记账行再次确认返回失败，流水仍只有 1 条。
- 忽略：`DISMISSED` 后不可再生成流水；再次忽略返回 `false`。
- 归档：分区 / 条目行保留且 `isArchived=true`；历史流水可读并仍参与统计；新流水不能引用归档项；`其他` 兜底条目拒绝归档 / 重命名。
- 校验：空名称、超过 16 字、重复活跃名称、金额 0、条目与分区不匹配、细则超过 100 字均失败，且不会留下流水。
- 1.0.1 新增：不同 notification key 但同来源、同金额、10 秒内的 summary / child 通知不会产生第二条 PENDING；间隔 20 秒的同金额另一笔仍可入队。

`NotificationContentAndroidTest` 的结论：

- `Notification.Builder` 使用 MessagingStyle 时可能同时把最新消息复制到 `EXTRA_TEXT`。为覆盖「文本仅在 `EXTRA_MESSAGES`」的路径，测试移除了 `EXTRA_TEXT`、`EXTRA_BIG_TEXT`、`EXTRA_TEXT_LINES` 等普通文本回退字段，随后断言正文能从 `EXTRA_MESSAGES` 读出 `已支付 4.00元`，并解析为 400 分。
- `FLAG_GROUP_SUMMARY`、group key 等 flags 被正确观察，不再在读取文本前丢弃。

## 4. 正式版功能验证（Android 12 / API 32 模拟器）

测试对象为 `dist/LedgerLite-1.0.1.apk`。设备环境为 Android 12（API 32）模拟器，屏幕 1080 × 1920、480 dpi。

### 4.1 覆盖升级

- 从已安装的 1.0.0（已有账本 `¥19.12 / 2 笔`，通知监听已启用）执行 `adb install -r` 安装 1.0.1。
- `dumpsys package` 显示 `versionCode=2`、`versionName=1.0.1`。
- 启动后首页仍显示 `¥19.12`、`本月已记 2 笔`，原有数据保留；系统通知监听列表仍包含 LedgerLite。升级过程未卸载应用、未清除数据。

### 4.2 通知监听与解析

| 用例 | 输入 | 预期 | 结果 |
|---|---|---|---|
| 微信支付文案（BigText） | 标题 `微信支付`，正文 `已支付 4.00元` | 进入待记账队列，金额 `¥4.00`，不自动生成正式流水 | 通过：队列卡片显示完整原文与 `¥4.00`，提示「自动识别 · 请核对金额」 |
| MessagingStyle | `style=messaging`，标题 `微信支付`，正文 `已支付 5.60元` | 从消息 extras 读取并入队 | 通过：队列金额 `¥5.60` |
| Group summary | `setGroupSummary(true)`，标题 `微信支付`，正文 `已支付 6.70元` | 不再在读取文本前丢弃 | 通过：队列金额 `¥6.70` |
| 无关键词聊天 | 标题 `张三`，正文 `明天见` | 被关键词过滤，不进入队列 | 通过：诊断记录 `IGNORED_NO_KEYWORD_OR_EMPTY`，无待记账新增 |
| 自动 group summary（空文本） | flags `groupSummary=true`，无标题 / 正文 | 被过滤 | 通过：诊断记录 `IGNORED_NO_KEYWORD_OR_EMPTY`，`fieldSources=` |

以上通知由测试夹具在 Android 12 模拟器上发出；测试后均为待记账状态，未自动生成正式流水。功能验证未使用真实微信 / 支付宝账号。

### 4.3 通知诊断

在「权限与隐私 → 通知诊断」中：

1. 开启前状态：`监听服务：已连接 · 最近连接 今天 12:34 · 已记录 0 条`。
2. 打开诊断开关后，触发一条无关键词聊天与一条 `微信支付 / 已支付 8.88元` 通知；已记录条数变为 3。
3. 点击「查看诊断」后，记录内容包括：
   - 无关键词聊天：`decision=IGNORED_NO_KEYWORD_OR_EMPTY`、`fieldSources=EXTRA_TITLE,EXTRA_TEXT`、`title=张三`、`content=明天见`；
   - 空文本 group summary：`groupSummary=true`、`decision=IGNORED_NO_KEYWORD_OR_EMPTY`、`fieldSources=`；
   - 识别成功：`decision=QUEUED`、`title=微信支付`、`content=已支付 8.88元`、`template=android.app.Notification$BigTextStyle`、`extrasKeys=android.appInfo,android.bigText,android.reduced.images,android.template,android.text,android.title`、`flags=0x10 groupSummary=false ongoing=false groupKeyPresent=false`。
4. 对话框包含「复制诊断文本」「清空」「关闭」。对话框截图见 `docs/screenshots/release-1.0.1-notification-diagnostics.png`。

### 4.4 1.0.0 基线功能（已在 1.0.0 阶段验证）

- 首次启动说明 → 权限页 → 系统通知访问设置详情页；未开启直接返回时显示自检失败与悬浮窗回退卡；手动返回首页显示空态。
- 新建分区 → 通过自定义键盘输入金额 `12.34` → 保存并显示首页汇总 `¥12.34 / 1 笔`。
- 统计页：`分区支出占比`、`Release 100.0% ¥12.34`、`筛选结果合计 ¥12.34，共 1 笔`。
- 通知夹具 `微信支付 / 已支付¥6.78` → 待记账 `¥6.78` → 打开预填 Sheet → 确认 → 首页 `¥19.12 / 2 笔`。
- Android 17（API 37）模拟器上的兼容性验证包括深色模式、日期选择、筛选维度组合与 24 张操作截图；1.0.1 的变更未触及这些界面逻辑，相关截图保留在 `docs/screenshots/`。

### 4.5 稳定性

上述正式版手工验证与 13 项仪器测试期间未出现 `FATAL EXCEPTION`，未观察到账本数据丢失。

## 5. 残余风险与限制

1. **实体设备与真实第三方通知未包含在自动化验证中。** 各厂商系统可能存在不同的通知送达、权限页面与省电策略；真实微信 / 支付宝通知的 extras 结构也可能随应用版本变化。建议按第 6 节在目标设备复核。
2. **R8 警告。** AGP 8.7.3 的 R8 与 Kotlin 2.2.21 metadata 版本差异产生解析警告；当前构建与已测运行时路径正常，但全套 release 分支未逐项与 debug 路径对照。
3. **关键词规则不是语义理解。** 包含支付关键词的聊天或营销文案可能进入待记账队列，但不会自动入账，用户可确认或忽略。
4. **通知文本载体限制。** 仅存在于自定义 `RemoteViews` 布局中的文字无法通过公开 Notification API 读取；此类通知可能无可解析文本。用户可开启通知诊断查看 `fieldSources` 与 `extrasKeys`。
5. **15 秒同金额合并。** 同一来源、相同金额、±15 秒内且前一条仍 PENDING 的不同 key 通知会被视为同一笔支付的子通知 / group summary。若 15 秒内确实发生两笔同金额消费，第二笔可能被合并；可通过诊断记录确认。
6. **通知原文未加密保存。** 原始通知文本保存在应用私有的未加密 SQLite 中，确认或忽略后不自动清理。诊断记录启用时也会保存最近通知文本，用户可手动清空。Root、调试授权或设备取证工具可能读取应用私有数据。
7. **无保活 / 备份能力。** 应用不含前台服务；系统可能因省电策略解绑通知监听。应用不提供云备份、跨设备同步或导出，卸载 / 清除应用数据将删除账本。
8. **金额格式有限。** 不支持 `¥35.5万`、`RMB 35.50` 等写法；无「元」后缀且无关键词附近小数时，不会依据关键词猜测整数金额。

## 6. 目标设备验证清单（建议）

以下项目应在最终目标设备上由测试者复核；本次自动化验证不替代这些结果。

| 验证项 | 检查内容 |
|---|---|
| 安装与首次启动 | 安装当前 APK，完成首次说明、权限页与通知使用权开关；返回后显示「系统自检：已启用」 |
| 真实支付通知 | 使用真实微信 / 支付宝支付通知，确认待记账队列新增、金额正确，确认后生成正式流水 |
| 通知权限诊断 | 若未入队：权限页底部确认「监听服务：已连接」，开启通知诊断后触发通知，查看记录与 `decision`；若未连接或记录始终为 0，重新开关通知使用权并检查系统自启动 / 省电策略 |
| 其他通知场景 | 无关键词聊天、营销通知、退款 / 收入类文案、重复通知、连续同金额消费 |
| 系统设置路径 | 检查目标系统的通知访问、悬浮窗、后台弹出界面入口与 App 内跳转是否一致 |
| 重启 | 重启后监听是否仍生效；若被关闭，是否收到普通提醒 |
| 视觉与布局 | 深色模式、大字体、不同屏幕密度、横屏；核对图表、输入键盘与 Bottom Sheet |

## 7. 证据文件

- 单元测试结果：`app/build/test-results/testDebugUnitTest/TEST-*.xml`（36 项）
- Android 仪器测试结果：`app/build/outputs/androidTest-results/connected/debug/`（13 项）
- 正式版截图：
  - 1.0.1 通知诊断：`docs/screenshots/release-1.0.1-notification-diagnostics.png`
  - 1.0.0 发布验证：`docs/screenshots/release-1.0.0-01-onboarding.png` … `release-1.0.0-06-home-after-confirm.png`
  - Android 12（API 32）基线：`docs/screenshots/android12-01-onboarding.png` … `android12-08-home-after-confirm.png`
  - Android 17（API 37）基线：`docs/screenshots/01-onboarding.png` … `24-home-pending-alert-opened.png`
- 校验和：`dist/SHA256SUMS.txt`
- Room schema v1：`app/schemas/com.ledgerlite.app.data.db.AppDatabase/1.json`
- 演示数据摘要：`docs/seed_summary.json`
