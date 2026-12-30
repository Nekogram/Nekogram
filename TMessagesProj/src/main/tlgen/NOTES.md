# Migration to tlgen: history and findings

The history of the generated classes: what was moved, how it was compared and what changed in the behaviour. See `README.md` for the
language and the workflow, `REPORT.md` for the classification of the hand-written classes.

## Classes of all methods (2026-12-23)

899 of the 926 methods of layer 239 are generated, 3 of the others have hand-written classes, the rest need types that Java
does not have (and `account.deleteAccount`, used with its old id). At first the build took all methods of
the actual layer; since then `methods.tlgen` lists them with their ids. The generated methods were compared with the
hand-written methods with the same constructor id (836 of them; 72 methods had no class): the params, their order and
types on the wire are the same except for two mistakes of the hand-written code (`TL_account.confirmBotConnection`,
`TL_messages_getSearchResultsCalendar`, see the table of problems). What differs is who sets the bits of flags, see
"Bits the caller has to set" in `README.md`. `TL_messages_sendMessage` and `TL_messages_sendMedia` also have a guard that
never sends an ephemeral message (`ephemeralReceiverBotId`) to the chat; the generated classes did not have it. Also found:

- `TL_bots.getBotInfo` parses the response as `BotInfo`, the scheme returns `bots.botInfo`, which has no Java class (nothing
  uses the method, it is not generated until the class is added);
- `TL_messages_deleteQuickReplyShortcut` parsed `Updates`, the scheme returns `Bool` (replaced with the generated one, see below).

### Hand-written methods replaced with the generated ones (2026-12-23)

798 methods first became empty subclasses under their old names, `TL_x extends TLMethod_x {}`. The callers did not change,
except for the last 25 methods. Then the subclasses were removed and the callers moved to `TLMethod_x`
(`Tools/tl_method_names.py`): with the names replaced, the bytecode of all other classes of `TMessagesProj` is the same as before. Only
`FileLog` was changed by hand: it skipped `upload.getFile` and `upload.getWebFile` by the name of the class. The
protocol log now shows the new names (`TLMethod_messages_getHistory`).

The first 679 (619, then 31 and 29 more) were chosen by the compiled code, not by the text:
the fields with their order, types and initial values, `constructor`, `serializeToStream` and the response of both
classes have the same bytecode. The superclass differs, `TLMethod<T>` instead of `TLObject` in most of them. Accepted
differences: 4 methods declared the fields in another order (only the protocol log may show it), 3 declared `constructor`
without `final`, with the same value.

- After the replacement no other class of `org.telegram.tgnet` changed its bytecode, and the scheme tests are the same.
  They cover only constructors of types; methods have never been in them.
- 29 of them have another bytecode and were read one by one: 11 call the same inherited `TLdeserialize` through another
  class of the family; the others set the same bits in another order or with `flags | 1` instead of `setFlag`, have two
  `if` with the same bit in a row, or call `Vector.serialize` with `writeInt32` instead of `serializeInt`.
- All the replaced methods were also run on the JVM next to the hand-written ones with random fields and flags: the calls
  of the stream and the `flags` after writing are the same.
- `TL_channels_toggleJoinRequest.flags` was private and became public.

94 more have another code but write the same in every place of the app that creates them:

- 32 differ in form only: `flags` was a local variable (now a public field), `if (x != null)` instead of a check of the bit,
  a narrower or wider type of a field.
- In 62 the caller had to set the bit of an optional object, string or vector; the generated class sets it with
  `!= null` and clears it for `null`. All the places that write these fields were found in the bytecode of the module and
  read: the field and the bit are always set together. The callers still set the bits, which is harmless now.
  A `null` string with its bit was sent as an empty one, now the param is dropped: no caller has such a `null`.
- 5 of the 62 had no field for a param of the scheme (`noforwards`, `exclude_hosted`, `compare_stories`, `text_color`,
  `allow_paid_floodskip`); it is `false` or `null` and its bit was never set.
- The JVM check was repeated with the bits following the fields, as the callers set them: the same calls of the stream.
- Methods of old layers that nothing called were deleted: `TL_auth_signInOld`, `TL_messages_sendInlineBotResult_layer199`,
  `TL_messages_editMessage_layer226`, `TL_messages_sendMultiMedia_layer199` and 13 more whose id is not in the actual layer
  (`messages.getAllChats`, `upload.getFileHashes` with an old id, `messages.getShareTheme`, ...). A request is never read back, so an old one
  without callers is dead code; an old constructor of a type may still be in the local database.

12 more needed small edits of the callers, so that the requests stay the same:

| Method | Edit |
|---|---|
| `payments.getStarsTransactions` | the field had `limit = 50`: `StarsController` and `BotStarsController` set it |
| `feed.getHiddenChannels` | the field had `offset = ""`: `NewsSettingsActivity` sets it |
| `bots.deletePreviewMedia` | the field had `lang_code = ""`: `StoriesController` sets it |
| `bots.getPreviewInfo`, `addPreviewMedia`, `editPreviewMedia`, `reorderPreviewMedias` | the same initial value, but all callers set the field: no edits |
| `messages.exportChatInvite` | `LinkEditActivity` leaves an empty `title` as `null` |
| `stories.getStoryReactionsList` | `SelfStoryViewsPage` leaves the first `offset` as `null` |
| `stories.getStoryViewsList` | `SelfStoryViewsPage` leaves an empty `q` as `null` |
| `phone.createGroupCall` | `VoIPService` sets the new field `rtmp_stream` instead of the bit |
| `channels.searchPosts` | `PostsSearchContainer` sends `""` for the news: `null` would drop the param |

Checked on the JVM: the hand-written class filled as the old caller did it against the generated one filled as the new
caller does it, for every branch of the callers.

13 more differed in names and in members that nothing used:

- Renamed fields, the callers follow: `channels.toggleViewForumAsMessages` (`channel`), `messages.sendPaidReaction` and
  `messages.togglePaidReactionPrivacy` (`isPrivate`), `channels.updatePaidMessagesPrice` (`broadcast_messages_allowed`),
  `stories.getAllStories` (`hidden`). `messages.markDialogUnread` and `messages.getDialogUnreadMarks` (`parent_peer`):
  nothing used the field.
- Unused members are gone: two fields of `contacts.getBirthdays`, `readParams` of `users.getRequirementsToContact` and
  `account.updateWebBrowserSettings`.
- `phone.createConferenceCall`: `join` shares its bit with other params, so the generated class does not set the bit from
  it. Nothing sets `join`; code that needs it has to set `FLAG_3` too.
- `messages.deleteQuickReplyShortcut` parses `Bool` as in the scheme, not `Updates`. Its response is not used.
- `messages.getSearchResultsCalendar` **changes the request**: the hand-written class wrote `filter` before
  `saved_peer_id`, the scheme has them the other way round: the server answered `PEER_ID_INVALID`, now the calendar loads.
  It matters only with `saved_peer_id` (the calendar of a chat
  inside Saved Messages); without it the bytes are the same.

The other 12 write the same on the JVM with random values of all fields.

The other methods differ in initial values, names of fields, types, extra members or in what the callers do.

### Methods with ids of old layers (2026-12-23)

24 hand-written methods had an id that is not in the actual layer. 18 of them moved to the actual methods, so **these requests
change**. The server answers by the layer of the connection, not by the id: the first four already parsed the new type of
the response.

