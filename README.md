# LedgerLite

LedgerLite 是一款本地优先（local-first）的 Android 智能记账应用。应用在用户明确授权后读取微信 / 支付宝的消费通知，将识别结果先放入「待记账队列」，由用户选择「分区 → 条目 → 细则 → 金额」并确认后写入正式流水；统计页基于 Room / SQLite 聚合结果提供可筛选的环形图、柱状图和折线图。

- **当前版本**：1.2.0（versionCode 4）
- **安装包**：[dist/LedgerLite-1.2.0.apk](dist/LedgerLite-1.2.0.apk)
- **SHA-256**：`B55315A74FACA0B3477336282B4871ACD1BEC70679075E5DD063C1DB58FB3741`
- **系统要求**：Android 8.0 及以上（minSdk 26）；targetSdk 35
- **技术栈**：Kotlin 2.2.21、Jetpack Compose、Material 3、MVVM + Repository、Room 2.8.5、DataStore 1.3.0、MPAndroidChart 4.0.0（`MPChartLib`）
- **数据边界**：不声明 `INTERNET` 权限；无账号系统、广告 SDK、统计 SDK、云同步或远程接口

完整版本记录见 [CHANGELOG.md](CHANGELOG.md)，自动化与功能验证结果见 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)，签名与发布规则见 [docs/RELEASE.md](docs/RELEASE.md)。

## 功能概览

- **通知监听**：仅处理 `com.tencent.mm`（微信）与 `com.eg.android.AlipayGphone`（支付宝）的通知，并要求标题或正文命中支付关键词；单纯的包名不构成入账依据。
- **后台常驻保护**：围绕系统的「自启动」权限设计。一个静音的前台服务让进程（以及系统绑定在进程上的通知监听）在后台存活，付款后无需打开应用即可进入待记账并发送提醒；监听重新连接、应用回到前台时会补捞仍留在通知栏里的付款通知。可在「权限与隐私」页随时关闭。
- **待记账队列**：通知解析结果先以 `PENDING` 状态保存在本机队列，不自动入账、不弹出模态窗口。用户可点按确认，或左滑忽略。
- **分区与条目**：用户自建分区及条目；每个分区自动带有受保护的「其他」兜底条目。移除操作是软归档，历史流水关联不会断裂。新建分区时如果名字只存在于已归档区域，会询问是「恢复分区」还是「创建新分区」；被同名在用分区取代的旧分区可以「彻底删除」，其历史流水会先转移到新分区。
- **记账面板**：底部 Sheet 内按「分区 → 条目 → 细则 → 金额」排列；分区和条目使用横向 Chip 选择，并记住上次使用的分区与条目。Sheet 内可直接新建分区或条目，不丢失当前输入。同一面板也用于修改已有流水。
- **记账键盘**：内置 0–9、小数点、退格、`+`、`−` 与「完成」键，金额输入不唤起系统键盘；`+` 表示支出，`−` 表示退款 / 收入（负向金额）。
- **首页汇总**：净支出卡片默认显示「今日」，可切换「本周」（周一起点）与「本月」，并显示所覆盖的日期范围与笔数；跨午夜或系统时间被修改后自动刷新。
- **最近流水**：按「年份 → 日期」两级分组（如 `2026年` 下的 `12.26 今天`、`12.25 昨天`），每天一张卡片，组内按时间倒序。每页 20 条，页数不设上限。点按一条进入修改；长按可选择「修改」或「归档」。
- **流水归档**：归档不做真实删除——该条从最近流水移除并且不计入任何统计，但保留在数据库里。统计页底部的「查看已归档的流水记录」可以逐条恢复。
- **统计分析**：支持本周 / 本月 / 上月 / 本年 / 自定义时间范围，分区与条目的单选、多选筛选，以及环形图、柱状图、折线图。聚合查询在 SQLite 中完成，已归档的流水不参与。
- **权限与隐私**：首次启动展示完整说明；权限页提供通知使用权、后台常驻保护、应用通知、悬浮窗的状态自检与系统设置跳转回退。应用不申请 `INTERNET`。
- **通知诊断**：默认关闭的本地诊断记录，用于排查「通知已显示但未进入待记账队列」的问题；支持查看、复制和清空。

