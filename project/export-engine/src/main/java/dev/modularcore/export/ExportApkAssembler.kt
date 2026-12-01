package dev.modularcore.export

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.reandroid.apk.ApkModule
import com.reandroid.archive.ByteInputSource
import java.io.File
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate

/**
 * Builds a standalone APK from a separately supplied converter template and one
 * verified .mcapp payload. The converter runtime is not packaged into the host APK.
 *
 * Downloading templates, requesting installation, and granting permissions are
 * deliberately handled by separate host/UI components.
 */
class ExportApkAssembler(context: Context) {
    private val appContext = context.applicationContext

    fun assemble(
        templateApk: File,
        mcappFile: File,
        outputApk: File,
        packageName: String,
        appLabel: String,
        versionName: String
    ): File {
        require(templateApk.isFile && templateApk.length() > 0L) {
            "转换器模板 APK 不存在"
        }
        require(mcappFile.isFile && mcappFile.length() in 1..MAX_MCAPP_BYTES) {
            "模块载荷不存在或体积超限"
        }
        require(packageName.matches(PACKAGE_PATTERN)) { "导出应用包名无效" }
        require(appLabel.isNotBlank() && appLabel.length <= 80 && '\u0000' !in appLabel) {
            "导出应用名称无效"
        }
        require(versionName.isNotBlank() && versionName.length <= 64) {
            "导出应用版本号无效"
        }
        require(outputApk.absoluteFile != templateApk.absoluteFile) {
            "输出路径不能覆盖转换器模板"
        }

        val parent = outputApk.absoluteFile.parentFile ?: error("无法确定导出目录")
        check(parent.exists() || parent.mkdirs()) { "无法创建导出目录" }
        val work = File(appContext.cacheDir, "apk-export-\u0024{System.nanoTime()}")
        check(work.mkdirs()) { "无法创建临时构建目录" }
        val unsigned = File(work, "assembled-unsigned.apk")
        val signed = File(work, "assembled-signed.apk")

        try {
            rewriteTemplate(templateApk, mcappFile, unsigned, packageName, appLabel, versionName)
            signAndVerify(unsigned, signed)
            val stagedOutput = File(parent, outputApk.name + ".partial")
            signed.copyTo(stagedOutput, overwrite = true)
            if (outputApk.exists()) check(outputApk.delete()) { "无法替换旧导出文件" }
            check(stagedOutput.renameTo(outputApk)) { "无法完成 APK 导出文件写入" }
            return outputApk
        } finally {
            work.deleteRecursively()
        }
    }

    private fun rewriteTemplate(
        templateApk: File,
        mcappFile: File,
        unsignedApk: File,
        packageName: String,
        appLabel: String,
        versionName: String
    ) {
        ApkModule.loadApkFile(templateApk).use { apk ->
            val manifest = apk.androidManifest ?: error("转换器模板缺少 AndroidManifest.xml")
            require(apk.isBaseModule) { "转换器模板不是独立基础 APK" }

            apk.setPackageName(packageName)
            manifest.setApplicationLabel(appLabel)
            manifest.setMainActivityClassName(EXPORTED_ACTIVITY)
            manifest.setVersionCode(1)
            manifest.setVersionName(versionName)

            val signatureEntries = apk.listInputSources()
                .map { it.alias }
                .filter { path ->
                    path.startsWith("META-INF/", ignoreCase = true) &&
                        SIGNATURE_FILE_PATTERN.matches(path.substringAfterLast('/'))
                }
            signatureEntries.forEach { apk.removeInputSource(it) }

            apk.add(ByteInputSource(mcappFile.readBytes(), EMBEDDED_ASSET))
            apk.refreshManifest()
            apk.refreshTable()
            apk.writeApk(unsignedApk)
        }
    }

    private fun signAndVerify(unsignedApk: File, signedApk: File) {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        if (!keyStore.containsAlias(SIGNING_KEY_ALIAS)) {
            val generator = KeyPairGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_RSA,
                ANDROID_KEY_STORE
            )
            generator.initialize(
                KeyGenParameterSpec.Builder(
                    SIGNING_KEY_ALIAS,
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
                )
                    .setKeySize(2048)
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                    .setUserAuthenticationRequired(false)
                    .build()
            )
            generator.generateKeyPair()
        }

        val privateKey = keyStore.getKey(SIGNING_KEY_ALIAS, null) as? PrivateKey
            ?: error("无法读取导出签名私钥")
        val certificate = keyStore.getCertificate(SIGNING_KEY_ALIAS) as? X509Certificate
            ?: error("无法读取导出签名证书")

        val signer = ApkSigner.SignerConfig.Builder(
            SIGNER_NAME,
            privateKey,
            listOf(certificate)
        ).build()

        ApkSigner.Builder(listOf(signer))
            .setInputApk(unsignedApk)
            .setOutputApk(signedApk)
            .setMinSdkVersion(MIN_SDK)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .build()
            .sign()

        val verification = ApkVerifier.Builder(signedApk).build().verify()
        check(verification.isVerified) {
            "导出 APK 签名验证失败：\u0024{verification.errors.joinToString("; ")}"
        }
    }

    companion object {
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val SIGNING_KEY_ALIAS = "dev.modularcore.export.signing.v1"
        private const val SIGNER_NAME = "ModularCore Export"
        private const val MIN_SDK = 26
        private const val MAX_MCAPP_BYTES = 270L * 1024L * 1024L
        private const val EMBEDDED_ASSET = "assets/embedded/module.mcapp"
        private const val EXPORTED_ACTIVITY = "dev.modularcore.converter.ExportedModuleActivity"
        private val PACKAGE_PATTERN = Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+")
        private val SIGNATURE_FILE_PATTERN = Regex("(?i)(MANIFEST\\.MF|[^/]+\\.(SF|RSA|DSA|EC))")
    }
}
