package com.novelarrow.reader.ui.about

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import com.novelarrow.reader.R

data class ReleaseItem(
    val version: String,
    val date: String,
    @param:StringRes val title: Int,
    @param:ArrayRes val changes: Int
)

val FullReleaseHistory = listOf(
    ReleaseItem("v5.3.0", "2026-12-24", R.string.history_5_3_0_title, R.array.history_5_3_0),
    ReleaseItem("v5.2.0", "2026-12-23", R.string.history_5_2_0_title, R.array.history_5_2_0),
    ReleaseItem("v5.1.0", "2026-12-23", R.string.history_5_1_0_title, R.array.history_5_1_0),
    ReleaseItem("v5.0.1", "2026-12-23", R.string.history_5_0_1_title, R.array.history_5_0_1),
    ReleaseItem("v5.0.0", "2026-12-23", R.string.history_5_0_0_title, R.array.history_5_0_0),
    ReleaseItem("v3.10.1", "2026-10-18", R.string.history_3_10_1_title, R.array.history_3_10_1),
    ReleaseItem("v3.10.0", "2026-10-18", R.string.history_3_10_0_title, R.array.history_3_10_0),
    ReleaseItem("v3.5.4", "2026-10-17", R.string.history_3_5_4_title, R.array.history_3_5_4),
    ReleaseItem("v3.3.0", "2026-10-17", R.string.history_3_3_0_title, R.array.history_3_3_0),
    ReleaseItem("v3.2.2", "2026-10-16", R.string.history_3_2_2_title, R.array.history_3_2_2),
    ReleaseItem("v3.2.1", "2026-10-16", R.string.history_3_2_1_title, R.array.history_3_2_1),
    ReleaseItem("v3.0.1", "2026-10-16", R.string.history_3_0_1_title, R.array.history_3_0_1),
    ReleaseItem("v3.0.0", "2026-10-16", R.string.history_3_0_0_title, R.array.history_3_0_0),
    ReleaseItem("v2.9.0", "2026-10-16", R.string.history_2_9_0_title, R.array.history_2_9_0),
    ReleaseItem("v2.8.0", "2026-10-16", R.string.history_2_8_0_title, R.array.history_2_8_0),
    ReleaseItem("v2.7.0", "2026-10-16", R.string.history_2_7_0_title, R.array.history_2_7_0),
    ReleaseItem("v2.6.0", "2026-10-16", R.string.history_2_6_0_title, R.array.history_2_6_0),
    ReleaseItem("v2.5.0", "2026-10-15", R.string.history_2_5_0_title, R.array.history_2_5_0),
    ReleaseItem("v2.4.4", "2026-10-15", R.string.history_2_4_4_title, R.array.history_2_4_4),
    ReleaseItem("v2.4.3", "2026-10-15", R.string.history_2_4_3_title, R.array.history_2_4_3),
    ReleaseItem("v2.4.2", "2026-10-14", R.string.history_2_4_2_title, R.array.history_2_4_2),
    ReleaseItem("v2.4.1", "2026-10-14", R.string.history_2_4_1_title, R.array.history_2_4_1),
    ReleaseItem("v2.4.0", "2026-10-14", R.string.history_2_4_0_title, R.array.history_2_4_0),
    ReleaseItem("v2.3.0", "2026-10-14", R.string.history_2_3_0_title, R.array.history_2_3_0),
    ReleaseItem("v2.2.0", "2026-10-14", R.string.history_2_2_0_title, R.array.history_2_2_0),
    ReleaseItem("v2.1.0", "2026-10-14", R.string.history_2_1_0_title, R.array.history_2_1_0),
    ReleaseItem("v2.0.1", "2026-10-13", R.string.history_2_0_1_title, R.array.history_2_0_1),
    ReleaseItem("v2.0.0", "2026-10-13", R.string.history_2_0_0_title, R.array.history_2_0_0),
    ReleaseItem("v1.0.0", "2026-10-13", R.string.history_1_0_0_title, R.array.history_1_0_0)
)