## 界面截图

| 最近流水第 2 页（每页 20 条） | 长按流水：修改 / 归档 |
|---|---|
| ![最近流水分页](docs/screenshots/release-1.2.0-01-recent-pager-page2.png) | ![长按流水](docs/screenshots/release-1.2.0-03-longpress-dialog.png) |

| 统计页底部的已归档入口 | 已归档的流水记录（可恢复） |
|---|---|
| ![统计页底部](docs/screenshots/release-1.2.0-04-stats-archived-entry.png) | ![已归档列表](docs/screenshots/release-1.2.0-05-archived-list.png) |

| 同名已归档分区：恢复还是新建 | 被取代的旧分区：彻底删除前的确认 |
|---|---|
| ![同名分区询问](docs/screenshots/release-1.2.0-06-same-name-prompt.png) | ![彻底删除确认](docs/screenshots/release-1.2.0-07-permanent-delete-confirm.png) |

更多界面与流程截图（含 1.1.0 的首页周期切换、后台捕获与后台常驻保护）位于 [docs/screenshots](docs/screenshots)。

## 架构

```text
开机 / 覆盖安装 ─► BootReceiver ─► ListenerGuardService（前台守护）+ requestRebind
应用启动 / 回到前台 ─► 确保守护运行 + 补捞（只更新队列）
      │
      ▼
ListenerGuardService ── 让进程存活，系统因此保持绑定 ──┐
      │                                                │
      │ 每 10 分钟：补捞 + 未绑定时 requestRebind         │
      ▼                                                ▼
PaymentNotificationListener
  1. 包名过滤：仅微信、支付宝
  2. 文本提取：通知公开 extras 字段 + MessagingStyle + ticker
  3. 关键词门禁（品牌名不作为关键词）
  4. NotificationParser 解析金额与置信度
  5. LedgerRepository.enqueueNotification：PENDING 去重 + 写入待记账队列
     （实时投递 / 补捞两条路径共用；补捞不重复入队已处理过的通知）
      │
      ├─► 普通本机通知「有新的待记账条目」
      └─► 首页待记账队列（StateFlow）
                │ 用户点按并核对
                ▼
EntrySheetViewModel（分区 / 条目 / 细则 / 金额）
      │ LedgerRepository.recordTransaction（单个 Room 事务）
      │   ├─ 校验仍为 PENDING → 更新为 RESOLVED
      │   └─ 写入正式流水（唯一 pendingEntryId，失败则整体回滚）
      ▼
正式流水 → 首页汇总 → Room SQL 聚合 → 统计图表
```

- **UI 层**：Jetpack Compose + Material 3，仅通过 `StateFlow` 观察 ViewModel。
- **ViewModel**：承载表单、筛选条件、权限状态与页面业务状态。
- **Repository**：`LedgerRepository` 统一封装 Room DAO、通知解析与队列写入；`StatsRepository` 封装全部统计聚合查询。
- **独立数据入口**：`PaymentNotificationListener` 只负责提取文本并调用 Repository 入队（实时投递与补捞共用同一入口和同一套去重规则）；不会直接写正式流水、不会启动 Activity、不会弹出对话框。
- **后台常驻保护**：`ListenerGuardService` 是唯一的前台服务，只做两件事——让进程存活，以及定时提醒监听补捞 / 重绑。它不记账、不联网，只在通知使用权与保护开关同时开启时运行。
- **完全离线**：Room 是唯一的账本数据源；DataStore 仅保存首次启动确认、最近一次分区 / 条目选择与后台保护开关。

### 数据模型（Room schema version 2）

