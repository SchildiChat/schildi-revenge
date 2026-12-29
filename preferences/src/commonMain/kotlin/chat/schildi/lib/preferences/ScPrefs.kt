package chat.schildi.lib.preferences

import chat.schildi.resources.toStringHolder
import chat.schildi.resources.AvailableLocales
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.runBlocking
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_edit
import shire.res.generated.resources.action_mark_as_read
import shire.res.generated.resources.action_mark_as_read_fully_read
import shire.res.generated.resources.action_mark_as_read_private
import shire.res.generated.resources.action_mark_as_read_private_fully_read
import shire.res.generated.resources.action_none
import shire.res.generated.resources.action_react
import shire.res.generated.resources.action_reply
import shire.res.generated.resources.hint_composer_format_html
import shire.res.generated.resources.hint_composer_format_markdown
import shire.res.generated.resources.hint_composer_format_plain
import shire.res.generated.resources.hint_settings
import shire.res.generated.resources.pref_allow_empty_message_send_summary
import shire.res.generated.resources.pref_allow_empty_message_send_title
import shire.res.generated.resources.pref_allow_live_timeline_merge_summary
import shire.res.generated.resources.pref_allow_live_timeline_merge_title
import shire.res.generated.resources.pref_always_show_keyboard_focus
import shire.res.generated.resources.pref_always_show_sdk_unread_line_summary
import shire.res.generated.resources.pref_always_show_sdk_unread_line_title
import shire.res.generated.resources.pref_animate_avatars_summary
import shire.res.generated.resources.pref_animate_avatars_title
import shire.res.generated.resources.pref_auto_hide_composer_summary
import shire.res.generated.resources.pref_auto_hide_composer_title
import shire.res.generated.resources.pref_auto_mark_read_trigger_live
import shire.res.generated.resources.pref_auto_mark_read_trigger_never
import shire.res.generated.resources.pref_auto_mark_read_trigger_room_close
import shire.res.generated.resources.pref_auto_mark_read_trigger_title
import shire.res.generated.resources.pref_automatic_back_pagination_title
import shire.res.generated.resources.pref_black_theme_summary
import shire.res.generated.resources.pref_black_theme_title
import shire.res.generated.resources.pref_category_conversation
import shire.res.generated.resources.pref_category_conversation_summary
import shire.res.generated.resources.pref_category_developer_options
import shire.res.generated.resources.pref_category_dimensions
import shire.res.generated.resources.pref_category_dimensions_summary
import shire.res.generated.resources.pref_category_inbox
import shire.res.generated.resources.pref_category_inbox_summary
import shire.res.generated.resources.pref_category_keyboard_control
import shire.res.generated.resources.pref_category_layout_weights
import shire.res.generated.resources.pref_category_scale
import shire.res.generated.resources.pref_category_spaces
import shire.res.generated.resources.pref_category_spaces_summary
import shire.res.generated.resources.pref_category_split_limits
import shire.res.generated.resources.pref_category_split_screen
import shire.res.generated.resources.pref_category_split_screen_summary
import shire.res.generated.resources.pref_category_theme_dark
import shire.res.generated.resources.pref_category_theme_light
import shire.res.generated.resources.pref_category_typing_notices
import shire.res.generated.resources.pref_close_to_tray_summary
import shire.res.generated.resources.pref_close_to_tray_title
import shire.res.generated.resources.pref_dark_theme_title
import shire.res.generated.resources.pref_debug_avatar_render_states_title
import shire.res.generated.resources.pref_disable_typing_notice_in_public_rooms_summary
import shire.res.generated.resources.pref_disable_typing_notice_in_public_rooms_title
import shire.res.generated.resources.pref_focus_follows_mouse_summary
import shire.res.generated.resources.pref_focus_follows_mouse_title
import shire.res.generated.resources.pref_font_scale
import shire.res.generated.resources.pref_message_font_size_summary
import shire.res.generated.resources.pref_message_font_size_title
import shire.res.generated.resources.pref_formatted_composer_preview_summary
import shire.res.generated.resources.pref_formatted_composer_preview_title
import shire.res.generated.resources.pref_framed_rop_spinner_summary
import shire.res.generated.resources.pref_framed_rop_spinner_title
import shire.res.generated.resources.pref_hide_empty_conversation_details_pane_summary
import shire.res.generated.resources.pref_hide_empty_conversation_details_pane_title
import shire.res.generated.resources.pref_hide_empty_inbox_pane_summary
import shire.res.generated.resources.pref_hide_empty_inbox_pane_title
import shire.res.generated.resources.pref_hide_message_authenticity_not_guaranteed_summary
import shire.res.generated.resources.pref_hide_message_authenticity_not_guaranteed_title
import shire.res.generated.resources.pref_hide_message_authenticity_warnings_in_bridged_chats_summary
import shire.res.generated.resources.pref_hide_message_authenticity_warnings_in_bridged_chats_title
import shire.res.generated.resources.pref_hide_window_decoration_summary
import shire.res.generated.resources.pref_hide_window_decoration_title
import shire.res.generated.resources.pref_inbox_conversation_dual_pane_min_width_title
import shire.res.generated.resources.pref_conversation_details_split_min_width_title
import shire.res.generated.resources.pref_conversation_details_split_summary
import shire.res.generated.resources.pref_conversation_details_split_title
import shire.res.generated.resources.pref_desktop_notifications_summary
import shire.res.generated.resources.pref_desktop_notifications_title
import shire.res.generated.resources.pref_initial_window_height_summary
import shire.res.generated.resources.pref_initial_window_height_title
import shire.res.generated.resources.pref_initial_window_width_summary
import shire.res.generated.resources.pref_initial_window_width_title
import shire.res.generated.resources.pref_layout_weight_conversation_title
import shire.res.generated.resources.pref_layout_weight_inbox_title
import shire.res.generated.resources.pref_layout_weight_room_details_title
import shire.res.generated.resources.pref_layout_weight_settings_root_title
import shire.res.generated.resources.pref_layout_weight_settings_title
import shire.res.generated.resources.pref_max_width_conversation_title
import shire.res.generated.resources.pref_max_width_inbox_title
import shire.res.generated.resources.pref_max_width_room_details_title
import shire.res.generated.resources.pref_max_width_settings_title
import shire.res.generated.resources.pref_minimal_mode_summary
import shire.res.generated.resources.pref_minimal_mode_title
import shire.res.generated.resources.pref_notification_action_primary_title
import shire.res.generated.resources.pref_notification_action_secondary_title
import shire.res.generated.resources.pref_notification_only_alert_once_summary
import shire.res.generated.resources.pref_notification_only_alert_once_title
import shire.res.generated.resources.pref_prefer_dual_pane_inbox_summary
import shire.res.generated.resources.pref_prefer_dual_pane_inbox_title
import shire.res.generated.resources.pref_preferred_message_format_summary
import shire.res.generated.resources.pref_preferred_message_format_title
import shire.res.generated.resources.pref_render_scale
import shire.res.generated.resources.pref_send_typing_notice_summary
import shire.res.generated.resources.pref_send_typing_notice_title
import shire.res.generated.resources.pref_sender_name_colors_accent
import shire.res.generated.resources.pref_sender_name_colors_title
import shire.res.generated.resources.pref_show_dev_infos_summary
import shire.res.generated.resources.pref_show_dev_infos_title
import shire.res.generated.resources.pref_theme_follow_system_summary
import shire.res.generated.resources.pref_theme_follow_system_title
import shire.res.generated.resources.pref_view_hidden_events_title
import shire.res.generated.resources.pref_view_redactions_title
import shire.res.generated.resources.pref_window_transparency_summary
import shire.res.generated.resources.pref_window_transparency_title
import shire.res.generated.resources.pref_client_generated_unread_counts_summary
import shire.res.generated.resources.pref_client_generated_unread_counts_title
import shire.res.generated.resources.pref_compact_root_spaces_summary
import shire.res.generated.resources.pref_compact_root_spaces_title
import shire.res.generated.resources.pref_bury_low_priority_summary
import shire.res.generated.resources.pref_bury_low_priority_title
import shire.res.generated.resources.pref_canonical_space_parent_avatar_fallback_summary
import shire.res.generated.resources.pref_canonical_space_parent_avatar_fallback_title
import shire.res.generated.resources.pref_category_advanced_configuration
import shire.res.generated.resources.pref_category_advanced_configuration_summary
import shire.res.generated.resources.pref_category_chat_sorting
import shire.res.generated.resources.pref_category_composer
import shire.res.generated.resources.pref_category_general
import shire.res.generated.resources.pref_category_general_appearance
import shire.res.generated.resources.pref_category_general_behaviour
import shire.res.generated.resources.pref_category_general_summary
import shire.res.generated.resources.pref_category_message_actions
import shire.res.generated.resources.pref_category_message_appearance
import shire.res.generated.resources.pref_category_message_authenticity_warnings
import shire.res.generated.resources.pref_category_moderation_safety
import shire.res.generated.resources.pref_category_notification_actions
import shire.res.generated.resources.pref_category_notifications
import shire.res.generated.resources.pref_category_notifications_summary
import shire.res.generated.resources.pref_category_push_registrations
import shire.res.generated.resources.pref_category_read_tracking
import shire.res.generated.resources.pref_category_timeline_event_visibility
import shire.res.generated.resources.pref_category_unread_counts
import shire.res.generated.resources.pref_client_side_sort_by_unread_summary
import shire.res.generated.resources.pref_client_side_sort_by_unread_title
import shire.res.generated.resources.pref_composer_max_lines_summary
import shire.res.generated.resources.pref_composer_max_lines_title
import shire.res.generated.resources.pref_composer_max_lines_unfocused_summary
import shire.res.generated.resources.pref_composer_max_lines_unfocused_title
import shire.res.generated.resources.pref_debug_notifications_summary
import shire.res.generated.resources.pref_debug_notifications_title
import shire.res.generated.resources.pref_dev_quick_options_summary
import shire.res.generated.resources.pref_dev_quick_options_title
import shire.res.generated.resources.pref_dual_mention_unread_counts_summary
import shire.res.generated.resources.pref_dual_mention_unread_counts_title
import shire.res.generated.resources.pref_error_send_on_unverified_device_summary
import shire.res.generated.resources.pref_error_send_on_unverified_device_title
import shire.res.generated.resources.pref_force_fcm_distributor_summary
import shire.res.generated.resources.pref_force_fcm_distributor_title
import shire.res.generated.resources.pref_indicate_unread_count_underestimates_summary
import shire.res.generated.resources.pref_indicate_unread_count_underestimates_title
import shire.res.generated.resources.pref_locale
import shire.res.generated.resources.pref_locale_follow_system
import shire.res.generated.resources.pref_message_avatar_size_title
import shire.res.generated.resources.pref_message_max_width_summary
import shire.res.generated.resources.pref_message_max_width_title
import shire.res.generated.resources.pref_message_other_side_margin_summary
import shire.res.generated.resources.pref_message_other_side_margin_title
import shire.res.generated.resources.pref_pin_favorites_summary
import shire.res.generated.resources.pref_pin_favorites_title
import shire.res.generated.resources.pref_render_silent_unread_summary
import shire.res.generated.resources.pref_render_silent_unread_title
import shire.res.generated.resources.pref_send_jumps_to_bottom_summary
import shire.res.generated.resources.pref_send_jumps_to_bottom_title
import shire.res.generated.resources.pref_sort_with_silent_unread_summary
import shire.res.generated.resources.pref_sort_with_silent_unread_title
import shire.res.generated.resources.pseudo_space_accounts_summary
import shire.res.generated.resources.pseudo_space_accounts_title
import shire.res.generated.resources.pseudo_space_dms
import shire.res.generated.resources.pseudo_space_favorites
import shire.res.generated.resources.pseudo_space_groups
import shire.res.generated.resources.pseudo_space_hide_empty_unread
import shire.res.generated.resources.pseudo_space_invites
import shire.res.generated.resources.pseudo_space_notifications
import shire.res.generated.resources.pseudo_space_spaceless
import shire.res.generated.resources.pseudo_space_spaceless_groups
import shire.res.generated.resources.pseudo_space_unread
import shire.res.generated.resources.pref_pseudo_spaces_summary
import shire.res.generated.resources.pref_pseudo_spaces_title
import shire.res.generated.resources.pref_floating_date_summary
import shire.res.generated.resources.pref_floating_date_title
import shire.res.generated.resources.pref_force_open_at_unread_summary
import shire.res.generated.resources.pref_force_open_at_unread_title
import shire.res.generated.resources.pref_hide_account_selector_summary
import shire.res.generated.resources.pref_hide_account_selector_title
import shire.res.generated.resources.pref_hide_invite_avatars_summary
import shire.res.generated.resources.pref_hide_invite_avatars_title
import shire.res.generated.resources.pref_hide_media_always
import shire.res.generated.resources.pref_hide_media_never
import shire.res.generated.resources.pref_hide_media_public
import shire.res.generated.resources.pref_hide_media_title
import shire.res.generated.resources.pref_hide_parent_spaces_summary
import shire.res.generated.resources.pref_hide_parent_spaces_title
import shire.res.generated.resources.pref_longpress_close_to_unread_summary
import shire.res.generated.resources.pref_longpress_close_to_unread_title
import shire.res.generated.resources.pref_mark_fully_read_on_message_send_summary
import shire.res.generated.resources.pref_mark_fully_read_on_message_send_title
import shire.res.generated.resources.pref_message_swipe_action_left_title
import shire.res.generated.resources.pref_message_swipe_action_right_title
import shire.res.generated.resources.pref_only_mark_read_when_fully_read_summary
import shire.res.generated.resources.pref_only_mark_read_when_fully_read_title
import shire.res.generated.resources.pref_open_at_unread_summary
import shire.res.generated.resources.pref_open_at_unread_title
import shire.res.generated.resources.pref_pin_invites
import shire.res.generated.resources.pref_pin_invites_summary
import shire.res.generated.resources.pref_push_notifications_summary
import shire.res.generated.resources.pref_push_notifications_title
import shire.res.generated.resources.pref_read_receipt_type_private
import shire.res.generated.resources.pref_read_receipt_type_private_in_public_rooms
import shire.res.generated.resources.pref_read_receipt_type_public
import shire.res.generated.resources.pref_read_receipt_type_title
import shire.res.generated.resources.pref_sdk_sqlite_max_pool_size_summary
import shire.res.generated.resources.pref_sdk_sqlite_max_pool_size_title
import shire.res.generated.resources.pref_show_advanced_room_creation_parameters_summary
import shire.res.generated.resources.pref_show_advanced_room_creation_parameters_title
import shire.res.generated.resources.pref_skiko_vsync_summary
import shire.res.generated.resources.pref_skiko_vsync_title
import shire.res.generated.resources.pref_space_all_rooms_summary
import shire.res.generated.resources.pref_space_all_rooms_title
import shire.res.generated.resources.pref_space_unread_counts_mode_chats
import shire.res.generated.resources.pref_space_unread_counts_mode_hide
import shire.res.generated.resources.pref_space_unread_counts_mode_messages
import shire.res.generated.resources.pref_space_unread_counts_mode_title
import shire.res.generated.resources.pref_threaded_replies_in_main_timeline_summary
import shire.res.generated.resources.pref_threaded_replies_in_main_timeline_title
import shire.res.generated.resources.pref_threaded_unread_counts_summary
import shire.res.generated.resources.pref_threaded_unread_counts_title
import shire.res.generated.resources.pref_threads_as_details_summary
import shire.res.generated.resources.pref_threads_as_details_title
import shire.res.generated.resources.pref_url_previews_in_e2ee_rooms_summary
import shire.res.generated.resources.pref_url_previews_in_e2ee_rooms_title
import shire.res.generated.resources.pref_url_previews_require_explicit_links_summary
import shire.res.generated.resources.pref_url_previews_require_explicit_links_title
import shire.res.generated.resources.pref_request_url_previews_on_render_summary
import shire.res.generated.resources.pref_request_url_previews_on_render_title
import shire.res.generated.resources.pref_sender_name_colors_power_level
import shire.res.generated.resources.pref_sender_name_colors_user_id_hash
import shire.res.generated.resources.pref_space_navigation_summary
import shire.res.generated.resources.pref_space_navigation_title
import shire.res.generated.resources.pref_url_previews_title
import shire.res.generated.resources.pref_view_hidden_events_summary
import shire.res.generated.resources.pref_view_membership_events_in_public_rooms_summary
import shire.res.generated.resources.pref_view_membership_events_in_public_rooms_title
import shire.res.generated.resources.pseudo_space_joined_long
import shire.res.generated.resources.push_history_title

