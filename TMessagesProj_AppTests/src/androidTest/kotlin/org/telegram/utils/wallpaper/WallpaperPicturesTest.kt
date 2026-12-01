package org.telegram.utils.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

/** The store of ready pictures and atomic saving. Run by the developer. */
class WallpaperPicturesTest {

    private lateinit var dir: File
    private lateinit var pictures: File
    private lateinit var legacy: File

    @Before
    fun setUp() {
        dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "image_store_test")
        dir.deleteRecursively()
        dir.mkdirs()
        WallpaperImageStore.setDirectory(dir)
        pictures = File(dir, "pictures")
        legacy = File(dir, "legacy")
        legacy.mkdirs()
        WallpaperFiles.setPicturesDirectory(pictures, legacy)
    }

    @After
    fun tearDown() {
        WallpaperFiles.setPicturesDirectory(null, null)
        dir.deleteRecursively()
    }

    @Test
    fun opaquePictureSurvivesAsAPhoto() {
        val picture = Bitmap.createBitmap(120, 240, Bitmap.Config.ARGB_8888)
        picture.eraseColor(0xff4080c0.toInt())
        picture.setHasAlpha(false)

        assertFalse(WallpaperImageStore.contains("photo"))
        assertTrue(WallpaperImageStore.save("photo", picture))
        assertTrue(WallpaperImageStore.contains("photo"))

        val loaded = WallpaperImageStore.load("photo")!!
        assertEquals(120, loaded.width)
        assertEquals(240, loaded.height)
        assertTrue(Math.abs(Color.blue(loaded.getPixel(60, 120)) - 0xc0) <= 4)
        assertEquals(listOf("photo"), dir.listFiles()!!.filter { it.isFile }.map { it.name })
    }

    @Test
    fun transparentPictureIsKeptExactly() {
        val picture = Bitmap.createBitmap(60, 60, Bitmap.Config.ARGB_8888)
        picture.eraseColor(0x80ff0000.toInt())

        assertTrue(WallpaperImageStore.save("thumb", picture))
        assertTrue(picture.sameAs(WallpaperImageStore.load("thumb")))
    }

    @Test
    fun brokenPictureIsDropped() {
        val picture = Bitmap.createBitmap(120, 240, Bitmap.Config.ARGB_8888)
        picture.eraseColor(0x80ff0000.toInt())
        WallpaperImageStore.save("thumb", picture)
        RandomAccessFile(File(dir, "thumb"), "rw").use { it.setLength(10) }

        assertNull(WallpaperImageStore.load("thumb"))
        assertFalse(WallpaperImageStore.contains("thumb"))
        assertNull(WallpaperImageStore.load("absent"))
    }

    @Test
    fun atomicSaveReplacesTheFileAndLeavesNoTemporaryOne() {
        val file = File(dir, "wallpaper.jpg")
        file.writeText("old content")
        File(dir, "wallpaper.jpg.tmp").writeText("left by a killed process")
        val picture = Bitmap.createBitmap(80, 160, Bitmap.Config.ARGB_8888)
        picture.eraseColor(0xff00ff00.toInt())

        assertTrue(WallpaperFiles.saveBitmap(picture, Bitmap.CompressFormat.JPEG, 87, file))

        val loaded = BitmapFactory.decodeFile(file.absolutePath)
        assertNotNull(loaded)
        assertEquals(80, loaded.width)
        assertEquals(listOf("wallpaper.jpg"), dir.listFiles()!!.filter { it.isFile }.map { it.name })
    }

    @Test
    fun pictureLeftByAnOlderVersionIsMovedOnFirstUse() {
        File(legacy, "Blue_1_wp42.jpg").writeText("photo")

        val file = WallpaperFiles.userPicture("Blue_1_wp42.jpg")

        assertEquals(File(pictures, "Blue_1_wp42.jpg"), file)
        assertEquals("photo", file.readText())
        assertFalse(File(legacy, "Blue_1_wp42.jpg").exists())
        assertEquals(file, WallpaperFiles.userPicture("Blue_1_wp42.jpg"))
    }

    @Test
    fun pictureInTheNewDirectoryWinsOverAnOldOne() {
        pictures.mkdirs()
        File(pictures, "a.jpg").writeText("new")
        File(legacy, "a.jpg").writeText("old")

        assertEquals("new", WallpaperFiles.userPicture("a.jpg").readText())
        assertTrue(File(legacy, "a.jpg").exists())
    }

    @Test
    fun emptyNameNeverPointsAtTheDirectory() {
        val file = WallpaperFiles.userPicture("")
        assertFalse(file.exists())
        assertNotNull(file.parentFile)
        assertEquals(pictures, file.parentFile)
        assertFalse(WallpaperFiles.themePicture(null).exists())
    }

    @Test
    fun themePictureIsNamedByItsLink() {
        val first = WallpaperFiles.themePicture("https://attheme.org?slug=abc")
        val second = WallpaperFiles.themePicture("https://attheme.org?slug=abd")
        assertTrue(first.name.endsWith(".wp"))
        assertFalse(first == second)
        assertEquals(first, WallpaperFiles.themePicture("https://attheme.org?slug=abc"))
    }

    @Test
    fun copyReplacesTheTargetAndLeavesNoTemporaryFile() {
        pictures.mkdirs()
        val from = File(legacy, "from.jpg").apply { writeText("content") }
        val to = File(pictures, "to.jpg").apply { writeText("old") }
        File(pictures, "to.jpg.tmp").writeText("left by a killed process")

        assertTrue(WallpaperFiles.copy(from, to))

        assertEquals("content", to.readText())
        assertEquals(listOf("to.jpg"), pictures.list()!!.toList())
        assertFalse(WallpaperFiles.copy(File(legacy, "absent.jpg"), File(pictures, "x.jpg")))
        assertEquals(listOf("to.jpg"), pictures.list()!!.toList())
    }
}