完整 schema：[2.json](app/schemas/com.ledgerlite.app.data.db.AppDatabase/2.json)（当前）与 [1.json](app/schemas/com.ledgerlite.app.data.db.AppDatabase/1.json)（1.0.x – 1.1.0）。v1 → v2 的唯一变化是 `transactions` 新增 `isArchived` 列；迁移在覆盖安装时自动执行，见 [构建与安装](#构建与安装)。

| 实体 / 表 | 主要字段 | 说明 |
|---|---|---|
| `Category` → `categories` | `id`, `name`, `sortOrder`, `isArchived`, `createdAt` | 顶层分区。移除即归档（`isArchived = 1`）。唯一会物理删除的情况：已被同名在用分区取代的已归档分区，执行「彻底删除」。 |
| `Item` → `items` | `id`, `categoryId`（FK）, `name`, `sortOrder`, `isArchived`, `isFallback`, `createdAt` | 分区下的条目。每个新分区自动创建且保护一个 `其他` 条目（`isFallback = 1`），不允许重命名或归档。 |
| `PendingEntry` → `pending_entries` | `id`, `rawNotificationText`, `parsedAmountCents: Long?`, `sourcePackage`, `receivedAt`, `status`, `parseConfidence`, `parseRule`, `dedupeKey`, `resolvedAt` | `status` 为 `PENDING / RESOLVED / DISMISSED`。解析置信度为 LOW 时 `parsedAmountCents` 为 `null`，界面显示「金额待填写」。 |
| `TransactionEntity` → `transactions` | `id`, `amountCents: Long`, `categoryId`（FK）, `itemId`（FK）, `note`, `occurredAt`, `createdAt`, `pendingEntryId`（可空 FK，唯一索引）, `isArchived` | 正式流水。金额以整数「分」存储；正数为支出，负数为退款 / 收入抵减。处理待记账条目时，通知的 `receivedAt` 作为流水的 `occurredAt`。`isArchived = 1` 的行不出现在最近流水与任何统计中，可在统计页恢复。 |

所有金额计算均使用 `Long`（分）或 `BigDecimal`。仅在将聚合结果交给 MPAndroidChart 绘制时，由 `MoneyParser.centsToChartFloat()` 转换为 `Float`。

### 工程结构

```text
LedgerLite/
├─ app/
│  ├─ build.gradle.kts
│  ├─ proguard-rules.pro
│  ├─ schemas/                                  # Room schema 导出
│  ├─ src/main/AndroidManifest.xml
│  ├─ src/main/res/
│  ├─ src/main/java/com/ledgerlite/app/
│  │  ├─ data/db/                               # Room 数据库、DAO、TypeConverter
│  │  ├─ data/model/                            # 实体与查询模型
│  │  ├─ data/repository/                       # LedgerRepository / StatsRepository 等
│  │  ├─ domain/parser/                         # 金额解析、关键词过滤、记账键盘状态机
│  │  ├─ domain/recent/                         # 最近流水的分页规则
│  │  ├─ domain/stats/                          # 时间范围、聚合辅助与移动平均
│  │  ├─ service/                               # 通知监听、前台守护、通知提醒、开机检查、诊断
│  │  └─ ui/                                    # home / ledger / stats / categories / permissions
│  ├─ src/test/                                 # JVM 单元测试
│  └─ src/androidTest/                          # Room 迁移、聚合、Repository、通知提取仪器测试
├─ fixture/                                     # 仅测试使用的通知构造模块
├─ tools/seed_demo_data.py                      # 仅测试与截图使用的数据种子工具
├─ docs/                                        # 发布、开发、测试文档与截图
├─ dist/                                        # 预构建 APK 与签名公钥证书
├─ gradle/libs.versions.toml
├─ gradle/wrapper/
├─ CHANGELOG.md
├─ README.md
├─ build.gradle.kts
├─ settings.gradle.kts
└─ gradlew / gradlew.bat
```

## 隐私与安全设计

- **无网络权限**：`AndroidManifest.xml` 未声明 `android.permission.INTERNET`，无网络库、广告 SDK、统计 SDK 或云同步组件。
- **数据最小化**：通知文本仅在通过来源包名与关键词过滤后写入 `pending_entries`；非微信 / 支付宝通知在写入数据库前即被丢弃。普通聊天内容不会生成流水。
- **待确认机制**：通知解析不会自动产生正式流水。所有自动识别条目都需要用户确认；确认前不会出现在统计页。
- **软归档**：流水的移除、分区与条目的移除都是归档，不提供物理删除 API；历史流水外键使用 `NO_ACTION`。唯一的例外是「彻底删除」一个已被同名在用分区取代的已归档分区：操作前先把它的全部历史流水转移到新分区的「其他」条目下，任何流水都不会因此丢失，且必须经过写明笔数与金额的二次确认。
- **备份控制**：`android:allowBackup="false"`，并配置备份与设备迁移排除规则。应用数据仅存于本机应用私有目录。
- **金额精度**：账本与聚合结果全部使用 `Long` 分；格式转换与百分比使用 `BigDecimal`。避免二进制浮点误差。
- **导出组件最小化**：对外导出组件仅活动页（launcher / `ledgerlite://pending`）、由 `BIND_NOTIFICATION_LISTENER_SERVICE` 保护的通知监听服务，以及仅响应系统 `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` 的接收器。前台守护服务 `ListenerGuardService` 不导出。无调试专用导出组件进入 release 包。
- **透明诊断**：「通知诊断」默认关闭，仅在用户主动开启后记录最近 24 条微信 / 支付宝通知的标题、正文、extras 字段名、flags 与处理决定（含补捞结果），以及监听连接 / 断开 / 重连请求事件。记录仅存于应用私有目录，可查看、复制与清空，不上传。
- **已知数据边界**：应用私有 SQLite 未做额外加密，依赖 Android 应用沙箱隔离。Root、已授权 USB 调试或设备取证工具可能访问应用数据；应用不提供云备份或导出功能，卸载会清除本机数据。

详细实现说明见下文与 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)。

