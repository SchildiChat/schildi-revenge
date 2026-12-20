package chat.schildi.revenge.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.revenge.Destination
import chat.schildi.revenge.MainActivity
import chat.schildi.revenge.RevengeAppGraph
import chat.schildi.revenge.RevengeApplication
import chat.schildi.revenge.actions.AppMessage
import chat.schildi.revenge.actions.fileProviderAuthority
import chat.schildi.revenge.compose.R
import chat.schildi.revenge.media.MediaDownloadRepo
import chat.schildi.revenge.model.ScopedRawRoomId
import chat.schildi.revenge.plaintext.AttachmentFormatMode
import chat.schildi.revenge.plaintext.NotificationEventTextFormat
import chat.schildi.revenge.preferences.RevengePrefs
import chat.schildi.revenge.serializedToString
import chat.schildi.revenge.util.MimeUtil
import chat.schildi.revenge.util.tryOrNull
import co.touchlab.kermit.Logger
import coil3.BitmapImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import io.element.android.libraries.androidutils.hash.hash
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.notification.NotificationContent
import io.element.android.libraries.matrix.api.notification.NotificationData
import io.element.android.libraries.matrix.api.room.CreateTimelineParams
import io.element.android.libraries.matrix.api.room.RoomNotificationMode
import io.element.android.libraries.matrix.api.room.join.JoinRule
import io.element.android.libraries.matrix.api.timeline.item.event.ImageLikeMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.MessageTypeWithAttachment
import io.element.android.libraries.matrix.api.timeline.item.event.VideoMessageType
import io.element.android.libraries.matrix.ui.media.animated.allowAnimatedImageDecoding
import io.element.android.libraries.matrixmedia.api.MediaRequestData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_mark_as_fully_read_short
import shire.res.generated.resources.action_mark_as_read
import shire.res.generated.resources.action_mark_as_read_short
import shire.res.generated.resources.action_mark_as_read_short_variant_fully_read
import shire.res.generated.resources.action_mark_as_read_short_variant_private
import shire.res.generated.resources.action_mark_as_read_short_variant_public
import shire.res.generated.resources.action_none
import shire.res.generated.resources.notification_channel_app_notices
import shire.res.generated.resources.notification_channel_group_chat_messages
import shire.res.generated.resources.notification_channel_group_noisy_messages
import shire.res.generated.resources.notification_noisy
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTimedValue

// Category matching the <share-target> declaration in res/xml/shortcuts.xml
internal const val DIRECT_SHARE_TARGET_CATEGORY = "chat.schildi.revenge.category.DIRECT_SHARE"

object AndroidNotifier {

    private const val CHAT_MESSAGES_CHANNEL_ID_PREFIX = "session_"
    private const val CHAT_MESSAGES_NOISY_CHANNEL_ID_PREFIX = "noisy_v1_"
    private const val CHAT_MESSAGES_CHANNEL_ID_GROUP = "chat_messages"
    private const val CHAT_MESSAGES_NOISY_CHANNEL_ID_GROUP = "noisy_messages"
    private const val APP_NOTICES_CHANNEL_ID = "app_notices"
    private const val CONVERSATION_SHORTCUT_PREFIX = "room_"
    private const val MEDIA_TIMEOUT = 10_000L
    private const val LARGE_ICON_SIZE = 256

    internal const val EXTRA_SESSION_ID = "session_id"
    internal const val EXTRA_ROOM_ID = "room_id"
    internal const val EXTRA_EVENT_ID = "event_id"
    internal const val EXTRA_ACTION = "action"
    private const val EXTRA_EVENT_IDS = "event_ids"

    private val log = Logger.withTag("AndroidNotifier")

    // Same as UiState, but we want the notification path to not rely on UiState to save resources
    val knownSessionIds: Flow<List<SessionId>> = RevengeAppGraph.sessionStore.sessionsFlow().map {
        it.map { SessionId(it.userId) }
    }.distinctUntilChanged()

    fun messageChannelId(sessionId: SessionId) = CHAT_MESSAGES_CHANNEL_ID_PREFIX + sessionId.value
    fun noisyMessageChannelId(sessionId: SessionId) = CHAT_MESSAGES_NOISY_CHANNEL_ID_PREFIX + sessionId.value
    fun channelIdsForSession(sessionId: SessionId) = listOf(messageChannelId(sessionId), noisyMessageChannelId(sessionId))

