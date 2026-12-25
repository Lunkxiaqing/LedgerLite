# LedgerLite 测试与验证报告

- **产品版本**：1.1.0（versionCode 3）
- **报告日期**：2026-12-26
- **对应构建**：`dist/LedgerLite-1.1.0.apk`（1,888,009 bytes）
- **APK SHA-256**：`9723CA62A9B3EE0061D494A20F1FEBA59F98C886E72D8F0FFAA57927ED92997B`
- **签名证书 SHA-256**：`f30a343a8c6e80a47af746f814b1c346ec5c60f8de43fe78540a412210308929`

## 1. 验证摘要

| 验证项目 | 结果 | 说明 |
|---|---|---|
| JVM 单元测试 | **50 / 50 通过** | 0 failures，0 errors，0 skipped |
| Android 仪器测试 | **14 / 14 通过** | MuMu 模拟器（Android 12 / API 32）；Room、Repository、通知提取与补捞去重 |
| Release 构建与签名 | **通过** | R8、资源压缩、非 debuggable、无 `INTERNET`；`lintVitalRelease` 通过；签名验证通过 |
| 1.0.1 → 1.1.0 覆盖升级 | **通过** | 同一证书原地升级；账本数据与通知使用权授权均保留 |
| 后台捕获与提醒 | **通过** | 应用处于后台时实时入队并发送提醒 |
| 补捞与去重 | **通过** | 监听重连后补入漏掉的付款；重复重连不重复入队 |
| 进程被结束后的恢复 | **通过** | 守护服务与监听在数秒内自动恢复 |
| 覆盖更新后自动拉起守护 | **通过** | 不打开应用即恢复前台守护与监听绑定 |
| 重启后自动拉起守护 | **通过** | 重启后不打开应用，守护与监听自动恢复，付款被捕获 |
| 首页周期切换 / 最近流水分组 | **通过** | 跨三日数据的今日 / 本周 / 本月金额与日期分组正确 |
| 实体 HyperOS / MIUI 设备 | **不在本次验证范围** | 自启动、省电策略的真实效果需在目标设备复核；见第 5、6 节 |

本报告记录自动化测试、正式版构建检查与 MuMu 模拟器功能验证的结果。实体设备厂商的权限设置路径、省电策略、真实微信 / 支付宝 App 的通知格式及重启后的行为与系统版本、应用版本相关，需在目标设备上单独确认。

## 2. 构建与静态检查

- 构建命令：`./gradlew :app:assembleRelease :app:assembleDebug --console=plain`。结果为 `BUILD SUCCESSFUL`；`./gradlew :app:lintVitalRelease` 结果为 `BUILD SUCCESSFUL`。
- `aapt2 dump badging`：`package: name='com.ledgerlite.app' versionCode='3' versionName='1.1.0'`；minSdk 26 / targetSdk 35 / compileSdk 35。
- R8 与资源压缩开启；合并后的 Manifest 没有 `android:debuggable`，也没有 `androidx.compose.ui.tooling.PreviewActivity`、`androidx.activity.ComponentActivity` 等调试组件。
- `aapt2 dump permissions` 仅包含：
  - `POST_NOTIFICATIONS`
  - `RECEIVE_BOOT_COMPLETED`
  - `SYSTEM_ALERT_WINDOW`
  - `FOREGROUND_SERVICE`（1.1.0 新增，普通级权限）
  - `FOREGROUND_SERVICE_SPECIAL_USE`（1.1.0 新增，普通级权限）
  - `com.ledgerlite.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`（AndroidX 生成）
- 未声明 `android.permission.INTERNET`。
- 合并 Manifest 中的应用组件：
  - `MainActivity`：导出，launcher 与 `ledgerlite://pending`；
  - `PaymentNotificationListener`：导出，由 `BIND_NOTIFICATION_LISTENER_SERVICE` 保护；
  - `ListenerGuardService`：**不导出**，`foregroundServiceType="specialUse"`（0x40000000），带 `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` 说明；
  - `BootReceiver`：导出，仅响应 `BOOT_COMPLETED` 与 `MY_PACKAGE_REPLACED`。
  - 其余为 AndroidX 库组件（`InitializationProvider`、`MultiInstanceInvalidationService`、`ProfileInstallReceiver`）。
