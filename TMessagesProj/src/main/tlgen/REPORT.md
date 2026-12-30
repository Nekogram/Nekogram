# Classification of the scheme classes

Written by `./gradlew tlgenAnalyze`. Every hand-written class of `TLRPC.java` and `tl/TL_*.java` that has a constructor id
(or is a parent of such classes) is compared with the scheme:

- **ideal**: readParams / serializeToStream do exactly what the scheme says, no custom logic, members or comments;
- **borderline**: reading and writing match the scheme, but there are custom fields, methods, comments, ...;
- **unsuitable**: custom reading / writing logic or a mismatch with the scheme.

The family is an abstract (or base) parent with all its subclasses including `_layerN`; its verdict is the worst
verdict of its classes. Ideal families are the first candidates for `classes.tlgen`.

| | families | classes |
|---|---:|---:|
| ideal | 20 | 36 |
| borderline | 18 | 112 |
| unsuitable | 227 | 742 |
| total | 265 | 890 |

Classes outside of the scheme (helpers without a constructor id): 3.
Methods that only extend a class generated from the scheme (`TL_x extends TLMethod_x {}`), not counted here: 0.

## Files

The number of classes and the verdict of the families they belong to.

| file | classes | ideal families | borderline | unsuitable |
|---|---:|---:|---:|---:|
| TLRPC.java | 584 | 32 | 24 | 528 |
| tl/TL_account.java | 2 | 0 | 1 | 1 |
| tl/TL_bots.java | 10 | 1 | 1 | 8 |
| tl/TL_chatlists.java | 2 | 0 | 0 | 2 |
| tl/TL_ephemeral.java | 2 | 0 | 0 | 2 |
| tl/TL_iv.java | 96 | 0 | 33 | 63 |
| tl/TL_keyboard.java | 70 | 0 | 23 | 47 |
| tl/TL_phone.java | 2 | 0 | 0 | 2 |
| tl/TL_stars.java | 51 | 0 | 8 | 43 |
| tl/TL_stats.java | 7 | 3 | 0 | 4 |
| tl/TL_stories.java | 21 | 0 | 13 | 8 |
| tl/TL_wallet.java | 25 | 0 | 9 | 16 |
| tl/legacy/TL_legacy_message.java | 18 | 0 | 0 | 18 |

## Reasons

The number of classes with each reason (a class may have several).