// TODO
private const val PSEUDO_SPACE_DEFAULT_ORDER = ""

object ScPrefs {

    const val LOCALE_DEFAULT = "en"
    val availableLocaleSettings = (
        listOf(ScListPrefEntry("", Res.string.pref_locale_follow_system.toStringHolder())) +
        (listOf(LOCALE_DEFAULT) + AvailableLocales.codes).map {
            ScListPrefEntry(it, languageDisplayName(it).toStringHolder())
        }
    ).toPersistentList()

    // Render scale
    val RENDER_SCALE = ScFloatPref("RENDER_SCALE", 1f, Res.string.pref_render_scale, minValue = 0.5f, maxValue = 5f, allowLiveSliderChange = false)
    val FONT_SCALE = ScFloatPref("FONT_SCALE", 1f, Res.string.pref_font_scale, minValue = 0.5f, maxValue = 5f, allowLiveSliderChange = false)

    // Layout limits
    val MAX_WIDTH_INBOX = ScIntPref("MAX_WIDTH_INBOX", 1024, Res.string.pref_max_width_inbox_title, minValue = 400, maxValue = 4000)
    val MAX_WIDTH_CONVERSATION = ScIntPref("MAX_WIDTH_CONVERSATION", 1600, Res.string.pref_max_width_conversation_title, minValue = 400, maxValue = 4000)
    val MAX_WIDTH_ROOM_DETAILS = ScIntPref("MAX_WIDTH_ROOM_DETAILS", 600, Res.string.pref_max_width_room_details_title, minValue = 200, maxValue = 4000)
    val MAX_WIDTH_SETTINGS = ScIntPref("MAX_WIDTH_SETTINGS", 1024, Res.string.pref_max_width_settings_title, minValue = 400, maxValue = 4000, allowLiveSliderChange = false)
    // Layout weights
    val LAYOUT_WEIGHT_INBOX = ScIntPref("LAYOUT_WEIGHT_INBOX", 80, Res.string.pref_layout_weight_inbox_title, minValue = 20, maxValue = 1000)
    val LAYOUT_WEIGHT_CONVERSATION = ScIntPref("LAYOUT_WEIGHT_CONVERSATION", 100, Res.string.pref_layout_weight_conversation_title, minValue = 20, maxValue = 1000)
    val LAYOUT_WEIGHT_ROOM_DETAILS = ScIntPref("LAYOUT_WEIGHT_ROOM_DETAILS", 40, Res.string.pref_layout_weight_room_details_title, minValue = 20, maxValue = 1000)
    val LAYOUT_WEIGHT_SETTINGS = ScIntPref("LAYOUT_WEIGHT_SETTINGS", 100, Res.string.pref_layout_weight_settings_title, minValue = 20, maxValue = 1000, allowLiveSliderChange = false)
    val LAYOUT_WEIGHT_SETTINGS_ROOT = ScIntPref("LAYOUT_WEIGHT_SETTINGS_ROOT", 80, Res.string.pref_layout_weight_settings_root_title, minValue = 20, maxValue = 1000, allowLiveSliderChange = false)