- `apksigner verify --verbose --print-certs`：验证通过；APK Signature Scheme v2；单 signer，RSA 4096；证书 SHA-256 与上表一致，并与 `dist/LedgerLite-release-cert.pem` 一致。
- 版本与签名规则见 [RELEASE.md](RELEASE.md)。`keystore/`、`keystore.properties` 已由 `.gitignore` 排除。

## 3. 自动化测试

### 3.1 JVM 单元测试：50 / 50 通过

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
| `HomePeriodTest`（1.1.0） | 7 | 今日 / 本周 / 本月的本地日界、与统计页共用周一起点、日期范围标签（跨月 / 跨年）、默认今日、跨午夜日期流、系统时间被改动后一分钟内刷新 |
| `RecentListGroupsTest`（1.1.0） | 5 | 按日期倒序分组、年份为唯一上层分隔、今天 / 昨天 标记、时区对日期归属的影响、乱序输入 |
| `TimeFormatTest`（1.1.0） | 2 | 分组行内只显示 `HH:mm`；今天 / 昨天 / 日历日期文案 |
| **合计** | **50** | 0 failures，0 errors，0 skipped |

金额解析的关键断言（沿用 1.0.1）：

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

### 3.2 Android 仪器测试：14 / 14 通过

环境：MuMu 模拟器，Android 12（API 32），x86_64，1080 × 1920、480 dpi。

```bash
./gradlew :app:connectedDebugAndroidTest --console=plain
```

结果位置：`app/build/outputs/androidTest-results/connected/debug/`。

| 测试类 | 用例数 | 验证点 |
|---|---:|---|
| `StatsDaoTest` | 6 | 真实 Room + SQLite 的日 × 分区聚合、汇总、过滤、日 / 周 / 月桶、归档后统计保留 |
| `LedgerRepositoryTest` | 6 | 通知只入队、确认事务、已处理队列不可再确认、忽略、软归档保留历史、名称校验、PENDING 去重、±15 秒同金额兄弟去重、**补捞不重复入队（1.1.0 新增）** |
| `NotificationContentAndroidTest` | 2 | Android `Notification.Builder` 的 MessagingStyle-only 文本读取；group summary / group key flags 的观察 |
| **合计** | **14** | 0 failures，0 errors，0 skipped |

1.1.0 新增的 `catchUpReScanNeverRequeuesNotificationsThatWereHandledBefore` 在真实 Room / SQLite 上断言：

- 实时投递产生的队列行，在 `catchUp = true` 的重新读取下（相同 key、文案、发布时间）无论仍在 PENDING、已被确认还是已被忽略，都返回 `null`，不产生新行；
- 相同 key 与文案但发布时间更新（应用重新发布）的通知，实时路径仍视为新支付并入队；
- 补捞路径下，从未实时投递过的 group summary 会合并进已处理的子通知；实时路径保持原有的「仅 PENDING 窗口」行为。

#### 统计固定账本与期望对照

`StatsDaoTest` 在设备本地时区下构造固定账本（用例未在 1.1.0 修改，结果与 1.0.1 一致）：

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

`LedgerRepositoryTest` 的其他结论（沿用并回归通过）：非来源包、无关键词文案不入队；`已支付¥35.50` 只生成 PENDING；确认后 `occurredAt` 等于原 `receivedAt`；同一待记账行只能入账一次；忽略后不可再生成流水；归档为软操作且历史流水仍参与统计；空名称、重复名称、金额 0、条目与分区不匹配、细则超长均失败且不留下流水。

## 4. 正式版功能验证（MuMu 模拟器，Android 12 / API 32）

测试对象为 `dist/LedgerLite-1.1.0.apk`。说明：4.1–4.4 与 4.9–4.12 在 1.1.0 的前一个构建上完成，它与最终构建的唯一差异是监听器里新增了一层统一的异常兜底（不涉及这些用例的代码路径）；后台捕获、补捞去重、覆盖更新拉起、重启拉起、边界场景与开关（4.2、4.3、4.5–4.8）均另用最终构建复测通过。

环境说明：

