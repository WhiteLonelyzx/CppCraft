package com.cppcraft.studio.engine

import java.io.File
import java.io.OutputStream
import kotlin.concurrent.thread

/**
 * A real PTY session: a tiny C helper (compiled at runtime with the bundled
 * clang) opens a pseudo terminal and runs an interactive shell on it. The app
 * talks to the helper through stdin/stdout pipes.
 */
class PtyTerminal(
    private val toolchain: ToolchainManager,
    private val workDir: File,
    private val helper: File,
    private val onOutput: (String) -> Unit,
    private val onExit: () -> Unit,
    private val useRoot: Boolean = false,
) {
    private var process: Process? = null
    private var stdin: OutputStream? = null

    fun start(): Boolean {
        return try {
            val pb = if (useRoot) ProcessBuilder("su", "-c", helper.absolutePath) else ProcessBuilder(helper.absolutePath)
            pb.directory(workDir)
            pb.redirectErrorStream(true)
            val env = pb.environment()
            env.clear()
            env.putAll(toolchain.processEnv(workDir))
            env["TERM"] = "xterm-256color"
            env["HOME"] = workDir.absolutePath
            val proc = pb.start()
            process = proc
            stdin = proc.outputStream
            thread(isDaemon = true, name = "pty-reader") {
                val input = proc.inputStream
                val buffer = ByteArray(4096)
                val pending = StringBuilder()
                try {
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        pending.append(String(buffer, 0, n, Charsets.UTF_8))
                        // Emit complete text; keep a small tail for partial UTF-8 sequences.
                        if (pending.length > 2) {
                            val text = stripAnsi(pending.toString())
                            pending.setLength(0)
                            onOutput(text)
                        }
                    }
                } catch (ignored: Exception) {
                }
                if (pending.isNotEmpty()) onOutput(stripAnsi(pending.toString()))
                onExit()
            }
            true
        } catch (e: Exception) {
            onOutput("\r\n无法启动 PTY: " + (e.message ?: "") + "\r\n")
            false
        }
    }

    fun write(text: String) {
        try {
            val out = stdin ?: return
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
        } catch (ignored: Exception) {
        }
    }

    fun stop() {
        try { stdin?.close() } catch (ignored: Exception) {}
        stdin = null
        val p = process
        process = null
        try { p?.destroy() } catch (ignored: Exception) {}
    }

    companion object {
        private val ansi = Regex("\\u001B\\[[0-9;?]*[ -/]*[@-~]|\\u001B\\][^\\u0007]*\\u0007")

        fun stripAnsi(text: String): String = ansi.replace(text, "").replace("\r\n", "\n")

        /** Compiles the PTY helper on first use; returns null when compilation fails. */
        fun ensureHelper(toolchain: ToolchainManager, filesDir: File): File? {
            val helper = File(filesDir, "pty-v2")
            if (helper.exists() && helper.canExecute()) return helper
            if (!toolchain.isInstalled()) return null
            return try {
                val source = File(filesDir, "pty-v2.c")
                source.writeText(SOURCE)
                val prefix = toolchain.prefix
                val triple = toolchain.targetTriple()
                val archDir = if (triple.startsWith("aarch64")) "aarch64-linux-android" else "x86_64-linux-android"
                val cmd = listOf(
                    toolchain.clang.absolutePath,
                    "--target=" + triple,
                    "--sysroot=" + prefix.absolutePath,
                    "-resource-dir", toolchain.resourceDir.absolutePath,
                    "-isystem", File(toolchain.includeDir, archDir).absolutePath,
                    "-fuse-ld=lld",
                    "-B" + toolchain.binDir.absolutePath,
                    source.absolutePath,
                    "-o", helper.absolutePath,
                )
                val pb = ProcessBuilder(cmd)
                pb.directory(filesDir)
                pb.redirectErrorStream(true)
                val env = pb.environment()
                env.clear()
                env.putAll(toolchain.processEnv(filesDir))
                val proc = pb.start()
                proc.inputStream.bufferedReader().readText()
                val code = proc.waitFor()
                if (code == 0 && helper.exists()) {
                    helper.setExecutable(true)
                    helper
                } else null
            } catch (e: Exception) {
                null
            }
        }

        private val SOURCE = """
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>
#include <pty.h>
#include <sys/select.h>
#include <sys/ioctl.h>
#include <sys/wait.h>
#include <termios.h>

int main(void) {
    int master, slave;
    if (openpty(&master, &slave, NULL, NULL, NULL) != 0) { perror("openpty"); return 1; }
    pid_t pid = fork();
    if (pid == 0) {
        setsid();
        ioctl(slave, TIOCSCTTY, 0);
        dup2(slave, 0); dup2(slave, 1); dup2(slave, 2);
        close(master); close(slave);
        execl("/system/bin/sh", "sh", "-i", NULL);
        _exit(1);
    }
    close(slave);
    struct termios tio;
    tcgetattr(master, &tio);
    cfmakeraw(&tio);
    tcsetattr(master, TCSANOW, &tio);
    fd_set fds;
    char buf[4096];
    while (1) {
        FD_ZERO(&fds); FD_SET(0, &fds); FD_SET(master, &fds);
        int nfds = (master > 0 ? master : 0) + 1;
        if (select(nfds, &fds, NULL, NULL, NULL) < 0) break;
        if (FD_ISSET(0, &fds)) {
            ssize_t n = read(0, buf, sizeof buf);
            if (n <= 0) break;
            write(master, buf, n);
        }
        if (FD_ISSET(master, &fds)) {
            ssize_t n = read(master, buf, sizeof buf);
            if (n <= 0) break;
            write(1, buf, n);
        }
    }
    int st; waitpid(pid, &st, 0);
    return 0;
}
"""
    }
}
