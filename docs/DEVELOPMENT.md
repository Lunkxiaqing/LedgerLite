# LedgerLite 开发与测试说明

本文档说明开发环境、自动化测试、通知夹具与截图数据工具。正式版安装与验签见 [RELEASE.md](RELEASE.md)，测试结果见 [TEST_REPORT.md](TEST_REPORT.md)。

## 1. 环境要求

- JDK 17 及以上；
- Android SDK Platform 35、Build-Tools 35.0.0；
- Gradle Wrapper 8.10.2；
- 运行仪器测试需要已连接的 Android 设备或模拟器（Android 8.0 及以上；1.1.0 的验证使用 MuMu 模拟器 Android 12 / API 32，1.0.x 阶段另用过 Android 12 / API 32 与 Android 17 / API 37 的 AVD）。

本机 SDK 路径通过 `ANDROID_HOME` 环境变量或未纳入版本控制的 `local.properties` 提供。`local.properties` 不应提交到仓库。

### 1.1 Windows：Gradle 用户目录含非 ASCII 字符时测试进程无法启动

Gradle 把测试工作进程的 classpath 写进一个 UTF-8 编码的 `@argfile`（位于 `GRADLE_USER_HOME/.tmp/gradle-worker-classpath*.txt`），而 JDK 启动器按系统 ANSI 代码页解码 argfile。中文 Windows 上用户目录形如 `C:\Users\<中文名>` 时，路径会被错误解码，`testDebugUnitTest` 报：

```text
java.lang.ClassNotFoundException: worker.org.gradle.process.internal.worker.GradleWorkerMain
Could not write standard input to Gradle Test Executor
```

这与 JDK 版本无关（17 / 21 / 25 均复现），`chcp 65001` 也无效。绕过办法是让 Gradle 通过一个纯 ASCII 路径访问同一份缓存，例如建一个目录联接后以其作为 `GRADLE_USER_HOME`：

```bat
mklink /J D:\Temp\gradle-home-ascii C:\Users\<中文名>\.gradle
set GRADLE_USER_HOME=D:\Temp\gradle-home-ascii
```

移除联接时使用 `rmdir D:\Temp\gradle-home-ascii`（只删除联接本身）；不要对其执行递归删除，否则会删掉真实的 Gradle 缓存。

## 2. 构建与自动化测试

```bash
# JVM 单元测试（56 项）
./gradlew :app:testDebugUnitTest

# debug / release 构建
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease

# 连接设备 / 模拟器后的仪器测试（21 项，含 Room 迁移测试）
./gradlew :app:connectedDebugAndroidTest
```

Windows PowerShell 中使用 `.\gradlew.bat`。release 构建需要从安全备份恢复 `keystore/ledgerlite-release.jks` 与 `keystore.properties`；这两个文件被 `.gitignore` 排除，不能提交到仓库。

### 2.0 Room schema 与迁移测试

- `app/schemas/com.ledgerlite.app.data.db.AppDatabase/<version>.json` 是每次修改实体后由 Room 导出的 schema，必须提交。
- 该目录同时被挂为 `androidTest` 的 assets（见 `app/build.gradle.kts` 的 `sourceSets`），`MigrationTest` 用 `MigrationTestHelper` 按旧版本 JSON 建库、灌入数据、执行 `AppDatabase.ALL_MIGRATIONS`，再由 Room 按当前 schema 校验。
- 新增数据库版本时的步骤：递增 `@Database(version)` → 编译生成新的 JSON → 在 `AppDatabase` 中编写非破坏性 `Migration` 并加入 `ALL_MIGRATIONS` → 在 `MigrationTest` 中补充从各旧版本升级的用例。生产构建不得使用 `fallbackToDestructiveMigration()`。

### 2.1 在 MuMu 模拟器上运行

```bash
adb connect 127.0.0.1:16384      # MuMu 12 第一个实例的默认 adb 端口
adb devices -l                   # 同一台设备可能同时以 emulator-5554 与 127.0.0.1:16384 出现
adb disconnect 127.0.0.1:16384   # 只保留一个通道，否则 Gradle 会在"两台设备"上各跑一遍并互相干扰
```

实例列表与端口可用 MuMu 安装目录下的 `nx_main/MuMuManager.exe info -v all` 查看。正式版与调试版使用同一 `applicationId` 但签名不同，二者不能同时安装；`connectedDebugAndroidTest` 会安装调试版，运行前需先卸载正式版。

## 3. 通知测试夹具

`fixture/` 是独立测试模块，不进入正式 APK，也不由 `settings.gradle.kts` 以外的正式构建流程分发。它通过三个 product flavor 提供与真实来源相同的 `applicationId`，用于在干净测试环境中构造通知：

| flavor | applicationId | 来源 |
|---|---|---|
| `wechat` | `com.tencent.mm` | 微信 |
| `alipay` | `com.eg.android.AlipayGphone` | 支付宝 |
| `other` | `com.ledgerlite.fixture.other` | 非监听来源，用于负向验证 |

构建命令：

```bash
./gradlew :fixture:assembleWechatDebug
./gradlew :fixture:assembleAlipayDebug
./gradlew :fixture:assembleOtherDebug
```