- MuMu 模拟器「测试专用」实例，Android 12（API 32），x86_64，1080 × 1920、480 dpi，无 root。
- 该实例装有真实微信（`com.tencent.mm`），因此**不能**安装同包名的微信测试夹具；通知来源验证使用支付宝夹具（`com.eg.android.AlipayGphone`，`dist/fixtures/LedgerLite-fixture-alipay-debug.apk`）。微信与支付宝两条来源在代码中走同一套包名过滤、关键词门禁、解析与去重逻辑。
- 含空格 / 非 ASCII 的通知文案通过设备上的文件传给夹具（`--es text "$(cat …)"`），避免 adb 二次拆分参数。直接以 `am start … --es text 已支付 4.00元` 方式调用时参数会被拆成 `已支付`，应用按 LOW 置信度入队并显示「金额待填写」——这是解析器对不完整文案的预期行为，不是缺陷。
- 跨日期流水通过 `adb shell cmd alarm set-time` 临时调整模拟器时钟、在记账面板逐笔记入后再恢复自动对时得到；`occurredAt` 始终由应用自身按当时的系统时间写入。

### 4.1 覆盖升级 1.0.1 → 1.1.0

- 全新安装 `dist/LedgerLite-1.0.1.apk`（versionCode 2），完成首次说明，在系统里启用通知使用权，通过界面创建分区并记入 3 笔（¥12.50、¥8.00、¥35.50）。首页显示 `12月净支出 ¥56.00 / 本月已记 3 笔`。
- 在桌面（应用处于后台）执行 `adb install -r dist/LedgerLite-1.1.0.apk`。
- `dumpsys package`：`versionCode=3 versionName=1.1.0`；`firstInstallTime` 未变（原地升级，未卸载），`lastUpdateTime` 更新。
- 系统的通知使用权列表仍包含 LedgerLite。
- 启动后首页显示 `今日净支出 ¥56.00 / 今日已记 3 笔`，原有 3 笔流水在「最近流水」中完整保留。
- 升级后的新装权限（`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`）为普通级权限，无需用户操作。

### 4.2 后台捕获与提醒

| 步骤 | 观察 | 结果 |
|---|---|---|
| 按 HOME 回到桌面，前后台均为桌面（`topResumedActivity` 为 launcher） | — | — |
| `dumpsys activity services` | `ListenerGuardService`：`isForeground=true`，前台通知 id 10002，渠道 `listener_guard_status`（IMPORTANCE_LOW，静音）；`PaymentNotificationListener` 与之同进程 | 通过 |
| 夹具发出 `支付宝 / 已支付 4.00元` | 数秒内出现 LedgerLite 的通知 `有新的待记账条目 / 支付宝 · ¥4.00，点按核对并入账`（id 20002）；全程未打开应用 | 通过 |
| 打开应用 | 待记账队列显示对应条目：来源支付宝、时间、原文、`¥4.00`、`自动识别 · 请核对金额`；底部角标显示待确认数 | 通过 |

截图：`docs/screenshots/release-1.1.0-04-pending-captured-in-background.png`、`release-1.1.0-05-shade-background-alert.png`。

### 4.3 补捞与去重

用 `cmd notification disallow_listener / allow_listener` 模拟「监听被解绑 → 重新连接」：

| 步骤 | 观察 | 结果 |
|---|---|---|
| 撤销通知使用权（监听解绑） | 系统已启用监听列表不再包含 LedgerLite | — |
| 夹具发出 `已支付 6.60元` | 无任何 LedgerLite 提醒产生（当时没有监听在绑定） | 符合预期 |
| 重新授予通知使用权（系统重新绑定监听） | 4 秒内出现新提醒 `支付宝 · ¥6.60`（id 20003）；应用仍处于后台 | 通过：连接即补捞 |
| 再次撤销 → 重新授予（通知栏内容未变） | LedgerLite 提醒集合不变（仍为 20001–20003），队列无新增 | 通过：不重复入队 |
| 杀进程并恢复后（见 4.4）再次补捞 | 提醒集合不变 | 通过 |

### 4.4 进程被结束后的恢复

- 应用在后台、守护前台运行时，执行 `adb shell am crash com.ledgerlite.app` 结束进程（pid 4681）。
- 1 秒内出现新进程（pid 6176）；6 秒时 `ListenerGuardService` 已重新处于前台（`isForeground=true`），`PaymentNotificationListener` 已被系统重新绑定；前台应用始终为桌面。
- 恢复后的补捞未产生重复提醒（集合仍为 20001–20003）。
- logcat 中 `LedgerLiteListener` 无任何告警；唯一的 `FATAL EXCEPTION` 为 `CrashedByAdbException: shell-induced crash`，即本次人为制造的那一条；没有 `ForegroundServiceStartNotAllowed` 记录。

