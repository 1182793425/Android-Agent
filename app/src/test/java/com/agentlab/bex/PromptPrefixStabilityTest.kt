package com.agentlab.bex

import com.agentlab.bex.layer03_agent.prompt.AgentPromptBuilder
import com.agentlab.bex.layer03_agent.prompt.ContextProjectionPrompt
import com.agentlab.bex.layer06_common.model.AiSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 前缀缓存是严格前缀匹配：系统前缀里只要出现会变的内容，整段历史就不再命中。 */
class PromptPrefixStabilityTest {
    @Test fun prefixHasNoSecondLevelClock() {
        val text = AgentPromptBuilder.prefix(AiSettings()).joinToString("\n") { it.text }
        assertFalse("系统前缀不能带秒级时间", Regex("""\d{2}:\d{2}:\d{2}""").containsMatchIn(text))
    }

    @Test fun turnNoteCarriesClockForTailInjection() {
        assertTrue(Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}""").containsMatchIn(AgentPromptBuilder.turnNote()))
    }

    @Test fun projectionNoteDoesNotChangeWithCounts() {
        // 旧实现在文案里带计数，每轮计数变化都会击穿缓存；现在必须是常量。
        assertEquals(ContextProjectionPrompt.note(), ContextProjectionPrompt.note())
        assertFalse(Regex("""\d+份""").containsMatchIn(ContextProjectionPrompt.note()))
    }
}
