# ModularCore — 核心框架开发说明

## 模块化边界

- `app`：宿主应用，只提供模块导入、验证、管理和通用承载入口。
- `module-api`：宿主与模块共享的公共 API。
- `module-runtime`：模块生命周期、外部模块发现和注册运行时。
- 具体业务功能必须作为独立外部模块安装，不得内置到宿主核心。
- 外部 APK 不会被宿主直接动态加载；跨 APK 调用应通过受控 Service/Binder IPC 实现。

## .mcpkg 分发格式

压缩包根目录必须且只能包含三个文件：

- `module.json`
- `module.apk`
- `checksums.sha256`

`module.json` 至少包含模块 ID、版本、显示名称、Host API 版本和 APK SHA-256。两个 SHA-256 声明都必须与 APK 实际摘要一致，用于完整性校验，不作为信任根。

导入时宿主验证 APK 真实 applicationId、Manifest 模块身份、版本、Host API 和签名证书。宿主与所有官方模块必须使用同一套发布签名密钥。验证通过后自动打开 Android 系统安装器；系统确认不可绕过。

## 外部模块 Manifest 声明

模块 APK 必须声明以下 meta-data：

```xml
<meta-data android:name="dev.modularcore.EXTERNAL_MODULE" android:value="true" />
<meta-data android:name="dev.modularcore.MODULE_ID" android:value="dev.example.sample" />
<meta-data android:name="dev.modularcore.HOST_API_VERSION" android:value="1" />
<meta-data android:name="dev.modularcore.MODULE_NAME" android:value="示例模块" />
<meta-data android:name="dev.modularcore.MODULE_VERSION" android:value="1.0.0" />
```

模块 ID 必须与 APK 的真实 packageName 完全一致。宿主使用 `PackageManager.checkSignatures` 再次确认模块与宿主签名一致。

## 第四阶段进度

### 已实现：身份验证与注册信息持久化

- `ExternalModuleRegistry` 扫描已安装应用并验证模块标识、ID/packageName、名称、版本、Host API。
- 使用 Android 系统签名比较 API 验证模块与宿主使用相同签名身份。
- 读取并展示模块签名证书 SHA-256 指纹。
- 使用应用私有 SharedPreferences 保存首次注册时间、最近发现时间和签名指纹。
- 每次扫描都重新验证真实安装包；持久化记录不是信任凭据，不能绕过实时验证。
- 成功扫描后清除已卸载或不再符合验证条件的陈旧注册记录。
- 签名指纹变化时重新计算首次注册时间，避免把不同签名身份当作同一注册连续性。

### 尚待实现

1. 跨 APK Service/Binder IPC 与连接状态管理。
2. 模块 UI 描述协议和宿主统一渲染入口。
3. 模块卸载后及时清理注册记录、模块缓存和宿主共享数据。
4. 模块版本更新、进程异常退出、服务断连和权限边界处理。
5. 完整项目审查、构建及设备端功能验收。

## 构建与分支规则

- 当前开发分支为 `测试`，验收前不合并 `main`。
- `main` 仅保存核心框架；业务模块独立存放于各自的 `module/<module-id>` 分支。
- 测试构建只上传 GitHub Actions Artifact，不写入 `main/release/`。
- 正式发布前，宿主和模块使用 GitHub Secrets 中的同一发布 keystore；不得将 keystore、私钥或密码提交到仓库。
- 正式发布 APK 放入 `main/release/`，仅保留最近十个版本；旧版归档到 `old应用/release/`。唯一校验文件为 `main/release/SHA256SUMS.txt`。
