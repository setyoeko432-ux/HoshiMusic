package com.naomi.hoshimusic.ui

import com.naomi.hoshimusic.playback.route.RouteType
import kotlin.math.roundToInt

internal object TechnicalInfoFormatters {

    /**
     * Kata bawaan Android yang tidak membawa informasi nama perangkat, misalnya
     * "USB Audio", "Wired Headset", atau "Internal Speaker". Kalau seluruh sisa
     * nama hanya berisi kata-kata ini, device dianggap tidak teridentifikasi dan
     * label route dipakai sebagai gantinya.
     */
    private val GENERIC_TOKENS = setOf(
        "audio", "output", "device", "android", "unknown", "default",
        "wired", "accessory", "usb", "usbc", "dac", "line", "analog", "dongle",
        "headset", "headphones", "headphone", "earphone", "earphones",
        "handset", "bt", "bluetooth", "ble", "speaker", "loudspeaker", "internal",
        "hdmi", "cast"
    )

    private val WHITESPACE = Regex("\\s+")
    private val BLUETOOTH_WORD = Regex("\\bBluetooth\\b", RegexOption.IGNORE_CASE)
    private val USB_C_WORD = Regex("\\bUSB-C\\b", RegexOption.IGNORE_CASE)
    private val USB_WORD = Regex("\\bUSB\\b", RegexOption.IGNORE_CASE)
    private val DAC_WORD = Regex("\\bDAC\\b", RegexOption.IGNORE_CASE)
    private val SEPARATOR_HYPHEN = Regex("\\s+-\\s+|^-+|-+$")

    private fun routeFallback(routeType: RouteType, original: String): String = when (routeType) {
        RouteType.HEADPHONES -> "Jack 3.5mm"
        RouteType.SPEAKER -> "Speaker Internal"
        RouteType.BLUETOOTH -> "Perangkat Bluetooth"
        RouteType.USB -> "External DAC"
        RouteType.HDMI -> "HDMI"
        RouteType.WATCH -> "Jam Tangan"
        RouteType.CAST -> "Cast"
        else -> original.ifBlank { "Perangkat Audio" }
    }

    fun cleanDeviceName(name: String, routeType: RouteType): String {
        var cleaned = name

        if (routeType == RouteType.BLUETOOTH) {
            cleaned = cleaned.replace(BLUETOOTH_WORD, "")
        } else if (routeType == RouteType.USB) {
            cleaned = cleaned.replace(USB_C_WORD, "")
                .replace(USB_WORD, "")
                .replace(DAC_WORD, "")
        }

        // Pertahankan hyphen di nomor model ("WH-1000XM4", "HD-600"),
        // hanya buang bullet, titik dua, atau hyphen pemisah antar kata.
        cleaned = cleaned.replace("•", " ")
            .replace(":", " ")
            .replace(SEPARATOR_HYPHEN, " ")
            .replace(WHITESPACE, " ")
            .trim()

        val tokens = cleaned.split(' ').filter { it.isNotBlank() }.toMutableList()
        val hasIdentifiableWord = tokens.any { it.lowercase() !in GENERIC_TOKENS }
        if (!hasIdentifiableWord) return routeFallback(routeType, name)

        while (tokens.size > 1 && tokens.first().lowercase() in GENERIC_TOKENS) {
            tokens.removeAt(0)
        }
        while (tokens.size > 1 && tokens.last().lowercase() in GENERIC_TOKENS) {
            tokens.removeAt(tokens.lastIndex)
        }

        val result = tokens.joinToString(" ").trim()
        return result.ifBlank { routeFallback(routeType, name) }
    }

    fun formatKhz(hz: Int): String {
        if (hz <= 0) return "Belum tersedia"
        val khzTenths = (hz / 100f).roundToInt()
        val formatted = if (khzTenths % 10 == 0) {
            (khzTenths / 10).toString()
        } else {
            val whole = khzTenths / 10
            val frac = khzTenths % 10
            "$whole,$frac"
        }
        return "$formatted kHz"
    }

    fun formatResolution(bitDepth: Int, sampleRate: Int): String {
        val bitStr = if (bitDepth > 0) "$bitDepth-bit" else ""
        val khzStr = if (sampleRate > 0) formatKhz(sampleRate) else ""

        return when {
            bitStr.isNotEmpty() && khzStr.isNotEmpty() -> "$bitStr / $khzStr"
            bitStr.isNotEmpty() -> bitStr
            khzStr.isNotEmpty() -> khzStr
            else -> "Belum tersedia"
        }
    }

    fun formatBitrate(bitrate: Int): String {
        return if (bitrate > 0) {
            if (bitrate >= 1000) "${(bitrate + 500) / 1000} kbps" else "$bitrate bps"
        } else "Belum tersedia"
    }

    fun formatRouteType(type: RouteType): String {
        return when (type) {
            RouteType.BLUETOOTH -> "Bluetooth"
            RouteType.USB -> "USB"
            RouteType.HEADPHONES -> "Kabel (Jack)"
            RouteType.SPEAKER -> "Internal"
            RouteType.HDMI -> "HDMI"
            RouteType.WATCH -> "Jam Tangan"
            RouteType.CAST -> "Cast"
            else -> "Tidak diketahui"
        }
    }

    fun formatMime(mime: String): String {
        val baseMime = mime.substringBefore(";").trim()
        if (baseMime.isBlank() || baseMime.equals("unknown", ignoreCase = true)) return "DATA"
        if (baseMime.equals("audio/*", ignoreCase = true)) return "AUDIO"
        val rawSub = baseMime.substringAfterLast("/").trim()
        if (rawSub.isBlank() || rawSub == "*") return "DATA"
        val normalized = rawSub
            .removePrefix("x-")
            .removePrefix("X-")
            .removePrefix("vnd.")
            .removePrefix("VND.")
            .uppercase()
        return when (normalized) {
            "MPEG" -> "MP3"
            "MP4" -> "AAC/M4A"
            else -> normalized.ifBlank { "DATA" }
        }
    }
}
