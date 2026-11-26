package com.linkscanner.data.net

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.time.Instant

class RdapClientTest {

    private val sample = """
        {"objectClassName":"domain","ldhName":"GOOGLE.COM","status":["client delete prohibited"],
         "events":[
           {"eventAction":"registration","eventDate":"1997-09-15T04:00:00Z"},
           {"eventAction":"expiration","eventDate":"2028-09-14T04:00:00Z"},
           {"eventAction":"last changed","eventDate":"2019-09-09T15:39:04Z"}
         ]}
    """.trimIndent()

    private fun client(transport: FakeTransport) = RdapClient(transport)

    @Test fun parsesRegistrationEvent() {
        assertEquals(Instant.parse("1997-09-15T04:00:00Z"), RdapClient.parseRegistration(sample))
    }

    @Test fun parsesWhenEventDateComesFirstAndHasOffset() {
        val json = """{"events":[{"eventDate":"2020-01-02T03:04:05-03:00","eventAction":"registration"}]}"""
        assertEquals(Instant.parse("2020-01-02T06:04:05Z"), RdapClient.parseRegistration(json))
    }

    @Test fun missingOrBrokenDataGivesNull() {
        assertNull(RdapClient.parseRegistration("""{"events":[{"eventAction":"expiration","eventDate":"2028-01-01T00:00:00Z"}]}"""))
        assertNull(RdapClient.parseRegistration("não é json"))
        assertNull(RdapClient.parseRegistration("""{"events":[{"eventAction":"registration","eventDate":"ontem"}]}"""))
    }

    @Test fun registrableDomainHeuristic() {
        assertEquals("google.com", RdapClient.registrableDomain("www.google.com"))
        assertEquals("nubank.com.br", RdapClient.registrableDomain("app.login.nubank.com.br"))
        assertEquals("exemplo.com.br", RdapClient.registrableDomain("exemplo.com.br"))
        assertEquals("bbc.co.uk", RdapClient.registrableDomain("news.bbc.co.uk"))
        assertNull(RdapClient.registrableDomain("192.168.0.1"))
        assertNull(RdapClient.registrableDomain("localhost"))
        assertNull(RdapClient.registrableDomain("[::1]"))
    }

    @Test fun queriesRegistrableDomainAndReturnsDate() = runBlocking {
        val transport = FakeTransport(onGetText = { HttpText(200, sample) })
        val date = client(transport).registrationDate("www.google.com")
        assertEquals(listOf("https://rdap.org/domain/google.com"), transport.fetched)
        assertEquals(Instant.parse("1997-09-15T04:00:00Z"), date)
    }

    @Test fun notFoundGivesNull() = runBlocking {
        val transport = FakeTransport(onGetText = { HttpText(404, "{}") })
        assertNull(client(transport).registrationDate("exemplo.com"))
    }

    @Test fun networkErrorGivesNull() = runBlocking {
        val transport = FakeTransport(onGetText = { throw IOException("offline") })
        assertNull(client(transport).registrationDate("exemplo.com"))
    }

    @Test fun ipHostIsNeverQueried() = runBlocking {
        val transport = FakeTransport(onGetText = { HttpText(200, sample) })
        assertNull(client(transport).registrationDate("192.168.0.1"))
        assertEquals(0, transport.fetched.size)
    }
}
