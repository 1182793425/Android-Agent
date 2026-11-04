package com.agentlab.bex.layer06_common.model

enum class AppearanceUnit { DP, SP, MS, FRACTION }
enum class AppearanceKey(val token: String, val minimum: Float, val maximum: Float, val unit: AppearanceUnit) {
    SMALL("bex_text_small", 10f, 32f, AppearanceUnit.SP),
    BODY("bex_text_body", 10f, 40f, AppearanceUnit.SP),
    HEADING("bex_text_heading", 12f, 48f, AppearanceUnit.SP),
    TITLE("bex_text_title", 14f, 64f, AppearanceUnit.SP),
    CONTROL("bex_control_size", 24f, 80f, AppearanceUnit.DP),
    ICON("bex_icon_size", 12f, 40f, AppearanceUnit.DP),
    SPACING("bex_space_lg", 4f, 32f, AppearanceUnit.DP),
    CORNER("bex_corner_radius", 0f, 48f, AppearanceUnit.DP),
    PAGE_ENTER("bex_motion_page_enter_ms", 0f, 1000f, AppearanceUnit.MS),
    PAGE_EXIT("bex_motion_page_exit_ms", 0f, 1000f, AppearanceUnit.MS),
    DRAWER_ENTER("bex_motion_drawer_enter_ms", 0f, 1000f, AppearanceUnit.MS),
    DRAWER_EXIT("bex_motion_drawer_exit_ms", 0f, 1000f, AppearanceUnit.MS),
    MENU_ENTER("bex_motion_menu_enter_ms", 0f, 1000f, AppearanceUnit.MS),
    MENU_EXIT("bex_motion_menu_exit_ms", 0f, 1000f, AppearanceUnit.MS),
    WELCOME_ENTER("bex_motion_welcome_enter_ms", 0f, 1000f, AppearanceUnit.MS),
    WELCOME_EXIT("bex_motion_welcome_exit_ms", 0f, 1000f, AppearanceUnit.MS),
    ENTER_X1("bex_motion_enter_x1", 0f, 1f, AppearanceUnit.FRACTION),
    ENTER_Y1("bex_motion_enter_y1", 0f, 1f, AppearanceUnit.FRACTION),
    ENTER_X2("bex_motion_enter_x2", 0f, 1f, AppearanceUnit.FRACTION),
    ENTER_Y2("bex_motion_enter_y2", 0f, 1f, AppearanceUnit.FRACTION),
    EXIT_X1("bex_motion_exit_x1", 0f, 1f, AppearanceUnit.FRACTION),
    EXIT_Y1("bex_motion_exit_y1", 0f, 1f, AppearanceUnit.FRACTION),
    EXIT_X2("bex_motion_exit_x2", 0f, 1f, AppearanceUnit.FRACTION),
    EXIT_Y2("bex_motion_exit_y2", 0f, 1f, AppearanceUnit.FRACTION);
    companion object {
        fun valid(values: Map<String, Float>): Boolean = values.all { (key, value) ->
            val rule = entries.firstOrNull { it.token == key }
            rule != null && value.isFinite() && value in rule.minimum..rule.maximum &&
                (rule.unit == AppearanceUnit.FRACTION || value % 1f == 0f)
        }
    }
}
