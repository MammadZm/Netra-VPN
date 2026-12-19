package com.netra.vpn.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ServerDao {

    @Query("SELECT * FROM servers ORDER BY country ASC, city ASC, name ASC")
    abstract fun observeAll(): Flow<List<ServerEntity>>

    @Upsert
    abstract suspend fun upsertAll(items: List<ServerEntity>)

    @Query("DELETE FROM servers")
    abstract suspend fun clear()

    @Transaction
    open suspend fun replaceAll(items: List<ServerEntity>) {
        clear()
        upsertAll(items)
    }
}
