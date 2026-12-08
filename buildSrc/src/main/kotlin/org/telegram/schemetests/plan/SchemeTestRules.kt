package org.telegram.schemetests.plan

import org.telegram.schemetests.tl.TlName

/** What the scheme tests cover. */
class SchemeTestRules(
    /**
     * Types stored in the local database. Their constructors from old layers stay testable:
     * every legacy constructor reachable from one of these types gets a model and a test.
     */
    val databaseTypes: Set<String>,
    /** Types without tests: server-only, bot-only, or not implemented on the client. */
    val ignoredTypes: Set<String>,
    /** type -> its constructors without tests. */
    val ignoredConstructors: Map<String, Set<String>>,
) {
    fun isTested(name: TlName): Boolean {
        return name.type !in ignoredTypes && name.predicate !in ignoredConstructors[name.type].orEmpty()
    }

    companion object {
        val Default = SchemeTestRules(
            databaseTypes = setOf(
                "Message", "StoryItem", "Theme",
                "Chat", "User",
                "UserFull", "ChatFull",
                "StarsTransaction", "StarGift",
                "SavedStarGift", "InputStorePaymentPurpose", //, "ChatTheme"
                "ForumTopic", "EphemeralMessage"
            ),
            ignoredTypes = setOf(
                "True",
                "Vector t",
                "smsjobs.Status",
                "smsjobs.EligibilityToJoin",
                "SmsJob",

                "InputMessage",
                "BotBusinessConnection",
                "BotCommandScope",
                "CdnConfig",
                "CdnPublicKey",
                "InputBotInlineMessage",
                "InputBotInlineResult",
                "InputBusinessAwayMessage",
                "InputBusinessGreetingMessage",
                "RequestedPeer",
                "SavedContact",
                "messages.BotPreparedInlineMessage",
                "bots.BotInfo",
                "AutoSaveException",
                "AutoSaveSettings",
                "account.AutoSaveSettings",
                "account.Takeout",
                "InputClientProxy",
                "InputStarsTransaction",
                "InputStickerSetItem",
                "bots.AccessSettings"
            ),
            ignoredConstructors = mapOf(
                "Update" to setOf(
                    "updateAutoSaveSettings",
                    "updateBotBusinessConnect",
                    "updateBotCallbackQuery",
                    "updateBotChatBoost",
                    "updateBotChatInviteRequester",
                    "updateBotDeleteBusinessMessage",
                    "updateBotEditBusinessMessage",
                    "updateBotInlineQuery",
                    "updateBotInlineSend",
                    "updateBotMessageReaction",
                    "updateBotMessageReactions",
                    "updateBotNewBusinessMessage",
                    "updateBotPrecheckoutQuery",
                    "updateBotShippingQuery",
                    "updateBotStopped",
                    "updateBotWebhookJSON",
                    "updateBotWebhookJSONQuery",
                    "updateBusinessBotCallbackQuery",
                    "updateChatParticipant",
                    "updateInlineBotCallbackQuery",
                    "updatePtsChanged",
                    "updateSmsJob",
                    "updateBotGuestChatQuery",
                    "updateBotStarsSubscription"
                ),
                "MessageAction" to setOf(
                    "messageActionRequestedPeerSentMe",
                    "messageActionSecureValuesSentMe"
                ),
                "InputFileLocation" to setOf(
                    "inputTakeoutFileLocation",
                    "inputPhotoLegacyFileLocation"
                ),
                "InputPaymentCredentials" to setOf("inputPaymentCredentialsApplePay"),
                "InputStickerSet" to setOf("inputStickerSetAnimatedEmojiAnimations"),
                "InputWebFileLocation" to setOf("inputWebFileAudioAlbumThumbLocation"),
                "InputInvoice" to setOf("inputInvoiceBusinessBotTransferStars"),
                "InputBotInlineMessageID" to setOf("inputBotInlineMessageID64"),
                "InputPasskeyCredential" to setOf("inputPasskeyCredentialFirebasePNV"),
                "InputRichMessage" to setOf("inputRichMessageHTML", "inputRichMessageMarkdown"),
                "SendMessageAction" to setOf("inputSendMessageRichMessageDraftAction"),
            ),
        )
    }
}