    // Notifications
    val DESKTOP_NOTIFICATIONS = ScBoolPref("DESKTOP_NOTIFICATIONS", true, Res.string.pref_desktop_notifications_title, Res.string.pref_desktop_notifications_summary, supportedOnPlatform = scPrefPlatformSupport.desktopNotifications)
    val PUSH_NOTIFICATIONS = ScBoolPref("PUSH_NOTIFICATIONS", true, Res.string.pref_push_notifications_title, Res.string.pref_push_notifications_summary, supportedOnPlatform = scPrefPlatformSupport.pushNotifications)
    val NOTIFICATION_ONLY_ALERT_ONCE = ScBoolPref("NOTIFICATION_ONLY_ALERT_ONCE", false, Res.string.pref_notification_only_alert_once_title, Res.string.pref_notification_only_alert_once_summary, supportedOnPlatform = scPrefPlatformSupport.androidOnly)
    enum class NotificationAction {
        NONE,
        MARK_READ,
        MARK_READ_PRIVATE,
        MARK_READ_FULLY_READ,
        MARK_READ_PRIVATE_FULLY_READ;

        companion object {
            val MARK_AS_READ_ACTIONS = setOf(
                MARK_READ,
                MARK_READ_PRIVATE,
                MARK_READ_FULLY_READ,
                MARK_READ_PRIVATE_FULLY_READ,
            )
            val SETS_PUBLIC_RECEIPT = setOf(
                MARK_READ,
                MARK_READ_FULLY_READ,
            )
            val SETS_PRIVATE_RECEIPT = setOf(
                MARK_READ_PRIVATE,
                MARK_READ_PRIVATE_FULLY_READ,
            )
            val SETS_FULLY_READ_MARKER = setOf(
                MARK_READ_FULLY_READ,
                MARK_READ_PRIVATE_FULLY_READ,
            )
        }
    }
    private val notificationActionEntries = persistentListOf(
        ScListPrefEntry(NotificationAction.MARK_READ.name, Res.string.action_mark_as_read.toStringHolder()),
        ScListPrefEntry(NotificationAction.MARK_READ_PRIVATE.name, Res.string.action_mark_as_read_private.toStringHolder()),
        ScListPrefEntry(NotificationAction.MARK_READ_FULLY_READ.name, Res.string.action_mark_as_read_fully_read.toStringHolder()),
        ScListPrefEntry(NotificationAction.MARK_READ_PRIVATE_FULLY_READ.name, Res.string.action_mark_as_read_private_fully_read.toStringHolder()),
        ScListPrefEntry(NotificationAction.NONE.name, Res.string.action_none.toStringHolder()),
    )
    val NOTIFICATION_ACTION_PRIMARY = ScStringListPref(
        "NOTIFICATION_ACTION_PRIMARY",
        NotificationAction.MARK_READ_FULLY_READ.name,
        notificationActionEntries,
        Res.string.pref_notification_action_primary_title,
        supportedOnPlatform = scPrefPlatformSupport.notificationActions,
    )
    val NOTIFICATION_ACTION_SECONDARY = ScStringListPref(
        "NOTIFICATION_ACTION_SECONDARY",
        NotificationAction.NONE.name,
        notificationActionEntries,
        Res.string.pref_notification_action_secondary_title,
        supportedOnPlatform = scPrefPlatformSupport.notificationActions,
    )
    val FORCE_FCM_DISTRIBUTOR = ScBoolPref("FORCE_FCM_DISTRIBUTOR", false, Res.string.pref_force_fcm_distributor_title, Res.string.pref_force_fcm_distributor_summary, supportedOnPlatform = scPrefPlatformSupport.androidOnly, dependencies = PUSH_NOTIFICATIONS.asDependencies(), disabledValue = null)
    val PUSH_REGISTRATIONS_LIST = ScViewOnlyPref.Kind.PUSH_REGISTRATIONS(Res.string.pref_category_push_registrations, supportedOnPlatform = scPrefPlatformSupport.pushNotifications)
    val PUSH_HISTORY = ScViewOnlyPref.Kind.PUSH_HISTORY(Res.string.push_history_title, supportedOnPlatform = scPrefPlatformSupport.pushNotifications)

    // Tray icon
    val CLOSE_TO_TRAY = ScBoolPref("CLOSE_TO_TRAY", true, Res.string.pref_close_to_tray_title, Res.string.pref_close_to_tray_summary, supportedOnPlatform = scPrefPlatformSupport.desktopOnly)

    // Keyboard navigation
    val MINIMAL_MODE = ScBoolPref("MINIMAL_MODE", false, Res.string.pref_minimal_mode_title, Res.string.pref_minimal_mode_summary, supportedOnPlatform = scPrefPlatformSupport.desktopOnly)
    val ALWAYS_SHOW_KEYBOARD_FOCUS = ScBoolPref("ALWAYS_SHOW_KEYBOARD_FOCUS", false, Res.string.pref_always_show_keyboard_focus)
    val FOCUS_FOLLOWS_MOUSE = ScBoolPref("FOCUS_FOLLOWS_MOUSE", false, Res.string.pref_focus_follows_mouse_title, Res.string.pref_focus_follows_mouse_summary)

    object SpaceUnreadCountMode {
        const val MESSAGES = "MESSAGES"
        const val CHATS = "CHATS"
        const val HIDE = "HIDE"
    }

