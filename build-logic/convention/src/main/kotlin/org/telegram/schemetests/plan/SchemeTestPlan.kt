package org.telegram.schemetests.plan

import org.telegram.schemetests.tgnet.TgnetClass
import org.telegram.schemetests.tl.TlVersioned

/** Everything the emitters write, computed from the scheme and the tgnet sources. */
class SchemeTestPlan(
    val latestLayer: Int,
    val models: List<ModelFile>,
    val cases: List<TestCase>,
    /** tgnet classes whose constructor id is in no layer of the scheme */
    val notLinkedClasses: List<String>,
    val warnings: List<String>,
)

/** One sealed class `TlGen_<type>` with a data class per constructor. */
class ModelFile(val type: String, val classes: List<ModelClass>)

class ModelClass(
    val version: TlVersioned,
    /** `TL_<predicate>`, `_layer<N>` appended for a constructor that left the scheme after layer N */
    val className: String,
    /**
     * False for an old constructor of a type that is still in the scheme: it must not be a subtype,
     * otherwise fixtures for the current type would build legacy objects inside current ones.
     */
    val extendsSealedType: Boolean,
    /** Some param uses this constructor as a bare type, so it also writes its params without the id. */
    val usedAsBare: Boolean,
)

enum class TestGroup { LATEST, LEGACY, END_TO_END }

class TestCase(
    val name: String,
    val group: TestGroup,
    val type: String,
    val modelClassName: String,
    /** tgnet classes whose static `TLdeserialize` reads this type; empty when none was linked */
    val deserializers: List<TgnetClass>,
    /** Layer the constructor was last in, for legacy constructors: their output isn't compared byte by byte. */
    val legacyLayer: Int?,
    /** For legacy constructors: chains of types from a database type down to this one. */
    val reachableFrom: List<List<String>>,
)
