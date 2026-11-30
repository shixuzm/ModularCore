# ModularCore

ModularCore 是一个面向 Android 的模块化宿主框架。当前仓库直接保存完整、可编辑的 Gradle 源码，不再使用 ZIP 源码快照作为项目入口。

## 源码目录

```text
project/
├── app/             # 宿主应用与通用模块管理界面
├── module-api/      # 模块公共 API
├── module-runtime/  # 模块生命周期运行时
├── build.gradle.kts
└── settings.gradle.kts
```

## 构建

项目通过 GitHub Actions 构建。构建入口为 `.github/workflows/build.yml`，实际 Gradle 项目目录为 `project/`。

## 开发原则

- 核心框架只提供通用模块管理、注册、通信、安全与 UI 承载能力。
- 具体业务功能必须作为独立模块安装，不直接内置到宿主核心。
- 外部 APK 的安装和卸载由 Android 系统处理并要求用户确认。
- `.mcpkg` 是运行时支持的模块分发格式；它不是源码项目压缩包，不应与 Gradle 源码混淆。
- 当前开发在 `phase4` 分支进行，验收前不合并到 `main`。

## 模块导入与安装要求

- 用户选择 `.mcpkg` 模块包后，宿主必须自动开始导入、结构检查与 SHA-256 校验。
- 校验通过后，宿主必须自动调用 Android 系统安装器，不要求用户再点击第二次“安装”按钮。
- 校验失败时必须停止安装并明确提示原因。
- Android 系统安装确认界面必须保留；普通应用不得绕过系统确认进行静默安装。
- 安装完成后，宿主应刷新模块列表并显示最新安装状态。
