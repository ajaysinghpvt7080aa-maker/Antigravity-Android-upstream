package dev.agentic.feature.terminal

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight Alpine Linux rootfs manager (~3 MB download, ~15-30 MB extracted)
 * designed for devices with limited storage.
 */
object AlpineLinuxManager {

    private const val ALPINE_VERSION = "3.20.3"
    private const val ALPINE_MIRROR = "https://dl-cdn.alpinelinux.org/alpine/v3.20/releases"

    fun getRootfsDir(context: Context): File = File(context.filesDir, "alpine-rootfs")

    fun isInstalled(context: Context): Boolean {
        val dir = getRootfsDir(context)
        return dir.exists() && File(dir, "bin/busybox").exists()
    }

    private fun detectArch(): String {
        val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        return when {
            abi.contains("arm64") || abi.contains("aarch64") -> "aarch64"
            abi.contains("armeabi") -> "armv7"
            abi.contains("x86_64") -> "x86_64"
            else -> "aarch64"
        }
    }

    suspend fun installAlpine(
        context: Context,
        onProgress: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val arch = detectArch()
            val tarballName = "alpine-minirootfs-$ALPINE_VERSION-$arch.tar.gz"
            val downloadUrl = "$ALPINE_MIRROR/$arch/$tarballName"
            val rootfsDir = getRootfsDir(context)
            rootfsDir.mkdirs()

            val archiveFile = File(context.cacheDir, tarballName)
            onProgress("Downloading $tarballName (~3 MB)...")

            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
            }
            conn.inputStream.use { input ->
                BufferedInputStream(input).use { bis ->
                    FileOutputStream(archiveFile).use { fos ->
                        bis.copyTo(fos)
                    }
                }
            }

            onProgress("Extracting Alpine Linux to ${rootfsDir.absolutePath}...")
            val extractProc = ProcessBuilder("tar", "-xzf", archiveFile.absolutePath, "-C", rootfsDir.absolutePath)
                .redirectErrorStream(true)
                .start()
            val extractOut = extractProc.inputStream.bufferedReader().readText()
            val exitCode = extractProc.waitFor()
            archiveFile.delete()

            if (exitCode != 0) {
                error("Extraction failed (exit $exitCode): $extractOut")
            }

            File(rootfsDir, "etc/resolv.conf").apply {
                parentFile?.mkdirs()
                writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
            }

            "Alpine Linux $ALPINE_VERSION ($arch) installed successfully!"
        }
    }

    suspend fun runCommand(
        context: Context,
        command: String
    ): String = withContext(Dispatchers.IO) {
        val rootfsDir = getRootfsDir(context)
        val prootBin = File(context.applicationInfo.nativeLibraryDir, "libproot.so")
        val cmdList = if (prootBin.exists() && isInstalled(context)) {
            listOf(
                prootBin.absolutePath,
                "-r", rootfsDir.absolutePath,
                "-0",
                "-w", "/root",
                "-b", "/dev",
                "-b", "/proc",
                "-b", "/sys",
                "/bin/sh", "-c", command
            )
        } else {
            val envPath = if (isInstalled(context)) {
                "${File(rootfsDir, "bin").absolutePath}:${File(rootfsDir, "usr/bin").absolutePath}:/system/bin"
            } else {
                "/system/bin:/system/xbin"
            }
            listOf("/system/bin/sh", "-c", "export PATH=$envPath; $command")
        }

        val process = ProcessBuilder(cmdList)
            .directory(if (isInstalled(context)) rootfsDir else context.filesDir)
            .redirectErrorStream(true)
            .start()

        val output = process.inputStream.bufferedReader().readText()
        process.waitFor()
        output.ifBlank { "(no output)" }
    }
}
