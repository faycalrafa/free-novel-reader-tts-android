package com.novelarrow.phonon.engine

import android.content.Context
import java.io.File
import java.util.Locale

/** A downloadable model for one more language. [sha256] and [bytes] describe its ZIP. */
data class LanguagePack(
    val code: String,
    val locale: Locale,
    val sha256: String,
    val bytes: Long,
    val voices: List<String>,
)

/** The packs the phononNVDA project publishes (release `language-packs-v1`). */
object LanguagePacks {
    private const val BASE_URL = "https://github.com/OnjLouis/phononNVDA/releases/download/language-packs-v1/"
    private val COMMON = listOf(
        "config.json", "tokenizer.json", "model.safetensors", "default-voice.safetensors",
        "NOTICE.txt", "LICENSE-model.txt", "LICENSE-voices.txt",
    )

    val ALL: List<LanguagePack> = listOf(
        pack(
            "ar", "ar", 105_007_720L,
            "ffa63f9eb6c6b9aeefd621bb8b0d2e3daa4c26d27fafeae54f62c798849a2ae2",
            "Asma", "Zainab", "Tala", "Ammar", "Bilal", "Suhaib",
        ),
        pack(
            "fi", "fi-FI", 104_755_239L,
            "4e3c27dc9849b5849af4609ab0e31bc3b389d064cfac6c34b45c866ccef754d2",
            "Emmi", "Aino", "Sami", "Petri", "Juha",
        ),
        pack(
            "hi", "hi-IN", 105_004_256L,
            "28e2d464bd29b8da21355158048a3c16186f3f40de78b5a0cc1af94f71dcc76d",
            "Neha", "Priya", "Shreya", "Siddharth", "Aditya", "Rahul",
        ),
        pack(
            "it", "it-IT", 104_829_570L,
            "71f14e2eef76833c97525aa16ccf06afe7dd541e507aeb126d42768bbcd79336",
            "Giulia", "Martina", "Francesca", "Luca", "Matteo", "Corrado",
        ),
        pack(
            "ja", "ja-JP", 104_985_227L,
            "df8744099cdb01569e80cb9bf37afe557b934ca4ee10ca7f5d66e6443701f7d2",
            "Yui", "Rina", "Haruka", "Kenji", "Takumi", "Haruto",
        ),
        pack(
            "ko", "ko-KR", 104_990_532L,
            "11c3a4e13e67b3e6bb0a79849d54421eee3ebb4aa48295443b7663c34180dd0f",
            "Yerin", "Mijin", "Hyesun", "Hyunwoo", "Jinwoo", "Kyungmin",
        ),
        pack(
            "nl", "nl-NL", 104_916_131L,
            "bf954884f1149aa8a9834a888be7834e9a4a5f066b350fcedf7cf920abb46fe7",
            "Ingrid", "Eva", "Annemiek", "Thijs", "Rutger", "Maarten",
        ),
        pack(
            "no", "nb-NO", 104_745_431L,
            "f4c4f50003ce893b8a3e6bcb2d226d9e5424bbdbd063873927fd897c74288940",
            "Hanne", "Marte", "Eirik", "Morten", "Kjetil",
        ),
        pack(
            "pl", "pl-PL", 104_999_166L,
            "6c9638c57c7ffd0a27f4bbf9b4882170c95eddab205ba038933aea9b5255ba83",
            "Karolina", "Marta", "Natalia", "Paweł", "Łukasz", "Michał",
        ),
        pack(
            "sv", "sv-SE", 104_998_197L,
            "e8b6f8cc672672e957573a95bffe0a0cacf673aa83dbe083c8ed5da28fdf3cd7",
            "Mattias", "Gustav", "Fredrik", "Lovisa", "Maja", "Saga",
        ),
    )

    private fun pack(code: String, tag: String, bytes: Long, sha256: String, vararg voices: String) =
        LanguagePack(code, Locale.forLanguageTag(tag), sha256, bytes, voices.toList())

    fun url(pack: LanguagePack): String = "${BASE_URL}phonon-${pack.code}.zip"

    fun members(pack: LanguagePack): Set<String> =
        (COMMON + pack.voices.map { "voices/$it.safetensors" }).toSet()

    fun root(context: Context): File = File(context.noBackupFilesDir, "packs")

    fun folder(context: Context, pack: LanguagePack): File =
        File(root(context), "${pack.code}-${pack.sha256.take(12)}")

    /** The folder only appears by an atomic rename of a complete, verified pack. */
    fun isInstalled(context: Context, pack: LanguagePack): Boolean = folder(context, pack).isDirectory
}
