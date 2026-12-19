package net.thunderbird.app.common.mavismail

import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message.RecipientType
import com.fsck.k9.mail.internet.MimeUtility
import com.fsck.k9.mailstore.LocalFolder
import com.fsck.k9.mailstore.LocalStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.common.mail.Flag

/**
 * Deliberately not connected to the preview, app startup, or DI. Caller owns the existing open store
 * and must produce the keys from a bounded Inbox/Sent listing for the same already-selected account.
 * No getter may create a store: LocalStoreProvider can create or upgrade a database, so don't call it here.
 */
internal suspend fun readThunderbirdLocalChat(
    alreadyOpenStore: LocalStore,
    account: LegacyAccount,
    peer: String,
    keys: Collection<LocalChatMessageKey>,
): LocalChatSnapshot = withContext(Dispatchers.IO) {
    if (!account.isFinishedSetup) return@withContext LocalChatSnapshot.Empty
    val folders = setOfNotNull(account.inboxFolderId, account.sentFolderId) -
        setOfNotNull(account.draftsFolderId, account.trashFolderId, account.spamFolderId)
    val scope = LocalChatScope(
        account = account.id.toString(),
        folders = folders,
        ownAddresses = account.identities.mapNotNull { it.email }.toSet() + account.email,
        peer = peer,
    )
    val localFolders = mutableMapOf<Long, LocalFolder>()
    readLocalChatSnapshot(scope, keys) { key ->
        val folder = localFolders.getOrPut(key.folderId) { alreadyOpenStore.getFolder(key.folderId) }
        if (folder.accountId != account.id) return@readLocalChatSnapshot null
        // getMessage(rowId) uses the local database and parses stored envelope/headers, with no FetchProfile.BODY call.
        val message = folder.getMessage(key.rowId) ?: return@readLocalChatSnapshot null
        val currentKey = LocalChatMessageKey(
            message.folder.accountId.toString(),
            message.folder.databaseId,
            message.databaseId,
            message.uid.orEmpty(),
        )
        if (currentKey != key || message.isSet(Flag.DELETED)) return@readLocalChatSnapshot null
        val rawFrom = message.getHeader("From").singleOrNull() ?: return@readLocalChatSnapshot null
        val from = Address.parse(MimeUtility.unfold(rawFrom)).singleOrNull()?.address
            ?: return@readLocalChatSnapshot null
        val to = message.getRecipients(RecipientType.TO) + message.getRecipients(RecipientType.CC)
        LocalChatEnvelope(
            key = currentKey,
            headers = LocalChatHeaders(
                messageId = message.getHeader("Message-ID").asList(),
                references = message.getHeader("References").asList(),
                inReplyTo = message.getHeader("In-Reply-To").asList(),
            ),
            from = from,
            recipients = to.mapTo(mutableSetOf()) { it.address },
            subject = message.subject.orEmpty(),
            date = (message.sentDate ?: message.internalDate)?.time ?: 0L,
            unread = !message.isSet(Flag.SEEN),
        )
    }
}