    // Developer options
    val RENDER_AVATAR_STATES = ScBoolPref("RENDER_AVATAR_STATES", false, Res.string.pref_debug_avatar_render_states_title)
    val SHOW_DEV_INFOS = ScBoolPref("SHOW_DEV_INFOS", false, Res.string.pref_show_dev_infos_title, Res.string.pref_show_dev_infos_summary)
    val DEV_QUICK_OPTIONS = ScBoolPref("DEV_QUICK_OPTIONS", false, Res.string.pref_dev_quick_options_title, Res.string.pref_dev_quick_options_summary)
    val FRAME_DROP_SPINNER = ScBoolPref("FRAME_DROP_SPINNER", false, Res.string.pref_framed_rop_spinner_title, Res.string.pref_framed_rop_spinner_summary)
    val DEBUG_NOTIFICATIONS = ScBoolPref("DEBUG_NOTIFICATIONS", false, Res.string.pref_debug_notifications_title, Res.string.pref_debug_notifications_summary, supportedOnPlatform = scPrefPlatformSupport.pushNotifications)
    val ALLOW_EMPTY_MESSAGE_SEND = ScBoolPref("ALLOW_EMPTY_MESSAGE_SEND", false, Res.string.pref_allow_empty_message_send_title, Res.string.pref_allow_empty_message_send_summary)
    val ALLOW_LIVE_TIMELINE_MERGE = ScBoolPref("ALLOW_LIVE_TIMELINE_MERGE", true, Res.string.pref_allow_live_timeline_merge_title, Res.string.pref_allow_live_timeline_merge_summary)
    val ALWAYS_SHOW_SDK_UNREAD_LINE = ScBoolPref("ALWAYS_SHOW_SDK_UNREAD_LINE", false, Res.string.pref_always_show_sdk_unread_line_title, Res.string.pref_always_show_sdk_unread_line_summary)

    // Appearance
    val LOCALE = ScStringListPref("LOCALE", "", availableLocaleSettings, Res.string.pref_locale, allowNonEntryValues = true)
    val INITIAL_WINDOW_WIDTH = ScIntPref("INITIAL_WINDOW_WIDTH", 900, Res.string.pref_initial_window_width_title, Res.string.pref_initial_window_width_summary, minValue = 600, maxValue = 3840, supportedOnPlatform = scPrefPlatformSupport.desktopOnly)
    val INITIAL_WINDOW_HEIGHT = ScIntPref("INITIAL_WINDOW_HEIGHT", 1200, Res.string.pref_initial_window_height_title, Res.string.pref_initial_window_height_summary, minValue = 600, maxValue = 2160, supportedOnPlatform = scPrefPlatformSupport.desktopOnly)
    val HIDE_WINDOW_DECORATION = ScBoolPref("HIDE_WINDOW_DECORATION", false, Res.string.pref_hide_window_decoration_title, Res.string.pref_hide_window_decoration_summary, requiresWindowRecreation = true, supportedOnPlatform = scPrefPlatformSupport.desktopOnly)
    val ANIMATE_AVATARS = ScBoolPref("ANIMATE_AVATARS", false, Res.string.pref_animate_avatars_title, Res.string.pref_animate_avatars_summary)
    val BACKGROUND_ALPHA_LIGHT = ScFloatPref("BACKGROUND_ALPHA_LIGHT", 1f, Res.string.pref_window_transparency_title, Res.string.pref_window_transparency_summary, minValue = 0f, maxValue = 1f, dependencies = HIDE_WINDOW_DECORATION.asDependencies(), stepSize = 0.01f, stringFormat = "%.2f", supportedOnPlatform = scPrefPlatformSupport.desktopOnly)
    val BACKGROUND_ALPHA_DARK = ScFloatPref("BACKGROUND_ALPHA_DARK", 1f, Res.string.pref_window_transparency_title, Res.string.pref_window_transparency_summary, minValue = 0f, maxValue = 1f, dependencies = HIDE_WINDOW_DECORATION.asDependencies(), stepSize = 0.01f, stringFormat = "%.2f", supportedOnPlatform = scPrefPlatformSupport.desktopOnly)
    val THEME_FOLLOW_SYSTEM = ScBoolPref("THEME_FOLLOW_SYSTEM", true, Res.string.pref_theme_follow_system_title, Res.string.pref_theme_follow_system_summary)
    val THEME_DARK = ScBoolPref("THEME_DARK", false, Res.string.pref_dark_theme_title, dependencies = listOf(THEME_FOLLOW_SYSTEM.toDependency(expect = false)))
    val BLACK_THEME = ScBoolPref(
        "BLACK_THEME",
        false,
        Res.string.pref_black_theme_title,
        Res.string.pref_black_theme_summary,
        dependencies = listOf(
            ScPrefFulfilledForAnyDependency(
                listOf(
                    THEME_FOLLOW_SYSTEM.toDependency(),
                    THEME_DARK.toDependency(),
                ),
            ),
        ),
    )

    // Moderation & safety
    enum class HideMediaMode {
        NEVER,
        PUBLIC,
        ALWAYS,
    }
    val HIDE_INVITE_AVATARS = ScBoolPref("HIDE_INVITE_AVATARS", false, Res.string.pref_hide_invite_avatars_title, Res.string.pref_hide_invite_avatars_summary)
    val HIDE_MEDIA = ScStringListPref(
        "HIDE_MEDIA",
        HideMediaMode.NEVER.name,
        persistentListOf(
            ScListPrefEntry(HideMediaMode.NEVER.name, Res.string.pref_hide_media_never.toStringHolder()),
            ScListPrefEntry(HideMediaMode.PUBLIC.name, Res.string.pref_hide_media_public.toStringHolder()),
            ScListPrefEntry(HideMediaMode.ALWAYS.name, Res.string.pref_hide_media_always.toStringHolder()),
        ),
        Res.string.pref_hide_media_title,
    )

    val CLIENT_GENERATED_UNREAD_COUNTS = ScBoolPref("CLIENT_GENERATED_UNREAD_COUNTS", true, Res.string.pref_client_generated_unread_counts_title, Res.string.pref_client_generated_unread_counts_summary, disabledValue = true)
    val RENDER_SILENT_UNREAD = ScBoolPref("RENDER_SILENT_UNREAD", true, Res.string.pref_render_silent_unread_title, Res.string.pref_render_silent_unread_summary, disabledValue = false)
    val INDICATE_UNREAD_COUNT_UNDERESTIMATES = ScBoolPref("INDICATE_UNREAD_COUNT_UNDERESTIMATES", true, Res.string.pref_indicate_unread_count_underestimates_title, Res.string.pref_indicate_unread_count_underestimates_summary, disabledValue = false, dependencies = RENDER_SILENT_UNREAD.asDependencies())
    val PIN_INVITES = ScBoolPref("PIN_INVITES", true, Res.string.pref_pin_invites, Res.string.pref_pin_invites_summary)
    val PIN_FAVORITES = ScBoolPref("PIN_FAVORITES", false, Res.string.pref_pin_favorites_title, Res.string.pref_pin_favorites_summary)
    val BURY_LOW_PRIORITY = ScBoolPref("BURY_LOW_PRIORITY", false, Res.string.pref_bury_low_priority_title, Res.string.pref_bury_low_priority_summary)
    val SORT_BY_UNREAD = ScBoolPref("SORT_BY_UNREAD", false, Res.string.pref_client_side_sort_by_unread_title, Res.string.pref_client_side_sort_by_unread_summary)
    val SORT_WITH_SILENT_UNREAD = ScBoolPref(
        "SORT_WITH_SILENT_UNREAD",
        true,
        Res.string.pref_sort_with_silent_unread_title,
        Res.string.pref_sort_with_silent_unread_summary,
        disabledValue = false,
        dependencies = listOf(
            SORT_BY_UNREAD.toDependency(),
            RENDER_SILENT_UNREAD.toDependency(),
        )
    )
    val DUAL_MENTION_UNREAD_COUNTS = ScBoolPref("DUAL_MENTION_UNREAD_COUNTS", false, Res.string.pref_dual_mention_unread_counts_title, Res.string.pref_dual_mention_unread_counts_summary)
    val CANONICAL_PARENT_SPACE_AVATAR_FALLBACK = ScBoolPref("CANONICAL_PARENT_SPACE_AVATAR_FALLBACK", true, Res.string.pref_canonical_space_parent_avatar_fallback_title, Res.string.pref_canonical_space_parent_avatar_fallback_summary)
    val PREFER_DUAL_PANE_INBOX = ScBoolPref("PREFER_DUAL_PANE_INBOX", true, Res.string.pref_prefer_dual_pane_inbox_title, Res.string.pref_prefer_dual_pane_inbox_summary)
    val PREFER_CONVERSATION_DETAILS_SPLIT = ScBoolPref("PREFER_CONVERSATION_DETAILS_SPLIT", true, Res.string.pref_conversation_details_split_title, Res.string.pref_conversation_details_split_summary)
    val ALLOW_THREADS_IN_DETAILS_PANE = ScBoolPref("ALLOW_THREADS_IN_DETAILS_PANE", true, Res.string.pref_threads_as_details_title, Res.string.pref_threads_as_details_summary)
    val HIDE_EMPTY_INBOX_PANE = ScBoolPref("HIDE_EMPTY_INBOX_PANE", false, Res.string.pref_hide_empty_inbox_pane_title, Res.string.pref_hide_empty_inbox_pane_summary)
    val HIDE_EMPTY_CONVERSATION_DETAILS_PANE = ScBoolPref("HIDE_EMPTY_CONVERSATION_DETAILS_PANE", true, Res.string.pref_hide_empty_conversation_details_pane_title, Res.string.pref_hide_empty_conversation_details_pane_summary)
    val INBOX_CONVERSATION_SPLIT_MIN_WIDTH = ScIntPref("INBOX_CONVERSATION_SPLIT_MIN_WIDTH", 1000, Res.string.pref_inbox_conversation_dual_pane_min_width_title, minValue = 400, maxValue = 2000)
    val CONVERSATION_DETAILS_SPLIT_MIN_WIDTH = ScIntPref("CONVERSATION_DETAILS_SPLIT_MIN_WIDTH", 1000, Res.string.pref_conversation_details_split_min_width_title, minValue = 400, maxValue = 2000)
    val HIDE_ACCOUNT_SELECTOR = ScBoolPref("HIDE_ACCOUNT_SELECTOR", false, Res.string.pref_hide_account_selector_title, Res.string.pref_hide_account_selector_summary)
    val SPACE_NAVIGATION = ScBoolPref("SPACE_NAVIGATION", true, Res.string.pref_space_navigation_title, Res.string.pref_space_navigation_summary)

