package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SolvedMathDao {
    @Query("SELECT * FROM solved_maths ORDER BY createdAt DESC")
    fun getAllSolved(): Flow<List<SolvedMathEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSolved(entity: SolvedMathEntity): Long

    @Query("UPDATE solved_maths SET isBookmarked = :bookmarked WHERE id = :id")
    suspend fun setBookmarked(id: Long, bookmarked: Boolean)

    @Query("DELETE FROM solved_maths WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM solved_maths")
    suspend fun clearAll()
}
