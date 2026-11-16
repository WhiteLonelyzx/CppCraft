package com.cppcraft.studio.engine

import android.content.Context
import android.os.Build
import android.os.StatFs
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Installs and describes the on-device Clang toolchain.
 *
 * The toolchain is unpacked to `filesDir/toolchain/usr` and executed directly from
 * there. The app targets API 28 so that executing binaries from its data directory
 * stays permitted on Android 10+.
 */
class ToolchainManager(private val context: Context) {

    val root: File = File(context.filesDir, "toolchain")
    val prefix: File = File(root, "usr")
    val binDir: File = File(prefix, "bin")
    val libDir: File = File(prefix, "lib")
    val includeDir: File = File(prefix, "include")
    val resourceDir: File = File(prefix, "lib/clang/" + ToolchainManifest.CLANG_RESOURCE_DIR)
    val clang: File = File(binDir, "clang")
    val clangxx: File = File(binDir, "clang++")
    val lld: File = File(binDir, "ld.lld")
    private val marker = File(root, "install.json")
    private val debCache = File(context.cacheDir, "debs")

    val abi: String = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
    val packages: List<ToolchainManifest.Pkg> = ToolchainManifest.forAbi(abi)

    val isSupported: Boolean get() = packages.isNotEmpty()

    fun isInstalled(): Boolean =
        File(binDir, "clang-21").exists() && resourceDir.isDirectory && lld.exists()

    fun installedInfo(): JSONObject? = try {
        if (marker.exists()) JSONObject(marker.readText()) else null
    } catch (e: Exception) {
        null
    }

    fun targetTriple(api: Int = ToolchainManifest.TARGET_API): String = when {
        abi.startsWith("arm64") -> "aarch64-linux-android$api"
        abi.startsWith("x86_64") -> "x86_64-linux-android$api"
        abi.startsWith("armeabi") -> "armv7a-linux-androideabi$api"
        abi.startsWith("x86") -> "i686-linux-android$api"
        else -> "aarch64-linux-android$api"
    }

    fun downloadBytes(): Long = packages.sumOf { it.size }

    fun freeSpaceMb(): Long = try {
        val stat = StatFs(context.filesDir.absolutePath)
        stat.availableBytes / (1024 * 1024)
    } catch (e: Exception) {
        0L
    }

    /** Environment shared by every toolchain-driven process. */
    fun processEnv(workDir: File, extra: Map<String, String> = emptyMap()): Map<String, String> {
        val env = HashMap<String, String>()
        env["PATH"] = binDir.absolutePath + ":/system/bin:/system/xbin"
        env["LD_LIBRARY_PATH"] = libDir.absolutePath
        env["HOME"] = workDir.absolutePath
        env["TMPDIR"] = File(context.cacheDir, "tmp").apply { mkdirs() }.absolutePath
        env["PREFIX"] = prefix.absolutePath
        env["TERM"] = "xterm-256color"
        env["LANG"] = "en_US.UTF-8"
        env["TZ"] = "Asia/Shanghai"
        env["PYTHONHOME"] = prefix.absolutePath
        env.putAll(extra)
        return env
    }

    suspend fun uninstall() = withContext(Dispatchers.IO) {
        root.deleteRecursively()
        debCache.deleteRecursively()
    }

    data class Progress(val step: Int, val totalSteps: Int, val message: String, val fraction: Float)

    /**
     * Downloads the pinned packages (with mirror fallback), verifies their SHA-256,
     * unpacks them and prepares the prefix for execution.
     */
    suspend fun install(
        preferredMirror: Int = 0,
        onProgress: (Progress) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        if (!isSupported) throw IOException("当前 ABI ($abi) 暂不支持")
        val neededMb = 980L
        if (freeSpaceMb() < neededMb) throw IOException("存储空间不足，至少需要 ${neededMb}MB 可用空间")

        prefix.mkdirs()
        binDir.mkdirs()
        debCache.mkdirs()
        val total = packages.size + 2
        var idx = 0
        val mirrorOrder = (ToolchainManifest.mirrors.indices).map { (it + preferredMirror) % ToolchainManifest.mirrors.size }

        for (pkg in packages) {
            val dest = File(debCache, pkg.path.substringAfterLast('/'))
            if (dest.exists() && dest.length() == pkg.size && sha256(dest) == pkg.sha256) {
                idx++
                onProgress(Progress(idx, total, "已校验 ${pkg.name}", idx.toFloat() / total))
            } else {
                var ok = false
                var lastError: Exception? = null
                for (m in mirrorOrder) {
                    val url = ToolchainManifest.mirrors[m] + pkg.path
                    try {
                        download(url, dest, pkg.size) { done ->
                            val base = idx.toFloat() / total
                            val part = (done.toFloat() / pkg.size) / total
                            onProgress(Progress(idx, total, "下载 ${pkg.name} ${(done * 100 / pkg.size)}%", base + part))
                        }
                        if (sha256(dest) != pkg.sha256) throw IOException("SHA-256 校验失败")
                        ok = true
                        break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        dest.delete()
                        lastError = e
                    }
                }
                if (!ok) throw IOException("下载 ${pkg.name} 失败（已尝试全部镜像）: ${lastError?.message}")
                idx++
                onProgress(Progress(idx, total, "已下载 ${pkg.name}", idx.toFloat() / total))
            }
        }

        onProgress(Progress(idx, total, "正在解压工具链…", idx.toFloat() / total))
        for (pkg in packages) {
            val deb = File(debCache, pkg.path.substringAfterLast('/'))
            DebExtractor.extract(deb, prefix)
            deb.delete()
        }

        preparePrefix()
        idx++
        onProgress(Progress(idx, total, "正在检查编译器…", idx.toFloat() / total))
        val version = verifyVersion()
        marker.writeText(JSONObject().apply {
            put("version", version)
            put("clang", ToolchainManifest.CLANG_VERSION)
            put("abi", abi)
            put("installedAt", System.currentTimeMillis())
        }.toString(2))
        onProgress(Progress(total, total, "工具链安装完成", 1f))
    }

