package studio.wallpapers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import studio.wallpapers.data.CollectionDb
import studio.wallpapers.data.Wallpaper
import studio.wallpapers.data.PhotoCrop
import studio.wallpapers.images.Images
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CollectionRecoveryTest {
    @Test fun v1PhotosOpenWithTheirOriginalCropOnBothScreens() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = "migration-${UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(database,Context.MODE_PRIVATE,null).use { old ->
                old.execSQL("""CREATE TABLE wallpapers (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL,
                    created INTEGER NOT NULL, originalWidth INTEGER NOT NULL, originalHeight INTEGER NOT NULL,
                    centerX REAL NOT NULL, centerY REAL NOT NULL, zoom REAL NOT NULL, homePreview INTEGER NOT NULL,
                    selected INTEGER NOT NULL, fileName TEXT NOT NULL)""")
                old.execSQL("INSERT INTO wallpapers VALUES ('old','Original',1,80,40,.75,.5,2,1,1,'old')")
                old.version=1
            }
            val db = Room.databaseBuilder(context,CollectionDb::class.java,database)
                .addMigrations(CollectionDb.addHomeCrop).build()
            try {
                val image=db.collection().observe().first().single()
                assertTrue(image.selected)
                assertNull(image.homeCrop)
                assertEquals(PhotoCrop(.75f,.5f,2f),image.cropFor(true))
                assertEquals(image.cropFor(false),image.cropFor(true))
            } finally { db.close() }
        } finally { context.deleteDatabase(database) }
        Unit
    }

    @Test
    fun importedCropSurvivesSourceRemovalAndDatabaseReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = "recovery-${UUID.randomUUID()}.db"
        val input = File.createTempFile("source-", ".png", context.cacheDir)
        val images = Images(context)
        var imported: Wallpaper? = null
        fun open() = Room.databaseBuilder(context, CollectionDb::class.java, database).build()
        try {
            val pixels = IntArray(80 * 40) { if (it % 80 < 40) Color.RED else Color.BLUE }
            val bitmap = Bitmap.createBitmap(pixels, 80, 40, Bitmap.Config.ARGB_8888)
            input.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            bitmap.recycle()
            val item = images.importPhoto(Uri.fromFile(input), false)
            imported = item
            val edit = item.copy(name = "Azul", zoom = 2f, centerX = .75f, homePreview = true)
                .toggleDiptych().withCrop(true,PhotoCrop(.25f,.5f,2f))
            val first = open()
            try { first.collection().save(edit) } finally { first.close() }
            assertTrue(input.delete())

            val reopened = open()
            val restored = try { reopened.collection().observe().first().single() } finally { reopened.close() }
            assertEquals(edit.copy(selected = true), restored)
            val coldImages = Images(context)
            val crop = coldImages.cropped(restored, 10, 20)
            try {
                assertEquals(10, crop.width)
                assertEquals(20, crop.height)
                assertEquals(Color.BLUE, crop.getPixel(0, 0))
                assertEquals(Color.BLUE, crop.getPixel(9, 19))
            } finally { crop.recycle() }
            val home = coldImages.cropped(restored,10,20,home=true)
            try {
                assertEquals(Color.RED,home.getPixel(0,0))
                assertEquals(Color.RED,home.getPixel(9,19))
            } finally { home.recycle() }
            assertNull(coldImages.readyPreview(restored, 80))
            val original = coldImages.preview(restored, 80)
            // The returning card can draw the outgoing photo before its own size is decoded.
            assertSame(original, coldImages.readyPreview(restored, 40))
            assertNull(coldImages.readyPreview(restored.copy(id = "another-photo"), 40))
            val small = coldImages.preview(restored, 40)
            assertEquals(40, small.width)
            assertSame(small, coldImages.readyPreview(restored, 40))
            assertEquals(Color.RED, original.getPixel(0, 0))
            assertEquals(Color.BLUE, original.getPixel(79, 39))
        } finally {
            imported?.let { images.discard(it) }
            input.delete()
            context.deleteDatabase(database)
        }
        Unit
    }
}
