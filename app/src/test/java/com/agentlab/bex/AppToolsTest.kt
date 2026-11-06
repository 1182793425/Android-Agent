package com.agentlab.bex

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.appsearch.SearchApps
import com.agentlab.bex.layer04_agent_tools.capabilities.applaunch.OpenApp
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AppToolsTest {
    private val context get() = ToolContext(AiSettings(), conversationId = "chat", turnId = "turn")
    private class Search : AppSearchActions {
        var calls = 0
        override suspend fun search(query: String, limit: Int, offset: Int): AppSearchPage {
            calls++
            assertEquals("browser", query)
            assertEquals(1, limit)
            assertEquals(0, offset)
            return AppSearchPage(listOf(AppSearchItem("Browser", "com.example.browser")), 2, 1)
        }
    }
    private class Launch : AppLaunchActions {
        var packages = mutableListOf<String>()
        override suspend fun open(packageName: String) { packages.add(packageName) }
    }

    @Test fun toolsAreRegisteredIndependentlyAndSwitchesAreIndependent() {
        val search = SearchApps(Search())
        val open = OpenApp(Launch())
        assertEquals("search_apps", search.discover(AiSettings()).single().name)
        assertEquals("open_app", open.discover(AiSettings()).single().name)
        assertTrue(search.discover(AiSettings(searchAppsEnabled = false)).isEmpty())
        assertFalse(open.discover(AiSettings(searchAppsEnabled = false)).isEmpty())
        assertTrue(open.discover(AiSettings(openAppsEnabled = false)).isEmpty())
        assertFalse(search.discover(AiSettings(openAppsEnabled = false)).isEmpty())
        assertTrue(search.discover(AiSettings(enabledCapabilityTypes = emptySet())).isEmpty())
        assertTrue(open.discover(AiSettings(enabledCapabilityTypes = emptySet())).isEmpty())
    }

    @Test fun searchReturnsAccuratePackageAndExplicitPagination() = runBlocking {
        val api = Search()
        val result = JSONObject(SearchApps(api).execute(ToolCall("search", "search_apps", """{"query":" browser ","limit":1}"""), context))
        assertEquals("com.example.browser", result.getJSONArray("apps").getJSONObject(0).getString("package_name"))
        assertTrue(result.getBoolean("has_more"))
        assertEquals(1, result.getInt("next_offset"))
        assertEquals(1, api.calls)
    }

    @Test fun invalidOrDisabledSearchNeverReachesAndroidApi() = runBlocking {
        val api = Search()
        val tool = SearchApps(api)
        for (arguments in listOf("""{"query":"   "}""", """{"query":"browser","limit":0}""", """{"query":"browser","offset":-1}""", """{"query":"browser","extra":true}""")) {
            assertTrue(JSONObject(tool.execute(ToolCall("search", "search_apps", arguments), context)).getBoolean("failed"))
        }
        val disabled = ToolContext(AiSettings(searchAppsEnabled = false))
        assertTrue(JSONObject(tool.execute(ToolCall("search", "search_apps", """{"query":"browser"}"""), disabled)).getBoolean("failed"))
        assertEquals(0, api.calls)
    }

    @Test fun launchUsesExactPackageAndDoesNotClaimVerifiedUi() = runBlocking {
        val api = Launch()
        val result = JSONObject(OpenApp(api).execute(ToolCall("open", "open_app", """{"package_name":"com.example.browser"}"""), context))
        assertEquals(listOf("com.example.browser"), api.packages)
        assertEquals("LAUNCH_REQUEST_SENT", result.getString("status"))
        assertFalse(result.getBoolean("verified"))
    }

    @Test fun invalidOrDisabledLaunchDoesNotOpenAnything() = runBlocking {
        val api = Launch()
        val tool = OpenApp(api)
        assertTrue(JSONObject(tool.execute(ToolCall("open", "open_app", """{"package_name":"https://example.com"}"""), context)).getBoolean("failed"))
        assertTrue(JSONObject(tool.execute(ToolCall("open", "open_app", """{"package_name":"com.example.browser"}"""),
            ToolContext(AiSettings(openAppsEnabled = false)))).getBoolean("failed"))
        assertTrue(api.packages.isEmpty())
    }

    @Test fun permissionFailureIsReturnedAsString() = runBlocking {
        val api = object : AppLaunchActions {
            override suspend fun open(packageName: String) { throw SecurityException("Permission denied") }
        }
        val result = JSONObject(OpenApp(api).execute(ToolCall("open", "open_app", """{"package_name":"com.example.browser"}"""), context))
        assertEquals("PERMISSION_DENIED", result.getString("error"))
        assertTrue(result.getString("reason").contains("Permission denied"))
    }

    @Test fun cancellingSearchPropagatesCancellation() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val api = object : AppSearchActions {
            override suspend fun search(query: String, limit: Int, offset: Int): AppSearchPage { entered.complete(Unit); awaitCancellation() }
        }
        val job = launch { SearchApps(api).execute(ToolCall("search", "search_apps", """{"query":"browser"}"""), context) }
        withTimeout(5_000) { entered.await() }
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }
}
