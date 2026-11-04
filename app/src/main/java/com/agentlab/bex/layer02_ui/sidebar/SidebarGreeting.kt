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

/** 使用手机当地时间；只在侧栏显示时更新时间，跨小时和语言切换均可刷新文案。 */
@Composable
internal fun sidebarGreeting(active: Boolean = true): String {
    val hour by produceState(initialValue = ZonedDateTime.now().hour, key1 = active) {
        while (active) {
            val now = ZonedDateTime.now()
            value = now.hour
            val nextMinute = now.plusMinutes(1).truncatedTo(ChronoUnit.MINUTES)
            delay(Duration.between(now, nextMinute).toMillis().coerceAtLeast(1L))
        }
    }
    val text = when (hour) {
        in 5..8 -> R.string.greeting_morning
        in 9..11 -> R.string.greeting_day
        in 12..13 -> R.string.greeting_noon
        in 14..17 -> R.string.greeting_afternoon
        in 18..22 -> R.string.greeting_evening
        else -> R.string.greeting_night
    }
    return stringResource(text)
}