    // Spaces
    val COMPACT_ROOT_SPACES = ScBoolPref("COMPACT_ROOT_SPACES", false, Res.string.pref_compact_root_spaces_title, Res.string.pref_compact_root_spaces_summary)
    val HIDE_PARENT_SPACES = ScBoolPref("HIDE_PARENT_SPACES", false, Res.string.pref_hide_parent_spaces_title, Res.string.pref_hide_parent_spaces_summary)
    val SPACE_UNREAD_COUNTS = ScStringListPref(
        "SPACE_UNREAD_COUNTS",
        SpaceUnreadCountMode.MESSAGES,
        persistentListOf(
            ScListPrefEntry(SpaceUnreadCountMode.MESSAGES, Res.string.pref_space_unread_counts_mode_messages.toStringHolder()),
            ScListPrefEntry(SpaceUnreadCountMode.CHATS, Res.string.pref_space_unread_counts_mode_chats.toStringHolder()),
            ScListPrefEntry(SpaceUnreadCountMode.HIDE, Res.string.pref_space_unread_counts_mode_hide.toStringHolder()),
        ),
        Res.string.pref_space_unread_counts_mode_title,
        null,
    )
    val PSEUDO_SPACE_ALL_ROOMS = ScBoolPref("PSEUDO_SPACE_ALL_CHATS", true, Res.string.pref_space_all_rooms_title, Res.string.pref_space_all_rooms_summary)
    val PSEUDO_SPACE_FAVORITES = ScBoolPref("PSEUDO_SPACE_FAVORITES", true, Res.string.pseudo_space_favorites, null)
    val PSEUDO_SPACE_DMS = ScBoolPref("PSEUDO_SPACE_DMS", true, Res.string.pseudo_space_dms, null)
    val PSEUDO_SPACE_GROUPS = ScBoolPref("PSEUDO_SPACE_GROUPS", false, Res.string.pseudo_space_groups, null)
    val PSEUDO_SPACE_SPACELESS_GROUPS = ScBoolPref("PSEUDO_SPACE_SPACELESS_GROUPS", false, Res.string.pseudo_space_spaceless_groups, null)
    val PSEUDO_SPACE_SPACELESS = ScBoolPref("PSEUDO_SPACE_SPACELESS", false, Res.string.pseudo_space_spaceless, null)
    val PSEUDO_SPACE_NOTIFICATIONS = ScBoolPref("PSEUDO_SPACE_NOTIFICATIONS", true, Res.string.pseudo_space_notifications, null)
    val PSEUDO_SPACE_UNREAD = ScBoolPref("PSEUDO_SPACE_UNREAD", false, Res.string.pseudo_space_unread, null)
    val PSEUDO_SPACE_INVITES = ScBoolPref("PSEUDO_SPACE_INVITES", true, Res.string.pseudo_space_invites, null)
    val PSEUDO_SPACE_JOINED = ScBoolPref("PSEUDO_SPACE_JOINED", false, Res.string.pseudo_space_joined_long, null)
    val PSEUDO_SPACE_ACCOUNTS = ScBoolPref("PSEUDO_SPACE_ACCOUNTS", false, Res.string.pseudo_space_accounts_title, Res.string.pseudo_space_accounts_summary)
    val PSEUDO_SPACE_ORDER_ALL_ROOMS = ScStringPref("PSEUDO_SPACE_ORDER_ALL_CHATS", PSEUDO_SPACE_DEFAULT_ORDER, Res.string.pref_space_all_rooms_title, null)
    val PSEUDO_SPACE_ORDER_FAVORITES = ScStringPref("PSEUDO_SPACE_ORDER_FAVORITES", PSEUDO_SPACE_DEFAULT_ORDER, Res.string.pseudo_space_favorites, null)
    val PSEUDO_SPACE_ORDER_DMS = ScStringPref("PSEUDO_SPACE_ORDER_DMS", PSEUDO_SPACE_DEFAULT_ORDER, Res.string.pseudo_space_dms, null)
    val PSEUDO_SPACE_ORDER_GROUPS = ScStringPref("PSEUDO_SPACE_ORDER_GROUPS", PSEUDO_SPACE_DEFAULT_ORDER, Res.string.pseudo_space_groups, null)
    val PSEUDO_SPACE_ORDER_SPACELESS_GROUPS = ScStringPref("PSEUDO_SPACE_ORDER_SPACELESS_GROUPS", PSEUDO_SPACE_DEFAULT_ORDER, Res.string.pseudo_space_spaceless_groups, null)
    val PSEUDO_SPACE_ORDER_SPACELESS = ScStringPref("PSEUDO_SPACE_ORDER_SPACELESS", PSEUDO_SPACE_DEFAULT_ORDER, Res.string.pseudo_space_spaceless, null)
    val PSEUDO_SPACE_ORDER_NOTIFICATIONS = ScStringPref("PSEUDO_SPACE_ORDER_NOTIFICATIONS", PSEUDO_SPACE_DEFAULT_ORDER, Res.string.pseudo_space_notifications, null)
    val PSEUDO_SPACE_ORDER_UNREAD = ScStringPref("PSEUDO_SPACE_ORDER_UNREAD", PSEUDO_SPACE_DEFAULT_ORDER, Res.string.pseudo_space_unread, null)
    val PSEUDO_SPACE_ORDER_INVITES = ScStringPref("PSEUDO_SPACE_ORDER_INVITES", PSEUDO_SPACE_DEFAULT_ORDER, Res.string.pseudo_space_invites, null)
    val PSEUDO_SPACE_ORDER_JOINED = ScStringPref("PSEUDO_SPACE_ORDER_JOINED", PSEUDO_SPACE_DEFAULT_ORDER, Res.string.pseudo_space_joined_long, null)
    val PSEUDO_SPACE_ORDER_ACCOUNTS = ScStringPref("PSEUDO_SPACE_ORDER_ACCOUNTS", PSEUDO_SPACE_DEFAULT_ORDER, Res.string.pseudo_space_accounts_title, Res.string.pseudo_space_accounts_summary)
    val PSEUDO_SPACE_HIDE_EMPTY_UNREAD = ScBoolPref("PSEUDO_SPACE_HIDE_EMPTY_UNREAD", true, Res.string.pseudo_space_hide_empty_unread, null, dependencies = listOf(
        ScPrefFulfilledForAnyDependency(listOf(PSEUDO_SPACE_NOTIFICATIONS.toDependency(), PSEUDO_SPACE_UNREAD.toDependency(), PSEUDO_SPACE_INVITES.toDependency()))
    ))

