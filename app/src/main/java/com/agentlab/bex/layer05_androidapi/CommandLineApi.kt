package com.agentlab.bex.layer05_androidapi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

/** Android 本机命令执行器，以当前应用 UID 调用系统 Shell。 */
class CommandLineApi(private val homeDirectory: File) {
    data class Result(
        val exitCode: Int?,
        val stdout: String,
        val stderr: String,
        val timedOut: Boolean,
        val stdoutTruncated: Boolean,
        val stderrTruncated: Boolean,
        val workingDirectory: String,
    )

    /** 每次调用启动独立 Shell；不提升权限、不提供交互式终端或持久会话。 */
    suspend fun execute(
        command: String,
        workingDirectory: String?,
        timeoutMs: Long,
        home: File = homeDirectory,
        onOutputBytes: (Long) -> Unit = {},
        registerResource: (AutoCloseable) -> Unit = {},
    ): Result = withContext(Dispatchers.IO) {
        require(command.isNotBlank() && command.length <= 8192 && '\u0000' !in command)
        require(timeoutMs in 100..120_000)
        val directory = (workingDirectory?.let(::File) ?: homeDirectory).canonicalFile
        require(directory.isAbsolute && directory.isDirectory) { "工作目录不存在" }
        val process = ProcessBuilder("/system/bin/sh", "-c", command)
            .directory(directory)
            .apply { environment()["HOME"] = home.absolutePath; environment()["TMPDIR"] = home.absolutePath }
            .start()
        val stdout = OutputCollector()
        val stderr = OutputCollector()
        val deadline = System.nanoTime() + timeoutMs * 1_000_000
        var timedOut = false
        var reportedBytes = -1L
        val closed = AtomicBoolean(false)
        val resource = AutoCloseable {
            if (closed.compareAndSet(false, true)) {
                // 超时或取消时终止当前 Shell；系统不保证同时终止其派生的后台进程。
                try {
                    if (process.isAlive) process.destroyForcibly()
                } finally {
                    try { process.outputStream.close() } finally {
                        try { process.inputStream.close() } finally { process.errorStream.close() }
                    }
                }
            }
        }
        try {
            registerResource(resource)
            // 非交互工具不等待标准输入，避免读取输入的命令一直挂起。
            process.outputStream.close()
            while (true) {
                ensureActive()
                stdout.drain(process.inputStream)
                stderr.drain(process.errorStream)
                val collectedBytes = stdout.totalRead + stderr.totalRead
                if (collectedBytes != reportedBytes) { reportedBytes = collectedBytes; onOutputBytes(collectedBytes) }
                if (!process.isAlive) break
                if (System.nanoTime() >= deadline) {
                    timedOut = true
                    process.destroyForcibly()
                    break
                }
                delay(25)
            }
            stdout.drain(process.inputStream)
            stderr.drain(process.errorStream)
            Result(
                exitCode = if (timedOut || process.isAlive) null else process.exitValue(),
                stdout = stdout.text(),
                stderr = stderr.text(),
                timedOut = timedOut,
                stdoutTruncated = stdout.truncated,
                stderrTruncated = stderr.truncated,
                workingDirectory = directory.path,
            )
        } finally {
            resource.close()
        }
    }

    /** 持续排空管道防止阻塞；每次最多读取 64 KiB，保证超时与取消可及时检查。 */
    private class OutputCollector {
        private val output = ByteArrayOutputStream()
        private val buffer = ByteArray(8192)
        var truncated = false
            private set
        var totalRead = 0L
            private set

        fun drain(stream: InputStream) {
            var remaining = 65_536
            while (remaining > 0) {
                val available = stream.available()
                if (available <= 0) return
                val count = stream.read(buffer, 0, minOf(buffer.size, available, remaining))
                if (count <= 0) return
                totalRead += count
                val accepted = minOf(count, 65_536 - output.size())
                output.write(buffer, 0, accepted)
                if (accepted < count) truncated = true
                remaining -= count
            }
        }

        fun text(): String = output.toString("UTF-8")
    }
}
