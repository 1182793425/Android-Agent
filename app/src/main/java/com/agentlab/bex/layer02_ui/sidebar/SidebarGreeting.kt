package com.agentlab.bex.layer02_ui.sidebar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import java.time.ZonedDateTime
import java.time.Duration
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay

internal data class SidebarGreeting(val text: String, val emoji: String? = null)

/** 使用手机当地时间；只在侧栏显示时更新时间，跨小时和语言切换均可刷新文案。 */
@Composable
internal fun sidebarGreeting(active: Boolean = true): SidebarGreeting {
    val hour by produceState(initialValue = ZonedDateTime.now().hour, key1 = active) {
        while (active) {
            val now = ZonedDateTime.now()
            value = now.hour
            val nextMinute = now.plusMinutes(1).truncatedTo(ChronoUnit.MINUTES)
            delay(Duration.between(now, nextMinute).toMillis().coerceAtLeast(1L))
        }
    }
    val (text, emoji) = when (hour) {
        in 5..8 -> R.string.greeting_morning to R.string.greeting_morning_emoji
        in 9..11 -> R.string.greeting_day to R.string.greeting_day_emoji
        in 12..13 -> R.string.greeting_noon to R.string.greeting_noon_emoji
        in 14..17 -> R.string.greeting_afternoon to R.string.greeting_afternoon_emoji
        in 18..22 -> R.string.greeting_evening to R.string.greeting_evening_emoji
        else -> R.string.greeting_night to R.string.greeting_night_emoji
    }
    return SidebarGreeting(stringResource(text), stringResource(emoji).takeIf { it.isNotBlank() })
}
