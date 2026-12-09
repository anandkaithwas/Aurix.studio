package com.aurix.studio.data.spotify

import androidx.room.Dao
import androidx.room.Query

/**
 * Compatibility queries for historical Spotify live-play rows. The account integration no longer creates new rows;
 * downloaded Spotify exports still use these queries to deduplicate older live rows safely.
 */
@Dao
interface SpotifyDao {
    /**
     * When a song was played in a downloaded Spotify history ("spotify"), between two times: by name or Spotify URI.
     */
    @Query("SELECT timestamp FROM imported_plays WHERE origin = 'spotify' AND (songKey = :key OR sourceId = :uri) AND timestamp BETWEEN :from AND :to")
    suspend fun downloadTimes(key: String, uri: String, from: Long, to: Long): List<Long>

    /**
     * Removes legacy live plays duplicated by a later downloaded history, using the same song key or source URI.
     */
    @Query(
        """DELETE FROM imported_plays WHERE origin = 'spotify_live' AND EXISTS (
               SELECT 1 FROM imported_plays d WHERE d.origin = 'spotify'
               AND (d.songKey = imported_plays.songKey OR d.sourceId = imported_plays.sourceId)
               AND d.timestamp BETWEEN imported_plays.timestamp - :slackMs AND imported_plays.timestamp + imported_plays.playedMs + :slackMs)"""
    )
    suspend fun dropLiveTwins(slackMs: Long): Int

    @Query("SELECT COUNT(*) FROM imported_plays WHERE origin = 'spotify_live'")
    suspend fun livePlays(): Int
}
