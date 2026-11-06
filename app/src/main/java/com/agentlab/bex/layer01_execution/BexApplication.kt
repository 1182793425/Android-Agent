package com.agentlab.bex.layer01_execution

import android.app.Application
import com.agentlab.bex.layer04_agent_tools.capabilities.appsearch.SearchApps
import com.agentlab.bex.layer04_agent_tools.capabilities.applaunch.OpenApp
import com.agentlab.bex.layer05_androidapi.AppSearchApi
import com.agentlab.bex.layer05_androidapi.AppLaunchApi
import com.agentlab.bex.layer05_androidapi.AlarmApi
import com.agentlab.bex.layer05_androidapi.CalendarApi
import com.agentlab.bex.layer04_agent_tools.ToolApproval
import com.agentlab.bex.layer04_agent_tools.capabilities.alarm.CreateAlarm
import com.agentlab.bex.layer04_agent_tools.capabilities.alarm.GetNextAlarm
import com.agentlab.bex.layer04_agent_tools.capabilities.alarm.ShowAlarms
import com.agentlab.bex.layer04_agent_tools.capabilities.alarm.DismissAlarm
import com.agentlab.bex.layer04_agent_tools.capabilities.alarm.SnoozeAlarm
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.CreateCalendarEvent
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.ListCalendars
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.ListCalendarEvents
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.GetCalendarEvent
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.UpdateCalendarEvent
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.DeleteCalendarEvent
import com.agentlab.bex.layer03_agent.AgentGateway
import com.agentlab.bex.layer03_agent.connections.ResponsesConnection
import com.agentlab.bex.layer03_agent.connections.MessagesConnection
import com.agentlab.bex.layer03_agent.connections.ChatCompletionsConnection
import com.agentlab.bex.layer07_storage.*
import com.agentlab.bex.layer04_agent_tools.capabilities.commandline.CommandLine
import com.agentlab.bex.layer05_androidapi.CommandLineApi
import com.agentlab.bex.layer04_agent_tools.CapabilityCatalog
import com.agentlab.bex.layer04_agent_tools.capabilities.skillmanagement.SkillManagement
import com.agentlab.bex.layer04_agent_tools.capabilities.skillmanagement.src.SkillRepository
import com.agentlab.bex.layer06_common.model.CapabilityConfig

class BexApplication : Application() {
    lateinit var calendarApi: CalendarApi
        private set
    lateinit var runtime: ExecutionRuntime
        private set
    override fun onCreate() {
        super.onCreate()
        calendarApi = CalendarApi(this)
        val alarmApi = AlarmApi(this)
        val approval: ToolApproval =
            { context, operation, fields, choices ->
                runtime.requestActionConfirmation(requireNotNull(context.conversationId), requireNotNull(context.turnId), operation, fields, choices)
            }
        val capabilities = listOf(
            SearchApps(AppSearchApi(this)),
            OpenApp(AppLaunchApi(this)),
            CreateAlarm(alarmApi, approval),
            GetNextAlarm(alarmApi, approval),
            ShowAlarms(alarmApi, approval),
            DismissAlarm(alarmApi, approval),
            SnoozeAlarm(alarmApi, approval),
            CreateCalendarEvent(calendarApi, approval),
            ListCalendars(calendarApi, approval),
            ListCalendarEvents(calendarApi, approval),
            GetCalendarEvent(calendarApi, approval),
            UpdateCalendarEvent(calendarApi, approval),
            DeleteCalendarEvent(calendarApi, approval),
            CommandLine(CommandLineApi(filesDir), java.io.File(filesDir, "workspaces")),
            SkillManagement(object : SkillRepository {
                override suspend fun createSkill(skill: CapabilityConfig) = runtime.createSkillFromAgent(skill)
                override suspend fun deleteSkill(identifier: String) = runtime.deleteSkillFromAgent(identifier)
            }),
        )
        runtime = ExecutionRuntime(
            AgentGateway(listOf(ChatCompletionsConnection(), ResponsesConnection(), MessagesConnection()), capabilities, CapabilityCatalog::create),
            ChatStorage(this),
            AiSettingsStorage(this),
        )
    }
}
