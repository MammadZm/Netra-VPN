package com.netra.vpn.vpn.protocol.l2tp

import com.netra.vpn.vpn.api.VpnProtocolAdapter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class L2tpModule {

    @Binds
    @IntoSet
    abstract fun bindL2tpAdapter(adapter: L2tpIpsecAdapter): VpnProtocolAdapter
}
