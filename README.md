# 订阅管家（Subscription Manager）

Android 期末项目：本地订阅管理应用。Java + XML + SQLite + AlarmManager + Notification；核心数据全部保存在本地，无账号系统、无第三方支付接入；仅“实时汇率换算”需要联网获取公开汇率（离线时自动使用本地缓存或内置参考汇率）。

## 课程要求对照

| 要求 | 本项目情况 |
| --- | --- |
| 主题健康 | 生活实用工具类：帮助用户记录订阅、关注月均支出与预算、避免遗忘续费与重复订阅，倡导理性消费；无广告、无内购、无不良内容 |
| 功能完整、正常安装运行 | 订阅增删改查、周期计算、预算预警、两阶段提醒与归档、历史记录、统计图表、实时汇率、订阅日历、支出变化分析、异常提醒均已实现；APK 在模拟器实测安装运行通过 |
| 独立完成、诚信学习 | 源码、布局、矢量图标与自绘图表均为原创；知识点参考官方文档；引用组件与数据源在 [开源组件与引用说明.md](开源组件与引用说明.md) 中逐项列明 |
| 使用独立、可公开访问的仓库 | https://github.com/Shyboy2331/SubscriptionManager （public，分支 `main`） |
| 保存提交记录与提交日志 | 仓库按模块保留 2026-12-16 起的提交记录，提交时间与明细见 [开发日志.md](开发日志.md) 及 GitHub `Commits` 页面 |
| 截止时间 | 2026-12-21 完成提交，早于 2026-12-27 截止日期 |

## 功能概览

- **订阅管理**：添加 / 编辑 / 查看 / 删除订阅（名称、档位、价格、周期、开始日期、分类、备注），删除前二次确认。
- **周期与费用计算**：支持月付、季付、半年付、年付、自定义天数；自动计算到期日期、月均费用、年度预计费用；正确处理月底钳制与闰年（1/31 → 2/28/29 → 3/31 不漂移）。
- **费用分析与预算预警**：月均总支出、年度预计支出、预算使用进度、分类占比饼图、单项费用排行；超出预算时预警；归档记录不参与统计。
- **两阶段到期提醒**：
  1. 到期前 3 天 09:00 第一次通知（继续续费 / 不再续费）
  2. 到期当天 09:00 第二次通知，仅针对待归档订阅（确认结束 / 继续保留）
  3. 到期次日 00:05 自动归档未响应的待归档订阅
- **状态机**：`active`（有效）→ `pending_archive`（待归档）→ `archived`（已归档）。续费 / 继续保留会推进一个完整周期；待归档在归档前仍计入当前支出。
- **历史记录**：归档记录保留名称、档位、价格、起止日期、周期与最终状态；支持按名称搜索、按分类筛选；再次订阅同一软件会新建记录，不覆盖历史。
- **订阅日历**（底部导航“日历”）：
  - 月历标记每笔当前订阅（有效 + 待归档）的到期日，支持上月 / 下月 / 回到今天；
  - 圆点颜色区分状态：蓝紫色 = 有效订阅，橙色 = 待归档订阅（同一天多笔最多显示 3 个圆点）；
  - 点击日期在下方展示当天预计扣费项目、档位、周期、官方定价、换算金额与状态，并给出合计；点击项目可进入订阅详情。
- **订阅支出变化分析**（费用分析页）：
  - 对比本月与上月的订阅月均支出，显示增减金额与涨跌百分比（上月无支出时单独提示）；
  - 展示本月新增订阅（开始日期在本月）与本月已归档订阅（归档时间在本月）的明细和月均影响；
  - 对“其他变动”（上月已归档、价格/周期调整等）做兜底拆解，保证 差额 = 新增 - 归档 + 其他 可对账。
- **订阅异常提醒**（首页卡片）：
  - 多笔有效订阅集中在短时间内到期：7 天滚动窗口内达到 3 笔有效订阅即提醒，列出日期区间、名称与预计扣费合计；
  - 新增订阅导致/加重预算超额：设置预算且当前月均支出超预算，同时本月存在新增订阅时提醒，区分“新订阅直接导致超额”和“超额后进一步推高”；
  - 同一软件多条有效订阅：按名称归一化（忽略大小写、空白）分组，≥2 条有效订阅时提示检查是否重复订阅或同时开通多个档位；
  - 无异常时显示“未发现订阅异常，当前订阅状态正常”。