说明：该实验依赖 `START_STICKY` 与系统对已启用监听的重新绑定。HyperOS / MIUI 是否允许这一步自动发生，取决于自启动权限与省电策略（见第 5 节）。

### 4.5 覆盖更新后自动拉起守护

- 在应用处于后台时执行 `adb install -r`（用最终构建覆盖前一构建）。
- 安装完成后**不启动应用**，3 秒后检查：新进程（pid 6260）已存在，`ListenerGuardService` 处于前台，`PaymentNotificationListener` 已绑定；前台应用仍为桌面。
- 最终构建另复测一次：更新前处于「监听已绑定、守护未运行」（即 4.7 的状态），`adb install -r` 后不启动应用，新进程（pid 3321）中 `ListenerGuardService` 已处于前台，监听已绑定。
- 说明 `MY_PACKAGE_REPLACED` → `BootReceiver` → 拉起守护 → 请求重绑这条路径生效。

### 4.6 重启后自动拉起（`BOOT_COMPLETED`）

- 模拟器处于「通知使用权已开启、守护未运行、应用从未在前台打开过」的状态（即 4.7 的场景），执行 `adb reboot`。
- 系统启动完成后**不启动应用**：新进程已存在，`ListenerGuardService` 处于前台，`PaymentNotificationListener` 已绑定，通知栏有「自动记账保护中」；前台应用为桌面。
- 随后在后台发出 `支付宝 / 已支付 8.80元`：数秒内出现提醒 `有新的待记账条目 / 支付宝 · ¥8.80，点按核对并入账`。整个过程中从未打开过 LedgerLite。
- 这说明「开机 → `BootReceiver` → 拉起守护 → 监听绑定 → 付款即捕获」整条链路成立；厂商是否投递 `BOOT_COMPLETED` 取决于自启动权限。

### 4.7 边界场景：监听在后台被绑定而守护未运行

- 全新安装、**不启动应用**，直接用系统命令授予通知使用权：系统在后台绑定监听（`PaymentNotificationListener` 的 ServiceRecord 出现），但 `ListenerGuardService` 没有启动，通知栏也没有常驻通知。
- 原因：Android 12 起不允许从后台启动前台服务，应用在监听连接时请求启动守护被系统拒绝，按设计静默放弃（logcat 中无异常）。
- 实测授予「显示悬浮窗」权限（`cmd appops set … SYSTEM_ALERT_WINDOW allow`）后重新绑定监听，守护同样不会启动——该权限在 Android 12L 上不构成前台服务的后台启动豁免。
- 应用一旦回到前台，守护立即启动（`MainActivity.onResume`）。
- 在该状态下监听仍然工作：绑定期间的付款通知照常被实时捕获并入队提醒（最终构建的冒烟复核即在此状态下完成，见 4.2 与 4.3 的结论）；缺少的只是「进程被回收后自动重启」与每 10 分钟的定时补捞 / 重绑。对应真机场景是「用户在系统设置里打开通知使用权后没有回到应用」，下次打开应用、重启设备或覆盖安装即恢复完整保护；权限页会把这种状态显示为「守护未运行」。

### 4.8 后台常驻保护开关

| 操作 | 观察 | 结果 |
|---|---|---|
| 权限页卡片初始状态 | 开关开启；状态 `守护运行中`、`监听已连接` | 通过 |
| 关闭开关 | `ListenerGuardService` 的 ServiceRecord 消失；状态变为 `守护未运行`；说明文字切换为「保护已关闭…」 | 通过 |
| 重新打开开关 | 服务恢复；状态 `守护运行中` | 通过 |
| 点击「去设置」（非 MIUI 设备） | 回退到系统应用信息页 `com.android.settings/.applications.InstalledAppDetails`；返回后回到应用 | 通过 |

截图：`docs/screenshots/release-1.1.0-06-guard-card.png`。

### 4.9 首页净支出：今日 / 本周 / 本月

造数：12-22（周二）1 笔 ¥30.00；12-24 两笔 ¥18.00、¥6.50；12-25 三笔 ¥15.00、¥22.00、¥9.90；今日（12-26，周六）0 笔。

