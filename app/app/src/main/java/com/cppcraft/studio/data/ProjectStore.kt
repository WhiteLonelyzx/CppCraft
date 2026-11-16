package com.cppcraft.studio.data

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

class ProjectStore(private val rootDir: File) {

    init {
        rootDir.mkdirs()
    }

    fun list(): List<Project> {
        val dirs = rootDir.listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { load(it) }.sortedByDescending { it.createdAt }
    }

    fun create(name: String, files: Map<String, String>): Project {
        val slug = sanitize(name)
        var dir = File(rootDir, slug)
        var i = 2
        while (dir.exists()) {
            dir = File(rootDir, "$slug-$i")
            i++
        }
        dir.mkdirs()
        for ((path, content) in files) {
            val f = File(dir, path)
            f.parentFile?.mkdirs()
            f.writeText(content)
        }
        val project = Project(dir = dir, name = name, options = CompilerOptions(targetName = slug))
        save(project)
        return project
    }

    // ---------------------------------------------------------------- solutions

    /** Writes several projects into one .cppsln archive (solution.json + projects/<dir>/...). */
    fun exportSolution(projects: List<Project>, output: java.io.OutputStream, name: String) {
        java.util.zip.ZipOutputStream(output).use { zip ->
            val meta = JSONObject()
                .put("format", "cppcraft-solution")
                .put("version", 1)
                .put("name", name)
                .put("createdAt", System.currentTimeMillis())
            val arr = JSONArray()
            projects.forEach { p ->
                arr.put(JSONObject().put("dir", p.dir.name).put("name", p.name).put("targetType", p.options.targetType))
            }
            meta.put("projects", arr)
            zip.putNextEntry(java.util.zip.ZipEntry("solution.json"))
            zip.write(meta.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            projects.forEach { p ->
                p.dir.walkTopDown()
                    .filter { f -> f.isFile && !f.path.contains("/build/") && !f.path.contains("/.git/") }
                    .forEach { f ->
                        val rel = f.relativeTo(p.dir).invariantSeparatorsPath
                        zip.putNextEntry(java.util.zip.ZipEntry("projects/" + p.dir.name + "/" + rel))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
        }
    }

    fun isSolutionFile(file: File): Boolean {
        return try {
            java.util.zip.ZipFile(file).use { zip -> zip.getEntry("solution.json") != null }
        } catch (e: Exception) {
            false
        }
    }

    /** Imports every project from a solution archive; returns the imported projects. */
    fun importSolution(file: File): List<Project> {
        val staging = File(rootDir.parentFile, "solution-tmp-" + System.currentTimeMillis())
        staging.mkdirs()
        val stagingPath = staging.canonicalPath
        try {
            java.util.zip.ZipFile(file).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val raw = entry.name.replace('\\', '/').trimStart('/')
                    if (raw.isEmpty() || raw.contains("..")) continue
                    if (raw == "solution.json") continue
                    if (!raw.startsWith("projects/")) continue
                    val rest = raw.removePrefix("projects/")
                    if (rest.isEmpty()) continue
                    val dest = File(staging, rest)
                    val canonical = dest.canonicalPath
                    if (!canonical.startsWith(stagingPath + File.separator)) throw IllegalStateException("非法路径: " + raw)
                    if (entry.isDirectory) dest.mkdirs()
                    else {
                        dest.parentFile?.mkdirs()
                        zip.getInputStream(entry).use { input -> dest.outputStream().use { input.copyTo(it) } }
                    }
                }
            }
            val result = ArrayList<Project>()
            val projectsRoot = File(staging, "projects")
            val dirs = projectsRoot.listFiles { f -> f.isDirectory } ?: emptyArray()
            for (src in dirs) {
                val slug = sanitize(src.name)
                var target = File(rootDir, slug)
                var i = 2
                while (target.exists()) {
                    target = File(rootDir, "$slug-" + i)
                    i++
                }
                src.copyRecursively(target, overwrite = true)
                val project = load(target) ?: continue
                save(project)
                result += project
            }
            return result
        } finally {
            staging.deleteRecursively()
        }
    }

    /** Imports a ZIP archive as a new project (flattens a single top-level folder). */
    fun importZip(input: java.io.InputStream, preferredName: String): Project {
        val slug = sanitize(preferredName.ifBlank { "imported" })
        var dir = File(rootDir, slug)
        var i = 2
        while (dir.exists()) {
            dir = File(rootDir, "$slug-$i")
            i++
        }
        dir.mkdirs()
        val rootPath = dir.canonicalPath
        try {
            java.util.zip.ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val raw = entry.name.replace('\\', '/').trimStart('/')
                    if (raw.isNotEmpty() && !raw.contains("..")) {
                        val dest = File(dir, raw)
                        val canonical = dest.canonicalPath
                        if (!canonical.startsWith(rootPath + File.separator) && canonical != rootPath) {
                            throw IllegalStateException("压缩包包含非法路径: " + raw)
                        }
                        if (entry.isDirectory) {
                            dest.mkdirs()
                        } else {
                            dest.parentFile?.mkdirs()
                            dest.outputStream().use { zip.copyTo(it) }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            val children = dir.listFiles() ?: emptyArray()
            if (children.size == 1 && children[0].isDirectory) {
                val sub = children[0]
                sub.listFiles()?.forEach { it.renameTo(File(dir, it.name)) }
                sub.delete()
            }
            val existing = File(dir, ".cppcraft/project.json")
            if (existing.exists()) return load(dir) ?: throw IllegalStateException("工程配置损坏")
            val sources = dir.walkTopDown()
                .filter { it.isFile && it.extension.lowercase() in setOf("cpp", "cc", "cxx", "c", "h", "hpp") }
                .toList()
            if (sources.isEmpty()) throw IllegalStateException("压缩包里没有 C/C++ 源文件")
            val project = Project(dir = dir, name = preferredName.ifBlank { slug }, options = CompilerOptions(targetName = slug))
            save(project)
            return project
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
    }

    fun load(dir: File): Project? {
        return try {
            val meta = File(dir, ".cppcraft/project.json")
            if (meta.exists()) {
                val o = JSONObject(meta.readText())
                Project(
                    dir = dir,
                    name = o.optString("name", dir.name),
                    options = CompilerOptions.fromJson(o.optJSONObject("options") ?: JSONObject()),
                    createdAt = o.optLong("createdAt", dir.lastModified())
                )
            } else {
                val sources = dir.walkTopDown().filter { it.isFile && it.extension.lowercase() in setOf("cpp", "cc", "cxx", "c", "h", "hpp") }.toList()
                if (sources.isEmpty()) null
                else Project(dir = dir, name = dir.name, options = CompilerOptions(targetName = dir.name))
            }
        } catch (e: Exception) {
            null
        }
    }

    fun save(project: Project) {
        val folder = File(project.dir, ".cppcraft")
        folder.mkdirs()
        val json = JSONObject().apply {
            put("name", project.name)
            put("createdAt", project.createdAt)
            put("options", project.options.toJson())
            put("files", JSONArray(project.sources().map { project.relativePath(it) }))
        }
        File(folder, "project.json").writeText(json.toString(2))
    }

    fun delete(project: Project): Boolean = project.dir.deleteRecursively()

    fun rename(project: Project, newName: String) {
        project.name = newName
        save(project)
    }

    fun createFile(project: Project, relative: String): File {
        val f = File(project.dir, relative)
        f.parentFile?.mkdirs()
        if (!f.exists()) f.writeText("")
        return f
    }

    fun canUseFileName(project: Project, relative: String): Boolean {
        val f = File(project.dir, relative)
        return !f.exists()
    }

    private fun sanitize(name: String): String {
        val cleaned = name.trim().replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
        return cleaned.ifBlank { "项目" }.take(40)
    }
}
