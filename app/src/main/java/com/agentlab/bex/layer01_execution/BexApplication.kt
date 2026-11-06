package com.agentlab.bex.layer01_execution

import android.app.Application
import kotlinx.coroutines.launch
import com.agentlab.bex.layer06_common.model.forConversation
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
    lateinit var documentTree: com.agentlab.bex.layer05_androidapi.DocumentTreeApi
        private set
    lateinit var notifications: com.agentlab.bex.layer05_androidapi.NotificationApi
        private set
    lateinit var tasks: TaskCoordinator
        private set
    lateinit var records: com.agentlab.bex.layer06_common.model.RecordRepository
        private set
    lateinit var fileShare: com.agentlab.bex.layer05_androidapi.FileShareApi
        private set
    lateinit var documents: com.agentlab.bex.layer05_androidapi.DocumentApi
        private set
    private val backgroundScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    lateinit var locationApi: com.agentlab.bex.layer05_androidapi.LocationApi
        private set
    lateinit var calendarApi: CalendarApi
        private set
    lateinit var runtime: ExecutionRuntime
        private set
    override fun onCreate() {
        super.onCreate()
        locationApi = com.agentlab.bex.layer05_androidapi.LocationApi(this)
        calendarApi = CalendarApi(this)
        val alarmApi = AlarmApi(this)
        val approval: ToolApproval =
            { context, operation, fields, choices ->
                runtime.requestActionConfirmation(requireNotNull(context.conversationId), requireNotNull(context.turnId), operation, fields, choices)
            }
        records = com.agentlab.bex.layer07_storage.AgentRecordStorage(this)
        documentTree = com.agentlab.bex.layer05_androidapi.DocumentTreeApi(this, records)
        notifications = com.agentlab.bex.layer05_androidapi.NotificationApi(this, records)
        documents = com.agentlab.bex.layer05_androidapi.DocumentApi(this)
        fileShare = com.agentlab.bex.layer05_androidapi.FileShareApi(documents)
        val pdf = com.agentlab.bex.layer05_androidapi.PdfTextApi(this, documents)
        val ocr = com.agentlab.bex.layer05_androidapi.ImageTextApi(this, documents)
        val taskAccess = object : com.agentlab.bex.layer06_common.model.TaskActions {
            override suspend fun create(conversation: String, question: String, delaySeconds: Long) = tasks.create(conversation, question, delaySeconds)
            override suspend fun list(conversation: String) = tasks.list(conversation)
            override suspend fun cancel(conversation: String, id: String) = tasks.cancel(conversation, id)
        }
        val capabilities = listOf(
            com.agentlab.bex.layer04_agent_tools.capabilities.location.GetCurrentLocation(locationApi),
            com.agentlab.bex.layer04_agent_tools.capabilities.documenttree.ListAuthorizedDocuments(documentTree),
            com.agentlab.bex.layer04_agent_tools.capabilities.documenttree.ReadAuthorizedText(documentTree),
            com.agentlab.bex.layer04_agent_tools.capabilities.documenttree.WriteAuthorizedText(documentTree),
            com.agentlab.bex.layer04_agent_tools.capabilities.notifications.ShowNotification(notifications),
            com.agentlab.bex.layer04_agent_tools.capabilities.notifications.ShowIsland(notifications),
            com.agentlab.bex.layer04_agent_tools.capabilities.notifications.DismissOwnNotification(notifications),
            com.agentlab.bex.layer04_agent_tools.capabilities.notifications.RequestNotificationPermission(notifications),
            com.agentlab.bex.layer04_agent_tools.capabilities.notifications.EnableNotificationListening(notifications),
            com.agentlab.bex.layer04_agent_tools.capabilities.notifications.SearchNotifications(notifications),
            com.agentlab.bex.layer04_agent_tools.capabilities.notifications.DismissCapturedNotification(notifications),
            com.agentlab.bex.layer04_agent_tools.capabilities.tasks.CreateBackgroundTask(taskAccess),
            com.agentlab.bex.layer04_agent_tools.capabilities.tasks.ListBackgroundTasks(taskAccess),
            com.agentlab.bex.layer04_agent_tools.capabilities.tasks.CancelBackgroundTask(taskAccess),
            com.agentlab.bex.layer04_agent_tools.capabilities.memory.SaveMemory(records),
            com.agentlab.bex.layer04_agent_tools.capabilities.memory.SearchMemory(records),
            com.agentlab.bex.layer04_agent_tools.capabilities.memory.DeleteMemory(records),
            com.agentlab.bex.layer04_agent_tools.capabilities.content.ExtractPdfText(pdf),
            com.agentlab.bex.layer04_agent_tools.capabilities.content.RecognizeImageText(ocr),
            com.agentlab.bex.layer04_agent_tools.capabilities.content.ShareWorkspaceFile(fileShare),
            com.agentlab.bex.layer04_agent_tools.capabilities.documents.ListWorkspaceFiles(documents),
            com.agentlab.bex.layer04_agent_tools.capabilities.documents.ReadWorkspaceText(documents),
            com.agentlab.bex.layer04_agent_tools.capabilities.documents.WriteWorkspaceText(documents),
            com.agentlab.bex.layer04_agent_tools.capabilities.documents.CreateWorkspaceDirectory(documents),
            com.agentlab.bex.layer04_agent_tools.capabilities.documents.CopyWorkspaceFile(documents),
            com.agentlab.bex.layer04_agent_tools.capabilities.documents.MoveWorkspaceFile(documents),
            com.agentlab.bex.layer04_agent_tools.capabilities.documents.DeleteWorkspaceFile(documents),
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
        val gateway = AgentGateway(listOf(ChatCompletionsConnection(), ResponsesConnection(), MessagesConnection()), capabilities, CapabilityCatalog::create)
        runtime = ExecutionRuntime(
            gateway,
            ChatStorage(this),
            AiSettingsStorage(this),
        )
        tasks = TaskCoordinator(records, com.agentlab.bex.layer05_androidapi.BackgroundTaskApi(this, AgentTaskWorker::class.java), gateway, saveResult = { conversation, id, text ->
            text.chunked(60_000).mapIndexed { index, chunk ->
                val path = "tasks/$id/result-$index.txt"
                documents.write(conversation, path, chunk)
                path
            }
        }) { conversation -> runtime.state.value.let { it.settings.forConversation(requireNotNull(it.conversations.firstOrNull { chat -> chat.id == conversation }) { "CONVERSATION_NOT_FOUND" }) } }
        runtime.bindAgentRecords(records, tasks)
        backgroundScope.launch {
            try { tasks.recoverQueued() }
            catch(e: kotlinx.coroutines.CancellationException) { throw e }
            catch(e: Exception) { com.agentlab.bex.layer06_common.model.ExecutionLog.record(stage="task-recovery",outcome="FAILED",error=e) }
        }
        runtime.approvalResolved = { request -> notifications.dismiss(request.conversationId, "approval") }
        runtime.approvalNotice = { request ->
            notifications.show(request.conversationId, "approval", getString(com.agentlab.bex.R.string.confirm_action), getString(com.agentlab.bex.R.string.approval_notification_hint), false)
        }
    }
}
