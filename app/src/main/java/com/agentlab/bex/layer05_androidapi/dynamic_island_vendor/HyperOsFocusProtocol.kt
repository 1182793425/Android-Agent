package com.agentlab.bex.layer05_androidapi.dynamic_island_vendor

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import com.agentlab.bex.R
import com.agentlab.bex.layer05_androidapi.dynamic_island.DynamicIslandContent
import org.json.JSONObject

/**
 * HyperOS 超级岛的协议细节：能力查询、参数拼装与图片资源登记。
 *
 * 与 [HyperOsDynamicIsland] 的分工：本对象只回答「HyperOS 要什么」， 适配类只回答「灵动岛接口语义怎么落到 HyperOS 上」，两者互不掺杂，
 * 后续模板扩展只改本对象，不改接口层。
 *
 * 依据《小米澎湃OS 超级岛开发指南》与《小米超级岛通知模板库》：
 * 1. 岛参数是一段 JSON 字符串，写进通知 extras 的 `miui.focus.param`；
 * 2. 自定义图片必须先用 [android.graphics.drawable.Icon] 登记到 extras 的 `miui.focus.pics`， JSON 里只引用键名，不能直接写资源
 *    ID 或 URL（URL 仅 MIPUSH 通道支持）；
 * 3. 只有 OS3 支持岛，OS2 只支持焦点通知，版本由 `notification_focus_protocol` 给出。
 *
 * 字段语义全部按官方模板库对齐，不做“看起来像”的猜测：
 * - 大岛 A 区用图文组件 1（`imageTextInfoLeft`，图标 + 大字，建议不超过 4 个中文字）；
 * - 大岛 B 区在有进度时用进度文本组件（`progressTextInfo`），无进度时留空（模板 1：图文组件 1 + 空）；
 * - 小岛在有进度时用图标组合组件（`combinePicInfo`，中心图标 + 外圈环形进度），无进度时用图标组件。
 */
internal object HyperOsFocusProtocol {

    /** 岛参数在通知 extras 中的键名。 */
    const val KEY_PARAM = "miui.focus.param"

    /** 自定义图片登记表在通知 extras 中的键名。 */
    const val KEY_PICS = "miui.focus.pics"

    /** 本应用图标在图片登记表中的键名，JSON 侧只引用该键名。 */
    const val PIC_ISLAND = "miui.focus.pic_island"

    /** 开放平台开通超级岛后下发的 App Id，必须配到清单的 meta-data 才能通过鉴权。 */
    const val META_APP_ID = "com.xiaomi.xms.APP_ID"

    /** OS3 的焦点通知协议版本号；小于该值只支持焦点通知，不支持岛。 */
    const val ISLAND_MIN_PROTOCOL = 3

    /** 查询焦点通知协议版本的系统设置键，1=OS1，2=OS2，3=OS3。 */
    private const val PROTOCOL_SETTINGS_KEY = "notification_focus_protocol"

    /** SystemUI 提供的焦点通知权限查询通道。 */
    private const val FOCUS_PROVIDER_URI = "content://miui.statusbar.notification.public"

    /** 业务场景标识，用于厂商侧数据统计；正式场景需与开放平台提报的场景一致。 */
    private const val BUSINESS_SCENE = "other"

    /** 岛参数自身的协议版本，官方示例固定为 1。 */
    private const val PARAM_PROTOCOL = 1

    /** 岛属性：1 表示以信息展示为主，2 表示以操作为主。 */
    private const val ISLAND_PROPERTY_INFO = 1

    /** 图片类型：大岛与小岛内均取 1（静态图标）；展开态中 1 表示应用图标。 */
    private const val PIC_TYPE_STATIC = 1

    /** 展开态文本组件类型：1 为大字主文本在上、次要文本在下的两行结构。 */
    private const val BASE_INFO_TEXT_STYLE = 1

    /** 大岛 A 区大字建议不超过 4 个中文字，超出会被系统压缩成小字或裁切。 */
    private const val ISLAND_LABEL_MAX = 4

    private const val COLOR_ACCENT = "#3482FF"
    private const val COLOR_PROGRESS_REACH = "#3482FF"
    private const val COLOR_PROGRESS_UNREACH = "#D9D9D9"

    /**
     * 查询当前系统的焦点通知协议版本。
     *
     * [Settings.System] 的读取不需要任何权限；非小米设备上该键不存在， 直接返回 0，因此不会误判为可用。
     */
    fun protocolVersion(context: Context): Int =
        try {
            Settings.System.getInt(context.contentResolver, PROTOCOL_SETTINGS_KEY, 0)
        } catch (error: RuntimeException) {
            0
        }

    /**
     * 查询本应用的焦点通知权限是否开启。
     *
     * 官方注明该调用是耗时操作（需要跨进程访问 SystemUI），必须在工作线程执行， 因此适配类只在显式刷新时调用，不在 [HyperOsDynamicIsland.show]
     * 的主线程路径上调用。
     *
     * @return true 已开启；false 已关闭；null 查询失败或系统无该能力（无法判断）。
     */
    fun queryFocusPermission(context: Context): Boolean? =
        try {
            val arguments = Bundle().apply { putString("package", context.packageName) }
            val result =
                context.contentResolver.call(
                    Uri.parse(FOCUS_PROVIDER_URI),
                    "canShowFocus",
                    null,
                    arguments,
                )
            result?.getBoolean("canShowFocus", false)
        } catch (error: Exception) {
            null
        }

