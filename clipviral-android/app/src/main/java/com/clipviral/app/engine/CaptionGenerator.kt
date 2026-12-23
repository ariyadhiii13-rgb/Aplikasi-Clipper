package com.clipviral.app.engine

import com.clipviral.app.data.ViralCategory

data class GeneratedMetadata(
    val title: String,
    val reason: String,
    val caption: String,
    val hashtags: List<String>
)

/**
 * Generates catchy, ready-to-post Indonesian titles, viral reasons, captions, and hashtags
 * offline based on each clip's actual audio/visual energy signature.
 */
object CaptionGenerator {

    private val climaxTitles = listOf(
        "Momen Paling Pecah!",
        "Detik-Detik Paling Heboh",
        "Klimaks Bikin Melongo",
        "Puncak Seru Tanpa Jeda",
        "Bagian Paling Viral!"
    )

    private val actionTitles = listOf(
        "Aksi Cepat Bikin Nagih",
        "Momen Intens Anti Skip",
        "Highlight Paling Dinamis",
        "Energi Full Sampai Akhir",
        "Gerakan Paling Gila!"
    )

    private val fastCutTitles = listOf(
        "Transisi Cepat Paling Rapi",
        "Montase Paling Nampol",
        "Ritme Cepat Bikin Fokus",
        "Potongan Paling Estetik",
        "Visual Paling Hidup!"
    )

    private val strongHookTitles = listOf(
        "Hook 3 Detik Bikin Penasaran",
        "Pembuka Langsung Nendang!",
        "Auto Nonton Sampai Habis",
        "Stop Scroll! Lihat Ini",
        "Awalan Paling Catchy"
    )

    private val talkTitles = listOf(
        "Bagian Paling Daging!",
        "Poin Penting Wajib Tahu",
        "Obrolan Paling Seru",
        "Highlight Paling Relate",
        "Insight Singkat & Padat"
    )

    private val baseTags = listOf("#fyp", "#viral", "#shorts", "#reels", "#trending", "#clipviral")

    fun generate(
        rank: Int,
        category: ViralCategory,
        audioPeakScore: Int,
        motionScore: Int,
        hookScore: Int,
        sceneCutCount: Int,
        speechScore: Int
    ): GeneratedMetadata {
        val index = (rank - 1).coerceAtLeast(0)

        val (title, reason, caption, extraTags) = when (category) {
            ViralCategory.CLIMAX_PEAK -> Quad(
                climaxTitles[index % climaxTitles.size],
                "Lonjakan suara tinggi ($audioPeakScore%) & energi memuncak",
                "Gak nyangka banget bakal sepecah ini! Tonton sampai akhir 🔥",
                listOf("#momenpecah", "#ngakak", "#seru", "#plotwist")
            )
            ViralCategory.HIGH_ENERGY_ACTION -> Quad(
                actionTitles[index % actionTitles.size],
                "Gerakan visual tinggi ($motionScore%) & audio energik",
                "Detik-detik paling intens, jangan kedip! ⚡",
                listOf("#highlight", "#action", "#epicmoment", "#fypindonesia")
            )
            ViralCategory.FAST_CUTS -> Quad(
                fastCutTitles[index % fastCutTitles.size],
                "Terdeteksi $sceneCutCount transisi adegan cepat",
                "Ritme cepat, langsung dapet inti serunya dalam hitungan detik 🎬",
                listOf("#highlight", "#editing", "#satisfying", "#kontenviral")
            )
            ViralCategory.STRONG_HOOK -> Quad(
                strongHookTitles[index % strongHookTitles.size],
                "Hook pembuka sangat kuat ($hookScore% energi di 3 detik awal)",
                "3 detik pertama aja udah bikin penasaran! Menurut kalian gimana? 👀",
                listOf("#hookviral", "#fypdong", "#wajibnonton", "#relatable")
            )
            ViralCategory.ENGAGING_TALK -> Quad(
                talkTitles[index % talkTitles.size],
                "Aktivitas bicara padat ($speechScore%) hampir tanpa jeda hening",
                "Ini nih bagian paling daging yang wajib kamu simpan! 💡",
                listOf("#podcastindonesia", "#insight", "#tips", "#daging")
            )
        }

        val hashtags = (extraTags.take(3) + baseTags.take(4)).distinct()
        return GeneratedMetadata(
            title = title,
            reason = reason,
            caption = caption,
            hashtags = hashtags
        )
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