## 通知处理

### 1. 来源与关键词门禁

`PaymentNotificationFilter.shouldProcess(packageName, title, content)` 同时检查：

1. 来源包名必须为 `com.tencent.mm` 或 `com.eg.android.AlipayGphone`；
2. 标题或正文必须包含以下关键词之一：`交易提醒`、`已支付`、`实付`、`支付`、`付款`、`消费`、`扣款`、`扣费`、`支出`。

匹配关键词前，先从文本中移除品牌词「微信支付」「支付宝」「Alipay」，避免仅因应用名称而放行营销推送。仅含品牌名的通知不会通过过滤。关键词过滤属于确定性规则，不是语义理解；包含关键词的聊天或营销文本仍可能进入待记账队列，由用户确认或忽略。

### 2. 文本提取

`NotificationContent.fromNotification()` 读取通知的公开 extras，包括：

- 标题：`EXTRA_TITLE`、`EXTRA_TITLE_BIG`、`EXTRA_CONVERSATION_TITLE`；
- 内容：`EXTRA_TEXT`、`EXTRA_BIG_TEXT`、`EXTRA_SUB_TEXT`、`EXTRA_SUMMARY_TEXT`、`EXTRA_INFO_TEXT`、`EXTRA_TEXT_LINES`；
- MessagingStyle：`EXTRA_MESSAGES`、`EXTRA_HISTORIC_MESSAGES` 中的消息文本；
- `tickerText`。

相同文本会去重合并。`FLAG_GROUP_SUMMARY` 不再被无条件跳过，group summary 与其他通知适用同一来源、关键词和金额门禁。仅存在于自定义 `RemoteViews` 布局中的文字无法通过公开 API 读取；此类通知可能不会被解析。

解析与过滤前会归一化 NBSP、窄空格、全角空格等不可见空白，使 `已支付 4.00元` 与包含特殊空格的等价文本保持一致行为。

