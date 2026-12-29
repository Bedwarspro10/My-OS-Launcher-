package com.android.launcher3

/**
 * Exact ColorOS 17 SMARTPHONE-ONLY layout metrics extracted from:
 * - `res/xml/device_profiles.xml` (General & Simple phone profiles)
 * - `res/values/integers.xml`
 *
 * Foldable and tablet profiles are intentionally excluded per user rule.
 */
object PhoneDeviceProfile {
    // General Phone Profile (4x6)
    const val NUM_COLUMNS = 4
    const val NUM_ROWS = 6
    const val NUM_ALL_APPS_COLUMNS = 4
    const val NUM_FOLDER_COLUMNS = 3
    const val NUM_FOLDER_ROWS = 4
    const val NUM_HOTSEAT_ICONS = 4
    const val NUM_FOLDER_PREVIEW = 3

    const val ICON_IMAGE_SIZE_DP = 56f
    const val ICON_TEXT_SIZE_SP = 12f
    const val ICON_DRAWABLE_PADDING_DP = 4f
    const val ICON_TEXT_HEIGHT_DP = 26f
    const val WORKSPACE_ICON_PADDING_TOP_DP = 9f
    const val GRID_CELL_PADDING_DP = 2f

    const val ALL_APPS_CELL_HEIGHT_DP = 100f
    const val FAST_SCROLLER_WIDTH_DP = 25f

    const val HOTSEAT_HEIGHT_DP = 84f
    const val HOTSEAT_MARGIN_BOTTOM_GESTURE_DP = 26f
    const val HOTSEAT_MARGIN_BOTTOM_NAV_BAR_DP = 44f
    const val HOTSEAT_PADDING_TOP_DP = 12f
    const val HOTSEAT_PADDING_BOTTOM_DP = 12f
    const val BOTTOM_SEARCH_MARGIN_BOTTOM_DP = 26f

    const val CELL_LAYOUT_HEIGHT_DP = 564f
    const val CELL_LAYOUT_PADDING_HOR_3COL_DP = 30f
    const val CELL_LAYOUT_PADDING_HOR_4COL_DP = 16f
    const val CELL_LAYOUT_PADDING_HOR_5COL_DP = 10f
    const val WORKSPACE_PADDING_TOP_DP = 60f

    const val INDICATOR_WIDTH_DP = 6f
    const val INDICATOR_HEIGHT_DP = 6f
    const val INDICATOR_SPACING_DP = 6f

    const val SYSTEM_SHORTCUT_HEIGHT_DP = 60f

    // Folder display option (phone)
    const val FOLDER_CHILD_ICON_PADDING_TOP_DP = 11f
    const val FOLDER_PAGE_MARGIN_LR_DP = 30f
    const val FOLDER_ICON_DRAWABLE_PADDING_DP = 6f
    const val FOLDER_WORKSPACE_ICON_PADDING_TOP_DP = 12f

    // Simple Mode Phone Profile (3x4)
    object Simple {
        const val NUM_COLUMNS = 3
        const val NUM_ROWS = 4
        const val NUM_FOLDER_COLUMNS = 2
        const val NUM_FOLDER_ROWS = 3
        const val NUM_HOTSEAT_ICONS = 3
        const val NUM_FOLDER_PREVIEW = 2
        const val GRID_CELL_PADDING_DP = 4f
        const val CELL_LAYOUT_HEIGHT_DP = 540f
        const val CELL_LAYOUT_PADDING_HOR_DP = 12f
        const val HOTSEAT_PADDING_BOTTOM_DP = 7f
    }

    fun horizontalPaddingDpForColumns(cols: Int): Float = when (cols) {
        3 -> CELL_LAYOUT_PADDING_HOR_3COL_DP
        5 -> CELL_LAYOUT_PADDING_HOR_5COL_DP
        else -> CELL_LAYOUT_PADDING_HOR_4COL_DP
    }
}
