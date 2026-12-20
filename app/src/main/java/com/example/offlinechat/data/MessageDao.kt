package com.example.offlinechat.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {

    @Query("SELECT * FROM messages ORDER BY timestamp ASC")
    fun getAll(): Flow<List<Message>>

    @Insert
    suspend fun insert(message: Message)
}
