package com.netra.vpn.vpn.protocol.ikev2

import com.netra.vpn.vpn.api.VpnProtocolAdapter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class Ikev2Module {

    @Binds
    @IntoSet
    abstract fun bindIkev2Adapter(adapter: Ikev2VpnAdapter): VpnProtocolAdapter
}
