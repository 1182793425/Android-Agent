package com.agentlab.bex.layer03_agent.connections.vision

import com.agentlab.bex.layer06_common.model.*
import org.json.*

/** 临时图片作为工具结果之后的用户观察输入，只在当前请求编码，不进入协议续接或 SQLite。 */
object VisionEncoding {
    fun append(target: JSONArray, frames: List<VisionFrame>, protocol: ConversationProtocol) {
        require(frames.size <= 2)
        if (frames.isEmpty()) return
        val content = JSONArray()
        frames.forEach { frame ->
            content.put(
                JSONObject()
                    .put(
                        "type",
                        if (protocol == ConversationProtocol.OPENAI_RESPONSES) "input_text"
                        else "text",
                    )
                    .put("text", frame.description)
            )
            content.put(
                when (protocol) {
                    ConversationProtocol.OPENAI_CHAT_COMPLETIONS ->
                        JSONObject()
                            .put("type", "image_url")
                            .put(
                                "image_url",
                                JSONObject()
                                    .put("url", "data:" + frame.mime + ";base64," + frame.base64),
                            )
                    ConversationProtocol.OPENAI_RESPONSES ->
                        JSONObject()
                            .put("type", "input_image")
                            .put("image_url", "data:" + frame.mime + ";base64," + frame.base64)
                    ConversationProtocol.ANTHROPIC_MESSAGES ->
                        JSONObject()
                            .put("type", "image")
                            .put(
                                "source",
                                JSONObject()
                                    .put("type", "base64")
                                    .put("media_type", frame.mime)
                                    .put("data", frame.base64),
                            )
                }
            )
        }
        target.put(JSONObject().put("role", "user").put("content", content))
    }
}
