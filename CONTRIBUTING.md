# 贡献指南

欢迎提交问题反馈、文档改进与代码贡献。

## 开发环境

使用 Android Studio 与 Gradle Wrapper 构建,工程为单模块 `:app`,SDK 路径由本地 `android/local.properties` 提供。

## 构建与验证

以下命令在 `android/` 目录执行:

```cmd
gradlew.bat assembleDebug
gradlew.bat testDebugUnitTest
gradlew.bat lint
```

## 发布签名

构建 release 产物前需要设置环境变量 `SCHEDULER_KEYSTORE_FILE`、`SCHEDULER_KEYSTORE_PASSWORD`、
`SCHEDULER_KEY_ALIAS`、`SCHEDULER_KEY_PASSWORD`。缺少任一变量时 release 构建会明确失败,避免产出无法升级的未签名包。

## 提交规范

保持改动聚焦,新增功能请补充单元测试,涉及导入导出或存储格式时请同步回归测试。
