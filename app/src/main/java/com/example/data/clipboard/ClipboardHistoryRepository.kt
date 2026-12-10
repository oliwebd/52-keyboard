package com.example.data.clipboard

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import com.example.data.db.ClipboardClipDao
import com.example.data.db.ClipboardClipEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ClipboardEntry(
    val id: Long,
    val text: String,
    val isPinned: Boolean = false,
    val isSensitive: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Observes Android's system ClipboardManager and persists recent + pinned clips in Room
 * so pinned items and history survive app/IME restarts just like Gboard Clipboard.
 */
class ClipboardHistoryRepository(
    private val context: Context,
    private val dao: ClipboardClipDao,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val clipboardManager: ClipboardManager? =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    @Volatile
    var isEnabled: Boolean = true

    @Volatile
    private var suppressedSystemText: String? = null

    private val _latestSystemQuickClip = MutableStateFlow<String?>(null)
    val latestSystemQuickClip: StateFlow<String?> = _latestSystemQuickClip.asStateFlow()

    val entries: StateFlow<List<ClipboardEntry>> = dao.observeAll()
        .map { rows ->
            rows.map { row ->
                ClipboardEntry(
                    id = row.id,
                    text = row.text,
                    isPinned = row.isPinned,
                    isSensitive = row.isSensitive,
                    timestampMs = row.timestampMs,
                )
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        // Explicit system clip change clears suppression so copying the same text again re-surfaces it
        suppressedSystemText = null
        refreshFromSystemClipboard()
    }

    init {
        runCatching {
            clipboardManager?.addPrimaryClipChangedListener(clipListener)
        }
        refreshFromSystemClipboard()
    }

    fun refreshFromSystemClipboard() {
        val cm = clipboardManager ?: return
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return
        if (clip.itemCount <= 0) return

        val text = runCatching {
            clip.getItemAt(0)?.coerceToText(context)?.toString()
        }.getOrNull().orEmpty()

        if (text.isBlank()) return
        if (text == suppressedSystemText) return

        val isSensitive = isClipSensitive(clip.description)
        _latestSystemQuickClip.value = if (isSensitive) "••••" else text

        if (!isEnabled) return

        scope.launch {
            upsertClip(text = text, pinned = false, isSensitive = isSensitive)
        }
    }

    fun dismissQuickPasteChip() {
        _latestSystemQuickClip.value = null
    }

    fun addOrPromoteEntry(text: String, isSensitive: Boolean = false, pinned: Boolean = false) {
        if (text.isBlank()) return
        suppressedSystemText = null
        _latestSystemQuickClip.value = if (isSensitive) "••••" else text
        scope.launch {
            upsertClip(text = text, pinned = pinned, isSensitive = isSensitive)
        }
    }

    private suspend fun upsertClip(text: String, pinned: Boolean, isSensitive: Boolean) {
        val existing = dao.findByText(text)
        val updated = if (existing != null) {
            existing.copy(
                isPinned = existing.isPinned || pinned,
                isSensitive = isSensitive,
                timestampMs = System.currentTimeMillis(),
            )
        } else {
            ClipboardClipEntity(
                text = text,
                isPinned = pinned,
                isSensitive = isSensitive,
                timestampMs = System.currentTimeMillis(),
            )
        }
        dao.upsert(updated)
        dao.trimUnpinned(MAX_UNPINNED_ITEMS)
    }

    fun togglePin(id: Long) {
        scope.launch {
            dao.togglePinned(id)
        }
    }

    fun removeEntry(id: Long) {
        val currentTarget = entries.value.firstOrNull { it.id == id }
        if (currentTarget != null) {
            suppressedSystemText = currentTarget.text
            if (_latestSystemQuickClip.value == currentTarget.text) {
                _latestSystemQuickClip.value = null
            }
        }
        scope.launch {
            dao.deleteById(id)
        }
    }

    fun removeEntries(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val removedTexts = entries.value.filter { it.id in ids }.map { it.text }.toSet()
        if (_latestSystemQuickClip.value in removedTexts) {
            suppressedSystemText = _latestSystemQuickClip.value
            _latestSystemQuickClip.value = null
        }
        scope.launch {
            dao.deleteByIds(ids.toList())
        }
    }

    fun pinEntries(ids: Set<Long>) {
        if (ids.isEmpty()) return
        scope.launch {
            dao.pinByIds(ids.toList())
        }
    }

    fun clearUnpinned() {
        val unpinnedTexts = entries.value.filterNot { it.isPinned }.map { it.text }.toSet()
        if (_latestSystemQuickClip.value in unpinnedTexts) {
            suppressedSystemText = _latestSystemQuickClip.value
            _latestSystemQuickClip.value = null
        }
        scope.launch {
            dao.clearUnpinned()
        }
    }

    companion object {
        private const val MAX_UNPINNED_ITEMS = 24

        private fun isClipSensitive(description: ClipDescription?): Boolean {
            if (description == null) return false
            val extras = description.extras ?: return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false)
            } else {
                extras.getBoolean("android.content.extra.IS_SENSITIVE", false)
            }
        }
    }
}
