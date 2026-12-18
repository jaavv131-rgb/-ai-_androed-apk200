package com.example.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

sealed class SyncUiStatus {
    data object Synced : SyncUiStatus()
    data class Offline(val pendingCount: Int) : SyncUiStatus()
    data class Pending(val count: Int) : SyncUiStatus()
    data class Syncing(val count: Int) : SyncUiStatus()
    data class Error(val failedCount: Int, val message: String) : SyncUiStatus()
}

typealias SyncOperationHandler = suspend (payloadJson: String) -> Result<Unit>

/**
 * Room-backed idempotent offline sync queue. Drafts and mutations enqueued while offline
 * are persisted locally, deduplicated by idempotencyKey, automatically drained when
 * connectivity returns, and preserved as FAILED with lastError on failure so no data is lost.
 */
class OfflineSyncManager(
    context: Context,
    private val db: SyncQueueDatabase = SyncQueueDatabase.getInstance(context),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    autoObserveNetwork: Boolean = true
) {
    private val appContext = context.applicationContext
    private val dao = db.dao()
    private val handlers = ConcurrentHashMap<String, SyncOperationHandler>()
    private val drainMutex = Mutex()

    private val _isOnline = MutableStateFlow(queryNetworkAvailable())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _syncStatus = MutableStateFlow<SyncUiStatus>(
        if (_isOnline.value) SyncUiStatus.Synced else SyncUiStatus.Offline(0)
    )
    val syncStatus: StateFlow<SyncUiStatus> = _syncStatus.asStateFlow()

    @Volatile
    private var lastDrainItems: Int = 0

    init {
        if (autoObserveNetwork) {
            registerNetworkObserver()
        }
        scope.launch { recomputeStatus() }
    }

    fun observeActiveItems(): Flow<List<SyncQueueItemEntity>> = dao.observeActive()

    fun registerHandler(operationType: String, handler: SyncOperationHandler) {
        handlers[operationType] = handler
    }

    fun setOnlineForTesting(online: Boolean) {
        val wasOffline = !_isOnline.value
        _isOnline.value = online
        scope.launch {
            if (online && wasOffline) {
                drainQueue()
            } else {
                recomputeStatus()
            }
        }
    }

    /**
     * Inserts a new queued operation. Returns true if inserted, false if deduplicated by key.
     */
    suspend fun enqueue(
        idempotencyKey: String,
        operationType: String,
        payloadJson: String
    ): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val insertedRow = dao.insertIgnore(
            SyncQueueItemEntity(
                idempotencyKey = idempotencyKey,
                operationType = operationType,
                payloadJson = payloadJson,
                status = SyncItemStatus.PENDING,
                retryCount = 0,
                lastError = "",
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        recomputeStatus()
        insertedRow != -1L
    }

    suspend fun drainQueue(): Int = withContext(Dispatchers.IO) {
        if (!_isOnline.value) {
            recomputeStatus()
            return@withContext 0
        }
        drainMutex.withLock {
            val pending = dao.getPending()
            if (pending.isEmpty()) {
                recomputeStatus()
                return@withLock 0
            }
            _syncStatus.value = SyncUiStatus.Syncing(pending.size)
            var syncedCount = 0
            for (item in pending) {
                val handler = handlers[item.operationType]
                if (handler == null) {
                    // Preserve item until a handler is registered (e.g. after sign-in)
                    continue
                }
                val now = System.currentTimeMillis()
                dao.update(item.copy(status = SyncItemStatus.SYNCING, updatedAtMs = now))
                val outcome = runCatching { handler(item.payloadJson) }
                    .getOrElse { Result.failure(it) }
                if (outcome.isSuccess) {
                    dao.update(
                        item.copy(
                            status = SyncItemStatus.DONE,
                            lastError = "",
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    syncedCount++
                } else {
                    dao.update(
                        item.copy(
                            status = SyncItemStatus.FAILED,
                            retryCount = item.retryCount + 1,
                            lastError = outcome.exceptionOrNull()?.message ?: "فشلت المزامنة",
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                }
            }
            dao.purgeDone()
            lastDrainItems = syncedCount
            recomputeStatus()
            syncedCount
        }
    }

    suspend fun retryFailed(): Int = withContext(Dispatchers.IO) {
        dao.requeueAllFailed(System.currentTimeMillis())
        drainQueue()
    }

    suspend fun getAllItems(): List<SyncQueueItemEntity> = withContext(Dispatchers.IO) {
        dao.getAll()
    }

    suspend fun recomputeStatus() = withContext(Dispatchers.IO) {
        val pending = dao.getPending()
        val failed = dao.getFailed()
        val totalWaiting = pending.size + failed.size
        _syncStatus.value = when {
            !_isOnline.value -> SyncUiStatus.Offline(totalWaiting)
            failed.isNotEmpty() -> SyncUiStatus.Error(
                failedCount = failed.size,
                message = failed.first().lastError.ifBlank { "تعذّرت مزامنة بعض العناصر" }
            )
            pending.isNotEmpty() -> SyncUiStatus.Pending(pending.size)
            else -> SyncUiStatus.Synced
        }
    }

    private fun queryNetworkAvailable(): Boolean = runCatching {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)

    private fun registerNetworkObserver() {
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val wasOffline = !_isOnline.value
                    _isOnline.value = true
                    scope.launch {
                        if (wasOffline) drainQueue() else recomputeStatus()
                    }
                }

                override fun onLost(network: Network) {
                    _isOnline.value = queryNetworkAvailable()
                    scope.launch { recomputeStatus() }
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    val hasNet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    val wasOffline = !_isOnline.value
                    _isOnline.value = hasNet
                    scope.launch {
                        if (hasNet && wasOffline) drainQueue() else recomputeStatus()
                    }
                }
            })
        }
    }
}