产物位于 `fixture/build/outputs/apk/<flavor>/debug/fixture-<flavor>-debug.apk`。仓库的 `dist/fixtures/` 中提供了对应预构建 APK。

> **安全警告**：夹具 APK 使用真实来源包名与调试签名。只能在未安装真实微信 / 支付宝的干净测试设备或模拟器上安装；不要安装到装有真实应用或用于日常使用的个人设备上。

### 3.1 发送通知

安装对应 flavor 的夹具后，用 `am start` 触发 `com.ledgerlite.fixture.FixtureActivity`：

```bash
adb shell "am start -n com.tencent.mm/com.ledgerlite.fixture.FixtureActivity \
  --es title '微信支付' --es text '已支付 4.00元' --es style bigtext --es tag case-1 --ei id 9401"
```

参数：

| 参数 | 默认值 | 说明 |
|---|---|---|
| `title` | `微信支付` | 通知标题 |
| `text` | `已支付¥35.50` | 通知正文 |
| `style` | `bigtext` | `bigtext`：BigTextStyle；`messaging`：MessagingStyle（标题 + 消息文本）；`summary`：`setGroupSummary(true)` 的分组通知；其他值等同于 `bigtext` |
| `tag` | `ledgerlite-fixture` | 通知 tag；不同 tag / id 用于构造独立通知 |
| `id` | `9001` | 通知 id |

注意：含空格参数必须用单引号包裹，且需要确保整条 `am start` 命令作为一个参数传给设备 shell，否则含有空格的值会被错误拆分。在 Git Bash 中，含中文的文案还可能被 adb 按本地代码页重新编码；稳妥的做法是把标题 / 正文写成 UTF-8 文件推到设备上再读取：

```bash
adb push title.txt /sdcard/title.txt && adb push text.txt /sdcard/text.txt
adb shell 'am start -n com.eg.android.AlipayGphone/com.ledgerlite.fixture.FixtureActivity \
  --es title "$(cat /sdcard/title.txt)" --es text "$(cat /sdcard/text.txt)" --es tag case-1 --ei id 9401'
```

测试「应用在后台时能否捕获」时，先按 HOME 再触发夹具：夹具 Activity 会短暂出现在前台然后自动关闭，LedgerLite 全程保持在后台。测试「监听断开期间漏掉的付款能否补捞」可用 `adb shell cmd notification disallow_listener / allow_listener <监听组件>` 模拟解绑与重连；测试「进程被结束后能否恢复」可用 `adb shell am crash com.ledgerlite.app`。

若测试设备已安装真实微信或支付宝，同包名的夹具无法安装（签名冲突），此时改用另一个来源的夹具即可——两条来源在代码中走同一条处理链路。

在 Android 13 及以上，若夹具没有发通知权限，需要先授予 `POST_NOTIFICATIONS`；Android 12 及以下不需要该运行时权限。App 的通知监听需要在系统的通知使用权列表中开启，也可用 `adb shell cmd notification allow_listener com.ledgerlite.app/com.ledgerlite.app.service.PaymentNotificationListener` 直接授予。

## 4. 演示数据种子工具

`tools/seed_demo_data.py` 是测试 / 截图辅助工具，不参与 Android 构建，也不随 APK 分发。它通过 adb 拉取已经创建的 debug 数据库，替换账本相关表后推回，因此 Room schema 身份哈希保持一致。

前提条件：

- 设备上已安装 debug 包，并已至少启动过一次，数据库已经创建；
- 可使用 `adb` 访问设备；
- 仅用于测试设备，不得对日常使用设备或正式版用户数据运行。

用法：

```bash
python tools/seed_demo_data.py
ADB=/path/to/adb LEDGER_PACKAGE=com.ledgerlite.app python tools/seed_demo_data.py
```

可选环境变量：`ADB`（adb 路径，默认 `adb`）、`LEDGER_PACKAGE`（默认 `com.ledgerlite.app`）、`LEDGER_TZ`（默认 `Asia/Shanghai`）。工具会输出生成的数据摘要；仓库中的 `docs/seed_summary.json` 为该摘要的一份记录。

脚本的插入语句按列名显式列出 `transactions` 的全部列。修改实体后（例如 1.2.0 新增的 `isArchived`）需要同步更新这里：新建的数据库里 Room 不会为列生成默认值，漏掉新列会触发非空约束。

## 5. 截图与证据命名

- `release-1.2.0-*`：1.2.0 发布验证截图（MuMu 模拟器，Android 12 / API 32）；
- `release-1.1.0-*`：1.1.0 发布验证截图（MuMu 模拟器，Android 12 / API 32）；
- `release-1.0.1-*`：1.0.1 发布验证截图；
- `release-1.0.0-*`：1.0.0 发布验证截图；
- `android12-*`：Android 12 / API 32 基线验证截图；
- `01-*` 至 `24-*`：Android 17 / API 37 基线界面与流程截图。

截图仅作为验证记录，不包含设备标识等硬件信息。测试结果摘要见 [TEST_REPORT.md](TEST_REPORT.md)。