### 3. 金额解析

纯函数 `NotificationParser.parse(rawText)` 返回 `ParsedAmount(amountCents: Long?, confidence, rule)`。规则按优先级执行：

| 优先级 | 模板 | 置信度 | 示例 |
|---|---|---|---|
| 1 | 货币符号前缀 `[¥￥]\s*金额` | HIGH | `已支付¥35.50` → 3550 分 |
| 2 | 金额 + `元` | HIGH | `消费35.5元` → 3550 分；`微信支付 / 已支付 4.00元` → 400 分 |
| 3 | 支付关键词附近 24 字符内、且带小数点的小数（整数部分不超过 6 位） | MEDIUM | `付款成功，实付 88.20` → 8820 分 |
| 4 | 无匹配 | LOW，金额为 `null` | `支付成功`、`订单号2026122012345`、空文本 → 「金额待填写」 |

- 无「取最后一个数字」兜底；订单号等连续数字不会被当作金额。
- 金额整数部分最多 6 位、小数最多两位；排除明显不合理的超长数字。
- `MoneyParser.parseYuanToCents` 支持无小数、一位小数、两位小数和正确千分位分组，如 `1,234.56` → 123456 分；对 `35.555`、`35.`、`.5`、`1,23.45`、`abc` 等返回 `null`。
- 「优惠 / 立减 / 满减 / 红包 / 折扣 / 抵扣 / 省」紧邻金额时按优惠语境处理，不会作为已支付金额；若没有其他可信金额则返回 LOW。

### 4. 入队与去重

- 待记账入队以 `packageName + notificationKey + rawText` 的哈希识别同一通知，在队列仍有 PENDING 副本时不重复入队；原条目被确认或忽略后，之后相同文案的新通知可重新入队。
- 同一来源包、相同已解析金额、不同通知 key 且 `receivedAt` 相差在 ±15 秒内时，视为同一笔支付的子通知 / group summary 兄弟，不会产生第二条 PENDING。超出该窗口后相同金额的新消费仍可入队。
- **补捞路径更严格**：从通知栏重新读取到的通知，只要存在「相同 key + 文案 + 发布时间」的历史记录（无论仍在队列、已确认还是已忽略），就不会再次入队；此时已处理付款的 group summary 兄弟同样被合并。实时投递路径保持上述 PENDING 规则不变。

### 5. 后台捕获与补捞

系统只在保持绑定期间把通知交给监听；进程被回收，绑定随之消失，这正是此前「必须打开应用才能记到账」的原因。1.1.0 的完整流程：

| 时机 | 动作 |
|---|---|
| 开机 `BOOT_COMPLETED` / 覆盖安装 `MY_PACKAGE_REPLACED` | `BootReceiver` 读取系统已启用的监听列表；若通知使用权仍开启，拉起前台守护并通过 `requestRebind()` 请求重新绑定；若已被关闭则发送一条普通提醒（仅开机） |
| 应用启动 / 回到前台 | 确保守护在运行；补捞通知栏里仍存在的付款通知（应用在前台，只更新队列，不重复提醒） |
| 监听（重新）连接 | 记录诊断；确保守护在运行；立即补捞并发送提醒 |
| 监听被解绑 | 若通知使用权仍开启，3 秒后调用公开 API `NotificationListenerService.requestRebind()` |
| 守护每 10 分钟 | 补捞一次；若监听未连接且使用权仍开启，请求重绑 |
| 守护进程被回收 | `START_STICKY` 使系统自动重启服务；HyperOS / MIUI 上这一步依赖自启动权限 |

Android 12 起系统禁止应用从后台启动前台服务，因此守护只在上述「应用在前台」「开机 / 覆盖安装的广播」「进程被回收后的自动重启」这几种时机被拉起。如果监听是在应用处于后台时才被系统绑定的（例如在系统设置里打开通知使用权后没有回到应用），监听本身照常工作，但守护要等到下次打开应用、重启设备或覆盖安装才会启动；权限页会把这种状态显示为「守护未运行」。

