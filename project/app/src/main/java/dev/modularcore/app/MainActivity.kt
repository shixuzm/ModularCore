package dev.modularcore.app

import android.app.AlertDialog
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import dev.modularcore.api.IModuleContext
import dev.modularcore.api.ModuleApi
import dev.modularcore.api.ModuleDescriptor
import dev.modularcore.runtime.ModuleManager
import dev.modularcore.runtime.PluginModuleLoader
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * ModularCore host shell. MCPKG plugins are stored privately and loaded in-process;
 * no plugin APK is installed through Android PackageInstaller.
 */
class MainActivity : ComponentActivity(), IModuleContext {
    override val hostApiVersion: Int = ModuleApi.VERSION
    override val androidContext: android.content.Context get() = this

    private lateinit var moduleManager: ModuleManager
    private lateinit var pluginLoader: PluginModuleLoader
    private lateinit var content: LinearLayout
    private lateinit var homeButton: Button
    private lateinit var settingsButton: Button
    private var currentPage = PAGE_HOME
    private var currentPluginId: String? = null
    private var statusMessage = ""

    private val packagePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) importPackage(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        moduleManager = ModuleManager(this)
        pluginLoader = PluginModuleLoader(this)
        buildShell()
        loadStoredPlugins()
        showPage(PAGE_HOME)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentPluginId != null) {
                    if (closeCurrentPlugin()) showPage(PAGE_HOME)
                } else if (currentPage != PAGE_HOME) {
                    showPage(PAGE_HOME)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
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
        homeButton.setOnClickListener { if (closeCurrentPlugin()) showPage(PAGE_HOME) }
        settingsButton.setOnClickListener { if (closeCurrentPlugin()) showPage(PAGE_SETTINGS) }
        setContentView(root)
    }

    private fun showPage(page: Int) {
        currentPage = page
        content.removeAllViews()
        homeButton.isEnabled = page != PAGE_HOME
        settingsButton.isEnabled = page != PAGE_SETTINGS
        if (page == PAGE_HOME) renderHome() else renderSettings()
    }

    private fun addText(text: String, size: Float, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(0xFF20212A.toInt())
            setPadding(0, dp(6), 0, dp(6))
        }

    private fun renderHome() {
        content.addView(addText("已安装插件", 26f, true))
        content.addView(addText("插件安装在 ModularCore 私有目录中，并在宿主内部运行。", 14f))
        val ids = moduleManager.registeredIds()
        if (ids.isEmpty()) {
            content.addView(addText("尚未安装插件。请在设置中导入 .mcpkg 文件。", 16f))
            return
        }
        ids.forEach { id ->
            val descriptor = moduleManager.moduleOf(id).descriptor
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(12))
                setBackgroundColor(0xFFFFFFFF.toInt())
                elevation = dp(2).toFloat()
            }
            card.addView(addText(descriptor.displayName, 17f, true))
            card.addView(addText("版本：${descriptor.version}", 13f))
            card.addView(addText("模块 ID：${descriptor.id}", 12f))
            val actions = LinearLayout(this).apply { gravity = Gravity.END }
            val open = Button(this).apply {
                text = "打开"
                isAllCaps = false
                setOnClickListener { openPlugin(id) }
            }
            val remove = Button(this).apply {
                text = "卸载"
                isAllCaps = false
                setOnClickListener { confirmUninstall(id, descriptor.displayName) }
            }
            actions.addView(open)
            actions.addView(remove)
            card.addView(actions, matchWrap())
            content.addView(card, matchWrap().apply { bottomMargin = dp(12) })
        }
    }

    private fun renderSettings() {
        content.addView(addText("设置", 26f, true))
        content.addView(addText("模块安装与框架设置", 14f))
        val importButton = Button(this).apply {
            text = "导入 .MCPKG 插件"
            isAllCaps = false
            setOnClickListener {
                packagePicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
            }
        }
        content.addView(importButton, matchWrap())
        if (statusMessage.isNotBlank()) content.addView(addText(statusMessage, 13f))
        content.addView(addText("框架版本：0.5.0", 14f))
        content.addView(addText("Host API：${ModuleApi.VERSION}", 14f))
        content.addView(addText("插件由宿主进行格式、完整性与接口校验，不会注册为 Android 独立应用。", 13f))
    }

    private fun importPackage(uri: Uri) {
        setStatus("正在校验插件包…")
        var staging: File? = null
        var installedTarget: File? = null
        try {
            val entries = readPackage(uri)
            val manifest = JSONObject(String(entries.getValue("module.json"), Charsets.UTF_8))
            val descriptor = ModuleDescriptor(
                id = manifest.getString("id"),
                version = manifest.getString("version"),
                displayName = manifest.getString("displayName"),
                hostApiVersion = manifest.getInt("hostApiVersion")
            )
            val entryClass = manifest.getString("entryClass")
            val declaredHash = manifest.getString("apkSha256").uppercase()
            require(descriptor.id.matches(MODULE_ID_PATTERN)) { "模块 ID 格式错误" }
            require(descriptor.version.isNotBlank() && descriptor.displayName.isNotBlank()) {
                "模块信息不完整"
            }
            require(descriptor.hostApiVersion == ModuleApi.VERSION) {
                "插件要求的 Host API 版本不兼容"
            }
            require(descriptor.id !in moduleManager.registeredIds()) { "该模块已安装，请先卸载旧版本" }

            val apkBytes = entries.getValue("module.apk")
            val actualHash = sha256(apkBytes)
            val checksumText = String(entries.getValue("checksums.sha256"), Charsets.UTF_8).trim()
            val match = Regex("^([A-Fa-f0-9]{64})\\s+\\*?module\\.apk$").matchEntire(checksumText)
                ?: throw IllegalArgumentException("checksums.sha256 格式错误")
            require(declaredHash == actualHash && match.groupValues[1].uppercase() == actualHash) {
                "APK SHA-256 校验失败"
            }

            val tempApk = File(cacheDir, "plugin-validation.apk")
            tempApk.writeBytes(apkBytes)
            val signatureMatches = try {
                validatePluginApk(tempApk, descriptor)
            } finally {
                tempApk.delete()
            }

            val modulesRoot = File(filesDir, "modules").apply { mkdirs() }
            staging = File(modulesRoot, ".installing-${descriptor.id}-${System.nanoTime()}")
            check(staging.mkdirs()) { "无法创建插件安装目录" }
            File(staging, "module.apk").writeBytes(apkBytes)
            File(staging, "module.json").writeBytes(entries.getValue("module.json"))
            val target = File(modulesRoot, descriptor.id)
            require(!target.exists()) { "插件目录已存在，请先卸载旧版本" }
            check(staging.renameTo(target)) { "无法完成插件安装" }
            staging = null
            installedTarget = target

            loadPluginDirectory(target)
            installedTarget = null
            setStatus("插件安装成功：${descriptor.displayName}\n已安装到 ModularCore 内部。\n签名检测：${if (signatureMatches) "与宿主一致" else "不一致或无法识别（仅提示）"}。")
            showPage(PAGE_HOME)
        } catch (e: Exception) {
            staging?.deleteRecursively()
            installedTarget?.let { target ->
                runCatching { moduleManager.unregister(target.name) }
                target.deleteRecursively()
                File(codeCacheDir, "plugin-dex/${target.name}").deleteRecursively()
            }
            setStatus("安装失败：${e.message ?: "未知错误"}")
        }
    }

    private fun readPackage(uri: Uri): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "无法读取所选文件" }
            ZipInputStream(input).use { zip ->
                var total = 0L
                while (true) {
                    val entry = zip.nextEntry ?: break
                    require(!entry.isDirectory) { "不允许目录条目" }
                    require(entry.name in REQUIRED_ENTRIES) { "插件包含未知文件：${entry.name}" }
                    require(!entries.containsKey(entry.name)) { "插件包包含重复文件" }
                    val limit = if (entry.name == "module.apk") MAX_APK_BYTES else 64 * 1024
                    val bytes = readBounded(zip, limit)
                    total += bytes.size
                    require(total <= MAX_PACKAGE_BYTES) { "插件包体积过大" }
                    entries[entry.name] = bytes
                    zip.closeEntry()
                }
            }
        }
        require(entries.keys == REQUIRED_ENTRIES) { "插件包缺少必要文件" }
        return entries
    }

    /**
     * Checks the plugin certificate for information only.
     * A mismatch or unavailable certificate must never block installation/loading.
     */
    private fun validatePluginApk(apk: File, descriptor: ModuleDescriptor): Boolean {
        val flags = PackageManager.GET_META_DATA or signingFlags()
        val info = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageArchiveInfo(
                apk.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
        } ?: throw IllegalArgumentException("无法读取插件 APK 信息")
        val metadata = info.applicationInfo?.metaData
            ?: throw IllegalArgumentException("插件缺少 ModularCore 身份声明")
        require(metadata.getBoolean(META_MARKER, false)) { "APK 未声明为 ModularCore 插件" }
        require(metadata.getString(META_ID) == descriptor.id) { "插件 ID 不一致" }
        require(metadata.getString(META_NAME)?.trim() == descriptor.displayName) { "插件名称不一致" }
        require(metadata.getString(META_VERSION)?.trim() == descriptor.version) { "插件版本不一致" }
        require(metadata.getInt(META_HOST_API, -1) == descriptor.hostApiVersion) { "插件 Host API 不一致" }

        return runCatching {
            val hostSigners = signerSha256(packageInfo(packageName))
            val pluginSigners = signerSha256(info)
            hostSigners.isNotEmpty() && hostSigners == pluginSigners
        }.getOrDefault(false)
    }

    private fun packageInfo(targetPackage: String): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(
                targetPackage, PackageManager.PackageInfoFlags.of(signingFlags().toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(targetPackage, signingFlags())
        }

    private fun signingFlags(): Int =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    private fun signerSha256(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners
        else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: emptyArray()
        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { "%02X".format(it) }
        }.toSet()
    }

    private fun loadStoredPlugins() {
        val root = File(filesDir, "modules")
        root.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".installing-") }
            ?.forEach { dir ->
                runCatching { loadPluginDirectory(dir) }
                    .onFailure { statusMessage = "插件 ${dir.name} 加载失败：${it.message}" }
            }
    }

    private fun loadPluginDirectory(dir: File) {
        val manifestFile = File(dir, "module.json")
        val apkFile = File(dir, "module.apk")
        require(manifestFile.isFile && apkFile.isFile) { "插件文件不完整" }
        // Android 14+ rejects dynamically loaded DEX/APK files that remain writable.
        // Seal the verified APK before passing it to DexClassLoader.
        check(apkFile.setReadOnly()) { "无法将插件 APK 设置为只读文件" }
        val json = JSONObject(manifestFile.readText(Charsets.UTF_8))
        val descriptor = ModuleDescriptor(
            json.getString("id"), json.getString("version"),
            json.getString("displayName"), json.getInt("hostApiVersion")
        )
        require(dir.name == descriptor.id) { "插件目录与模块 ID 不一致" }
        require(sha256(apkFile.readBytes()) == json.getString("apkSha256").uppercase()) {
            "已安装插件 APK 完整性校验失败"
        }
        validatePluginApk(apkFile, descriptor)
        val instance = pluginLoader.load(apkFile, descriptor, json.getString("entryClass"))
        moduleManager.register(instance)
        try {
            moduleManager.create(descriptor.id)
        } catch (e: Exception) {
            moduleManager.unregister(descriptor.id)
            throw e
        }
    }

    private fun openPlugin(id: String) {
        try {
            if (!closeCurrentPlugin()) return
            val view = moduleManager.createView(id)
            moduleManager.start(id)
            currentPluginId = id
            content.removeAllViews()
            val back = Button(this).apply {
                text = "返回插件列表"
                isAllCaps = false
                setOnClickListener { if (closeCurrentPlugin()) showPage(PAGE_HOME) }
            }
            content.addView(back, matchWrap())
            content.addView(view, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            homeButton.isEnabled = true
            settingsButton.isEnabled = true
        } catch (e: Exception) {
            setStatus("打开插件失败：${e.message ?: "未知错误"}")
        }
    }

    private fun closeCurrentPlugin(): Boolean {
        val id = currentPluginId ?: return true
        return runCatching {
            when (moduleManager.stateOf(id)) {
                dev.modularcore.runtime.ModuleState.STARTED -> moduleManager.stop(id)
                dev.modularcore.runtime.ModuleState.STOPPED,
                dev.modularcore.runtime.ModuleState.CREATED -> Unit
                else -> error("插件当前状态不允许关闭")
            }
            currentPluginId = null
            true
        }.getOrElse {
            setStatus("关闭插件失败：${it.message ?: "未知错误"}")
            false
        }
    }

    override fun onPause() {
        val id = currentPluginId
        if (id != null && moduleManager.stateOf(id) ==
            dev.modularcore.runtime.ModuleState.STARTED) {
            runCatching { moduleManager.stop(id) }
                .onFailure { setStatus("插件暂停失败：${it.message ?: "未知错误"}") }
        }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        val id = currentPluginId ?: return
        if (moduleManager.stateOf(id) == dev.modularcore.runtime.ModuleState.STOPPED) {
            runCatching { moduleManager.start(id) }
                .onFailure { setStatus("插件恢复失败：${it.message ?: "未知错误"}") }
        }
    }

    private fun confirmUninstall(id: String, name: String) {
        AlertDialog.Builder(this)
            .setTitle("卸载插件")
            .setMessage("确定从 ModularCore 内卸载「$name」并删除其插件文件吗？")
            .setNegativeButton("取消", null)
            .setPositiveButton("卸载") { _, _ -> uninstallPlugin(id) }
            .show()
    }

    private fun uninstallPlugin(id: String) {
        runCatching {
            if (currentPluginId == id && !closeCurrentPlugin()) {
                error("插件未能正常停止，已取消卸载")
            }
            val state = moduleManager.stateOf(id)
            if (state == dev.modularcore.runtime.ModuleState.CREATED ||
                state == dev.modularcore.runtime.ModuleState.STOPPED ||
                state == dev.modularcore.runtime.ModuleState.REGISTERED) {
                moduleManager.destroy(id)
            }
            val moduleDirectory = File(filesDir, "modules/$id")
            val dexDirectory = File(codeCacheDir, "plugin-dex/$id")
            check(!moduleDirectory.exists() || moduleDirectory.deleteRecursively()) {
                "无法删除插件文件目录"
            }
            check(!dexDirectory.exists() || dexDirectory.deleteRecursively()) {
                "无法清理插件 Dex 缓存"
            }
            check(!moduleDirectory.exists() && !dexDirectory.exists()) {
                "插件文件清理未完成"
            }
            if (moduleManager.stateOf(id) == dev.modularcore.runtime.ModuleState.DESTROYED ||
                moduleManager.stateOf(id) == dev.modularcore.runtime.ModuleState.REGISTERED) {
                moduleManager.unregister(id)
            }
        }.onFailure {
            setStatus("卸载失败：${it.message ?: "未知错误"}")
            return
        }
        setStatus("插件已从 ModularCore 卸载。")
        showPage(PAGE_HOME)
    }

    private fun setStatus(message: String) {
        statusMessage = message
        if (currentPage == PAGE_SETTINGS) showPage(PAGE_SETTINGS)
    }

    private fun readBounded(input: java.io.InputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            require(output.size() + count <= limit) { "插件文件超过大小限制" }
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
        private val MODULE_ID_PATTERN = Regex("[A-Za-z0-9_.-]{3,160}")
        private const val META_MARKER = "dev.modularcore.EXTERNAL_MODULE"
        private const val META_ID = "dev.modularcore.MODULE_ID"
        private const val META_NAME = "dev.modularcore.MODULE_NAME"
        private const val META_VERSION = "dev.modularcore.MODULE_VERSION"
        private const val META_HOST_API = "dev.modularcore.HOST_API_VERSION"
    }
}
