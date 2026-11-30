package com.commercialbreakbreak.app

/** Saved real responses (app/src/test/resources), for the tests. */
object Fixtures {
    fun bytes(name: String): ByteArray =
        checkNotNull(Fixtures::class.java.getResourceAsStream("/$name")) { "no test resource $name" }.use { it.readBytes() }
}