补捞只读取当前仍留在通知栏里的通知，并立即按包名过滤到微信 / 支付宝，其它应用的通知不会被写入数据库或诊断记录。通知栏已被用户清空的通知无法找回，因此「保持监听在线」是第一道防线，补捞是第二道。

### 6. 重要限制

- 只监听 `com.tencent.mm` 与 `com.eg.android.AlipayGphone` 的精确包名；其他包名不在处理范围。
- 不支持 `¥35.5万`、`RMB 35.50` 这类非模板写法；无「元」后缀且无关键词附近小数时，不会凭关键词猜测整数金额。
- 若支付通知只把金额放在自定义 `RemoteViews` 中，或字段中没有可读取文本，则不会生成可信金额；队列中会显示「金额待填写」或在文本为空时被过滤。
- 15 秒内连续两笔同金额消费可能被识别为同一笔的子通知 / 汇总兄弟而合并。可通过「通知诊断」查看处理决定。
- 关键词规则可能将含「支付」「消费」等字样的聊天或营销文本放入队列，但不会自动生成正式流水。

## 统计模块

- **时间范围**：本周（周一起点）、本月（默认）、上月、本年、自定义起止日期。所有边界按设备本地时区计算；自定义区间两端包含。
- **分区筛选**：全部 / 单选 / 多选。
- **条目筛选**：未选择分区时显示「全部条目」；选择分区后列出该分区下的条目。多分区时以「分区 · 条目」标注，避免同名歧义。
- **环形图**：按分区或按条目展示正支出占比；筛选到恰好一个分区时自动切换为按条目拆分。
- **柱状图**：按日 / 周 / 月的支出汇总，或按分区比较净支出；支持负值（退款 / 收入）并显示负柱。
- **折线图**：按日 / 周 / 月的趋势，可叠加「上期对比」与移动平均。
- **即时重算**：时间、分区、条目、图表类型或聚合维度变化时，`StateFlow` 触发新的 `StatsQuery`；UI 加载态不会保留旧图表。图表与摘要使用同一查询参数。
- **聚合下推**：`StatsDao` 在 SQLite 中完成 `SUM`、`COUNT`、`GROUP BY`；`StatsRepository` 的 `@RawQuery` 仅用于选择有限的时间桶 `GROUP BY` 表达式，日期、分区 ID、条目 ID 均为绑定参数。UI 不会拿到全部原始流水再自行聚合。
- **排除已归档流水**：`StatsDao` 的每一条查询（含时间桶 `@RawQuery`）和首页净支出汇总都带有 `isArchived = 0`，归档的流水在恢复之前不参与任何统计。

图表库为 **MPAndroidChart 4.0.0**，坐标 `com.github.PhilJay.MPAndroidChart:MPChartLib:v4.0.0`。`MPChartLib` 的 POM 仅依赖 Kotlin 标准库，不引入网络库；图表通过 `AndroidView` 嵌入 Compose。选择 View 版而不是 `MPChartCompose` 模块，是为了保持当前工程 compileSdk 35 的构建兼容性。

## 权限引导与系统兼容性

