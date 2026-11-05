package com.agentlab.bex

import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer03_agent.protocol.ReasoningParameters
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ModelBindingTest {
    @Test fun manualModelSurvivesRemoteCatalogAndConversationSelection() {
        val connection = ModelProfile(id = "connection", model = "private-model", apiKey = "test", baseUrl = "https://example.test")
        val settings = AiSettings(profiles = listOf(connection), selectedProfileId = connection.id,
            catalogs = listOf(ModelCatalog(connection.catalogKey(), listOf(RemoteModel("public-model")), 1)))
        assertTrue(settings.modelsForConnection(connection).any { it.id == "private-model" })
        val selected = settings.forConversation(Conversation(selection = ConversationSelection(connection.id, "private-model", ThinkingEffort.OFF)))
        assertEquals("private-model", selected.model)
        assertEquals("", settings.forConversation(Conversation(selection = ConversationSelection("deleted", "private-model", ThinkingEffort.OFF))).apiKey)
    }
    @Test fun customReasoningOverridesPresetButCannotReplaceConversation() {
        val profile = ModelProfile(reasoningOn = "{\"vendor_reasoning\":true}", reasoningOff = "{}")
        val body = JSONObject().put("model", "m").put("reasoning_effort", "high")
        ReasoningParameters.apply(body, profile, ThinkingEffort.ON)
        assertFalse(body.has("reasoning_effort"))
        assertTrue(body.getBoolean("vendor_reasoning"))
        assertEquals("m", body.getString("model"))
        assertFalse(ReasoningParameters.valid(profile.copy(reasoningOn = "{\"messages\":[]}")))
        assertFalse(ReasoningParameters.valid(profile.copy(reasoningOn = "not json")))
        assertNotEquals(profile.catalogKey(), profile.copy(reasoningOn = "{}").catalogKey())
    }
    @Test fun concurrentConversationSelectionsAreIndependent() {
        val a = ModelProfile(id = "a", model = "first", apiKey = "key-a")
        val b = ModelProfile(id = "b", model = "second", apiKey = "key-b")
        val settings = AiSettings(profiles = listOf(a, b), selectedProfileId = "a")
        val first = settings.forConversation(Conversation(selection = ConversationSelection("a", "first", ThinkingEffort.OFF)))
        val second = settings.forConversation(Conversation(selection = ConversationSelection("b", "second", ThinkingEffort.OFF)))
        assertEquals("key-a", first.apiKey)
        assertEquals("key-b", second.apiKey)
        val state = ChatSnapshot(activeId = "b", busyIds = setOf("a"))
        assertNull(state.busyId)
        assertEquals("a", state.copy(activeId = "a").busyId)
    }
}
