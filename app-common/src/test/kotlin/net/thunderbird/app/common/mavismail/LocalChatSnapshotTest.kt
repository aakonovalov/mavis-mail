package net.thunderbird.app.common.mavismail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalChatSnapshotTest {
    private val me = "owner@example.test"
    private val alias = "alias@example.test"
    private val peer = "peer@example.test"
    private val account = "example-account"
    private val own = setOf(me, alias)
    private val scope = LocalChatScope(account, setOf(10L, 20L), own, peer)

    private fun key(row: Long, folder: Long = 10L, uid: String = "12", id: String = account) =
        LocalChatMessageKey(id, folder, row, uid)

    private fun mail(
        key: LocalChatMessageKey,
        rfcId: List<String> = listOf("<m${key.rowId}@example.test>"),
        refs: List<String> = emptyList(),
        reply: List<String> = emptyList(),
        from: String = peer,
        to: String = me,
        subject: String = "Identical subject",
        unread: Boolean = true,
    ) = LocalChatEnvelope(key, LocalChatHeaders(rfcId, refs, reply), from, setOf(to), subject, key.rowId, unread)

    private fun read(vararg records: LocalChatEnvelope): LocalChatSnapshot {
        val store = records.associateBy { it.key }
        return readLocalChatSnapshot(scope, records.map { it.key }, store::get)
    }

    @Test
    fun `only selected account and folders are queried even when UID is same in two folders`() {
        val inbox = key(1)
        val sent = key(2, folder = 20)
        val foreign = key(3, id = "unselected-account")
        val archived = key(4, folder = 30)
        val invalid = key(0)
        val seen = mutableListOf<LocalChatMessageKey>()
        val snapshot = readLocalChatSnapshot(scope, listOf(inbox, sent, foreign, archived, invalid, inbox)) {
            seen += it
            mail(it)
        }
        assertEquals(listOf(inbox, sent), seen)
        assertEquals(mapOf(1L to inbox, 2L to sent), snapshot.sourceKeys)
        assertEquals(listOf(1L, 2L), snapshot.rows.map { it.localId })
        assertTrue(snapshot.rows.all { it.plainText.isEmpty() })
    }

    @Test
    fun `conflicting physical keys are not queried and replaced or missing rows are not shown`() {
        val ambiguous = key(1)
        val contradictory = key(1, folder = 20)
        val stale = key(2)
        val missing = key(3)
        val good = key(4)
        val seen = mutableListOf<LocalChatMessageKey>()
        val snapshot = readLocalChatSnapshot(scope, listOf(ambiguous, contradictory, stale, missing, good)) {
            seen += it
            when (it) {
                stale -> mail(stale.copy(uid = "other-uid"))
                good -> mail(good)
                else -> null
            }
        }
        assertEquals(listOf(stale, missing, good), seen)
        assertEquals(mapOf(4L to good), snapshot.sourceKeys)
    }

    @Test
    fun `only exact correspondent and an account address are admitted and native unread is preserved`() {
        val a = mail(key(1), from = "PEER@EXAMPLE.TEST", to = alias)
        val b = mail(key(2, folder = 20), from = me, to = peer, unread = false)
        val unrelated = mail(key(3), from = "unrelated@example.test")
        val addedPrefix = mail(key(4), from = "other-$peer")
        val notToThisAccount = mail(key(5), to = "unrelated@example.test")
        val snapshot = read(a, b, unrelated, addedPrefix, notToThisAccount)
        assertEquals(listOf(1L, 2L), snapshot.sourceKeys.keys.toList())
        assertEquals(listOf(true, false), snapshot.rows.map { it.unread })
    }

    @Test
    fun `native RFC parser handles comments and folding and existing projection connects inbox and sent`() {
        val first = mail(key(1), rfcId = listOf("(origin) <first@example.test> (comment)"))
        val second = mail(key(2, folder = 20), from = me, to = peer,
            reply = listOf("(reply) <first@example.test>"))
        val third = mail(key(3), refs = listOf("<first@example.test>\r\n\t<m2@example.test>"))
        val snapshot = read(third, first, second)
        assertEquals(listOf("<first@example.test>", "<m2@example.test>"), snapshot.rows.first().references)
        val bubbles = projectChats(account, own, peer, snapshot.rows).single().bubbles
        assertEquals(listOf(1L, 2L, 3L), bubbles.map { it.mail.localId })
        assertEquals(listOf(false, true, false), bubbles.map { it.outgoing })
        assertEquals(20L, snapshot.sourceKeys.getValue(2L).folderId)
    }

    @Test
    fun `absent invalid and repeated singleton fields do not guess missing IDs or parents`() {
        val root = mail(key(1))
        val absent = mail(key(2), rfcId = emptyList(), reply = listOf("<m1@example.test>"))
        val invalid = mail(key(3), rfcId = listOf("junk <m1@example.test>"))
        val badParent = mail(key(4), refs = listOf("<m1@example.test> nonsense"))
        val twoHeaders = mail(key(5), reply = listOf("<m1@example.test>", "<m1@example.test>"))
        val noRead = read(absent, invalid)
        assertTrue(noRead.rows.all { it.messageId == null && it.references.isEmpty() && it.inReplyTo.isEmpty() })
        val snapshot = read(root, absent, invalid, badParent, twoHeaders)
        assertEquals(5, projectChats(account, own, peer, snapshot.rows).size)
    }

    @Test
    fun `same RFC header across different rows does not prove a duplicate nor admit replies to a collision`() {
        val rawId = "<same@example.test>"
        val first = mail(key(1), rfcId = listOf(rawId))
        val lookalike = mail(key(2, folder = 20), rfcId = listOf(rawId), subject = "Unrelated")
        val sameMetadata = mail(key(3, folder = 20), rfcId = listOf(rawId))
        val reply = mail(key(4), reply = listOf(rawId))
        val snapshot = read(first, lookalike, sameMetadata, reply)
        snapshot.rows.take(3).forEach { assertNull(it.messageId) }
        assertTrue(snapshot.rows.last().inReplyTo.isEmpty())
        assertEquals(listOf(4L, 3L, 2L, 1L), projectChats(account, own, peer, snapshot.rows).map { it.anchor })
        assertSame(lookalike.key, snapshot.sourceKeys[2L])
    }

    @Test
    fun `multi-valued Message-ID taints a claimed ID instead of bridging either chain`() {
        val known = mail(key(1))
        val ambiguous = mail(key(2), rfcId = listOf("<m1@example.test>", "<m2@example.test>"))
        val reply = mail(key(3), reply = listOf("<m1@example.test>"))
        val snapshot = read(known, ambiguous, reply)
        assertNull(snapshot.rows[0].messageId)
        assertNull(snapshot.rows[1].messageId)
        assertTrue(snapshot.rows[2].inReplyTo.isEmpty())
    }

    @Test
    fun `invalid scope and oversized batch stop before reading anything`() {
        val invalid = LocalChatScope(account, setOf(10L), own, alias)
        var accessed = false
        val empty = readLocalChatSnapshot(invalid, listOf(key(1))) {
            accessed = true
            null
        }
        assertTrue(empty.rows.isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            readLocalChatSnapshot(scope, (1L..201L).map { key(it) }) {
                accessed = true
                null
            }
        }
        assertFalse(accessed)
    }

    @Test
    fun `storage errors do not look like missing messages`() {
        val exception = IllegalStateException("fixture failure")
        val thrown = assertThrows(IllegalStateException::class.java) {
            readLocalChatSnapshot(scope, listOf(key(1))) { throw exception }
        }
        assertSame(exception, thrown)
    }
}
