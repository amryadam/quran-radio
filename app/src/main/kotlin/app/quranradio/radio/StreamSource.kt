// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.radio

enum class StreamSource(val url: String) {
    OFFICIAL("https://service.webvideocore.net/CL1olYogIrDWvwqiIKK7eCxOS4PStqG9DuEjAr2ZjZQtvS3d4y9r0cvRhvS17SGN/a_7a4vuubc6mo8.m3u8"),
    RELAY("https://stream.radiojar.com/8s5u5tpdtwzuv");

    val other: StreamSource
        get() = if (this == OFFICIAL) RELAY else OFFICIAL
}