    suspend fun notify(
        id: NotificationId,
        title: String,
        message: String,
        largeImage: MediaSource?,
        context: Context = RevengeApplication.instance,
    ) {
        val notificationManager = NotificationManagerCompat.from(context)
        if (!context.canPostNotifications() || !notificationManager.areNotificationsEnabled()) return

        val notificationId = id.androidNotificationId()
        val largeIcon = largeImage?.let { loadMediaBitmap(id.sessionId, it) }

        val channelId = when (id) {
            is NotificationId.VerificationRequest -> {
                // While we don't have push for these, and don't auto-dismiss either,
                // no huge benefit in showing these
                return
            }
            is NotificationId.Event -> messageChannelId(id.sessionId)
            // is NotificationId.Room -> // What is this for without event ID?
            else -> APP_NOTICES_CHANNEL_ID
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setContentIntent(id.createPendingIntent(context, notificationId))
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(largeIcon)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .build()

        try {
            notificationManager.notify(notificationId, notification)
        } catch (failure: SecurityException) {
            log.w("Notification permission was revoked before the notification could be posted", failure)
        }
    }

    private suspend fun shouldHideMedia(data: NotificationData): Boolean {
        val rawValue = RevengePrefs.getSetting(ScPrefs.HIDE_MEDIA)
        return when (tryOrNull { ScPrefs.HideMediaMode.valueOf(rawValue) }) {
            null,
            ScPrefs.HideMediaMode.NEVER -> false
            ScPrefs.HideMediaMode.PUBLIC -> data.roomJoinRule == JoinRule.Public
            ScPrefs.HideMediaMode.ALWAYS -> true
        }
    }

    suspend fun notifyMessage(
        id: NotificationId.Event,
        data: NotificationData,
        context: Context = RevengeApplication.instance,
    ) {
        val notificationManager = NotificationManagerCompat.from(context)
        if (!context.canPostNotifications() || !notificationManager.areNotificationsEnabled()) return

        val notificationId = id.androidNotificationId()

        val existingNotification = runCatching {
            notificationManager.activeNotifications
                .firstOrNull { it.id == notificationId }
                ?.notification
        }.onFailure {
            log.w("Failed to inspect active notifications", it)
        }.getOrNull()

        val showAvatar = data.content !is NotificationContent.Invite || !RevengePrefs.getSetting(ScPrefs.HIDE_INVITE_AVATARS)
        val roomAvatar = data.roomAvatarUrl?.takeIf { showAvatar }?.let { loadMediaBitmap(id.sessionId, MediaSource(it)) }
        val senderAvatar = data.senderAvatarUrl?.takeIf { showAvatar }?.let { loadMediaBitmap(id.sessionId, MediaSource(it)) }

        // TODO look up
        val ownUser = Person.Builder()
            .setKey(id.sessionId.value)
            .setName(id.sessionId.value)
            .build()

        val senderName = data.getDisambiguatedDisplayName(data.senderId)
        val sender = Person.Builder()
            .setKey(data.senderId.value)
            .setName(senderName)
            .setIcon(senderAvatar?.let(IconCompat::createWithBitmap))
            .build()

        val messagingStyle = existingNotification?.let {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it)
        } ?: NotificationCompat.MessagingStyle(ownUser)
        messagingStyle
            .setConversationTitle(data.roomDisplayName)
            .setGroupConversation(!data.isDirect)

        val plainMessageText = NotificationEventTextFormat.notificationToText(
            data,
            attachmentMode = AttachmentFormatMode.Auto,
            prefixSenderInGroupChats = true,
        )

        suspend fun textMessage(
            attachmentMode: AttachmentFormatMode = AttachmentFormatMode.Auto
        ): NotificationCompat.MessagingStyle.Message {
            val text = NotificationEventTextFormat.notificationToText(
                data,
                attachmentMode = attachmentMode,
                prefixSenderInGroupChats = false,
            )
            return NotificationCompat.MessagingStyle.Message(text, data.timestamp, sender)
        }

        when (val content = data.content) {
            is NotificationContent.MessageLike.RoomMessage -> {
                when (val messageType = content.messageType) {
                    is ImageLikeMessageType -> {
                        // Thumbnail
                        val messageMedia = if (shouldHideMedia(data))
                            null
                        else
                            messageType.info?.thumbnailSource?.let { thumbnailSource ->
                                loadNotificationMediaUri(
                                    context,
                                    data,
                                    thumbnailSource,
                                    messageType.info?.thumbnailInfo?.mimetype,
                                    messageType.filename,
                                )
                            } ?: loadNotificationMediaUri(
                                context,
                                data,
                                messageType.source,
                                messageType.info?.mimetype,
                                messageType.filename,
                            )

                        // Media message
                        messagingStyle.addMessage(
                            textMessage(AttachmentFormatMode.FilenameOrFallback).apply {
                                messageMedia?.let { (uri, mimeType) ->
                                    setData(mimeType, uri)
                                }
                            }
                        )

                        // Caption message needs to be separate to be rendered
                        if (!messageType.caption.isNullOrBlank()) {
                            messagingStyle.addMessage(textMessage(AttachmentFormatMode.Caption))
                        }
                    }
                    is VideoMessageType -> {
                        // Thumbnail
                        val messageMedia = if (shouldHideMedia(data))
                            null
                        else
                            messageType.info?.thumbnailSource?.let { thumbnailSource ->
                                loadNotificationMediaUri(
                                    context,
                                    data,
                                    thumbnailSource,
                                    messageType.info?.thumbnailInfo?.mimetype,
                                    messageType.filename,
                                )
                            }

                        // Media message
                        messagingStyle.addMessage(
                            textMessage(AttachmentFormatMode.FilenameOrFallback).apply {
                                messageMedia?.let { (uri, mimeType) ->
                                    setData(mimeType, uri)
                                }
                            }
                        )

                        // Caption message needs to be separate to be rendered
                        if (!messageType.caption.isNullOrBlank()) {
                            messagingStyle.addMessage(textMessage(AttachmentFormatMode.Caption))
                        }
                    }
                    is MessageTypeWithAttachment -> {
                        // To make it clear this is an attachment, render both caption (if exists) and filename/fallback
                        if (messageType.caption.isNullOrBlank()) {
                            messagingStyle.addMessage(textMessage())
                        } else {
                            messagingStyle.addMessage(textMessage(AttachmentFormatMode.FilenameOrFallback))
                            messagingStyle.addMessage(textMessage(AttachmentFormatMode.Caption))
                        }
                    }
                    else -> messagingStyle.addMessage(textMessage())
                }
            }
            else -> messagingStyle.addMessage(textMessage())
        }

        // Track one event ID per added message, so we can look up by index.
        // Note that one event may cause multiple notifications to be added (e.g. for attachment captions).
        val previousMessageCount = messagingStyle.messages.size
        val previousEventIds =
            existingNotification?.extras?.getStringArrayList(EXTRA_EVENT_IDS)?.toList()
                ?: emptyList()
        val eventIds = if (previousEventIds.size == previousMessageCount) {
            previousEventIds +
                    List(messagingStyle.messages.size - previousMessageCount) { data.eventId.value }
        } else {
            log.e { "Existing notification for $id has $previousMessageCount messages but tracks $previousEventIds event IDs" }
            previousEventIds + data.eventId.value
        }

        val shortcut = createConversationShortcut(
            sessionId = id.sessionId,
            roomId = id.roomId,
            label = data.roomDisplayName ?: senderName.takeIf { data.isDirect },
            icon = roomAvatar ?: senderAvatar?.takeIf { data.isDirect },
            person = sender.takeIf { data.isDirect },
            context = context,
        )
        shortcut?.let {
            runCatching {
                ShortcutManagerCompat.pushDynamicShortcut(context, it)
            }.onSuccess { published ->
                if (!published) {
                    log.w { "Conversation shortcut ${it.id} was rejected" }
                }
            }.onFailure { failure ->
                log.w("Failed to publish conversation shortcut ${it.id}", failure)
            }
        }

        val channelId = if (data.isNoisy) {
            noisyMessageChannelId(id.sessionId)
        } else {
            messageChannelId(id.sessionId)
        }
        val builder = existingNotification?.let {
            NotificationCompat.Builder(context, it)
        } ?: run {
            val roomNotificationMode = RevengeAppGraph.sessionCache.getOrRestore(id.sessionId).getOrNull()
                ?.notificationSettingsService
                ?.getRoomNotificationSettings(id.roomId, data.isEncrypted, data.isDm)
                ?.getOrNull()?.mode
            // Opening at live timeline is cheaper than constructing a focused timeline for a push event,
            // in particular if we never synced it (which is likely for a real push).
            // Both live timeline and open-at-unread timelines are expected to work better accordingly,
            // unless we have a mentions-only room and care about jumping to the mention specifically.
            val intent = if (roomNotificationMode == RoomNotificationMode.MENTIONS_AND_KEYWORDS_ONLY) {
                id.createPendingIntent(context, notificationId)
            } else {
                NotificationId.Room(id.sessionId, id.roomId).createPendingIntent(context, notificationId)
            }
            NotificationCompat.Builder(context, channelId)
                .setContentIntent(intent)
        }

        val notification = builder
            .clearActions()
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(data.roomDisplayName)
            .setContentText(plainMessageText)
            .setTicker(plainMessageText)
            .setStyle(messagingStyle)
            .setNumber(messagingStyle.messages.size)
            .setLargeIcon(roomAvatar ?: senderAvatar)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setWhen(minOf(data.timestamp, System.currentTimeMillis()))
            .setOnlyAlertOnce(RevengePrefs.getSetting(ScPrefs.NOTIFICATION_ONLY_ALERT_ONCE))
            .setChannelId(channelId)
            .apply {
                addExtras(
                    Bundle().apply {
                        putString(EXTRA_SESSION_ID, id.sessionId.value)
                        putString(EXTRA_ROOM_ID, id.roomId.value)
                        putStringArrayList(EXTRA_EVENT_IDS, ArrayList(eventIds))
                    }
                )
                shortcut?.let { setShortcutId(it.id) }
                messageNotificationActions(context, id, eventIds.last(), notificationId).forEach { addAction(it) }
            }
            .build()

        try {
            notificationManager.notify(notificationId, notification)
        } catch (failure: SecurityException) {
            log.w("Notification permission was revoked before the notification could be posted", failure)
        }
    }