| Method | What changed since the old id | Callers |
|---|---|---|
| `channels.inviteToChannel`, `messages.addChatUser`, `messages.createChat` | the response (layer 177) | - |
| `messages.importChatInvite` | the response (226) | - |
| `messages.uploadMedia` | optional `business_connection_id` (177) | - |
| `updates.getDifference` | optional `pts_limit`, `qts_limit` (159), a new id (221) | - |
| `account.uploadWallPaper` | `for_chat` (158) | - |
| `bots.checkUsername` | `additional` (230) | - |
| `account.getTheme` | no `document_id` (148) | `Theme` no longer sends it: it compares the documents itself |
| `account.installTheme` | `format` has its own bit, optional `base_theme` (134) | the bit is not set by hand |
| `account.createTheme`, `updateTheme` | `settings` is a vector (134) | one element. `ThemeSetUrlActivity` filled `document` without its bit: removed, it was never sent |
| `langpack.getLanguages`, `getLangPack`, `getStrings` | `lang_pack` (85) | `"android"`, the same as in `initConnection`, where the server took it from |
| `messages.getMessages`, `channels.getMessages` | `Vector<InputMessage>` instead of `Vector<int>` (75) | `MessagesController.getInputMessage(s)`; new types `TLRPC.InputMessage` |
| `channels.getFutureCreatorAfterLeave` | is `messages.getFutureChatCreatorAfterLeave` with `peer` (223) | |

`getInputMessages` makes a copy: `MessagesController.reloadMessages` filled its list after it was given to the request, now
the request is made after that.

Checked on the test server: the same requests with the old and with the new id, one after another, get the same answers or
the same errors.

2 still send the ids of old layers, because the actual method was not seen working:

- `account.deleteAccount` (a check deletes the account) and `channels.editCreator`, now `messages.editChatCreator` (only the
  answer to an empty password was checked, a transfer was not) are generated with `method deprecated`:
  `TLMethod_account_deleteAccount_layer142`, `TLMethod_channels_editCreator_layer222`. The requests are the same as before.
  The actual `account.deleteAccount#a2c0cf74` is not listed, nothing uses it.

`messages.reportReaction` moved to the actual method on 2026-12-27, the old id was rejected (`INPUT_METHOD_INVALID`). It works only in
public supergroups: in a private supergroup and in a private chat the test server answers `PEER_ID_INVALID`, for a message without
reactions `MSG_ID_INVALID`. A basic group gave `PEER_ID_INVALID` as well in an earlier check.

2 stay as they are: `messages.sendEncryptedMultiMedia` is a local container that is never sent, and
`messages.getStatsURL` is in no scheme and is called only by the statistics mode of `WebviewActivity`, which nothing opens.

`TL_messages_getBotWidgetQueryAnswer_layer233`, the fallback for a server without `query_type`, is removed: the client keeps
the scheme of the actual layer and does not handle `INPUT_METHOD_INVALID`.

### Methods with native buffers (2026-12-23)

`upload.saveFilePart`, `upload.saveBigFilePart`, `messages.sendEncrypted`, `sendEncryptedFile` and `sendEncryptedService`
have `type ... NativeByteBuffer` in `methods.tlgen`. Their fields, `serializeToStream` and the response have the same bytecode as
the hand-written classes. `freeResources()` of the three encrypted ones also checks `disableFree` now; the app sets it only
for responses of downloads.

### Methods with directives (2026-12-23)

26 more methods are generated. What the callers rely on is kept with directives:

- `init` for an optional vector that callers fill with `add` (`messages.search`, `messages.editMessage`, `stories.sendStory`, ...);
- `manual` for the bits that only callers set. `messages.sendInlineBotResult` fills `send_as` without its bit, so it is still
  not sent;
- `flag` for bits with another condition: `messages.saveDraft`, `payments.getUnlistedStarGifts`,
  `payments.getResaleStarGiftsMerged`, and `messages.search`, which always sends an empty `saved_reaction`;
- `deserializer` and `read` for the requests stored in the database: `messages.deleteMessages`,
  `channels.deleteMessages`, `messages.deleteScheduledMessages`;
- `custom` for `wallet.sendTransfer` (hashes for the client) and `chatlists.editExportedInvite`: `revoked` goes to bit 0, which the
  scheme does not have.

Their bytecode was compared with the hand-written classes: the requests are the same except `account.confirmBotConnection`, which
had no constructor id. `messages.editInlineBotMessage`, `bots.getBotInfo` and `payments.getOnrampBaseCurrencies` have no
callers; nothing of the old classes had to be kept for them.

12 methods were still hand-written then. The first 8 also had an unused generated twin, removed from `methods.tlgen` so that nobody
takes it by mistake:

