package com.sissiogamer1.kernelmanager

import java.util.concurrent.CopyOnWriteArraySet

object BypassStateStore {
    private val listeners = CopyOnWriteArraySet<(BypassStatus) -> Unit>()
    private var current: BypassStatus? = null

    @Synchronized
    fun load(): BypassStatus? = current

    fun update(status: BypassStatus): Boolean {
        val normalized = status.copy(diagnostics = "")
        val changed: Boolean
        val snapshot: List<(BypassStatus) -> Unit>
        synchronized(this) {
            changed = current != normalized
            current = normalized
            snapshot = if (changed) listeners.toList() else emptyList()
        }
        snapshot.forEach { it(normalized) }
        return changed
    }

    fun addListener(listener: (BypassStatus) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (BypassStatus) -> Unit) {
        listeners.remove(listener)
    }
}
