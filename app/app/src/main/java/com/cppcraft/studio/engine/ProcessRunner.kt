package com.cppcraft.studio.engine

import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import kotlin.concurrent.thread

/** Runs the built program and keeps a bidirectional pipe to it (interactive stdin). */
class ProgramRunner {

    @Volatile
    private var process: Process? = null
    private var writer: BufferedWriter? = null

    val isRunning: Boolean get() = process?.isAliveCompat() == true

    private fun Process.isAliveCompat(): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= 26) isAlive
        else try { exitValue(); false } catch (e: IllegalThreadStateException) { true }

    private fun Process.destroyForciblyCompat() {
        if (android.os.Build.VERSION.SDK_INT >= 26) destroyForcibly() else destroy()
    }

    fun start(
        binary: File,
        workDir: File,
        env: Map<String, String>,
        args: List<String> = emptyList(),
        onOutput: (String) -> Unit,
        onExit: (Int) -> Unit,
    ) {
        stop()
        val command = ArrayList<String>(args.size + 1)
        command.add(binary.absolutePath)
        command.addAll(args)
        val pb = ProcessBuilder(command)
        pb.directory(workDir)
        pb.redirectErrorStream(true)
        val e = pb.environment()
        e.clear()
        e.putAll(env)
        val proc = pb.start()
        process = proc
        writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
        val readerThread = thread(isDaemon = true, name = "stdout-reader") {
            try {
                val buf = ByteArray(4096)
                val input = proc.inputStream
                val sb = StringBuilder()
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    sb.append(String(buf, 0, n, Charsets.UTF_8))
                    // Flush on newline boundaries to keep the console responsive.
                    if (sb.contains('\n') || sb.length > 512) {
                        onOutput(sb.toString())
                        sb.setLength(0)
                    }
                }
                if (sb.isNotEmpty()) onOutput(sb.toString())
            } catch (ignored: Exception) {
            }
        }
        thread(isDaemon = true, name = "process-waiter") {
            val code = try { proc.waitFor() } catch (e: Exception) { -1 }
            // Let the reader drain any remaining buffered output before reporting the exit.
            try {
                readerThread.join(1500)
            } catch (ignored: InterruptedException) {
            }
            process = null
            onExit(code)
        }
    }

    fun send(text: String) {
        try {
            val w = writer ?: return
            w.write(text)
            w.flush()
        } catch (ignored: Exception) {
        }
    }

    fun stop() {
        try {
            writer?.close()
        } catch (ignored: Exception) {
        }
        writer = null
        val p = process
        if (p != null && p.isAliveCompat()) {
            p.destroy()
            thread(isDaemon = true) {
                Thread.sleep(400)
                if (p.isAliveCompat()) p.destroyForciblyCompat()
            }
        }
        process = null
    }
}