    private fun preparePrefix() {
        // Termux packages carry their own symlink set; make sure the driver entry points exist.
        val clang21 = File(binDir, "clang-21")
        for (name in listOf("clang", "clang++", "cc", "c++", "cpp")) {
            val link = File(binDir, name)
            if (clang21.exists() && (!link.exists() || link.length() < 1024 * 1024)) {
                link.delete()
                try {
                    android.system.Os.symlink("clang-21", link.absolutePath)
                } catch (e: Exception) {
                    clang21.copyTo(link, overwrite = true)
                    link.setExecutable(true)
                }
            }
        }
        if (lld.exists()) lld.setExecutable(true, false)
        trimUnused()
    }

    /** Removes development-only payloads to keep the footprint reasonable. */
    private fun trimUnused() {
        val junk = listOf(
            "bin/clang-tidy", "bin/clang-check", "bin/clang-tblgen",
            "bin/clang-apply-replacements", "bin/clang-change-namespace", "bin/clang-doc",
            "bin/clang-include-cleaner", "bin/clang-include-fixer", "bin/clang-installapi",
            "bin/clang-move", "bin/clang-query", "bin/clang-refactor", "bin/clang-reorder-fields",
            "bin/clang-repl", "bin/clang-scan-deps", "bin/clang-sycl-linker", "bin/clang-extdef-mapping",
            "bin/clang-linker-wrapper", "bin/clang-nvlink-wrapper", "bin/clang-offload-bundler",
            "bin/clang-offload-packager", "bin/clang-cl", "bin/amdgpu-arch", "bin/bugpoint",
            "share/doc", "share/man", "share/info", "share/locale", "include/clang-tidy",
            "lib/libclang.so", "lib/libLTO.so", "lib/liblld*.a",
            "lib/libclang*.a", "lib/liblld*.a", "lib/cmake", "lib/pkgconfig",
        )
        for (pattern in junk) {
            if (pattern.contains('*')) {
                val dir = File(prefix, pattern.substringBeforeLast('/'))
                val glob = pattern.substringAfterLast('/').replace("*", "")
                dir.listFiles()?.filter { it.name.startsWith(glob) }?.forEach { it.deleteRecursively() }
            } else {
                File(prefix, pattern).deleteRecursively()
            }
        }
        File(prefix, "libexec").deleteRecursively()
    }

    suspend fun verifyVersion(): String = withContext(Dispatchers.IO) {
        try {
            val proc = ProcessBuilder(clang.absolutePath, "--version")
                .redirectErrorStream(true)
                .apply {
                    environment().clear()
                    environment().putAll(processEnv(File(context.filesDir, "verify")))
                }
                .start()
            val text = proc.inputStream.bufferedReader().readText()
            proc.waitFor()
            if (text.contains("clang version")) text.lineSequence().first { it.contains("clang version") }.trim()
            else throw IOException(text.take(300))
        } catch (e: Exception) {
            throw IOException("编译器无法运行: ${e.message}")
        }
    }

    private fun download(url: String, dest: File, expectedSize: Long, onBytes: (Long) -> Unit) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CppCraft/1.0 (Android)")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            val tmp = File(dest.absolutePath + ".part")
            tmp.parentFile?.mkdirs()
            var done = 0L
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        onBytes(done)
                    }
                    out.fd.sync()
                }
            }
            if (done < expectedSize) throw IOException("下载不完整 ($done/$expectedSize)")
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
