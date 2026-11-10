package com.agentlab.bex.layer04_agent_tools.capabilities.alarm

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.capabilities.alarm.src.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

/** create_alarm 的独立工具定义与执行入口。 */
class CreateAlarm(api: AlarmActions, approve: ToolApproval) : AlarmTool(
    ToolDefinition("create_alarm",
            "在应用内展示确认请求，用户同意后发送创建闹钟请求。hour/minute 使用手机本地时间；weekdays 为 ISO 星期，1周一至7周日，省略表示下一次该时刻，不支持指定日期。系统请求无法验证实际响铃，必须如实说明；用户拒绝后不得重试。",
            """{"type":"object","properties":{"hour":{"type":"integer","minimum":0,"maximum":23},"minute":{"type":"integer","minimum":0,"maximum":59},"label":{"type":"string","maxLength":200},"weekdays":{"type":"array","items":{"type":"integer","minimum":1,"maximum":7},"maxItems":7,"uniqueItems":true}},"required":["hour","minute"],"additionalProperties":false}"""), api, approve) {
    override suspend fun perform(input: AlarmInvocation): String = with(input) {
        require(context.settings.alarmEnabled) { "TOOL_DISABLED" }
        require(args.keys().asSequence().all { it in setOf("hour", "minute", "label", "weekdays") }) { "未知参数" }
        val hour = integer(args.get("hour"), 0, 23)
        val minute = integer(args.get("minute"), 0, 59)
        val label = text("label", 200)
        val days = if (!args.has("weekdays")) emptyList() else args.getJSONArray("weekdays").let { array ->
            require(array.length() <= 7)
            (0 until array.length()).map { integer(array.get(it), 1, 7) }.also { require(it.distinct().size == it.size) }
        }

        val fields = mapOf("time" to "%02d:%02d".format(hour, minute), "label" to label,
            "weekdays" to days.joinToString(","))
        if (approve(context, call.name, fields, emptyList()) == null) declined()
        else {
            currentCoroutineContext().ensureActive()
            api.createAlarm(hour, minute, label, days)
            JSONObject().put("status", "ALARM_REQUEST_SENT").put("verified", false)
                .put("message", "用户已确认，已向系统发送创建闹钟请求；无法验证是否保存或实际响铃，不要重复调用。").toString()
        }
    }
}
