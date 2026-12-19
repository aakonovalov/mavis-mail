package net.thunderbird.app.common.mavismail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatProjectionTest {
    private val me = "owner@example.test"
    private val dot = "peer@example.test"
    private val alias = "second@example.test"

    private fun mail(
        id: Long,
        msgId: String? = "<m${id}@example.test>",
        refs: List<String> = emptyList(),
        reply: List<String> = emptyList(),
        account: String = "fixture",
        from: String = dot,
        to: String = me,
        text: String = "Synthetic message",
        unread: Boolean = true,
    ) = ChatMail(account, id, msgId, refs, reply, from, setOf(to), "Same subject", text, id, unread)

    private fun project(vararg mail: ChatMail) = projectChats("fixture", setOf(me, alias), dot, mail.toList())

    @Test
    fun `same subject and peer are not evidence of a shared conversation`() {
        assertEquals(listOf(2L, 1L), project(mail(1), mail(2)).map { it.anchor })
    }

    @Test
    fun `sent and incoming reply join across folders in chronological order`() {
        val result = project(mail(3, reply = listOf("<m2@example.test>")),
            mail(2, refs = listOf("<m1@example.test>"), from = alias, to = dot), mail(1))
        val bubbles = result.single().bubbles
        assertEquals(listOf(1L, 2L, 3L), bubbles.map { it.mail.localId })
        assertEquals(listOf(false, true, false), bubbles.map { it.outgoing })
        assertEquals(listOf(true, false, true), bubbles.map { it.unread })
    }

    @Test
    fun `shared missing parent groups siblings without needing to fetch any mail`() {
        val result = project(mail(2, reply = listOf("<missing@example.test>")), mail(1, refs = listOf("<missing@example.test>")))
        assertEquals(2, result.single().bubbles.size)
    }

    @Test
    fun `missing and malformed identifiers stay separate`() {
        val rows = project(mail(1, msgId = null), mail(2, msgId = null),
            mail(3, msgId = "bad-id"), mail(4, msgId = "bad-id", reply = listOf("bad-id")))
        assertEquals(4, rows.size)
    }

    @Test
    fun `folder copies form one bubble and do not clear unread`() {
        val result = project(mail(1, text = ""), mail(2, msgId = "<m1@example.test>", unread = false)).single()
        val bubble = result.bubbles.single()
        assertEquals(setOf(1L, 2L), bubble.sourceIds)
        assertTrue(bubble.unread)
        assertEquals(2L, bubble.mail.localId)
        assertTrue(result.contains(ChatSelection("fixture", 1)))
        assertFalse(result.contains(ChatSelection("other", 1)))
        assertFalse(result.contains(null))
    }

    @Test
    fun `foreign accounts and unrelated or prefix-matching peers cannot link or enter a chat`() {
        val result = project(mail(1), mail(2), mail(3, from = "other@example.test",
            refs = listOf("<m1@example.test>", "<m2@example.test>")), mail(4, from = me, to = "x${dot}"),
            mail(5, account = "other"), mail(6, from = dot, to = "stranger@example.test"))
        assertEquals(listOf(2L, 1L), result.map { it.anchor })
    }

    @Test
    fun `regrouping after late parent keeps selection attached to the original message`() {
        val orphan = mail(3, reply = listOf("<m2@example.test>"))
        val selection = ChatSelection("fixture", project(orphan).single().anchor)
        val later = project(orphan, mail(2, reply = listOf("<m1@example.test>")), mail(1))
        assertTrue(later.single().contains(selection))
        assertEquals(1L, later.single().anchor)
    }

    @Test
    fun `cyclic ancestry fails closed without merging the messages`() {
        val result = project(mail(1, reply = listOf("<m2@example.test>")),
            mail(2, reply = listOf("<m1@example.test>")), mail(3))
        assertEquals(listOf(1, 1, 1), result.map { it.bubbles.size })
    }

    @Test
    fun `contradictory References and In-Reply-To cannot bridge two independent threads`() {
        val result = project(mail(1), mail(2), mail(3, refs = listOf("<m1@example.test>"), reply = listOf("<m2@example.test>")))
        assertEquals(listOf(3L, 2L, 1L), result.map { it.anchor })
    }

    @Test
    fun `unrelated known ancestors and multiple direct parents are left unattached`() {
        val result = project(mail(1), mail(2), mail(3, refs = listOf("<m1@example.test>", "<m2@example.test>")),
            mail(4, reply = listOf("<m1@example.test>", "<m2@example.test>")))
        assertEquals(listOf(4L, 3L, 2L, 1L), result.map { it.anchor })
    }

    @Test
    fun `consistent multi-link ancestry still groups when all ancestors are present`() {
        val result = project(mail(3, refs = listOf("<m1@example.test>", "<m2@example.test>"), reply = listOf("<m2@example.test>")),
            mail(2, reply = listOf("<m1@example.test>")), mail(1))
        assertEquals(listOf(1L, 2L, 3L), result.single().bubbles.map { it.mail.localId })
    }

    @Test
    fun `two copies with conflicting parent headers cannot merge their parents`() {
        val result = project(mail(1), mail(2), mail(3, refs = listOf("<m1@example.test>")),
            mail(4, msgId = "<m3@example.test>", refs = listOf("<m2@example.test>")))
        assertEquals(listOf(1, 1, 1), result.map { it.bubbles.size })
        assertEquals(setOf(3L, 4L), result.first().bubbles.single().sourceIds)
    }
}
