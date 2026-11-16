package com.cppcraft.studio.data

import java.io.File
import org.json.JSONObject

/** Per-project compiler / linker settings, mirroring Dev-C++'s "Compiler Options". */
data class CompilerOptions(
    var standard: String = "c++17",
    var optimization: String = "-O0",
    var warnings: String = "-Wall",
    var defines: String = "",
    var includeDirs: String = "",
    var libDirs: String = "",
    var libs: String = "",
    var extraCompileFlags: String = "",
    var extraLinkFlags: String = "",
    var targetName: String = "app",
    var cStandard: String = "c17",
    /** exe = 可执行文件, static = 静态库(.a), shared = 共享库(.so) */
    var targetType: String = "exe",
    /** debug / release 构建配置(仅作为预设标签,实际参数见各字段) */
    var profile: String = "debug",
    // 从构建中排除的文件(逗号分隔,支持相对路径通配,例如 test- 开头的路径)
    var excludeFiles: String = "",
    /** 构建前/后执行的 shell 命令(在工程目录下,使用工具链环境) */
    var preBuild: String = "",
    var postBuild: String = "",
    /** 运行配置 */
    var runArgs: String = "",
    var runWorkDir: String = "",
    var runEnv: String = "",
    /** 依赖工程(工程目录名,逗号分隔),构建时先构建它们并自动注入头文件/库路径 */
    var dependsOn: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("standard", standard)
        put("optimization", optimization)
        put("warnings", warnings)
        put("defines", defines)
        put("includeDirs", includeDirs)
        put("libDirs", libDirs)
        put("libs", libs)
        put("extraCompileFlags", extraCompileFlags)
        put("extraLinkFlags", extraLinkFlags)
        put("targetName", targetName)
        put("cStandard", cStandard)
        put("targetType", targetType)
        put("profile", profile)
        put("excludeFiles", excludeFiles)
        put("preBuild", preBuild)
        put("postBuild", postBuild)
        put("runArgs", runArgs)
        put("runWorkDir", runWorkDir)
        put("runEnv", runEnv)
        put("dependsOn", dependsOn)
    }

    companion object {
        fun fromJson(o: JSONObject) = CompilerOptions(
            standard = o.optString("standard", "c++17"),
            optimization = o.optString("optimization", "-O0"),
            warnings = o.optString("warnings", "-Wall"),
            defines = o.optString("defines", ""),
            includeDirs = o.optString("includeDirs", ""),
            libDirs = o.optString("libDirs", ""),
            libs = o.optString("libs", ""),
            extraCompileFlags = o.optString("extraCompileFlags", ""),
            extraLinkFlags = o.optString("extraLinkFlags", ""),
            targetName = o.optString("targetName", "app"),
            cStandard = o.optString("cStandard", "c17"),
            targetType = o.optString("targetType", "exe"),
            profile = o.optString("profile", "debug"),
            excludeFiles = o.optString("excludeFiles", ""),
            preBuild = o.optString("preBuild", ""),
            postBuild = o.optString("postBuild", ""),
            runArgs = o.optString("runArgs", ""),
            runWorkDir = o.optString("runWorkDir", ""),
            runEnv = o.optString("runEnv", ""),
            dependsOn = o.optString("dependsOn", ""),
        )
    }
}

data class Project(
    val dir: File,
    var name: String,
    var options: CompilerOptions,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val buildDir: File get() = File(dir, "build")
    val objDir: File get() = File(buildDir, "obj")
    val binDir: File get() = File(buildDir, "bin")
    val binary: File get() {
        val name = options.targetName.ifBlank { "app" }
        return when (options.targetType) {
            "static" -> File(binDir, "lib" + name + ".a")
            "shared" -> File(binDir, "lib" + name + ".so")
            else -> File(binDir, name)
        }
    }

    val isExecutable: Boolean get() = options.targetType == "exe"

    /** All compilable translation units, found recursively with the usual C/C++ extensions. */
    fun sources(): List<File> = dir.walkTopDown()
        .onEnter { it.name != "build" && !it.name.startsWith(".") }
        .filter { it.isFile }
        .filter { f ->
            val n = f.name.lowercase()
            (n.endsWith(".cpp") || n.endsWith(".cc") || n.endsWith(".cxx") || n.endsWith(".c") || n.endsWith(".c++")) &&
                !f.path.contains("${File.separator}build${File.separator}")
        }
        .sortedBy { it.absolutePath }
        .toList()

    fun relativePath(f: File): String = f.absolutePath.removePrefix(dir.absolutePath).trimStart(File.separatorChar)
}
