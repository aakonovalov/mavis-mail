package net.thunderbird.app.common.mavismail

/** Local read-only snapshot. Headers and mailbox addresses must already be parsed by the mail engine.
 * Body text must come from its MIME/text extraction path; never pass raw HTML to a chat bubble.
 */
internal class ChatMail(
    val account: String,
    val localId: Long,
    val messageId: String?,
    val references: List<String>,
    val inReplyTo: List<String>,
    val from: String,
    val recipients: Set<String>,
    val subject: String,
    val plainText: String,
    val date: Long,
    val unread: Boolean,
)

internal class ChatBubble(val mail: ChatMail, val outgoing: Boolean, val sourceIds: Set<Long>, val unread: Boolean)

internal class ChatSelection(val account: String, val localId: Long)

internal class ChatThread(val bubbles: List<ChatBubble>) {
    val anchor: Long get() = bubbles.first().mail.localId
    fun contains(selection: ChatSelection?): Boolean = selection != null &&
        bubbles.first().mail.account == selection.account && bubbles.any { selection.localId in it.sourceIds }
}

/** Only accepts single unambiguous parsed IDs. A malformed or absent ID never groups by subject or address. */
private val singleId = Regex("""<[^<>@\s]+@[^<>@\s]+>""")

internal fun projectChats(account: String, ownAddresses: Set<String>, peer: String, rows: List<ChatMail>): List<ChatThread> {
    val own = ownAddresses.map { it.trim().lowercase() }.filterTo(mutableSetOf(), String::isNotBlank)
    val contact = peer.trim().lowercase()
    if (contact.isBlank() || own.isEmpty() || contact in own) return emptyList()

    val copiesById = rows.asSequence().filter { it.account == account }.mapNotNull { mail ->
        val from = mail.from.trim().lowercase()
        val to = mail.recipients.map { it.trim().lowercase() }
        val outgoing = from in own && contact in to
        if (!outgoing && !(from == contact && to.any { it in own })) return@mapNotNull null
        val id = mail.messageId?.takeIf(singleId::matches) ?: "local:${mail.localId}"
        Triple(id, mail, outgoing)
    }.groupBy { it.first }

    // One direct parent per message. A References list is ancestry evidence, not permission to union its roots.
    val parents = mutableMapOf<String, String>()
    val earlierIds = mutableMapOf<String, MutableSet<String>>()
    for ((id, copies) in copiesById) {
        val candidates = mutableSetOf<String>()
        val consistent = copies.all { (_, mail, _) ->
            val refs = mail.references.distinct()
            val replies = mail.inReplyTo.distinct()
            val parent = replies.singleOrNull() ?: refs.lastOrNull()
            parent?.let { candidates += it }
            earlierIds.getOrPut(id) { mutableSetOf() }.addAll(refs.dropLast(1).filter { it in copiesById })
            replies.size <= 1 && (refs + replies).all { it != id && singleId.matches(it) } &&
                (refs.isEmpty() || replies.isEmpty() || refs.last() == replies.singleOrNull())
        }
        if (consistent) candidates.singleOrNull()?.let { parents[id] = it }
    }
    val initialRoots = rootsOf(copiesById.keys, parents)
    val safeParents = parents.filter { (id, _) ->
        val root = initialRoots[id]
        root != null && earlierIds[id].orEmpty().all { initialRoots[it] == root }
    }
    val roots = rootsOf(copiesById.keys, safeParents)
    return copiesById.entries.groupBy { (id, _) -> roots[id] ?: id }.values.map { thread ->
        val bubbles = thread.map { (_, copies) ->
            // The same RFC message may exist in several folders. Prefer a copy with text; keep every source ID.
            val preferred = copies.minWith(compareBy({ it.second.plainText.isBlank() }, { it.second.localId }))
            ChatBubble(
                mail = preferred.second,
                outgoing = preferred.third,
                sourceIds = copies.mapTo(mutableSetOf()) { it.second.localId },
                unread = !preferred.third && copies.any { it.second.unread },
            )
        }.sortedWith(compareBy({ it.mail.date }, { it.mail.localId }))
        ChatThread(bubbles)
    }.sortedWith(compareByDescending<ChatThread> { it.bubbles.last().mail.date }.thenBy { it.anchor })
}

/** A missing parent can still identify sibling replies. A cycle has no trustworthy root. */
private fun rootsOf(ids: Set<String>, parents: Map<String, String>): Map<String, String?> {
    val result = mutableMapOf<String, String?>()
    for (id in ids) {
        if (id in result) continue
        val path = mutableSetOf<String>()
        var node = id
        while (node !in result && node in parents && path.add(node)) {
            node = parents.getValue(node)
        }
        val root = when {
            node in result -> result[node]
            node in parents -> null
            else -> node
        }
        path.forEach { result[it] = root }
        if (node !in parents) result[node] = node
    }
    return result
}
