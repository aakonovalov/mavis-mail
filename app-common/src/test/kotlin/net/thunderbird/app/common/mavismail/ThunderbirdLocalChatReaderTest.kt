package net.thunderbird.app.common.mavismail

import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message.RecipientType
import com.fsck.k9.mailstore.LocalFolder
import com.fsck.k9.mailstore.LocalMessage
import com.fsck.k9.mailstore.LocalStore
import kotlinx.coroutines.test.runTest
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountIdFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever

class ThunderbirdLocalChatReaderTest {
    private val accountId = AccountIdFactory.of("00000000-0000-4000-8000-000000000001")
    private val me = "owner@example.test"
    private val peer = "peer@example.test"
    private val inboxId = 10L
    private val key = LocalChatMessageKey(accountId.toString(), inboxId, 101L, "21")
    private val account = mock<LegacyAccount> {
        on { id } doReturn accountId
        on { email } doReturn me
        on { isFinishedSetup } doReturn true
        on { inboxFolderId } doReturn inboxId
        on { sentFolderId } doReturn 20L
        on { draftsFolderId } doReturn 30L
        on { identities } doReturn emptyList()
    }

    @Test
    fun `only local headers read from authorized inbox without body or flag mutation`() = runTest {
        val store = mock<LocalStore>()
        val folder = mock<LocalFolder> {
            on { accountId } doReturn this@ThunderbirdLocalChatReaderTest.accountId
            on { databaseId } doReturn inboxId
        }
        val message = mock<LocalMessage> {
            on { databaseId } doReturn key.rowId
            on { uid } doReturn key.uid
            on { getFolder() } doReturn folder
            on { getHeader("From") } doReturn arrayOf("Fixture Peer <$peer>")
            on { getHeader("Message-ID") } doReturn arrayOf("<known@example.test>")
            on { getHeader("References") } doReturn emptyArray()
            on { getHeader("In-Reply-To") } doReturn emptyArray()
            on { getRecipients(RecipientType.TO) } doReturn arrayOf(Address(me))
            on { getRecipients(RecipientType.CC) } doReturn emptyArray()
            on { isSet(Flag.SEEN) } doReturn false
        }
        whenever(store.getFolder(inboxId)).thenReturn(folder)
        whenever(folder.getMessage(key.rowId)).thenReturn(message)

        val result = readThunderbirdLocalChat(store, account, peer, listOf(key, key.copy(folderId = 30L)))
        assertEquals(listOf("<known@example.test>"), result.rows.map { it.messageId })
        assertTrue(result.rows.single().unread)
        assertTrue(result.rows.single().plainText.isEmpty())
        assertEquals(key, result.sourceKeys[101L])
        verify(store).getFolder(inboxId)
        verifyNoMoreInteractions(store)
        verify(folder).getMessage(key.rowId)
        verify(message, never()).setFlag(any(), any())
        verify(message, never()).setFlagInternal(any(), any())
    }

    @Test
    fun `unconfigured account and unrelated request cannot open any store folder`() = runTest {
        val store = mock<LocalStore>()
        val unfinished = mock<LegacyAccount>()
        assertTrue(readThunderbirdLocalChat(store, unfinished, peer, listOf(key)).rows.isEmpty())
        assertTrue(readThunderbirdLocalChat(store, account, peer, listOf(key.copy(account = "other"))).rows.isEmpty())
        verifyNoInteractions(store)
    }
}