- **多币种与实时汇率**：
  - 启动时识别系统语言/地区得到默认显示货币（中文 → CNY，en-US → USD，en-GB → GBP，ja → JPY，ko → KRW，欧洲语言 → EUR 等），无需手动配置即可直接显示；
  - 每条订阅保存“官方定价货币”（`price + currency`，如 ChatGPT Plus `$20 USD`、B站大会员 `¥25 CNY`），统计时先按实时汇率换算为显示货币再计算月均、年度、预算、排行和历史支出；
  - 设置页可手动切换显示货币（CNY/USD/EUR/GBP/JPY/HKD/KRW/SGD/AUD/CAD）或恢复“跟随系统语言”；支持点击“刷新实时汇率”，显示最近更新时间与汇率来源；
  - 汇率依次尝试 open.er-api.com、jsdelivr currency-api、frankfurter.app 三个公开接口，成功后缓存到 SharedPreferences（6 小时自动过期）；无网络且无缓存时退回内置参考汇率并明确标注“尚未成功联网更新”；
  - 预算以 CNY 为基准存储，切换显示货币时预算与输入值按汇率自动换算；通知栏提醒中的预计扣费也使用当前显示货币。
- **启动检查与重启恢复**：应用启动、设备重启后自动归档逾期待归档记录、推进已过期的有效订阅并恢复所有提醒任务。
- **幂等保护**：通知操作携带生成时的到期日期（`expectedEndDate`），重复点击不会重复推进周期。

> 归档仅代表本应用停止管理这条订阅记录，不代表已取消第三方平台的自动续费，应用内已明确提示用户自行关闭。

## 工程结构

```
SubscriptionManager/
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── gradle/libs.versions.toml        # AGP 9.3.3 + AndroidX 依赖
├── SubscriptionManager-debug.apk    # 已打包的 Debug APK
└── app/src/main/
    ├── AndroidManifest.xml
    ├── java/com/example/subscriptionmanager/
    │   ├── model/Subscription.java              # 订阅实体与状态/周期常量
    │   ├── data/SubscriptionDatabaseHelper.java # SQLite 建表
    │   ├── data/SubscriptionDao.java            # subscriptions 表 CRUD
    │   ├── data/SettingsDao.java                # settings 表（月预算）
    │   ├── util/DateUtils.java                  # yyyy-MM-dd 日期工具
    │   ├── util/SubscriptionCalculator.java     # 周期推进 / 费用换算 / 历史支出
    │   ├── util/CurrencyManager.java            # 货币识别、实时汇率、换算与格式化
    │   ├── util/FormatUtils.java                # 金额/百分比格式化
    │   ├── manager/SubscriptionManager.java     # 生命周期：新增、续费、待归档、归档、启动检查
    │   ├── manager/BudgetManager.java           # 预算与统计
    │   ├── manager/SpendingChangeAnalyzer.java  # 本月 vs 上月支出变化与拆解
    │   ├── manager/AnomalyDetector.java         # 集中到期 / 预算超额 / 重复有效订阅检测
    │   ├── manager/ReminderManager.java         # AlarmManager + Notification
    │   ├── manager/ReminderReceiver.java        # 闹钟触发通知
    │   ├── manager/ReminderActionReceiver.java  # 通知按钮操作
    │   ├── manager/BootReceiver.java            # 重启后恢复
    │   └── ui/
    │       ├── MainActivity.java                # 底部导航 + 权限申请 + 启动检查
    │       ├── HomeFragment.java                # 首页
    │       ├── SubscriptionsFragment.java       # 订阅管理
    │       ├── CalendarFragment.java            # 订阅日历（月历 + 当天扣费明细）
    │       ├── AnalysisFragment.java            # 费用分析（含支出变化）
    │       ├── HistoryFragment.java             # 历史记录
    │       ├── AddEditSubscriptionActivity.java # 添加/编辑表单
    │       ├── SubscriptionDetailActivity.java  # 详情与操作
    │       ├── SettingsActivity.java            # 预算与货币设置
    │       ├── SubscriptionAdapter.java         # 列表适配器
    │       └── widget/PieChartView.java, BarChartView.java  # 自绘图表
    └── res/  (layout / drawable / values / menu / color)
```

## 数据库

`subscription_manager.db` 版本 2（v1 升级时自动 `ALTER TABLE` 增加 `currency`，历史记录默认 `CNY`）：

- `subscriptions(id, name, plan, price, currency, cycle_type, cycle_value, start_date, end_date, category, status, remind_count, archive_date, archived_at, note)`
- `settings(id, monthly_budget)`，默认 `(1, 0)`，预算 0 表示未设置。

## 构建

