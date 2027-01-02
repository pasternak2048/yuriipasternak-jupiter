package com.yp.jupiter.ui.feature.challenges

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringArrayResource
import com.yp.jupiter.core.ChallengeCard
import com.yp.jupiter.ui.R

// Keep resource references explicit for Android resource shrinking. IDs are one-based.
private val labels = mapOf(
    'D' to intArrayOf(
        R.array.challenge_d01, R.array.challenge_d02, R.array.challenge_d03, R.array.challenge_d04,
        R.array.challenge_d05, R.array.challenge_d06, R.array.challenge_d07, R.array.challenge_d08,
        R.array.challenge_d09, R.array.challenge_d10, R.array.challenge_d11, R.array.challenge_d12,
        R.array.challenge_d13, R.array.challenge_d14, R.array.challenge_d15, R.array.challenge_d16,
        R.array.challenge_d17, R.array.challenge_d18, R.array.challenge_d19, R.array.challenge_d20,
        R.array.challenge_d21, R.array.challenge_d22, R.array.challenge_d23, R.array.challenge_d24,
        R.array.challenge_d25, R.array.challenge_d26, R.array.challenge_d27, R.array.challenge_d28,
        R.array.challenge_d29, R.array.challenge_d30, R.array.challenge_d31, R.array.challenge_d32,
        R.array.challenge_d33, R.array.challenge_d34, R.array.challenge_d35, R.array.challenge_d36,
        R.array.challenge_d37, R.array.challenge_d38, R.array.challenge_d39, R.array.challenge_d40,
        R.array.challenge_d41, R.array.challenge_d42, R.array.challenge_d43, R.array.challenge_d44,
        R.array.challenge_d45, R.array.challenge_d46, R.array.challenge_d47, R.array.challenge_d48,
        R.array.challenge_d49, R.array.challenge_d50, R.array.challenge_d51, R.array.challenge_d52,
        R.array.challenge_d53, R.array.challenge_d54, R.array.challenge_d55, R.array.challenge_d56,
        R.array.challenge_d57, R.array.challenge_d58, R.array.challenge_d59, R.array.challenge_d60,
    ),
    'W' to intArrayOf(
        R.array.challenge_w01, R.array.challenge_w02, R.array.challenge_w03, R.array.challenge_w04,
        R.array.challenge_w05, R.array.challenge_w06, R.array.challenge_w07, R.array.challenge_w08,
        R.array.challenge_w09, R.array.challenge_w10, R.array.challenge_w11, R.array.challenge_w12,
        R.array.challenge_w13, R.array.challenge_w14, R.array.challenge_w15, R.array.challenge_w16,
        R.array.challenge_w17, R.array.challenge_w18, R.array.challenge_w19, R.array.challenge_w20,
        R.array.challenge_w21, R.array.challenge_w22, R.array.challenge_w23, R.array.challenge_w24,
        R.array.challenge_w25, R.array.challenge_w26, R.array.challenge_w27, R.array.challenge_w28,
        R.array.challenge_w29, R.array.challenge_w30, R.array.challenge_w31, R.array.challenge_w32,
        R.array.challenge_w33, R.array.challenge_w34, R.array.challenge_w35, R.array.challenge_w36,
        R.array.challenge_w37, R.array.challenge_w38, R.array.challenge_w39, R.array.challenge_w40,
        R.array.challenge_w41, R.array.challenge_w42, R.array.challenge_w43, R.array.challenge_w44,
        R.array.challenge_w45, R.array.challenge_w46, R.array.challenge_w47, R.array.challenge_w48,
        R.array.challenge_w49, R.array.challenge_w50, R.array.challenge_w51, R.array.challenge_w52,
        R.array.challenge_w53, R.array.challenge_w54, R.array.challenge_w55, R.array.challenge_w56,
        R.array.challenge_w57, R.array.challenge_w58, R.array.challenge_w59, R.array.challenge_w60,
    ),
    'A' to intArrayOf(
        R.array.challenge_a01, R.array.challenge_a02, R.array.challenge_a03, R.array.challenge_a04,
        R.array.challenge_a05, R.array.challenge_a06, R.array.challenge_a07, R.array.challenge_a08,
        R.array.challenge_a09, R.array.challenge_a10, R.array.challenge_a11, R.array.challenge_a12,
        R.array.challenge_a13, R.array.challenge_a14, R.array.challenge_a15, R.array.challenge_a16,
        R.array.challenge_a17, R.array.challenge_a18, R.array.challenge_a19, R.array.challenge_a20,
        R.array.challenge_a21, R.array.challenge_a22, R.array.challenge_a23, R.array.challenge_a24,
        R.array.challenge_a25, R.array.challenge_a26, R.array.challenge_a27, R.array.challenge_a28,
        R.array.challenge_a29, R.array.challenge_a30, R.array.challenge_a31, R.array.challenge_a32,
        R.array.challenge_a33, R.array.challenge_a34, R.array.challenge_a35, R.array.challenge_a36,
        R.array.challenge_a37, R.array.challenge_a38, R.array.challenge_a39, R.array.challenge_a40,
        R.array.challenge_a41, R.array.challenge_a42, R.array.challenge_a43, R.array.challenge_a44,
        R.array.challenge_a45, R.array.challenge_a46, R.array.challenge_a47, R.array.challenge_a48,
        R.array.challenge_a49, R.array.challenge_a50, R.array.challenge_a51, R.array.challenge_a52,
        R.array.challenge_a53, R.array.challenge_a54, R.array.challenge_a55, R.array.challenge_a56,
        R.array.challenge_a57, R.array.challenge_a58, R.array.challenge_a59, R.array.challenge_a60,
    ),
)

private val token = Regex("""\{\{(\w+)\}\}""")

@Composable
private fun ChallengeCard.labels(): Array<String> =
    stringArrayResource(labels.getValue(id.first())[id.drop(1).toInt() - 1])

@Composable
internal fun challengeTitle(card: ChallengeCard): String = card.labels()[0]

@Composable
internal fun challengeObjective(card: ChallengeCard): String {
    val objective = card.labels()[1]
    if (card.params.isEmpty()) return objective
    val ukrainian = LocalConfiguration.current.locales[0].language == "uk"
    return token.replace(objective) { match ->
        val key = match.groupValues[1]
        val value = card.params[key].orEmpty()
        if (key == "decade" && ukrainian) value.removeSuffix("s") + "-х" else value
    }
}
