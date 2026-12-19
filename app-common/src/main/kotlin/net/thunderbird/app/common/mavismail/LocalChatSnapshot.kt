package net.thunderbird.app.common.mavismail

import com.fsck.k9.mail.internet.MessageIdParser
import com.fsck.k9.mail.internet.MimeHeaderParserException

/** Identity for an existing local row, never an RFC Message-ID or a cross-folder IMAP UID lookup. */
internal data class LocalChatMessageKey(val account: String, val folderId: Long, val rowId: Long, val uid: String) {
    override fun toString() = "LocalChatMessageKey(redacted)"
}

internal class LocalChatScope(
    val account: String,
    val folders: Set<Long>,
    val ownAddresses: Set<String>,
    val peer: String,
)

internal class LocalChatHeaders(
    val messageId: List<String>,
    val references: List<String> = emptyList(),
    val inReplyTo: List<String> = emptyList(),
)

/** Existing mail-store metadata, never a body, attachment or network request. */
internal class LocalChatEnvelope(
    val key: LocalChatMessageKey,
    val headers: LocalChatHeaders,
    val from: String,
    val recipients: Set<String>,
    val subject: String,
    val date: Long,
    val unread: Boolean,
)

internal class LocalChatSnapshot(val rows: List<ChatMail>, val sourceKeys: Map<Long, LocalChatMessageKey>) {
    companion object {
        val Empty = LocalChatSnapshot(emptyList(), emptyMap())
    }
}

private const val MAX_BATCH = 200
private const val MAX_HEADER_CHARS = 8_192

/**
 * Only caller-selected existing rows are eligible. Errors are not converted to a successful empty chat.
 * Apparent cross-folder duplicates stay separate without full-message equality evidence. Collision checks apply only
 * within this bounded snapshot; a caller must not combine projected pages from independent snapshots.
 */
internal fun readLocalChatSnapshot(
    scope: LocalChatScope,
    requested: Collection<LocalChatMessageKey>,
    readExisting: (LocalChatMessageKey) -> LocalChatEnvelope?,
): LocalChatSnapshot {
    require(requested.size <= MAX_BATCH) { "A local chat snapshot can read at most $MAX_BATCH rows" }
    val own = scope.ownAddresses.mapTo(mutableSetOf(), ::normalizedAddress) - ""
    val peer = normalizedAddress(scope.peer)
    if (scope.account.isBlank() || scope.folders.isEmpty() || own.isEmpty() || peer.isEmpty() || peer in own) {
        return LocalChatSnapshot.Empty
    }

    val loaded = requested.asSequence()
        .filter { it.account == scope.account && it.folderId in scope.folders }
        .filter { it.folderId > 0 && it.rowId > 0 && it.uid.isNotBlank() }
        .distinct()
        .groupBy { it.rowId }
        .values.mapNotNull { keys ->
            // A database row belongs to one folder. Do not query contradictory keys, even if both folders are in scope.
            val key = keys.singleOrNull() ?: return@mapNotNull null
            val row = readExisting(key)?.takeIf { it.key == key } ?: return@mapNotNull null
            val from = normalizedAddress(row.from)
            val to = row.recipients.map(::normalizedAddress)
            row.takeIf { (from == peer && to.any { it in own }) || (from in own && peer in to) }
        }

    val seen = mutableSetOf<String>()
    val ambiguous = mutableSetOf<String>()
    val parsed = loaded.map { row ->
        val claims = row.headers.messageId.mapNotNull { parseHeader(it, MessageIdParser.Companion::parse) }
        // Equal headers are not evidence of an identical physical message. Do not collapse either duplicate.
        for (claim in claims) {
            if (!seen.add(claim) || row.headers.messageId.size != 1) ambiguous += claim
        }
        row to claims.singleOrNull()?.takeIf { row.headers.messageId.size == 1 }
    }
    return LocalChatSnapshot(
        rows = parsed.map { (row, claimedId) ->
            val id = claimedId?.takeUnless { it in ambiguous }
            val refs = parseList(row.headers.references)
            val reply = parseList(row.headers.inReplyTo)
            val linkable = id != null && refs != null && reply != null &&
                (refs + reply).none { it in ambiguous }
            ChatMail(
                account = scope.account,
                localId = row.key.rowId,
                messageId = id,
                references = if (linkable) refs.orEmpty() else emptyList(),
                inReplyTo = if (linkable) reply.orEmpty() else emptyList(),
                from = row.from,
                recipients = row.recipients,
                subject = row.subject,
                plainText = "",
                date = row.date,
                unread = row.unread,
            )
        },
        sourceKeys = loaded.associate { it.key.rowId to it.key },
    )
}

private fun normalizedAddress(value: String) = value.trim().lowercase()

private fun parseList(values: List<String>): List<String>? = if (values.isEmpty()) {
    emptyList()
} else {
    values.singleOrNull()?.let { parseHeader(it, MessageIdParser.Companion::parseList) }
}

private inline fun <T> parseHeader(value: String, parse: (String) -> T): T? {
    if (value.length > MAX_HEADER_CHARS) return null
    return try {
        parse(value)
    } catch (_: MimeHeaderParserException) {
        null
    }
}