1. **首次启动说明**：启动时说明读取哪些通知、用途、存储位置与关闭方式；通知使用权必须由用户在系统设置中手动开启。
2. **Android 系统设置跳转**：优先尝试 `Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS`；若无法解析或启动失败，回退到 `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`。从非 Activity 上下文启动时使用 `FLAG_ACTIVITY_NEW_TASK`。
3. **返回后自检**：使用 `NotificationManagerCompat.getEnabledListenerPackages()` 重新读取系统已启用的监听器列表，不假定用户已完成开关。
4. **HyperOS / MIUI 手动路径**：设置 → 应用管理 → LedgerLite → 通知权限 → 通知访问权限。如设置页无法跳转或不显示 LedgerLite，可先在应用信息中允许「显示悬浮窗」与「后台弹出界面」再试。Android 未提供「后台弹出界面」的标准检测 API，此项需用户手动确认。
5. **应用通知**：Android 13 及以上未授予时请求 `POST_NOTIFICATIONS`；该权限用于待记账提醒、后台常驻保护的状态通知与开机后的权限提醒，拒绝它不影响手动记账。
6. **后台常驻保护（1.1.0）**：在通知使用权已开启的前提下，`ListenerGuardService` 以静音常驻通知保持进程存活，使付款通知能被实时捕获。它是让「自启动」权限真正起作用的那一环。HyperOS / MIUI 上还需要用户在系统里完成两步：**自启动管理 → 允许 LedgerLite**、**省电策略 → 无限制**（否则开机拉起与自动重启可能被系统拦下）；权限页提供了这两个页面的尽力跳转，无法打开时回退到应用信息页。保护可在应用内开关，或通过常驻通知上的「关闭保护」停止；关闭通知使用权后守护随之停止。
7. **开机 / 更新检查**：`BootReceiver` 响应 `BOOT_COMPLETED` 与 `MY_PACKAGE_REPLACED`，检查监听是否仍被系统启用；若监听被关闭且应用通知可用，则在开机后发送一条普通提醒。

## 构建与安装

环境要求：JDK 17 及以上、Android SDK Platform 35、Build-Tools 35.0.0；Gradle Wrapper 使用 8.10.2。`ANDROID_HOME` 或 `local.properties` 需指向本机 Android SDK。

```bash
# 单元测试（56 项）
./gradlew :app:testDebugUnitTest

# 构建 debug / release
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease

# 连接设备或模拟器后运行仪器测试（21 项，含 Room 迁移测试）
./gradlew :app:connectedDebugAndroidTest
```

Windows PowerShell 的命令前缀为 `.\gradlew.bat`。release 构建需要根目录的 `keystore/ledgerlite-release.jks` 与 `keystore.properties`；这两者不纳入版本控制，需从安全备份恢复，详见 [docs/RELEASE.md](docs/RELEASE.md)。

安装：

```bash
adb install -r dist/LedgerLite-1.2.0.apk
```

从 1.0.x 或 1.1.0 升级时直接覆盖安装即可（同一 release 证书、同一 applicationId）：不要先卸载，卸载会清除本机账本。1.2.0 的数据库结构是 version 2，覆盖安装时 Room 会自动执行 v1 → v2 迁移——只给 `transactions` 追加一列 `isArchived`（默认 0，即全部为在用流水），不重写任何已有行。覆盖安装会保留正式流水、待记账队列、分区 / 条目与设置，并自动重新拉起后台常驻保护。其他安装包：

- 1.1.0、1.0.1、1.0.0（历史回退版本）：[dist/LedgerLite-1.1.0.apk](dist/LedgerLite-1.1.0.apk)、[dist/LedgerLite-1.0.1.apk](dist/LedgerLite-1.0.1.apk)、[dist/LedgerLite-1.0.0.apk](dist/LedgerLite-1.0.0.apk)（回退到更低的 versionCode 需要先卸载，会清除本机账本）
- 公开证书：[dist/LedgerLite-release-cert.pem](dist/LedgerLite-release-cert.pem)
- 校验和：[dist/SHA256SUMS.txt](dist/SHA256SUMS.txt)

开发测试夹具与数据种子工具仅用于测试环境，使用说明见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)。

## 验证摘要

