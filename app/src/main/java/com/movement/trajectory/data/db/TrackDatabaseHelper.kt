package com.movement.trajectory.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.movement.trajectory.data.model.TrackPoint

class TrackDatabaseHelper private constructor(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "trajectory_track.db"
        private const val DATABASE_VERSION = 1

        const val TABLE_NAME = "track_points"
        const val COLUMN_ID = "id"
        const val COLUMN_LATITUDE = "latitude"
        const val COLUMN_LONGITUDE = "longitude"
        const val COLUMN_ADDRESS = "address"
        const val COLUMN_TIMESTAMP = "timestamp"

        @Volatile
        private var INSTANCE: TrackDatabaseHelper? = null

        fun getInstance(context: Context): TrackDatabaseHelper {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TrackDatabaseHelper(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        val createTableQuery = """
            CREATE TABLE $TABLE_NAME (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_LATITUDE REAL NOT NULL,
                $COLUMN_LONGITUDE REAL NOT NULL,
                $COLUMN_ADDRESS TEXT NOT NULL,
                $COLUMN_TIMESTAMP INTEGER NOT NULL
            )
        """.trimIndent()
        db.execSQL(createTableQuery)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_NAME")
        onCreate(db)
    }

    @Synchronized
    fun insertTrackPoint(point: TrackPoint): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COLUMN_LATITUDE, point.latitude)
            put(COLUMN_LONGITUDE, point.longitude)
            put(COLUMN_ADDRESS, point.address)
            put(COLUMN_TIMESTAMP, point.timestamp)
        }
        return db.insert(TABLE_NAME, null, values)
    }

    @Synchronized
    fun updateAddress(id: Long, address: String): Int = writableDatabase.update(
        TABLE_NAME,
        ContentValues().apply { put(COLUMN_ADDRESS, address) },
        "$COLUMN_ID = ?",
        arrayOf(id.toString())
    )

    @Synchronized
    fun getAllTrackPoints(): List<TrackPoint> {
        val list = mutableListOf<TrackPoint>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_NAME,
            null,
            null,
            null,
            null,
            null,
            "$COLUMN_TIMESTAMP ASC"
        )
        cursor.use { c ->
            val idIndex = c.getColumnIndexOrThrow(COLUMN_ID)
            val latIndex = c.getColumnIndexOrThrow(COLUMN_LATITUDE)
            val lngIndex = c.getColumnIndexOrThrow(COLUMN_LONGITUDE)
            val addressIndex = c.getColumnIndexOrThrow(COLUMN_ADDRESS)
            val timeIndex = c.getColumnIndexOrThrow(COLUMN_TIMESTAMP)

            while (c.moveToNext()) {
                list.add(
                    TrackPoint(
                        id = c.getLong(idIndex),
                        latitude = c.getDouble(latIndex),
                        longitude = c.getDouble(lngIndex),
                        address = c.getString(addressIndex),
                        timestamp = c.getLong(timeIndex)
                    )
                )
            }
        }
        return list
    }

    @Synchronized
    fun deleteAllTrackPoints(): Int {
        val db = writableDatabase
        return db.delete(TABLE_NAME, null, null)
    }

    @Synchronized
    fun getTrackPointCount(): Int {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT COUNT(*) FROM $TABLE_NAME", null)
        var count = 0
        cursor.use { c ->
            if (c.moveToFirst()) {
                count = c.getInt(0)
            }
        }
        return count
    }

    @Synchronized
    fun getLastTrackPoint(): TrackPoint? {
        val db = readableDatabase
        val cursor = db.query(
            TABLE_NAME,
            null,
            null,
            null,
            null,
            null,
            "$COLUMN_TIMESTAMP DESC",
            "1"
        )
        cursor.use { c ->
            if (c.moveToFirst()) {
                val idIndex = c.getColumnIndexOrThrow(COLUMN_ID)
                val latIndex = c.getColumnIndexOrThrow(COLUMN_LATITUDE)
                val lngIndex = c.getColumnIndexOrThrow(COLUMN_LONGITUDE)
                val addressIndex = c.getColumnIndexOrThrow(COLUMN_ADDRESS)
                val timeIndex = c.getColumnIndexOrThrow(COLUMN_TIMESTAMP)
                return TrackPoint(
                    id = c.getLong(idIndex),
                    latitude = c.getDouble(latIndex),
                    longitude = c.getDouble(lngIndex),
                    address = c.getString(addressIndex),
                    timestamp = c.getLong(timeIndex)
                )
            }
        }
        return null
    }
}
