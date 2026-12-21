package com.ethosprotocol.api

import com.ethosprotocol.BuildConfig

object ApiDebugLog {
    private val lock = Any()
    private val entries = ArrayDeque<String>()

    fun record(method: String, path: String, status: Int) {
        if (!BuildConfig.DEBUG) return
        synchronized(lock) {
            entries.addLast("${System.currentTimeMillis()} $method $path $status")
            while (entries.size > 100) entries.removeFirst()
        }
    }

    fun snapshot(): List<String> = synchronized(lock) { entries.toList() }
}
