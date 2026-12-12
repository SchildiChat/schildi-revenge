package chat.schildi.revenge.model

import chat.schildi.resources.HardcodedStringHolder
import chat.schildi.resources.StringResourceHolder
import chat.schildi.revenge.actions.ActionContext
import chat.schildi.revenge.actions.AppMessage
import chat.schildi.revenge.notification.NotificationId
import chat.schildi.revenge.notification.platformNotifyAppMessage
import co.touchlab.kermit.Logger
import com.beeper.android.messageformat.composer.MatrixMarkdownTextFieldState
import com.beeper.android.messageformat.markdown.MatrixMarkdownContent
import io.element.android.libraries.matrix.api.core.SessionId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import shire.res.generated.resources.Res
import shire.res.generated.resources.incoming_share_file_error

sealed interface SharedFile {
    val source: DraftAttachmentSource
    val mimeType: String?
    val sessionId: SessionId?

    data class Local(
        override val source: DraftAttachmentSource.Local,
        override val mimeType: String? = null,
    ) : SharedFile {
        override val sessionId: SessionId? = null
    }

    data class Remote(
        val attachment: Attachment,
        override val sessionId: SessionId,
    ) : SharedFile {
        override val source: DraftAttachmentSource
            get() = attachment.source
        override val mimeType: String? = when (attachment) {
            is Attachment.Audio -> attachment.audioInfo.mimetype
            is Attachment.Generic -> attachment.fileInfo.mimetype
            is Attachment.Image -> attachment.imageInfo.mimetype
            is Attachment.Video -> attachment.videoInfo.mimetype
        }
    }
}

data class PendingShare(
    val textContent: MatrixMarkdownContent?,
    val file: SharedFile?,
)

/**
 * Tracks incoming shared content (Android share intents, `file:` URIs on desktop, forwarded messages)
 * waiting for the user to select a destination room from the inbox.
 */
object IncomingShare {
    private val log = Logger.withTag("IncomingShare")

    private val _share = MutableStateFlow<PendingShare?>(null)
    val share: StateFlow<PendingShare?> = _share.asStateFlow()

    fun set(text: String?, file: SharedFile?) {
        set(PendingShare(text?.let { MatrixMarkdownContent(it) }, file))
    }

    fun set(share: PendingShare) {
        _share.update { old ->
            old?.file?.let(::discardFile)
            if (share.textContent?.text.isNullOrBlank() && share.file == null) {
                null
            } else {
                share
            }
        }
    }

    /** Take the pending share without discarding its file; it becomes the composer draft's. */
    fun consume(): PendingShare? {
        val share = _share.value
        if (share != null) {
            _share.value = null
        }
        return share
    }

    fun clear(): Boolean {
        var didClear = false
        _share.update { old ->
            old?.file?.let(::discardFile)
            didClear = old != null
            null
        }
        return didClear
    }

    private fun discardFile(sharedFile: SharedFile) {
        val file = (sharedFile.source as? DraftAttachmentSource.Local)?.takeIf { it.isFileAppOwned }?.file ?: return
        if (file.parentFile?.deleteRecursively() == false) {
            log.w("Failed to delete shared file ${file.absolutePath}")
        }
    }

    suspend fun applyShare(
        context: ActionContext?,
        draftKey: DraftKey,
        share: PendingShare,
    ) {
        val textContent = share.textContent?.takeUnless { it.text.isBlank() }
        val sharedFile = share.file
        if (textContent == null && sharedFile == null) return

        val attachment = when (sharedFile) {
            is SharedFile.Local -> {
                val source = sharedFile.source
                buildAttachmentForFile(source.file, sharedFile.mimeType, source.isFileAppOwned)
                    ?: run {
                        log.w("Failed to build attachment for shared file ${source.file.name}")
                        val message =
                            AppMessage(
                                StringResourceHolder(
                                    Res.string.incoming_share_file_error,
                                    HardcodedStringHolder(source.file.name),
                                ),
                                isError = true,
                            )
                        if (context == null) {
                            platformNotifyAppMessage(
                                NotificationId.AppMessage("ShareFailure"),
                                message,
                                transient = true,
                            )
                        } else {
                            context.publishMessage(message)
                        }
                        null
                    }
            }
            is SharedFile.Remote -> sharedFile.attachment
            null -> null
        }

        val updated = if (textContent != null) {
            DraftRepo.replace(
                draftKey,
                DraftStateWrapper(
                    textFieldState = MatrixMarkdownTextFieldState(textContent),
                    auxState = DraftAuxState(
                        attachment = attachment,
                        type = if (attachment == null) DraftType.TEXT else DraftType.ATTACHMENT,
                    )
                )
            )
        } else {
            DraftRepo.update(draftKey) {
                DraftAuxState(
                    attachment = attachment,
                    type = if (attachment == null) DraftType.TEXT else DraftType.ATTACHMENT,
                )
            }
        }
        if (sharedFile != null && (attachment == null || !updated)) {
            discardFile(sharedFile)
        }
    }
}