- JVM 单元测试：**56 / 56 通过**。
- Android 仪器测试：**21 / 21 通过**（MuMu 模拟器，Android 12 / API 32；覆盖 Room v1 → v2 迁移、聚合查询排除已归档流水、Repository 事务与去重、补捞不重复入队、流水修改 / 归档 / 恢复、分页、同名分区恢复与彻底删除、Android MessagingStyle / group summary extras 提取）。
- 正式版 1.2.0 在 MuMu 模拟器（Android 12 / API 32）上完成 1.1.0 → 1.2.0 覆盖安装升级（23 笔流水保留，数据库自动迁移），并验证最近流水分页、点按修改、长按归档、末页清空后回退、统计排除已归档流水、从统计页恢复、同名分区的「恢复分区 / 创建新分区 / 彻底删除」。
- 正式版 1.1.0 在同一模拟器上完成 1.0.1 → 1.1.0 覆盖安装升级，并验证后台实时捕获、监听重连后的补捞、进程被结束后的自动恢复、重启与覆盖更新后自动拉起守护、首页周期切换与最近流水按日期分组。
- 1.0.1 阶段的功能验证在 Android 12（API 32）模拟器上完成，1.0.0 阶段的兼容性验证在 Android 17（API 37）模拟器上完成。
- 实体设备上的厂商权限页面路径、真实微信 / 支付宝 App 的通知格式、自启动与省电策略的实际效果及重启后的行为，受系统版本和应用版本影响，未包含在上述模拟器验证范围内；建议在目标设备上按 [docs/TEST_REPORT.md](docs/TEST_REPORT.md) 的验证清单复核。
- 详细用例、固定账本聚合对照表、静态检查和残余风险见 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)。

## 已知限制

- 通知格式与关键词随微信 / 支付宝版本变化；解析模板采用保守策略，优先避免把订单号或整数误识别为金额。无法识别的通知会以 LOW 置信度进入队列并提示「金额待填写」，或在没有文本时被忽略。
- 关键词过滤可能接纳包含支付字样的聊天或营销通知；此类条目仍需用户确认，且不会自动入账。
- 后台常驻保护能显著降低漏记，但不能改变厂商系统的省电策略：如果 HyperOS / MIUI 拦下自启动或回收前台服务，监听仍可能短暂离线，这段时间内的付款只能靠补捞（且要求通知未被清空）。应用不使用隐藏 API 强行保活。
- 监听在应用处于后台时才被系统绑定的话，守护无法当场启动（Android 12+ 的后台启动限制），要到下次打开应用、重启设备或覆盖安装为止；期间监听仍可捕获通知。开启通知使用权后回到应用一次即可避免。
- 补捞只能找回仍留在通知栏里的通知；已被清除的通知无法恢复。
- 补捞路径下，同来源、同金额且时间相差在 ±15 秒内的两条通知，即使前一条已确认或已忽略，后一条（例如 group summary）也会被合并。
- 待记账的原始通知文本保存在本机 SQLite 中，确认或忽略后不会自动清理。诊断记录启用时也保存在应用私有目录，用户可手动清空。
- 修改流水只能改分区、条目、细则和金额，不能改发生时间（记账面板没有日期选择）。
- 最近流水按页读取后再做日期分组，所以同一天的记录可能被分在相邻两页里；归档或恢复后每页的内容会整体前移或后移一位。
- 「彻底删除」已归档分区无法撤销；旧分区名下的流水会统一归到新分区的「其他」条目，原来按条目区分的统计粒度不再保留（金额、日期、细则不变）。
- 已归档的流水不出现在统计页的分区 / 条目筛选结果里，也不计入首页净支出，只能在「查看已归档的流水记录」中查看和恢复。
- 不提供云备份、跨设备同步或应用内导出；卸载应用会清除本机账本。
- 图表库内部使用 `Float` 进行绘制；业务金额与统计聚合不经过浮点运算。

## 文档

- [CHANGELOG.md](CHANGELOG.md) — 版本历史与变更说明
- [docs/TEST_REPORT.md](docs/TEST_REPORT.md) — 自动化测试、发布验证、残余风险与设备验证清单
- [docs/RELEASE.md](docs/RELEASE.md) — 签名、版本号规则与发布流程
- [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) — 开发测试夹具与数据种子工具
- [docs/screenshots](docs/screenshots) — 界面与流程截图
