package org.telegram.tgnet.test

import org.junit.Test
import org.junit.experimental.runners.Enclosed
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import org.junit.runners.Parameterized.Parameters
import org.telegram.tgnet.test.generated.SchemeCases

/** Entry point of the TL scheme tests; the cases are generated into build/ by generateSchemeTests. */
@RunWith(Enclosed::class)
class SchemeTest {

    /** Constructors of the latest layer. */
    @RunWith(Parameterized::class)
    class Latest(private val case: SchemeCase) : BaseSchemeTest() {
        @Test
        fun roundTrip() = runCase(case)

        companion object {
            @JvmStatic
            @Parameters(name = "{0}")
            fun cases() = SchemeCases.latest
        }
    }

    /** Old constructors that can still come from the local database. */
    @RunWith(Parameterized::class)
    class Legacy(private val case: SchemeCase) : BaseSchemeTest() {
        @Test
        fun roundTrip() = runCase(case)

        companion object {
            @JvmStatic
            @Parameters(name = "{0}")
            fun cases() = SchemeCases.legacy
        }
    }

    /** Secret chat constructors. */
    @RunWith(Parameterized::class)
    class EndToEnd(private val case: SchemeCase) : BaseSchemeTest() {
        @Test
        fun roundTrip() = runCase(case)

        companion object {
            @JvmStatic
            @Parameters(name = "{0}")
            fun cases() = SchemeCases.endToEnd
        }
    }
}