    private fun parseNotificationAction(rawValue: String): ScPrefs.NotificationAction? =
        tryOrNull { ScPrefs.NotificationAction.valueOf(rawValue) }.also { parsed ->
            if (parsed == null) log.e("Invalid notification action: $rawValue")
        }

    private suspend fun ScPrefs.NotificationAction.notificationActionLabel(
        disambiguateMarkAsRead: Boolean,
        disambiguateMarkAsReadReceipt: Boolean,
        disambiguateMarkAsFullyRead: Boolean,
    ): String {
        val labelRes = when (this) {
            ScPrefs.NotificationAction.NONE -> Res.string.action_none
            ScPrefs.NotificationAction.MARK_READ -> if (disambiguateMarkAsRead) {
                return disambiguatedMarkAsRead(private = false.takeIf { disambiguateMarkAsReadReceipt }, fullyRead = false)
            } else {
                Res.string.action_mark_as_read
            }
            ScPrefs.NotificationAction.MARK_READ_PRIVATE -> if (disambiguateMarkAsRead) {
                return disambiguatedMarkAsRead(private = true.takeIf { disambiguateMarkAsReadReceipt }, fullyRead = false)
            } else {
                Res.string.action_mark_as_read
            }
            ScPrefs.NotificationAction.MARK_READ_FULLY_READ -> if (disambiguateMarkAsRead) {
                return disambiguatedMarkAsRead(private = false.takeIf { disambiguateMarkAsReadReceipt }, fullyRead = disambiguateMarkAsFullyRead)
            } else {
                Res.string.action_mark_as_read
            }
            ScPrefs.NotificationAction.MARK_READ_PRIVATE_FULLY_READ -> if (disambiguateMarkAsRead) {
                return disambiguatedMarkAsRead(private = true.takeIf { disambiguateMarkAsReadReceipt }, fullyRead = disambiguateMarkAsFullyRead)
            } else {
                Res.string.action_mark_as_read
            }
        }
        return getString(labelRes)
    }

