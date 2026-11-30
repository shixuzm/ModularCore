# ModularCore IPC 通信测试模块

这是一个独立的外部 APK 测试模块，仅用于验证宿主与模块之间的 Messenger/Binder IPC，不包含业务功能。

## 模块身份
- Module ID / applicationId: `dev.modularcore.module.ipctest`
- Version: `1.0.0`
- Display name: `IPC 通信测试模块`
- Host API: `1`

## IPC 服务
- 服务类：`dev.modularcore.module.ipctest.IpcTestService`
- Action：`dev.modularcore.action.BIND_MODULE`
- 权限：`dev.modularcore.app.permission.BIND_MODULE`（宿主定义的 signature 级权限）
- 协议：HELLO/HELLO_RESPONSE、PING/PONG、ERROR

`module-app/src/main/java/dev/modularcore/api/` 下的三个 API 文件是宿主 `module-api` 当前版本的同步副本。协议升级时必须与宿主同步，避免两端消息编号或字段不一致。

## 构建与安装限制
GitHub Actions 会构建 APK 并打包成 `.mcpkg`。workflow 会优先使用 Repository Secrets：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`。若四项未全部配置，则回退到临时 Debug 签名；这类 APK 无法通过宿主的同签名验证。真实设备验收前，必须让宿主和本模块使用同一套发布 keystore。不得放宽签名检查。

安装后在 ModularCore 主页的模块卡片点击“通信测试”，宿主应完成身份握手及 Ping/Pong 往返，并显示成功提示。单独打开模块 Activity 不是 IPC 验收。
