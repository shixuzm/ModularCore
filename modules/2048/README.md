# ModularCore 2048 测试模块

这是 ModularCore 的独立外部模块示例：2048 数字合并小游戏。此分支只服务于 `dev.modularcore.module.game2048`，不修改宿主核心分支。

## 功能
- 4×4 棋盘，滑动合并相同数字
- 分数与最高分（当前进程内）
- 新游戏、胜利/无可移动步数提示
- 独立 Android APK，可单独启动
- 声明 ModularCore 模块身份及 Host API 1
- GitHub Actions 在 `modules/2048/` 目录构建模块，并只发布 `.mcpkg` artifact

## 构建
在 GitHub Actions 运行 **Build 2048 Test Module**。成功后下载 `modularcore-2048-mcpkg` artifact，其中只包含 `2048-v1.0.0.mcpkg`，无需在 APK 和安装包之间选择。

## 当前接入限制（重要）
此模块是用于验证模块分发链路的测试样例，不代表宿主已经具备跨进程 UI 承载能力。当前宿主的模块导入器仍将 APK SHA-256 固定为既有白名单值，因此新构建的 2048 APK **暂时不能通过宿主导入校验**。不得修改模块清单或 checksums 来伪造匹配值。

此外，宿主注册器要求模块与宿主 APK 使用同一签名证书。当前工作流使用临时 debug 签名，尚未配置统一发布 keystore，因此即使安装成功，也不会通过签名身份注册。待宿主信任策略迁移为证书指纹机制并配置统一签名密钥后，再进行端到端安装验收。

## 身份信息
- Module ID / applicationId: `dev.modularcore.module.game2048`
- Version: `1.0.0`
- Display name: `2048 测试小游戏`
- Host API: `1`
