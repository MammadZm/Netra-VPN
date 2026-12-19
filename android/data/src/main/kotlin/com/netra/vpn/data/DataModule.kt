package com.netra.vpn.data

import android.content.Context
import androidx.room.Room
import com.netra.vpn.data.local.NetraDatabase
import com.netra.vpn.data.local.ServerDao
import com.netra.vpn.domain.AccountRepository
import com.netra.vpn.domain.AuthRepository
import com.netra.vpn.domain.DiagnosticsRepository
import com.netra.vpn.domain.ServerRepository
import com.netra.vpn.domain.VpnConfigRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    @Singleton
    abstract fun bindServerRepository(impl: ServerRepositoryImpl): ServerRepository

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindAccountRepository(impl: AccountRepositoryImpl): AccountRepository

    @Binds
    @Singleton
    abstract fun bindDiagnosticsRepository(impl: DiagnosticsRepositoryImpl): DiagnosticsRepository

    @Binds
    @Singleton
    abstract fun bindVpnConfigRepository(impl: VpnConfigRepositoryImpl): VpnConfigRepository

    companion object {
        @Provides
        @Singleton
        fun provideDatabase(@ApplicationContext context: Context): NetraDatabase =
            Room.databaseBuilder(context, NetraDatabase::class.java, "netra.db").build()

        @Provides
        @Singleton
        fun provideServerDao(database: NetraDatabase): ServerDao = database.serverDao()
    }
}
