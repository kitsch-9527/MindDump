package com.minddump.app.rule

import com.minddump.app.testserver.MockFnsServer
import org.junit.rules.ExternalResource

class MockFnsServerRule(private val server: MockFnsServer = MockFnsServer()) : ExternalResource() {

    fun getServer(): MockFnsServer = server

    override fun before() {
        server.start()
    }

    override fun after() {
        server.stop()
    }
}
