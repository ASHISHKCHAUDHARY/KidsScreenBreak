package com.ashish.eyebreaktv.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteInboxTest {
    @Test
    fun ignoresMessagesTaggedEyebreakTvOut() {
        val session = RemoteInboxSession()
        val ignored = session.consider(
            """{"id":"out1","time":1700000100,"event":"message","message":"Eye break started","tags":["eyebreak_tv_out"]}""",
        )
        assertNull(ignored)
        val outbound = session.consider(
            """{"id":"out2","event":"message","title":"Kid Reply","message":"I am hungry!","tags":["eyebreak_tv_out"]}""",
        )
        assertNull(outbound)
    }

    @Test
    fun acceptsNormalPhoneMessages() {
        val session = RemoteInboxSession()
        val accepted = session.consider(
            """{"id":"in1","time":1700000100,"event":"message","title":"Dinner","message":"Come eat now"}""",
        )
        assertEquals("in1", accepted?.id)
        assertEquals("Dinner", accepted?.title)
        assertEquals("Come eat now", accepted?.body)

        val untitled = session.consider(
            """{"id":"in2","event":"message","message":"Bedtime in 10 minutes"}""",
        )
        assertEquals(RemoteInbox.DEFAULT_TITLE, untitled?.title)
        assertEquals("Bedtime in 10 minutes", untitled?.body)

        assertNull(session.consider("""{"id":"k1","event":"keepalive"}"""))
        assertNull(session.consider("""{"id":"blank","event":"message","message":"   "}"""))
        val taggedInBody = session.consider(
            """{"id":"in3","event":"message","message":"Do not treat eyebreak_tv_out in the body as a tag"}""",
        )
        assertEquals("in3", taggedInBody?.id)
    }

    @Test
    fun deduplicatesMessageIdsAcrossReconnects() {
        val session = RemoteInboxSession(seenIds = listOf("old1"))
        assertNull(
            session.consider("""{"id":"old1","event":"message","message":"Already shown"}"""),
        )
        val first = session.consider("""{"id":"new1","event":"message","message":"Hello"}""")
        assertEquals("new1", first?.id)
        assertNull(
            session.consider("""{"id":"new1","event":"message","message":"Hello"}"""),
        )
        assertTrue(session.seenIds().contains("old1"))
        assertTrue(session.seenIds().contains("new1"))
        assertEquals("new1", session.lastSeenId())
    }

    @Test
    fun queuesMessagesFifoUntilOk() {
        val queue = RemoteMessageQueue()
        val first = RemoteTvMessage("a", "One", "First", 1L)
        val second = RemoteTvMessage("b", "Two", "Second", 2L)
        val third = RemoteTvMessage("c", "Three", "Third", 3L)

        assertEquals(first, queue.offer(first))
        assertNull(queue.offer(second))
        assertNull(queue.offer(third))
        assertEquals(first, queue.current)

        assertEquals(second, queue.acknowledge())
        assertEquals(second, queue.current)
        assertEquals(third, queue.acknowledge())
        assertEquals(third, queue.current)
        assertNull(queue.acknowledge())
        assertNull(queue.current)
    }

    @Test
    fun freshSinceNowDropsMessagesOlderThanListenerStart() {
        val startedAt = 1_700_000_100_000L
        val session = RemoteInboxSession(freshConnectStartedAtMs = startedAt)
        assertNull(
            session.consider(
                """{"id":"old","time":1700000000,"event":"message","message":"Too old"}""",
            ),
        )
        val fresh = session.consider(
            """{"id":"fresh","time":1700000100,"event":"message","message":"Just sent"}""",
        )
        assertEquals("fresh", fresh?.id)
    }

    @Test
    fun outboundTagIsEyebreakTvOut() {
        assertEquals("eyebreak_tv_out", NtfyAlerts.OUT_TAG)
    }

    @Test
    fun subscribeUrlOmitsSinceOnFirstConnectAndUsesLastSeenIdOnReconnect() {
        val first = NtfyAlerts.subscribeUrl("eyebreak-tv-1")
        assertEquals("https://ntfy.sh/eyebreak-tv-1/json", first)
        assertTrue(!first.contains("since="))
        assertEquals(
            "https://ntfy.sh/eyebreak-tv-1/json?since=wZEFn7w5PZsp",
            NtfyAlerts.subscribeUrl("eyebreak-tv-1", "wZEFn7w5PZsp"),
        )
    }
}
