package com.minddump.app

import com.minddump.app.testserver.MockFnsServer
import com.minddump.core.di.FnsSyncModule
import com.minddump.core.sync.ws.FnsWsTransport
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [FnsSyncModule::class]
)
object TestSyncModule {

    @Provides
    @Singleton
    fun provideMockFnsServer(): MockFnsServer {
        val server = MockFnsServer()
        server.start()
        return server
    }

    @Provides
    @Singleton
    fun provideFnsWebSocketTransport(server: MockFnsServer): FnsWsTransport {
        return server.createTransport()
    }
}
