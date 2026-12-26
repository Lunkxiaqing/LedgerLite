# LedgerLite 测试与验证报告

- **产品版本**：1.2.0（versionCode 4）
- **报告日期**：2026-12-26
- **对应构建**：`dist/LedgerLite-1.2.0.apk`（1,920,781 bytes）
- **APK SHA-256**：`B55315A74FACA0B3477336282B4871ACD1BEC70679075E5DD063C1DB58FB3741`
- **签名证书 SHA-256**：`f30a343a8c6e80a47af746f814b1c346ec5c60f8de43fe78540a412210308929`
- **Room schema**：version 2（v1 → v2 迁移随覆盖安装自动执行）

## 1. 验证摘要

| 验证项目 | 结果 | 说明 |
|---|---|---|
| JVM 单元测试 | **56 / 56 通过** | 0 failures，0 errors，0 skipped |
| Android 仪器测试 | **21 / 21 通过** | MuMu 模拟器（Android 12 / API 32）；迁移、聚合、Repository、通知提取 |
| Room v1 → v2 迁移 | **通过** | 仪器测试用真实 v1 库执行迁移并按 v2 schema 校验；正式版覆盖升级复核 |
| Release 构建与签名 | **通过** | R8、资源压缩、非 debuggable、无 `INTERNET`；`lintVitalRelease` 通过；签名验证通过 |
| 1.1.0 → 1.2.0 覆盖升级 | **通过** | 同一证书原地升级；23 笔流水与通知使用权授权均保留 |
| 最近流水分页 | **通过** | 23 笔分 2 页（20 + 3）；翻页自动回到页首；末页清空后回退 |
| 点按修改 | **通过** | 预填正确；修改金额后列表与总额同步更新 |
| 长按归档 / 恢复 | **通过** | 归档后移出列表与统计；统计页底部的已归档列表可恢复 |
| 统计排除已归档流水 | **通过** | 汇总、占比、日 / 周 / 月桶与首页净支出全部排除 |
| 同名已归档分区 | **通过** | 询问 →「恢复分区」或「创建新分区」→「彻底删除」转移历史流水 |
| 实体 HyperOS / MIUI 设备 | **不在本次验证范围** | 1.1.0 的后台捕获机制未在本次改动；厂商系统行为见第 5、6 节 |