    private suspend fun disambiguatedMarkAsRead(
        private: Boolean?,
        fullyRead: Boolean,
    ): String {
        if (private == null) {
            return if (fullyRead) {
                getString(Res.string.action_mark_as_fully_read_short)
            } else {
                getString(Res.string.action_mark_as_read)
            }
        }
        return buildString {
            append(getString(Res.string.action_mark_as_read_short))
            append(" (")
            if (private) {
                append(getString(Res.string.action_mark_as_read_short_variant_private))
            } else {
                append(getString(Res.string.action_mark_as_read_short_variant_public))
            }
            if (fullyRead) {
                append(" + ")
                append(getString(Res.string.action_mark_as_read_short_variant_fully_read))
            }
            append(")")
        }
    }

    private suspend fun messageNotificationActions(
        context: Context,
        id: NotificationId.Event,
        latestEventId: String,
        notificationId: Int,
    ): List<NotificationCompat.Action> {
        val primary = parseNotificationAction(RevengePrefs.getSetting(ScPrefs.NOTIFICATION_ACTION_PRIMARY))
            .takeIf { it != ScPrefs.NotificationAction.NONE }
        val secondary = parseNotificationAction(RevengePrefs.getSetting(ScPrefs.NOTIFICATION_ACTION_SECONDARY))
            .takeIf { it != ScPrefs.NotificationAction.NONE }
        val actions = listOfNotNull(primary, secondary)
        if (actions.isEmpty()) return emptyList()
        val markAsReadActions = actions.filter { it in ScPrefs.NotificationAction.MARK_AS_READ_ACTIONS }
        val disambiguateMarkAsRead = markAsReadActions.size > 1
        val disambiguateMarkAsFullyRead = disambiguateMarkAsRead &&
                markAsReadActions.map { it in ScPrefs.NotificationAction.SETS_FULLY_READ_MARKER }.distinct().size > 1
        val disambiguateMarkAsReadReceipt = disambiguateMarkAsRead &&
                markAsReadActions.map { it in ScPrefs.NotificationAction.SETS_PRIVATE_RECEIPT }.distinct().size > 1
        return actions.map { action ->
            val label = action.notificationActionLabel(disambiguateMarkAsRead, disambiguateMarkAsReadReceipt, disambiguateMarkAsFullyRead)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId * ScPrefs.NotificationAction.entries.size + action.ordinal,
                Intent(context, NotificationActionReceiver::class.java).apply {
                    putExtra(EXTRA_SESSION_ID, id.sessionId.value)
                    putExtra(EXTRA_ROOM_ID, id.roomId.value)
                    putExtra(EXTRA_EVENT_ID, latestEventId)
                    putExtra(EXTRA_ACTION, action.name)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            NotificationCompat.Action.Builder(
                null,
                label,
                pendingIntent,
            ).build()
        }
    }

    suspend fun notifyAppMessage(
        id: NotificationId.AppMessage,
        data: AppMessage,
        transient: Boolean,
    ) {
        if (transient) {
            Toast.makeText(RevengeApplication.instance, data.message.renderSuspend(), Toast.LENGTH_LONG).show()
        } else {
            notify(
                id,
                title = (data.notificationTitle ?: data.message).renderSuspend(),
                message = data.message.renderSuspend(),
                largeImage = null,
            )
        }
    }

    fun activeNotificationRooms(): List<ScopedRawRoomId> {
        val notificationManager = NotificationManagerCompat.from(RevengeApplication.instance)
        return runCatching {
            notificationManager.activeNotifications.mapNotNull { active ->
                val extras = active.notification.extras
                val sessionId = extras.getString(EXTRA_SESSION_ID)
                val roomId = extras.getString(EXTRA_ROOM_ID)
                if (sessionId != null && roomId != null) ScopedRawRoomId(sessionId, roomId) else null
            }
        }.onFailure { failure ->
            log.w("Failed to inspect active notifications", failure)
        }.getOrDefault(emptyList())
    }

    fun maybeAutoDismiss(sessionId: String, roomId: String, latestRead: List<String>): Boolean {
        val notificationManager = NotificationManagerCompat.from(RevengeApplication.instance)
        val notificationId = NotificationId.Room(SessionId(sessionId), RoomId(roomId)).androidNotificationId()
        val active = runCatching {
            notificationManager.activeNotifications.firstOrNull { it.id == notificationId }
        }.onFailure { failure ->
            log.w("Failed to inspect active notifications", failure)
        }.getOrNull() ?: return false
        val latestPosted =
            active.notification.extras.getStringArrayList(EXTRA_EVENT_IDS)?.lastOrNull() ?: return false
        log.d { "Comparing posted notification for $sessionId, $roomId, $latestPosted against [${latestRead.joinToString()}]" }
        if (latestPosted in latestRead) {
            runCatching { notificationManager.cancel(notificationId) }
                .onFailure { failure ->
                    log.w("Failed to cancel auto-dismissed notification for $sessionId/$roomId", failure)
                }
            return true
        }
        return false
    }

    fun dismiss(sessionId: String, roomId: String): Boolean {
        val notificationManager = NotificationManagerCompat.from(RevengeApplication.instance)
        val notificationId = NotificationId.Room(SessionId(sessionId), RoomId(roomId)).androidNotificationId()
        runCatching {
            notificationManager.activeNotifications.firstOrNull { it.id == notificationId }
        }.onFailure { failure ->
            log.w("Failed to inspect active notifications", failure)
        }.getOrNull() ?: return false
        runCatching { notificationManager.cancel(notificationId) }
            .onFailure { failure ->
                log.w("Failed to cancel auto-dismissed notification for $sessionId/$roomId", failure)
            }
        return true
    }

    fun redactMessage(
        sessionId: String,
        roomId: String,
        eventId: String,
        context: Context = RevengeApplication.instance,
    ): Boolean {
        val notificationManager = NotificationManagerCompat.from(context)
        if (!context.canPostNotifications() || !notificationManager.areNotificationsEnabled()) return false

        val notificationId = NotificationId.Room(SessionId(sessionId), RoomId(roomId)).androidNotificationId()
        val active = runCatching {
            notificationManager.activeNotifications.firstOrNull { it.id == notificationId }
        }.onFailure { failure ->
            log.w("Failed to inspect active notifications", failure)
        }.getOrNull() ?: return false
        val extras = active.notification.extras

        val messagingStyle = active.notification?.let {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it)
        } ?: return false
        val eventIds = extras.getStringArrayList(EXTRA_EVENT_IDS)
        if (eventIds == null || eventIds.size != messagingStyle.messages.size) {
            log.e { "Existing notification for $notificationId has ${messagingStyle.messages.size} messages but tracks ${eventIds?.size} event IDs" }
            return false
        }
        if (eventIds.none { it == eventId }) {
            return false
        }
        if (eventIds.all { it == eventId }) {
            log.d("Dismissing notification for $sessionId, $roomId, size=${eventIds.size}")
            runCatching { notificationManager.cancel(notificationId) }
                .onFailure { failure ->
                    log.w("Failed to cancel dismissed notification for $sessionId/$roomId", failure)
                }
            return true
        }
        // MessagingStyle has no remove-message API, so rebuild it without the removed messages
        val newStyle = NotificationCompat.MessagingStyle(messagingStyle.user)
            .setConversationTitle(messagingStyle.conversationTitle)
            .setGroupConversation(messagingStyle.isGroupConversation())
        messagingStyle.messages.forEachIndexed { index, message ->
            if (eventIds[index] == eventId) return@forEachIndexed
            val newMessage = NotificationCompat.MessagingStyle.Message(
                message.text,
                message.timestamp,
                message.person,
            )
            message.dataMimeType?.let { mime -> message.dataUri?.let { uri -> newMessage.setData(mime, uri) } }
            newStyle.addMessage(newMessage)
        }
        val remainingIds = ArrayList(eventIds.filter { it != eventId })
        val notification = NotificationCompat.Builder(context, active.notification)
            .setStyle(newStyle)
            .setOnlyAlertOnce(true)
            .setNumber(newStyle.messages.size)
            .setContentText(newStyle.messages.last().text)
            .apply {
                addExtras(
                    Bundle().apply {
                        putString(EXTRA_SESSION_ID, sessionId)
                        putString(EXTRA_ROOM_ID, roomId)
                        putStringArrayList(EXTRA_EVENT_IDS, remainingIds)
                    }
                )
            }
            .build()
        return try {
            notificationManager.notify(notificationId, notification)
            true
        } catch (failure: SecurityException) {
            log.w("Failed to repost dismissed notification for $sessionId/$roomId", failure)
            false
        }
    }

