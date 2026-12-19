package me.rerere.rikkahub.maginid

import android.content.Context
import androidx.room.InvalidationTracker
import androidx.work.*
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.uuid.Uuid
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.fts.MessageFtsManager
import me.rerere.rikkahub.data.repository.ConversationRepository
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

internal enum class BackupState { LOCAL, WAITING, SYNCED, FAILED, REVIEW, LIMIT, LOGIN }

internal fun verifyReceipt(expected: String, actual: String, savedAt: String) {
    require(expected.matches(Regex("[a-f0-9]{64}")) && expected == actual && savedAt.isNotBlank() && savedAt != "null")
}

internal fun requireOwner(stored: String?, candidate: String) {
    if (stored != null && stored != candidate) throw MaginProblem("other_account")
}

/** Single Room workspace. Never relabel it on logout, migration, token expiry or login. */
internal object LocalBackup : KoinComponent {
    private const val JOB = "magin-local-push-v1"
    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    private val generation = AtomicLong()
    private val state = MutableStateFlow(BackupState.LOCAL)
    val status = state.asStateFlow()
    private val changes = MutableStateFlow(0L)
    fun prefs(app: Context) = app.getSharedPreferences("magin-local-v1", Context.MODE_PRIVATE)
    fun enabled(app: Context) = prefs(app).getBoolean("enabled", false)
    fun bind(app: Context, subject: String) {
        val p = prefs(app)
        val key = accountKey(subject)
        requireOwner(p.getString("owner", null), key)
        if (!p.contains("owner")) check(p.edit().putString("owner", key).commit())
    }

    // Called under the session mutex, or before initializing Koin during legacy import.
    fun pause(app: Context) {
        check(prefs(app).edit().putBoolean("enabled", false).remove("base").commit())
        state.value = BackupState.LOCAL
    }
    fun enable(app: Context, base: String = "") {
        check(prefs(app).edit().putBoolean("enabled", true).putString("base", base).commit())
        dirty(app)
        schedule(app)
    }
    @Synchronized private fun dirty(app: Context) {
        if (!enabled(app)) return
        changes.value = generation.incrementAndGet()
        if (state.value != BackupState.REVIEW) state.value = BackupState.WAITING
    }
    private fun schedule(app: Context) {
        if (!enabled(app)) return
        val work = WorkManager.getInstance(app)
        work.enqueueUniquePeriodicWork("$JOB-audit", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<LocalBackupWorker>(6, TimeUnit.HOURS)
                .setInitialDelay(6, TimeUnit.HOURS).setConstraints(constraints).build())
        work.enqueueUniqueWork(JOB, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<LocalBackupWorker>().setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
    }
    @OptIn(FlowPreview::class)
    suspend fun observe(app: Context) = coroutineScope {
        val db = get<AppDatabase>()
        db.invalidationTracker.addObserver(object : InvalidationTracker.Observer("ConversationEntity", "message_node", "MemoryEntity") {
            override fun onInvalidated(tables: Set<String>) = dirty(app)
        })
        launch {
            get<SettingsStore>().settingsFlow.filter { !it.init }.map { it.portable() }
                .distinctUntilChanged().collect { dirty(app) }
        }
        changes.debounce(8000).collect { if (state.value != BackupState.REVIEW) schedule(app) }
    }

    suspend fun run(app: Context): Boolean {
        if (!enabled(app) || state.value == BackupState.REVIEW) return true
        try {
            MaginIdClient(app).backupSession { subject, rpc ->
                if (!enabled(app) || state.value == BackupState.REVIEW) return@backupSession
                val start = generation.get()
                val data = ArchiveStorage(get(), get()).capture(accountKey(subject))
                val body = ArchiveCodec.encode(data)
                val digest = accountKey(body)
                val base = prefs(app).getString("base", "").orEmpty()
                // A metadata read avoids sending an unchanged archive. A stale writer cannot
                // replace another phone's backup, even if it was queued for days offline.
                val head = rpc("", null)
                val result = when (head.getString("revision")) {
                    digest -> head // Includes an acknowledged write whose response was lost.
                    base -> rpc(base, body)
                    else -> throw MaginProblem("conflict")
                }
                val revision = result.getString("revision")
                verifyReceipt(digest, revision, result.getString("saved_at"))
                check(prefs(app).edit().putString("base", digest).commit())
                synchronized(this@LocalBackup) {
                    state.value = if (generation.get() == start) BackupState.SYNCED else BackupState.WAITING
                }
            }
            return state.value != BackupState.WAITING
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            if (!enabled(app)) return true
            state.value = when {
                e is MaginProblem && e.code == "conflict" -> BackupState.REVIEW
                e is MaginProblem && e.code in setOf("signed_out", "other_account") -> BackupState.LOGIN
                e is ArchiveLimit -> BackupState.LIMIT
                e is IOException -> BackupState.WAITING
                else -> BackupState.FAILED
            }
            return state.value !in setOf(BackupState.WAITING, BackupState.FAILED)
        }
    }

    suspend fun restore(app: Context, subject: String, expected: String, preferences: Boolean) {
        MaginIdClient(app).backupSession { actual, rpc ->
            check(actual == subject && expected.isNotEmpty())
            val result = rpc("download", null)
            if (result.getString("revision") != expected) throw MaginProblem("conflict")
            val archive = ArchiveCodec.decode(result.getString("payload"), expected, accountKey(actual))
            pause(app)
            val ids = ArchiveStorage(get(), get()).merge(archive, preferences)
            val repo = get<ConversationRepository>()
            val fts = get<MessageFtsManager>()
            for (id in ids) repo.getConversationById(Uuid.parse(id))?.let { fts.indexConversation(it) }
            enable(app, expected)
        }
    }
}

class LocalBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (LocalBackup.run(applicationContext)) Result.success() else Result.retry()
    }
}
