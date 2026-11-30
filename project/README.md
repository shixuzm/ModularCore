# ModularCore — Step 2: Module Center

第二阶段提供 `.mcpkg` 导入、结构检查、模块 APK SHA-256 校验，并通过 Android 系统安装器交由用户确认安装。

## 项目结构
- `app`: 纯宿主框架与通用模块导入入口
- `module-api`: 模块接口定义
- `module-runtime`: 模块生命周期管理

## .mcpkg 格式
压缩包根目录必须且只能包含：
- `module.json`
- `module.apk`
- `checksums.sha256`

`module.json` 示例：
```json
{
  "id": "dev.example.sample",
  "version": "1.0.0",
  "displayName": "示例模块",
  "hostApiVersion": 1,
  "apkSha256": "C7BF034391E18EF447E6AA1E507F17FA87AB7D73CA746A9E6185DFAC05DAB316"
}
```

`checksums.sha256` 内容：
```text
C7BF034391E18EF447E6AA1E507F17FA87AB7D73CA746A9E6185DFAC05DAB316  module.apk
```

完整性与信任身份分开验证：`module.json` 的 `apkSha256` 和 `checksums.sha256` 都必须与 `module.apk` 的实际 SHA-256 一致，用于发现文件损坏或清单不匹配；它们不再作为信任根。宿主在安装前读取 APK 的真实 Android 包信息，验证 applicationId、模块 Manifest 身份、版本及 Host API，并比较模块 APK 的真实签名证书 SHA-256 与宿主自身签名证书。安装后 `ExternalModuleRegistry` 再使用 `PackageManager.checkSignatures` 复核。官方模块必须使用与宿主相同的签名证书；统一发布 keystore 配置完成前，Debug 构建不保证能够通过签名验证。

校验通过后应用调用 Android 安装器。安装/更新仍由 Android 系统确认；应用不会静默安装，也不会从 ZIP 动态执行代码。

## 构建
使用 GitHub Actions，JDK 17、Gradle 8.9、Android SDK 35。

## 外部模块发现约定（第三阶段 UI）
主页仅展示已安装且声明以下 Android manifest meta-data 的外部模块：
```xml
<meta-data android:name="dev.modularcore.EXTERNAL_MODULE" android:value="true" />
<meta-data android:name="dev.modularcore.MODULE_ID" android:value="dev.example.sample" />
<meta-data android:name="dev.modularcore.HOST_API_VERSION" android:value="1" />
<meta-data android:name="dev.modularcore.MODULE_NAME" android:value="模块显示名称" />
<meta-data android:name="dev.modularcore.MODULE_VERSION" android:value="1.0.0" />
```
宿主通过 ExternalModuleRegistry 统一扫描并注册模块。模块 ID 必须与 APK 的真实 applicationId/packageName 完全一致；模块必须声明标识、名称、版本和 Host API 版本，并通过 PackageManager.checkSignatures 验证其签名身份与宿主一致。任何一项不符合都不会进入已注册模块列表。注册详情展示当前 APK 签名证书 SHA-256。官方宿主与模块必须使用同一签名身份；调试签名和正式发布签名不可混用。为支持设备上已安装的外部包，Manifest 声明 QUERY_ALL_PACKAGES；若通过 Google Play 分发，需另行核对该权限的 Play 政策。


## 第三阶段：模块管理中心完善

- 主页只展示声明 ModularCore 标识且 Host API 兼容的已安装外部模块。
- 模块卡片展示名称、版本、应用包名与安装状态。
- 模块详情展示模块元数据。
- 支持从模块卡片打开模块（仅当模块提供启动入口时）。
- 支持跳转 Android 系统卸载界面；卸载需要用户确认。
- 返回主页时重新扫描已安装模块，安装或卸载完成后可刷新列表。
- `.mcpkg` 校验与 Android 系统安装器流程保持不变。

注意：模块“已安装”不代表其代码已被宿主动态加载或正在运行。本阶段仍以独立 Android APK 的安装和管理为边界。