    private fun NotificationId.conversationDestination() = when (this) {
        is NotificationId.Event -> Destination.Conversation(
            sessionId,
            roomId,
            CreateTimelineParams.Focused(eventId),
        )
        is NotificationId.Room -> Destination.Conversation(sessionId, roomId)
        is NotificationId.AppMessage,
        NotificationId.DebugMessage,
        is NotificationId.VerificationRequest -> null
    }

    private fun NotificationId.androidNotificationId(): Int = when (this) {
        is NotificationId.Event -> NotificationId.Room(sessionId, roomId).hashCode()
        else -> hashCode()
    }

    private fun NotificationId.createIntent(context: Context): Intent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        conversationDestination()?.let { destination ->
            intent.putExtra(MainActivity.EXTRA_DESTINATION, destination.serializedToString())
        }
        return intent
    }

    private fun NotificationId.createPendingIntent(context: Context, notificationId: Int): PendingIntent? {
        val intent = createIntent(context) ?: return null
        return PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private suspend fun loadNotificationMediaUri(
        context: Context,
        data: NotificationData,
        source: MediaSource,
        mimeType: String?,
        filename: String?,
    ): Pair<Uri, String?>? {
        return withTimeoutOrNull(MEDIA_TIMEOUT.milliseconds) {
            val mediaLoader = RevengeAppGraph.sessionCache.getOrRestore(data.sessionId).getOrNull()
                ?.matrixMediaLoader
                ?: return@withTimeoutOrNull null
            val file = MediaDownloadRepo.requestAttachmentDownload(
                sessionId = data.sessionId,
                roomId = data.roomId,
                sourceTimestamp = data.timestamp,
                mediaSource = source,
                mimeType = mimeType,
                filename = filename,
                mediaLoader = mediaLoader,
            ).onFailure { failure ->
                log.w("Failed to load media for notification ${data.eventId}", failure)
            }.getOrNull() ?: return@withTimeoutOrNull null
            val mimeType = mimeType?.takeIf { it.startsWith("image/") }
                ?: MimeUtil.detectMimeType(file).takeIf { it.startsWith("image/") }
                ?: return@withTimeoutOrNull null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !ImageDecoder.isMimeTypeSupported(mimeType)) {
                log.d { "Notification media MIME type $mimeType is not supported" }
                return@withTimeoutOrNull null
            }
            val uri = runCatching {
                FileProvider.getUriForFile(context, context.fileProviderAuthority, file)
            }.onFailure { failure ->
                log.w("Failed to expose media for notification ${data.eventId}", failure)
            }.getOrNull() ?: return@withTimeoutOrNull null
            Pair(uri, mimeType)
        }
    }

    private suspend fun createConversationShortcut(
        sessionId: SessionId,
        roomId: RoomId,
        label: String?,
        icon: Bitmap?,
        person: Person?,
        context: Context,
    ): ShortcutInfoCompat? {
        val intent = NotificationId.Room(sessionId, roomId).createIntent(context) ?: return null
        val safeLabel = label?.takeIf(String::isNotBlank) ?: roomId.value
        return ShortcutInfoCompat.Builder(context, conversationShortcutId(sessionId, roomId))
            .setShortLabel(safeLabel)
            .setLongLabel(safeLabel)
            .setIntent(intent)
            .setIsConversation()
            .setLongLived(true)
            .setCategories(setOf(DIRECT_SHARE_TARGET_CATEGORY))
            .apply {
                icon?.let { setIcon(IconCompat.createWithBitmap(it)) }
                person?.let { setPerson(person) }
            }
            .build()
    }

    private fun conversationShortcutSessionPrefix(sessionId: SessionId): String {
        return "$CONVERSATION_SHORTCUT_PREFIX${sessionId.value.hash().take(32)}_"
    }

    internal fun conversationShortcutId(sessionId: SessionId, roomId: RoomId): String {
        return conversationShortcutSessionPrefix(sessionId) + roomId.value.hash().take(32)
    }

    private fun removeConversationShortcutsForUnknownSessions(context: Context, sessionIds: List<SessionId>) {
        val knownSessionPrefixes = sessionIds.map(::conversationShortcutSessionPrefix)
        val shortcutIds = runCatching {
            ShortcutManagerCompat.getShortcuts(
                context,
                ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or ShortcutManagerCompat.FLAG_MATCH_CACHED,
            ).mapNotNull { shortcut ->
                shortcut.id.takeIf { id ->
                    id.startsWith(CONVERSATION_SHORTCUT_PREFIX) &&
                        knownSessionPrefixes.none { prefix -> id.startsWith(prefix) }
                }
            }.distinct()
        }.onFailure { failure ->
            log.w("Failed to fetch conversation shortcuts", failure)
        }.getOrNull() ?: return

        if (shortcutIds.isEmpty()) return
        runCatching {
            ShortcutManagerCompat.removeLongLivedShortcuts(context, shortcutIds)
        }.onSuccess {
            log.d { "Removed ${shortcutIds.size} conversation shortcuts for deleted sessions" }
        }.onFailure { failure ->
            log.w("Failed to remove conversation shortcuts for deleted sessions", failure)
        }
    }

    private suspend fun createSessionNotificationChannels(
        context: Context = RevengeApplication.instance,
        sessionIds: List<SessionId>,
    ) {
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        log.d { "Create ${sessionIds.size} session notification channels" }
        notificationManager.createNotificationChannels(
            sessionIds.flatMap { sessionId ->
                listOf(
                    // Normal "silent" notification channel. Matrix is not good at educating users about how "silent"
                    // notifications work, so we default this to make noise on Android anyway.
                    NotificationChannel(
                        messageChannelId(sessionId),
                        sessionId.value,
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply {
                        enableVibration(true)
                        enableLights(true)
                        group = CHAT_MESSAGES_CHANNEL_ID_GROUP
                    },
                    // Noisy notifications
                    NotificationChannel(
                        noisyMessageChannelId(sessionId),
                        buildString {
                            append(getString(Res.string.notification_noisy))
                            append(": ")
                            append(sessionId.value)
                        },
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        enableVibration(true)
                        enableLights(true)
                        group = CHAT_MESSAGES_NOISY_CHANNEL_ID_GROUP
                    },
                )
            }
        )
    }

    suspend fun launchCreateNotificationChannelsLoop(
        scope: CoroutineScope,
        context: Context = RevengeApplication.instance,
    ) {
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannels(
            listOf(
                NotificationChannel(
                    APP_NOTICES_CHANNEL_ID,
                    getString(Res.string.notification_channel_app_notices),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        )
        notificationManager.createNotificationChannelGroups(
            listOf(
                NotificationChannelGroup(
                    CHAT_MESSAGES_CHANNEL_ID_GROUP,
                    getString(Res.string.notification_channel_group_chat_messages),
                ),
                NotificationChannelGroup(
                    CHAT_MESSAGES_NOISY_CHANNEL_ID_GROUP,
                    getString(Res.string.notification_channel_group_noisy_messages),
                ),
            )
        )
        knownSessionIds.onEach { sessionIds ->
            removeConversationShortcutsForUnknownSessions(context, sessionIds)
            val expectSessionChannelIds = sessionIds.flatMap(::channelIdsForSession).toSet()
            // Clean up old channels
            notificationManager.notificationChannels.forEach { channel ->
                if (channel.id != APP_NOTICES_CHANNEL_ID && channel.id !in expectSessionChannelIds) {
                    log.d { "Delete old notification channel ${channel.id}" }
                    notificationManager.deleteNotificationChannel(channel.id)
                }
            }
            // Create/update channels for current sessions
            createSessionNotificationChannels(context, sessionIds)
        }.launchIn(scope)
    }

    private fun Context.canPostNotifications(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    private suspend fun loadMediaBitmap(sessionId: SessionId?, source: MediaSource): Bitmap? {
        sessionId ?: return null
        return measureTimedValue {
            withTimeoutOrNull(MEDIA_TIMEOUT.milliseconds) {
                val imageLoaderHolder = RevengeAppGraph.imageLoaderHolder
                val imageLoader = imageLoaderHolder.getIfExists(sessionId) ?: run {
                    val client = RevengeAppGraph.sessionCache.getOrRestore(sessionId).getOrNull()
                        ?: return@withTimeoutOrNull null
                    imageLoaderHolder.get(client)
                }
                val requestData = MediaRequestData(source, MediaRequestData.Kind.Content)
                val context = RevengeApplication.instance
                val request = ImageRequest.Builder(context)
                    .data(requestData)
                    .size(LARGE_ICON_SIZE)
                    .precision(Precision.INEXACT)
                    .allowAnimatedImageDecoding(false)
                    .build()
                ((imageLoader.execute(request) as? SuccessResult)?.image as? BitmapImage)?.bitmap
            }
        }.let {
            log.d { "Bitmap load for $sessionId, ${source.safeUrl} took ${it.duration}, success=${it.value != null}" }
            it.value
        }
    }
}