| 周期 | 标题 | 金额 | 日期范围 | 笔数 | 手算 | 结果 |
|---|---|---|---|---|---|---|
| 今日（默认） | 今日净支出 | ¥0.00 | 12月26日 周六 | 今日已记 0 笔 | 0 | 通过 |
| 本周 | 本周净支出 | ¥101.40 | 2026年12月21日 – 12月27日 | 本周已记 6 笔 | 18 + 6.5 + 15 + 22 + 9.9 + 30 = 101.40 | 通过 |
| 本月 | 本月净支出 | ¥101.40 | 2026年12月 | 本月已记 6 笔 | 101.40 | 通过 |

- 每次启动默认选中「今日」；来回切换金额与范围随之更新。
- 12-22（周二）被正确归入本周（周一起点），与统计页的周口径一致。
- 另一组数据（当天 3 笔 ¥56.00，无其它日期流水）下三个周期均显示 `¥56.00 / 3 笔`。
- 跨午夜与系统时间被改动后的自动刷新由 `HomePeriodTest` 用虚拟时间覆盖（23:59:58 起在第 3 秒换日；上午改回前一天后在下一分钟内刷新）。

截图：`release-1.1.0-01-home-today.png`、`release-1.1.0-02-home-week.png`。

### 4.10 最近流水按日期分组

第一组数据（12-26 四笔、12-25 三笔、12-24 两笔）：

- 列表结构为 `最近流水` → `2026年` → `12.26 今天` / `12.25 昨天` / `12.24`：每个日期一个分组，**没有**周或月份分隔，年份是唯一的上层分隔。
- 每个日期一张卡片，组内按时间倒序（如 12.25 依次为 ¥9.90、¥22.00、¥15.00），行内只显示 `HH:mm`。
- 「今天」「昨天」标记只在对应的两天出现，更早的日期（12.24）没有标记。

第二组数据（12-22、12-24、12-25 共 6 笔，今日 0 笔）：列表同样以 `2026年` 开头，第一个日期分组直接是带「昨天」标记的 12.25，不会为没有流水的今天生成空分组。

空账本时显示原有空态卡片，不产生任何分隔。跨年归属（如 2025-12-31 与 2026-01-01 分属两个年份分隔）与时区对日期归属的影响由 `RecentListGroupsTest` 覆盖。

截图：`release-1.1.0-03-recent-date-groups.png`。

### 4.11 待记账确认入账（既有流程回归）

- 点按后台捕获的 ¥6.60 条目上的「确认入账」：面板标题为「来自支付宝的待记账条目 · 核对后入账」，金额预填 `¥6.60`。
- 保存后首页由 `今日已记 3 笔 · 3 笔待确认` 变为 `今日已记 4 笔 · 2 笔待确认`，该笔进入「最近流水」当天分组（时间取通知到达时间）。

### 4.12 稳定性

除 4.4 中人为制造的崩溃外，全部功能验证与三轮仪器测试期间未出现 `FATAL EXCEPTION`，未观察到账本数据丢失。

## 5. 残余风险与限制

1. **实体 HyperOS / MIUI 设备未包含在本次验证中。** 模拟器验证的是应用自身的机制（前台守护、补捞、去重、重绑、开机与更新后拉起）。厂商系统是否允许开机拉起、是否在锁屏后回收前台服务、是否拦下自动重启，取决于自启动权限、省电策略与系统版本，必须在目标设备上复核。
2. **监听在后台被绑定而守护未运行时，守护不会自动启动。** 见 4.7：系统从 Android 12 起禁止从后台启动前台服务。此状态下监听仍可工作，只是缺少自动重启与定时补捞，直到下次打开应用、重启设备或覆盖安装。
3. **补捞依赖通知仍在通知栏。** 用户清空通知栏后，断开期间漏掉的付款无法找回；保持监听在线是第一道防线。
3. **补捞路径的同金额合并更严格。** 同来源、同金额、时间相差 ±15 秒且前一条已确认或已忽略时，后一条通知在补捞时会被合并。两笔真实同金额支付恰好落在该窗口且前一笔已被处理的概率很低，但存在。
4. **关键词规则不是语义理解。** 包含支付关键词的聊天或营销文案可能进入待记账队列，但不会自动入账，用户可确认或忽略。
5. **通知文本载体限制。** 仅存在于自定义 `RemoteViews` 布局中的文字无法通过公开 Notification API 读取；此类通知可能无可解析文本。用户可开启通知诊断查看 `fieldSources` 与 `extrasKeys`。
6. **常驻通知与耗电。** 后台常驻保护会留下一条静音常驻通知并使进程保持存活；功耗很低但非零。用户可随时关闭，关闭后回到「需打开应用才能捕获」的旧行为。
7. **厂商设置页跳转为尽力而为。** HyperOS / MIUI 的自启动、省电策略页面没有公开标准入口，应用按已知的隐式 action 尝试打开，失败时回退到应用信息页。
8. **通知原文未加密保存。** 原始通知文本保存在应用私有的未加密 SQLite 中，确认或忽略后不自动清理。诊断记录启用时也会保存最近通知文本，用户可手动清空。Root、调试授权或设备取证工具可能读取应用私有数据。
9. **无备份能力。** 应用不提供云备份、跨设备同步或导出，卸载 / 清除应用数据将删除账本。
10. **金额格式有限。** 不支持 `¥35.5万`、`RMB 35.50` 等写法；无「元」后缀且无关键词附近小数时，不会依据关键词猜测整数金额。
11. **本次验证使用支付宝夹具。** 受测试实例已装真实微信的限制，微信包名的通知未在本次模拟器验证中触发；两者在代码中走同一条处理链路，且该链路在 1.0.1 阶段已用微信夹具验证。