本报告记录自动化测试、正式版构建检查与 MuMu 模拟器功能验证的结果。1.2.0 没有改动通知监听、前台守护与补捞逻辑，相关验证结论沿用 [1.1.0 的记录](#7-历史基线)；本次只复核了覆盖更新后守护仍会自动拉起。

## 2. 构建与静态检查

- 构建命令：`./gradlew :app:assembleRelease :app:assembleDebug --console=plain`。结果为 `BUILD SUCCESSFUL`；`assembleRelease` 包含的 `lintVitalRelease` 通过。
- `aapt2 dump badging`：`package: name='com.ledgerlite.app' versionCode='4' versionName='1.2.0'`；minSdk 26 / targetSdk 35 / compileSdk 35。
- R8 与资源压缩开启；合并后的 Manifest 没有 `android:debuggable`，也没有调试组件。
- `aapt2 dump permissions` 仅包含 `POST_NOTIFICATIONS`、`RECEIVE_BOOT_COMPLETED`、`SYSTEM_ALERT_WINDOW`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE` 及 AndroidX 生成的 `com.ledgerlite.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。**1.2.0 没有新增权限**，未声明 `android.permission.INTERNET`。
- `apksigner verify --verbose --print-certs`：验证通过；APK Signature Scheme v2；单 signer，RSA 4096；证书 SHA-256 与上表一致。
- Room schema 对比（`app/schemas/.../1.json` 对 `2.json`）：唯一差异为 `transactions` 新增列 `isArchived`（`INTEGER NOT NULL`）；identityHash 由 `23eb1ba85ecd65976b146f866d56f180` 变为 `5cab054e08a22f403e56904d30b25224`；索引与外键不变。

## 3. 自动化测试

### 3.1 JVM 单元测试：56 / 56 通过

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
| `HomePeriodTest` | 7 | 今日 / 本周 / 本月的日界、周一起点、范围标签、跨午夜与改动系统时间后的刷新 |
| `RecentListGroupsTest` | 5 | 按日期倒序分组、年份为唯一上层分隔、今天 / 昨天 标记、时区、乱序输入 |
| `TimeFormatTest` | 2 | `HH:mm`；今天 / 昨天 / 日历日期文案 |
| `RecentPagerTest`（1.2.0） | 5 | 每页 20 条、页数随行数增长且无上限、末页索引、越界页码回退、偏移量 |
| `RecentHeaderIndexTest`（1.2.0） | 1 | 翻页后用于自动滚动的「最近流水」表头索引 |
| **合计** | **56** | 0 failures，0 errors，0 skipped |

`RecentPagerTest` 的关键断言：

| 输入（在用流水数） | 页数 | 最后一页索引 |
|---|---:|---:|
| 0 或负数 | 0 | 0 |
| 1、20 | 1 | 0 |
| 21、40 | 2 | 1 |
| 41 | 3 | 2 |
| 10 000 | 500 | 499 |

越界回退：`coercePage(2, 21) = 1`、`coercePage(7, 0) = 0`、`coercePage(-3, 45) = 0`、`coercePage(2, 45) = 2`。

### 3.2 Android 仪器测试：21 / 21 通过

环境：MuMu 模拟器「测试专用」实例，Android 12（API 32），x86_64，1080 × 1920、480 dpi。

```bash
./gradlew :app:connectedDebugAndroidTest --console=plain
```

结果位置：`app/build/outputs/androidTest-results/connected/debug/`。

| 测试类 | 用例数 | 验证点 |
|---|---:|---|
| `MigrationTest`（1.2.0） | 1 | v1 → v2 迁移：每个版本的旧行原样保留且 `isArchived = 0`；新列 NOT NULL |
| `StatsDaoTest` | 7 | 日 × 分区聚合、汇总、过滤、日 / 周 / 月桶、归档分区保留历史；**归档流水从全部聚合中排除、恢复后回到原值** |
| `LedgerRepositoryTest` | 11 | 通知入队 / 确认事务 / 忽略、PENDING 去重、兄弟去重、补捞去重、软归档、名称校验；**修改流水、归档 / 恢复、分页内容、同名分区恢复、彻底删除时转移流水** |
| `NotificationContentAndroidTest` | 2 | MessagingStyle-only 文本读取；group summary / group key flags |
| **合计** | **21** | 0 failures，0 errors，0 skipped |

#### 迁移测试

`MigrationTest` 用 `MigrationTestHelper` 从 `app/schemas` 导出的 v1 JSON 建库，写入 2 个分区、3 个条目、3 笔流水（含一笔退款）和 1 条待记账，再执行 `AppDatabase.ALL_MIGRATIONS` 并交给 Room 按 v2 schema 校验。结果：

- 3 笔流水的 `amountCents`、`note`、`occurredAt` 与写入时一致，`isArchived` 全部为 0；
- 分区、条目、待记账队列的行数与内容不变；
- `PRAGMA table_info(transactions)` 显示 `isArchived` 为 NOT NULL。

#### 统计固定账本与期望对照

`StatsDaoTest` 在设备本地时区下构造固定账本：

- 分区：饮食、生活、旧分区；条目：早饭、午饭、日用品、旧条目。
- 查询区间：`2026-12-01 00:00 ≤ occurredAt < 2027-01-01 00:00`；另设 11-30 23:59 与 2027-01-01 00:00 两条区间外流水，必须排除。
- 流水（分，带符号）：12-01 08:00 饮食·早饭 +1200；12-01 19:00 饮食·午饭 +800；12-01 12:00 生活·日用品 +350；12-02 09:00 生活·日用品 +500；12-02 10:00 饮食·午饭 −200（退款）；12-02 12:00 旧分区·旧条目 +900；12-08 10:00 生活·日用品 +1100。

| 查询 | 全部在用 | 归档「旧分区 900」那一笔后 | 结果 |
|---|---|---|---|
| 汇总 | total 4650，count 7 | total 3750，count 6 | 一致 |
| `observeCategorySums`（带符号） | 饮食 1800、生活 1950、旧分区 900 | 饮食 1800、生活 1950 | 一致 |
| `observeCategoryExpenseSums` / `observeItemExpenseSums` | 含旧分区 900 / 旧条目 900 | 不含 | 一致 |
| 日桶 | 12-01 2350；12-02 1200；12-08 1100 | 12-01 2350；12-02 300；12-08 1100 | 一致 |
| 周桶 | 11-30 当周 3550；12-07 当周 1100 | 11-30 当周 2650；12-07 当周 1100 | 一致 |
| 月桶 | 2026-12 4650 | 2026-12 3750 | 一致 |
| 筛选 `{饮食, 生活}` 汇总 | total 3750，count 6 | （用例未重复） | 一致 |
| 再筛选 `{午饭}` | total 600，count 2 | （用例未重复） | 一致 |

恢复该笔后汇总回到 4650、周桶回到 `{11-30: 3550, 12-07: 1100}`。

#### Repository 新增用例的结论

- **修改**：金额、条目、细则按提交更新；`occurredAt` 与 `createdAt` 不变。金额 0、条目与分区不匹配、条目属于其它分区、流水不存在均返回失败且不写入任何内容。
- **归档 / 恢复**：归档后从最近流水、首页净支出汇总和统计汇总中消失，进入已归档列表；重复归档或恢复不存在的流水返回 `false`；已归档的流水不能修改；恢复后各汇总回到原值。
- **分页**：45 笔分为 20 / 20 / 5 三页，按时间倒序、每笔恰好出现一次、页间无重叠；超出末页返回空页；负页码回落到第一页。
- **同名分区**：归档后名字空闲，可恢复；再次归档后创建同名新分区成功；创建第三个同名（与在用的冲突）失败；此时旧的无法恢复；彻底删除后旧分区及其条目消失，其流水转移到新分区的「其他」下（金额、细则、时间不变）；在用分区不可彻底删除。

## 4. 正式版功能验证（MuMu 模拟器，Android 12 / API 32）

测试对象为 `dist/LedgerLite-1.2.0.apk`。全部操作通过界面完成（adb 驱动点按与自带的记账键盘），金额均为界面与汇总上实际读到的数值。

### 4.1 覆盖升级 1.1.0 → 1.2.0 与数据库迁移

- 全新安装 `dist/LedgerLite-1.1.0.apk`（versionCode 3），完成引导并启用通知使用权，创建分区 Food，通过界面记入 23 笔（¥1.01 – ¥1.23）。首页显示 `今日净支出 ¥25.76 / 今日已记 23 笔`。
- 在桌面执行 `adb install -r dist/LedgerLite-1.2.0.apk`。
- `dumpsys package`：`versionCode=4 versionName=1.2.0`；`firstInstallTime` 未变（原地升级）。
- 安装后未打开应用时，`ListenerGuardService` 与 `PaymentNotificationListener` 已自动恢复（`MY_PACKAGE_REPLACED` 路径，与 1.1.0 行为一致）。
- 启动后首页显示 `今日净支出 ¥25.76 / 今日已记 23 笔`：数据库 v1 → v2 迁移在真实升级路径上完成，没有丢失或改写任何一笔。

### 4.2 最近流水分页

| 步骤 | 观察 | 结果 |
|---|---|---|
| 滚动到最近流水底部 | 第 1 页显示 20 条（¥1.23 … ¥1.04）；控件为「上一页（置灰）· 第 1 / 2 页 · 共 23 笔 · 下一页」 | 通过 |
| 点「下一页」 | 列表自动回到「最近流水」表头；显示剩余 3 条（¥1.03、¥1.02、¥1.01）；「第 2 / 2 页 · 共 23 笔」，「下一页」置灰 | 通过 |
| 点「上一页」 | 回到第 1 页，首行 ¥1.23 | 通过 |
| 归档第 2 页全部记录后 | 列表自动回到第 1 页；翻页按钮收起，只显示「共 20 笔」 | 通过 |

截图：`docs/screenshots/release-1.2.0-01-recent-pager-page2.png`。

### 4.3 点按修改

- 点按 ¥1.23 那一行：记账面板以「修改流水」打开，副标题「分区 → 条目 → 细则 → 金额 · 发生时间保持不变」，并显示「这笔流水发生于 今天 20:06，修改只更新分区、条目、细则和金额。」；分区 Food 与条目「其他」已选中，金额预填 `¥1.23`。
- 用退格清空后输入 `9.99`，点「保存修改」：面板关闭，该行变为 `¥9.99`；首页总额变为 `¥34.52`（= 25.76 − 1.23 + 9.99），笔数仍为 23。

截图：`release-1.2.0-02-edit-sheet.png`。

### 4.4 长按归档

- 长按 `¥9.99` 行：弹出「这笔流水 / Food · 其他 / ¥9.99 · 今天 20:06」，两个选择「归档」（红色文字）与「修改」。
- 选「归档」：该行立即消失，列表首行变为 ¥1.22；首页 `¥24.53 / 22 笔`（= 34.52 − 9.99）。

截图：`release-1.2.0-03-longpress-dialog.png`。

### 4.5 统计排除已归档流水，以及恢复

| 步骤 | 观察 | 结果 |
|---|---|---|
| 再归档 2 笔（累计 3 笔）后进入统计页 | 「筛选结果合计 ¥22.50，共 20 笔」（= 24.53 − 1.02 − 1.01）；环形图仅剩 Food ¥22.50；底部按钮「查看已归档的流水记录（3）」 | 通过 |
| 点该按钮 | 页面「已归档的流水记录 / 不计入最近流水和统计；恢复后立即重新计入」，列出 ¥9.99、¥1.02、¥1.01，各带「恢复」 | 通过 |
| 恢复 ¥9.99 | 该行从已归档列表消失；返回后统计合计变为 `¥32.49，共 21 笔`，按钮变为「（2）」；首页 `¥32.49 / 21 笔` | 通过 |
| 系统返回键 | 先关闭已归档页面并回到统计页 | 通过 |

截图：`release-1.2.0-04-stats-archived-entry.png`、`release-1.2.0-05-archived-list.png`。

### 4.6 分区管理：同名已归档分区

准备：创建分区 Trip，在它名下记 2 笔（¥5.00、¥7.00，首页 `¥44.49 / 23 笔`），然后在分区管理页归档 Trip。

| 步骤 | 观察 | 结果 |
|---|---|---|
| 再次新建分区，输入 Trip | 弹窗「该分区在“已归档”区域中已存在，是否恢复该分区？」，选项「取消」「创建新分区」「恢复分区」 | 通过 |
| 选「恢复分区」 | 只剩一个在用的 Trip（1 个可用条目），已归档区域消失，没有产生重复 | 通过 |
| 再归档 Trip，再新建 Trip，选「创建新分区」 | 出现两个 Trip：一个在用；已归档的那个标注「同名分区正在使用中，无法恢复」，按钮变为「彻底删除」 | 通过 |
| 点「彻底删除」 | 确认弹窗：同名分区正在使用中；「它的 2 笔历史流水（合计 ¥12.00）不会被删除，而是转移到正在使用的「Trip · 其他」条目下」；分区及其条目将永久删除、无法撤销。按钮「取消」「转移 2 笔流水并删除」 | 通过 |
| 确认 | 只剩一个在用的 Trip；首页仍为 `¥44.49 / 23 笔`；最近流水前两行为 `Trip · 其他 ¥7.00`、`Trip · 其他 ¥5.00` | 通过 |
| 在记账面板里「新建分区」输入已归档的 Snack | 弹出同一询问；选「恢复分区」后 Snack 回到在用状态，没有重复 | 通过 |

截图：`release-1.2.0-06-same-name-prompt.png`、`release-1.2.0-07-permanent-delete-confirm.png`。

### 4.7 稳定性

全部功能验证与三轮仪器测试期间未出现 `FATAL EXCEPTION`；每次操作后的首页总额与统计合计都与手算一致，未观察到数据丢失。

## 5. 残余风险与限制

1. **「彻底删除」无法撤销。** 它是应用里唯一的物理删除。实现上任何流水都不会被删除，但旧分区名下的流水会统一归到新分区的「其他」条目，原先按条目区分的统计粒度不再保留。
2. **修改不能改发生时间。** 记账面板没有日期选择；需要纠正时间的流水只能归档后重新记一笔。
3. **日期分组按页计算。** 同一天的流水可能被分到相邻两页；归档或恢复后每页内容会整体移动一位。
4. **已归档流水对分区 / 条目筛选不可见。** 它们不参与任何统计，只能在「查看已归档的流水记录」中查看。
5. **实体 HyperOS / MIUI 设备未包含在验证中。** 1.2.0 没有改动后台捕获机制；厂商系统对自启动、前台服务的限制与 1.1.0 相同（监听在后台被绑定时守护不会当场启动；补捞依赖通知仍在通知栏）。
6. **关键词规则不是语义理解。** 含支付关键词的聊天或营销文案可能进入待记账队列，但不会自动入账。
7. **通知文本载体限制。** 仅存在于自定义 `RemoteViews` 中的文字无法读取。
8. **补捞路径的同金额合并更严格。** 同来源、同金额、±15 秒内且前一条已处理时，后一条在补捞时会被合并。
9. **通知原文未加密保存。** 保存在应用私有的未加密 SQLite 中，确认或忽略后不自动清理。
10. **无备份能力。** 不提供云备份、跨设备同步或导出，卸载 / 清除应用数据将删除账本。
11. **金额格式有限。** 不支持 `¥35.5万`、`RMB 35.50` 等写法。

## 6. 目标设备验证清单

| 验证项 | 检查内容 |
|---|---|
| 覆盖升级 | 在已装 1.1.0 的设备上直接 `adb install -r` 1.2.0（不卸载）；原有流水、待记账、分区 / 条目完整 |
| 最近流水分页 | 流水超过 20 笔时出现翻页控件；翻页后回到页首；归档末页全部记录后自动回到上一页 |
| 修改 | 点按一条流水 → 改金额 / 分区 / 条目 / 细则 → 保存后列表与首页、统计同步更新；发生时间不变 |
| 归档与恢复 | 长按 → 归档后从列表与统计消失；统计页底部「查看已归档的流水记录」可见并可恢复 |
| 同名分区 | 归档分区后新建同名 → 出现「恢复分区 / 创建新分区」；两条路径分别验证；「彻底删除」前确认弹窗中的笔数与金额 |
| 真实支付（沿用 1.1.0） | 锁屏或桌面状态下付款，数秒内出现「有新的待记账条目」 |
| 视觉与布局 | 浅色模式、大字体；核对翻页控件、长按弹窗、已归档列表与确认弹窗 |

## 7. 历史基线

- **1.1.0**：后台常驻保护、监听重连补捞、断线重绑、重启与覆盖更新后自动拉起守护、首页周期切换、最近流水日期分组。JVM 50/50、仪器 14/14；正式版功能验证在 MuMu（Android 12 / API 32）上完成，记录见 1.1.0 版本的本文档。
- **1.0.1 / 1.0.0**：通知漏记修复、通知诊断、首个正式版。截图保留在 `docs/screenshots/`（`release-1.1.0-*`、`release-1.0.1-*`、`release-1.0.0-*`、`android12-*`、`01-*` 至 `24-*`）。

## 8. 证据文件

- 单元测试结果：`app/build/test-results/testDebugUnitTest/TEST-*.xml`（56 项）
- Android 仪器测试结果：`app/build/outputs/androidTest-results/connected/debug/`（21 项）
- 正式版截图（MuMu，Android 12 / API 32，深色模式）：
  - `docs/screenshots/release-1.2.0-01-recent-pager-page2.png` — 最近流水第 2 页与翻页控件
  - `docs/screenshots/release-1.2.0-02-edit-sheet.png` — 点按流水打开的「修改流水」面板
  - `docs/screenshots/release-1.2.0-03-longpress-dialog.png` — 长按流水的「修改 / 归档」
  - `docs/screenshots/release-1.2.0-04-stats-archived-entry.png` — 统计页底部的「查看已归档的流水记录」
  - `docs/screenshots/release-1.2.0-05-archived-list.png` — 已归档的流水记录与恢复
  - `docs/screenshots/release-1.2.0-06-same-name-prompt.png` — 同名已归档分区的询问
  - `docs/screenshots/release-1.2.0-07-permanent-delete-confirm.png` — 彻底删除前的确认
- 校验和：`dist/SHA256SUMS.txt`
- Room schema：`app/schemas/com.ledgerlite.app.data.db.AppDatabase/1.json`、`2.json`
- 演示数据摘要：`docs/seed_summary.json`