- `payments.changeStarsSubscription`, `messages.getForumTopics`, `phone.toggleGroupCallSettings`, `stories.startLive`,
  `wallet.tonConnectGetPending`: a `Boolean` or `Long` field where `null` means that the param is not sent. Generated since
  2026-12-27, see [below](#boxed-params-2026-12-27);
- `messages.sendMessage`, `messages.sendMedia`: the guard of ephemeral messages;
- `ephemeral.editMessage`: extends the class of `messages.editMessage`, the sending code works with both through it;
- `messages.getStatsURL`, `messages.sendEncryptedMultiMedia`: see
  [above](#methods-with-ids-of-old-layers-2026-12-23).

### Methods of the standalone app (2026-12-24)

The 7 methods of `smsjobs` are generated in `TMessagesProj_AppStandalone`, see "Methods and types of one app" in `README.md`. Before, they were
hand-written there, and 4 of them were also in the list of `TMessagesProj`, unused. `TL_smsjobs` moved to `org.telegram.tgnet.tl`,
only its types are left, they got `TLdeserialize`. The requests and the parsed answers were compared with the old classes on the JVM:
the bytes are the same. An answer with an unknown constructor is now logged as for other methods, it was silently `null`.
`TL_updateSmsJob` was hand-written then; since 2026-12-27 it is generated in `TMessagesProj` with the other updates.

### `boxed` params (2026-12-27)

`payments.changeStarsSubscription`, `messages.getForumTopics`, `phone.toggleGroupCallSettings`, `stories.startLive` and
`wallet.tonConnectGetPending` are generated with `boxed`. On the JVM the old and the new classes write the same bytes for all 165
combinations of absent, zero and other values. Two differences, no caller depends on them:

- `stories.startLive`: the bits of `caption` and `entities` were left to the caller, now they follow the fields. Its only caller uses
  neither, `entities` is `null` instead of an empty list.
- `flags` is a private field, it was a local variable in three of them.

5 methods are still hand-written: `messages.sendMessage`, `messages.sendMedia`, `ephemeral.editMessage`, `messages.getStatsURL`,
`messages.sendEncryptedMultiMedia`.

`type` for a number, a string, a `Bool` or a `true` param was silently ignored or gave Java code that does not compile, now it is an error.

### No untyped methods (2026-12-23)

`TLObject.deserializeResponse` is removed, only `TLMethod<T>.deserializeResponseT` is left, and `sendRequest` takes `TLMethod<?>`:
an object that is not a request does not compile. Before, its response was silently `null`.

- 19 generated methods became typed: `Vector<int|long|string>` and the generic `invokeWith*`.
- 13 hand-written ones as well: `messages.sendMessage`, `messages.sendMedia`, `messages.getStatsURL`,
  `messages.sendEncryptedMultiMedia`, `messages.reportReaction`, `payments.changeStarsSubscription` and `TL_smsjobs`.
- Variables, params and lists of requests are `TLMethod<?>` instead of `TLObject`; the bytecode of their code is the same except for
  the type.
- `Vector.TLDeserializeLong` read `int`s instead of `long`s and returned `Vector<Vector.Int>`. Now it is `Vector<Vector.Long>`. No
  caller used such a response (`photos.deletePhotos`, `messages.receivedQueue`).

### Private flags (2026-12-23)

The flags word of a generated method is `private`: 221 methods. 64 have `public flags`, because the app sets or reads
the bits. `auth.importBotAuthorization` is not one of them, its `flags` is an `int` param of the scheme.

- At first 114 methods needed `public flags`. In 50 of them the app set only the bits that the class sets anyway. These
  140 lines are removed: the class sets or clears such a bit before writing, so the value of the caller is never used.
- Nothing changed in the requests: the bytecode differs only in the modifier of the field and in the removed lines.
- 14 methods with private flags have params whose bit only the caller can set. Nobody gives these params a value
  (`ephemeral.sendMessage` only gets `query_id = 0`, the default).
- `FileLog` took the public fields only; now it also takes the private `flags` of a `TLMethod`.

### `manual` in methods (2026-12-23)

`manual` is left for one param of one method, it was in ten methods. The caller set the other bits exactly when it filled the
param, so the default condition `p != null` gives the same request, and the app does not write these bits any more (24
places). Some of these params are never filled (`ref`, `reply_markup` of `editMessage`, `media` of `saveDraft`).

- `messages.sendInlineBotResult` keeps `manual send_as`: the app fills `send_as` without its bit, so it is not sent. The
  default would start to send it.
- `TL_ephemeral.TL_editMessage` is not affected: it has its own `flags` and `serializeToStream`.

## `TLRPC.Update` in `classes.tlgen` (2026-12-27)

`type Update` lists all 184 constructors of layer 239: 161 generated and 23 not parsed by the app (`ignore`). The generated ones
replaced the classes of `tl/TL_update.java`, first the 14 that the app does not mention, then the other 141, and 7 classes of
other files (`TL_stories`, `TL_bots`, `TL_account`, `TL_agent`, `TL_smsjobs`). The mentions got the new names with
`Tools/tl_method_names.py`.

Each class was compared with the hand-written one before it was deleted: the same fields, types and initial values, and at least
1000 random objects are read and written the same way, with optional numbers present and absent. The parser gives the same
classes as before for all 306 ids checked, except `updateSmsJob` and the seven deleted classes, see below.

- `TL_update.java` is deleted with its last seven classes: `TL_updateUserPhoto` (layers 133-150), `TL_updateGroupCall_layer216`
  (196-216) and five with ids that are in no scheme: `TL_updateTranscribeAudio`, `TL_updateBotSubscriptionExpire`,
  `TL_updateBotWidgetQuery_layer233`, `TL_updateInlineBotWidgetQuery_layer233`, `TL_updateBotWidgetCopyQuery_layer233`. The server sends the
  updates of the layer of the client and the app does not store updates, so constructors of old layers are not needed here, unlike
  in the types that are stored in the database. Such an id is an unknown constructor now.
- `updateSmsJob` was parsed only by the standalone app, through `ApplicationLoader.parseTLUpdate`. Now it is parsed in every
  app and `parseTLUpdate` is removed; only the standalone app handles it (`ApplicationLoader.processUpdate`). It got a scheme test.
- The writer sets the bits of optional params by the fields, the hand-written classes left them to the caller. The app does not write
  updates anywhere: they are only read, or created and handled.
- `updatePinnedForumTopic`, `updateSentWalletTransaction` and `updateWalletGaslessInfo` had `flags` in a local variable, now it is a field.

- The parent is generated too, `TLGen_Update` replaced `TLRPC.Update` in the whole app. At first the hand-written parent called a
  generated factory, so that the constructors could be moved one by one. An unknown id is logged as `in Update`, it was
  `in org.telegram.tgnet.TLRPC$Update`.

## `final` classes and private flags of constructors (2026-12-27)

All the classes of `methods.tlgen` and `classes.tlgen` are `final`, except the abstract parents of types and `messages.editMessage`
(`open method`), which `TL_ephemeral.TL_editMessage` extends.

`flags` of the constructors is private too: 48 of the 51 updates that have it. The app used the bits in 15 places:

- `updatePinnedDialogs`, `updatePinnedForumTopics`: `order != null`. The `init` of an empty list is removed, it hid whether the list came.
- `updatePeerWallpaper`: `wallpaper != null`; `updateReadChannelDiscussionInbox`: `broadcast_id != 0`.
- `updateChannelTooLong`: `pts == 0`, a channel has no such pts.
- `updateGroupCall`: the app set the bit of `peer` in an update that it creates and does not write, nobody read it.
- `public flags`: `updateEditForumTopic` (`icon_emoji_id` = 0 removes the icon, `closed` and `hidden` are `Bool`),
  `updateWebBrowserException` (`Bool`), `updateServiceNotification` (a message with `inbox_date` = 0 gets the current time).

`FileLog` takes the private flags of every `TLObject` now, not only of a `TLMethod`.

## Types of responses (2026-12-27)

`messages.ChatFull` and `users.UserFull` are the first types with one constructor: `TLGen_messages_ChatFull` and `TLGen_users_UserFull`
replaced `TL_messages_chatFull` and `TL_users_userFull`. They are wrappers with the lists of chats and users; `ChatFull` and `UserFull`
inside them stay hand-written. The bytecode of `readParams`, `serializeToStream` and of the constructor is the same as in the
hand-written classes. An unknown id is logged with the name of the constructor, `in users.userFull`.

Then `premium.BoostsList`, `premium.BoostsStatus`, `premium.MyBoosts`, `stats.MegagroupStats`, `stats.PollStats` and
`stats.PublicForwards`:

- `premium.boostsStatus` keeps the empty list of `prepaid_giveaways` (`init`), the app reads it without a check. `my_boost_slots` is
  `null` when it did not come, nobody reads it.
- `my_boost` and `my_boost_slots` share a bit, so the writer leaves it as it was read; the hand-written class set it by `my_boost`.
  The app changes neither.
- `stats.publicForwards`: the app takes `next_offset` as it is instead of checking its bit.
- `types.tlgen` got `Boost`, `MyBoost`, `PrepaidGiveaway` and `StatsPercentValue`.

Then the other 25 types of `messages` that fit. The app never touched their flags, so only names changed in it.

- `messages.exportedChatInvites`: `invites` is a list of `TL_chatInviteExported`, it was a list of `ExportedChatInvite`. The same method
  reads the items.
- `messages.webPage`: `chats` and `users` are empty lists before reading, they were `null`.
- `messages.composedMessageWithAI`, `messages.historyImportParsed`: the writer sets the bit of the optional param by its value.

`TL_smsjobs` is deleted, its three types are generated in the standalone app (`classes.tlgen` of the module): `TLGen_SmsJob`,
`TLGen_smsjobs_EligibilityToJoin` and `TLGen_smsjobs_Status`. `terms_of_use` is `terms_url` now, as in the scheme. The app keeps
`smsjobs.status` in its settings: the bytes are the same for all combinations of the bits, so a saved status is still read. The scheme
tests never covered these types, the app of the tests does not have them.

Then 89 more types of all namespaces, those for which only the names change in the app. The readers are the same as the hand-written
ones. What differs:

- `payments.savedInfo`, `payments.suggestedStarRefBots`, `bots.popularAppBots`, `stories.foundStories`, `webViewMessageSent`: the writer
  sets the bit of the optional param by its value.
- `wallet.transactions`, `wallet.nftItems`, `wallet.existingBalance`: `flags` is a field, it was a local variable.
- `onrampAvailability`: the writer checks the bit of `state`, it checked `state` for `null`. The bit is set by the same condition before.
- `wallet.tonConnectPending`: its method `wallet.tonConnectGetPending` was hand-written then and returned the generated class.

6 types are left, returned only by methods, with one constructor whose id never changed:

- `payments.UniqueStarGiftValueInfo`, `payments.SavedStarGifts`, `feed.ForYouFeed`: the app reads their `flags`.
- `account.ResolvedBusinessChatLinks`, `payments.ValidatedRequestedInfo`: an optional list is created empty, a generated one is `null`.
- `payments.StarGiftUpgradeAttributes`: the list is read with `exception = false`, a generated reader passes `exception`.

## One line for a type with one constructor (2026-12-27)

`type users.UserFull { constructor users.userFull#3b6d152e }` is `constructor users.userFull#3b6d152e` now: 122 types took 3 lines each and an
empty one. The generated code did not change. A new word (`single type ...`) is not needed: the scheme knows the type, and the line looks
like the one of a method.

## Responses with several constructors (2026-12-27)

84 types are returned only by methods and have several constructors, 49 of them have `...NotModified`. `NotModified` types that are not
only responses: `BotApp`, `StarGiftAuctionState`, `WebPage`, `messages.StickerSet`.

- **37 types** (118 classes, 21 types with `NotModified`): the parent has no fields, the app neither creates nor stores them, all ids are actual,
  the readers and writers are the ones of the scheme for `tlgenAnalyze`. **35 are moved** (111 classes), only the names changed in
  the app. All constructors were read by the id and written with every combination of the bits by the old and the new classes, the
  results are equal. The only difference is `account.chatThemes`: its lists are empty before reading, they were `null`, and the writer
  sets the bit of `next_offset` by its value. 2 are left: `UrlAuthResult`, the app reads `flags`, and an optional list is created
  empty; `help.DeepLinkInfo`, the same about the list.
- **19 types**: the same, but fields are declared in the parent; a generated parent has only the ones listed with `shared`.
  - **8 are moved**, only the names changed in the app: it always casts to the constructor. `messages.ExportedChatInvite`,
    `messages.FavedStickers`, `messages.FoundStickers`, `messages.SavedGifs`, `messages.StickerSetInstallResult`,
    `payments.StarGiftCollections`, `stories.Albums`, `users.SavedMusic`. `NotModified` objects have lost the fields that are not in
    the scheme. `messages.foundStickers` has `public flags`: `next_offset` is a number and may be 0.
  - **11 are moved with `shared`**: the app reads the fields through the parent. `contacts.Blocked`, `contacts.Contacts`,
    `messages.Chats`, `messages.DhConfig`, `messages.SentEncryptedMessage`, `messages.WidgetPublicData`, `payments.PaymentReceipt`,
    `updates.Difference`, `users.Users`; `channels.ChannelParticipants` (`SelectChatUserSheet`) and `ephemeral.WelcomeMessages`
    (`MessagesController.loadMessages`) do it without naming the parent, in a lambda of `sendRequestTyped`: a search by the name does
    not find it, only the compiler does. `shared` lists all the fields of the hand-written parents except `flags`, so the objects are the same.
    `messages.sendEncryptedMultiMedia`, a hand-written method, returns the generated class. The writer of `payments.PaymentReceipt`
    sets the bits of `photo`, `info` and `shipping` by their values.
- **28 types** are created by the app, read from the database or the settings, or have classes of old layers or methods of their own:
  `messages.Messages`, `messages.Dialogs`, `help.AppConfig`, `upload.File`, `EmojiList`, ... One by one, the old classes stay. 9 of them
  moved on 2026-12-28.

## Names of the methods in the logs (2026-12-27)

`TLMethod.getName()` is generated from the scheme and written by hand in the hand-written methods. `req ->` lines, the `_` property and
`TLMethod.toString()` use it, so R8 may rename the classes of `org.telegram.tlgen`. Names of two ids are not in the schemes and are taken
from their classes: `messages.getStatsURL#812c2ae6`, `messages.sendEncryptedMultiMedia` (a local request).

Generated classes of types would need a name of their own in the log as well: their class names are not kept.

## Enums (2026-12-27)

`enum` in `classes.tlgen` makes one Java enum of a type whose constructors have no params. 15 hand-written families became enums, 105
constructors: `AttachMenuPeerType`, `auth.CodeType`, `BaseTheme`, `InlineQueryPeerType`, `InputPrivacyKey`, `PrivacyKey`, `ProfileTab`,
`ReactionNotificationsFrom`, `ReportReason`, `SimBindPrompt`, `SimMatchStatus`, `storage.FileType`, `TopPeerCategory`, `VideoMessageShape`,
`WalletStakingAction`. Their uses were `instanceof` and `new`, one comparison of `getClass()` (`RoundVideoDisplayLog`) and
`getClass().getSimpleName()` in the throttle key and the logs of `SimBindController`: the class of an enum is the same for all its
constants, so the key had stopped telling the SIM states apart until it was fixed. The compiler finds neither.

- The bytes are the same as with the hand-written classes: every constructor, an unknown id, every class with such a param written and read back,
  the buttons of layers 223 and 228, the 10 versions of `userFull` and `channelFull` with `main_tab`.
- `WalletStakingAction` had `equals` by the class, the same as `==` of the constants.
- The logs have `"baseThemeDay"` instead of `{"_": "TLRPC$TL_baseThemeDay"}`.
- In the scheme tests the enums are wrapped into `TLEnumObject`, the cases are the same.
- `TLMethod<TLEnumObject<...>>` was checked with a changed scheme only: no method except the ones with `Bool` returns such a type.

`storage.FileType` came with the types without old ids (2026-12-28): `upload.file` and `upload.webFile` read it, the app does not use the value.

The last types without params, `SecureValueType` and `Bool`, are in "Bool and SecureValueType".

## Types that are not only responses (2026-12-27)

141 types (204 constructors, 238 classes with the parents): parts of other objects and params of methods. Only names changed in the app.
The criteria:

- the family is ideal for `tlgenAnalyze`, the parent has no fields, all ids are actual and the type never had others;
- the writer sets the same bits as the hand-written one, required lists are created the same way;
- the app does not touch `flags`, does not extend the classes and does not write them to JSON.

`readParams`, `serializeToStream` and the initial values have the same bytecode, except for the order of independent `setFlag` lines. The
old and the new classes gave equal results for every id, unknown ids, objects with random contents and bits, and cut data.

- `TL_videomessage` became empty and is deleted. `InputBusinessGreetingMessage` got `TLdeserialize`, it had none.

What was left of the ideal families is counted in the next section.

## Types without old ids (2026-12-28)

47 types (81 constructors, 98 classes with the parents): ideal for `tlgenAnalyze`, the parent has no fields, all ids are in the actual layer
and the type never had others, so data of old layers in the database cannot have another id. Unlike the 141 types above, they need directives,
are read from the database and the settings or are created by the app; 9 of them are of the 28 types that "Responses with several
constructors" left for later (`help.AppConfig`, `EmojiList`, `AttachMenuBots`, ...).

- 26 types need no public flags: `init` for optional lists that the hand-written classes created empty, `rename` where the field had another name
  (`attestation_object`, `peer`, `storyItem`), `custom` for the fields of `CurrencyRate` that the app fills. `storage.FileType` is an enum.
- 21 types have `public flags`, the app sets or reads the bits.

With the names replaced, the bytecode of all other classes of `TMessagesProj` is the same. In the moved classes the fields, initial values, reading
and writing have the same bytecode, except for:

- `messages.BotApp` got `has_settings`: the hand-written class did not have this param of the scheme. The bit was kept in `flags` and written back, as now.
- `InputFeedPost` got `readParams`: the hand-written constructors had none. The app only sends it.
- `ShareTheme` calls `hasFlag` instead of `flags & 1`. In 3 classes the fields stand in the order of the params.

The old and the new classes gave equal results for every id, unknown ids, objects with random contents and bits, and cut data (except for these
two types). `TL_communities` became empty and is deleted.

What was left after this step is counted in the next section.

## Types with other bits in the writer (2026-12-28)

24 types with one constructor each: `Folder`, `Game`, `MessageViews`, `PaymentRequestedInfo`, `BusinessIntro`, `PageTableCell`,
`StarsTopupOption`, `payments.SavedStarGifts`, ... The same criteria as in the section above, but the hand-written writer did not set the bits
the generated one sets by default.

- `manual` stands for each optional param whose bit the hand-written writer did not set: the bit comes from `readParams` or from the app, and a
  bit without a value fails in the same place as before. Where the app never fills the param of a type it only reads, `manual` can be removed later.
- `flag` is needed twice: `UserWallet` (`public_key` and `state_init` share a bit) and `feed.InterestCategory` (`emoji_document_id != 0`).
- 11 of the types have `public flags`. `custom` keeps the fields the app fills: `hash` of `SavedReactionTag`, the store prices of the stars options.

With the names replaced, the bytecode of all other classes is the same, and so are the fields, initial values, reading and writing of the moved
ones. The old and the new classes gave equal results for every id, unknown ids, objects with random contents and bits, and cut data; only the
name of the type in the error about an unknown id is another one.

What was left after this step is counted in the next section.

## Types with fields in the parent (2026-12-28)

23 types, 60 constructors: `InputGroupCall`, `LangPackString`, `SavedDialog`, `BotApp`, `EmojiGroup`, `StarsTransactionPeer`, `PrepaidGiveaway`,
... The same criteria as in the two sections above, but the hand-written parent declared the params of all its constructors.

- `shared` has only the params that the app reads or sets through the parent, taken from the bytecode (the class of a `getfield` / `putfield`).
  The other ones went to their constructors: `tags` of `messages.SavedReactionTags`, `date` and `boosts` of `PrepaidGiveaway`, every flags word.
- `RestrictionReason` and `StoryFwdHeader` have one constructor, the parent and the child became one class.
  The app created the parent `RestrictionReason` to carry a vCard inside a `User`. Such an object wrote nothing, now it would write itself;
  the list is not written, its bit is not set.
- `manual` keeps the bits of `LangPackString`, `BotApp` and `StoryFwdHeader`; the last one has `public flags`.

With the names replaced, the bytecode of all other classes is the same, reading and writing of the moved ones too, except for the order of two
independent `setFlag` lines in `monoForumDialog`. The old and the new classes gave equal results in the same checks as before.

What was left after this step is counted in the next section.

## Types with a comment or a non-final constructor (2026-12-28)

5 types with one constructor each: `TranscriptionTimestamp`, `BotProfileWidget`, `FeedSourcesSettings`, `MyBoost`,
`StarGiftAttributeCounter`. `tlgenAnalyze` called them borderline only because of a comment or a `constructor` without `final`.

- `manual` keeps the bit of `MyBoost`, `flag` the shared bit of `BotProfileWidget` (`public_data` and its hash).
- The comments about `filter_ids`, `translate_to_lang` and `do_not_translate_langs` moved to `NewsSettings`, which sends them. `offset` of `TranscriptionTimestamp` counts UTF-16 code units.
- `TL_feed` became empty and is deleted.

With the names replaced, the bytecode of all other classes is the same, and so are the fields, initial values, reading and writing of the moved
ones.

What is left of the ideal families without old ids and classes of old layers:

- `AiComposeTone`, which the app extends.

`ButtonType` and `InlineButtonType` stay hand-written: they have the common parent `ButtonTypeProto`, and the buttons of old layers
create them and set their flags.

**91 types** had another id at some layer: only the actual classes exist, but each needs a look for old data in the database. 26 more families
have classes of old layers, `Peer`, `InputPeer` and the actual `UserFull` were the first ones moved.

## Bool and SecureValueType (2026-12-28)

Both are enums now, 15 constructors.

- `Bool` is the response of 239 methods, they are `TLMethod<TLEnumObject<TLGen_Bool>>`. `res instanceof TLRPC.TL_boolTrue` became
  `TLGen_Bool.boolTrue.is(res)`, a new method of `TLEnum`; `Tools/tl_method_names.py` does it. `response instanceof TLRPC.Bool` (`reportNotSpam`, the
  messages of a group call) checks both constants. A `Bool` param was a `boolean` and stays one.
- `PassportActivity` compared `type.getClass()` and kept a list of classes to create a type from; it compares and keeps the constants. With an enum
  the old comparisons would always be true.
- The methods of `TMessagesProj_AppStandalone` return `Bool` too. A module of an app saw only `types.tlgen` of `TMessagesProj`, now the types of its
  `classes.tlgen` as well.
- The log of a response has `boolTrue : {"_":"TLEnumObject","value":"boolTrue"}` instead of `TL_boolTrue : {"_":"TLRPC$TL_boolTrue"}`.

With the replacements turned back, the sources of the app differ from the old ones only in the places above. The responses of all 239 methods and the
classes with a `SecureValueType` gave the same results as before, for every constructor and for unknown ids.

## Types without some constructors (2026-12-28)

`InputBotInlineMessageID`, `InputRichMessage` and `InputWebFileLocation`, 4 constructors. The app does not need the other 4 constructors of the
actual layer (`inputBotInlineMessageID64`, `inputRichMessageHTML`, `inputRichMessageMarkdown`, `inputWebFileAudioAlbumThumbLocation`), they are `ignore`.

- `InputBotInlineMessageID` and `InputRichMessage` had one class, now they have a parent too: the scheme has several constructors.
- `inputRichMessage` has `public flags` and empty lists as initial values: the app sets the bits of `photos`, `documents` and `users`.

With the names replaced, the bytecode of the other classes is the same, and so are the fields, initial values, reading and writing of the moved ones.

## Peer (2026-12-28)

`peerUser`, `peerChat` and `peerChannel` had 32-bit ids up to layer 132, the database still has them. Their classes `_layer131` are replaced with
`upgrade`: an old peer is read by a subclass of the actual class, which has no writer of its own, and written with a 64-bit id.

- Before, a message of an old layer was written back with the bytes it was read from. Now its peers become 64-bit, the id of the message
  itself stays. All 249 readers of `TLRPC.java` and `TL_*.java` read a peer by its id, so both forms can be inside any class.
- 506 classes that contain a peer, the messages of all layers among them, read the same values as before from the old bytes, and from their own
  new ones. The written bytes are the old ones with 64-bit peers. Three more (`messageMediaDocument`, `messageMediaWidget` of layer 233,
  `chatlists.chatlistInvite` of layer 195) could not be compared this way, their code differs only in the names.
- `MessageObject` checked both the old and the actual class of a peer. The old one was a subclass, the check was not needed.
- `PeerUpgradeTest` has the bytes of the three old ids with the limits of `int`. The scheme tests of old layers only read the result again, they do
  not compare the values.

## InputPeer (2026-12-28)

The same as `Peer`: five constructors had 32-bit ids up to layer 132. `inputPeerContact` and `inputPeerForeign` (up to layer 32) had no classes
and are still not read.

- The database has it in the pending tasks and in the drafts of stories. A request from a task of an old version was sent to the server with the
  old id of the peer, now it is sent with the actual one.
- 55 classes that contain an input peer were compared in the same way as for `Peer`. `inputReplyToStory` of layer 173 could not be: it reads an
  `InputUser` and writes an `InputPeer`. It was so before, and it always writes the actual id.
- `InputPeerUpgradeTest` has the bytes of the five old ids, with an old peer inside an old one too.

## UserFull (2026-12-28)

The actual constructor is generated, and the old ids from layer 214 on are `upgrade` lines. The 22 classes up to layer 213
stay in `TLRPC.java`, each has an `external` line and extends `TLGen_UserFull_userFull`. They are written with their old ids, as before.

- `link` and `premium_gifts` are declared by the old classes that read them, `user` stays in `TLGen_UserFull`: the app sets it.
- Many bits are `manual`: the app sets them in `flags` and `flags2` itself.
- All the other ids were compared with the hand-written classes: the values are the same, and so are the bytes that the actual writer gives for them.
- `ContactAddActivity` sets `note` and its bit in an object of any layer. The writers up to layer 215 kept the bit and lost the note, such
  records may be in the database. The bit is cleared when they are read, or the actual writer would fail on the note.
- `TL_userFull_layer232` (`0x5b550ec6`) is deleted. Its id is in no scheme.

What the other old ids need to become `upgrade` lines:

- Conversions: `theme_emoticon` to `theme` (18 ids), `user` to `id` (5 ids, up to layer 134), an empty `settings` instead of `link` (2 ids, up to
  layer 101), `premium_gifts` is dropped with its bit 19 (10 ids). Most of them are done, see "ChatTheme and the old ids of UserFull".
- `UserStories` that became `PeerStories` (layers 160-163), both are one Java class.

## ChatFull (2026-12-28)

Three actual constructors are generated: `chatFull`, `channelFull`, `communityFull`. 30 old ids are `upgrade` lines. The app works with the
fields and the bits of `TLGen_ChatFull` without knowing the constructor, so all of them are `shared`, `flags` and `flags2` too.

19 old classes stay in `TLRPC.java` as `external`:

- layers 136-144: `available_reactions` is `Vector<string>`, now it is `ChatReactions`. The conversion moved from `ChatFull.TLdeserialize` to
  these three classes;
- `chatFull` of layer 92 and older: there was no `about`, now it is required;
- `channelFull` of layer 110 and older: `can_view_stats` and `linked_chat_id` have other bits. In layer 98 and older there was no `pts`, in layer 52 and
  older no `read_outbox_max_id`, both are required now;
- `TL_channelFull_layer176` and `TL_channelFull_layer89`: the ids are in no scheme.

`available_reactions` is never null: `chatReactionsNone` was set after reading, now it is the initial value.

Behaviour that changed:

- `translations_disabled` of a basic group is read and written. The hand-written class skipped it, though `TranslateController` uses it.
- `TL_channelFull_layer131` (`0x548c3f93`, layers 125-131) read `id`, `migrated_from_chat_id` and `linked_chat_id` as `long`. The scheme has `int`, and the
  app wrote `int` while the id was the actual one, so such records could not be read. Now they are.
- Ids that were read into subclasses of `ChatFull` (`TL_chatFull_layer133`, `_layer135`, `TL_channelFull_layer133`, `_layer134`, `_layer135`,
  `_layer173`, `_layer204`, `_layer225`, `TL_communityFull_layer233`), and the `external` classes `TL_chatFull_layer144`, `TL_channelFull_layer110`,
  `_layer139`, `_layer144` are now `chatFull`, `channelFull` and `communityFull` for `instanceof`.
- `can_view_stars_revenue` of `0x44c054a7` is not read: that id does not have it.

## User and Chat (2026-12-28)

Nine actual constructors are generated: `user`, `userEmpty`, `chat`, `chatEmpty`, `chatForbidden`, `channel`, `channelForbidden`, `community`,
`communityForbidden`. 15 old ids are `upgrade` lines. The fields that the app uses are `shared`, `flags` and `flags2` too.

42 old classes stay in `TLRPC.java` as `external`:

- `stories_max_id` was `int`, now it is `RecentStory`: `user` of layers 160-216, `channel` of layers 164-216. Layer 166 also has `color` as `int`;
- `restriction_reason` was `string`, now it is a vector: `user` and `channel` of layer 104 and older;
- removed params: `version` of `channel` (layer 131 and older), `kicked` of `chat` (layer 131), the rights of layer 92 in `channel`;
- `userContact`, `userDeleted`, `userForeign`, `userRequest`, `userSelf` are not in the actual layer. Their classes extend `TLGen_User`, the app creates
  some of them;
- `TL_user_layer185` (`0x4fe9cce0`) is in no scheme.

What moved:

- `inactive`, `explicit_content`, `moderator` and the rights of layer 92 are declared by the old classes that read them.
- `chat.kicked` and `user.bot_menu_webview` are `custom` fields: the app uses them, the actual layer does not have them.
- `TLRPC.Chat.TLdeserialize` had an overload with `ignoreAllowStrippedThumb`, which was ignored. It is removed.
- `chatEmpty` has the title "DELETED" from the beginning, not after reading.

Behaviour that changed:

- `user`: the bits of `username`, `color`, `profile_color`, `bot_inline_placeholder` and `lang_code` follow the values. The hand-written writer only cleared the
  bit of `username`, and wrote nothing for a missing color with a bit, so the record was broken.
- `user`: an error in `stories_max_id` of a response is not caught, as in all the other generated classes.
- `chat`: bit 1 (`kicked`) is not read and not written, the actual layer does not have it.
- Bits that the scheme of an old id does not have are not read: `close_friend` and `stories_hidden` of `0x8f97c628`, `forum` of `0x8261ac61`,
  `stories_hidden` and `stories_hidden_min` of `0x83259464`, `in_news` of `0xd49f34c6`. The app could only have set them itself.
- `attach_menu_enabled` of `0x3ff6ecb0` is read, the hand-written class skipped it.
- `TL_user_layer144`, `_layer147`, `_layer159` and `_layer165` extended `User`, now they are `user` for `instanceof`.

What the other old ids need to become `upgrade` lines: `int` to `RecentStory` (14 ids), a removed param that is dropped, a `string` that is dropped.

## The other simple types (2026-12-28)

178 types, 412 actual constructors, 74 `upgrade` lines and 89 `external` ones. 582 hand-written classes are deleted.

What stays hand-written: messages and everything inside them (`Message`, `MessageMedia`, `ReplyMarkup`, buttons; `MessageAction` moved later), types with JSON
(`MessageEntity`, `TextWithEntities`), types that have no actual constructor, and types with their own logic. Among the last ones are `Document`, `Photo`,
`PhotoSize`, `StickerSet`, `ChatInvite` (moved later), `StoryItem`, `ForumTopic`, `EncryptedChat`, `StarGift`, `StarsAmount`, `PageBlock`, `RichText`, `bots.AppSettings`
(the path of the placeholder is parsed when it is read).

- A type with one constructor and old ids has a parent and a child. Variables and fields have the type of the parent, only `new` and `instanceof` name the child.
- `external` classes extend the constructor that they become, or the type if there is none. Fields that only they read are declared there: `sound` and
  `events_mask` of `PeerNotifySettings`, `conference_from_call` of `GroupCall`, `version` of `BotInfo`.
- `TLdeserialize(stream, exception)` of `Poll`, `PollResults` and `PollAnswerVoters` is removed, the id is read by the caller as everywhere.
- `isFolder` of `dialogFolder` was set by the deserializer, now it is the initial value.
- `auth.authorization#33fb7bb8` was one more `case` of the actual class, now it is an `upgrade` line.
- The app created `PaymentForm`, `PollAnswerVoters` and `SavedStarGift` as parents, now it creates the actual constructors.
- New fields, before the param was skipped: `stories_preload`, `this_port_only`, `beta`, `my` of `messagePeerReaction`.

Behaviour that changed:

- Objects of the `upgrade` ids are written with the actual ids.
- `draftMessageEmpty` of layer 81 and `botInfoEmpty` have no params, but their classes inherited a reader and read the bytes of the next object. Now they read nothing.
- Flags that the hand-written classes skipped are read: `invert_media` of `botInlineMessageText` and `botInlineMessageMediaAuto`, `v2` of `page` (layer 110),
  `has_viewers` of `storyViews` (layer 161), `current` and `can_purchase_upgrade` of `premiumSubscriptionOption` (layer 151).
- `secureFile` of layer 142 had a class that nothing created, now its id is read.
- These classes of old layers extended the parent and are now the actual constructor for `instanceof`: `draftMessage` (205), `messages.messages` (215),
  `encryptedFile` (142), `themeSettings` (131, 132), `inputUser` and `inputUserFromMessage` (132), `messages.botResults` (71, 153), `account.password` (144),
  `botInfo` (139), `starsSubscription` (193), `storyViewsList` (167), `storyViews` (160, 161), `mediaAreaCoordinates` (181), `pollResults` (111, 158),
  `messagePeerReaction` (144, 154).

How it was compared: random objects of 1100 classes that contain a moved type, 82 000 in total, were written by the old code and read by both versions. The
values and the bytes written back are the same, except for the points above. So are new objects, objects with missing values, cut data and unknown ids.
The bytecode of the other classes differs only in the names, the types of variables and the places above. `TypeUpgradeTest` has the bytes of every `upgrade` id
in `tl_upgrade.txt`, they were made with the hand-written classes.

## agent.Provider and agent.Settings (2026-12-28)

The writer of both classes was split into `serializeToStream` and `serializeParams`, nothing called the second one from outside, so the types were taken for
custom ones. The bytes and the fields are the same, the settings that `AgentController` keeps are read as before. `AgentProviderCell` no longer looks at the
flags word, `icon_emoji_id` is 0 without its bit. `TL_agent` is deleted, and so are
`TL_fragment` and `TL_payments`, which had no classes left, and `TL_toncenter`: its `onrampBaseCurrencies` was not used, the vector of strings is read by
`TLMethod_payments_getOnrampBaseCurrencies`.

## MessageAction (2026-12-28)

72 actual constructors are generated, 27 old ids are `upgrade` lines, 20 classes stay in `TLRPC.java` as `external`. `Message` is not touched, only the type
of its field `action`. `messageActionRequestedPeerSentMe` and `messageActionSecureValuesSentMe` are for bots, the app has never parsed them: `ignore`.

The `external` classes:

- `chatAddUser` with one user, now a vector;
- the duration in months, now in days: `giftPremium` of layers 189 and 216, `giftCode` of layers 167, 189 and 216;
- `setChatTheme` of layer 213 (an emoticon, now `ChatTheme`), `requestedPeer` of layer 168 (one peer, now a vector), `botAllowed` of layer 153 (no flags word),
  `starGiftUnique` of layer 210 (`resale_stars`, nothing but the class itself uses it);
- `starGift` of layer 211: its id `0x4717e8a4` is the CRC of the definition, the schemes of layers 198-211 have `0x4717e8a5`;
- constructors that are not in the actual layer: `setSameChatWallPaper`, `attachMenuBotAllowed`, and seven ids that are in no scheme, such as
  `messageEncryptedAction` of secret chats. They extend `TLGen_MessageAction`. Their `external` lines and the fields of the parent that only they fill
  (`custom`) are in the block of `messageActionEmpty`, because the format has no place for them outside a constructor.

What moved:

- `months` was computed when a gift was read. The scheme has only `days`, so the field is replaced by `MessageObject.getGiftPremiumMonths`. `SendGiftSheet`
  fills `days` of its preview.
- The parent has only the fields that the app reads without a cast. `message` is not among them: it is a string in `customAction` and a text with entities in the gifts.
- `forceIn` and `comment_encrypted_preparing` are `custom` fields. `transferred` (bit 6 of `starGift`, in no scheme), `charge` of `giftStars` and
  `via_giveaway` of `prizeStars` are removed, nothing used them.

Behaviour that changed:

- Objects of the `upgrade` ids are written with the actual ids.
- `paidMessagesPrice` of layer 203 declared `stars` once more and hid the field that the app reads: the price in old messages was always 0. Now it is read.
- `botAllowed` of layer 153 extended `MessageAction`, now it is `botAllowed` for `instanceof`: old messages about a login on a site get their text.
- Seven classes had fields with the names of the parent's ones (`flags`, `duration`, `amount` and others), so there were two values. Now there is one.
- `gramTransfer`, `starGiftPurchaseOffer` and `starGiftPurchaseOfferDeclined` keep the flags word that they read. It was a local variable, `flags` was always 0.
- New fields, before the param was skipped: `title_missing` of `topicCreate`, `broadcast_messages_allowed` of `paidMessagesPrice`.

How it was compared: 15 400 random objects, actions and messages with them, were written by the old code and read by both versions, and new objects with and
without values were written by both. The values and the bytes are the same, except for the points above and for random months whose number of days does not fit in an `int`.
The parent creates the same 119 ids as before. The bytecode of the other classes differs only in the names and the places above.

## ChannelAdminLogEventAction and ExportedChatInvite (2026-12-28)

They moved together: the events have invites as fields. 52 + 2 actual constructors are generated.

- `changeColor` and `changeBackgroundEmoji` of layers 166-167 are `constructor deprecated`: they became other constructors, and the app has texts for them.
- `changeTheme` (`0xfe69018d`) is in no scheme, it stays hand-written and `external`.
- `chatInviteExported` of layers 131-185 are three `upgrade` lines. Layer 122 has only a link and `chatInviteEmpty` is not in the actual layer: `external`.
- `chatInvitePublicJoinRequests` extended `chatInviteExported` and `TLdeserialize` returned the latter, so the app never saw the difference. Now
  the parent declares all fields (`shared`) and the app has variables of the type `TLGen_ExportedChatInvite`. A cast to the constructor would fail for it.
- The old classes of `ChatFull` checked the class of the invite after reading, it is always the same one: the checks are removed.

Behaviour that changed: invites of the `upgrade` ids are written with the actual id. 7 000 random objects with a moved type inside were written by the old
code and read by both versions, and new objects were written by both: there are no differences.

## ChatInvite and WebDomainException (2026-12-28)

- `ChatInvite`: the parent declares the fields that the app reads without knowing the constructor. Layers 161-195 of `chatInvite` are two `upgrade`
  lines, their objects are written with the actual id. Layer 165 and older ones have no `color`: `external`.
- The analyzer took the local variable of the `about` bit for custom logic. The hand-written code did what the generated one does.
- `WebDomainException`: `equalsByDomain` is in `TLWebDomainExceptionHelper`.

Random objects, written by the old code and read by both versions, and new objects written by both: there are no differences.

## `Vector<int>` to `Vector<long>` in `upgrade` (2026-12-28)

`upgrade` reads a `Vector<int>` of an old id into a `Vector<long>` field with `VectorLegacy.deserialize_IntAsLong`, a number keeps its sign. Three
`external` classes of `MessageAction` became `upgrade` lines: `chatCreate`, `chatAddUser` and `inviteToGroupCall` of layer 132 and older. They are
written with the actual ids now.

- `VectorLegacy.serialize_LongAsInt` is removed, only their writers used it.
- `recent_voters` of `pollResults` was a `Vector<int>` too, but now it is a `Vector<Peer>`: that is a conversion, not a wider type.
- The other ids with such a change (`privacyValueAllowUsers`, `privacyValueAllowChatParticipants` and others of layer 132) are not in the app: of
  the objects in the database only stories have privacy rules, and stories are newer (layer 160).

How it was compared: 9000 random records, with empty vectors, negative numbers and cut data, were read by the old and the new classes. The values are
the same, the new bytes are the ones of the actual id.

## ChatTheme and the old ids of UserFull (2026-12-28)

`ChatTheme` is generated, `ofEmoticon` and `getEmoticon` are in `TLChatThemeHelper`. New directives `convert` and `drop` let `upgrade` read an old param with another
name and type and a removed one.

- 16 hand-written `TL_userFull_layerN` (layers 135-213 without 160-163) and `TL_messageActionSetChatTheme_layer213` are `upgrade` lines now. They are written with the actual id.
- A theme of a gift that the app set in such an old object is saved now. The old writers had a place only for an emoticon and dropped it.
- `premium_gifts` (layers 144-199) is read and forgotten, nothing used it. `PremiumGiftOption` is in no actual constructor, its class stays for these records.
- The hand-written and the generated classes read 3680 random objects in the same way, 2040 of them with the old ids; `readParams` is the same code except for the assignment of `premium_gifts`.
- 6 ids stay `external`: `UserStories` that became `PeerStories` (`0x4fe1cc86`, layers 160-163), and `user` instead of `id` (5 ids, up to layer 134).

## EphemeralMessage, StarGiftAttribute, InputAiComposeTone, GroupCallMessage (2026-12-28)

The three types with methods or old ids are generated, 6 old ids are `upgrade` lines.

- The methods are in `TLInputAiComposeToneHelper` (`of`, `ofDefault`, `equals`) and `TLStarGiftAttributeHelper` (`getRarityPermille`). `TL_aicompose` had no
  classes left and is deleted.
- The attributes of layers 196-221 had `rarity_permille`, now it is an object: `convert` with `TLStarGiftAttributeHelper.ofPermille`. The original details of layer 197 had
  ids of users: `TLPeerHelper.ofUser`.
- Two old ids are `external`: `starGiftAttributeBackdrop` of layer 202 has no `backdrop_id`, which is required now, and `0x8ef3e491` of `ephemeralMessage` is in no scheme.
- `welcome_template` is still the field `welcome`, `via_bot_id` is a `custom` field.
- `groupCallMessage#907ce88e` is a constructor of the end-to-end scheme with the name of an actual one. Group calls send it as JSON, so `TL_groupCallMessage_layer216` stays
  hand-written. It has got the id, a reader and a writer and is an `external` line, so `TLGen_GroupCallMessage` reads both.

Behaviour that changed:

- Objects of the `upgrade` ids are written with the actual ids, also inside gifts and messages of old layers.
- `crafted` of `starGiftAttributeModel` is set when it is read. The hand-written class set it only while writing. The app does not use it.
- The bits of `starGiftAttributeOriginalDetails` follow the values. The app does not create it.

How it was compared: 27 600 random objects of 138 classes, 3820 of them with the old ids, were written by the old code and read by both versions. The expected bytes were
made with the old classes: every object of an old id was copied into its actual class. So were 16 lines of `tl_upgrade.txt` that contain a gift with old attributes.

## Problems found in the hand-written code (not fixed unless noted)

| where | what |
|---|---|
| `TL_account.confirmBotConnection` | `serializeToStream` did not write `constructor`, the request was broken. Fixed: replaced with the generated class |
| `TLRPC.TL_messages_getSearchResultsCalendar` | `saved_peer_id` was written after `filter`, the scheme has it before. Fixed: replaced with the generated class |
| `TL_stats.TL_broadcastRevenueTransactionWithdrawal` | `pending` and `failed` both go to bit 0, the flags word is not written at all |
| `TLRPC.TL_themeDocumentNotModified_layer106`, `TL_draftMessageEmpty_layer81`, `TL_bots.TL_botInfoEmpty_layer48` | no own `readParams`, they inherit the parent's one (`TL_theme`, `TL_draftMessageEmpty`, `TL_botInfo`) and read foreign fields; this is why the legacy test `themeDocumentNotModified_layer106` fails (expected 4, was 32). The last two are fixed on 2026-12-28 |
| `TLRPC.TL_messages_dialogFilters`, `TL_account.TL_inputBusinessAwayMessage` | `flags = x ? (flags \| 1) : (flags & 1)` instead of `& ~1`: with `false` bit 0 is not cleared and all other bits are |
| `TL_stars.getSavedStarGifts` | partially updated: no `exclude_hosted` (layer 232) |
| `TLRPC.TL_payments_paymentFormStars` | sets bits 2 and 3 (`can_save_credentials`, `password_missing`) that `paymentFormStars` does not have in the scheme (kept in generation as `flag`) |

## Next steps

From `REPORT.md` ("Reasons", "Families blocked by a few classes"):

- **`int` read into a `long` field in legacy classes** (`type-mismatch`, ~190 legacy classes): old layers read 32-bit
  ids into `long` fields and write them back with `(int)`. A `widen <param>` directive would open most of them.
- **Params of old layers that are read and dropped** (`param-without-field`, ~130 legacy classes): a `skip <param>`
  directive; it needs a check that every class writes the same default value back.
- **Named conversions** of legacy classes (`int` -> `TL_peerUser`, `string` -> `TL_textWithEntities.text`): a few dozen.
- **Tests from `.tlgen`:** generate the scheme tests from the descriptions instead of linking Java classes to the
  scheme with JavaParser (no more `not_linked_classes.txt`).
- **JSON serialization** (`TLJsonBuilder`, 11 `MessageEntity` classes): generate `serializeToJson` / `deserializeFromJson`.
- **`TLRPC.Message`**: excluded for now, too much custom logic.