## 6. 目标设备验证清单（HyperOS / MIUI 重点）

以下项目应在最终目标设备上由测试者复核；本次模拟器验证不替代这些结果。

| 验证项 | 检查内容 |
|---|---|
| 安装与升级 | 在已装 1.0.1 的设备上直接覆盖安装（不卸载）；账本、待记账队列、分区 / 条目完整 |
| 系统设置 | 自启动管理允许 LedgerLite；省电策略设为「无限制」；权限页两个「去设置」按钮能打开对应页面 |
| 守护状态 | 权限页显示「守护运行中」「监听已连接」；通知栏有静音的「自动记账保护中」 |
| 真实支付（应用在后台） | 锁屏或桌面状态下用微信 / 支付宝付款，数秒内出现「有新的待记账条目」，金额正确 |
| 真实支付（应用被划掉） | 在最近任务中划掉 LedgerLite 后付款；确认守护是否自动恢复、通知是否入队 |
| 监听离线后的补捞 | 若未及时入队：打开通知诊断，重新开关通知使用权，观察 `QUEUED_BY_CATCH_UP`；再次开关不应重复入队 |
| 重启 | 重启设备后不打开应用，确认守护通知已出现、付款可被捕获；若通知使用权被关闭，应收到普通提醒 |
| 首页周期 | 今日 / 本周 / 本月金额与统计页对应区间一致；周一零点后本周范围更新 |
| 最近流水分组 | 跨日、跨月、跨年的流水分别归入正确的日期与年份分组 |
| 其他通知场景 | 无关键词聊天、营销通知、退款 / 收入类文案、重复通知、连续同金额消费 |
| 视觉与布局 | 浅色模式、大字体、不同屏幕密度；核对分段按钮、日期分隔与记账面板 |

## 7. 证据文件

- 单元测试结果：`app/build/test-results/testDebugUnitTest/TEST-*.xml`（50 项）
- Android 仪器测试结果：`app/build/outputs/androidTest-results/connected/debug/`（14 项）
- 正式版截图（MuMu，Android 12 / API 32，深色模式）：
  - `docs/screenshots/release-1.1.0-01-home-today.png` — 首页默认「今日」与周期切换
  - `docs/screenshots/release-1.1.0-02-home-week.png` — 「本周」¥101.40 / 6 笔与日期范围
  - `docs/screenshots/release-1.1.0-03-recent-date-groups.png` — 最近流水 `2026年 → 12.26 今天 / 12.25 昨天` 分组
  - `docs/screenshots/release-1.1.0-04-pending-captured-in-background.png` — 后台捕获后的待记账队列
  - `docs/screenshots/release-1.1.0-05-shade-background-alert.png` — 通知栏中的「有新的待记账条目」与「自动记账保护中」
  - `docs/screenshots/release-1.1.0-06-guard-card.png` — 权限页「后台常驻保护」卡片
- 1.0.1 / 1.0.0 阶段的截图保留在 `docs/screenshots/`（`release-1.0.1-*`、`release-1.0.0-*`、`android12-*`、`01-*` 至 `24-*`）。
- 校验和：`dist/SHA256SUMS.txt`
- Room schema v1：`app/schemas/com.ledgerlite.app.data.db.AppDatabase/1.json`（1.1.0 未修改 schema）
- 演示数据摘要：`docs/seed_summary.json`
