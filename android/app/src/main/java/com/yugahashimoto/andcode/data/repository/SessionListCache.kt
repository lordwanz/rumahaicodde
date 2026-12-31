package com.yugahashimoto.andcode.data.repository

import com.yugahashimoto.andcode.core.api.OpenCodeSession
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Disk copy of the chats a runtime last listed.
 *
 * The chats themselves live in the runtime's own database, which only the on-device server can read.
 * After Android ends the app that server takes from several seconds to a couple of minutes to come
 * back, and for that whole window the drawer was simply empty, so people believed their history was
 * gone. The last list is shown straight away and replaced as soon as the server answers.
 *
 * Only what the drawer needs is kept: top-level chats, newest first, up to [MAX_STORED]. An empty
 * list is stored too, because it is what the runtime answers once its last chat was deleted.
 */
class SessionListCache(
    private val directory: File,
    private val json: Json,
) {
    private val lastWritten = mutableMapOf<String, List<OpenCodeSession>>()

    @Synchronized
    fun read(runtimeId: String): List<OpenCodeSession>? =
        runCatching { json.decodeFromString<List<OpenCodeSession>>(file(runtimeId).readText()) }.getOrNull()

    /** Stores [sessions], skipping the write when nothing changed since the last one. */
    @Synchronized
    fun write(
        runtimeId: String,
        sessions: List<OpenCodeSession>,
    ) {
        val kept =
            sessions
                .filter { it.parentId == null }
                .sortedByDescending { it.time.updated ?: it.time.created }
                .take(MAX_STORED)
        if (lastWritten[runtimeId] == kept) return
        runCatching {
            directory.mkdirs()
            // Written aside and renamed: the app can be killed at any moment, and half a file would
            // bring the empty drawer back.
            val target = file(runtimeId)
            val partial = File(directory, "${target.name}.tmp")
            partial.writeText(json.encodeToString(kept))
            if (!partial.renameTo(target)) error("Could not replace ${target.name}")
            lastWritten[runtimeId] = kept
        }
    }

    private fun file(runtimeId: String) = File(directory, "sessions-${runtimeId.replace(Regex("[^A-Za-z0-9._-]"), "_")}.json")

    companion object {
        const val MAX_STORED = 300
    }
}
