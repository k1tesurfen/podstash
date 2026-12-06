package app.podstash.core.testing

/** Loads test fixtures from `core/testing/src/main/resources` (sample feeds, OPML files, API responses). */
object Fixtures {
    fun text(path: String): String = bytes(path).toString(Charsets.UTF_8)

    fun bytes(path: String): ByteArray {
        val stream = Fixtures::class.java.classLoader!!.getResourceAsStream(path) ?: error("Fixture not found: $path")
        return stream.use { it.readBytes() }
    }

    /** Real-world feeds (trimmed to 12 episodes) plus a synthetic edge-case feed. */
    val REAL_FEEDS = listOf("radiolab", "podcasting20", "lagedernation", "thedaily", "planetmoney")
}
