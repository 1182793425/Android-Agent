package com.agentlab.bex.layer01_execution

import android.app.Activity
import android.os.Bundle
import com.agentlab.bex.layer05_common.model.ExecutionSnapshot
import com.agentlab.bex.layer05_common.model.ExecutionSource
import com.agentlab.bex.layer02_ui.chat.ChatScreen

/** 应用入口和组装点：在这里创建各层，并把它们连接起来。 */
class MainActivity : Activity() {
    private lateinit var runtime: ExecutionRuntime
    private lateinit var chatScreen: ChatScreen
    private val stateObserver: (ExecutionSnapshot) -> Unit = { snapshot ->
        if (::chatScreen.isInitialized) chatScreen.render(snapshot)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        runtime = (application as BexApplication).executionRuntime
        chatScreen = ChatScreen(
            context = this,
            onSendMessage = { text ->
                runtime.dispatch(
                    SubmitAgentMessage(
                        text = text,
                        source = ExecutionSource.UI,
                    ),
                )
            },
        )
        setContentView(chatScreen.createView())
    }

    override fun onStart() {
        super.onStart()
        runtime.observe(stateObserver)
    }

    override fun onStop() {
        runtime.removeObserver(stateObserver)
        super.onStop()
    }
}
