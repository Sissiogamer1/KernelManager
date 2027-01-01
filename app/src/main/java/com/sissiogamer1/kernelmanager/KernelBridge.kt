package com.sissiogamer1.kernelmanager

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.util.concurrent.TimeUnit

data class KernelInfo(
    val release: String,
    val buildDate: String,
    val isSuzumi: Boolean,
    val rootManager: String,
    val rootAvailable: Boolean,
    val susfsVersion: String,
    val bypassSupported: Boolean,
    val bypassEnabled: Boolean,
    val bypassActive: Boolean,
    val bypassDiagnostics: String,
    val customRom: String,
)

private data class ShellResult(
    val exitCode: Int,
    val output: String,
)

private fun runRoot(script: String, timeoutMs: Long = 0): ShellResult {
    return try {
        val process = ProcessBuilder("su", "-c", script)
            .redirectErrorStream(true)
            .start()
        val output = StringBuilder()
        val reader = Thread {
            try {
                process.inputStream.bufferedReader().use { input ->
                    output.append(input.readText())
                }
            } catch (_: Exception) {
            }
        }
        reader.start()
        if (timeoutMs > 0) {
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                process.destroy()
                process.destroyForcibly()
                reader.join(500)
                return ShellResult(-2, "Root request timed out")
            }
        } else {
            process.waitFor()
        }
        reader.join(500)
        ShellResult(process.exitValue(), output.toString().trim())
    } catch (e: Exception) {
        ShellResult(-1, e.message ?: "su unavailable")
    }
}

private fun firstLine(value: String?): String {
    return value?.lineSequence()?.firstOrNull()?.trim().orEmpty()
}

private fun parseBinaryValue(value: String?): Boolean? {
    return when (firstLine(value)) {
        "1" -> true
        "0" -> false
        else -> null
    }
}

private fun runCommand(vararg command: String): String {
    return try {
        val process = ProcessBuilder(*command)
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        process.waitFor()
        output
    } catch (_: Exception) {
        ""
    }
}

private fun readProp(name: String): String = runCommand("getprop", name)

