package org.telegram.schemetests.emit

import com.squareup.kotlinpoet.ClassName

/**
 * Names shared by generated code and the hand-written test runtime it builds on.
 * The runtime classes must exist in androidTest sources; generated code only refers to them.
 */
internal object Names {
    // hand-written runtime
    const val RUNTIME_PACKAGE = "org.telegram.tgnet.model"
    val TL_OBJECT = ClassName(RUNTIME_PACKAGE, "TlGen_Object")
    val SCHEME_CASE = ClassName("org.telegram.tgnet.test", "SchemeCase")

    // app
    val OUTPUT = ClassName("org.telegram.tgnet", "OutputSerializedData")

    // generated
    const val MODEL_PACKAGE = "org.telegram.tgnet.model.generated"
    const val CASES_PACKAGE = "org.telegram.tgnet.test.generated"
    const val CASES_OBJECT = "SchemeCases"

    fun modelType(type: String) = "TlGen_" + type.replace('.', '_')

    fun modelClass(type: String, simpleName: String) = ClassName(MODEL_PACKAGE, modelType(type), simpleName)

    /** Data class of a constructor in the latest layer: `TL_<predicate>` */
    fun constructorClassName(predicate: String) = "TL_" + predicate.replace('.', '_')
}
