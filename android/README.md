# scheduler 源码

Android 原生工程,单模块 `:app`,应用包名 `io.github.julardepick.scheduler`。构建系统为 Gradle Kotlin DSL,界面采用 Jetpack Compose 与自定义设计令牌,四标签为今日、课表、日程、设置;支持多课表、日期级调课停课、文本分享与口令、CSV 模板导入、三种桌面组件与课前提醒,数据以单文件明文 JSON 持久化。

## 目录结构

```text
android/
├── .gitignore                  # 工程级忽略规则
├── README.md                   # 本文件
├── build.gradle.kts            # 根构建脚本
├── gradle.properties           # Gradle 运行参数
├── gradlew                     # Gradle Wrapper 启动脚本
├── gradlew.bat                 # Gradle Wrapper 启动脚本(Windows)
├── settings.gradle.kts         # 仓库、模块与插件声明
├── app/
│   ├── .gitignore
│   ├── build.gradle.kts        # 应用模块配置
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/io/github/julardepick/scheduler/
│       │   │   ├── MainActivity.kt          # 入口 Activity
│       │   │   ├── SchedulerApplication.kt  # 应用入口与依赖容器
│       │   │   ├── data/                    # 模型、存储、格式、分享、导入导出与仓库
│       │   │   ├── di/                      # 依赖装配
│       │   │   ├── domain/                  # 周次换算、课表查询、按日取数、调课校验、取时、提醒计划与配色分配
│       │   │   ├── reminder/                # 课前提醒的闹钟调度与通知接收
│       │   │   ├── ui/                      # 界面与组件
│       │   │   └── widget/                  # 三种桌面组件与统一刷新入口
│       │   ├── keepRules/                   # R8 保留规则
│       │   └── res/                         # 图标、字符串、颜色、主题与语言配置
│       ├── test/                            # 单元测试与测试资源
│       └── androidTest/                     # 仪器测试
└── gradle/
    ├── gradle-daemon-jvm.properties
    ├── libs.versions.toml      # 版本目录
    └── wrapper/                # Gradle Wrapper 文件
```

`data/` 与 `ui/` 的分包如下:

```text
data/
├── export/       # 私有格式的信封组装与命名
├── import/       # 导入编排: 识别、预览、应用与撤销
├── model/        # 课表、课程、课次、日程、调课停课、周次集合与诊断
├── portable/     # 私有格式编解码、行压缩渲染与校验
├── repository/   # 唯一写入口与状态流
├── share/        # 文本分享摘要、口令编解码与诊断码
├── store/        # 文件布局、原子写、备份轮转与损坏回退
└── transcode/    # 可插拔转码组件与注册表,按格式分包
    ├── privateformat/ # 私有 JSON,导入与导出,默认格式
    ├── ics/           # ICS 日历,导入与导出
    ├── wakeup/        # WakeUp 备份,仅导入
    ├── csv/           # CSV 模板,仅导入
    └── passphrase/    # 文本口令,仅导入

ui/
├── agenda/       # 日程周历条、按日分组与编辑
├── components/   # 自绘控件、页面标题、浮层提示与二次确认
├── course/       # 课程编辑页、课次编辑页与共用字段
├── icons/        # 自绘矢量图标 AppIcons
├── importing/    # 导入选择、预览与结果
├── manage/       # 课程管理列表
├── settings/     # 设置首页与二级页: 课表、学期与节次、外观、提醒、数据与备份、关于
├── share/        # 文本分享与口令页
├── theme/        # 语义色、课程色、字体阶梯、尺寸令牌与主题装配
├── timetable/    # 课表网格、课程块、周次选择与课程详情
└── today/        # 今日页统一时间线
```

## 模块划分

- `app`: 唯一的应用模块。`MainActivity` 承载 Compose 界面;`data` 以 `SchedulerRepository` 作为唯一数据入口;`domain` 提供周次换算、课表查询、按日取数、调课停课校验、取时、提醒计划与配色分配;`reminder` 负责提醒调度与通知深链;`ui` 按功能分包,共用组件集中于 `ui/components`,自绘图标集中于 `ui/icons`,尺寸令牌集中于 `ui/theme`;四标签为今日、课表、日程、设置,课程管理、编辑、导入、文本分享与设置二级页均为全屏路由,路由栈编码后存入 `rememberSaveable`;宽屏使用左侧导航栏,窄屏使用悬浮底部导航;品牌主题采用暖橙主色,动态取色默认关闭。

## 数据模型与存储