| verdict | code | classes | description | examples |
|---|---|---:|---|---|
| unsuitable | `param-without-field` | 235 | a param of the scheme is not stored in any field (read and dropped, or not supported) | TLRPC.TL_draftMessage_layer165, TLRPC.TL_groupCall_layer201_2, TLRPC.TL_groupCall_layer201 |
| unsuitable | `read-without-params` | 132 | readParams of a constructor without params has code | TLRPC.TL_draftMessage_layer165, TLRPC.TL_documentAttributeAudio_old, TLRPC.TL_groupCall_layer201_2 |
| unsuitable | `type-mismatch` | 92 | the field type does not match the param type (usually an `int` of an old layer read into a `long` field) | TLRPC.TL_documentAttributeAudio_old, TLRPC.TL_documentAttributeVideo_layer159, TLRPC.TL_documentAttributeVideo_layer65 |
| unsuitable | `custom-read` | 89 | readParams does something else than the scheme says (extra code, conversions, try/catch, another order) | TLRPC.TL_chatBannedRights, TLRPC.TL_chatPhoto_layer127, TLRPC.TL_inputPollAnswer |
| unsuitable | `not-linked` | 55 | the constructor id is in no layer of tlscheme/*.json | TLRPC.TL_premiumGiftOption, TLRPC.TL_messageMediaUnsupported_old, TLRPC.TL_messageMediaDocument_layer197_2 |
| unsuitable | `custom-write` | 42 | serializeToStream does something else than the scheme says | TLRPC.TL_chatBannedRights, TLRPC.TL_inputPollAnswer, TLRPC.TL_channelParticipant |
| unsuitable | `overloaded-read-write` | 1 | several overloads of readParams / serializeToStream | TLRPC.TL_chatPhoto |
| borderline | `extra-method` | 65 | extra methods (JSON, equals, helpers) | TLRPC.TL_chatBannedRights, TLRPC.TL_chatAdminRights, TLRPC.TL_inputMediaPoll |
| borderline | `field-modifiers` | 38 | a field that is not just public (final / private / protected) | TLRPC.TL_groupCall_layer201, TLRPC.TL_peerNotifySettings_layer77, TLRPC.TL_peerNotifySettings_layer139 |
| borderline | `custom-field` | 22 | a field that is not in the scheme and has a comment, a modifier or an annotation | TLRPC.MessageMedia, TLRPC.TL_chatFull_layer144, TLRPC.TL_channelFull_layer144 |
| borderline | `static-field` | 31 | static fields other than constructor (constructorName, ...) | TLRPC.TL_messageEntityTextUrl, TLRPC.TL_messageEntityBotCommand, TLRPC.TL_messageEntityEmail |
| borderline | `comments` | 26 | comments inside the class (would be lost) | TLRPC.MessageMedia, TLRPC.TL_messageReactionsOld, TLRPC.TL_inputMessageEntityMentionName |
| borderline | `field-shadowed` | 18 | a field is declared both in the class and in its superclass | TLRPC.TL_messageMediaInvoice_layer145, TLRPC.TL_messageMediaVideoStream, TLRPC.TL_inputMediaInvoice |
| borderline | `extra-member` | 14 | Java constructors, initializer blocks | TLRPC.TL_error, TL_keyboard.TL_keyboardButtonUrl_layer228, TL_keyboard.TL_keyboardButtonUrlAuth_layer228 |
| borderline | `implements` | 15 | implements interfaces (TLJsonBuilder.Serializable, ...) | TLRPC.MessageEntity, TLRPC.TL_messageEntityBold, TLRPC.TL_messageEntityStrike |
| borderline | `deserializer-custom` | 14 | a custom TLdeserialize (extra logic or params) | TLRPC.ChatPhoto, TLRPC.MessageMedia, TLRPC.TL_help_premiumPromo |
| borderline | `field-comment` | 6 | a comment on a field (would be lost) | TLRPC.MessageMedia, TLRPC.Message, TL_iv.PageBlock |
| borderline | `class-comment` | 12 | a comment on the class (would be lost) | TLRPC.MessageMedia, TLRPC.TL_messageMediaWidget_layer233, TLRPC.TL_messageMediaWidget_old |
| borderline | `unresolved-field-type` | 9 | a field type outside of the scheme (Bitmap, Path, MessageObject, ...) | TLRPC.ChatPhoto, TLRPC.UserProfilePhoto, TLRPC.EncryptedChat |
| borderline | `field-annotation` | 3 | annotations on fields (@Nullable, @Deprecated) | TLRPC.TL_webPageAttributeStarGiftAuction, TL_stars.StarGift, TL_stories.StoryItem |
| borderline | `multi-variable-field` | 2 | several fields in one declaration | TLRPC.PhotoSize, TL_iv.pageBlockPreformatted |
| borderline | `fromConstructor-unused` | 4 | fromConstructor exists but TLdeserialize is custom | TLRPC.Message, TLRPC.ForumTopic, TL_keyboard.KeyboardInlineButton |
| borderline | `fromConstructor-not-private` | 4 | fromConstructor is not private (may be used from outside) | TLRPC.ForumTopic, TL_keyboard.KeyboardInlineButtonRow, TL_keyboard.KeyboardInlineButton |
| borderline | `deserializer-signature` | 3 | TLdeserialize with an unusual signature | TLRPC.ChatPhoto, TLRPC.VideoSize, TLRPC.PhotoSize |
| borderline | `deserializer-return-type` | 3 | TLdeserialize returns another class than its own | TLRPC.messages_StickerSet, TLRPC.Theme, TLRPC.ForumTopic |
| borderline | `method-annotation` | 2 | annotations on methods other than @Override | TL_stars.StarGift, TL_stories.TL_geoPointAddress |
| borderline | `deserializer-overload` | 2 | an extra TLdeserialize(stream, exception) overload | TLRPC.PollAnswer, TLRPC.InputMedia |
| borderline | `inherits-readParams` | 1 | inherits readParams of a class with other params | TLRPC.TL_themeDocumentNotModified_layer106 |
| borderline | `unresolved-super` | 1 | the superclass is not found | TL_ephemeral.TL_editMessage |
| borderline | `no-deserializeResponse` | 1 | a method without deserializeResponse | TL_ephemeral.TL_editMessage |

## Families blocked by a few classes

Large families where almost every class is ideal. Fixing or removing the blocking classes would make
the whole family ideal.

| family | classes | ideal | blocked by |
|---|---:|---:|---|
| `TL_iv.RichText` | 33 | 29 | `textPlain` (field-shadowed), `textMath` (unresolved-field-type), `textDiff` (field-shadowed), `textButton` (implements, extra-method) |
| `TLRPC.InputMedia` | 26 | 19 | `TL_inputMediaInvoice` (field-shadowed), `InputMedia` (deserializer-overload), `TL_inputMediaPoll` (extra-method), `TL_inputMediaPoll_layer223` (type-mismatch), `TL_inputMediaUploadedDocument` (custom-read), `TL_inputMediaPaidMedia` (field-shadowed), ... 1 more |
| `TL_keyboard.ButtonTypeProto` | 22 | 21 | `ButtonTypeProto` (class-comment) |
| `TLRPC.DocumentAttribute` | 19 | 14 | `TL_documentAttributeAudio_old` (type-mismatch, read-without-params), `TL_documentAttributeVideo_layer159` (type-mismatch), `TL_documentAttributeVideo_layer65` (type-mismatch), `TL_documentAttributeAudio_layer45` (type-mismatch), `TL_documentAttributeAudio` (type-mismatch) |
| `TLRPC.WebPageAttribute` | 10 | 8 | `TL_webPageAttributeStarGiftAuction` (custom-read), `TL_webPageAttributeStory_layer162` (param-without-field) |
| `TLRPC.MessageReplyHeader` | 10 | 7 | `TL_messageReplyStoryHeader_layer174` (param-without-field), `TL_messageReplyHeader` (custom-read), `TL_messageReplyHeader_layer165_2` (not-linked) |
| `TLRPC.ReplyMarkup` | 9 | 7 | `TL_replyKeyboardMarkup` (param-without-field), `TL_replyInlineMarkup_layer228_old` (not-linked) |
| `TL_stories.StoryItem` | 9 | 8 | `StoryItem` (field-annotation) |
| `TLRPC.DecryptedMessage` | 7 | 5 | `TL_decryptedMessage` (custom-read), `TL_decryptedMessage_layer45` (custom-read) |
| `TLRPC.VideoSize` | 6 | 5 | `VideoSize` (deserializer-custom, deserializer-signature) |
| `TLRPC.FileLocation` | 6 | 5 | `TL_fileEncryptedLocation` (not-linked) |
| `TLRPC.Reaction` | 5 | 4 | `Reaction` (extra-method, comments) |

## Behind the actual layer

Classes that match an older variant of their constructor id. A generated class always has
the newest one.


## Borderline families

Reading and writing match the scheme, but there are custom fields, methods, comments, ...

- **`TLRPC.TL_error`** (Error), 1 classes
  - `TL_error`: extra-member: ConstructorDeclaration; extra-member: ConstructorDeclaration; extra-member: ConstructorDeclaration
- **`TLRPC.TL_chatAdminRights`** (ChatAdminRights), 1 classes
  - `TL_chatAdminRights`: extra-method: clone; extra-method: equals
- **`TLRPC.messages_StickerSet`** (messages.StickerSet), 4 classes
  - `messages_StickerSet`: deserializer-return-type: TL_messages_stickerSet
- **`TLRPC.VideoSize`** (VideoSize), 6 classes
  - `VideoSize`: deserializer-custom: { return TLdeserialize(0, 0, stream, constructor, exception); }; deserializer-signature: long photo_id, long document_id, InputSerializedData stream, int constructor, boolean exception
- **`TLRPC.EmojiStatus`** (EmojiStatus), 7 classes
  - `EmojiStatus`: deserializer-custom: { EmojiStatus result = null; switch(constructor) { case TL_emojiStatusEmpty.constructor: result = new TL_emojiStatusEmpt
  - `TL_emojiStatusUntil_layer197`: field-shadowed: until also declared in TLRPC.EmojiStatus
  - `TL_emojiStatusCollectible`: field-shadowed: until also declared in TLRPC.EmojiStatus
  - `TL_inputEmojiStatusCollectible`: field-shadowed: until also declared in TLRPC.EmojiStatus
- **`TLRPC.Reaction`** (Reaction), 5 classes
  - `Reaction`: extra-method: equals; comments: if (this instanceof TL_reactionPaid && other instanceof TL_r
- **`TL_account.TL_businessBotRights`** (BusinessBotRights), 1 classes
  - `TL_businessBotRights`: extra-method: all; extra-method: makeDefault; extra-method: clone; extra-method: equals
- **`TL_bots.botAppSettings`** (BotAppSettings), 1 classes
  - `botAppSettings`: unresolved-field-type: placeholder_svg_path: ?Path
- **`TL_iv.RichText`** (RichText), 33 classes
  - `textPlain`: field-shadowed: text also declared in TL_iv.RichText
  - `textMath`: unresolved-field-type: bitmap: ?Bitmap
  - `textDiff`: field-shadowed: text also declared in TL_iv.RichText
  - `textButton`: implements: TL_keyboard.KeyboardButtonProto; extra-method: getType; extra-method: getText
- **`TL_keyboard.ButtonTypeProto`** (ButtonType), 22 classes
  - `ButtonTypeProto`: class-comment
- **`TL_keyboard.PageButton`** (PageButton), 1 classes
  - `PageButton`: implements: KeyboardButtonProto; extra-method: getType; extra-method: getText
- **`TL_stars.StarsAmount`** (StarsAmount), 3 classes
  - `StarsAmount`: extra-method: getCurrency; extra-method: ofStars; extra-method: equals; extra-method: toDouble; extra-method: positive; extra-method: negative
  - `TL_starsTonAmount`: extra-method: getCurrency
  - `TL_starsAmount`: extra-method: getCurrency
- **`TL_stars.PaidReactionPrivacy`** (PaidReactionPrivacy), 4 classes
  - `PaidReactionPrivacy`: extra-method: getDialogId
- **`TL_stars.resaleStarGifts`** (payments.ResaleStarGifts), 1 classes
  - `resaleStarGifts`: static-field: constructor_layer238; comments: the layer 238 constructor has the same layout without unlist; deserializer-custom: { // the layer 238 constructor has the same layout without unlisted_count (flags.3) final resaleStarGifts result = resal
- **`TL_stories.Boost`** (Boost), 3 classes
  - `Boost`: static-field: NO_USER_ID; comments: custom
- **`TL_stories.StoryItem`** (StoryItem), 9 classes
  - `StoryItem`: field-annotation: albums: @Nullable
- **`TL_stories.TL_geoPointAddress`** (GeoPointAddress), 1 classes
  - `TL_geoPointAddress`: extra-method: toString; method-annotation: toString: [NonNull]
- **`TL_wallet.WalletOnchainGiftAction`** (WalletOnchainGiftAction), 9 classes
  - `WalletOnchainGiftAction`: extra-method: equals; extra-method: hashCode
  - `walletOnchainGiftActionChangePrice`: class-comment; extra-method: hasOldPrice; extra-method: equals; extra-method: hashCode
  - `walletOnchainGiftActionOfferCreate`: extra-method: equals; extra-method: hashCode
  - `walletOnchainGiftActionOfferAccept`: extra-method: equals; extra-method: hashCode
  - `walletOnchainGiftActionOfferCancel`: extra-method: equals; extra-method: hashCode
  - `walletOnchainGiftActionOfferDecline`: extra-method: equals; extra-method: hashCode
  - `walletOnchainGiftActionOfferExpire`: extra-method: equals; extra-method: hashCode

## Unsuitable families

Custom reading / writing logic or a mismatch with the scheme. Only the unsuitable-level reasons are listed.

- **`TLRPC.TL_chatBannedRights`** (ChatBannedRights), 1 classes
  - `TL_chatBannedRights`: custom-read: at op 2: actual 'custom: if (send_media) { send_photos = true; send_videos = true; send_roundvideos = true; send_audios = true; send_voices = true;; custom-write: at op 1: actual 'custom: if (ApplicationLoader.isAndroidTestEnvironment()) { stream.writeInt32(flags); stream.writeInt32(until_date); return; }' v
- **`TLRPC.TL_draftMessage_layer165`** (DraftMessage), 1 classes
  - `TL_draftMessage_layer165`: param-without-field: flags:#; param-without-field: no_webpage:true; param-without-field: reply_to_msg_id:int; param-without-field: message:string; param-without-field: entities:Vector<MessageEntity>; param-without-field: date:int; read-without-params: {     flags = stream.readInt32(exception);     no_webpage = hasFlag(flags, FLAG_
- **`TLRPC.ChatPhoto`** (ChatPhoto), 7 classes
  - `TL_chatPhoto`: overloaded-read-write
  - `TL_chatPhoto_layer127`: custom-read: at op 6: actual '  custom: try { strippedBitmap = new BitmapDrawable(ImageLoader.getStrippedPhotoBitmap(stripped_thumb, "b")); } catch (Throwable e
- **`TLRPC.TL_premiumGiftOption`** (PremiumGiftOption), 2 classes
  - `TL_premiumGiftOption`: not-linked: constructor 0x79c059f7 is not in the scheme
- **`TLRPC.DocumentAttribute`** (DocumentAttribute), 19 classes
  - `TL_documentAttributeAudio_old`: type-mismatch: duration: TL int vs Java double; read-without-params: {     duration = stream.readInt32(exception); }
  - `TL_documentAttributeVideo_layer159`: type-mismatch: duration: TL int vs Java double
  - `TL_documentAttributeVideo_layer65`: type-mismatch: duration: TL int vs Java double
  - `TL_documentAttributeAudio_layer45`: type-mismatch: duration: TL int vs Java double
  - `TL_documentAttributeAudio`: type-mismatch: duration: TL int vs Java double
- **`TLRPC.TL_groupCall_layer201_2`** (GroupCall), 1 classes
  - `TL_groupCall_layer201_2`: param-without-field: flags:#; param-without-field: join_muted:true; param-without-field: can_change_join_muted:true; param-without-field: join_date_asc:true; param-without-field: schedule_start_subscribed:true; param-without-field: can_start_video:true; param-without-field: record_video_active:true; param-without-field: rtmp_stream:true; param-without-field: listeners_hidden:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: participants_count:int; param-without-field: title:string; param-without-field: stream_dc_id:int; param-without-field: record_start_date:int; param-without-field: schedule_date:int; param-without-field: unmuted_video_count:int; param-without-field: unmuted_video_limit:int; param-without-field: version:int; read-without-params: {     flags = stream.readInt32(exception);     join_muted = hasFlag(flags, FLAG_
- **`TLRPC.TL_groupCall_layer201`** (GroupCall), 1 classes
  - `TL_groupCall_layer201`: param-without-field: flags:#; param-without-field: join_muted:true; param-without-field: can_change_join_muted:true; param-without-field: join_date_asc:true; param-without-field: schedule_start_subscribed:true; param-without-field: can_start_video:true; param-without-field: record_video_active:true; param-without-field: rtmp_stream:true; param-without-field: listeners_hidden:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: participants_count:int; param-without-field: title:string; param-without-field: stream_dc_id:int; param-without-field: record_start_date:int; param-without-field: schedule_date:int; param-without-field: unmuted_video_count:int; param-without-field: unmuted_video_limit:int; param-without-field: version:int
- **`TLRPC.TL_messagePeerReaction_layer154`** (MessagePeerReaction), 1 classes
  - `TL_messagePeerReaction_layer154`: param-without-field: flags:#; param-without-field: big:true; param-without-field: unread:true; param-without-field: peer_id:Peer; param-without-field: reaction:Reaction; read-without-params: {     flags = stream.readInt32(exception);     big = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_messagePeerReaction_layer144`** (MessagePeerReaction), 1 classes
  - `TL_messagePeerReaction_layer144`: param-without-field: flags:#; param-without-field: big:true; param-without-field: unread:true; param-without-field: peer_id:Peer; param-without-field: reaction:string; read-without-params: {     flags = stream.readInt32(exception);     big = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_messagePeerReaction_layer137`** (MessageUserReaction), 1 classes
  - `TL_messagePeerReaction_layer137`: param-without-field: reaction:string
- **`TLRPC.PollAnswer`** (PollAnswer), 5 classes
  - `TL_inputPollAnswer`: custom-read: at op 3: actual '  input_media = obj TLRPC.InputMedia' vs generated '  media = obj TLRPC.MessageMedia'; custom-write: at op 4: actual '  write obj input_media' vs generated '  write obj media'
  - `TL_pollAnswer_layer178`: type-mismatch: text: TL string vs Java TLRPC.TL_textWithEntities
- **`TLRPC.TL_messages_messagesSlice_layer215`** (messages.Messages), 1 classes
  - `TL_messages_messagesSlice_layer215`: param-without-field: flags:#; param-without-field: inexact:true; param-without-field: count:int; param-without-field: next_rate:int; param-without-field: offset_id_offset:int; param-without-field: search_flood:SearchPostsFlood; param-without-field: messages:Vector<Message>; param-without-field: chats:Vector<Chat>; param-without-field: users:Vector<User>; read-without-params: {     flags = stream.readInt32(exception);     inexact = hasFlag(flags, FLAG_1);
- **`TLRPC.TL_messages_messagesSlice_layer210`** (messages.Messages), 1 classes
  - `TL_messages_messagesSlice_layer210`: param-without-field: flags:#; param-without-field: inexact:true; param-without-field: count:int; param-without-field: next_rate:int; param-without-field: offset_id_offset:int; param-without-field: messages:Vector<Message>; param-without-field: chats:Vector<Chat>; param-without-field: users:Vector<User>; read-without-params: {     flags = stream.readInt32(exception);     inexact = hasFlag(flags, FLAG_1);
- **`TLRPC.TL_messages_messages_layer215`** (messages.Messages), 1 classes
  - `TL_messages_messages_layer215`: param-without-field: messages:Vector<Message>; param-without-field: chats:Vector<Chat>; param-without-field: users:Vector<User>; read-without-params: {     messages = Vector.deserialize(stream, Message::TLdeserialize, exception);
- **`TLRPC.TL_pollResults_layer111`** (PollResults), 1 classes
  - `TL_pollResults_layer111`: param-without-field: flags:#; param-without-field: min:true; param-without-field: results:Vector<PollAnswerVoters>; param-without-field: total_voters:int; param-without-field: recent_voters:Vector<int>; read-without-params: {     flags = stream.readInt32(exception);     min = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_pollResults_layer131`** (PollResults), 1 classes
  - `TL_pollResults_layer131`: param-without-field: flags:#; param-without-field: min:true; param-without-field: results:Vector<PollAnswerVoters>; param-without-field: total_voters:int; param-without-field: recent_voters:Vector<int>; param-without-field: solution:string; param-without-field: solution_entities:Vector<MessageEntity>; read-without-params: {     flags = stream.readInt32(exception);     min = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_pollResults_layer158`** (PollResults), 1 classes
  - `TL_pollResults_layer158`: param-without-field: flags:#; param-without-field: min:true; param-without-field: results:Vector<PollAnswerVoters>; param-without-field: total_voters:int; param-without-field: recent_voters:Vector<long>; param-without-field: solution:string; param-without-field: solution_entities:Vector<MessageEntity>; read-without-params: {     flags = stream.readInt32(exception);     min = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_pollAnswerVoters_layer223`** (PollAnswerVoters), 1 classes
  - `TL_pollAnswerVoters_layer223`: param-without-field: flags:#; param-without-field: chosen:true; param-without-field: correct:true; param-without-field: option:bytes; param-without-field: voters:int; read-without-params: {     flags = stream.readInt32(exception);     chosen = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_geoPoint_layer81`** (GeoPoint), 1 classes
  - `TL_geoPoint_layer81`: param-without-field: long:double; param-without-field: lat:double; read-without-params: {     _long = stream.readDouble(exception);     lat = stream.readDouble(exceptio
- **`TLRPC.TL_chatInvite_layer165`** (ChatInvite), 1 classes
  - `TL_chatInvite_layer165`: param-without-field: flags:#; param-without-field: channel:true; param-without-field: broadcast:true; param-without-field: public:true; param-without-field: megagroup:true; param-without-field: request_needed:true; param-without-field: verified:true; param-without-field: scam:true; param-without-field: fake:true; param-without-field: title:string; param-without-field: about:string; param-without-field: photo:Photo; param-without-field: participants_count:int; param-without-field: participants:Vector<User>; read-without-params: {     flags = stream.readInt32(exception);     channel = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_themeSettings_layer131`** (ThemeSettings), 1 classes
  - `TL_themeSettings_layer131`: param-without-field: flags:#; param-without-field: base_theme:BaseTheme; param-without-field: accent_color:int; param-without-field: message_top_color:int; param-without-field: message_bottom_color:int; param-without-field: wallpaper:WallPaper; read-without-params: {     flags = stream.readInt32(exception);     base_theme = TLGen_BaseTheme.TLde
- **`TLRPC.MessageMedia`** (MessageMedia), 51 classes
  - `TL_messageMediaUnsupported_old`: not-linked: constructor 0x29632a36 is not in the scheme
  - `TL_messageMediaAudio_layer45`: param-without-field: audio:Audio; read-without-params: {     audio_unused = Audio.TLdeserialize(stream, stream.readInt32(exception), ex
  - `TL_messageMediaInvoice`: type-mismatch: extended_media: TL MessageExtendedMedia vs Java ArrayList<TLGen_MessageExtendedMedia>
  - `TL_messageMediaVideo_old`: type-mismatch: video: TL Video vs Java boolean; read-without-params: {     video_unused = Video.TLdeserialize(stream, stream.readInt32(exception), ex
  - `TL_messageMediaDocument`: custom-read: at op 1: actual '  trueflags flags: live_photo<-flags.11, nopremium<-flags.3, round<-flags.7, spoiler<-flags.4, video<-flags.6, voice<-flags.8' vs 
  - `TL_messageMediaDocument_layer197_2`: not-linked: constructor 0xdbbdf614 is not in the scheme
  - `TL_messageMediaDocument_layer187`: param-without-field: alt_document:Document
  - `TL_messageMediaDocument_layer159`: custom-read: at op 2: actual 'custom: if (hasFlag(flags, FLAG_0)) { document = Document.TLdeserialize(stream, stream.readInt32(exception), exception); } else { 
  - `TL_messageMediaDocument_layer74`: param-without-field: caption:string
  - `TL_messageMediaDocument_layer68`: param-without-field: caption:string
  - `TL_messageMediaPhoto`: type-mismatch: video: TL Document vs Java boolean
  - `TL_messageMediaPhoto_layer223`: custom-read: at op 2: actual 'custom: if (hasFlag(flags, FLAG_0)) { photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception); } else { photo 
  - ... 9 more
- **`TLRPC.InputMedia`** (InputMedia), 26 classes
  - `TL_inputMediaPoll_layer223`: type-mismatch: correct_answers: TL Vector<bytes> vs Java ArrayList<Integer>
  - `TL_inputMediaUploadedDocument`: custom-read: at op 1: actual '  trueflags flags: force_file<-flags.4, live_photo<-flags.8, nosound_video<-flags.3, spoiler<-flags.5' vs generated '  trueflags f
- **`TLRPC.TL_peerNotifySettings_layer77`** (PeerNotifySettings), 1 classes
  - `TL_peerNotifySettings_layer77`: param-without-field: flags:#; param-without-field: show_previews:true; param-without-field: silent:true; param-without-field: mute_until:int
- **`TLRPC.TL_peerNotifySettings_layer139`** (PeerNotifySettings), 1 classes
  - `TL_peerNotifySettings_layer139`: param-without-field: flags:#; param-without-field: show_previews:Bool; param-without-field: silent:Bool; param-without-field: mute_until:int
- **`TLRPC.TL_peerNotifySettings_layer47`** (PeerNotifySettings), 1 classes
  - `TL_peerNotifySettings_layer47`: param-without-field: mute_until:int; param-without-field: show_previews:Bool
- **`TLRPC.TL_peerNotifySettingsEmpty_layer77`**, 1 classes
  - `TL_peerNotifySettingsEmpty_layer77`: not-linked: constructor 0x70a68512 is not in the scheme
- **`TLRPC.TL_help_premiumPromo`** (help.PremiumPromo), 3 classes
  - `TL_help_premiumPromo_layer140`: not-linked: constructor 0xe0360f1b is not in the scheme
- **`TLRPC.Audio`** (Audio), 6 classes
  - `TL_audio_old`: type-mismatch: user_id: TL int vs Java long
  - `TL_audioEncrypted`: not-linked: constructor 0x555555F6 is not in the scheme
  - `TL_audio_old2`: type-mismatch: user_id: TL int vs Java long
- **`TLRPC.ReplyMarkup`** (ReplyMarkup), 9 classes
  - `TL_replyKeyboardMarkup`: param-without-field: persistent:true
  - `TL_replyInlineMarkup_layer228_old`: not-linked: constructor 0x58F7FCB6 is not in the scheme
- **`TLRPC.WebPageAttribute`** (WebPageAttribute), 10 classes
  - `TL_webPageAttributeStarGiftAuction`: custom-read: at op 2: actual 'custom: if (gift != null && gift.background != null) { center_color = gift.background.center_color; edge_color = gift.background.e
  - `TL_webPageAttributeStory_layer162`: param-without-field: user_id:long; param-without-field: story:StoryItem
- **`TLRPC.TL_channelFull_layer110`** (ChatFull), 1 classes
  - `TL_channelFull_layer110`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: can_set_stickers:true; param-without-field: hidden_prehistory:true; param-without-field: can_view_stats:true; param-without-field: can_set_location:true; param-without-field: has_scheduled:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: banned_count:int; param-without-field: online_count:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:int; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int; param-without-field: stickerset:StickerSet; param-without-field: available_min_id:int; param-without-field: folder_id:int; param-without-field: linked_chat_id:int; param-without-field: location:ChannelLocation; param-without-field: slowmode_seconds:int; param-without-field: slowmode_next_send_date:int; param-without-field: pts:int; read-without-params: {     flags = stream.readInt32(exception);     can_view_participants = hasFlag(f
- **`TLRPC.TL_chatFull_layer144`** (ChatFull), 1 classes
  - `TL_chatFull_layer144`: param-without-field: flags:#; param-without-field: can_set_username:true; param-without-field: has_scheduled:true; param-without-field: id:long; param-without-field: about:string; param-without-field: participants:ChatParticipants; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: pinned_msg_id:int; param-without-field: folder_id:int; param-without-field: call:InputGroupCall; param-without-field: ttl_period:int; param-without-field: groupcall_default_join_as:Peer; param-without-field: theme_emoticon:string; param-without-field: requests_pending:int; param-without-field: recent_requesters:Vector<long>; param-without-field: available_reactions:Vector<string>; read-without-params: {     flags = stream.readInt32(exception);     can_set_username = hasFlag(flags,
- **`TLRPC.TL_channelFull_layer176`**, 1 classes
  - `TL_channelFull_layer176`: not-linked: constructor 0x680b773c is not in the scheme
- **`TLRPC.TL_channelFull_layer144`** (ChatFull), 1 classes
  - `TL_channelFull_layer144`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: can_set_stickers:true; param-without-field: hidden_prehistory:true; param-without-field: can_set_location:true; param-without-field: has_scheduled:true; param-without-field: can_view_stats:true; param-without-field: blocked:true; param-without-field: flags2:#; param-without-field: can_delete_channel:true; param-without-field: id:long; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: banned_count:int; param-without-field: online_count:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:long; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int; param-without-field: stickerset:StickerSet; param-without-field: available_min_id:int; param-without-field: folder_id:int; param-without-field: linked_chat_id:long; param-without-field: location:ChannelLocation; param-without-field: slowmode_seconds:int; param-without-field: slowmode_next_send_date:int; param-without-field: stats_dc:int; param-without-field: pts:int; param-without-field: call:InputGroupCall; param-without-field: ttl_period:int; param-without-field: pending_suggestions:Vector<string>; param-without-field: groupcall_default_join_as:Peer; param-without-field: theme_emoticon:string; param-without-field: requests_pending:int; param-without-field: recent_requesters:Vector<long>; param-without-field: default_send_as:Peer; param-without-field: available_reactions:Vector<string>; read-without-params: {     flags = stream.readInt32(exception);     can_view_participants = hasFlag(f
- **`TLRPC.TL_channelFull_layer139`** (ChatFull), 1 classes
  - `TL_channelFull_layer139`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: can_set_stickers:true; param-without-field: hidden_prehistory:true; param-without-field: can_set_location:true; param-without-field: has_scheduled:true; param-without-field: can_view_stats:true; param-without-field: blocked:true; param-without-field: id:long; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: banned_count:int; param-without-field: online_count:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:long; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int; param-without-field: stickerset:StickerSet; param-without-field: available_min_id:int; param-without-field: folder_id:int; param-without-field: linked_chat_id:long; param-without-field: location:ChannelLocation; param-without-field: slowmode_seconds:int; param-without-field: slowmode_next_send_date:int; param-without-field: stats_dc:int; param-without-field: pts:int; param-without-field: call:InputGroupCall; param-without-field: ttl_period:int; param-without-field: pending_suggestions:Vector<string>; param-without-field: groupcall_default_join_as:Peer; param-without-field: theme_emoticon:string; param-without-field: requests_pending:int; param-without-field: recent_requesters:Vector<long>; param-without-field: default_send_as:Peer; param-without-field: available_reactions:Vector<string>; read-without-params: {     flags = stream.readInt32(exception);     can_view_participants = hasFlag(f
- **`TLRPC.TL_channelFull_layer103`** (ChatFull), 1 classes
  - `TL_channelFull_layer103`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: can_set_stickers:true; param-without-field: hidden_prehistory:true; param-without-field: can_view_stats:true; param-without-field: can_set_location:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: banned_count:int; param-without-field: online_count:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:int; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int; param-without-field: stickerset:StickerSet; param-without-field: available_min_id:int; param-without-field: folder_id:int; param-without-field: linked_chat_id:int; param-without-field: location:ChannelLocation; param-without-field: pts:int; read-without-params: {     flags = stream.readInt32(exception);     can_view_participants = hasFlag(f
- **`TLRPC.TL_channelFull_layer101`** (ChatFull), 1 classes
  - `TL_channelFull_layer101`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: can_set_stickers:true; param-without-field: hidden_prehistory:true; param-without-field: can_view_stats:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: banned_count:int; param-without-field: online_count:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:int; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int; param-without-field: stickerset:StickerSet; param-without-field: available_min_id:int; param-without-field: folder_id:int; param-without-field: linked_chat_id:int; param-without-field: pts:int; read-without-params: {     flags = stream.readInt32(exception);     can_view_participants = hasFlag(f
- **`TLRPC.TL_channelFull_layer99`** (ChatFull), 1 classes
  - `TL_channelFull_layer99`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: can_set_stickers:true; param-without-field: hidden_prehistory:true; param-without-field: can_view_stats:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: banned_count:int; param-without-field: online_count:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:int; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int; param-without-field: stickerset:StickerSet; param-without-field: available_min_id:int; param-without-field: folder_id:int; param-without-field: pts:int; read-without-params: {     flags = stream.readInt32(exception);     can_view_participants = hasFlag(f
- **`TLRPC.TL_channelFull_layer98`** (ChatFull), 1 classes
  - `TL_channelFull_layer98`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: can_set_stickers:true; param-without-field: hidden_prehistory:true; param-without-field: can_view_stats:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: banned_count:int; param-without-field: online_count:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:int; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int; param-without-field: stickerset:StickerSet; param-without-field: available_min_id:int; read-without-params: {     flags = stream.readInt32(exception);     can_view_participants = hasFlag(f
- **`TLRPC.TL_chatFull_layer87`** (ChatFull), 1 classes
  - `TL_chatFull_layer87`: param-without-field: id:int; param-without-field: participants:ChatParticipants; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; read-without-params: {     id = stream.readInt32(exception);     participants = TLGen_ChatParticipant
- **`TLRPC.TL_channelFull_layer89`**, 1 classes
  - `TL_channelFull_layer89`: not-linked: constructor 0xcbb62890 is not in the scheme
- **`TLRPC.TL_channelFull_layer72`** (ChatFull), 1 classes
  - `TL_channelFull_layer72`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: can_set_stickers:true; param-without-field: hidden_prehistory:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: banned_count:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:int; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int; param-without-field: stickerset:StickerSet; param-without-field: available_min_id:int; read-without-params: {     flags = stream.readInt32(exception);     can_view_participants = hasFlag(f
- **`TLRPC.TL_channelFull_layer71`** (ChatFull), 1 classes
  - `TL_channelFull_layer71`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: can_set_stickers:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: banned_count:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:int; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int; param-without-field: stickerset:StickerSet; read-without-params: {     flags = stream.readInt32(exception);     can_view_participants = hasFlag(f
- **`TLRPC.TL_chatFull_layer92`** (ChatFull), 1 classes
  - `TL_chatFull_layer92`: param-without-field: flags:#; param-without-field: id:int; param-without-field: participants:ChatParticipants; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: pinned_msg_id:int; read-without-params: {     flags = stream.readInt32(exception);     id = stream.readInt32(exception);
- **`TLRPC.TL_channelFull_layer70`** (ChatFull), 1 classes
  - `TL_channelFull_layer70`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: banned_count:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:int; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int; read-without-params: {     flags = stream.readInt32(exception);     can_view_participants = hasFlag(f
- **`TLRPC.TL_channelFull_layer52`** (ChatFull), 1 classes
  - `TL_channelFull_layer52`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: read_inbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:int; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int
- **`TLRPC.TL_channelFull_layer67`** (ChatFull), 1 classes
  - `TL_channelFull_layer67`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: can_set_username:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:int; param-without-field: migrated_from_max_id:int; param-without-field: pinned_msg_id:int; read-without-params: {     flags = stream.readInt32(exception);     can_view_participants = hasFlag(f
- **`TLRPC.TL_channelFull_layer48`** (ChatFull), 1 classes
  - `TL_channelFull_layer48`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: read_inbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite; param-without-field: bot_info:Vector<BotInfo>; param-without-field: migrated_from_chat_id:int; param-without-field: migrated_from_max_id:int
- **`TLRPC.TL_channelFull_old`** (ChatFull), 1 classes
  - `TL_channelFull_old`: param-without-field: flags:#; param-without-field: can_view_participants:true; param-without-field: id:int; param-without-field: about:string; param-without-field: participants_count:int; param-without-field: admins_count:int; param-without-field: kicked_count:int; param-without-field: read_inbox_max_id:int; param-without-field: unread_count:int; param-without-field: chat_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: exported_invite:ExportedChatInvite
- **`TLRPC.TL_botInlineMessageMediaVenue_layer77`** (BotInlineMessage), 1 classes
  - `TL_botInlineMessageMediaVenue_layer77`: param-without-field: flags:#; param-without-field: geo:GeoPoint; param-without-field: title:string; param-without-field: address:string; param-without-field: provider:string; param-without-field: venue_id:string; param-without-field: reply_markup:ReplyMarkup; read-without-params: {     flags = stream.readInt32(exception);     geo = TLGen_GeoPoint.TLdeserializ
- **`TLRPC.TL_botInlineMessageMediaAuto_layer74`** (BotInlineMessage), 1 classes
  - `TL_botInlineMessageMediaAuto_layer74`: param-without-field: flags:#; param-without-field: caption:string; param-without-field: reply_markup:ReplyMarkup; read-without-params: {     flags = stream.readInt32(exception);     message = stream.readString(excep
- **`TLRPC.TL_botInlineMessageMediaContact_layer81`** (BotInlineMessage), 1 classes
  - `TL_botInlineMessageMediaContact_layer81`: param-without-field: flags:#; param-without-field: phone_number:string; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: reply_markup:ReplyMarkup; read-without-params: {     flags = stream.readInt32(exception);     phone_number = stream.readString(
- **`TLRPC.TL_webPage_layer107`** (WebPage), 1 classes
  - `TL_webPage_layer107`: param-without-field: flags:#; param-without-field: id:long; param-without-field: url:string; param-without-field: display_url:string; param-without-field: hash:int; param-without-field: type:string; param-without-field: site_name:string; param-without-field: title:string; param-without-field: description:string; param-without-field: photo:Photo; param-without-field: embed_url:string; param-without-field: embed_type:string; param-without-field: embed_width:int; param-without-field: embed_height:int; param-without-field: duration:int; param-without-field: author:string; param-without-field: document:Document; param-without-field: documents:Vector<Document>; param-without-field: cached_page:Page; read-without-params: {     flags = stream.readInt32(exception);     id = stream.readInt64(exception);
- **`TLRPC.TL_webPage_old`** (WebPage), 1 classes
  - `TL_webPage_old`: param-without-field: flags:#; param-without-field: id:long; param-without-field: url:string; param-without-field: display_url:string; param-without-field: type:string; param-without-field: site_name:string; param-without-field: title:string; param-without-field: description:string; param-without-field: photo:Photo; param-without-field: embed_url:string; param-without-field: embed_type:string; param-without-field: embed_width:int; param-without-field: embed_height:int; param-without-field: duration:int; param-without-field: author:string; read-without-params: {     flags = stream.readInt32(exception);     id = stream.readInt64(exception);
- **`TLRPC.TL_webPageUrlPending`**, 1 classes
  - `TL_webPageUrlPending`: not-linked: constructor 0xd41a5167 is not in the scheme
- **`TLRPC.TL_webPage_layer58`** (WebPage), 1 classes
  - `TL_webPage_layer58`: param-without-field: flags:#; param-without-field: id:long; param-without-field: url:string; param-without-field: display_url:string; param-without-field: type:string; param-without-field: site_name:string; param-without-field: title:string; param-without-field: description:string; param-without-field: photo:Photo; param-without-field: embed_url:string; param-without-field: embed_type:string; param-without-field: embed_width:int; param-without-field: embed_height:int; param-without-field: duration:int; param-without-field: author:string; param-without-field: document:Document; read-without-params: {     flags = stream.readInt32(exception);     id = stream.readInt64(exception);
- **`TLRPC.TL_dialogFilterChatlist_layer195`** (DialogFilter), 1 classes
  - `TL_dialogFilterChatlist_layer195`: param-without-field: flags:#; param-without-field: has_my_invites:true; param-without-field: id:int; param-without-field: title:string; param-without-field: emoticon:string; param-without-field: color:int; param-without-field: pinned_peers:Vector<InputPeer>; param-without-field: include_peers:Vector<InputPeer>; read-without-params: {     flags = stream.readInt32(exception);     has_my_invites = hasFlag(flags, F
- **`TLRPC.TL_dialogFilterChatlist_layer175`** (DialogFilter), 1 classes
  - `TL_dialogFilterChatlist_layer175`: param-without-field: flags:#; param-without-field: has_my_invites:true; param-without-field: id:int; param-without-field: title:string; param-without-field: emoticon:string; param-without-field: pinned_peers:Vector<InputPeer>; param-without-field: include_peers:Vector<InputPeer>; read-without-params: {     flags = stream.readInt32(exception);     has_my_invites = hasFlag(flags, F
- **`TLRPC.TL_dialogFilter_layer195`** (DialogFilter), 1 classes
  - `TL_dialogFilter_layer195`: param-without-field: flags:#; param-without-field: contacts:true; param-without-field: non_contacts:true; param-without-field: groups:true; param-without-field: broadcasts:true; param-without-field: bots:true; param-without-field: exclude_muted:true; param-without-field: exclude_read:true; param-without-field: exclude_archived:true; param-without-field: id:int; param-without-field: title:string; param-without-field: emoticon:string; param-without-field: color:int; param-without-field: pinned_peers:Vector<InputPeer>; param-without-field: include_peers:Vector<InputPeer>; param-without-field: exclude_peers:Vector<InputPeer>; read-without-params: {     flags = stream.readInt32(exception);     contacts = hasFlag(flags, FLAG_0)
- **`TLRPC.TL_dialogFilter_layer175`** (DialogFilter), 1 classes
  - `TL_dialogFilter_layer175`: param-without-field: flags:#; param-without-field: contacts:true; param-without-field: non_contacts:true; param-without-field: groups:true; param-without-field: broadcasts:true; param-without-field: bots:true; param-without-field: exclude_muted:true; param-without-field: exclude_read:true; param-without-field: exclude_archived:true; param-without-field: id:int; param-without-field: title:string; param-without-field: emoticon:string; param-without-field: pinned_peers:Vector<InputPeer>; param-without-field: include_peers:Vector<InputPeer>; param-without-field: exclude_peers:Vector<InputPeer>; read-without-params: {     flags = stream.readInt32(exception);     contacts = hasFlag(flags, FLAG_0)
- **`TLRPC.TL_userContact_old2`** (User), 2 classes
  - `TL_userContact_old2`: param-without-field: id:int; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: access_hash:long; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; read-without-params: {     id = stream.readInt32(exception);     first_name = stream.readString(excep
  - `TL_userContact_old`: param-without-field: id:int; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: access_hash:long; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; read-without-params: {     id = stream.readInt32(exception);     first_name = stream.readString(excep
- **`TLRPC.TL_user_layer216`** (User), 1 classes
  - `TL_user_layer216`: param-without-field: flags:#; param-without-field: self:true; param-without-field: contact:true; param-without-field: mutual_contact:true; param-without-field: deleted:true; param-without-field: bot:true; param-without-field: bot_chat_history:true; param-without-field: bot_nochats:true; param-without-field: verified:true; param-without-field: restricted:true; param-without-field: min:true; param-without-field: bot_inline_geo:true; param-without-field: support:true; param-without-field: scam:true; param-without-field: apply_min_photo:true; param-without-field: fake:true; param-without-field: bot_attach_menu:true; param-without-field: premium:true; param-without-field: attach_menu_enabled:true; param-without-field: flags2:#; param-without-field: bot_can_edit:true; param-without-field: close_friend:true; param-without-field: stories_hidden:true; param-without-field: stories_unavailable:true; param-without-field: contact_require_premium:true; param-without-field: bot_business:true; param-without-field: bot_has_main_app:true; param-without-field: bot_forum_view:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; param-without-field: bot_info_version:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: bot_inline_placeholder:string; param-without-field: lang_code:string; param-without-field: emoji_status:EmojiStatus; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:PeerColor; param-without-field: profile_color:PeerColor; param-without-field: bot_active_users:int; param-without-field: bot_verification_icon:long; param-without-field: send_paid_messages_stars:long; read-without-params: {     flags = stream.readInt32(exception);     self = hasFlag(flags, FLAG_10);
- **`TLRPC.TL_user_layer199`** (User), 1 classes
  - `TL_user_layer199`: param-without-field: flags:#; param-without-field: self:true; param-without-field: contact:true; param-without-field: mutual_contact:true; param-without-field: deleted:true; param-without-field: bot:true; param-without-field: bot_chat_history:true; param-without-field: bot_nochats:true; param-without-field: verified:true; param-without-field: restricted:true; param-without-field: min:true; param-without-field: bot_inline_geo:true; param-without-field: support:true; param-without-field: scam:true; param-without-field: apply_min_photo:true; param-without-field: fake:true; param-without-field: bot_attach_menu:true; param-without-field: premium:true; param-without-field: attach_menu_enabled:true; param-without-field: flags2:#; param-without-field: bot_can_edit:true; param-without-field: close_friend:true; param-without-field: stories_hidden:true; param-without-field: stories_unavailable:true; param-without-field: contact_require_premium:true; param-without-field: bot_business:true; param-without-field: bot_has_main_app:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; param-without-field: bot_info_version:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: bot_inline_placeholder:string; param-without-field: lang_code:string; param-without-field: emoji_status:EmojiStatus; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:PeerColor; param-without-field: profile_color:PeerColor; param-without-field: bot_active_users:int; param-without-field: bot_verification_icon:long; read-without-params: {     flags = stream.readInt32(exception);     self = hasFlag(flags, FLAG_10);
- **`TLRPC.TL_user_layer195`** (User), 1 classes
  - `TL_user_layer195`: param-without-field: flags:#; param-without-field: self:true; param-without-field: contact:true; param-without-field: mutual_contact:true; param-without-field: deleted:true; param-without-field: bot:true; param-without-field: bot_chat_history:true; param-without-field: bot_nochats:true; param-without-field: verified:true; param-without-field: restricted:true; param-without-field: min:true; param-without-field: bot_inline_geo:true; param-without-field: support:true; param-without-field: scam:true; param-without-field: apply_min_photo:true; param-without-field: fake:true; param-without-field: bot_attach_menu:true; param-without-field: premium:true; param-without-field: attach_menu_enabled:true; param-without-field: flags2:#; param-without-field: bot_can_edit:true; param-without-field: close_friend:true; param-without-field: stories_hidden:true; param-without-field: stories_unavailable:true; param-without-field: contact_require_premium:true; param-without-field: bot_business:true; param-without-field: bot_has_main_app:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; param-without-field: bot_info_version:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: bot_inline_placeholder:string; param-without-field: lang_code:string; param-without-field: emoji_status:EmojiStatus; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:PeerColor; param-without-field: profile_color:PeerColor; param-without-field: bot_active_users:int; read-without-params: {     flags = stream.readInt32(exception);     self = hasFlag(flags, FLAG_10);
- **`TLRPC.TL_user_layer185`**, 1 classes
  - `TL_user_layer185`: not-linked: constructor 0x4fe9cce0 is not in the scheme
- **`TLRPC.TL_user_layer184`** (User), 1 classes
  - `TL_user_layer184`: param-without-field: flags:#; param-without-field: self:true; param-without-field: contact:true; param-without-field: mutual_contact:true; param-without-field: deleted:true; param-without-field: bot:true; param-without-field: bot_chat_history:true; param-without-field: bot_nochats:true; param-without-field: verified:true; param-without-field: restricted:true; param-without-field: min:true; param-without-field: bot_inline_geo:true; param-without-field: support:true; param-without-field: scam:true; param-without-field: apply_min_photo:true; param-without-field: fake:true; param-without-field: bot_attach_menu:true; param-without-field: premium:true; param-without-field: attach_menu_enabled:true; param-without-field: flags2:#; param-without-field: bot_can_edit:true; param-without-field: close_friend:true; param-without-field: stories_hidden:true; param-without-field: stories_unavailable:true; param-without-field: contact_require_premium:true; param-without-field: bot_business:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; param-without-field: bot_info_version:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: bot_inline_placeholder:string; param-without-field: lang_code:string; param-without-field: emoji_status:EmojiStatus; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:PeerColor; param-without-field: profile_color:PeerColor; read-without-params: {     flags = stream.readInt32(exception);     self = hasFlag(flags, FLAG_10);
- **`TLRPC.TL_user_layer166`** (User), 1 classes
  - `TL_user_layer166`: param-without-field: flags:#; param-without-field: self:true; param-without-field: contact:true; param-without-field: mutual_contact:true; param-without-field: deleted:true; param-without-field: bot:true; param-without-field: bot_chat_history:true; param-without-field: bot_nochats:true; param-without-field: verified:true; param-without-field: restricted:true; param-without-field: min:true; param-without-field: bot_inline_geo:true; param-without-field: support:true; param-without-field: scam:true; param-without-field: apply_min_photo:true; param-without-field: fake:true; param-without-field: bot_attach_menu:true; param-without-field: premium:true; param-without-field: attach_menu_enabled:true; param-without-field: flags2:#; param-without-field: bot_can_edit:true; param-without-field: close_friend:true; param-without-field: stories_hidden:true; param-without-field: stories_unavailable:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; param-without-field: bot_info_version:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: bot_inline_placeholder:string; param-without-field: lang_code:string; param-without-field: emoji_status:EmojiStatus; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:int; param-without-field: background_emoji_id:long; read-without-params: {     flags = stream.readInt32(exception);     self = hasFlag(flags, FLAG_10);
- **`TLRPC.TL_user_layer165`** (User), 1 classes
  - `TL_user_layer165`: param-without-field: flags:#; param-without-field: self:true; param-without-field: contact:true; param-without-field: mutual_contact:true; param-without-field: deleted:true; param-without-field: bot:true; param-without-field: bot_chat_history:true; param-without-field: bot_nochats:true; param-without-field: verified:true; param-without-field: restricted:true; param-without-field: min:true; param-without-field: bot_inline_geo:true; param-without-field: support:true; param-without-field: scam:true; param-without-field: apply_min_photo:true; param-without-field: fake:true; param-without-field: bot_attach_menu:true; param-without-field: premium:true; param-without-field: attach_menu_enabled:true; param-without-field: flags2:#; param-without-field: bot_can_edit:true; param-without-field: close_friend:true; param-without-field: stories_hidden:true; param-without-field: stories_unavailable:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; param-without-field: bot_info_version:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: bot_inline_placeholder:string; param-without-field: lang_code:string; param-without-field: emoji_status:EmojiStatus; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; read-without-params: {     flags = stream.readInt32(exception);     self = hasFlag(flags, FLAG_10);
- **`TLRPC.TL_user_layer104`** (User), 1 classes
  - `TL_user_layer104`: param-without-field: flags:#; param-without-field: self:true; param-without-field: contact:true; param-without-field: mutual_contact:true; param-without-field: deleted:true; param-without-field: bot:true; param-without-field: bot_chat_history:true; param-without-field: bot_nochats:true; param-without-field: verified:true; param-without-field: restricted:true; param-without-field: min:true; param-without-field: bot_inline_geo:true; param-without-field: support:true; param-without-field: scam:true; param-without-field: id:int; param-without-field: access_hash:long; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; param-without-field: bot_info_version:int; param-without-field: restriction_reason:string; param-without-field: bot_inline_placeholder:string; param-without-field: lang_code:string; read-without-params: {     flags = stream.readInt32(exception);     self = hasFlag(flags, FLAG_10);
- **`TLRPC.TL_userSelf_old3`** (User), 3 classes
  - `TL_userSelf_old`: param-without-field: id:int; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus
  - `TL_userSelf_old3`: param-without-field: id:int; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; read-without-params: {     id = stream.readInt32(exception);     first_name = stream.readString(excep
  - `TL_userSelf_old2`: param-without-field: id:int; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus
- **`TLRPC.TL_userDeleted_old2`** (User), 2 classes
  - `TL_userDeleted_old2`: param-without-field: id:int; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; read-without-params: {     id = stream.readInt32(exception);     first_name = stream.readString(excep
  - `TL_userDeleted_old`: param-without-field: id:int; param-without-field: first_name:string; param-without-field: last_name:string; read-without-params: {     id = stream.readInt32(exception);     first_name = stream.readString(excep
- **`TLRPC.TL_userRequest_old2`** (User), 2 classes
  - `TL_userRequest_old`: param-without-field: id:int; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: access_hash:long; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; read-without-params: {     id = stream.readInt32(exception);     first_name = stream.readString(excep
  - `TL_userRequest_old2`: param-without-field: id:int; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: access_hash:long; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; read-without-params: {     id = stream.readInt32(exception);     first_name = stream.readString(excep
- **`TLRPC.TL_userForeign_old2`** (User), 2 classes
  - `TL_userForeign_old`: param-without-field: id:int; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: access_hash:long; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; read-without-params: {     id = stream.readInt32(exception);     first_name = stream.readString(excep
  - `TL_userForeign_old2`: param-without-field: id:int; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: access_hash:long; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; read-without-params: {     id = stream.readInt32(exception);     first_name = stream.readString(excep
- **`TLRPC.TL_user_layer65`** (User), 1 classes
  - `TL_user_layer65`: param-without-field: flags:#; param-without-field: self:true; param-without-field: contact:true; param-without-field: mutual_contact:true; param-without-field: deleted:true; param-without-field: bot:true; param-without-field: bot_chat_history:true; param-without-field: bot_nochats:true; param-without-field: verified:true; param-without-field: restricted:true; param-without-field: min:true; param-without-field: bot_inline_geo:true; param-without-field: id:int; param-without-field: access_hash:long; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; param-without-field: bot_info_version:int; param-without-field: restriction_reason:string; param-without-field: bot_inline_placeholder:string; read-without-params: {     flags = stream.readInt32(exception);     self = hasFlag(flags, FLAG_10);
- **`TLRPC.TL_user_old`** (User), 1 classes
  - `TL_user_old`: param-without-field: flags:#; param-without-field: self:true; param-without-field: contact:true; param-without-field: mutual_contact:true; param-without-field: deleted:true; param-without-field: bot:true; param-without-field: bot_chat_history:true; param-without-field: bot_nochats:true; param-without-field: verified:true; param-without-field: id:int; param-without-field: access_hash:long; param-without-field: first_name:string; param-without-field: last_name:string; param-without-field: username:string; param-without-field: phone:string; param-without-field: photo:UserProfilePhoto; param-without-field: status:UserStatus; param-without-field: bot_info_version:int
- **`TLRPC.TL_messageActionLoginUnknownLocation`**, 1 classes
  - `TL_messageActionLoginUnknownLocation`: not-linked: constructor 0x555555F5 is not in the scheme
- **`TLRPC.TL_messageEncryptedAction`**, 1 classes
  - `TL_messageEncryptedAction`: not-linked: constructor 0x555555F7 is not in the scheme
- **`TLRPC.TL_messageActionPhoneNumberRequest`**, 1 classes
  - `TL_messageActionPhoneNumberRequest`: not-linked: constructor 0x1baa035 is not in the scheme
- **`TLRPC.TL_messageActionSetSameChatWallPaper`** (MessageAction), 1 classes
  - `TL_messageActionSetSameChatWallPaper`: param-without-field: wallpaper:WallPaper; read-without-params: {     wallpaper = TLGen_WallPaper.TLdeserialize(stream, stream.readInt32(excepti
- **`TLRPC.TL_messageActionCreatedBroadcastList`**, 1 classes
  - `TL_messageActionCreatedBroadcastList`: not-linked: constructor 0x55555557 is not in the scheme
- **`TLRPC.TL_messageActionUserJoined`**, 1 classes
  - `TL_messageActionUserJoined`: not-linked: constructor 0x55555550 is not in the scheme
- **`TLRPC.TL_messageActionUserUpdatedPhoto`**, 1 classes
  - `TL_messageActionUserUpdatedPhoto`: not-linked: constructor 0x55555551 is not in the scheme
- **`TLRPC.TL_messageActionChatAddUser_old`** (MessageAction), 1 classes
  - `TL_messageActionChatAddUser_old`: param-without-field: user_id:int; read-without-params: {     user_id = stream.readInt32(exception); }
- **`TLRPC.TL_messageActionTTLChange`**, 1 classes
  - `TL_messageActionTTLChange`: not-linked: constructor 0x55555552 is not in the scheme
- **`TLRPC.TL_messageActionBotAllowed_layer153`** (MessageAction), 1 classes
  - `TL_messageActionBotAllowed_layer153`: param-without-field: domain:string; read-without-params: {     domain = stream.readString(exception); }
- **`TLRPC.TL_messageActionGiftPremium_layer216`** (MessageAction), 1 classes
  - `TL_messageActionGiftPremium_layer216`: param-without-field: flags:#; param-without-field: currency:string; param-without-field: amount:long; param-without-field: months:int; param-without-field: crypto_currency:string; param-without-field: crypto_amount:long; param-without-field: message:TextWithEntities; read-without-params: {     flags = stream.readInt32(exception);     currency = stream.readString(exce
- **`TLRPC.TL_messageActionGiftPremium_layer189`** (MessageAction), 1 classes
  - `TL_messageActionGiftPremium_layer189`: param-without-field: flags:#; param-without-field: currency:string; param-without-field: amount:long; param-without-field: months:int; param-without-field: crypto_currency:string; param-without-field: crypto_amount:long; read-without-params: {     flags = stream.readInt32(exception);     currency = stream.readString(exce
- **`TLRPC.DecryptedMessage`** (DecryptedMessage), 7 classes
  - `TL_decryptedMessage`: custom-read: at op 1: actual '  trueflags flags: silent<-flags.5' vs generated 'random_id = int64'
  - `TL_decryptedMessage_layer45`: custom-read: at op 16: actual 'custom: TlUtils.validateEntities(entities, message);' vs generated '<end>'
- **`TLRPC.TL_invoice_layer163`** (Invoice), 1 classes
  - `TL_invoice_layer163`: param-without-field: flags:#; param-without-field: test:true; param-without-field: name_requested:true; param-without-field: phone_requested:true; param-without-field: email_requested:true; param-without-field: shipping_address_requested:true; param-without-field: flexible:true; param-without-field: phone_to_provider:true; param-without-field: email_to_provider:true; param-without-field: recurring:true; param-without-field: currency:string; param-without-field: prices:Vector<LabeledPrice>; param-without-field: max_tip_amount:long; param-without-field: suggested_tip_amounts:Vector<long>; param-without-field: recurring_terms_url:string; read-without-params: {     flags = stream.readInt32(exception);     test = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_messageReactor_old`**, 1 classes
  - `TL_messageReactor_old`: not-linked: constructor 0xef00d448 is not in the scheme
- **`TLRPC.TL_messageReactionsOld`** (MessageReactions), 1 classes
  - `TL_messageReactionsOld`: param-without-field: flags:#; param-without-field: min:true; param-without-field: can_see_list:true; param-without-field: results:Vector<ReactionCount>; param-without-field: recent_reactons:Vector<MessageUserReaction>; read-without-params: {     flags = stream.readInt32(exception);     min = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_messageReactions_layer137`**, 1 classes
  - `TL_messageReactions_layer137`: not-linked: constructor 0xb87a24d1 is not in the scheme
- **`TLRPC.Video`** (Video), 7 classes
  - `TL_video_old3`: type-mismatch: user_id: TL int vs Java long
  - `TL_videoEncrypted`: not-linked: constructor 0x55555553 is not in the scheme
  - `TL_video_old`: type-mismatch: user_id: TL int vs Java long
  - `TL_video_old2`: type-mismatch: user_id: TL int vs Java long
- **`TLRPC.MessageReplyHeader`** (MessageReplyHeader), 10 classes
  - `TL_messageReplyStoryHeader_layer174`: param-without-field: user_id:long
  - `TL_messageReplyHeader`: custom-read: at op 34: actual '  custom: RichQuote.fillFlat(this);' vs generated '}'
  - `TL_messageReplyHeader_layer165_2`: not-linked: constructor 0x3d5c1693 is not in the scheme
- **`TLRPC.Document`** (Document), 11 classes
  - `TL_document_layer92`: type-mismatch: size: TL int vs Java long; param-without-field: thumb:PhotoSize
  - `TL_document_layer82`: type-mismatch: size: TL int vs Java long; param-without-field: thumb:PhotoSize
  - `TL_documentEncrypted_old`: not-linked: constructor 0x55555556 is not in the scheme
  - `TL_document`: custom-read: at op 8: actual '  thumbs = custom Vector.deserialize(stream, (s, c, e) -> PhotoSize.TLdeserialize(0, id, 0, s, c, e), exception)' vs generated '  
  - `TL_document_layer142`: type-mismatch: size: TL int vs Java long
  - `TL_document_layer113`: type-mismatch: size: TL int vs Java long
  - `TL_document_old`: type-mismatch: user_id: TL int vs Java long; type-mismatch: size: TL int vs Java long; param-without-field: thumb:PhotoSize
  - `TL_documentEncrypted`: not-linked: constructor 0x55555558 is not in the scheme
  - `TL_document_layer53`: type-mismatch: size: TL int vs Java long; param-without-field: thumb:PhotoSize
- **`TLRPC.TL_stickerSetFullCovered_layer146`** (StickerSetCovered), 1 classes
  - `TL_stickerSetFullCovered_layer146`: param-without-field: set:StickerSet; param-without-field: packs:Vector<StickerPack>; param-without-field: documents:Vector<Document>; read-without-params: {     set = StickerSet.TLdeserialize(stream, stream.readInt32(exception), except
- **`TLRPC.TL_userStatusHidden`**, 1 classes
  - `TL_userStatusHidden`: not-linked: constructor 0xcf7d64b1 is not in the scheme
- **`TLRPC.UserProfilePhoto`** (UserProfilePhoto), 8 classes
  - `TL_userProfilePhoto_layer127`: custom-read: at op 7: actual '  custom: try { strippedBitmap = new BitmapDrawable(ImageLoader.getStrippedPhotoBitmap(stripped_thumb, "b")); } catch (Throwable e
  - `TL_userProfilePhoto`: custom-read: at op 7: actual 'photo_small = custom new TL_fileLocationToBeDeprecated()' vs generated '<end>'
- **`TLRPC.MessageEntity`** (MessageEntity), 29 classes
  - `TL_messageEntityMentionName_layer131`: type-mismatch: user_id: TL int vs Java long
  - `TL_messageEntityFormattedDate`: custom-read: at op 1: actual 'offset = int32' vs generated '  trueflags flags: day_of_week<-flags.5, long_date<-flags.4, long_time<-flags.2, relative<-flags.0, 
- **`TLRPC.Photo`** (Photo), 9 classes
  - `TL_photo_old2`: type-mismatch: user_id: TL int vs Java long
  - `TL_photo_old`: type-mismatch: user_id: TL int vs Java long
  - `TL_photo`: custom-read: at op 6: actual 'sizes = custom Vector.deserialize(stream, (s, c, e) -> PhotoSize.TLdeserialize(id, 0, 0, s, c, e), exception)' vs generated 'sizes
- **`TLRPC.EncryptedChat`** (EncryptedChat), 13 classes
  - `TL_encryptedChatRequested_layer131`: type-mismatch: admin_id: TL int vs Java long; type-mismatch: participant_id: TL int vs Java long
  - `TL_encryptedChatRequested_old`: type-mismatch: admin_id: TL int vs Java long; type-mismatch: participant_id: TL int vs Java long
  - `TL_encryptedChatRequested_layer115`: type-mismatch: admin_id: TL int vs Java long; type-mismatch: participant_id: TL int vs Java long
  - `TL_encryptedChat_layer131`: type-mismatch: admin_id: TL int vs Java long; type-mismatch: participant_id: TL int vs Java long
  - `TL_encryptedChat_old`: type-mismatch: admin_id: TL int vs Java long; type-mismatch: participant_id: TL int vs Java long
  - `TL_encryptedChatWaiting_layer131`: type-mismatch: admin_id: TL int vs Java long; type-mismatch: participant_id: TL int vs Java long
- **`TLRPC.TL_poll_layer223`** (Poll), 1 classes
  - `TL_poll_layer223`: param-without-field: id:long; param-without-field: flags:#; param-without-field: closed:true; param-without-field: public_voters:true; param-without-field: multiple_choice:true; param-without-field: quiz:true; param-without-field: question:TextWithEntities; param-without-field: answers:Vector<PollAnswer>; param-without-field: close_period:int; param-without-field: close_date:int; read-without-params: {     id = stream.readInt64(exception);     flags = stream.readInt32(exception);
- **`TLRPC.TL_poll_layer178`** (Poll), 1 classes
  - `TL_poll_layer178`: param-without-field: id:long; param-without-field: flags:#; param-without-field: closed:true; param-without-field: public_voters:true; param-without-field: multiple_choice:true; param-without-field: quiz:true; param-without-field: question:string; param-without-field: answers:Vector<PollAnswer>; param-without-field: close_period:int; param-without-field: close_date:int; read-without-params: {     id = stream.readInt64(exception);     flags = stream.readInt32(exception);
- **`TLRPC.TL_poll_toDelete`**, 1 classes
  - `TL_poll_toDelete`: not-linked: constructor 0xaf746786 is not in the scheme
- **`TLRPC.TL_poll_layer111`** (Poll), 1 classes
  - `TL_poll_layer111`: param-without-field: id:long; param-without-field: flags:#; param-without-field: closed:true; param-without-field: public_voters:true; param-without-field: multiple_choice:true; param-without-field: quiz:true; param-without-field: question:string; param-without-field: answers:Vector<PollAnswer>; read-without-params: {     id = stream.readInt64(exception);     flags = stream.readInt32(exception);
- **`TLRPC.TL_messages_botResults_layer71`** (messages.BotResults), 1 classes
  - `TL_messages_botResults_layer71`: param-without-field: flags:#; param-without-field: gallery:true; param-without-field: query_id:long; param-without-field: next_offset:string; param-without-field: switch_pm:InlineBotSwitchPM; param-without-field: results:Vector<BotInlineResult>; param-without-field: cache_time:int; read-without-params: {     flags = stream.readInt32(exception);     gallery = hasFlag(flags, FLAG_0);
- **`TLRPC.Theme`** (Theme), 6 classes
  - `TL_theme_layer133`: type-mismatch: settings: TL ThemeSettings vs Java ArrayList<TLGen_ThemeSettings>
  - `TL_theme_layer131`: type-mismatch: settings: TL ThemeSettings vs Java ArrayList<TLGen_ThemeSettings>
- **`TLRPC.TL_webDocument_layer81`** (WebDocument), 1 classes
  - `TL_webDocument_layer81`: param-without-field: url:string; param-without-field: access_hash:long; param-without-field: size:int; param-without-field: mime_type:string; param-without-field: attributes:Vector<DocumentAttribute>; param-without-field: dc_id:int; read-without-params: {     url = stream.readString(exception);     access_hash = stream.readInt64(exc
- **`TLRPC.TL_help_promoData_layer202`** (help.PromoData), 1 classes
  - `TL_help_promoData_layer202`: param-without-field: flags:#; param-without-field: proxy:true; param-without-field: expires:int; param-without-field: peer:Peer; param-without-field: chats:Vector<Chat>; param-without-field: users:Vector<User>; param-without-field: psa_type:string; param-without-field: psa_message:string; read-without-params: {     flags = stream.readInt32(exception);     proxy = hasFlag(flags, FLAG_0);
- **`TLRPC.ChannelParticipant`** (ChannelParticipant), 28 classes
  - `TL_channelParticipant`: custom-read: at op 1: actual 'peer = custom new TLGen_Peer_peerUser()' vs generated 'user_id = int64'; custom-write: at op 2: actual 'custom: stream.writeInt64(peer.user_id);' vs generated 'write int64 user_id'
  - `TL_channelParticipant_layer222`: custom-read: at op 1: actual 'peer = custom new TLGen_Peer_peerUser()' vs generated 'user_id = int64'; custom-write: at op 2: actual 'custom: stream.writeInt64(peer.user_id);' vs generated 'write int64 user_id'
  - `TL_channelParticipant_layer185`: custom-read: at op 0: actual 'peer = custom new TLGen_Peer_peerUser()' vs generated 'user_id = int64'; custom-write: at op 1: actual 'custom: stream.writeInt64(peer.user_id);' vs generated 'write int64 user_id'
  - `TL_channelParticipantSelf`: param-without-field: via_request:true
  - `TL_channelParticipantSelf_layer222`: param-without-field: via_request:true
  - `TL_channelParticipantSelf_layer185`: param-without-field: via_request:true
  - `TL_channelParticipantSelf_layer133`: custom-read: at op 0: actual 'peer = custom new TLGen_Peer_peerUser()' vs generated 'user_id = int64'; custom-write: at op 1: actual 'custom: stream.writeInt64(peer.user_id);' vs generated 'write int64 user_id'
  - `TL_channelParticipantCreator`: custom-read: at op 1: actual 'peer = custom new TLGen_Peer_peerUser()' vs generated 'user_id = int64'; custom-write: at op 2: actual 'custom: stream.writeInt64(peer.user_id);' vs generated 'write int64 user_id'
  - `TL_channelParticipantAdmin`: custom-read: at op 2: actual 'peer = custom new TLGen_Peer_peerUser()' vs generated 'user_id = int64'; custom-write: at op 2: actual 'custom: stream.writeInt64(peer.user_id);' vs generated 'write int64 user_id'
  - `TL_channelParticipantBanned_layer125`: type-mismatch: user_id: TL int vs Java long; type-mismatch: kicked_by: TL int vs Java long
  - `TL_channelParticipantLeft_layer125`: type-mismatch: user_id: TL int vs Java long; read-without-params: {     peer = new TLGen_Peer_peerUser();     peer.user_id = stream.readInt32(exce
  - `TL_channelParticipantBanned_layer131`: type-mismatch: kicked_by: TL int vs Java long
  - ... 12 more
- **`TLRPC.TL_chatParticipants_old`** (ChatParticipants), 1 classes
  - `TL_chatParticipants_old`: param-without-field: chat_id:int; param-without-field: admin_id:int; param-without-field: participants:Vector<ChatParticipant>; param-without-field: version:int; read-without-params: {     chat_id = stream.readInt32(exception);     admin_id = stream.readInt32(exc
- **`TLRPC.TL_chatParticipantsForbidden_old`** (ChatParticipants), 1 classes
  - `TL_chatParticipantsForbidden_old`: param-without-field: chat_id:int; read-without-params: {     chat_id = stream.readInt32(exception); }
- **`TLRPC.DecryptedMessageMedia`** (DecryptedMessageMedia), 17 classes
  - `TL_decryptedMessageMediaAudio`: type-mismatch: size: TL int vs Java long
  - `TL_decryptedMessageMediaContact`: type-mismatch: user_id: TL int vs Java long
  - `TL_decryptedMessageMediaDocument_layer101`: type-mismatch: size: TL int vs Java long
  - `TL_decryptedMessageMediaPhoto`: type-mismatch: size: TL int vs Java long
  - `TL_decryptedMessageMediaVideo`: type-mismatch: size: TL int vs Java long
  - `TL_decryptedMessageMediaDocument_layer8`: type-mismatch: size: TL int vs Java long
  - `TL_decryptedMessageMediaVideo_layer8`: type-mismatch: size: TL int vs Java long
  - `TL_decryptedMessageMediaExternalDocument`: type-mismatch: size: TL int vs Java long
  - `TL_decryptedMessageMediaVideo_layer17`: type-mismatch: size: TL int vs Java long
  - `TL_decryptedMessageMediaAudio_layer8`: type-mismatch: size: TL int vs Java long
  - `TL_decryptedMessageMediaPhoto_layer8`: type-mismatch: size: TL int vs Java long
- **`TLRPC.ChatParticipant`** (ChatParticipant), 10 classes
  - `TL_chatParticipantAdmin_layer131`: type-mismatch: user_id: TL int vs Java long; type-mismatch: inviter_id: TL int vs Java long
  - `TL_chatParticipant_layer131`: type-mismatch: user_id: TL int vs Java long; type-mismatch: inviter_id: TL int vs Java long
  - `TL_chatParticipantCreator_layer131`: type-mismatch: user_id: TL int vs Java long; read-without-params: {     user_id = stream.readInt32(exception); }
- **`TLRPC.TL_channelAdminLogEventActionChangeTheme`**, 1 classes
  - `TL_channelAdminLogEventActionChangeTheme`: not-linked: constructor 0xfe69018d is not in the scheme
- **`TLRPC.TL_channelAdminRights_layer92`** (ChannelAdminRights), 1 classes
  - `TL_channelAdminRights_layer92`: custom-read: at op 1: actual '  trueflags flags: add_admins<-flags.9, ban_users<-flags.4, change_info<-flags.0, delete_messages<-flags.3, edit_messages<-flags.2
- **`TLRPC.TL_chatForbidden_old`** (Chat), 1 classes
  - `TL_chatForbidden_old`: param-without-field: id:int; param-without-field: title:string; param-without-field: date:int; read-without-params: {     id = stream.readInt32(exception);     title = stream.readString(exception)
- **`TLRPC.TL_chat_old2`** (Chat), 1 classes
  - `TL_chat_old2`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: kicked:true; param-without-field: left:true; param-without-field: admins_enabled:true; param-without-field: admin:true; param-without-field: id:int; param-without-field: title:string; param-without-field: photo:ChatPhoto; param-without-field: participants_count:int; param-without-field: date:int; param-without-field: version:int; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_chat_layer131`** (Chat), 1 classes
  - `TL_chat_layer131`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: kicked:true; param-without-field: left:true; param-without-field: deactivated:true; param-without-field: call_active:true; param-without-field: call_not_empty:true; param-without-field: id:int; param-without-field: title:string; param-without-field: photo:ChatPhoto; param-without-field: participants_count:int; param-without-field: date:int; param-without-field: version:int; param-without-field: migrated_to:InputChannel; param-without-field: admin_rights:ChatAdminRights; param-without-field: default_banned_rights:ChatBannedRights; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer48`** (Chat), 1 classes
  - `TL_channel_layer48`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: kicked:true; param-without-field: left:true; param-without-field: editor:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: democracy:true; param-without-field: signatures:true; param-without-field: id:int; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: version:int; param-without-field: restriction_reason:string
- **`TLRPC.TL_channel_layer216`** (Chat), 1 classes
  - `TL_channel_layer216`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: scam:true; param-without-field: has_link:true; param-without-field: has_geo:true; param-without-field: slowmode_enabled:true; param-without-field: call_active:true; param-without-field: call_not_empty:true; param-without-field: fake:true; param-without-field: gigagroup:true; param-without-field: noforwards:true; param-without-field: join_to_send:true; param-without-field: join_request:true; param-without-field: forum:true; param-without-field: flags2:#; param-without-field: stories_hidden:true; param-without-field: stories_hidden_min:true; param-without-field: stories_unavailable:true; param-without-field: signature_profiles:true; param-without-field: autotranslation:true; param-without-field: broadcast_messages_allowed:true; param-without-field: monoforum:true; param-without-field: forum_tabs:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: admin_rights:ChatAdminRights; param-without-field: banned_rights:ChatBannedRights; param-without-field: default_banned_rights:ChatBannedRights; param-without-field: participants_count:int; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:PeerColor; param-without-field: profile_color:PeerColor; param-without-field: emoji_status:EmojiStatus; param-without-field: level:int; param-without-field: subscription_until_date:int; param-without-field: bot_verification_icon:long; param-without-field: send_paid_messages_stars:long; param-without-field: linked_monoforum_id:long; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer203`** (Chat), 1 classes
  - `TL_channel_layer203`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: scam:true; param-without-field: has_link:true; param-without-field: has_geo:true; param-without-field: slowmode_enabled:true; param-without-field: call_active:true; param-without-field: call_not_empty:true; param-without-field: fake:true; param-without-field: gigagroup:true; param-without-field: noforwards:true; param-without-field: join_to_send:true; param-without-field: join_request:true; param-without-field: forum:true; param-without-field: flags2:#; param-without-field: stories_hidden:true; param-without-field: stories_hidden_min:true; param-without-field: stories_unavailable:true; param-without-field: signature_profiles:true; param-without-field: autotranslation:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: admin_rights:ChatAdminRights; param-without-field: banned_rights:ChatBannedRights; param-without-field: default_banned_rights:ChatBannedRights; param-without-field: participants_count:int; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:PeerColor; param-without-field: profile_color:PeerColor; param-without-field: emoji_status:EmojiStatus; param-without-field: level:int; param-without-field: subscription_until_date:int; param-without-field: bot_verification_icon:long; param-without-field: send_paid_messages_stars:long; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer199`** (Chat), 1 classes
  - `TL_channel_layer199`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: scam:true; param-without-field: has_link:true; param-without-field: has_geo:true; param-without-field: slowmode_enabled:true; param-without-field: call_active:true; param-without-field: call_not_empty:true; param-without-field: fake:true; param-without-field: gigagroup:true; param-without-field: noforwards:true; param-without-field: join_to_send:true; param-without-field: join_request:true; param-without-field: forum:true; param-without-field: flags2:#; param-without-field: stories_hidden:true; param-without-field: stories_hidden_min:true; param-without-field: stories_unavailable:true; param-without-field: signature_profiles:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: admin_rights:ChatAdminRights; param-without-field: banned_rights:ChatBannedRights; param-without-field: default_banned_rights:ChatBannedRights; param-without-field: participants_count:int; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:PeerColor; param-without-field: profile_color:PeerColor; param-without-field: emoji_status:EmojiStatus; param-without-field: level:int; param-without-field: subscription_until_date:int; param-without-field: bot_verification_icon:long; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer195`** (Chat), 1 classes
  - `TL_channel_layer195`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: scam:true; param-without-field: has_link:true; param-without-field: has_geo:true; param-without-field: slowmode_enabled:true; param-without-field: call_active:true; param-without-field: call_not_empty:true; param-without-field: fake:true; param-without-field: gigagroup:true; param-without-field: noforwards:true; param-without-field: join_to_send:true; param-without-field: join_request:true; param-without-field: forum:true; param-without-field: flags2:#; param-without-field: stories_hidden:true; param-without-field: stories_hidden_min:true; param-without-field: stories_unavailable:true; param-without-field: signature_profiles:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: admin_rights:ChatAdminRights; param-without-field: banned_rights:ChatBannedRights; param-without-field: default_banned_rights:ChatBannedRights; param-without-field: participants_count:int; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:PeerColor; param-without-field: profile_color:PeerColor; param-without-field: emoji_status:EmojiStatus; param-without-field: level:int; param-without-field: subscription_until_date:int; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer185`** (Chat), 1 classes
  - `TL_channel_layer185`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: scam:true; param-without-field: has_link:true; param-without-field: has_geo:true; param-without-field: slowmode_enabled:true; param-without-field: call_active:true; param-without-field: call_not_empty:true; param-without-field: fake:true; param-without-field: gigagroup:true; param-without-field: noforwards:true; param-without-field: join_to_send:true; param-without-field: join_request:true; param-without-field: forum:true; param-without-field: flags2:#; param-without-field: stories_hidden:true; param-without-field: stories_hidden_min:true; param-without-field: stories_unavailable:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: admin_rights:ChatAdminRights; param-without-field: banned_rights:ChatBannedRights; param-without-field: default_banned_rights:ChatBannedRights; param-without-field: participants_count:int; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:PeerColor; param-without-field: profile_color:PeerColor; param-without-field: emoji_status:EmojiStatus; param-without-field: level:int; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer167`** (Chat), 1 classes
  - `TL_channel_layer167`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: scam:true; param-without-field: has_link:true; param-without-field: has_geo:true; param-without-field: slowmode_enabled:true; param-without-field: call_active:true; param-without-field: call_not_empty:true; param-without-field: fake:true; param-without-field: gigagroup:true; param-without-field: noforwards:true; param-without-field: join_to_send:true; param-without-field: join_request:true; param-without-field: forum:true; param-without-field: flags2:#; param-without-field: stories_hidden:true; param-without-field: stories_hidden_min:true; param-without-field: stories_unavailable:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: admin_rights:ChatAdminRights; param-without-field: banned_rights:ChatBannedRights; param-without-field: default_banned_rights:ChatBannedRights; param-without-field: participants_count:int; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:PeerColor; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer166`** (Chat), 1 classes
  - `TL_channel_layer166`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: scam:true; param-without-field: has_link:true; param-without-field: has_geo:true; param-without-field: slowmode_enabled:true; param-without-field: call_active:true; param-without-field: call_not_empty:true; param-without-field: fake:true; param-without-field: gigagroup:true; param-without-field: noforwards:true; param-without-field: join_to_send:true; param-without-field: join_request:true; param-without-field: forum:true; param-without-field: flags2:#; param-without-field: stories_hidden:true; param-without-field: stories_hidden_min:true; param-without-field: stories_unavailable:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: admin_rights:ChatAdminRights; param-without-field: banned_rights:ChatBannedRights; param-without-field: default_banned_rights:ChatBannedRights; param-without-field: participants_count:int; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; param-without-field: color:int; param-without-field: background_emoji_id:long; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer165`** (Chat), 1 classes
  - `TL_channel_layer165`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: scam:true; param-without-field: has_link:true; param-without-field: has_geo:true; param-without-field: slowmode_enabled:true; param-without-field: call_active:true; param-without-field: call_not_empty:true; param-without-field: fake:true; param-without-field: gigagroup:true; param-without-field: noforwards:true; param-without-field: join_to_send:true; param-without-field: join_request:true; param-without-field: forum:true; param-without-field: flags2:#; param-without-field: stories_hidden:true; param-without-field: stories_hidden_min:true; param-without-field: stories_unavailable:true; param-without-field: id:long; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: admin_rights:ChatAdminRights; param-without-field: banned_rights:ChatBannedRights; param-without-field: default_banned_rights:ChatBannedRights; param-without-field: participants_count:int; param-without-field: usernames:Vector<Username>; param-without-field: stories_max_id:int; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer67`** (Chat), 1 classes
  - `TL_channel_layer67`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: kicked:true; param-without-field: left:true; param-without-field: editor:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: democracy:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: id:int; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: version:int; param-without-field: restriction_reason:string
- **`TLRPC.TL_channel_old`** (Chat), 1 classes
  - `TL_channel_old`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: kicked:true; param-without-field: left:true; param-without-field: editor:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: id:int; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: version:int
- **`TLRPC.TL_chat_old`** (Chat), 1 classes
  - `TL_chat_old`: param-without-field: id:int; param-without-field: title:string; param-without-field: photo:ChatPhoto; param-without-field: participants_count:int; param-without-field: date:int; param-without-field: left:Bool; param-without-field: version:int; read-without-params: {     id = stream.readInt32(exception);     title = stream.readString(exception)
- **`TLRPC.TL_channel_layer131`** (Chat), 1 classes
  - `TL_channel_layer131`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: scam:true; param-without-field: has_link:true; param-without-field: has_geo:true; param-without-field: slowmode_enabled:true; param-without-field: call_active:true; param-without-field: call_not_empty:true; param-without-field: fake:true; param-without-field: gigagroup:true; param-without-field: id:int; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: version:int; param-without-field: restriction_reason:Vector<RestrictionReason>; param-without-field: admin_rights:ChatAdminRights; param-without-field: banned_rights:ChatBannedRights; param-without-field: default_banned_rights:ChatBannedRights; param-without-field: participants_count:int; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer104`** (Chat), 1 classes
  - `TL_channel_layer104`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: scam:true; param-without-field: has_link:true; param-without-field: has_geo:true; param-without-field: slowmode_enabled:true; param-without-field: id:int; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: version:int; param-without-field: restriction_reason:string; param-without-field: admin_rights:ChatAdminRights; param-without-field: banned_rights:ChatBannedRights; param-without-field: default_banned_rights:ChatBannedRights; param-without-field: participants_count:int; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer77`** (Chat), 1 classes
  - `TL_channel_layer77`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: editor:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: democracy:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: id:int; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: version:int; param-without-field: restriction_reason:string; param-without-field: admin_rights:ChannelAdminRights; param-without-field: banned_rights:ChannelBannedRights; param-without-field: participants_count:int; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer72`** (Chat), 1 classes
  - `TL_channel_layer72`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: editor:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: democracy:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: id:int; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: version:int; param-without-field: restriction_reason:string; param-without-field: admin_rights:ChannelAdminRights; param-without-field: banned_rights:ChannelBannedRights; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_channel_layer92`** (Chat), 1 classes
  - `TL_channel_layer92`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: left:true; param-without-field: editor:true; param-without-field: broadcast:true; param-without-field: verified:true; param-without-field: megagroup:true; param-without-field: restricted:true; param-without-field: democracy:true; param-without-field: signatures:true; param-without-field: min:true; param-without-field: id:int; param-without-field: access_hash:long; param-without-field: title:string; param-without-field: username:string; param-without-field: photo:ChatPhoto; param-without-field: date:int; param-without-field: version:int; param-without-field: restriction_reason:string; param-without-field: admin_rights:ChannelAdminRights; param-without-field: banned_rights:ChannelBannedRights; param-without-field: participants_count:int; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_chat_layer92`** (Chat), 1 classes
  - `TL_chat_layer92`: param-without-field: flags:#; param-without-field: creator:true; param-without-field: kicked:true; param-without-field: left:true; param-without-field: admins_enabled:true; param-without-field: admin:true; param-without-field: deactivated:true; param-without-field: id:int; param-without-field: title:string; param-without-field: photo:ChatPhoto; param-without-field: participants_count:int; param-without-field: date:int; param-without-field: version:int; param-without-field: migrated_to:InputChannel; read-without-params: {     flags = stream.readInt32(exception);     creator = hasFlag(flags, FLAG_0);
- **`TLRPC.StickerSet`** (StickerSet), 9 classes
  - `TL_stickerSet`: custom-read: at op 10: actual '  thumbs = custom Vector.deserialize(stream, (s, c, e) -> PhotoSize.TLdeserialize(0, 0, id, s, c, e), exception)' vs generated ' 
  - `TL_stickerSet_layer143`: param-without-field: animated:true; param-without-field: videos:true
  - `TL_stickerSet_layer97`: param-without-field: thumb:PhotoSize
  - `TL_stickerSet_layer126`: param-without-field: animated:true
  - `TL_stickerSet_layer121`: param-without-field: animated:true; param-without-field: thumb:PhotoSize
- **`TLRPC.TL_inputMessagesFilterPhotoVideoDocuments`**, 1 classes
  - `TL_inputMessagesFilterPhotoVideoDocuments`: not-linked: constructor 0xd95e73bb is not in the scheme
- **`TLRPC.TL_messages_messageEmpty`**, 1 classes
  - `TL_messages_messageEmpty`: not-linked: constructor 0x3f4e0648 is not in the scheme
- **`TLRPC.TL_messageFwdHeader_layer68`** (MessageFwdHeader), 1 classes
  - `TL_messageFwdHeader_layer68`: param-without-field: flags:#; param-without-field: from_id:int; param-without-field: date:int; param-without-field: channel_id:int; param-without-field: channel_post:int; read-without-params: {     flags = stream.readInt32(exception);     if (hasFlag(flags, FLAG_0)) {
- **`TLRPC.TL_messageFwdHeader_layer118`** (MessageFwdHeader), 1 classes
  - `TL_messageFwdHeader_layer118`: param-without-field: flags:#; param-without-field: from_id:int; param-without-field: from_name:string; param-without-field: date:int; param-without-field: channel_id:int; param-without-field: channel_post:int; param-without-field: post_author:string; param-without-field: saved_from_peer:Peer; param-without-field: saved_from_msg_id:int; param-without-field: psa_type:string; read-without-params: {     flags = stream.readInt32(exception);     if (hasFlag(flags, FLAG_0)) {
- **`TLRPC.TL_messageFwdHeader_layer112`** (MessageFwdHeader), 1 classes
  - `TL_messageFwdHeader_layer112`: param-without-field: flags:#; param-without-field: from_id:int; param-without-field: from_name:string; param-without-field: date:int; param-without-field: channel_id:int; param-without-field: channel_post:int; param-without-field: post_author:string; param-without-field: saved_from_peer:Peer; param-without-field: saved_from_msg_id:int; read-without-params: {     flags = stream.readInt32(exception);     if (hasFlag(flags, FLAG_0)) {
- **`TLRPC.TL_messageFwdHeader_layer72`** (MessageFwdHeader), 1 classes
  - `TL_messageFwdHeader_layer72`: param-without-field: flags:#; param-without-field: from_id:int; param-without-field: date:int; param-without-field: channel_id:int; param-without-field: channel_post:int; param-without-field: post_author:string; read-without-params: {     flags = stream.readInt32(exception);     if (hasFlag(flags, FLAG_0)) {
- **`TLRPC.TL_messageFwdHeader_layer96`** (MessageFwdHeader), 1 classes
  - `TL_messageFwdHeader_layer96`: param-without-field: flags:#; param-without-field: from_id:int; param-without-field: date:int; param-without-field: channel_id:int; param-without-field: channel_post:int; param-without-field: post_author:string; param-without-field: saved_from_peer:Peer; param-without-field: saved_from_msg_id:int; read-without-params: {     flags = stream.readInt32(exception);     if (hasFlag(flags, FLAG_0)) {
- **`TLRPC.FileLocation`** (FileLocation), 6 classes
  - `TL_fileEncryptedLocation`: not-linked: constructor 0x55555554 is not in the scheme
- **`TLRPC.PhotoSize`** (PhotoSize), 10 classes
  - `TL_photoStrippedSize`: custom-read: at op 2: actual 'w = custom h = 50' vs generated '<end>'
  - `TL_photoSizeProgressive_layer127`: custom-read: at op 5: actual 'custom: if (!sizes.isEmpty()) { size = sizes.get(sizes.size() - 1); }' vs generated '<end>'
  - `TL_photoSizeProgressive`: custom-read: at op 4: actual 'custom: if (!sizes.isEmpty()) { size = sizes.get(sizes.size() - 1); }' vs generated '<end>'
- **`TLRPC.TL_chatInviteExported_layer122`** (ExportedChatInvite), 1 classes
  - `TL_chatInviteExported_layer122`: param-without-field: link:string; read-without-params: {     link = stream.readString(exception); }
- **`TLRPC.TL_groupCallMessage_layer216`** (GroupCallMessage), 1 classes
  - `TL_groupCallMessage_layer216`: param-without-field: message:TextWithEntities
- **`TLRPC.TL_textWithEntities`** (TextWithEntities), 1 classes
  - `TL_textWithEntities`: custom-read: at op 2: actual 'custom: TlUtils.validateEntities(entities, text);' vs generated '<end>'
- **`TLRPC.ReactionCount`** (ReactionCount), 3 classes
  - `TL_reactionCount`: custom-read: at op 1: actual 'custom: if (chosen = hasFlag(flags, FLAG_0)) { chosen_order = stream.readInt32(exception); }' vs generated 'if flags.0 {'
  - `TL_reactionCount_layer144`: type-mismatch: reaction: TL string vs Java TLRPC.Reaction
- **`TLRPC.TL_userFull_layer162`** (UserFull), 1 classes
  - `TL_userFull_layer162`: param-without-field: flags:#; param-without-field: blocked:true; param-without-field: phone_calls_available:true; param-without-field: phone_calls_private:true; param-without-field: can_pin_message:true; param-without-field: has_scheduled:true; param-without-field: video_calls_available:true; param-without-field: voice_messages_forbidden:true; param-without-field: translations_disabled:true; param-without-field: stories_pinned_available:true; param-without-field: blocked_my_stories_from:true; param-without-field: id:long; param-without-field: about:string; param-without-field: settings:PeerSettings; param-without-field: personal_photo:Photo; param-without-field: profile_photo:Photo; param-without-field: fallback_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: bot_info:BotInfo; param-without-field: pinned_msg_id:int; param-without-field: common_chats_count:int; param-without-field: folder_id:int; param-without-field: ttl_period:int; param-without-field: theme_emoticon:string; param-without-field: private_forward_name:string; param-without-field: bot_group_admin_rights:ChatAdminRights; param-without-field: bot_broadcast_admin_rights:ChatAdminRights; param-without-field: wallpaper:WallPaper; param-without-field: stories:UserStories
- **`TLRPC.TL_userFull_layer134`** (UserFull), 1 classes
  - `TL_userFull_layer134`: param-without-field: flags:#; param-without-field: blocked:true; param-without-field: phone_calls_available:true; param-without-field: phone_calls_private:true; param-without-field: can_pin_message:true; param-without-field: has_scheduled:true; param-without-field: video_calls_available:true; param-without-field: user:User; param-without-field: about:string; param-without-field: settings:PeerSettings; param-without-field: profile_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: bot_info:BotInfo; param-without-field: pinned_msg_id:int; param-without-field: common_chats_count:int; param-without-field: folder_id:int; param-without-field: ttl_period:int; param-without-field: theme_emoticon:string; read-without-params: {     flags = stream.readInt32(exception);     blocked = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_userFull_layer101`** (UserFull), 1 classes
  - `TL_userFull_layer101`: param-without-field: flags:#; param-without-field: blocked:true; param-without-field: phone_calls_available:true; param-without-field: phone_calls_private:true; param-without-field: can_pin_message:true; param-without-field: user:User; param-without-field: about:string; param-without-field: profile_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: bot_info:BotInfo; param-without-field: pinned_msg_id:int; param-without-field: common_chats_count:int; param-without-field: folder_id:int
- **`TLRPC.TL_userFull_layer98`** (UserFull), 1 classes
  - `TL_userFull_layer98`: param-without-field: flags:#; param-without-field: blocked:true; param-without-field: phone_calls_available:true; param-without-field: phone_calls_private:true; param-without-field: can_pin_message:true; param-without-field: user:User; param-without-field: about:string; param-without-field: profile_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: bot_info:BotInfo; param-without-field: pinned_msg_id:int; param-without-field: common_chats_count:int
- **`TLRPC.TL_userFull_layer131`** (UserFull), 1 classes
  - `TL_userFull_layer131`: param-without-field: flags:#; param-without-field: blocked:true; param-without-field: phone_calls_available:true; param-without-field: phone_calls_private:true; param-without-field: can_pin_message:true; param-without-field: has_scheduled:true; param-without-field: video_calls_available:true; param-without-field: user:User; param-without-field: about:string; param-without-field: settings:PeerSettings; param-without-field: profile_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: bot_info:BotInfo; param-without-field: pinned_msg_id:int; param-without-field: common_chats_count:int; param-without-field: folder_id:int; param-without-field: ttl_period:int; read-without-params: {     flags = stream.readInt32(exception);     blocked = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_userFull_layer123`** (UserFull), 1 classes
  - `TL_userFull_layer123`: param-without-field: flags:#; param-without-field: blocked:true; param-without-field: phone_calls_available:true; param-without-field: phone_calls_private:true; param-without-field: can_pin_message:true; param-without-field: has_scheduled:true; param-without-field: video_calls_available:true; param-without-field: user:User; param-without-field: about:string; param-without-field: settings:PeerSettings; param-without-field: profile_photo:Photo; param-without-field: notify_settings:PeerNotifySettings; param-without-field: bot_info:BotInfo; param-without-field: pinned_msg_id:int; param-without-field: common_chats_count:int; param-without-field: folder_id:int; read-without-params: {     flags = stream.readInt32(exception);     blocked = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_wallPaper_layer94`**, 1 classes
  - `TL_wallPaper_layer94`: not-linked: constructor 0xf04f91ec is not in the scheme
- **`TLRPC.TL_wallPaperNoFile_layer128`** (WallPaper), 1 classes
  - `TL_wallPaperNoFile_layer128`: param-without-field: flags:#; param-without-field: default:true; param-without-field: dark:true; param-without-field: settings:WallPaperSettings; read-without-params: {     flags = stream.readInt32(exception);     isDefault = hasFlag(flags, FLAG_1
- **`TLRPC.TL_messages_sendMessage`** (Updates), 1 classes
  - `TL_messages_sendMessage`: custom-write: at op 0: actual 'custom: if (ephemeralReceiverBotId != 0) { // safety: send ephemeral message to nobody and crash for debug builds peer = new TLGe
- **`TLRPC.TL_messages_sendMedia`** (Updates), 1 classes
  - `TL_messages_sendMedia`: param-without-field: allow_paid_floodskip:true
- **`TLRPC.TL_messages_getStatsURL`**, 1 classes
  - `TL_messages_getStatsURL`: not-linked: constructor 0x812c2ae6 is not in the scheme
- **`TLRPC.Message`** (Message), 47 classes
  - `TL_messageEmpty_layer122`: custom-read: at op 1: actual 'peer_id = custom new TLGen_Peer_peerUser()' vs generated '<end>'
  - `TL_messageEmpty`: custom-read: at op 2: actual 'custom: if (hasFlag(flags, FLAG_0)) { peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception); } else {
  - `TL_messageService_old2`: type-mismatch: from_id: TL int vs Java TLGen_Peer; param-without-field: to_id:Peer
  - `TL_message_layer72`: type-mismatch: from_id: TL int vs Java TLGen_Peer; param-without-field: to_id:Peer; type-mismatch: via_bot_id: TL int vs Java long; param-without-field: reply_to_msg_id:int
  - `TL_message_layer68`: type-mismatch: from_id: TL int vs Java TLGen_Peer; param-without-field: to_id:Peer; type-mismatch: via_bot_id: TL int vs Java long; param-without-field: reply_to_msg_id:int
  - `TL_message_layer47`: type-mismatch: from_id: TL int vs Java TLGen_Peer; param-without-field: to_id:Peer; param-without-field: fwd_from_id:Peer; param-without-field: fwd_date:int; type-mismatch: via_bot_id: TL int vs Java long; param-without-field: reply_to_msg_id:int
  - `TL_message_old7`: type-mismatch: from_id: TL int vs Java TLGen_Peer; param-without-field: to_id:Peer; param-without-field: fwd_from_id:Peer; param-without-field: fwd_date:int; param-without-field: reply_to_msg_id:int
  - `TL_messageForwarded_old2`: param-without-field: fwd_from_id:int; param-without-field: fwd_date:int; type-mismatch: from_id: TL int vs Java TLGen_Peer; param-without-field: to_id:Peer
  - `TL_message`: custom-read: at op 40: actual '  custom: if (media != null) { ttl = media.ttl_seconds; }' vs generated '}'; custom-write: at op 98: actual 'custom: writeAttachPath(stream);' vs generated '<end>'
  - `TL_message_layer117`: type-mismatch: from_id: TL int vs Java TLGen_Peer; param-without-field: to_id:Peer; type-mismatch: via_bot_id: TL int vs Java long; param-without-field: reply_to_msg_id:int
  - `TL_message_layer104`: type-mismatch: from_id: TL int vs Java TLGen_Peer; param-without-field: to_id:Peer; type-mismatch: via_bot_id: TL int vs Java long; param-without-field: reply_to_msg_id:int
  - `TL_message_old6`: type-mismatch: from_id: TL int vs Java TLGen_Peer; param-without-field: to_id:Peer; param-without-field: fwd_from_id:int; param-without-field: fwd_date:int; param-without-field: reply_to_msg_id:int
  - ... 31 more
- **`TLRPC.TL_dialog_layer223`** (Dialog), 1 classes
  - `TL_dialog_layer223`: param-without-field: flags:#; param-without-field: pinned:true; param-without-field: unread_mark:true; param-without-field: view_forum_as_messages:true; param-without-field: peer:Peer; param-without-field: top_message:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: unread_mentions_count:int; param-without-field: unread_reactions_count:int; param-without-field: notify_settings:PeerNotifySettings; param-without-field: pts:int; param-without-field: draft:DraftMessage; param-without-field: folder_id:int; param-without-field: ttl_period:int; read-without-params: {     flags = stream.readInt32(exception);     pinned = hasFlag(flags, FLAG_2);
- **`TLRPC.TL_dialog_layer149`** (Dialog), 1 classes
  - `TL_dialog_layer149`: param-without-field: flags:#; param-without-field: pinned:true; param-without-field: unread_mark:true; param-without-field: peer:Peer; param-without-field: top_message:int; param-without-field: read_inbox_max_id:int; param-without-field: read_outbox_max_id:int; param-without-field: unread_count:int; param-without-field: unread_mentions_count:int; param-without-field: unread_reactions_count:int; param-without-field: notify_settings:PeerNotifySettings; param-without-field: pts:int; param-without-field: draft:DraftMessage; param-without-field: folder_id:int; read-without-params: {     flags = stream.readInt32(exception);     pinned = hasFlag(flags, FLAG_2);
- **`TLRPC.TL_messages_sendEncryptedMultiMedia`**, 1 classes
  - `TL_messages_sendEncryptedMultiMedia`: not-linked: constructor 0xcacacaca is not in the scheme
- **`TLRPC.TL_attachMenuBot_layer162`** (AttachMenuBot), 1 classes
  - `TL_attachMenuBot_layer162`: param-without-field: flags:#; param-without-field: inactive:true; param-without-field: has_settings:true; param-without-field: request_write_access:true; param-without-field: bot_id:long; param-without-field: short_name:string; param-without-field: peer_types:Vector<AttachMenuPeerType>; param-without-field: icons:Vector<AttachMenuBotIcon>; read-without-params: {     flags = stream.readInt32(exception);     inactive = hasFlag(flags, FLAG_0)
- **`TLRPC.TL_messages_webViewResult`**, 1 classes
  - `TL_messages_webViewResult`: not-linked: constructor 0xaadf159b is not in the scheme
- **`TLRPC.RequestPeerType`** (RequestPeerType), 5 classes
  - `TL_requestPeerTypeUser`: type-mismatch: bot: TL Bool vs Java Boolean; type-mismatch: premium: TL Bool vs Java Boolean
  - `TL_requestPeerTypeChat`: type-mismatch: creator: TL true vs Java Boolean; type-mismatch: bot_participant: TL true vs Java Boolean; type-mismatch: has_username: TL Bool vs Java Boolean; type-mismatch: forum: TL Bool vs Java Boolean
  - `TL_requestPeerTypeBroadcast`: type-mismatch: creator: TL true vs Java Boolean; type-mismatch: has_username: TL Bool vs Java Boolean
- **`TLRPC.ForumTopic`** (ForumTopic), 6 classes
  - `TL_forumTopic_layer147`: not-linked: constructor 0x5920d6dc is not in the scheme
  - `TL_forumTopic_layer223`: custom-write: at op 4: actual 'custom: if (peer == null) { // fake value for null-safety from_id.serializeToStream(stream); } else { peer.serializeToStream(stre
- **`TLRPC.TL_messageActionRequestedPeer_layer168`** (MessageAction), 1 classes
  - `TL_messageActionRequestedPeer_layer168`: param-without-field: button_id:int
- **`TLRPC.TL_inputReplyToStory_layer173`** (InputReplyTo), 1 classes
  - `TL_inputReplyToStory_layer173`: param-without-field: user_id:InputUser; param-without-field: story_id:int; read-without-params: {     TLGen_InputUser user_id = TLGen_InputUser.TLdeserialize(stream, stream.rea
- **`TLRPC.TL_messageActionGiftCode_layer216`** (MessageAction), 1 classes
  - `TL_messageActionGiftCode_layer216`: param-without-field: flags:#; param-without-field: via_giveaway:true; param-without-field: unclaimed:true; param-without-field: boost_peer:Peer; param-without-field: months:int; param-without-field: slug:string; param-without-field: currency:string; param-without-field: amount:long; param-without-field: crypto_currency:string; param-without-field: crypto_amount:long; param-without-field: message:TextWithEntities; read-without-params: {     flags = stream.readInt32(exception);     via_giveaway = hasFlag(flags, FLA
- **`TLRPC.TL_messageActionGiftCode_layer189`** (MessageAction), 1 classes
  - `TL_messageActionGiftCode_layer189`: param-without-field: flags:#; param-without-field: via_giveaway:true; param-without-field: unclaimed:true; param-without-field: boost_peer:Peer; param-without-field: months:int; param-without-field: slug:string; param-without-field: currency:string; param-without-field: amount:long; param-without-field: crypto_currency:string; param-without-field: crypto_amount:long; read-without-params: {     flags = stream.readInt32(exception);     via_giveaway = hasFlag(flags, FLA
- **`TLRPC.TL_messageActionGiftCode_layer167`** (MessageAction), 1 classes
  - `TL_messageActionGiftCode_layer167`: param-without-field: flags:#; param-without-field: via_giveaway:true; param-without-field: unclaimed:true; param-without-field: boost_peer:Peer; param-without-field: months:int; param-without-field: slug:string; read-without-params: {     flags = stream.readInt32(exception);     via_giveaway = hasFlag(flags, FLA
- **`TLRPC.TL_payments_giveawayInfoResults_layer186`** (payments.GiveawayInfo), 1 classes
  - `TL_payments_giveawayInfoResults_layer186`: param-without-field: flags:#; param-without-field: winner:true; param-without-field: refunded:true; param-without-field: start_date:int; param-without-field: gift_code_slug:string; param-without-field: finish_date:int; param-without-field: winners_count:int; param-without-field: activated_count:int; read-without-params: {     flags = stream.readInt32(exception);     winner = hasFlag(flags, FLAG_0);
- **`TLRPC.TL_payments_checkedGiftCode`** (payments.CheckedGiftCode), 1 classes
  - `TL_payments_checkedGiftCode`: custom-read: at op 13: actual 'months = custom (int) Math.round(days / 30.0f)' vs generated 'if flags.1 {'
- **`TLRPC.TL_messageActionStarGift_layer211`**, 1 classes
  - `TL_messageActionStarGift_layer211`: not-linked: constructor 0x4717e8a4 is not in the scheme
- **`TLRPC.TL_messageActionStarGiftUnique_layer210`** (MessageAction), 1 classes
  - `TL_messageActionStarGiftUnique_layer210`: param-without-field: flags:#; param-without-field: upgrade:true; param-without-field: transferred:true; param-without-field: saved:true; param-without-field: refunded:true; param-without-field: gift:StarGift; param-without-field: can_export_at:int; param-without-field: transfer_stars:long; param-without-field: from_id:Peer; param-without-field: peer:Peer; param-without-field: saved_id:long; param-without-field: can_transfer_at:int; param-without-field: can_resell_at:int
- **`TLRPC.PeerColor`** (PeerColor), 4 classes
  - `TL_peerColor`: custom-read: at op 1: actual 'color = custom hasFlag(flags, FLAG_0) ? stream.readInt32(exception) : -1' vs generated 'if flags.0 {'
- **`TLRPC.BroadcastRevenueBalances`** (BroadcastRevenueBalances), 3 classes
  - `TL_broadcastRevenueBalances_layer186`: custom-read: at op 3: actual 'withdrawal_enabled = custom true' vs generated '<end>'
- **`TLRPC.TL_todoCompletion_layer216`** (TodoCompletion), 1 classes
  - `TL_todoCompletion_layer216`: param-without-field: id:int; param-without-field: completed_by:long; param-without-field: date:int; read-without-params: {     id = stream.readInt32(exception);     completed_by = new TLGen_Peer_peerUs
- **`TLRPC.TL_exportedNoPaidMessagesToken_layer232`**, 1 classes
  - `TL_exportedNoPaidMessagesToken_layer232`: not-linked: constructor 0xCF5105BE is not in the scheme
- **`TLRPC.TL_exportedNoPaidMessagesToken_legacy`**, 1 classes
  - `TL_exportedNoPaidMessagesToken_legacy`: not-linked: constructor 0x9E8178A2 is not in the scheme
- **`TL_account.TL_inputBusinessAwayMessage`** (InputBusinessAwayMessage), 1 classes
  - `TL_inputBusinessAwayMessage`: custom-write: at op 1: actual 'custom: flags = offline_only ? (flags | 1) : (flags & 1);' vs generated 'write int32 flags'
- **`TL_bots.TL_botInfo_layer131`** (BotInfo), 1 classes
  - `TL_botInfo_layer131`: param-without-field: user_id:int; param-without-field: description:string; param-without-field: commands:Vector<BotCommand>; read-without-params: {     user_id = stream.readInt32(exception);     description = stream.readString
- **`TL_bots.TL_botInfo_layer48`** (BotInfo), 1 classes
  - `TL_botInfo_layer48`: param-without-field: user_id:int; param-without-field: share_text:string; param-without-field: description:string; param-without-field: commands:Vector<BotCommand>
- **`TL_bots.TL_botInfo_layer139`** (BotInfo), 1 classes
  - `TL_botInfo_layer139`: param-without-field: user_id:long; param-without-field: description:string; param-without-field: commands:Vector<BotCommand>; read-without-params: {     user_id = stream.readInt64(exception);     description = stream.readString
- **`TL_bots.TL_botInfo_layer140`** (BotInfo), 1 classes
  - `TL_botInfo_layer140`: param-without-field: user_id:long; param-without-field: description:string; param-without-field: commands:Vector<BotCommand>; param-without-field: menu_button:BotMenuButton; read-without-params: {     user_id = stream.readInt64(exception);     description = stream.readString
- **`TL_bots.BotVerifierSettings`** (BotVerifierSettings), 3 classes
  - `TL_botVerifierSettings_layer229`: type-mismatch: custom_description: TL string vs Java TLRPC.TL_textWithEntities
- **`TL_bots.botVerification_layer229`** (BotVerification), 1 classes
  - `botVerification_layer229`: param-without-field: bot_id:long; param-without-field: icon:long; param-without-field: description:string; read-without-params: {     bot_id = stream.readInt64(exception);     icon = stream.readInt64(exceptio
- **`TL_chatlists.TL_exportedChatlistInvite`** (ExportedChatlistInvite), 1 classes
  - `TL_exportedChatlistInvite`: custom-read: at op 1: actual '  trueflags flags: revoked<-flags.0' vs generated 'title = string'
- **`TL_chatlists.TL_chatlists_chatlistInvite_layer195`** (chatlists.ChatlistInvite), 1 classes
  - `TL_chatlists_chatlistInvite_layer195`: param-without-field: flags:#; param-without-field: title:string; param-without-field: emoticon:string; param-without-field: peers:Vector<Peer>; param-without-field: chats:Vector<Chat>; param-without-field: users:Vector<User>; read-without-params: {     flags = stream.readInt32(exception);     title = new TLRPC.TL_textWithEnti
- **`TL_ephemeral.TL_ephemeralMessage_layer229_old`**, 1 classes
  - `TL_ephemeralMessage_layer229_old`: not-linked: constructor 0x8EF3E491 is not in the scheme
- **`TL_ephemeral.TL_editMessage`** (Updates), 1 classes
  - `TL_editMessage`: param-without-field: transcribed:true; param-without-field: peer:InputPeer; param-without-field: id:int; param-without-field: message:string; param-without-field: transcription_timestamps:Vector<TranscriptionTimestamp>; param-without-field: media:InputMedia; param-without-field: entities:Vector<MessageEntity>; param-without-field: reply_markup:ReplyMarkup; param-without-field: rich_message:InputRichMessage
- **`TL_iv.TL_page_layer88`** (Page), 1 classes
  - `TL_page_layer88`: param-without-field: flags:#; param-without-field: part:true; param-without-field: rtl:true; param-without-field: v2:true; param-without-field: blocks:Vector<PageBlock>; param-without-field: photos:Vector<Photo>; param-without-field: documents:Vector<Document>; read-without-params: {     flags = stream.readInt32(exception);     part = hasFlag(flags, FLAG_0);
- **`TL_iv.TL_pagePart_layer82`** (Page), 2 classes
  - `TL_pagePart_layer82`: param-without-field: blocks:Vector<PageBlock>; param-without-field: photos:Vector<Photo>; param-without-field: documents:Vector<Document>; read-without-params: {     part = true;     blocks = Vector.deserialize(stream, PageBlock::TLdeserial
  - `TL_pagePart_layer67`: param-without-field: blocks:Vector<PageBlock>; param-without-field: photos:Vector<Photo>; param-without-field: videos:Vector<Document>; read-without-params: {     part = true;     blocks = Vector.deserialize(stream, PageBlock::TLdeserial
- **`TL_iv.TL_pageFull_layer82`** (Page), 1 classes
  - `TL_pageFull_layer82`: param-without-field: blocks:Vector<PageBlock>; param-without-field: photos:Vector<Photo>; param-without-field: documents:Vector<Document>; read-without-params: {     blocks = Vector.deserialize(stream, PageBlock::TLdeserialize, exception);
- **`TL_iv.TL_pageFull_layer67`** (Page), 1 classes
  - `TL_pageFull_layer67`: param-without-field: blocks:Vector<PageBlock>; param-without-field: photos:Vector<Photo>; param-without-field: videos:Vector<Document>; read-without-params: {     blocks = Vector.deserialize(stream, PageBlock::TLdeserialize, exception);
- **`TL_iv.PageBlock`** (PageBlock), 56 classes
  - `pageBlockAuthorDate_layer60`: type-mismatch: author: TL string vs Java TL_iv.RichText
  - `pageBlockList_layer82`: custom-read: at op 1: actual 'custom: final ArrayList<RichText> richTexts = Vector.deserialize(stream, RichText::TLdeserialize, exception);' vs generated 'items; custom-write: at op 2: actual 'custom: ArrayList<RichText> richTexts = new ArrayList<>(items.size());' vs generated 'write vec items'
  - `pageBlockGroup`: not-linked: constructor 0x3382fa83 is not in the scheme
  - `pageBlockPhoto_layer82`: custom-read: at op 1: actual 'caption = custom new TLGen_PageCaption()' vs generated 'caption = obj TL_iv.TLGen_PageCaption'; custom-write: at op 2: actual 'custom: caption.text.serializeToStream(stream);' vs generated 'write obj caption'
  - `pageBlockVideo_layer82`: custom-read: at op 3: actual 'caption = custom new TLGen_PageCaption()' vs generated 'caption = obj TL_iv.TLGen_PageCaption'; custom-write: at op 3: actual 'custom: caption.text.serializeToStream(stream);' vs generated 'write obj caption'
  - `pageBlockCover`: custom-read: at op 0: actual 'cover = custom TLdeserialize(stream, stream.readInt32(exception), exception)' vs generated 'cover = obj TL_iv.PageBlock'
  - `pageBlockEmbed_layer82`: custom-read: at op 13: actual 'caption = custom new TLGen_PageCaption()' vs generated 'caption = obj TL_iv.TLGen_PageCaption'; custom-write: at op 13: actual 'custom: caption.text.serializeToStream(stream);' vs generated 'write obj caption'
  - `pageBlockEmbed_layer60`: custom-read: at op 10: actual 'caption = custom new TLGen_PageCaption()' vs generated 'caption = obj TL_iv.TLGen_PageCaption'; custom-write: at op 10: actual 'custom: caption.text.serializeToStream(stream);' vs generated 'write obj caption'
  - `pageBlockEmbedPost_layer82`: custom-read: at op 6: actual 'caption = custom new TLGen_PageCaption()' vs generated 'caption = obj TL_iv.TLGen_PageCaption'; custom-write: at op 7: actual 'custom: caption.text.serializeToStream(stream);' vs generated 'write obj caption'
  - `pageBlockCollage_layer82`: custom-read: at op 1: actual 'caption = custom new TLGen_PageCaption()' vs generated 'caption = obj TL_iv.TLGen_PageCaption'; custom-write: at op 2: actual 'custom: caption.text.serializeToStream(stream);' vs generated 'write obj caption'
  - `pageBlockSlideshow_layer82`: custom-read: at op 1: actual 'caption = custom new TLGen_PageCaption()' vs generated 'caption = obj TL_iv.TLGen_PageCaption'; custom-write: at op 2: actual 'custom: caption.text.serializeToStream(stream);' vs generated 'write obj caption'
  - `pageBlockAudio_layer82`: custom-read: at op 1: actual 'caption = custom new TLGen_PageCaption()' vs generated 'caption = obj TL_iv.TLGen_PageCaption'; custom-write: at op 2: actual 'custom: caption.text.serializeToStream(stream);' vs generated 'write obj caption'
- **`TL_iv.TL_pageListOrderedItemText_layer226`** (PageListOrderedItem), 1 classes
  - `TL_pageListOrderedItemText_layer226`: param-without-field: num:string; param-without-field: text:RichText; read-without-params: {     num = stream.readString(exception);     text = RichText.TLdeserialize(stre
- **`TL_iv.TL_pageListOrderedItemBlocks_layer226`** (PageListOrderedItem), 1 classes
  - `TL_pageListOrderedItemBlocks_layer226`: param-without-field: num:string; param-without-field: blocks:Vector<PageBlock>; read-without-params: {     num = stream.readString(exception);     blocks = Vector.deserialize(stream
- **`TL_keyboard.KeyboardInlineButtonRow`** (KeyboardInlineButtonRow), 3 classes
  - `TL_keyboardInlineButtonRow_layer228`: custom-read: at op 0: actual 'custom: final ArrayList<TLObject> buttonProto = Vector.deserialize(stream, TL_keyboard::TLdeserializeLegacy, exception);' vs gener
- **`TL_keyboard.KeyboardInlineButton`** (KeyboardInlineButton), 27 classes
  - `TL_keyboardInlineButton_legacy`: not-linked: constructor 0x9C1C0C55 is not in the scheme
  - `TL_keyboardButtonGame_layer228`: custom-read: at op 0: actual 'type = custom new TL_inlineButtonTypeGame()' vs generated 'flags = int32'
  - `TL_keyboardButtonGame_layer223`: custom-read: at op 0: actual 'type = custom new TL_inlineButtonTypeGame()' vs generated 'text = string'
  - `TL_keyboardButtonUrl_layer228`: param-without-field: url:string
  - `TL_keyboardButtonUrl_layer223`: param-without-field: url:string
  - `TL_keyboardButtonUrlAuth_layer228`: param-without-field: fwd_text:string; param-without-field: url:string; param-without-field: button_id:int
  - `TL_keyboardButtonUrlAuth_layer223`: param-without-field: fwd_text:string; param-without-field: url:string; param-without-field: button_id:int
  - `TL_inputKeyboardButtonUrlAuth_layer228`: param-without-field: request_write_access:true; param-without-field: fwd_text:string; param-without-field: url:string; param-without-field: bot:InputUser
  - `TL_inputKeyboardButtonUrlAuth_layer223`: param-without-field: request_write_access:true; param-without-field: fwd_text:string; param-without-field: url:string; param-without-field: bot:InputUser
  - `TL_keyboardButtonBuy_layer228`: custom-read: at op 0: actual 'type = custom new TL_inlineButtonTypeBuy()' vs generated 'flags = int32'
  - `TL_keyboardButtonBuy_layer223`: custom-read: at op 0: actual 'type = custom new TL_inlineButtonTypeBuy()' vs generated 'text = string'
  - `TL_keyboardButtonCopy_layer228`: param-without-field: copy_text:string
  - ... 13 more
- **`TL_keyboard.KeyboardButton`** (KeyboardButton), 17 classes
  - `TL_keyboardButton_layer228`: custom-read: at op 5: actual 'type = custom new TL_buttonTypeDefault()' vs generated '<end>'
  - `TL_keyboardButton_layer223`: custom-read: at op 1: actual 'type = custom new TL_buttonTypeDefault()' vs generated '<end>'
  - `TL_keyboardButtonRequestPhone_layer228`: custom-read: at op 0: actual 'type = custom new TL_buttonTypeRequestPhone()' vs generated 'flags = int32'
  - `TL_keyboardButtonRequestPhone_layer223`: custom-read: at op 0: actual 'type = custom new TL_buttonTypeRequestPhone()' vs generated 'text = string'
  - `TL_keyboardButtonRequestGeoLocation_layer228`: custom-read: at op 0: actual 'type = custom new TL_buttonTypeRequestGeoLocation()' vs generated 'flags = int32'
  - `TL_keyboardButtonRequestGeoLocation_layer223`: custom-read: at op 0: actual 'type = custom new TL_buttonTypeRequestGeoLocation()' vs generated 'text = string'
  - `TL_keyboardButtonRequestPoll_layer228`: custom-read: at op 4: actual 'custom: mType.flags = flags & FLAG_0;' vs generated 'if flags.0 {'; custom-write: at op 6: actual '  custom: stream.writeBool(mType.quiz);' vs generated '  write obj mType'
  - `TL_keyboardButtonRequestPoll_layer223`: param-without-field: quiz:Bool
  - `TL_keyboardButtonSimpleWebView_layer228`: param-without-field: url:string
  - `TL_keyboardButtonSimpleWebView_layer223`: param-without-field: url:string
  - `TL_keyboardButtonRequestPeer_layer228`: param-without-field: button_id:int; param-without-field: peer_type:RequestPeerType; param-without-field: max_quantity:int
  - `TL_keyboardButtonRequestPeer_layer223`: param-without-field: button_id:int; param-without-field: peer_type:RequestPeerType; param-without-field: max_quantity:int
  - ... 3 more
- **`TL_phone.TL_phoneCallProtocol_layer110`** (PhoneCallProtocol), 1 classes
  - `TL_phoneCallProtocol_layer110`: param-without-field: flags:#; param-without-field: udp_p2p:true; param-without-field: udp_reflector:true; param-without-field: min_layer:int; param-without-field: max_layer:int; read-without-params: {     flags = stream.readInt32(exception);     udp_p2p = hasFlag(flags, 1);
- **`TL_phone.groupCallDonor`** (GroupCallDonor), 1 classes
  - `groupCallDonor`: custom-read: at op 1: actual '  trueflags flags: anonymous<-flags.2, my<-flags.1, top<-flags.0' vs generated '  trueflags flags: my<-flags.1, top<-flags.0'
- **`TL_stars.StarGift`** (StarGift), 26 classes
  - `TL_starGiftUnique_layer234_old`: not-linked: constructor 0x5439ef98 is not in the scheme
  - `TL_starGiftUnique_layer233`: custom-read: at op 1: actual '  trueflags flags: burned<-flags.14, crafted<-flags.15, onchain_sale<-flags.17, require_premium<-flags.6, resale_ton_only<-flags.7
  - `TL_starGiftUnique_layer215`: not-linked: constructor 0x3a0893b8 is not in the scheme
  - `TL_starGiftUnique_layer210`: param-without-field: resell_stars:long
  - `TL_starGiftUnique_layer206`: param-without-field: resell_stars:long
  - `TL_starGiftUnique_layer197`: type-mismatch: owner_id: TL long vs Java TLGen_Peer
  - `TL_starGiftUnique_layer196`: type-mismatch: owner_id: TL long vs Java TLGen_Peer
  - `TL_starGift`: param-without-field: new:true
  - `TL_starGift_layer219`: custom-read: at op 1: actual '  trueflags flags: auction<-flags.11, birthday<-flags.2, can_upgrade<-flags.3, limited<-flags.0, limited_per_user<-flags.8, peer_c
  - `TL_starGift_layer217`: custom-read: at op 1: actual '  trueflags flags: birthday<-flags.2, can_upgrade<-flags.3, limited<-flags.0, limited_per_user<-flags.8, peer_color_available<-fla
  - `TL_starGift_layer212`: custom-read: at op 1: actual '  trueflags flags: birthday<-flags.2, can_upgrade<-flags.3, limited<-flags.0, limited_per_user<-flags.8, require_premium<-flags.7,
  - `TL_starGift_layer209`: custom-read: at op 1: actual '  trueflags flags: birthday<-flags.2, can_upgrade<-flags.3, limited<-flags.0, sold_out<-flags.1' vs generated '  trueflags flags: 
  - ... 3 more
- **`TL_stars.StarsTransaction`** (StarsTransaction), 12 classes
  - `TL_starsTransaction_layer181`: param-without-field: stars:long
  - `TL_starsTransaction_layer182`: param-without-field: stars:long
  - `TL_starsTransaction`: custom-read: at op 1: actual '  trueflags flags: business_transfer<-flags.21, failed<-flags.6, floodskip<-flags.15, gift<-flags.10, offer<-flags.29, paid_messag
  - `TL_starsTransaction_layer205`: param-without-field: stars:StarsAmount
  - `TL_starsTransaction_layer199_2`: not-linked: constructor 0xecd50924 is not in the scheme
  - `TL_starsTransaction_layer199`: param-without-field: stars:StarsAmount
  - `TL_starsTransaction_layer194`: param-without-field: stars:long
  - `TL_starsTransaction_layer191`: param-without-field: stars:long
  - `TL_starsTransaction_layer188`: param-without-field: stars:long
  - `TL_starsTransaction_layer186`: param-without-field: stars:long
  - `TL_starsTransaction_layer185`: param-without-field: stars:long
- **`TL_stars.TL_payments_starsStatus_layer194`** (payments.StarsStatus), 1 classes
  - `TL_payments_starsStatus_layer194`: param-without-field: flags:#; param-without-field: balance:long; param-without-field: subscriptions:Vector<StarsSubscription>; param-without-field: subscriptions_next_offset:string; param-without-field: subscriptions_missing_balance:long; param-without-field: history:Vector<StarsTransaction>; param-without-field: next_offset:string; param-without-field: chats:Vector<Chat>; param-without-field: users:Vector<User>; read-without-params: {     flags = stream.readInt32(exception);     balance = StarsAmount.ofStars(str
- **`TL_stars.TL_starsSubscription_old`**, 1 classes
  - `TL_starsSubscription_old`: not-linked: constructor 0xd073f1e6 is not in the scheme
- **`TL_stars.starGiftAttributeBackdrop_layer202`** (StarGiftAttribute), 1 classes
  - `starGiftAttributeBackdrop_layer202`: param-without-field: name:string; param-without-field: center_color:int; param-without-field: edge_color:int; param-without-field: pattern_color:int; param-without-field: text_color:int; param-without-field: rarity_permille:int; read-without-params: {     name = stream.readString(exception);     center_color = stream.readInt32(e
- **`TL_stars.TL_savedStarGift_layer221_2`**, 1 classes
  - `TL_savedStarGift_layer221_2`: not-linked: constructor 0x389bb419 is not in the scheme
- **`TL_stars.starGiftUpgradeAttributes`** (payments.StarGiftUpgradeAttributes), 1 classes
  - `starGiftUpgradeAttributes`: custom-read: at op 0: actual 'attributes = custom Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, false)' vs generated 'attributes = vec obj 
- **`TL_stats.BroadcastRevenueTransaction`** (BroadcastRevenueTransaction), 4 classes
  - `TL_broadcastRevenueTransactionWithdrawal`: custom-write: at op 1: actual 'write int64 amount' vs generated 'write int32 flags {0=failed}'
- **`TL_stories.TL_peerStories_layer162`** (UserStories), 1 classes
  - `TL_peerStories_layer162`: param-without-field: flags:#; param-without-field: user_id:long; param-without-field: max_read_id:int; param-without-field: stories:Vector<StoryItem>; read-without-params: {     flags = stream.readInt32(exception);     long user_id = stream.readInt64(e
- **`TL_stories.TL_storyViewsList_layer167`** (stories.StoryViewsList), 1 classes
  - `TL_storyViewsList_layer167`: param-without-field: flags:#; param-without-field: count:int; param-without-field: reactions_count:int; param-without-field: views:Vector<StoryView>; param-without-field: users:Vector<User>; param-without-field: next_offset:string; read-without-params: {     flags = stream.readInt32(exception);     count = stream.readInt32(exceptio
- **`TL_stories.TL_mediaAreaWeather2`**, 1 classes
  - `TL_mediaAreaWeather2`: not-linked: constructor 0x855f223e is not in the scheme
- **`TL_stories.TL_mediaAreaWeatherOld`**, 1 classes
  - `TL_mediaAreaWeatherOld`: not-linked: constructor 0x4386f849 is not in the scheme
- **`TL_stories.StoryReaction`** (StoryReaction), 4 classes
  - `TL_storyReactionPublicRepost`: custom-read: at op 2: actual 'custom: if (story != null) { story.dialogId = DialogObject.getPeerDialogId(peer_id); }' vs generated '<end>'
- **`TL_wallet.WalletTransactionPeer`** (WalletTransactionPeer), 9 classes
  - `walletTransactionPeerUser`: param-without-field: flags:#
  - `walletTransactionPeerChannel`: param-without-field: flags:#
  - `walletTransactionPeerAddress`: param-without-field: flags:#
  - `walletTransactionPeerOnramp`: param-without-field: flags:#
  - `walletTransactionPeerTelegramGift`: param-without-field: flags:#
  - `walletTransactionPeerOnchainGift`: custom-read: at op 1: actual 'address = custom org.telegram.ui.Wallet.OnchainGiftTransaction.counterpartyOf(action)' vs generated '<end>'
- **`TL_wallet.walletTransaction`** (WalletTransaction), 1 classes
  - `walletTransaction`: param-without-field: flags:#
- **`TL_wallet.mnemonic_decryptedKeyPart`**, 1 classes
  - `mnemonic_decryptedKeyPart`: not-linked: constructor 0x8b90dd08 is not in the scheme
- **`TL_wallet.nftItem`** (wallet.NftItem), 1 classes
  - `nftItem`: param-without-field: flags:#
- **`TL_wallet.card`** (wallet.Card), 2 classes
  - `card_layer239`: custom-read: at op 1: actual 'custom: flags &= ~(FLAG_2 | FLAG_3);' vs generated 'if flags.0 {'; custom-write: at op 1: actual 'custom: flags &= ~(FLAG_2 | FLAG_3);' vs generated 'write int32 flags {0=stickers != null && !stickers.isEmpty(); 1=bg_nft_item !
- **`TL_wallet.walletStakingInfo`** (wallet.StakingInfo), 2 classes
  - `walletStakingInfo_layer237`: custom-read: at op 2: actual 'custom: flags &= ~(FLAG_2 | FLAG_3 | FLAG_4);' vs generated 'apr = double'; custom-write: at op 1: actual 'custom: flags &= ~(FLAG_2 | FLAG_3 | FLAG_4);' vs generated 'write int32 flags {0=halted; 1=deposits_closed}'
