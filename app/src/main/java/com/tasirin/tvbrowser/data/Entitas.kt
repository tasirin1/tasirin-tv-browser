package com.tasirin.tvbrowser.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

/** Bookmark yang disimpan pengguna lewat bintang di bilah alamat. */
@Entity(tableName = "bookmark")
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val judul: String,
    val url: String,
    val waktuDitambah: Long = System.currentTimeMillis()
)

/** Satu kunjungan halaman; url unik supaya kunjungan ulang memperbarui waktu. */
@Entity(tableName = "riwayat")
data class Riwayat(
    @PrimaryKey val url: String,
    val judul: String,
    val waktuKunjung: Long = System.currentTimeMillis()
)

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmark ORDER BY waktuDitambah DESC")
    fun semua(): List<Bookmark>

    @Query("SELECT COUNT(*) FROM bookmark WHERE url = :url")
    fun hitungUrl(url: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun tambah(bookmark: Bookmark)

    @Query("DELETE FROM bookmark WHERE url = :url")
    fun hapusUrl(url: String)

    @Delete
    fun hapus(bookmark: Bookmark)

    @Query("DELETE FROM bookmark")
    fun hapusSemua()
}

@Dao
interface RiwayatDao {
    @Query("SELECT * FROM riwayat ORDER BY waktuKunjung DESC LIMIT 100")
    fun semua(): List<Riwayat>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun catat(riwayat: Riwayat)

    @Delete
    fun hapus(riwayat: Riwayat)

    @Query("DELETE FROM riwayat")
    fun hapusSemua()
}

@Database(entities = [Bookmark::class, Riwayat::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun riwayatDao(): RiwayatDao
}
