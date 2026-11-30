# ModularCore 2048 测试模块

这是 ModularCore 的独立外部模块示例：2048 数字合并小游戏。此分支只服务于 `dev.modularcore.module.game2048`，不修改宿主核心分支。

## 功能
- 4×4 棋盘，滑动合并相同数字
- 分数与最高分（当前进程内）
- 新游戏、胜利/无可移动步数提示
- 独立 Android APK，可单独启动
- 声明 ModularCore 模块身份及 Host API 1
- GitHub Actions 构建并发布单个 `.mcpkg` 模块包，不生成额外的 ZIP 分发包

## 构建
在 GitHub Actions 运行 **Build 2048 Test Module**。成功后下载 `ModularCore-2048-MCPKG` artifact，其中只有 `2048-v1.0.0.mcpkg`。该文件可直接通过 ModularCore 宿主的模块导入功能导入。

`.mcpkg` 内部使用 ZIP 容器格式，但扩展名固定为 `.mcpkg`；包内必须恰好包含三个根目录文件：
- `module.json`
- `module.apk`
- `checksums.sha256`

## 当前接入限制（重要）
此模块是用于验证模块分发链路的测试样例，不代表宿主已经具备跨进程 UI 承载能力。宿主已取消固定 APK SHA-256 白名单：SHA-256 只用于文件完整性核对；宿主会在安装前读取 APK 的真实包名、Manifest 模块身份、版本、Host API 和签名证书，并要求 APK 签名证书与宿主自身证书一致。安装后，注册器还会再次检查宿主与模块签名一致性。

模块工作流要求从 Repository Secrets 读取统一签名 keystore：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`。缺少任意一项都会让构建失败，避免生成无法通过宿主同签名验证的 APK。不得通过伪造 SHA-256 或放宽签名验证来绕过这一要求。

## 身份信息
- Module ID / applicationId: `dev.modularcore.module.game2048`
- Version: `1.0.0`
- Display name: `2048 测试小游戏`
- Host API: `1`
