package app.tvremote.shared

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy

/** Inter from the app bundle (the same file the Android app ships), or the system font if it is missing. */
internal actual val Inter: FontFamily by lazy {
    val data = NSBundle.mainBundle.pathForResource("inter", "ttf")?.let(::readBytes) ?: return@lazy FontFamily.Default
    FontFamily(
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
            Font("inter-${weight.weight}", data, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
        },
    )
}

@OptIn(ExperimentalForeignApi::class)
private fun readBytes(path: String): ByteArray? {
    val data = NSData.dataWithContentsOfFile(path) ?: return null
    val out = ByteArray(data.length.toInt())
    if (out.isEmpty()) return null
    out.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
    return out
}
