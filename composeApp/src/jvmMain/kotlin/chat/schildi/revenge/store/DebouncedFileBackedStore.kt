package chat.schildi.revenge.store

import chat.schildi.revenge.config.writeTextAtomically
import co.touchlab.kermit.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import kotlin.time.Duration

internal class DebouncedFileBackedStore<T : Any>(
    private val file: File,
    private val serializer: KSerializer<T>,
    private val saveDelay: Duration,
    private val changes: Flow<Unit>,
    private val snapshot: suspend () -> T,
) {
    private val log = Logger.withTag("DebouncedFileBackedStore")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    @Volatile
    private var persistenceJob: Job? = null
    private var restored = false

    @Synchronized
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope, onRestore: suspend (T?) -> Unit) {
        if (persistenceJob != null) return
        persistenceJob = scope.launch {
            onRestore(load())
            restored = true
            changes.debounce(saveDelay).collect { save(snapshot()) }
        }
    }

    suspend fun stopAndFlush() {
        val job = persistenceJob ?: return
        job.cancelAndJoin()
        if (restored) save(snapshot())
    }

    private suspend fun load(): T? = withContext(Dispatchers.IO) {
        try {
            json.decodeFromString(serializer, Files.readAllBytes(file.toPath()).decodeToString())
        } catch (_: NoSuchFileException) {
            null
        } catch (e: IOException) {
            log.w("Could not read ${file.name}", e)
            null
        } catch (e: IllegalArgumentException) {
            log.w("Could not decode ${file.name}", e)
            null
        }
    }

    private suspend fun save(snapshot: T) = withContext(Dispatchers.IO) {
        try {
            file.writeTextAtomically(json.encodeToString(serializer, snapshot))
        } catch (e: IOException) {
            log.w("Could not write ${file.name}", e)
        } catch (e: SerializationException) {
            log.w("Could not encode ${file.name}", e)
        }
    }
}
