package com.tasirin.tvbrowser.data

import android.content.Context
import androidx.room.Room
import java.util.concurrent.Executors

/** Satu instance Room + executor latar untuk semua akses database. */
object BasisData {
    @Volatile
    private var instance: AppDb? = null

    val executor = Executors.newSingleThreadExecutor()

    fun ambil(context: Context): AppDb =
        instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDb::class.java,
                "tasirin-tv-browser.db"
            ).build().also { instance = it }
        }
}
