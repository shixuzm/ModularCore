package dev.modularcore.app

import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.app.AlertDialog
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import dev.modularcore.api.IModuleContext
import dev.modularcore.api.ModuleApi
import dev.modularcore.runtime.ExternalModuleRegistry
import dev.modularcore.runtime.ExternalModuleConnection
import dev.modularcore.runtime.ModuleManager
import dev.modularcore.runtime.RegisteredModule
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

class MainActivity : ComponentActivity(), IModuleContext {
    override val hostApiVersion: Int = ModuleApi.VERSION

    private lateinit var moduleManager: ModuleManager
    private lateinit var moduleRegistry: ExternalModuleRegistry
    private lateinit var content: LinearLayout
    private lateinit var homeButton: Button
    private lateinit var settingsButton: Button
    private var currentPage = PAGE_HOME
    private var statusMessage = ""
    private var pendingInstallerFile: File? = null

    private val packagePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) importPackage(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        moduleManager = ModuleManager(this)
        moduleRegistry = ExternalModuleRegistry(this)
        buildShell()
        showPage(PAGE_HOME)
    }

    override fun onResume() {
        super.onResume()
        val pending = pendingInstallerFile
        if (pending != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.canRequestPackageInstalls()) {
            pendingInstallerFile = null
            launchSystemInstaller(pending)
        }
        if (::content.isInitialized && currentPage == PAGE_HOME) showPage(PAGE_HOME)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildShell() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF7F7FA.toInt())
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(16))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(0xFFFFFFFF.toInt())
            elevation = dp(8).toFloat()
        }
        homeButton = Button(this).apply { text = "主页"; isAllCaps = false }
        settingsButton = Button(this).apply { text = "设置"; isAllCaps = false }
        nav.addView(homeButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        nav.addView(settingsButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(nav, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        homeButton.setOnClickListener { showPage(PAGE_HOME) }
        settingsButton.setOnClickListener { showPage(PAGE_SETTINGS) }
        setContentView(root)
    }

    private fun showPage(page: Int) {
        currentPage = page
        content.removeAllViews()
        homeButton.isEnabled = page != PAGE_HOME
        settingsButton.isEnabled = page != PAGE_SETTINGS
        if (page == PAGE_HOME) renderHome() else renderSettings()
    }

    private fun addText(text: String, size: Float, bold: Boolean = false): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = size
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(0xFF20212A.toInt())
            setPadding(0, dp(6), 0, dp(6))
        }
    }

    private fun renderHome() {
        content.addView(addText("已安装模块", 26f, true))
        content.addView(addText("这里仅显示身份、签名及 Host API 验证通过的外部模块。", 14f))
        val modules = findInstalledModules()
        if (modules.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(48), dp(16), dp(48))
            }
            empty.addView(addText("尚未安装外部模块", 18f, true))
            empty.addView(addText("安装的兼容模块会显示在这里。", 14f))
            content.addView(empty, matchWrap())
        } else {
            modules.forEach { app ->
                val name = app.displayName
                val version = app.version
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                    setBackgroundColor(0xFFFFFFFF.toInt())
                    elevation = dp(2).toFloat()
                }
                card.addView(addText(name, 17f, true))
                card.addView(addText("版本：$version", 13f))
                card.addView(addText("包名：${app.packageName}", 12f))
                card.addView(addText("状态：身份与签名验证通过", 13f))
                val actions = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                }
                val detailButton = Button(this).apply {
                    text = "详情"
                    isAllCaps = false
                    setOnClickListener { showModuleDetails(app) }
                }
                val ipcButton = Button(this).apply {
                    text = "通信测试"
                    isAllCaps = false
                    setOnClickListener { testModuleIpc(app) }
                }
                val launchButton = Button(this).apply {
                    text = "打开"
                    isAllCaps = false
                    isEnabled = packageManager.getLaunchIntentForPackage(app.packageName) != null
                    setOnClickListener {
                        packageManager.getLaunchIntentForPackage(app.packageName)?.let {
                            startActivity(it)
                        }
                    }
                }
                val uninstallButton = Button(this).apply {
                    text = "卸载"
                    isAllCaps = false
                    setOnClickListener { confirmUninstall(app.packageName, name) }
                }
                actions.addView(detailButton)
                actions.addView(ipcButton)
                actions.addView(launchButton)
                actions.addView(uninstallButton)
                card.addView(actions, matchWrap())
                card.setOnClickListener { showModuleDetails(app) }
                val lp = matchWrap().apply { bottomMargin = dp(12) }
                content.addView(card, lp)
            }
        }
    }

    private fun showModuleDetails(app: RegisteredModule) {
        val name = app.displayName
        val version = app.version
        AlertDialog.Builder(this)
            .setTitle(name)
            .setMessage(
                "模块名称：$name\\n" +
                "模块版本：$version\\n" +
                "应用包名：${app.packageName}\\n" +
                "模块 ID：${app.moduleId}\\n" +
                "Host API：${app.hostApiVersion}\\n" +
                "签名证书 SHA-256：${app.signerSha256}\\n" +
                "注册状态：身份验证通过"
            )
            .setPositiveButton("确定", null)
            .setNeutralButton("卸载") { _, _ ->
                confirmUninstall(app.packageName, name)
            }
            .show()
    }

    private fun confirmUninstall(packageName: String, moduleName: String) {
        AlertDialog.Builder(this)
            .setTitle("卸载模块")
            .setMessage("确定要卸载「$moduleName」吗？接下来将由 Android 系统处理卸载。")
            .setNegativeButton("取消", null)
            .setPositiveButton("继续") { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))
                } catch (e: Exception) {
                    setStatus("无法打开系统卸载界面：${e.message ?: "未知错误"}")
                }
            }
            .show()
    }

    private fun testModuleIpc(module: RegisteredModule) {
        lateinit var connection: ExternalModuleConnection
        connection = ExternalModuleConnection(
            context = this,
            module = module,
            registry = moduleRegistry,
            listener = object : ExternalModuleConnection.Listener {
                override fun onConnected() {
                    if (!connection.ping()) {
                        showIpcResult("通信测试失败", "已连接，但无法发送 Ping 请求。")
                    }
                }

                override fun onDisconnected(reason: String?) {
                    connection.close()
                    showIpcResult("模块连接中断", reason ?: "模块服务已断开。")
                }

                override fun onPong() {
                    connection.close()
                    showIpcResult(
                        "通信测试成功",
                        "模块身份握手通过，Ping/Pong 往返成功。\n\n模块：${module.displayName}\nHost API：${module.hostApiVersion}"
                    )
                }

                override fun onError(message: String) {
                    connection.close()
                    showIpcResult("通信测试失败", message)
                }
            }
        )
        if (!connection.connect()) {
            connection.close()
        }
    }

    private fun showIpcResult(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("确定", null)
            .show()
    }

    private fun findInstalledModules(): List<RegisteredModule> =
        moduleRegistry.scan()

    private fun renderSettings() {
        content.addView(addText("设置", 26f, true))
        content.addView(addText("模块安装与框架设置", 14f))
        val importButton = Button(this).apply {
            text = "导入 .MCPKG 模块"
            isAllCaps = false
            setOnClickListener {
                packagePicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
            }
        }
        content.addView(importButton, matchWrap())
        if (statusMessage.isNotBlank()) {
            content.addView(addText(statusMessage, 13f))
        }
        content.addView(addText("框架版本：0.4.0", 14f))
        content.addView(addText("Host API：${ModuleApi.VERSION}", 14f))
        content.addView(addText("模块列表会在返回主页或重新打开应用时刷新。", 13f))
        content.addView(addText("提示：安装与卸载均由 Android 系统处理，并需要用户确认。", 13f))
    }

    private fun setStatus(message: String) {
        statusMessage = message
        if (currentPage == PAGE_SETTINGS) showPage(PAGE_SETTINGS)
    }

    private fun importPackage(uri: Uri) {
        setStatus("正在检查模块包…")
        try {
            val entries = linkedMapOf<String, ByteArray>()
            contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "无法读取所选文件" }
                ZipInputStream(input).use { zip ->
                    var total = 0L
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        require(!entry.isDirectory) { "不允许目录条目" }
                        require(entry.name in REQUIRED_ENTRIES) { "模块包含未知文件：${entry.name}" }
                        require(!entries.containsKey(entry.name)) { "模块包包含重复文件" }
                        val limit = if (entry.name == "module.apk") MAX_APK_BYTES else 64 * 1024
                        val bytes = readBounded(zip, limit)
                        total += bytes.size
                        require(total <= MAX_PACKAGE_BYTES) { "模块包体积过大" }
                        entries[entry.name] = bytes
                        zip.closeEntry()
                    }
                }
            }
            require(entries.keys == REQUIRED_ENTRIES) { "模块包缺少必要文件" }
            val manifest = JSONObject(String(entries.getValue("module.json"), Charsets.UTF_8))
            val moduleId = manifest.getString("id")
            val version = manifest.getString("version")
            val displayName = manifest.getString("displayName")
            val hostApi = manifest.getInt("hostApiVersion")
            val declaredHash = manifest.getString("apkSha256").uppercase()
            require(moduleId.matches(Regex("[A-Za-z0-9_.-]{3,160}"))) { "模块 ID 格式错误" }
            require(version.isNotBlank() && displayName.isNotBlank()) { "模块信息不完整" }
            require(hostApi == ModuleApi.VERSION) { "模块要求的 Host API 版本不兼容" }
            val apkBytes = entries.getValue("module.apk")
            val actualHash = sha256(apkBytes)
            val checksumText = String(entries.getValue("checksums.sha256"), Charsets.UTF_8).trim()
            val checksumMatch = Regex("^([A-Fa-f0-9]{64})\\s+\\*?module\\.apk$").matchEntire(checksumText)
                ?: throw IllegalArgumentException("checksums.sha256 格式错误")
            val listedHash = checksumMatch.groupValues[1].uppercase()
            require(declaredHash == actualHash) { "module.json 中的 APK SHA-256 与实际文件不一致" }
            require(listedHash == actualHash) { "checksums.sha256 与实际 APK SHA-256 不一致" }

            val temporaryApk = File(cacheDir, "module-validation.apk")
            temporaryApk.writeBytes(apkBytes)
            try {
                validateModuleApkIdentity(
                    temporaryApk = temporaryApk,
                    moduleId = moduleId,
                    displayName = displayName,
                    version = version,
                    hostApiVersion = hostApi
                )
            } finally {
                temporaryApk.delete()
            }

            val outDir = File(cacheDir, "verified-modules").apply { mkdirs() }
            val apkFile = File(outDir, "module-$actualHash.apk")
            apkFile.writeBytes(apkBytes)
            setStatus("校验通过：$displayName ($version)\n正在打开 Android 系统安装器…")
            launchSystemInstaller(apkFile)
        } catch (e: Exception) {
            setStatus("导入失败：${e.message ?: "未知错误"}")
        }
    }

    private fun launchSystemInstaller(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()) {
            pendingInstallerFile = apkFile
            setStatus("模块校验通过。请允许 ModularCore 安装此来源的应用，然后返回。")
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:$packageName")
            })
            return
        }
        val apkUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try { startActivity(intent) }
        catch (e: Exception) { setStatus("无法打开系统安装器：${e.message}") }
    }

    private fun validateModuleApkIdentity(
        temporaryApk: File,
        moduleId: String,
        displayName: String,
        version: String,
        hostApiVersion: Int
    ) {
        val flags = PackageManager.GET_META_DATA or signingFlags()
        val archiveInfo = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageArchiveInfo(
                temporaryApk.absolutePath,
                PackageManager.PackageInfoFlags.of(flags.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageArchiveInfo(temporaryApk.absolutePath, flags)
        } ?: throw IllegalArgumentException("无法读取模块 APK 的 Android 包信息")

        require(archiveInfo.packageName == moduleId) {
            "module.json 的模块 ID 与 APK applicationId 不一致"
        }

        val metadata = archiveInfo.applicationInfo?.metaData
            ?: throw IllegalArgumentException("模块 APK 缺少 ModularCore 身份声明")
        require(metadata.getBoolean(ExternalModuleRegistry.META_MARKER, false)) {
            "APK 未声明为 ModularCore 外部模块"
        }
        require(metadata.getString(ExternalModuleRegistry.META_ID) == moduleId) {
            "APK 内声明的模块 ID 与 module.json 不一致"
        }
        require(metadata.getString(ExternalModuleRegistry.META_NAME)?.trim() == displayName) {
            "APK 内模块名称与 module.json 不一致"
        }
        require(metadata.getString(ExternalModuleRegistry.META_VERSION)?.trim() == version) {
            "APK 内模块版本与 module.json 不一致"
        }
        require(metadata.getInt(ExternalModuleRegistry.META_HOST_API, -1) == hostApiVersion) {
            "APK 内 Host API 版本与 module.json 不一致"
        }

        val hostPackageInfo = packageInfo(packageName)
        val hostSigners = signerSha256(hostPackageInfo)
        val moduleSigners = signerSha256(archiveInfo)
        require(hostSigners.isNotEmpty() && moduleSigners.isNotEmpty()) {
            "无法读取宿主或模块 APK 的签名证书"
        }
        require(hostSigners == moduleSigners) {
            "模块 APK 签名证书与宿主不一致；请使用统一签名密钥构建"
        }
    }

    private fun packageInfo(targetPackage: String): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(
                targetPackage,
                PackageManager.PackageInfoFlags.of(signingFlags().toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(targetPackage, signingFlags())
        }

    private fun signingFlags(): Int =
        if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    private fun signerSha256(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: emptyArray()

        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { byte -> "%02X".format(byte) }
        }.toSet()
    }

    private fun readBounded(input: java.io.InputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            require(output.size() + count <= limit) { "模块文件超过大小限制" }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02X".format(it) }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    companion object {
        private const val PAGE_HOME = 0
        private const val PAGE_SETTINGS = 1
        private const val MAX_APK_BYTES = 100 * 1024 * 1024
        private const val MAX_PACKAGE_BYTES = 110L * 1024 * 1024
        private val REQUIRED_ENTRIES = setOf("module.json", "module.apk", "checksums.sha256")
    }
}