    // Timeline
    val THREAD_REPLIES_IN_MAIN_TIMELINE = ScBoolPref("THREAD_REPLIES_IN_MAIN_TIMELINE", true, Res.string.pref_threaded_replies_in_main_timeline_title, Res.string.pref_threaded_replies_in_main_timeline_summary)
    val HIDE_MESSAGE_AUTHENTICITY_WARNINGS_IN_BRIDGED_CHATS = ScBoolPref("HIDE_MESSAGE_AUTHENTICITY_WARNINGS_IN_BRIDGED_CHATS", false, Res.string.pref_hide_message_authenticity_warnings_in_bridged_chats_title, Res.string.pref_hide_message_authenticity_warnings_in_bridged_chats_summary)
    val HIDE_AUTHENTICITY_NOT_GUARANTEED = ScBoolPref("HIDE_AUTHENTICITY_NOT_GUARANTEED", false, Res.string.pref_hide_message_authenticity_not_guaranteed_title, Res.string.pref_hide_message_authenticity_not_guaranteed_summary)
    val VIEW_HIDDEN_EVENTS = ScBoolPref("VIEW_HIDDEN_EVENTS", false, Res.string.pref_view_hidden_events_title, Res.string.pref_view_hidden_events_summary)
    val VIEW_REDACTIONS = ScBoolPref("VIEW_REDACTIONS", false, Res.string.pref_view_redactions_title, dependencies = listOf(VIEW_HIDDEN_EVENTS.toDependency(expect = false)), disabledValue = true)
    val VIEW_MEMBERSHIP_EVENTS_IN_PUBLIC_ROOMS = ScBoolPref("VIEW_MEMBERSHIP_EVENTS_IN_PUBLIC_ROOMS", true, Res.string.pref_view_membership_events_in_public_rooms_title, Res.string.pref_view_membership_events_in_public_rooms_summary, dependencies = listOf(VIEW_HIDDEN_EVENTS.toDependency(expect = false)), disabledValue = true)
    val PREFERRED_MESSAGE_FORMAT = ScStringListPref(
        "PREFERRED_MESSAGE_FORMAT",
        defaultValue = ComposerFormat.MARKDOWN.toString(),
        items = persistentListOf(
            ScListPrefEntry(ComposerFormat.MARKDOWN.toString(), Res.string.hint_composer_format_markdown.toStringHolder()),
            ScListPrefEntry(ComposerFormat.PLAIN.toString(), Res.string.hint_composer_format_plain.toStringHolder()),
            ScListPrefEntry(ComposerFormat.HTML.toString(), Res.string.hint_composer_format_html.toStringHolder()),
        ),
        titleRes = Res.string.pref_preferred_message_format_title,
        summaryRes = Res.string.pref_preferred_message_format_summary,
    )
    val FORMATTED_COMPOSER_PREVIEW = ScBoolPref("FORMATTED_COMPOSER_PREVIEW", false, Res.string.pref_formatted_composer_preview_title, Res.string.pref_formatted_composer_preview_summary)
    val COMPOSER_MAX_LINES = ScIntPref("COMPOSER_MAX_LINES", 30, Res.string.pref_composer_max_lines_title, Res.string.pref_composer_max_lines_summary, minValue = 1, maxValue = 100)
    val COMPOSER_MAX_LINES_UNFOCUSED = ScIntPref("COMPOSER_MAX_LINES_UNFOCUSED", 20, Res.string.pref_composer_max_lines_unfocused_title, Res.string.pref_composer_max_lines_unfocused_summary, minValue = 1, maxValue = 100)
    val URL_PREVIEWS = ScBoolPref("URL_PREVIEWS", false, Res.string.pref_request_url_previews_on_render_title, Res.string.pref_request_url_previews_on_render_summary)
    val URL_PREVIEWS_IN_E2EE_ROOMS = ScBoolPref("URL_PREVIEWS_IN_E2EE_ROOMS", false, Res.string.pref_url_previews_in_e2ee_rooms_title, Res.string.pref_url_previews_in_e2ee_rooms_summary, dependencies = URL_PREVIEWS.asDependencies(), disabledValue = false)
    val URL_PREVIEWS_REQUIRE_EXPLICIT_LINKS = ScBoolPref("URL_PREVIEWS_REQUIRE_EXPLICIT_LINKS", true, Res.string.pref_url_previews_require_explicit_links_title, Res.string.pref_url_previews_require_explicit_links_summary, dependencies = URL_PREVIEWS.asDependencies(), disabledValue = null)
    val FLOATING_DATE = ScBoolPref("FLOATING_DATE", true, Res.string.pref_floating_date_title, Res.string.pref_floating_date_summary)
    val OPEN_AT_UNREAD = ScBoolPref("OPEN_AT_UNREAD", false, Res.string.pref_open_at_unread_title, Res.string.pref_open_at_unread_summary)
    val FORCE_OPEN_AT_UNREAD = ScBoolPref("FORCE_OPEN_AT_UNREAD", false, Res.string.pref_force_open_at_unread_title, Res.string.pref_force_open_at_unread_summary, dependencies = OPEN_AT_UNREAD.asDependencies())
    val SEND_JUMPS_TO_BOTTOM = ScBoolPref("SEND_JUMPS_TO_BOTTOM", true, Res.string.pref_send_jumps_to_bottom_title, Res.string.pref_send_jumps_to_bottom_summary)

    enum class SenderNameColorMode {
        ACCENT,
        USER_ID_HASH,
        POWER_LEVEL,
    }
    val SENDER_NAME_COLORS = ScStringListPref(
        "SENDER_NAME_COLORS",
        SenderNameColorMode.ACCENT.name,
        persistentListOf(
            ScListPrefEntry(SenderNameColorMode.ACCENT.name, Res.string.pref_sender_name_colors_accent.toStringHolder()),
            ScListPrefEntry(SenderNameColorMode.USER_ID_HASH.name, Res.string.pref_sender_name_colors_user_id_hash.toStringHolder()),
            ScListPrefEntry(SenderNameColorMode.POWER_LEVEL.name, Res.string.pref_sender_name_colors_power_level.toStringHolder()),
        ),
        Res.string.pref_sender_name_colors_title,
    )


    enum class MessageSwipeAction {
        NONE,
        REPLY,
        REACT,
        MARK_READ,
        MARK_READ_PRIVATE,
        EDIT,
    }
    private val messageSwipeActionEntries = persistentListOf(
        ScListPrefEntry(MessageSwipeAction.NONE.name, Res.string.action_none.toStringHolder()),
        ScListPrefEntry(MessageSwipeAction.REPLY.name, Res.string.action_reply.toStringHolder()),
        ScListPrefEntry(MessageSwipeAction.REACT.name, Res.string.action_react.toStringHolder()),
        ScListPrefEntry(MessageSwipeAction.MARK_READ.name, Res.string.action_mark_as_read.toStringHolder()),
        ScListPrefEntry(MessageSwipeAction.MARK_READ_PRIVATE.name, Res.string.action_mark_as_read_private.toStringHolder()),
        ScListPrefEntry(MessageSwipeAction.EDIT.name, Res.string.action_edit.toStringHolder()),
    )
    val MESSAGE_SWIPE_ACTION_LEFT = ScStringListPref(
        "MESSAGE_SWIPE_ACTION_LEFT",
        MessageSwipeAction.NONE.name,
        messageSwipeActionEntries,
        Res.string.pref_message_swipe_action_left_title,
    )
    val MESSAGE_SWIPE_ACTION_RIGHT = ScStringListPref(
        "MESSAGE_SWIPE_ACTION_RIGHT",
        if (scPrefPlatformSupport.preferTouch) MessageSwipeAction.REPLY.name else MessageSwipeAction.NONE.name,
        messageSwipeActionEntries,
        Res.string.pref_message_swipe_action_right_title,
    )

    enum class AutoMarkAsReadTrigger {
        LIVE,
        ROOM_CLOSE,
        NEVER,
    }
    private val autoMarkAsReadTriggerEntries = persistentListOf(
        ScListPrefEntry(AutoMarkAsReadTrigger.LIVE.name, Res.string.pref_auto_mark_read_trigger_live.toStringHolder()),
        ScListPrefEntry(AutoMarkAsReadTrigger.ROOM_CLOSE.name, Res.string.pref_auto_mark_read_trigger_room_close.toStringHolder()),
        ScListPrefEntry(AutoMarkAsReadTrigger.NEVER.name, Res.string.pref_auto_mark_read_trigger_never.toStringHolder()),
    )
    enum class AutoMarkAsReadReceiptType {
        PUBLIC,
        PRIVATE,
        PRIVATE_IN_PUBLIC_ROOMS,
    }
    private val autoMarkAsReadReceiptTypeEntries = persistentListOf(
        ScListPrefEntry(AutoMarkAsReadReceiptType.PUBLIC.name, Res.string.pref_read_receipt_type_public.toStringHolder()),
        ScListPrefEntry(AutoMarkAsReadReceiptType.PRIVATE.name, Res.string.pref_read_receipt_type_private.toStringHolder()),
        ScListPrefEntry(AutoMarkAsReadReceiptType.PRIVATE_IN_PUBLIC_ROOMS.name, Res.string.pref_read_receipt_type_private_in_public_rooms.toStringHolder()),
    )

