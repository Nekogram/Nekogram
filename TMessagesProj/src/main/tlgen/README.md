# tlgen: generated TL scheme classes

Java classes of the TL scheme are generated during the build from the lists in this directory: the methods in `methods.tlgen`, the
constructors in `classes.tlgen`. The rest of the scheme is written by hand in `TLRPC.java` and `tl/TL_*.java`.

**Status.**

- Methods: every method listed in `methods.tlgen` has a class in `org.telegram.tlgen`, generated during the build, see
  [Generated methods](#generated-methods). 849 of them replaced hand-written classes, the other methods
  are still hand-written.
- Constructors: every `constructor` of the types in `classes.tlgen` too, see [Generated constructors](#generated-constructors). Now it is
  `Update` with all its constructors and the types of 176 responses, such as `users.UserFull` (one constructor) and
  `messages.Stickers` (with `messages.stickersNotModified`); the standalone app has 3 more for `smsjobs`. 141 more types are parts of
  other objects or params of methods, such as `DataJSON` and `InputDialogPeer`. 14 types whose constructors have no params, such as
  `BaseTheme`, are Java [enums](#enums).
- Everything else is hand-written. `NOTES.md` tells what is left and why.

## Files

| file | what it is |
|---|---|
| `types.tlgen` | the default Java class of every boxed TL type, used for fields and method responses |
| `methods.tlgen` | the methods that get a class, with their ids, see [Generated methods](#generated-methods) |
| `classes.tlgen` | types with all their constructors and ids, and which of them get a class, see [Generated constructors](#generated-constructors) |
| `REPORT.md` | classification of every hand-written scheme class with reasons (written by `tlgenAnalyze`) |
| `NOTES.md` | history of the migration, problems found in the hand-written code, next steps |

The scheme comes from `TMessagesProj_AppTests/tlscheme/N.json` (every layer) and `end-to-end-json.json`
(secret chats). The generator is Kotlin in `buildSrc/src/main/kotlin/org/telegram/tlgen`:

| package | what it does |
|---|---|
| `schema` | loads every layer and indexes definitions by constructor id and by name |
| `lang` | the parser of the lists and the resolver (line + scheme + `types.tlgen` -> class spec) |
| `gen` | the generator of the classes and the Java emitter |
| `java` | the JavaParser model of the hand-written sources |
| `analyze` | the classifier, the normalizer of read/write code and the report |

## Gradle tasks

| task | what it does |
|---|---|
| `./gradlew :TMessagesProj:generateTlMethods` | generates the classes listed in `methods.tlgen` and `classes.tlgen` into `build/`; runs by itself before the compilation |
| `./gradlew tlgenAnalyze` | compares every hand-written class with the scheme and writes `REPORT.md`; `--layer=N` is the actual layer (`TLRPC.LAYER` by default) |

The analysis can run without configuring the Android build:

```bash
./gradlew -p buildSrc tlgenDev -PtlgenArgs="analyze"
```

Other commands: `report` (the same as `tlgenAnalyze`), `analyze <reason>` (the classes with a reason), `family <root>` (the
members of a family that are not ideal, e.g. `family TLRPC.Message`), `legacy` (verdicts of the classes of old layers).

A class is ideal when its `readParams` / `serializeToStream` do exactly what the scheme says (compared operation by
operation), it has no custom logic, no extra methods, no fields that shadow fields of a superclass and no comments
that would be lost. Such classes are the first candidates for `classes.tlgen`.

## Android Studio

This directory is a folder of the module in the Android view, next to `aidl`: `TlMethodsPlugin` registers `tlgen` as a source
type, and the Android plugin takes the files of such a type only from `src/<source set>/tlgen`. Nothing else depends on it.

`Tools/tlgen-textmate` is a TextMate grammar of the language. In Android Studio: Settings → Editor → TextMate Bundles → `+`,
choose this directory. It has to be done once, the setting belongs to the IDE and not to the project. The directory is
also a VS Code extension.

A line that starts with an unknown word, or a `method` / `constructor` / `ignore` line without a correct id, is highlighted as an error.
Whether an id or a param exists in the scheme is checked only by the build. A new directive or keyword of `TlgenParser`
has to be added to `syntaxes/tlgen.tmLanguage.json` as well.

## Generated methods

`methods.tlgen` lists the methods that get a class, one line each. The params and the response come from the scheme.
One class per file, `org/telegram/tlgen/TLMethod_<namespace>_<name>.java`:

| line | class |
|---|---|
| `method messages.getHistory#4423e6c5` | `TLMethod_messages_getHistory` |
| `method invokeWithLayer#da9b0d0d` | `TLMethod_invokeWithLayer` |
| `method deprecated account.deleteAccount#418d4e0b` | `TLMethod_account_deleteAccount_layer142` |
| `open method messages.editMessage#56a3cbbd` | the same class as without `open`, but not `final` |

`deprecated` is for an id that is not in the actual layer, the number in the name is the last layer that has it. The list is
explicit, so a new scheme cannot replace a method unnoticed. The build fails and names every wrong line when:

- the id is in no layer, or belongs to a method with another name;
- the id is not in the actual layer and there is no `deprecated`; the message has the new id, if there is one;
- there is `deprecated`, but the id is in the actual layer;
- the id is listed twice, or a type of the method is not in `types.tlgen`.

The scheme can still change a method **with the same id**: only `flags.N?true` params can appear or disappear, they are not
a part of the id. A new one is `false` until somebody sets it, so the request stays the same.

A method that differs from the default rules may have a block with [directives](#directives). Types in it are written
with the outer class (`TLRPC.Message`):

```
method account.getTheme#3a5869ec {
    init format = "android"
}
```

- The files are not in git. The task `generateTlMethods` (plugin `org.telegram.tl-methods`, applied in
  `TMessagesProj/build.gradle` and `TMessagesProj_AppStandalone/build.gradle`) writes them to `build/generated/java/generateTlMethods` of the module. The Android plugin
  adds the directory to the sources of every variant and runs the task before the compilation; Android Studio sees the
  classes after the first build. The task runs again only when `TLRPC.LAYER`, `tlscheme/*.json`, `types.tlgen`,
  `methods.tlgen` or `classes.tlgen` change.
- The generator reads no Java code except the layer number, so hand-written and generated classes may use each other.
- The build of the app needs `TMessagesProj_AppTests/tlscheme`.
- The [default rules](#default-rules) of the language apply. In addition, a required vector is initialized with an empty
  list, an optional one is `null` and sets its bit with `!= null`.
- **Bits the caller has to set** (`req.flags = TLObject.setFlag(req.flags, TLObject.FLAG_10, true)`): those of optional
  `int` / `long` / `double` / `Bool` params and bits shared by several params. The value alone does not tell whether
  such a param is present; without the bit it is silently not sent. A `boxed` param sets its bit itself: `null` is not sent.
- **The classes are `final`.** `open method ...` and `open constructor ...` allow subclasses.
- **The `flags` field is private**, so by default a caller can't touch the bits. A method whose bits the caller sets has
  `public flags` in its block. Before using a param of the kind above, check that the method has it: assigning the param
  compiles without it, but the param is not sent. The MTProto log shows `flags` in both cases.
- `bytes` is `byte[]` by default. `type bytes NativeByteBuffer` in the block of a method makes it a native buffer, which the
  request returns to the pool after it is written (`upload.saveFilePart`, `messages.sendEncrypted`).
- Every method is a `TLMethod<T>`, `ConnectionsManager.sendRequest` takes only those. A variable that holds different requests
  is a `TLMethod<?>`.
- A generic method takes any request and has its response: `TLMethod_invokeWithLayer<T> extends TLMethod<T>` with the field
  `TLMethod<T> query`.
- Types come from `types.tlgen`. A method that needs a type without a Java class cannot be listed: add the class
  and its line in `types.tlgen` first. The response always has the type of the scheme. The build prints how many methods
  of the actual layer are not listed. They are of this kind, or their classes are hand-written (`NOTES.md` lists them), or, as
  `account.deleteAccount`, the app uses the old id and one variant of a method is enough.
- Do not list a method that has a hand-written class: `instanceof` checks of the app would not see the generated one, and it
  lacks the custom logic. Delete the hand-written class when the generated one can replace it.
- `getName()` returns the name of the scheme (`messages.getHistory`, without `_layerN` for a deprecated method). The logs use it instead
  of the name of the class. In a hand-written method it is written by hand, a subclass of a generated method has to override it.
- R8 removes the unused classes and renames the used ones: the package is outside of `org.telegram.tgnet`, which is kept as a whole. The
  rule in `proguard-rules.pro` keeps only the names of the fields, the MTProto log writes them. Without minification (debug builds) all
  the classes are in the APK.

### Methods and types of one app

A method or a type that only one app uses is listed in the module of the app, so other apps do not get its class. Now it is
`TMessagesProj_AppStandalone` with `smsjobs.*`. The module applies `org.telegram.tl-methods` after the Android plugin and has
its own `src/main/tlgen`:

- `methods.tlgen`: the same format. A method that is also in the list of `TMessagesProj` fails the build.
- `classes.tlgen`, optional: the types of this app, see [Generated constructors](#generated-constructors).
- `types.tlgen`, optional: the types whose hand-written classes are in this module.

The types of `TMessagesProj`, hand-written and generated, are available. A type cannot be described twice.

The classes have the same package and names (`org.telegram.tlgen.TLMethod_smsjobs_join`, `TLGen_smsjobs_Status`). The code of `TMessagesProj` cannot use them.
Hand-written classes of types have to be in `org.telegram.tgnet.tl`, as everywhere: imports are generated for that package.

### Using them

```java
TLMethod_upload_getFile req = new TLMethod_upload_getFile();
```

- Import the package as a whole: `import org.telegram.tlgen.*;`.
- A method that directives cannot describe is written by hand as a whole. `NOTES.md` lists the ones that are left.
- The bit of an optional object, string or vector follows the field: `null` clears it even if the caller has set it. To
  send an empty string, assign `""`, not `null` with the bit.
- **A new id is a new set of params.** After the id is changed in `methods.tlgen`, a removed or retyped param is a compilation
  error, **a new required param is not**: an object stays `null`
  and crashes while writing, a number is sent as zero. A new optional number needs its bit set by the caller. So compare
  the params in the two schemes and check the callers of every method whose id you change.

### Old names

The hand-written classes had other names and were inside `TLRPC` and `TL_*` (`TLRPC.TL_upload_getFile`,
`TL_stars.getStarGifts`). `Tools/old_method_names.txt` lists the pairs, the ones of constructors too
(`TL_update.TL_updateNewMessage`, now `TLGen_Update_updateNewMessage`). To move the code of a branch that still uses the old names:

```bash
python3 Tools/tl_method_names.py
```

It rewrites the mentions and the imports. A few methods also got other names of fields or need other values from the
caller, see `NOTES.md`; the compiler finds the names, not the values.

## Generated constructors

`classes.tlgen` describes types of the scheme:

```
type Update {
    constructor updateSavedGifs#9375341e
    constructor updateServiceNotification#ebe46819 {
        public flags
    }

    # not parsed by the app
    ignore updateBotInlineQuery#496f379c
}

constructor users.userFull#3b6d152e
```

**A type with one constructor is one line without `type`**, the type comes from the scheme. `constructor` may have `open` and a block of
directives there too.

**A type lists every constructor that it has in the actual layer**, otherwise the build fails and prints the missing lines. So a
constructor of a new layer cannot be forgotten: its line is either `constructor` or `ignore`.

| line | class |
|---|---|
| `constructor updateSavedGifs#9375341e` | `TLGen_Update_updateSavedGifs extends TLGen_Update` |
| `constructor messages.stickers#30a6ec7e` of `type messages.Stickers` | `TLGen_messages_Stickers_stickers extends TLGen_messages_Stickers`: the namespace is not repeated |
| `constructor deprecated updateUserPhoto#f227868c` | `TLGen_Update_updateUserPhoto_layer150 extends TLGen_Update` |
| `upgrade peerUser#9db1bc6d` in the block of `constructor peerUser#59511722` | `TLGen_Peer_peerUser_layer132 extends TLGen_Peer_peerUser`, not `public` |
| `external org.telegram.tgnet.TLRPC.TL_userFull_layer134` in the block of a constructor of `type UserFull` | none, `TLGen_UserFull.TLdeserialize` creates the hand-written class |
| `ignore updateBotInlineQuery#496f379c` | none: the app does not need it, such an update is an unknown constructor |
| `constructor users.userFull#3b6d152e` outside of `type` | `TLGen_users_UserFull extends TLObject` |

- **A constructor outside of `type` has no parent.** Its class is named after the type, not after the constructor, and has `TLdeserialize`
  itself: `constructor walletStakingPrepared#...` is `TLGen_wallet_StakingPrepared`. When the type gets a second constructor (or an old
  one is needed, `constructor deprecated`), the build fails for a line outside of `type`. Inside `type` it gets a parent of the same
  name, and the constructor becomes its subclass: `TLGen_users_UserFull_...`. `type` with one line is an error, there is one way to write it.
- A response with `...NotModified` is a `type` with two constructors. The app checks `res instanceof TLGen_messages_Stickers_stickers`.
- The parent is generated too: the abstract `TLGen_Update` with `TLdeserialize`, which creates the listed constructors. It has no
  fields, every constructor declares its own ones, except the ones listed with `shared`:

  ```
  type messages.Chats {
      shared chats, count
      constructor messages.chats#64ff9fd5
      constructor messages.chatsSlice#9cd81144
  }
  ```

  `shared` moves these params to the parent, for the code that reads them without knowing the constructor. Only the names are
  written, the Java types and the initial values are the ones that the constructors would declare. They have to be the same in all
  constructors that have the param, otherwise the build fails; the constructors without the param get the field as well (`count` of
  `messages.chats` is always 0). There may be several `shared` lines. A flags word can be
  shared if every constructor that has it declares it with `public flags`. A constructor without the param may give the field an initial value of its own:
  `custom String title = "DELETED"` of `chatEmpty`.
- A type is moved as a whole, hand-written constructors cannot be added to it.
- A type is either here or in `types.tlgen`, not in both. Params of a type from here get its generated class, in the
  modules of the apps too.
- `ignore` has the id too: when a new layer changes it, the build fails until the line is updated.
- Constructors of old layers are optional: `constructor deprecated` generates one. **A type that the app stores in the database needs all
the old ones that its hand-written parent reads.** See [Old layers](#old-layers).
- The build also fails for a wrong id or a wrong `deprecated` as for methods, for a constructor of another type or one listed
  twice, and for a type without any `constructor` line.
- The default rules and the directives are the same as for methods: the classes are `final` without `open` before `constructor`, `flags` is private without
  `public flags`. To find out whether an optional param came, check the param (`update.order != null`). For a number that may
  be 0 and a `Bool` the value does not tell it: use `boxed` or `public flags`.
- `getName()` returns the name of the scheme (`updateSavedGifs`). `TLObject.getName()` of a hand-written class is the name of the Java
  class. The logs use `getName()`, not the name of the class: R8 renames the generated ones.
- A type whose constructors have no params is better as an [enum](#enums).
- To move a type, describe it, delete it from `types.tlgen`, delete the hand-written classes, add the pairs of names to
  `Tools/old_method_names.txt`, also the one of the parent (`TLRPC.Update TLGen_Update`; there is none for a type with one constructor), and run `Tools/tl_method_names.py`.
- `TLGen_Update.TLdeserialize` reports an unknown id with the name of the scheme, `can't parse magic ... in Update`.
- Scheme tests: `generateSchemeTests` reads the generated sources too, so the cases of a moved type stay. In `SchemeCases.kt` only
  the class of the deserializer may change after a move.
- Compare the bytes and the fields with the hand-written class before deleting it. The generated writer sets the bit of an
  optional param that is not `null`, a hand-written one often left it to the caller.

### Old layers

The database keeps objects of the layers it was filled with, the app has to read them. There are three ways, each old id has its own line:

- `constructor deprecated name#id` is a class of its own, `_layerN`. It has the params of that layer and is written with the old id.
- `upgrade name#id` in the block of the actual constructor is a subclass of the actual class, `_layerN` too, which only reads. The writer is
  inherited and writes the actual id, so the old one leaves the database when the object is saved again.
- `external org.telegram.tgnet.TLRPC.TL_userFull_layer134` in the block of the actual constructor names a class that stays hand-written, so
  a type can be moved step by step: first the actual constructor, then the old ones.

```
type Peer {
    shared user_id, chat_id, channel_id

    constructor peerUser#59511722 {
        upgrade peerUser#9db1bc6d
    }
}
```

```java
final class TLGen_Peer_peerUser_layer132 extends TLGen_Peer_peerUser {
    public static final int constructor = 0x9db1bc6d;

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        user_id = stream.readInt32(exception);
    }
}
```

- The app cannot name this class, for it the object is a `TLGen_Peer_peerUser`: use `instanceof`, not `getClass()`. The actual class is not
  `final` then.
- The params are matched by name. The types are the same, or `int` became `long`, or `Vector<int>` became `Vector<long>`; a number keeps its sign. Optional params and flags words may be
  added later, they stay empty. A required param may become optional, its bit is set after reading (`flags |= FLAG_13`). Any other difference needs `convert` or `drop`, otherwise it is a build error, which lists the params: write `external` or `constructor deprecated`.
- `convert` and `drop` are lines of the constructor, one for all its `upgrade` lines that have the param:

  ```
  constructor userFull#12c774ad {
      upgrade userFull#3fd81e28
      upgrade userFull#4d975bbc
      convert theme = org.telegram.messenger.utils.tlutils.TLChatThemeHelper.ofEmoticon(theme_emoticon:string)
      drop premium_gifts
  }
  ```

  ```java
  if (hasFlag(flags, FLAG_15)) {
      theme = TLChatThemeHelper.ofEmoticon(stream.readString(exception));
  }
  if (hasFlag(flags, FLAG_19)) {
      Vector.deserialize(stream, TLRPC.TL_premiumGiftOption::TLdeserialize, exception);
      flags &= ~FLAG_19;
  }
  ```

  - `convert` passes the param of the old layer, with its name and type there, to a static method and assigns the result to the field. The name of the method is full, it
    is checked by javac. The type is written without the flag; the flag of the param has to be the same as of the field, only a required param may become optional. The same old name with
    another type needs a line of its own. An `upgrade` whose param has the type of the field already is read without the method.
  - `drop` reads the param and forgets it, it is not written. Its bit is cleared, unless it guards another param too. The Java class of
    its type has to be in `types.tlgen`.
  - A line that no `upgrade` needs is a build error.
- The bits of the added params are cleared after reading (`flags2 &= ~(FLAG_27 | FLAG_28)`). The app may have set such a bit in an object of an
  old layer, then the old writer kept the bit without the param.
- The id has to be an old one of the same constructor and may be in one line only.
- A constructor with `upgrade` or `external` is always in a `type`, also if it is the only one: `TLGen_UserFull` is abstract,
  `TLGen_UserFull_userFull` is the actual constructor. The parent of the only constructor declares all its fields, the `public flags` too, without
  `shared`.
- An `external` class extends the actual one (`TL_userFull_layer134 extends TLGen_UserFull_userFull`), so `instanceof` finds it. It has a `public static final int constructor` and overrides `readParams` and `serializeToStream`.
  If the constructor is removed from the scheme (`userContact`), the line is in the block of any constructor of the type and the class extends
  the type itself: `TL_userContact_old2 extends TLGen_User`.
  It is `public` if it is in another package, and the flags words it uses are `public flags`. Two classes with one id are an error of javac.
- Objects that contain such a value are written with other bytes than they were read from. So before a type gets `upgrade`, check that all
  classes that contain it, the ones of old layers too, read it by the id with `TLdeserialize` of the type.

### Enums

```
enum BaseTheme {
    constructor baseThemeArctic#5b11125a
    constructor baseThemeClassic#c3a12462
}
```

A type whose constructors have no params is one Java enum, `TLGen_BaseTheme`. The constants have the names of the constructors, without the
namespace (`auth.codeTypeSms` is `TLGen_auth_CodeType.codeTypeSms`):

```java
if (settings.base_theme == TLGen_BaseTheme.baseThemeDay)
request.reason = TLGen_ReportReason.inputReportReasonSpam;
```

- The lines are the same as in `type`: every constructor of the actual layer has to be there, `ignore` is a constructor that the app does not
  parse, `constructor deprecated` is a constant with `_layerN`. `shared`, `open` and blocks of directives are errors, a constructor with params too: when a new
  layer adds one, the type has to become a `type`.
- An enum is a `TLEnum`, not a `TLObject`. It has `TLdeserialize` and `serializeToStream` as other types. `==` works for `null` as `instanceof`
  did; `switch` crashes on `null`, use it only for a param that is always there.
- An unknown id is `null` or an exception, as for a `type`.
- A param of such a type is written as any object: an optional one sets its bit with `!= null`. `Vector<BaseTheme>` is read and written with
  `Vector.deserializeEnum` / `Vector.serializeEnum`; hand-written classes have to use them too.
- A response has to be a `TLObject`, so a method that returns an enum is a `TLMethod<TLEnumObject<TLGen_Bool>>`, the constant is `res.value`. To check
  a response, use `TLGen_Bool.boolTrue.is(res)`: it is `false` for `null`, for the other constant and for any other object. `==` with a `TLObject` does not
  compile. Now only `Bool` comes as a response. A vector of an enum as a response is a build error.
- A `Bool` param is still a `boolean`, `TLGen_Bool` is only for responses.
- `getClass()` is the same for all constants. Replace comparisons of classes by hand, the compiler does not find them.
- The logs write the name of the constant instead of an object.
- `Tools/tl_method_names.py` turns `x instanceof <old class>` into `x == <constant>` and `new <old class>()` into the constant. A pair for it has a
  dot: `TLRPC.TL_baseThemeDay TLGen_BaseTheme.baseThemeDay`.

## Language

A line based format. Comments start with `#` (at the beginning of a line or after a space) or `//`. The lines are described in
[Generated methods](#generated-methods) and [Generated constructors](#generated-constructors). A line refers to its definition as
`name#id`: the variant of this id from the newest layer that has it. Ids do not collide; several variants of one id differ only
in the flags that the server added later.

### Default rules

Directives are needed only where a class differs from these rules.

- **Field names.** The TL param name; Java keywords get an `is` prefix (`public` -> `isPublic`).
- **Field types.** `int`, `long`, `double`, `string` -> `int`, `long`, `double`, `String`; `bytes` -> `byte[]`; `Bool`
  and `flags.N?true` -> `boolean`; `#` -> `int`; `Vector<int|long|string|bytes>` ->
  `ArrayList<Integer|Long|String|byte[]>`; a boxed type `T` -> its class from `types.tlgen`, `Vector<T>` ->
  `ArrayList<class from types.tlgen>`.
- **Field declarations.** A class declares a field for every param, in the order of the params, then the ones of the `custom` directives.
  Params listed with `shared` are declared by the parent.
- **Initial values.** A required vector is `new ArrayList<>()`, everything else has none without `init`.
- **readParams** is generated for constructors with params. For methods only with `read`.
- **serializeToStream** is generated for every constructor and method.
- **Reading flags.** The flags word is read, then every `flags.N?true` of it; conditional params are read under
  `if (hasFlag(flags, FLAG_N))`, consecutive params of one bit share the `if`.
- **Writing flags.** Right before a flags word is written, its bits are set from the values of the params they guard
  (`flags = setFlag(flags, FLAG_N, ...)`), in the order of the first param of each bit:
  - a `flags.N?true` param: by its value, `setFlag(flags, FLAG_N, p)`;
  - a `flags.N?Type` param of a nullable Java type (an object, `String`, `byte[]`, a vector) or a `boxed` one: `p != null`.

  Not set by default, because the value does not tell whether the param is present: `int` / `long` / `double` / `Bool`
  params without `boxed`, other nullable fields with an initializer (`init list = new ArrayList<>()`), and bits that guard several params. Such a bit is
  written as it is (the caller or `readParams` sets it) unless it has a `flag` condition. `manual` turns the default
  off for a param, `flag` replaces the condition of any bit.
- **Superclass.** `TLMethod<T>` for a method, `T` comes from the return type in the scheme (`Vector<T>` gives `TLMethod<Vector<T>>`;
  `Vector<int>` and `Vector<long>` give `Vector<Vector.Int>` and `Vector<Vector.Long>`, `Vector<string>` gives `Vector.Strings`). The
  class of the type for a constructor inside `type`, `TLObject` outside of it.
- **Deserializer.** The parent of a `type`: `TLdeserialize` and a private `fromConstructor` with every `constructor` of the type. A
  constructor outside of `type`: its own `TLdeserialize`. Other classes: only with the `deserializer` directive.
- **Method response.** `deserializeResponseT` returns `T.TLdeserialize(stream, constructor, exception)` or
  `Vector.TLDeserialize(stream, constructor, exception, T::TLdeserialize)`.
- **Native buffers.** A class that declares `NativeByteBuffer` fields (`type bytes NativeByteBuffer`) gets `freeResources()`:
  it returns them to the pool, unless `disableFree` is set.
- `@Override` on `readParams`, `serializeToStream`, `deserializeResponseT`.
- A field named like a method parameter (`stream`, `exception`) is written as `this.<name>`.

### Directives

| directive | meaning |
|---|---|
| `rename <tlParam> <javaName>` | the field of a param has another name (`rename long _long`) |
| `type <field> <JavaType>` | the type of an object, a vector of objects or `bytes` differs from the rules (`type file_reference NativeByteBuffer`, `type peer TLRPC.TL_inputPeerUser`, `type list ArrayList<TLRPC.TL_x>`) |
| `init <field> = <expr>` | the initializer of a param field (`init entities = new ArrayList<>()`) |
| `boxed a, b` | optional `int` / `long` / `double` / `Bool` params are `Integer` / `Long` / `Double` / `Boolean` fields, `null` means that the param is absent. The bit is set with `!= null`, also with an `init`, unless the param is `manual`. Any other param is an error. A bit that guards several params needs a `flag` condition |
| `custom <JavaType> <name> [= <expr>]` | a field that is not a param of the class (the build fails if it is): client-side state (`custom boolean updateUnreadState = true`), or a field that other constructors share, see `shared` |
| `manual a, b` | the bits of these params are not set before writing, the flags word keeps what the caller or `readParams` put there (only for params whose bit is set by default) |
| `public flags` | the flags word is a `public` field, not a `private` one: the app sets or reads its bits |
| `flag <flags>.<N> = <expr>` | the bit is set from a custom condition before writing (`flag flags.4 = resell_amount != null && !resell_amount.isEmpty()`); also for a bit that is not set by default (`flag flags.18 = restricted` when `restriction_reason` shares the bit). A `flag` equal to the default is an error |
| `upgrade <name>#<id>`, `external <class>` | an old id of the constructor, see [Old layers](#old-layers) |
| `convert <field> = <full method name>(<old param>:<old type>)` | the `upgrade` lines read `<old param>` into `<field>` with a static method |
| `drop a, b` | the `upgrade` lines read these old params and forget them |
| `deserializer` | a single-constructor static `TLdeserialize` for a class that does not get one by default (a method, a subclass) |
| `noread` | a constructor with params but without `readParams` (write-only) |
| `read` | a method with `readParams` (requests stored in the database) |
| `nowrite` | no `serializeToStream` |
| `keep` | `@Keep` on the class |

### Generated Java

```
type messages.Chats {
    shared chats, count
    constructor messages.chats#64ff9fd5
    constructor messages.chatsSlice#9cd81144
}
```

```java
public abstract class TLGen_messages_Chats extends TLObject {
    public ArrayList<TLGen_Chat> chats = new ArrayList<>();
    public int count;

    public static TLGen_messages_Chats TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        return TLdeserialize("messages.Chats", fromConstructor(constructor), stream, constructor, exception);
    }

    private static TLGen_messages_Chats fromConstructor(int constructor) {
        switch (constructor) {
            case TLGen_messages_Chats_chats.constructor:
                return new TLGen_messages_Chats_chats();
            case TLGen_messages_Chats_chatsSlice.constructor:
                return new TLGen_messages_Chats_chatsSlice();
        }
        return null;
    }
}

public final class TLGen_messages_Chats_chatsSlice extends TLGen_messages_Chats {
    public static final int constructor = 0x9cd81144;

    @Override
    public String getName() {
        return "messages.chatsSlice";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        count = stream.readInt32(exception);
        chats = Vector.deserialize(stream, TLGen_Chat::TLdeserialize, exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        stream.writeInt32(count);
        Vector.serialize(stream, chats);
    }
}
```

## Workflow

- **A new layer.** Add `tlscheme/<N>.json` and raise `TLRPC.LAYER`: definitions are loaded from layer 1 up to it.
  The build fails and lists the methods and the constructors whose id is not in the new layer, and the new constructors of the types in
  `classes.tlgen`. Replace the ids and check the callers (the compiler does not find [everything](#using-them)), or keep the old
  ones with `deprecated`. Add the new methods to the list.
- **New flags of the same id.** Nothing to do: the newest variant is generated, the new bits are set by default. Add `manual` /
  `flag` / `init` if needed.
- **A constructor got a new id, and the old version is still needed** (for the database): keep both lines, the old one with
  `constructor deprecated`.
- **A class needs custom logic.** Write it by hand and delete its line; a type is moved as a whole.
