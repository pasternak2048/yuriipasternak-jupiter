package com.yp.jupiter.ui.feature.challenges

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.ChallengeBoard
import com.yp.jupiter.core.ChallengeCard
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.*
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterMotion
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class Period(val label: Int) {
    Daily(R.string.challenges_daily),
    Weekly(R.string.challenges_weekly),
    Lifetime(R.string.challenges_lifetime),
}

@Composable
internal fun ChallengesScreen(model: MobileModel) {
    val challenges = model.challenges
    val enabled by challenges.enabled.collectAsStateWithLifecycle()
    if (!enabled) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SettingsCard {
                SettingSwitch(stringResource(R.string.challenges_enabled), stringResource(R.string.challenges_intro),
                    false, JupiterIcons.Trophy, change = challenges::setEnabled)
            }
        }
        return
    }
    LifecycleResumeEffect(challenges) {
        challenges.refresh()
        onPauseOrDispose {}
    }
    val board by challenges.board.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(Period.Daily) }
    var history by rememberSaveable { mutableStateOf(false) }
    BackHandler(history) { history = false }
    val controls: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                SettingSwitch(stringResource(R.string.challenges_enabled), null, true, change = challenges::setEnabled)
            }
            Spacer(Modifier.width(JupiterSpacing.related))
            ActionIcon(if (history) JupiterIcons.X else JupiterIcons.History,
                stringResource(if (history) R.string.close else R.string.challenges_history)) { history = !history }
        }
    }
    val wide = LocalWideLayout.current
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.section)) {
        if (wide) {
            Column(Modifier.weight(.37f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) {
                controls()
                board?.let { if (!history) Summary(it, period) }
            }
        }
        Column(Modifier.weight(if (wide) .63f else 1f)) {
            if (!wide) controls()
            if (history) {
                Text(stringResource(R.string.challenges_history), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleSmall)
            } else {
                PeriodTabs(period) { period = it }
            }
            val current = board
            if (current == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                ChallengeList(current, period, history, wide)
            }
        }
    }
}

@Composable
private fun PeriodTabs(period: Period, select: (Period) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup().height(IntrinsicSize.Min)) {
        Period.entries.forEach { item ->
            val selected = period == item
            val colors = MaterialTheme.colorScheme
            Box(Modifier.weight(1f).heightIn(min = JupiterSpacing.touch).fillMaxHeight().focusOutline()
                .selectable(selected, role = Role.Tab) { select(item) }, contentAlignment = Alignment.Center) {
                Text(stringResource(item.label), Modifier.padding(vertical = JupiterSpacing.card),
                    color = if (selected) colors.primary else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                if (selected) Box(Modifier.align(Alignment.BottomCenter).width(40.dp).height(3.dp)
                    .background(colors.primary, MaterialTheme.shapes.small))
            }
        }
    }
}

@Composable
private fun Summary(board: ChallengeBoard, period: Period) {
    SettingsCard {
        if (period == Period.Lifetime) {
            Caption(stringResource(R.string.challenges_unlocked))
            Label("${board.lifetime.count { it.completed }} / ${board.lifetime.size}")
        } else {
            val daily = period == Period.Daily
            Row(horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.related)) {
                Column(Modifier.weight(1f)) {
                    Caption(stringResource(if (daily) R.string.challenges_days else R.string.challenges_weeks))
                    Label((if (daily) board.dailyStreak else board.weeklyStreak).toString())
                }
                Column(Modifier.weight(1f)) {
                    Caption(stringResource(R.string.challenges_best))
                    Label((if (daily) board.bestDaily else board.bestWeekly).toString())
                }
            }
        }
    }
}

@Composable
private fun ChallengeList(board: ChallengeBoard, period: Period, history: Boolean, wide: Boolean) {
    val dailyState = rememberLazyListState()
    val weeklyState = rememberLazyListState()
    val lifetimeState = rememberLazyListState()
    val historyState = rememberLazyListState()
    val (cards, state) = when {
        history -> board.history to historyState
        period == Period.Daily -> board.daily to dailyState
        period == Period.Weekly -> board.weekly to weeklyState
        else -> board.lifetime to lifetimeState
    }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(vertical = JupiterSpacing.card),
        verticalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) {
        if (!wide && !history) item { Summary(board, period) }
        if (cards.isEmpty()) {
            item { Caption(stringResource(if (history) R.string.challenges_empty_history else R.string.challenges_empty)) }
        } else if (period == Period.Lifetime && !history) {
            cards.groupBy { achievementGroup(it.id) }.forEach { (group, entries) ->
                item { Text(stringResource(group), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall) }
                items(entries, key = { it.id }) { ChallengeRow(it, false) }
            }
        } else {
            items(cards, key = { it.date + it.id }) { ChallengeRow(it, history) }
        }
    }
}

private fun achievementGroup(id: String) = when (id.drop(1).toInt()) {
    in 1..8 -> R.string.challenges_plays
    in 9..20 -> R.string.challenges_hours
    in 21..32 -> R.string.challenges_library
    in 33..46 -> R.string.challenges_music
    in 47..54 -> R.string.challenges_habits
    else -> R.string.challenges_special
}