```bash
# 在工程根目录（需 JDK 17+，Android SDK Platform 37 / Build-Tools 36.0.0）
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

也可直接用 Android Studio 打开本目录（已加入最近项目/受信任路径）。

## 计算与提醒规则说明

- 自然月周期使用 `LocalDate.plusMonths` 并将日期钳制到目标月份最后一天；续费推进以 `start_date` 的“日”为锚点，避免月底日期漂移。
- 自定义周期：`cycle_value` 表示天数；月均费用 = 价格 ÷ 天数 × 30.4375（365.25 / 12）。
- 历史累计支出：按归档记录的起止日期与周期估算经历周期数 × 每周期价格，再换算为当前显示货币。
- 汇率换算：以 CNY 为基准（`rates[X]` 表示 1 CNY = X），`金额(显示货币) = 金额(原货币) ÷ rates[原货币] × rates[显示货币]`；月度预算内部按基准 CNY 存储，切换显示货币只是展示换算。
- 提醒时间：第一次 `end_date - 3 天 09:00`；第二次 `end_date 09:00`；自动归档 `end_date + 1 天 00:05`。若目标时间已过但仍在有效窗口内，则在约 5 秒后立即触发。
- 无精确闹钟权限（`canScheduleExactAlarms()` 为 false）时自动退化为 `setAndAllowWhileIdle` 非精确提醒。
- 应用启动时：待归档且 `end_date` 早于今天 → 归档；有效订阅 `end_date` 早于今天 → 视为自动续费推进到未来；随后重排所有提醒。
- 支出变化口径：本月支出 = 当前有效 + 待归档订阅的月均合计；上月支出 = 上月内曾生效的订阅月均合计（`start_date <= 上月最后一天`，且未归档或归档日期不早于上月 1 日）；归档时间优先取 `archived_at` 的日期部分，其次 `archive_date`，最后 `end_date`。
- 异常提醒口径：集中到期仅统计有效（`active`）订阅，按到期日排序后用 7 天滚动窗口（含首尾）分组，组内 ≥3 笔输出一条提醒；新增订阅按 `start_date` 落在当前自然月判断；重复有效订阅仅统计 `active` 记录，名称去除空白并转小写后相同即归为同一软件。

## 已验证

- `./gradlew assembleDebug --offline` 离线构建成功，APK 约 6.8 MB（v1.2 / versionCode 3）。
- 周期与费用计算独立断言 16 项全部通过（月底、闰年、锚点续费、各周期月均、历史周期计数）。
- Android 15（API 35）模拟器完成全功能交互回归与多币种测试：5 条订阅（B站包月 ¥25 / 包年 ¥148、ChatGPT Plus $20 / Pro $200、NovelAI Standard $10 已归档），系统语言 zh-Hans-US 自动识别为 CNY，首页月均 ¥1512.94、年度 ¥18155.31、预算 ¥1000 超额预警；手动切换 USD 后显示 $225.57 / $2706.79 / 预算 $149.09，分类占比、排行、历史支出、详情与通知全部同步换算；模拟 en-US 应用语言时自动识别为 USD，恢复 zh-Hans-US 后自动回到 CNY；联网刷新汇率成功（时间戳更新），数据库 v1→v2 升级无数据丢失；无崩溃日志。详见 `test/测试报告-汇率功能-2026-12-16.md`。
- v1.2 新增订阅日历、订阅支出变化分析、订阅异常提醒并完成实机回归：基线 5 条数据下首页异常提醒显示 3 项（新增订阅预算超额、ChatGPT 与 B站大会员重复有效订阅）；费用分析显示 12 月 ¥1512.94 vs 11 月 ¥1542.68（↓1.9%）、本月新增 2 笔 +¥37.33、其他变动 -¥67.07；日历 12 月 18/19 日有到期圆点、选中日展示明细。临时场景（Pro 待归档 + 同日 Plus 有效 + 新增两条 12-20/12-22 到期 + NovelAI 改本月归档）验证橙色/蓝紫双圆点、待归档标签、7 天内 3 笔集中到期提醒、本月已归档明细 -¥67.07，随后已恢复基线数据。详见 `test/测试报告-日历-支出变化-异常提醒-2026-12-16.md`。

## 文档与引用

- [开发日志.md](开发日志.md)：项目创建时间、迭代过程、Git 提交明细。
- [开源组件与引用说明.md](开源组件与引用说明.md)：使用的开源组件、公开汇率数据接口、许可证与参考的官方知识点文档，逐项说明来源；除其中列明项外无第三方源码/素材。
- `test/`：测试报告与验证截图。

## 仓库与构建产物

- GitHub：https://github.com/Shyboy2331/SubscriptionManager （public）
- 可直接安装的 APK：`SubscriptionManager-v1.2-debug.apk`（与 `SubscriptionManager-debug.apk` 相同，debug 签名）。