    val AUTO_MARK_AS_READ_TRIGGER = ScStringListPref(
        "AUTO_MARK_AS_READ_TRIGGER",
        AutoMarkAsReadTrigger.LIVE.name,
        autoMarkAsReadTriggerEntries,
        Res.string.pref_auto_mark_read_trigger_title,
    )
    val AUTO_MARK_AS_READ_READ_RECEIPT_TYPE = ScStringListPref(
        "AUTO_MARK_AS_READ_READ_RECEIPT_TYPE",
        AutoMarkAsReadReceiptType.PUBLIC.name,
        autoMarkAsReadReceiptTypeEntries,
        Res.string.pref_read_receipt_type_title,
        dependencies = listOf(
            ScPrefMatchesDependency(AUTO_MARK_AS_READ_TRIGGER, AutoMarkAsReadTrigger.NEVER.name).not()
        ),
        disabledValue = null,
    )
    val MARK_FULLY_READ_ON_MESSAGE_SEND = ScBoolPref("MARK_FULLY_READ_ON_MESSAGE_SEND", true, Res.string.pref_mark_fully_read_on_message_send_title, Res.string.pref_mark_fully_read_on_message_send_summary)
    val ONLY_MARK_READ_WHEN_FULLY_READ = ScBoolPref(
        "ONLY_MARK_READ_WHEN_FULLY_READ",
        false,
        Res.string.pref_only_mark_read_when_fully_read_title,
        Res.string.pref_only_mark_read_when_fully_read_summary,
        dependencies = listOf(
            ScPrefMatchesDependency(AUTO_MARK_AS_READ_TRIGGER, AutoMarkAsReadTrigger.NEVER.name).not()
        ),
    )
    val LONGPRESS_CLOSE_TO_UNREAD = ScBoolPref(
        "LONGPRESS_CLOSE_TO_UNREAD",
        false,
        Res.string.pref_longpress_close_to_unread_title,
        Res.string.pref_longpress_close_to_unread_summary,
        dependencies = listOf(
            ScPrefMatchesDependency(AUTO_MARK_AS_READ_TRIGGER, AutoMarkAsReadTrigger.ROOM_CLOSE.name)
        )
    )

    // Message rendering
    val MESSAGE_FONT_SIZE = ScIntPref("MESSAGE_FONT_SIZE", 14, Res.string.pref_message_font_size_title, Res.string.pref_message_font_size_summary, minValue = 8, maxValue = 24)
    val MESSAGE_OTHER_SIDE_MARGIN = ScIntPref("MESSAGE_OTHER_SIDE_MARGIN", 48, Res.string.pref_message_other_side_margin_title, Res.string.pref_message_other_side_margin_summary, minValue = 0, maxValue = 200)
    val MESSAGE_MAX_WIDTH = ScIntPref("MESSAGE_MAX_WIDTH", 1400, Res.string.pref_message_max_width_title, Res.string.pref_message_max_width_summary, minValue = 200, maxValue = 4000)
    val MESSAGE_AVATAR_SIZE = ScIntPref("MESSAGE_AVATAR_SIZE", 38, Res.string.pref_message_avatar_size_title, Res.string.pref_message_font_size_summary, minValue = 18, maxValue = 96)

    // Composer
    val AUTO_HIDE_COMPOSER = ScBoolPref("AUTO_HIDE_COMPOSER", false, Res.string.pref_auto_hide_composer_title, Res.string.pref_auto_hide_composer_summary, dependencies = MINIMAL_MODE.asDependencies(), supportedOnPlatform = scPrefPlatformSupport.desktopOnly)
    val SEND_TYPING_NOTICE = ScBoolPref("SEND_TYPING_NOTICE", true, Res.string.pref_send_typing_notice_title, Res.string.pref_send_typing_notice_summary)
    val DISABLE_SEND_TYPING_NOTICE_IN_PUBLIC_ROOMS = ScBoolPref("DISABLE_SEND_TYPING_NOTICE_IN_PUBLIC_ROOMS", false, Res.string.pref_disable_typing_notice_in_public_rooms_title, Res.string.pref_disable_typing_notice_in_public_rooms_summary, dependencies = SEND_TYPING_NOTICE.asDependencies())

    // Misc
    val SHOW_ADVANCED_ROOM_CREATION_PARAMETERS = ScBoolPref("SHOW_ADVANCED_ROOM_CREATION_PARAMETERS", false, Res.string.pref_show_advanced_room_creation_parameters_title, Res.string.pref_show_advanced_room_creation_parameters_summary)
    val AUTOMATIC_BACK_PAGINATION = ScBoolPref("AUTOMATIC_BACK_PAGINATION", false, Res.string.pref_automatic_back_pagination_title)
    val THREADED_UNREAD_COUNTS = ScBoolPref("THREADED_UNREAD_COUNTS", true, Res.string.pref_threaded_unread_counts_title, Res.string.pref_threaded_unread_counts_summary)
    val ERROR_SEND_ON_UNVERIFIED_DEVICE = ScBoolPref("ERROR_SEND_ON_UNVERIFIED_DEVICE", false, Res.string.pref_error_send_on_unverified_device_title, Res.string.pref_error_send_on_unverified_device_summary)

    // Advanced / low-level stuff
    val SKIKO_VSYNC = ScBoolPref("SKIKO_VSYNC", true, Res.string.pref_skiko_vsync_title, Res.string.pref_skiko_vsync_summary, requiresWindowRecreation = true, supportedOnPlatform = scPrefPlatformSupport.desktopOnly)
    val SDK_SQLITE_MAX_POOL_SIZE = ScIntPref("SDK_SQLITE_MAX_POOL_SIZE", 8, Res.string.pref_sdk_sqlite_max_pool_size_title, Res.string.pref_sdk_sqlite_max_pool_size_summary, minValue = 2, maxValue = 64)

    val devPrefs =
        ScPrefScreen("DEVELOPER", Res.string.pref_category_developer_options, null, prefs = listOf(
            DEV_QUICK_OPTIONS,
            SHOW_DEV_INFOS,
            VIEW_HIDDEN_EVENTS,
            AUTOMATIC_BACK_PAGINATION,
            THREADED_UNREAD_COUNTS,
            ERROR_SEND_ON_UNVERIFIED_DEVICE,
            ALWAYS_SHOW_SDK_UNREAD_LINE,
            FORCE_OPEN_AT_UNREAD,
            RENDER_AVATAR_STATES,
            FRAME_DROP_SPINNER,
            LONGPRESS_CLOSE_TO_UNREAD,
            ALLOW_EMPTY_MESSAGE_SEND,
            ALLOW_LIVE_TIMELINE_MERGE,
            DEBUG_NOTIFICATIONS,
            SHOW_ADVANCED_ROOM_CREATION_PARAMETERS,
        ))