@Composable
private fun ChallengeRow(card: ChallengeCard, history: Boolean) {
    SettingsCard(Modifier.semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) {
            Badge(card)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(JupiterSpacing.subtitle)) {
                Label(challengeTitle(card))
                Caption(challengeObjective(card))
                val status = when {
                    history -> {
                        val locale = LocalConfiguration.current.locales[0]
                        val date = remember(card.date, locale) {
                            val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
                            LocalDate.parse(card.date).format(format)
                        }
                        val period = when (card.id.first()) {
                            'D' -> Period.Daily
                            'W' -> Period.Weekly
                            else -> Period.Lifetime
                        }
                        stringResource(period.label) + " · " + date
                    }
                    card.completed -> stringResource(R.string.challenges_done)
                    else -> challengeProgress(card)
                }
                Text(status, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

private enum class Emblem { Sun, Moon, Planet }

private fun celestialEmblem(id: String) = when (id) {
    "D41", "D42", "D43", "W15", "W44", "A50", "A51" -> Emblem.Sun
    "D44", "W45", in "A13".."A16", in "A28".."A31", "A48", "A52" -> Emblem.Moon
    "D06", "D13", "D18", "D19", "D48", "W21", "W27", "W42", "W60",
    "A03", "A04", in "A09".."A12", in "A17".."A20", "A32", "A37", "A38" -> Emblem.Planet
    else -> null
}

private fun challengeIcon(id: String) = with(JupiterIcons) {
    when (id) {
        "D03", "D46", "D47", "D49", "W22", "W46", "W47", "A01", "A02", "A21" -> Rocket
        "D15", "W03", "W12", "W14", "W40", in "A05".."A07", in "A23".."A27",
        in "A33".."A36" -> Constellation
        "D50", "W49", "A08" -> Infinity
        "D05", "D09", "D16", in "D21".."D30", "W05", "W06", in "W34".."W39",
        "A45", "A46" -> History
        "D45", "W41", "W43", "W48", "W50", "A47", "A49", "A53", "A54" -> Clock
        "D11", "D14", "D20", "W02", "W11", "W13", "W16", "W17", "W19" -> UserRound
        "D02", "D12", in "D36".."D39", "D56", "D57", "W18", "W20", in "W31".."W33",
        "W57", "W58", "A43", "A44" -> Spectrum
        in "D31".."D35", "D40", in "W23".."W26", in "W28".."W30", in "A39".."A42" -> Disc
        "D51", "W53", "W54" -> Folder
        "D52", "W51", "W52", "A57" -> ListIcon
        "D53", "D59", "W55", "W56", "A58" -> Heart
        "D04", "D10", "D17", "D54", "D55", "W08", "W09", "W10", "A22" -> Search
        "D58", "A56" -> Music
        "D60" -> Shuffle
        "A55" -> Repeat
        "W59", "A59", "A60" -> Trophy
        else -> Starlight
    }
}

@Composable
private fun Badge(card: ChallengeCard) {
    val emblem = celestialEmblem(card.id)
    val colors = MaterialTheme.colorScheme
    val fraction = if (card.completed) 1f else (card.progress.toFloat() / card.target.coerceAtLeast(1)).coerceIn(0f, 1f)
    val progress = animateFloatAsState(fraction, tween(JupiterMotion.content), label = "Challenge progress")
    val ink = if (card.completed) colors.primary else colors.onSurfaceVariant
    Box(Modifier.size(52.dp).controlFeedback(card.completed), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(2.dp)) {
            val radius = size.minDimension / 2
            val ring = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(colors.onSurface.copy(alpha = .12f), style = ring)
            drawArc(colors.primary, -90f, 360f * progress.value, false, style = ring)
            val planet = radius * .43f
            val stroke = Stroke(1.5.dp.toPx())
            when (emblem) {
                null -> Unit
                Emblem.Sun -> {
                    drawCircle(ink, radius * .31f)
                    repeat(8) { i ->
                        rotate(45f * i) {
                            drawLine(ink, center + Offset(0f, planet), center + Offset(0f, planet * 1.4f),
                                stroke.width, StrokeCap.Round)
                        }
                    }
                }
                Emblem.Moon -> {
                    drawCircle(ink, planet * 1.12f)
                    drawCircle(colors.surfaceContainer, planet, center + Offset(planet * .48f, -planet * .35f))
                    drawCircle(ink, 2.dp.toPx(), center + Offset(planet * .84f, -planet * .6f))
                }
                Emblem.Planet -> rotate(-25f) {
                    val orbit = Size(planet * 3.3f, planet * .64f)
                    val origin = center - Offset(orbit.width / 2, orbit.height / 2)
                    drawArc(ink, 180f, 180f, false, origin, orbit, style = stroke)
                    drawCircle(colors.surfaceContainer, planet)
                    drawCircle(ink.copy(alpha = .24f), planet)
                    drawCircle(ink, planet, style = stroke)
                    drawArc(ink, 0f, 180f, false, origin, orbit, style = stroke)
                }
            }
        }
        if (emblem == null) Icon(challengeIcon(card.id), null, Modifier.size(24.dp), tint = ink)
        if (card.completed) {
            Icon(JupiterIcons.Check, null, Modifier.align(Alignment.BottomEnd).size(18.dp)
                .background(colors.primaryContainer, androidx.compose.foundation.shape.CircleShape).padding(2.dp),
                tint = colors.onPrimaryContainer)
        }
    }
}
