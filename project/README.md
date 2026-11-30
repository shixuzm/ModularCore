# ModularCore — 核心框架开发说明

## 模块化边界

- `app`：宿主应用，提供模块导入、校验、管理和统一 UI 承载入口。
- `module-api`：宿主与插件共享的公共 API。
- `module-runtime`：插件 APK 的 DexClassLoader 加载器及模块生命周期管理。
- 所有业务功能必须作为独立插件包交付，不得直接内置到宿主核心。

## 插件运行模型（Host API 2）

插件以 APK 作为代码载体，但不会通过 Android PackageInstaller 安装为独立应用。宿主导入 `.mcpkg` 后：

1. 严格检查包内恰好三个根文件：`module.json`、`module.apk`、`checksums.sha256`。
2. 检查 module.json、APK Manifest 身份、Host API、APK SHA-256 和签名证书。
3. 要求插件 APK 与宿主使用同一签名证书。
4. 将 APK 与清单写入宿主私有目录 `files/modules/<module-id>/`。
5. 通过 DexClassLoader 加载清单声明的 `entryClass`，要求入口实现 `IModule`。
6. 由宿主调用 `onCreate`、`createView`、`onStart`、`onStop`、`onDestroy`，插件界面直接显示在宿主页面内。
7. 卸载时停止/销毁模块并删除插件文件和对应 dex 优化缓存。

插件入口必须提供无参构造函数，且实现 Host API 2 的 `IModule`。`createView()` 返回宿主页面中显示的 Android View。插件 API 类由宿主 ClassLoader 提供，插件 APK 内同包名的 API 类型由父优先类加载策略解析到宿主类型。

## 安全边界

DexClassLoader 运行的插件代码与宿主处于同一进程，拥有宿主进程权限；签名验证只能确认插件来自同一签名发布者，不能形成安全沙箱。只应安装可信任的插件。后续需进一步完善插件权限声明、崩溃隔离与资源回收策略。

## MCPKG 格式

根目录必须且只能包含：

- `module.json`
- `module.apk`
- `checksums.sha256`

清单至少包含 `id`、`version`、`displayName`、`hostApiVersion`、`entryClass`、`apkSha256`。SHA-256 仅用于完整性验证，不作为固定白名单。

## 构建与分支规则

- 当前核心开发分支为 `测试`，设备验收通过前不合并 `main`。
- `main` 只保存核心框架；业务插件独立放在各自 `module/<module-id>` 分支。
- 测试构建只上传 GitHub Actions Artifact，不写入 `main/release/`。
- 宿主和插件统一使用 GitHub Secrets：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`。不得将密钥或密码提交仓库。