- 三层结构: 课表 → 课程 → 课次,支持多张课表并维护活动课表。课程承载课名、别名、教师、备注与配色键,课次承载星期、节次、周次、地点与可选的覆盖字段;日程通过标识关联课程;界面偏好含深色模式、动态取色、周末显示、网格密度、提醒开关与提前分钟;数据结构版本 `schemaVersion` 为 1。
- 日期级调课停课: `SessionAdjustment` 按 `(sessionId, originalEpochDay)` 定位原课次日期,`AdjustmentKind` 为 `CANCEL` 或 `RESCHEDULE`;`AdjustmentResolver` 负责校验与冲突判定,`DayScheduleQuery` 合并正常课次、当日调整与调入课次,供今日页与桌面组件共用。
- 周次统一为集合语义,连续区间、单双周与跳周都是它的特例。
- 主文件位于应用内部存储,写入采用临时文件原子替换,备份保留最近 5 份,读取失败按备份回退。
- 新装默认使用品牌主题、关闭动态取色与周末显示,其余偏好取 `UserSettings` 默认值。

## 导入与导出

- 私有格式后缀 `.scheduler.json`,明文 JSON,信封与内容区分离,内容区与主文件同构;简单值单行,多成员集合逐行展开。
- 每种数据格式是一个独立转码组件: `transcode/privateformat`(私有 JSON,导入与导出,默认格式)、`transcode/ics`(ICS 日历,导入与导出)、`transcode/wakeup`(WakeUp 备份,仅导入)、`transcode/csv`(CSV 模板,仅导入)、`transcode/passphrase`(文本口令,仅导入)。
- CSV 模板支持逗号或制表符分隔,识别中英文列名别名、常见星期写法与“第1至2周”等周次表达,空列与默认值按模板约定补全。
- 文本口令以 `SCHEDULER1:` 开头,包含 8 位十六进制 CRC32 校验与 URL-safe Base64 无填充的 deflate 压缩 JSON,只携带课表、课程与课次,限制口令长度与解压后大小;文本分享页提供当前或全部课表摘要、系统分享、复制口令,以及粘贴口令后的预览、应用与撤销。
- `transcode/CodecRegistry` 是唯一装配点,注册顺序即识别顺序;新增或移除格式只改对应包与注册表装配处,导入编排与界面不含格式分支。
- 导入由注册表识别来源,再由命中的组件解析为统一草稿;导入入口位于数据与备份页以及空态次要动作;冲突策略为合并、覆盖与替换,应用后提供一次撤销。
- 导出先选范围再选格式,文件名与 MIME 由所选组件给出;多课表时可导出当前课表或全部课表;导出入口集中在数据与备份页;ICS 导出的课次写为事件,周次为连续区间且步长为 1 或 2 时用 RRULE 表达,含跳周时逐周展开,日程同样写为事件,不写闹钟。

## 桌面组件

- `widget/` 以 Glance 实现三种桌面组件: `TodayWidget`(今日课程)、`NextClassWidget`(下一节课,响应式尺寸 110x40、240x100、240x170)与 `WeekOverviewWidget`(本周概览,响应式尺寸 240x100、240x170、240x290);共用视图与文案抽取在 `WidgetViews.kt`。
- 组件只读仓库快照,按日取数经 `DayScheduleQuery`,时间一律经 `ScheduleClock` 计算;下一节课向后续查找 29 天并区分进行中、即将开始、不在学期与无课等状态,本周概览按周逐日汇总课程数量。
- `WidgetRuntime.kt` 提供统一取数入口、组件点击深链与刷新入口;数据或外观变化后由 `AppContainer` 调用 `refreshAllWidgets`,只通知已放置的组件实例;系统日期、时间、时区、语言、应用升级与开机事件同样触发重算。
- 组件点击经 `AppDeepLink` 定位今日标签并携带课次与日期,或定位课表标签并携带周次。

## 课前提醒

- `domain/ReminderPlanner` 计算下一条未过期的课前提醒;`reminder/ReminderScheduler` 只保留一条闹钟,触发后由 `ReminderReceiver` 发通知并续排下一条。
- 通知的待处理意图与通知编号按课次与开始时刻生成,点击通知携带今日标签、课次标识与日期,打开应用后经深链定位到对应课程。
- 设置页提供提醒开关、5/10/15/30 分钟提前量与通知权限、精确闹钟授权入口;系统开机、时间、时区与权限变化会触发重排。

## 构建与运行

命令在 `android/` 目录下执行。

```cmd
# 构建调试包
gradlew.bat assembleDebug

# 构建并安装到已连接设备
gradlew.bat installDebug

# 单元测试
gradlew.bat testDebugUnitTest

# 静态检查
gradlew.bat lint
```

依赖版本统一在 `gradle/libs.versions.toml` 维护;SDK 与 JDK 的路径由开发环境提供,不入版本库。构建 release 产物前需设置 `SCHEDULER_KEYSTORE_FILE`、`SCHEDULER_KEYSTORE_PASSWORD`、`SCHEDULER_KEY_ALIAS`、`SCHEDULER_KEY_PASSWORD` 四个环境变量,缺少任一项时 release 构建会明确失败。
