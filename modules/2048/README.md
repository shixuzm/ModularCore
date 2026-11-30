# ModularCore 2048 插件模块

2048 是 ModularCore 的进程内插件示例，必须由宿主导入 `.mcpkg` 后运行，不是可独立安装/启动的 Android 应用。

## 插件能力
- 4×4 棋盘，滑动合并相同数字
- 分数、最高分、新游戏
- 实现 Host API 2 的 `IModule` 插件生命周期与 UI 接口
- 宿主通过 DexClassLoader 加载插件 APK，并在 ModularCore 页面内显示

## 构建
GitHub Actions 工作流 **Build 2048 Test Module** 输出 `ModularCore-2048-MCPKG` artifact，其中只有 `2048-v1.0.0.mcpkg`。导入宿主后不会调用 Android 系统安装器，也不会产生独立桌面图标。

包内恰好三个根目录文件：`module.json`、`module.apk`、`checksums.sha256`。APK 与宿主必须使用相同签名证书。Host API 版本为 2。
