package com.example.data.network

/**
 * Decides whether a group prompt asks for a generated image (route to
 * `/images/generations`) or a text answer (route to `/chat/completions`).
 *
 * Deliberately conservative: asking for an image *prompt*, or asking to
 * explain/analyse a picture, stays a text request. An explicit `/gambar`
 * or `/image` prefix always means generate.
 */
object ImageIntent {

    private val explicitPrefix = Regex("""^/(gambar|image)\b""", RegexOption.IGNORE_CASE)

    private val generateVerb = Regex(
        """\b(buat|buatkan|bikin|gambar|gambarkan|lukis|lukiskan|render|generate|draw|create|make|design|desain)\b""",
        RegexOption.IGNORE_CASE
    )

    private val imageNoun = Regex(
        """\b(gambar|image|ilustrasi|illustration|foto|photo|picture|poster|logo|wallpaper|lukisan|painting|artwork|banner|thumbnail|ikon|icon|maskot|karakter)\b""",
        RegexOption.IGNORE_CASE
    )

    private val textOnlyHint = Regex(
        """\b(prompt|jelaskan|analisis|analisa|describe|explain|analyze|analyse|ceritakan|tulis|tuliskan|write)\b""",
        RegexOption.IGNORE_CASE
    )

    fun isImageRequest(prompt: String): Boolean {
        val text = prompt.trim()
        if (text.isEmpty()) return false
        if (explicitPrefix.containsMatchIn(text)) return true
        if (textOnlyHint.containsMatchIn(text)) return false
        return generateVerb.containsMatchIn(text) && imageNoun.containsMatchIn(text)
    }

    /** Strips the explicit command prefix before sending to the image model. */
    fun cleanPrompt(prompt: String): String =
        prompt.trim().replace(explicitPrefix, "").trim().ifBlank { prompt.trim() }

    /** Picks an OpenAI-compatible size from orientation hints in the prompt. */
    fun sizeFor(prompt: String): String {
        val text = prompt.lowercase()
        return when {
            listOf("9:16", "vertikal", "vertical", "portrait", "potret", "1080x1920")
                .any { text.contains(it) } -> "1024x1536"
            listOf("16:9", "horizontal", "landscape", "1920x1080", "banner", "thumbnail")
                .any { text.contains(it) } -> "1536x1024"
            else -> "1024x1024"
        }
    }
}
