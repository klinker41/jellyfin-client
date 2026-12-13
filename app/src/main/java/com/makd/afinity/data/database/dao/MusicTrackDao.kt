package com.makd.afinity.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.makd.afinity.data.database.entities.MusicTrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicTrackDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(track: MusicTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tracks: List<MusicTrackEntity>)

    @Query(
        "SELECT * FROM music_tracks WHERE id = :id AND serverId = :serverId AND userId = :userId LIMIT 1",
    )
    suspend fun getById(id: String, serverId: String, userId: String): MusicTrackEntity?

    @Query(
        "SELECT * FROM music_tracks WHERE albumId = :albumId AND serverId = :serverId AND userId = :userId ORDER BY discNumber ASC, indexNumber ASC",
    )
    suspend fun getByAlbum(
        albumId: String,
        serverId: String,
        userId: String,
    ): List<MusicTrackEntity>

    @Query(
        "SELECT * FROM music_tracks WHERE serverId = :serverId AND userId = :userId ORDER BY name ASC",
    )
    fun getAllFlow(serverId: String, userId: String): Flow<List<MusicTrackEntity>>

    @Query(
        "SELECT * FROM music_tracks WHERE serverId = :serverId AND userId = :userId ORDER BY name ASC",
    )
    suspend fun getAll(serverId: String, userId: String): List<MusicTrackEntity>

    @Query(
        "UPDATE music_tracks SET localFilePath = :path WHERE id = :id AND serverId = :serverId AND userId = :userId",
    )
    suspend fun updateLocalFilePath(id: String, serverId: String, userId: String, path: String)

    @Query(
        "UPDATE music_tracks SET localImagePath = :path WHERE id = :id AND serverId = :serverId AND userId = :userId",
    )
    suspend fun updateLocalImagePath(id: String, serverId: String, userId: String, path: String)

    @Query(
        "UPDATE music_tracks SET albumName = :albumName " +
            "WHERE albumId = :albumId AND serverId = :serverId AND userId = :userId " +
            "AND (albumName IS NULL OR albumName = '')",
    )
    suspend fun backfillAlbumName(
        albumId: String,
        serverId: String,
        userId: String,
        albumName: String,
    )

    @Query(
        """
        UPDATE music_tracks
        SET name = :name,
            albumName = COALESCE(:albumName, albumName),
            artist = COALESCE(:artist, artist),
            indexNumber = COALESCE(:indexNumber, indexNumber),
            discNumber = COALESCE(:discNumber, discNumber),
            productionYear = COALESCE(:productionYear, productionYear),
            runtimeTicks = CASE WHEN :runtimeTicks > 0 THEN :runtimeTicks ELSE runtimeTicks END
        WHERE id = :id AND serverId = :serverId AND userId = :userId
          AND (
            name != :name
            OR (:albumName IS NOT NULL AND albumName IS NOT :albumName)
            OR (:artist IS NOT NULL AND artist IS NOT :artist)
            OR (:indexNumber IS NOT NULL AND indexNumber IS NOT :indexNumber)
            OR (:discNumber IS NOT NULL AND discNumber IS NOT :discNumber)
            OR (:productionYear IS NOT NULL AND productionYear IS NOT :productionYear)
            OR (:runtimeTicks > 0 AND runtimeTicks != :runtimeTicks)
          )
    """,
    )
    suspend fun updateMetadata(
        id: String,
        serverId: String,
        userId: String,
        name: String,
        albumName: String?,
        artist: String?,
        indexNumber: Int?,
        discNumber: Int?,
        productionYear: Int?,
        runtimeTicks: Long,
    )

    @Query("DELETE FROM music_tracks WHERE id = :id AND serverId = :serverId AND userId = :userId")
    suspend fun delete(id: String, serverId: String, userId: String)

    @Query(
        "DELETE FROM music_tracks WHERE albumId = :albumId AND serverId = :serverId AND userId = :userId",
    )
    suspend fun deleteByAlbum(albumId: String, serverId: String, userId: String)

    @Query("SELECT * FROM music_tracks WHERE userId = :userId ORDER BY name ASC")
    fun getAllFlowByUser(userId: String): Flow<List<MusicTrackEntity>>

    @Query("SELECT * FROM music_tracks WHERE userId = :userId ORDER BY name ASC")
    suspend fun getAllByUser(userId: String): List<MusicTrackEntity>
}
