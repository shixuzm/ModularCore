# APK + MCAPP 内嵌式导出架构

状态：架构决策记录 + 独立运行时模板初始实现（完整导出流水线尚未实现）
适用分支：`测试`

## 1. 已确认的产品结构

导出结果是**一个 Android APK 安装包**，不是两个独立文件：

- APK 内包含 Android 原生转换器/承载程序。
- APK 内嵌完整的原插件 `.mcapp` 模块载荷。
- 插件模块不是单独交付的 APK，也不是独立安装项。
- APK 的应用显示名称沿用原插件模块的显示名称；模块 ID、版本和来源信息保留在内嵌清单中。
- ModularCore 在导出时将转换器程序、独立运行所需组件与所选模块载荷组合，构建并签名最终 APK。
- 转换器只作为导出 APK 的组成部分，不随普通 MCPKG 分发，也不作为 ModularCore 宿主的常驻业务功能。
- 导出、打包、校验和安装流程由 ModularCore 统一编排。

## 2. 文件与运行关系

用户最终取得并安装的是单一 APK：

```
<module-id>.apk
├── AndroidManifest.xml              # 原生 Android 应用身份与启动入口
├── classes*.dex                     # 原生转换器/承载程序
├── resources.arsc / res/             # 应用资源
└── assets/
    └── embedded/
        ├── module.mcapp              # 内嵌插件模块载荷
        ├── module-manifest.json      # 原模块 ID、名称、版本、入口与 API 信息
        ├── runtime/                  # 独立运行所需且可再分发的组件
        └── checksums.sha256          # 内嵌载荷完整性摘要
```

说明：上面是逻辑结构示意。最终 APK 中的实际条目布局应由构建模板决定；不得把 ZIP 内存在一个文件就误称为 Android 原生独立应用。

安装后，Android 启动的是 APK 的原生转换器/承载程序。该程序读取 APK 自身 assets 中的模块载荷，并在自己的应用进程和私有数据空间内执行适配后的模块功能。它不读取 ModularCore 的私有目录，也不通过 IPC 向 ModularCore 请求运行服务。

## 3. 导出流程

1. 用户在 ModularCore 中选择一个已安装模块。
2. 框架读取模块元数据、代码载荷和资源。
3. 框架校验模块完整性、API 兼容性及必要的转换能力。
4. 框架从自身导出构建资源中取出原生转换器模板，并将所选模块载荷内嵌。
5. 框架生成独立应用配置：应用 ID、显示名称、版本、启动入口、图标、权限声明及模块映射。
6. 框架构建并签名 APK，完成 APK 与内嵌模块的完整性校验。
7. 框架发起 Android 系统支持的安装流程；系统可能要求用户确认。
8. 安装后应用由 Android 独立管理，卸载 ModularCore 不得影响该 APK 或其私有数据。

## 4. 授权边界

- ModularCore 应在一次导出/安装操作中统一管理自己的导出授权和操作确认，避免转换器对同一导出任务重复索取应用内授权。
- APK 和内嵌模块使用同一份导出任务身份及校验清单，防止模块与转换器载荷错配。
- 应用签名密钥必须由构建/签名环境安全管理，不能把宿主签名私钥或密码写入 APK、模块包、仓库或普通配置文件。
- Android 的系统安装确认、运行时权限、特殊权限和应用签名身份由 Android 平台管理，不能通过复制 ModularCore 的授权状态来继承或绕过。
- 普通第三方应用无法静默授予新 APK 的所有系统权限。用户可能需要确认安装，并在应用运行时授予所需权限。

## 5. Android 平台边界

1. Android 的应用身份、桌面启动入口、独立 UID、权限和应用生命周期由 PackageManager 管理。真正独立的 APK 必须由 Android 系统认可的安装机制安装。
2. ModularCore 可以构建 APK、校验 APK、发起系统安装请求并管理导出记录，但普通权限下不能绕过 PackageManager 创建独立应用身份。
3. 使用 DexClassLoader 等技术在 ModularCore 宿主进程内加载模块，不等于独立安装；卸载宿主会清除其私有文件。
4. 内嵌模块必须由导出 APK 自身携带的运行组件执行，不得依赖 ModularCore 的代码、私有目录、进程或服务。
5. 转换器必须实现真实的模块适配与运行能力；仅将原插件 APK 改名、复制进 assets 或修改扩展名，不构成转换完成。

## 6. 模块兼容性与安全要求

- 内嵌模块保留原模块 ID、显示名称、版本和入口声明。
- 生成的 Android applicationId 必须符合 Android 包名规则且在设备上不冲突；不能简单假设模块 ID 必然可作为最终 applicationId。
- 生成 APK 的版本信息、启动 Activity、图标、标签和权限清单必须与模块声明及转换器能力一致。
- 模块 SHA-256 用于载荷完整性检查，不作为固定模块 APK 白名单。
- 模块签名只做检测和提示，不强制要求与宿主签名一致。
- APK 签名用于 Android 安装与更新身份；同一 applicationId 的后续更新必须遵守 Android 签名一致性要求。
- 解析内嵌容器时限制条目数量、单文件大小和总解压大小，拒绝绝对路径、`..` 路径穿越、重复条目及未知关键文件。
- 仅内嵌合法、可独立分发的运行组件；不得把宿主私有数据、宿主授权令牌或密钥复制进 APK。

## 7. 旧 IPC 的改造方向

旧的 ExternalModuleConnection、ExternalModuleRegistry、ModuleRegistrationStore、ModuleIpcProtocol 和 ModuleService 面向外部 APK 的 IPC 握手与注册，不是新的内嵌式导出架构所需的核心路径。

改造前必须全仓搜索引用并确认无调用方。确认无引用后，按用户要求将旧 IPC 职责迁移/改名为应用导出与安装管理职责；不得继续把“独立模块 IPC 注册”当作导出流程。旧注册器中的宿主/模块签名强制相同逻辑也不得被带入新模块校验规则，模块签名仍仅检测、不强制。

## 8. 当前实现进度

- 已新增 `project/converter-template` 独立 Android application 模块，具备 Launcher Activity。
- 模板会从 `assets/embedded/module.mcapp` 读取载荷，调用 `EmbeddedModulePackage` 做校验/解包，并通过 `PluginModuleLoader` 在模板自身进程中启动插件入口。
- 模板向插件提供自身 Context，不调用 ModularCore IPC，也不读取宿主私有目录。
- 当前尚未实现动态 applicationId/label/icon/permission 生成、插件 APK 资源桥接、APK 二进制清单/资源重写、最终签名与 PackageInstaller 安装流程。因此当前仅为独立运行时原型，不能称为完整导出器。
- 下一步先验证模板 APK 的 CI 构建，再实现资源访问适配与模板 APK 组装/签名方案。

## 9. 实施顺序

1. 固化 APK + 内嵌 MCAPP 的文件结构、清单字段和版本策略。
2. 审查构建环境，设计原生转换器 APK 模板及模块适配接口。
3. 实现内嵌载荷打包、哈希校验和安全解析。
4. 实现由框架发起的 APK 构建/签名/安装流程。
5. 实现独立运行验证：断开宿主依赖、卸载 ModularCore 后，导出 APK 仍能启动并运行。
6. 最后再迁移旧 IPC 代码，避免把未实现的构建/运行能力包装成 IPC 改名。

任何阶段未通过真实 Android 构建和设备验证前，不得宣称已实现独立运行。
