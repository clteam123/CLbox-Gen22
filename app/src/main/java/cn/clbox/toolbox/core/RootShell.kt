package cn.clbox.toolbox.core

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

data class CommandResult(val exitCode: Int, val output: String) {
    val success: Boolean get() = exitCode == 0
}

object RootShell {
    /** Fixed, app-authored maintenance commands only. Never accept arbitrary shell input. */
    @Synchronized
    fun run(command: String, timeoutSeconds: Long = 40): CommandResult {
        var process: Process? = null
        return try {
            val child = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            process = child
            val finished = CountDownLatch(1)
            val lock = Any()
            val logged = StringBuilder()
            var exit = -1
            thread(isDaemon = true, name = "clbox-root-reader") {
                try {
                    child.inputStream.bufferedReader().use { reader ->
                        val buffer = CharArray(2048)
                        while (true) {
                            val n = reader.read(buffer)
                            if (n < 0) break
                            synchronized(lock) {
                                val keep = minOf(n, 32768 - logged.length)
                                if (keep > 0) logged.append(buffer, 0, keep)
                            }
                        }
                    }
                    exit = child.waitFor()
                } catch (_: Exception) {
                    // The process may have been destroyed after timeout.
                } finally {
                    finished.countDown()
                }
            }
            if (!finished.await(timeoutSeconds.coerceIn(1L, 60L), TimeUnit.SECONDS)) {
                child.destroy()
                CommandResult(-2, "Root 命令超时；请检查授权或系统状态")
            } else {
                CommandResult(exit, synchronized(lock) { logged.toString().trim() })
            }
        } catch (error: Exception) {
            CommandResult(-1, error.message ?: "Root command failed")
        } finally {
            process?.destroy()
        }
    }

    fun hasRoot(): Boolean {
        val result = run("id", 12)
        return result.success && Regex("(^|\\s)uid=0(?:\\D|$)").containsMatchIn(result.output)
    }

    fun isSafePackageName(packageName: String): Boolean =
        Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$").matches(packageName)
}
