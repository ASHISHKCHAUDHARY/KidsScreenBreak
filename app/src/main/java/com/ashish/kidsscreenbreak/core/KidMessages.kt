package com.ashish.kidsscreenbreak.core

object KidMessages {
    const val EMERGENCY = "Emergency!"
    const val TITLE = "Kid Reply"
    const val URGENT_TITLE = "URGENT: Kid Reply"
    const val PRIORITY_HIGH = "4"
    const val PRIORITY_URGENT = "5"
    const val TAG = RemoteInbox.OUT_TAG
    const val COOLDOWN_MS = 3_000L
    const val SENT = "Sent to Parents!"
    const val NOT_SETUP = "Phone Alerts are not set up in Settings yet"
    const val BLANK = "Type a message first"
    const val NO_VOICE = "Voice input not available — please type your message"

    val PRESETS = listOf(
        "What time are you coming home?",
        "Call me, please!",
        "I need help!",
        "I am hungry!",
        EMERGENCY,
    )

    fun clean(body: String): String = body.trim()

    fun isBlank(body: String): Boolean = clean(body).isEmpty()

    fun isUrgent(body: String): Boolean = clean(body) == EMERGENCY

    fun titleFor(body: String): String = if (isUrgent(body)) URGENT_TITLE else TITLE

    fun priorityFor(body: String): String = if (isUrgent(body)) PRIORITY_URGENT else PRIORITY_HIGH
}