    /** 读取清单中配置的超级岛 App Id；未配置时返回 null。 */
    fun readAppId(context: Context): String? =
        try {
            @Suppress("DEPRECATION")
            val info =
                context.packageManager.getApplicationInfo(
                    context.packageName,
                    PackageManager.GET_META_DATA,
                )
            info.metaData?.getString(META_APP_ID)?.trim()?.takeIf { it.isNotEmpty() }
        } catch (error: PackageManager.NameNotFoundException) {
            null
        }

    /** 登记自定义图片；JSON 中的 `pic` 字段即引用这里的键名。 */
    fun buildPics(context: Context): Bundle =
        Bundle().apply {
            putParcelable(PIC_ISLAND, Icon.createWithResource(context, R.drawable.ic_lightbulb))
        }

    /**
     * 拼装完整的 `miui.focus.param` JSON。
     *
     * 结构分四块：通知属性（`protocol` / `business` / `updatable`）、 展开态（`baseInfo`）、息屏与状态栏（`aodTitle` /
     * `ticker`）、岛数据（`param_island`）。
     */
    fun buildParams(content: DynamicIslandContent): String {
        val percent = content.progressPercent()
        val label = islandLabel(content)
        val paramV2 =
            JSONObject()
                .put("protocol", PARAM_PROTOCOL)
                .put("business", BUSINESS_SCENE)
                .put("updatable", true)
                .put("islandFirstFloat", true)
                .put("ticker", label)
                .put("tickerPic", PIC_ISLAND)
                .put("aodTitle", content.title)
                .put("aodPic", PIC_ISLAND)
                .put("baseInfo", buildBaseInfo(content))
                .put("param_island", buildIsland(label, percent))
        return JSONObject().put("param_v2", paramV2).toString()
    }

    /** 展开态：文本组件 1，完整标题与正文在这里承载，不受岛上字数限制。 */
    private fun buildBaseInfo(content: DynamicIslandContent): JSONObject =
        JSONObject()
            .put("type", BASE_INFO_TEXT_STYLE)
            .put("title", content.title)
            .put("content", content.text)
            .put("colorTitle", COLOR_ACCENT)

    /** 岛数据：大岛与小岛都必须给出，缺失时系统按无效参数丢弃整条岛信息。 */
    private fun buildIsland(label: String, percent: Int?): JSONObject =
        JSONObject()
            .put("islandProperty", ISLAND_PROPERTY_INFO)
            .put("dismissIsland", false)
            .put("bigIslandArea", buildBigIsland(label, percent))
            .put("smallIslandArea", buildSmallIsland(percent))

    /**
     * 大岛：A 区固定为图文组件 1，B 区按有无进度选择进度文本组件或留空。
     *
     * 无进度时刻意不塞文本组件：大岛 B 区大字同样建议不超过 4 个中文字， 正文放进去只会被裁切，留给展开态承载更合理。
     *
     * 大字强调色字段用官方示例的 `useHighLight`，不是模板库转录版里的 `showHighlightColor`。
     */
    private fun buildBigIsland(label: String, percent: Int?): JSONObject {
        val area =
            JSONObject()
                .put(
                    "imageTextInfoLeft",
                    JSONObject()
                        .put("type", PIC_TYPE_STATIC)
                        .put("picInfo", islandPic())
                        .put(
                            "textInfo",
                            JSONObject()
                                .put("title", label)
                                .put("narrowFont", false)
                                .put("useHighLight", true),
                        ),
                )
        if (percent == null) return area
        return area.put(
            "progressTextInfo",
            JSONObject()
                .put("progressInfo", progressInfo(percent))
                .put("textInfo", JSONObject().put("title", "$percent%").put("useHighLight", false)),
        )
    }

    /** 小岛：有进度时环形进度包住图标，无进度时只放图标，不额外堆文字。 */
    private fun buildSmallIsland(percent: Int?): JSONObject {
        val pic = islandPic()
        if (percent == null) return JSONObject().put("picInfo", pic)
        return JSONObject()
            .put(
                "combinePicInfo",
                JSONObject()
                    .put("picInfo", pic)
                    .put("progressInfo", progressInfo(percent).put("isCCW", false)),
            )
    }

    private fun islandPic(): JSONObject =
        JSONObject().put("type", PIC_TYPE_STATIC).put("pic", PIC_ISLAND)

    private fun progressInfo(percent: Int): JSONObject =
        JSONObject()
            .put("progress", percent)
            .put("colorReach", COLOR_PROGRESS_REACH)
            .put("colorUnReach", COLOR_PROGRESS_UNREACH)

    /** 岛标签：优先取环境胶囊文字，缺省回退标题，再按字数上限截断。 */
    private fun islandLabel(content: DynamicIslandContent): String {
        val raw = content.chipText?.trim().takeUnless { it.isNullOrEmpty() } ?: content.title.trim()
        return takeCodePoints(raw, ISLAND_LABEL_MAX)
    }

    /** 按码点截断，避免把 emoji 或代理对切成半个字符。 */
    private fun takeCodePoints(text: String, max: Int): String {
        if (max <= 0) return ""
        if (text.codePointCount(0, text.length) <= max) return text
        return text.substring(0, text.offsetByCodePoints(0, max))
    }
}
