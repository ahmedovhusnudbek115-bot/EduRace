package uz.jarvis.app

import android.app.Application
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ilova darajasidagi sozlash: kutilmagan xato (crash) bo'lsa, uning tafsilotini faylga yozadi.
 * Sozlamalar > "Oxirgi xato" bo'limida ko'rish va dasturchiga yuborish mumkin.
 */
class JarvisApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                crashFile(this).writeText("$stamp  [${thread.name}]\n$sw".take(20000))
            } catch (x: Exception) {
                Log.e("Jarvis", "crash log failed", x)
            }
            previous?.uncaughtException(thread, e)
        }
    }

    companion object {
        fun crashFile(ctx: android.content.Context) = File(ctx.filesDir, "last_crash.txt")
    }
}
