package chat.schildi.revenge.model

import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.user.MatrixUser

data class ScopedUser(
    val sessionId: SessionId,
    val user: MatrixUser,
)
