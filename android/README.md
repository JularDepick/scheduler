# scheduler 源码

Android 原生工程,单模块 `:app`,应用包名 `io.github.julardepick.scheduler`。构建系统为 Gradle Kotlin DSL,界面采用 Jetpack Compose 与 Material3,数据以单文件 JSON 持久化。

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
│       │   │   ├── data/                    # 模型、存储与仓库
│       │   │   ├── di/                      # 依赖装配
│       │   │   ├── domain/                  # 周次换算与时间格式
│       │   │   └── ui/                      # 界面与组件
│       │   ├── keepRules/                   # R8 保留规则
│       │   └── res/                         # 图标、字符串、颜色、主题与备份规则
│       ├── test/                            # 单元测试
│       └── androidTest/                     # 仪器测试
└── gradle/
    ├── gradle-daemon-jvm.properties
    ├── libs.versions.toml      # 版本目录
    └── wrapper/                # Gradle Wrapper 文件
```

`ui/` 分包如下:

```text
ui/
├── AppMetadata.kt      # 作者与应用元信息常量
├── SchedulerApp.kt     # 底部导航与主框架
├── agenda/             # 日程列表与编辑
├── components/         # 飘窗提示、二次确认按钮、空状态、作者页脚
├── course/             # 课程编辑对话框
├── settings/           # 设置与节次时间编辑
├── theme/              # 主题、调色板与网格尺寸常量
└── timetable/          # 课程表网格与周次选择
```

## 模块划分

- `app`: 唯一的应用模块。`MainActivity` 承载 Compose 界面;`data` 以 `SchedulerRepository` 作为唯一数据入口;`domain` 提供周次换算与时间格式;`ui` 按功能分包,共用组件集中于 `ui/components`。

## 数据存储

学期设置、课程、日程与界面偏好由 `JsonFileStore` 序列化为单个 JSON 文件,存放于应用内部存储的 `files/scheduler-data.json`,写入采用临时文件改名,避免中断留下半截内容。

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

依赖版本统一在 `gradle/libs.versions.toml` 维护;SDK 与 JDK 的路径由开发环境提供,不入版本库。