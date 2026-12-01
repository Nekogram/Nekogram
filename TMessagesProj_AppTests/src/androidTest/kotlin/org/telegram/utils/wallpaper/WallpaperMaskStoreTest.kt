package org.telegram.utils.wallpaper

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

/** Disk behaviour of the pattern mask store. Run by the developer. */
class WallpaperMaskStoreTest {

    private lateinit var dir: File

    private val svg = """
        <svg xmlns="http://www.w3.org/2000/svg" width="100" height="200" viewBox="0 0 100 200">
            <rect x="10" y="20" width="50" height="60" fill="#000000"/>
            <circle cx="60" cy="150" r="30" fill="#000000"/>
        </svg>
    """.trimIndent()

    private val svgWithSlots = """
        <svg xmlns="http://www.w3.org/2000/svg" width="100" height="200" viewBox="0 0 100 200">
            <rect x="10" y="20" width="50" height="60" fill="#000000"/>
            <g id="GiftPatterns">
                <rect x="5" y="5" width="20" height="20" transform="rotate(15)"/>
                <rect x="60" y="120" width="30" height="30"/>
            </g>
        </svg>
    """.trimIndent()

    private fun source(text: String, opened: AtomicInteger? = null) = WallpaperMaskStore.Source {
        opened?.incrementAndGet()
        ByteArrayInputStream(text.toByteArray())
    }

    private fun files() = dir.listFiles()!!.toList()

    @Before
    fun setUp() {
        dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "mask_store_test")
        dir.deleteRecursively()
        dir.mkdirs()
        WallpaperMaskStore.setDirectory(dir)
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun createsOnceThenReadsFromDisk() {
        val key = WallpaperMaskStore.Key.of("pattern", 200)
        val opened = AtomicInteger()

        val created = WallpaperMaskStore.loadOrCreate(key, source(svg, opened))
        assertNotNull(created)
        assertEquals(Bitmap.Config.ALPHA_8, created!!.bitmap.config)
        assertEquals(200, created.bitmap.width)
        assertEquals(400, created.bitmap.height)
        assertTrue(WallpaperMaskStore.contains(key))

        val loaded = WallpaperMaskStore.loadOrCreate(key, source(svg, opened))
        assertNotNull(loaded)
        assertTrue(created.bitmap.sameAs(loaded!!.bitmap))
        assertEquals(1, opened.get())
        assertEquals(1, files().size)
    }

    @Test
    fun widthIsPartOfTheKey() {
        WallpaperMaskStore.loadOrCreate(WallpaperMaskStore.Key.of("pattern", 200), source(svg))
        WallpaperMaskStore.loadOrCreate(WallpaperMaskStore.Key.of("pattern", 100), source(svg))
        assertEquals(2, files().size)
        assertEquals(100, WallpaperMaskStore.load(WallpaperMaskStore.Key.of("pattern", 100))!!.bitmap.width)
    }

    @Test
    fun keepsGiftSlots() {
        val key = WallpaperMaskStore.Key.of("gift", 200)
        val created = WallpaperMaskStore.loadOrCreate(key, source(svgWithSlots))!!
        assertEquals(2, created.giftPatternPositions!!.size)

        val loaded = WallpaperMaskStore.load(key)!!
        assertEquals(2, loaded.giftPatternPositions!!.size)
        for (i in 0 until 2) {
            assertEquals(created.giftPatternPositions!![i].rect, loaded.giftPatternPositions!![i].rect)
            assertEquals(created.giftPatternPositions!![i].matrix, loaded.giftPatternPositions!![i].matrix)
        }
    }

    /** Old patterns are PNG pictures: the mask is their alpha channel scaled to the key's width. */
    @Test
    fun readsPngPatterns() {
        val picture = Bitmap.createBitmap(50, 100, Bitmap.Config.ARGB_8888)
        picture.eraseColor(0x80ffffff.toInt())
        val png = java.io.ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

        val key = WallpaperMaskStore.Key.of("png", 200)
        val created = WallpaperMaskStore.loadOrCreate(key) { ByteArrayInputStream(png) }!!
        assertEquals(Bitmap.Config.ALPHA_8, created.bitmap.config)
        assertEquals(200, created.bitmap.width)
        assertEquals(400, created.bitmap.height)
        assertTrue(created.bitmap.sameAs(WallpaperMaskStore.load(key)!!.bitmap))
    }

    @Test
    fun missingSourceLeavesNothingBehind() {
        val key = WallpaperMaskStore.Key.of("absent", 200)
        assertNull(WallpaperMaskStore.loadOrCreate(key) { null })
        assertNull(WallpaperMaskStore.loadOrCreate(key, source("not an svg")))
        assertFalse(WallpaperMaskStore.contains(key))
        assertTrue(files().isEmpty())
    }

    @Test
    fun truncatedFileIsDroppedAndRebuilt() {
        val key = WallpaperMaskStore.Key.of("pattern", 200)
        val created = WallpaperMaskStore.loadOrCreate(key, source(svg))!!
        val file = files().single()
        RandomAccessFile(file, "rw").use { it.setLength(file.length() / 2) }

        assertNull(WallpaperMaskStore.load(key))
        assertFalse(file.exists())

        val rebuilt = WallpaperMaskStore.loadOrCreate(key, source(svg))!!
        assertTrue(created.bitmap.sameAs(rebuilt.bitmap))
    }

    @Test
    fun interruptedWriteIsNotTakenForAMask() {
        val key = WallpaperMaskStore.Key.of("pattern", 200)
        WallpaperMaskStore.loadOrCreate(key, source(svg))
        val file = files().single()
        val bytes = file.readBytes()
        file.delete()
        // what a process killed in the middle of a write leaves: a partial temporary file and no mask
        File(dir, file.name + ".tmp").writeBytes(bytes.copyOf(bytes.size / 3))

        assertFalse(WallpaperMaskStore.contains(key))
        assertNull(WallpaperMaskStore.load(key))
        assertNotNull(WallpaperMaskStore.loadOrCreate(key, source(svg)))
        assertEquals(listOf(file.name), files().map { it.name })
    }

    @Test
    fun concurrentRequestsRasterizeOnce() {
        val key = WallpaperMaskStore.Key.of("pattern", 400)
        val opened = AtomicInteger()
        val start = CountDownLatch(1)
        val results = arrayOfNulls<WallpaperBitmapHolder>(8)
        val threads = List(8) { index ->
            Thread {
                start.await()
                results[index] = WallpaperMaskStore.loadOrCreate(key, source(svg, opened))
            }.apply { start() }
        }
        start.countDown()
        threads.forEach { it.join() }

        assertEquals(1, opened.get())
        assertTrue(results.all { it != null && it.bitmap.sameAs(results[0]!!.bitmap) })
        assertEquals(1, files().size)
    }
}