    val rootPrefsAllPlatforms = ScPrefScreen("ROOT", Res.string.hint_settings, null, listOf<AbstractScPref>(
        ScPrefScreen("GENERAL", Res.string.pref_category_general, Res.string.pref_category_general_summary, listOf(
            LOCALE,
            CLOSE_TO_TRAY,
            ScPrefCategory("UI_SCALE", Res.string.pref_category_scale, null, listOf(
                RENDER_SCALE,
                FONT_SCALE,
            )),
            ScPrefCategory("GENERAL_APPEARANCE", Res.string.pref_category_general_appearance, null, listOf(
                THEME_FOLLOW_SYSTEM,
                THEME_DARK,
                BLACK_THEME,
                HIDE_WINDOW_DECORATION,
                ANIMATE_AVATARS,
                ScPrefCategory("THEME_LIGHT", Res.string.pref_category_theme_light, null, listOf(
                    BACKGROUND_ALPHA_LIGHT,
                )),
                ScPrefCategory("THEME_DARK", Res.string.pref_category_theme_dark, null, listOf(
                    BACKGROUND_ALPHA_DARK,
                )),
            )),
            ScPrefCategory("MODERATION_SAFETY", Res.string.pref_category_moderation_safety, null, listOf(
                HIDE_INVITE_AVATARS,
                HIDE_MEDIA,
            )),
            ScPrefCategory("KEYBOARD_CONTROL", Res.string.pref_category_keyboard_control, null, listOf(
                MINIMAL_MODE,
                AUTO_HIDE_COMPOSER,
                FOCUS_FOLLOWS_MOUSE,
                ALWAYS_SHOW_KEYBOARD_FOCUS,
            )),
        )),
        ScPrefScreen("NOTIFICATIONS", Res.string.pref_category_notifications, Res.string.pref_category_notifications_summary, listOf(
            DESKTOP_NOTIFICATIONS,
            PUSH_NOTIFICATIONS,
            FORCE_FCM_DISTRIBUTOR,
            NOTIFICATION_ONLY_ALERT_ONCE,
            PUSH_HISTORY,
            ScPrefCategory("NOTIFICATION_ACTIONS", Res.string.pref_category_notification_actions, null, listOf(
                NOTIFICATION_ACTION_PRIMARY,
                NOTIFICATION_ACTION_SECONDARY,
            )),
            PUSH_REGISTRATIONS_LIST,
        ), supportedOnPlatform = scPrefPlatformSupport.notifications),
        ScPrefScreen("INBOX", Res.string.pref_category_inbox, Res.string.pref_category_inbox_summary, listOf(
            HIDE_ACCOUNT_SELECTOR,
            SPACE_NAVIGATION,
            CANONICAL_PARENT_SPACE_AVATAR_FALLBACK,
            ScPrefCategory("INBOX_SORT", Res.string.pref_category_chat_sorting, null, listOf(
                SORT_BY_UNREAD,
                SORT_WITH_SILENT_UNREAD,
                PIN_INVITES,
                PIN_FAVORITES,
                BURY_LOW_PRIORITY,
            )),
            ScPrefCategory("INBOX_UNREADS", Res.string.pref_category_unread_counts, null, listOf(
                RENDER_SILENT_UNREAD,
                INDICATE_UNREAD_COUNT_UNDERESTIMATES,
                DUAL_MENTION_UNREAD_COUNTS,
            )),
        )),
        ScPrefScreen("CONVERSATION", Res.string.pref_category_conversation, Res.string.pref_category_conversation_summary, listOf(
            OPEN_AT_UNREAD,
            SEND_JUMPS_TO_BOTTOM,
            THREAD_REPLIES_IN_MAIN_TIMELINE,
            FLOATING_DATE,
            ScPrefCategory("MESSAGE_ACTIONS", Res.string.pref_category_message_actions, null, listOf(
                MESSAGE_SWIPE_ACTION_LEFT,
                MESSAGE_SWIPE_ACTION_RIGHT,
            )),
            ScPrefCategory("READ_TRACKING", Res.string.pref_category_read_tracking, null, listOf(
                AUTO_MARK_AS_READ_TRIGGER,
                AUTO_MARK_AS_READ_READ_RECEIPT_TYPE,
                ONLY_MARK_READ_WHEN_FULLY_READ,
                MARK_FULLY_READ_ON_MESSAGE_SEND,
            )),
            ScPrefCategory("TIMELINE_EVENT_VISIBILITY", Res.string.pref_category_timeline_event_visibility, null, listOf(
                VIEW_REDACTIONS,
                VIEW_MEMBERSHIP_EVENTS_IN_PUBLIC_ROOMS,
            )),
            ScPrefCategory("COMPOSER", Res.string.pref_category_composer, null, listOf(
                PREFERRED_MESSAGE_FORMAT,
                FORMATTED_COMPOSER_PREVIEW,
                COMPOSER_MAX_LINES,
                COMPOSER_MAX_LINES_UNFOCUSED,
            )),
            ScPrefCategory("TYPING_INDICATORS", Res.string.pref_category_typing_notices, null, listOf(
                SEND_TYPING_NOTICE,
                DISABLE_SEND_TYPING_NOTICE_IN_PUBLIC_ROOMS,
            )),
            ScPrefCategory("URL_PREVIEWS", Res.string.pref_url_previews_title, null, listOf(
                URL_PREVIEWS,
                URL_PREVIEWS_IN_E2EE_ROOMS,
                URL_PREVIEWS_REQUIRE_EXPLICIT_LINKS,
            )),
            ScPrefCategory("MESSAGE_AUTHENTICITY", Res.string.pref_category_message_authenticity_warnings, null, listOf(
                HIDE_AUTHENTICITY_NOT_GUARANTEED,
                HIDE_MESSAGE_AUTHENTICITY_WARNINGS_IN_BRIDGED_CHATS,
            )),
            ScPrefCategory("MESSAGE_APPEARANCE", Res.string.pref_category_message_appearance, null, listOf(
                SENDER_NAME_COLORS,
                MESSAGE_FONT_SIZE,
                MESSAGE_MAX_WIDTH,
                MESSAGE_OTHER_SIDE_MARGIN,
                MESSAGE_AVATAR_SIZE,
            )),
        )),
        ScPrefScreen("SPACES", Res.string.pref_category_spaces, Res.string.pref_category_spaces_summary, listOf(
            SPACE_UNREAD_COUNTS,
            COMPACT_ROOT_SPACES,
            HIDE_PARENT_SPACES,
            ScPrefCategory("PSEUDO_SPACES", Res.string.pref_pseudo_spaces_title, Res.string.pref_pseudo_spaces_summary, listOf(
                PSEUDO_SPACE_ALL_ROOMS,
                PSEUDO_SPACE_FAVORITES,
                PSEUDO_SPACE_DMS,
                PSEUDO_SPACE_GROUPS,
                PSEUDO_SPACE_SPACELESS_GROUPS,
                PSEUDO_SPACE_SPACELESS,
                PSEUDO_SPACE_NOTIFICATIONS,
                PSEUDO_SPACE_UNREAD,
                PSEUDO_SPACE_INVITES,
                PSEUDO_SPACE_JOINED,
                PSEUDO_SPACE_ACCOUNTS,
            )),
            ScPrefCategory("PSEUDO_SPACE_BEHAVIOR", Res.string.pref_category_general_behaviour, null, listOf(
                PSEUDO_SPACE_HIDE_EMPTY_UNREAD,
            )),
        ), dependencies = SPACE_NAVIGATION.asDependencies()),
        ScPrefScreen("SPLIT", Res.string.pref_category_split_screen, Res.string.pref_category_split_screen_summary, listOf(
            PREFER_DUAL_PANE_INBOX,
            PREFER_CONVERSATION_DETAILS_SPLIT,
            ALLOW_THREADS_IN_DETAILS_PANE,
            HIDE_EMPTY_INBOX_PANE,
            HIDE_EMPTY_CONVERSATION_DETAILS_PANE,
            ScPrefCategory("SPLIT_LIMITS", Res.string.pref_category_split_limits, null, listOf(
                INBOX_CONVERSATION_SPLIT_MIN_WIDTH,
                CONVERSATION_DETAILS_SPLIT_MIN_WIDTH,
            )),
            ScPrefCategory("SPLIT_WEIGHTS", Res.string.pref_category_layout_weights, null, listOf(
                LAYOUT_WEIGHT_INBOX,
                LAYOUT_WEIGHT_CONVERSATION,
                LAYOUT_WEIGHT_ROOM_DETAILS,
                LAYOUT_WEIGHT_SETTINGS,
                LAYOUT_WEIGHT_SETTINGS_ROOT,
            )),
        )),
        ScPrefScreen("DIMENSIONS", Res.string.pref_category_dimensions, Res.string.pref_category_dimensions_summary, listOf(
            INITIAL_WINDOW_WIDTH,
            INITIAL_WINDOW_HEIGHT,
            MAX_WIDTH_INBOX,
            MAX_WIDTH_CONVERSATION,
            MAX_WIDTH_ROOM_DETAILS,
            MAX_WIDTH_SETTINGS,
        )),
        ScPrefScreen("SYSTEM_BEHAVIOR", Res.string.pref_category_advanced_configuration, Res.string.pref_category_advanced_configuration_summary, listOf(
            SKIKO_VSYNC,
            SDK_SQLITE_MAX_POOL_SIZE,
        )),
        devPrefs,
    ))

    val storeOnlyPrefs = persistentListOf(
        PSEUDO_SPACE_ORDER_ALL_ROOMS,
        PSEUDO_SPACE_ORDER_FAVORITES,
        PSEUDO_SPACE_ORDER_DMS,
        PSEUDO_SPACE_ORDER_GROUPS,
        PSEUDO_SPACE_ORDER_SPACELESS_GROUPS,
        PSEUDO_SPACE_ORDER_SPACELESS,
        PSEUDO_SPACE_ORDER_NOTIFICATIONS,
        PSEUDO_SPACE_ORDER_UNREAD,
        PSEUDO_SPACE_ORDER_INVITES,
        PSEUDO_SPACE_ORDER_JOINED,
        PSEUDO_SPACE_ORDER_ACCOUNTS,
    )

    // filteredBy is suspend to allow filters with suspend functions, but we don't actually have that here
    val rootPrefs = runBlocking {
        rootPrefsAllPlatforms.filteredBy(
            ScPrefFilter(
                predicate = { it.supportedOnPlatform },
                viewOnlyPredicate = { it.supportedOnPlatform },
            )
        )
    }

    val validSettingKeys = (rootPrefs.prefs.collectScPrefs() + storeOnlyPrefs).map { it.sKey }.toSet()
    val validCategoryKeys = buildList {
        rootPrefs.forEachPreferenceOrContainer {
            (it as? ScPrefContainer)?.sKey?.let { key ->
                add(key)
            }
        }
    }.toSet()
}