private fun resolvePackage(context: Context, packageName: String): Pair<String, String>? {
    return try {
        val info = context.packageManager.getPackageInfo(packageName, 0)
        val label = info.applicationInfo
            ?.loadLabel(context.packageManager)
            ?.toString()
            ?.trim()
            .orEmpty()
            .ifEmpty { packageName }
        val version = info.versionName?.trim().orEmpty()
        label to version
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (_: Exception) {
        null
    }
}

fun loadBasicKernelInfo(): KernelInfo {
    val procVersion = runCatching { File("/proc/version").readText().trim() }.getOrDefault("")
    val sysOsRelease = runCatching {
        File("/proc/sys/kernel/osrelease").readText().trim()
    }.getOrDefault("")
    val unameAll = runCommand("uname", "-a")
    val unameVersion = runCommand("uname", "-v")
    val unameRelease = runCommand("uname", "-r")
    val osVersion = System.getProperty("os.version").orEmpty()
    val kernelText = listOf(procVersion, sysOsRelease, unameAll, unameVersion, osVersion)
        .filter { it.isNotBlank() }
        .joinToString("\n")
    val release = Regex("^Linux version (\\S+)")
        .find(procVersion)
        ?.groupValues
        ?.get(1)
        ?: sysOsRelease.lineSequence().firstOrNull()?.trim()?.takeIf {
            it.isNotEmpty() && !it.contains(' ')
        }
        ?: unameRelease.lineSequence().firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        ?: Regex("\\b(\\d+\\.\\d+\\.\\d+\\S*)").find(kernelText)?.groupValues?.get(1)
        ?: "Unknown"
    val buildDate = Regex(
        "((?:Mon|Tue|Wed|Thu|Fri|Sat|Sun) [A-Z][a-z]{2} +\\d{1,2} \\d{2}:\\d{2}:\\d{2} \\S+ \\d{4})",
    ).find(kernelText)?.groupValues?.get(1)
        ?: Regex("#\\d+\\s+(?:SMP\\s+)?(?:PREEMPT\\w*\\s+)?(.+)")
            .find(unameVersion)
            ?.groupValues
            ?.get(1)
            ?.trim()
        ?: "Unknown"
    val isSuzumi = release.contains("suzumi", ignoreCase = true) ||
        kernelText.contains("suzumi-gki", ignoreCase = true)
    val shinkaiVersion = readProp("ro.shinkai.version")
    val lineageVersion = readProp("ro.lineage.version").ifEmpty {
        readProp("ro.lineage.build.version")
    }
    val crdroidVersion = readProp("ro.crdroid.version")
    val evolutionVersion = readProp("ro.evolution.version")
    val customRom = when {
        shinkaiVersion.isNotEmpty() -> "Shinkai $shinkaiVersion"
        lineageVersion.isNotEmpty() -> "LineageOS $lineageVersion"
        crdroidVersion.isNotEmpty() -> "crDroid $crdroidVersion"
        evolutionVersion.isNotEmpty() -> "Evolution X $evolutionVersion"
        else -> readProp("ro.build.display.id").ifEmpty { "Unknown" }
    }
    return KernelInfo(
        release = release,
        buildDate = buildDate,
        isSuzumi = isSuzumi,
        rootManager = "Checking...",
        rootAvailable = false,
        susfsVersion = "Checking...",
        bypassSupported = false,
        bypassEnabled = false,
        bypassActive = false,
        bypassDiagnostics = "",
        customRom = customRom,
    )
}

fun loadRootKernelInfo(context: Context, base: KernelInfo): KernelInfo {
    val script = listOf(
        "id 2>/dev/null",
        "echo __SEP__",
        "cat /proc/self/attr/current 2>/dev/null",
        "echo __SEP__",
        "/data/adb/ksud debug package 2>/dev/null",
        "echo __SEP__",
        "/data/adb/ksud debug info 2>/dev/null",
        "echo __SEP__",
        "/data/adb/ksud --version 2>/dev/null | head -1 || true",
        "echo __SEP__",
        "magisk -v 2>/dev/null | head -1 || true",
        "echo __SEP__",
        "command -v apd 2>/dev/null; apd -V 2>/dev/null | head -1 || true",
        "echo __SEP__",
        "grep -m1 'susfs is initialized' /data/adb/ksu/log/dmesg.log 2>/dev/null || dmesg 2>/dev/null | grep -m1 'susfs is initialized'",
        "echo __SEP__",
        "ls -d /data/adb/ksu /data/adb/magisk /data/adb/ap /data/adb/apd 2>/dev/null || true",
        "echo __SEP__",
        "cat /sys/class/power_supply/battery/bypass_charging_supported 2>/dev/null",
        "echo __SEP__",
        "cat /sys/class/power_supply/battery/bypass_charging 2>/dev/null",
        "echo __SEP__",
        "cat /sys/class/power_supply/battery/bypass_charging_active 2>/dev/null",
        "echo __SEP__",
        "cat /sys/class/power_supply/battery/bypass_charging_diagnostics 2>/dev/null",
        "echo __SEP__",
        "cat /proc/version 2>/dev/null",
        "echo __SEP__",
        "cat /proc/sys/kernel/osrelease 2>/dev/null",
        "echo __SEP__",
        "cat /proc/sys/kernel/version 2>/dev/null",
        "exit 0",
    ).joinToString("\n")
    val result = runRoot(script)
    val parts = result.output.split("__SEP__").map { it.trim() }
    val rootAvailable = parts.getOrNull(0)?.contains("uid=0") == true
    if (!rootAvailable && base.rootAvailable) {
        return base
    }
    val rootContext = firstLine(parts.getOrNull(1)).lowercase()
    val ksuManagerPackage = firstLine(parts.getOrNull(2))
        .takeIf { it.matches(Regex("[A-Za-z0-9_.]+")) && !it.contains("not found") }
    val ksudInfo = parts.getOrNull(3).orEmpty()
    val ksudLine = firstLine(parts.getOrNull(4))
    val ksudVersion = Regex("ksud\\s+(\\S+)").find(ksudLine)?.groupValues?.get(1)
    val magiskLine = firstLine(parts.getOrNull(5))
        .takeIf { it.isNotEmpty() && !it.contains("not found") }
    val magiskVersion = magiskLine?.substringBefore(':')?.trim()?.takeIf { it.isNotEmpty() }
    val apdLine = firstLine(parts.getOrNull(6))
        .takeIf { it.isNotEmpty() && !it.contains("not found") }
    val susfsLine = parts.getOrNull(7).orEmpty()
    val susfsVersion = Regex("version:\\s*(\\S+)").find(susfsLine)?.groupValues?.get(1)
    val adbDirs = parts.getOrNull(8).orEmpty()
    val bypassSupportedRaw = parseBinaryValue(parts.getOrNull(9))
    val bypassEnabledRaw = parseBinaryValue(parts.getOrNull(10))
    val bypassActiveRaw = parseBinaryValue(parts.getOrNull(11))
    val bypassDiagnosticsRaw = firstLine(parts.getOrNull(12))
    val rootProcVersion = parts.getOrNull(13).orEmpty().trim()
    val rootOsRelease = parts.getOrNull(14).orEmpty().lineSequence().firstOrNull()?.trim().orEmpty()
    val rootKernelText = listOf(rootProcVersion, rootOsRelease)
        .filter { it.isNotBlank() }
        .joinToString("\n")
    val ksudKernelVersion = Regex("version:\\s*(\\d+)").find(ksudInfo)?.groupValues?.get(1)

    val activeRoot = when {
        rootContext.contains("ksu") -> "KernelSU"
        rootContext.contains("magisk") -> "Magisk"
        rootContext.contains("apatch") -> "APatch"
        magiskVersion != null -> "Magisk"
        apdLine != null -> "APatch"
        ksuManagerPackage != null || ksudVersion != null -> "KernelSU"
        adbDirs.contains("/data/adb/magisk") -> "Magisk"
        adbDirs.contains("/data/adb/ap") -> "APatch"
        adbDirs.contains("/data/adb/ksu") -> "KernelSU"
        else -> null
    }

    val rootManager = when {
        !rootAvailable -> "Root access required"
        activeRoot == "KernelSU" -> {
            val activeManager = ksuManagerPackage?.let { resolvePackage(context, it) }
            when {
                activeManager != null -> {
                    val version = activeManager.second.trimStart('v')
                    if (version.isEmpty()) activeManager.first else "${activeManager.first} $version"
                }
                ksuManagerPackage != null -> "$ksuManagerPackage (not installed)"
                ksudVersion != null -> "KernelSU $ksudVersion"
                ksudKernelVersion != null -> "KernelSU ($ksudKernelVersion)"
                else -> "KernelSU"
            }
        }
        activeRoot == "Magisk" -> {
            if (magiskVersion != null) "Magisk $magiskVersion" else "Magisk"
        }
        activeRoot == "APatch" -> {
            val version = apdLine?.substringAfterLast(' ')?.trim()?.takeIf {
                it.matches(Regex("[vV]?[0-9][0-9A-Za-z._-]*"))
            }
            if (version != null) "APatch $version" else "APatch"
        }
        else -> "Not detected"
    }
    val susfsDisplay = when {
        susfsVersion != null -> susfsVersion
        !rootAvailable -> "Unknown (root required)"
        else -> "Not detected"
    }

    val rootRelease = Regex("^Linux version (\\S+)")
        .find(rootProcVersion)
        ?.groupValues
        ?.get(1)
        ?: rootOsRelease.takeIf { it.isNotEmpty() && !it.contains(' ') }
        ?: base.release
    val rootBuildDate = Regex(
        "((?:Mon|Tue|Wed|Thu|Fri|Sat|Sun) [A-Z][a-z]{2} +\\d{1,2} \\d{2}:\\d{2}:\\d{2} \\S+ \\d{4})",
    ).find(rootProcVersion)?.groupValues?.get(1) ?: base.buildDate
    val isSuzumi = base.isSuzumi ||
        rootRelease.contains("suzumi", ignoreCase = true) ||
        rootKernelText.contains("suzumi-gki", ignoreCase = true)
    val bypassSupported = if (isSuzumi && rootAvailable && bypassSupportedRaw != null) {
        bypassSupportedRaw
    } else {
        base.bypassSupported
    }
    val bypassEnabled = if (rootAvailable && bypassEnabledRaw != null) {
        bypassEnabledRaw
    } else {
        base.bypassEnabled
    }
    val bypassActive = if (rootAvailable && bypassActiveRaw != null) {
        bypassActiveRaw
    } else {
        base.bypassActive
    }
    val bypassDiagnostics = bypassDiagnosticsRaw.ifEmpty { base.bypassDiagnostics }

    return base.copy(
        release = rootRelease,
        buildDate = rootBuildDate,
        isSuzumi = isSuzumi,
        rootManager = rootManager,
        rootAvailable = rootAvailable,
        susfsVersion = susfsDisplay,
        bypassSupported = bypassSupported,
        bypassEnabled = bypassEnabled,
        bypassActive = bypassActive,
        bypassDiagnostics = bypassDiagnostics,
    )
}

fun loadBypassState(base: KernelInfo): KernelInfo? {
    val script = listOf(
        "cat /sys/class/power_supply/battery/bypass_charging 2>/dev/null",
        "echo __SEP__",
        "cat /sys/class/power_supply/battery/bypass_charging_active 2>/dev/null",
        "echo __SEP__",
        "cat /sys/class/power_supply/battery/bypass_charging_diagnostics 2>/dev/null",
        "exit 0",
    ).joinToString("\n")
    val result = runRoot(script)
    if (result.exitCode != 0) return null
    val parts = result.output.split("__SEP__").map { it.trim() }
    val enabled = parseBinaryValue(parts.getOrNull(0)) ?: return null
    val active = parseBinaryValue(parts.getOrNull(1)) ?: return null
    val diagnostics = firstLine(parts.getOrNull(2)).ifEmpty { base.bypassDiagnostics }
    return base.copy(
        bypassEnabled = base.rootAvailable && enabled,
        bypassActive = base.rootAvailable && active,
        bypassDiagnostics = diagnostics,
    )
}

data class BypassStatus(
    val isSuzumi: Boolean,
    val supported: Boolean,
    val enabled: Boolean,
    val active: Boolean,
    val diagnostics: String = "",
)

private fun readBatterySysfs(name: String): String? {
    return runCatching {
        File("/sys/class/power_supply/battery/$name").readText().trim()
    }.getOrNull()
}

private fun readKernelIdentityText(timeoutMs: Long = 0): String {
    val directProcVersion = runCatching {
        File("/proc/version").readText().trim()
    }.getOrDefault("")
    val directOsRelease = runCatching {
        File("/proc/sys/kernel/osrelease").readText().trim()
    }.getOrDefault("")
    val direct = listOf(directProcVersion, directOsRelease)
        .filter { it.isNotBlank() }
        .joinToString("\n")
    if (direct.contains("suzumi-gki", ignoreCase = true) ||
        direct.contains("suzumi", ignoreCase = true)
    ) {
        return direct
    }
    val script = listOf(
        "cat /proc/version 2>/dev/null",
        "echo __SEP__",
        "cat /proc/sys/kernel/osrelease 2>/dev/null",
        "exit 0",
    ).joinToString("\n")
    val result = runRoot(script, timeoutMs)
    if (result.exitCode != 0) return direct
    val parts = result.output.split("__SEP__").map { it.trim() }
    return (parts + direct)
        .filter { it.isNotBlank() }
        .joinToString("\n")
}

fun loadBypassStatus(timeoutMs: Long = 0): BypassStatus? {
    val kernelText = readKernelIdentityText(timeoutMs)
    val isSuzumi = kernelText.contains("suzumi-gki", ignoreCase = true) ||
        kernelText.contains("suzumi", ignoreCase = true)
    if (!isSuzumi) {
        return BypassStatus(
            isSuzumi = false,
            supported = false,
            enabled = false,
            active = false,
        )
    }
    val directSupported = parseBinaryValue(readBatterySysfs("bypass_charging_supported"))
    val directEnabled = parseBinaryValue(readBatterySysfs("bypass_charging"))
    val directActive = parseBinaryValue(readBatterySysfs("bypass_charging_active"))
    if (directSupported != null && directEnabled != null && directActive != null) {
        return BypassStatus(
            isSuzumi = true,
            supported = directSupported,
            enabled = directSupported && directEnabled,
            active = directSupported && directActive,
        )
    }
    val script = listOf(
        "cat /sys/class/power_supply/battery/bypass_charging_supported 2>/dev/null",
        "echo __SEP__",
        "cat /sys/class/power_supply/battery/bypass_charging 2>/dev/null",
        "echo __SEP__",
        "cat /sys/class/power_supply/battery/bypass_charging_active 2>/dev/null",
        "exit 0",
    ).joinToString("\n")
    val result = runRoot(script, timeoutMs)
    if (result.exitCode != 0) return null
    val parts = result.output.split("__SEP__").map { it.trim() }
    val supported = parseBinaryValue(parts.getOrNull(0)) ?: return null
    val enabled = parseBinaryValue(parts.getOrNull(1)) ?: return null
    val active = parseBinaryValue(parts.getOrNull(2)) ?: return null
    return BypassStatus(
        isSuzumi = true,
        supported = supported,
        enabled = supported && enabled,
        active = supported && active,
    )
}

fun toggleBypassCharging(timeoutMs: Long = 0): Result<BypassStatus> {
    val script = listOf(
        "p=/sys/class/power_supply/battery/bypass_charging",
        "s=/sys/class/power_supply/battery/bypass_charging_supported",
        "if [ \"\$(cat \$s 2>/dev/null)\" != \"1\" ]; then " +
            "echo \"Bypass charging is not supported by this kernel\"; exit 2; fi",
        "if [ \"\$(cat \$p 2>/dev/null)\" = \"1\" ]; then n=0; else n=1; fi",
        "echo \"\$n\" > \"\$p\" || exit 3",
        "echo __SEP__",
        "cat \"\$p\" 2>/dev/null",
        "echo __SEP__",
        "cat \"\${p}_active\" 2>/dev/null",
        "echo __SEP__",
        "cat \"\$s\" 2>/dev/null",
        "exit 0",
    ).joinToString("\n")
    val result = runRoot(script, timeoutMs)
    if (result.exitCode != 0) {
        val message = result.output.lineSequence().firstOrNull()?.trim().orEmpty()
        return Result.failure(
            IllegalStateException(message.ifEmpty { "Unable to update bypass charging" }),
        )
    }
    val parts = result.output.split("__SEP__").map { it.trim() }
    val enabled = parseBinaryValue(parts.getOrNull(1))
        ?: return Result.failure(IllegalStateException("Kernel did not report bypass state"))
    val active = parseBinaryValue(parts.getOrNull(2))
        ?: return Result.failure(IllegalStateException("Kernel did not report bypass state"))
    val supported = parseBinaryValue(parts.getOrNull(3))
        ?: return Result.failure(IllegalStateException("Kernel did not report bypass state"))
    return Result.success(
        BypassStatus(
            isSuzumi = true,
            supported = supported,
            enabled = supported && enabled,
            active = supported && active,
        ),
    )
}

fun setBypassCharging(enable: Boolean, timeoutMs: Long = 0): Result<BypassStatus> {
    val value = if (enable) "1" else "0"
    val script = listOf(
        "p=/sys/class/power_supply/battery/bypass_charging",
        "s=/sys/class/power_supply/battery/bypass_charging_supported",
        "echo \"$value\" > \"\$p\" || exit 3",
        "echo __SEP__",
        "cat \"\$p\" 2>/dev/null",
        "echo __SEP__",
        "cat \"\${p}_active\" 2>/dev/null",
        "echo __SEP__",
        "cat \"\$s\" 2>/dev/null",
        "echo __SEP__",
        "cat \"\${p}_diagnostics\" 2>/dev/null",
        "exit 0",
    ).joinToString("\n")
    val result = runRoot(script, timeoutMs)
    if (result.exitCode != 0) {
        val message = result.output.lineSequence().firstOrNull()?.trim().orEmpty()
        return Result.failure(
            IllegalStateException(message.ifEmpty { "Root access is required to toggle bypass charging" }),
        )
    }
    val parts = result.output.split("__SEP__").map { it.trim() }
    val readBack = parseBinaryValue(parts.getOrNull(1))
        ?: return Result.failure(IllegalStateException("Kernel did not report bypass state"))
    if (readBack != enable) {
        return Result.failure(IllegalStateException("Kernel did not accept the bypass value"))
    }
    val active = parseBinaryValue(parts.getOrNull(2)) ?: false
    val supported = parseBinaryValue(parts.getOrNull(3)) ?: true
    val diagnostics = firstLine(parts.getOrNull(4))
    return Result.success(
        BypassStatus(
            isSuzumi = true,
            supported = supported,
            enabled = supported && readBack,
            active = supported && active,
            diagnostics = diagnostics,
        ),
    )
}
