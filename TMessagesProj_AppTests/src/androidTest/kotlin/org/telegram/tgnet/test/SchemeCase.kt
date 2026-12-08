package org.telegram.tgnet.test

import org.telegram.tgnet.InputSerializedData
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.model.TlGen_Object
import kotlin.reflect.KClass

typealias TlDeserializer = (stream: InputSerializedData, constructor: Int, exception: Boolean) -> TLObject

/**
 * One round trip to check: random [model] objects written by the scheme, read back by each of
 * [deserializers] (hand-written tgnet code) and written again. The generated `SchemeCases` lists them.
 */
class SchemeCase(
    val name: String,
    val model: KClass<out TlGen_Object>,
    /** Set for constructors that left the scheme: the re-written bytes may legitimately differ. */
    val legacyLayer: Int?,
    vararg val deserializers: TlDeserializer,
) {
    override fun toString() = name
}
