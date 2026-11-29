package com.hackyourmates.app

import com.hackyourmates.app.data.AppDeepLink
import com.hackyourmates.app.data.AuthResponse
import com.hackyourmates.app.data.CallActionResponse
import com.hackyourmates.app.data.DeepLinkParser
import com.hackyourmates.app.data.ExerciseDetailResponse
import com.hackyourmates.app.data.FlagTapResponse
import com.hackyourmates.app.data.InterviewFinishResponse
import com.hackyourmates.app.data.JoinRequest
import com.hackyourmates.app.data.LearnResponse
import com.hackyourmates.app.data.LiveResultsResponse
import com.hackyourmates.app.data.PendingCallResponse
import com.hackyourmates.app.data.PracticeResponse
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        coerceInputValues = true
    }

    @Test
    fun joinRequestAndAuthResponseRoundTrip() {
        val join = JoinRequest(name = "Sam", email = "sam@uni.example", phone = "+49170123456")
        val encoded = json.encodeToString(join)
        assertTrue(encoded.contains("sam@uni.example"))

        val rawAuth = """
            {
              "token": "tok_abc123",
              "groupId": "grp_1",
              "groupName": "Uni crew",
              "ownerName": "Paul",
              "user": {
                "id": "acc_sam",
                "name": "Sam",
                "email": "sam@uni.example",
                "hasVoiceClone": false,
                "voiceCloneStatus": "none"
              }
            }
        """.trimIndent()
        val decoded = json.decodeFromString<AuthResponse>(rawAuth)
        assertEquals("tok_abc123", decoded.token)
        assertEquals("Uni crew", decoded.groupName)
        assertEquals("Sam", decoded.resolvedUser()?.name)
        assertFalse(decoded.resolvedUser()?.hasVoiceClone ?: true)
    }

    @Test
    fun interviewFinishDeserializesSnakeCaseContext() {
        val raw = """
            {
              "ok": true,
              "voiceCloneStatus": "cloning",
              "voiceId": "eleven_voice_99",
              "context": {
                "threat_context": "university data leak",
                "trusted_senders": ["university", "student office", "friends"],
                "recommended_scenario": "university-account-reverification",
                "recommended_channels": ["email", "voice_call"],
                "summary": "Sam wants to prepare friends for fake university emails."
              }
            }
        """.trimIndent()
        val parsed = json.decodeFromString<InterviewFinishResponse>(raw)
        assertEquals("university data leak", parsed.context.threatContext)
        assertEquals(3, parsed.context.trustedSenders.size)
        assertEquals("university-account-reverification", parsed.context.recommendedScenario)
        assertEquals("cloning", parsed.voiceCloneStatus)
    }

    @Test
    fun learnAndPracticeDtosDeserializeWithUnknownKeysIgnored() {
        val learnRaw = """
            {
              "xp": 25,
              "securedCount": 1,
              "totalCount": 2,
              "shieldPercent": 50,
              "extraFutureField": "ignored",
              "demoPath": [
                {
                  "slug": "mod-01-spot-phishing",
                  "code": "MOD 01",
                  "title": "Spot the phishing email",
                  "kind": "lesson",
                  "status": "secured",
                  "locked": false
                },
                {
                  "slug": "msn-02-hack-your-mates",
                  "code": "MSN 02",
                  "title": "Hack your mates",
                  "kind": "mission",
                  "status": "not_started",
                  "locked": false
                }
              ]
            }
        """.trimIndent()
        val learn = json.decodeFromString<LearnResponse>(learnRaw)
        assertEquals(50, learn.shieldPercent)
        assertEquals(2, learn.demoPath.size)
        assertEquals("MSN 02", learn.demoPath[1].code)

        val practiceRaw = """
            {
              "canReceiveExercises": true,
              "hasVoiceConsent": true,
              "hasVoiceClone": true,
              "activeGroup": {
                "id": "grp_1",
                "name": "Uni crew",
                "inviteCode": "UNICREW",
                "memberCount": 6,
                "receivingCount": 5
              },
              "attackLog": [
                {
                  "id": "msg_1",
                  "exerciseId": "ex_1",
                  "launcherName": "Sam",
                  "recipientName": "Paul",
                  "outcome": "clicked",
                  "outcomeLabel": "Took the bait",
                  "isLauncher": true
                }
              ]
            }
        """.trimIndent()
        val practice = json.decodeFromString<PracticeResponse>(practiceRaw)
        assertEquals("UNICREW", practice.activeGroup?.inviteCode)
        assertEquals("clicked", practice.attackLog.first().outcome)
    }

    @Test
    fun liveBitesPendingCallAndExerciseDebriefDtosDeserialize() {
        val liveRaw = """
            {
              "exerciseId": "ex_1",
              "fellCount": 2,
              "spottedCount": 1,
              "totalCount": 5,
              "allFinal": false,
              "recipients": [
                {"recipientId": "p1", "name": "Paul", "outcome": "clicked", "deliveryStatus": "sent", "callStatus": "answered"}
              ]
            }
        """.trimIndent()
        val live = json.decodeFromString<LiveResultsResponse>(liveRaw)
        assertEquals(2, live.effectiveHookedCount)
        assertEquals("took the bait", live.recipients.first().displayStatusText())
        assertEquals("answered", live.recipients.first().callStatus)

        val callRaw = """
            {
              "call": {
                "id": "call_1",
                "exerciseId": "ex_1",
                "callerName": "Sam",
                "callerInitial": "S",
                "script": "Hey Paul, did you get that email from the uni as well?",
                "audioUrl": "/api/calls/call_1/audio",
                "status": "pending"
              }
            }
        """.trimIndent()
        val call = json.decodeFromString<PendingCallResponse>(callRaw).call
        assertNotNull(call)
        assertEquals("Sam", call?.callerName)

        val exRaw = """
            {
              "token": "tok_paul",
              "launcherName": "Sam",
              "recipientName": "Paul",
              "channels": ["email", "call"],
              "channelsRaw": "email,call",
              "foundFlags": ["sender"],
              "email": {
                "fromName": "Northbridge University IT Services",
                "fromAddress": "it-support@northbridge-univ-verify.com",
                "subject": "Action required: re-verify your student account",
                "regions": [
                  {"id": "sender", "label": "From", "text": "it-support@northbridge-univ-verify.com", "kind": "sender", "isRedFlag": true}
                ]
              },
              "redFlags": [
                {"region": "sender", "text": "it-support@northbridge-univ-verify.com", "reason": "Look-alike domain"}
              ]
            }
        """.trimIndent()
        val detail = json.decodeFromString<ExerciseDetailResponse>(exRaw)
        assertEquals("Sam", detail.launcherName)
        assertTrue(detail.hasVoiceChannel())
        assertEquals(listOf("sender"), detail.resolvedFoundFlags)
        assertEquals("sender", detail.redFlags.first().region)

        val flagTap = json.decodeFromString<FlagTapResponse>(
            """{"ok":true,"region":"sender","isRedFlag":true,"reason":"Look-alike domain","foundFlags":["sender"],"foundCount":1,"totalFlags":3}""",
        )
        assertTrue(flagTap.isRedFlag)
        assertEquals(1, flagTap.foundCount)
    }

    @Test
    fun deepLinkParserSupportsCustomSchemeAndHttps() {
        assertEquals(
            AppDeepLink.Join("UNICREW"),
            DeepLinkParser.parse("hackyourmates://join/UNICREW"),
        )
        assertEquals(
            AppDeepLink.Exercise("tok_99"),
            DeepLinkParser.parse("hackyourmates://exercise/tok_99"),
        )
        assertEquals(
            AppDeepLink.Join("UNICREW"),
            DeepLinkParser.parse("https://hackyourmates.example/join/UNICREW"),
        )
        assertEquals(
            AppDeepLink.Exercise("tok_99"),
            DeepLinkParser.parse("https://hackyourmates.example/exercise/tok_99"),
        )
        assertNull(DeepLinkParser.parse("https://hackyourmates.example/unknown/123"))
        assertNull(DeepLinkParser.parse(null))
    }

    @Test
    fun realtimeCallPendingAndAnswerDtosDeserialize() {
        val pendingRaw = """
            {
              "call": {
                "id": "call_rt_1",
                "exerciseId": "ex_rt",
                "callerName": "Marius",
                "callerInitial": "M",
                "script": "Hey Jonas, quick check on that link.",
                "callType": "video",
                "deliveryMode": "realtime",
                "audioUrl": "/api/calls/call_rt_1/audio",
                "hasVideo": false,
                "videoUrl": null,
                "videoStatus": "realtime",
                "status": "pending"
              }
            }
        """.trimIndent()
        val pending = json.decodeFromString<PendingCallResponse>(pendingRaw).call
        assertNotNull(pending)
        assertEquals("video", pending?.callType)
        assertEquals("realtime", pending?.deliveryMode)
        assertEquals("realtime", pending?.videoStatus)

        val answerRaw = """
            {
              "ok": true,
              "id": "call_rt_1",
              "status": "answered",
              "call": {
                "id": "call_rt_1",
                "status": "answered",
                "callerName": "Marius",
                "script": "Hey Jonas, quick check on that link.",
                "hasAudio": true,
                "audioUrl": "/api/calls/call_rt_1/audio",
                "realtime": {
                  "provider": "anam",
                  "sessionToken": "tok_ephemeral_123",
                  "maxDurationSec": 45
                }
              }
            }
        """.trimIndent()
        val answered = json.decodeFromString<CallActionResponse>(answerRaw)
        assertEquals("anam", answered.call?.realtime?.provider)
        assertEquals("tok_ephemeral_123", answered.call?.realtime?.sessionToken)
        assertEquals(45, answered.call?.realtime?.maxDurationSec)

        val fallbackRaw = """
            {
              "ok": true,
              "id": "call_rt_1",
              "status": "answered",
              "call": {
                "id": "call_rt_1",
                "status": "answered",
                "hasAudio": true,
                "audioUrl": "/api/calls/call_rt_1/audio",
                "realtime": null
              }
            }
        """.trimIndent()
        val fallback = json.decodeFromString<CallActionResponse>(fallbackRaw)
        assertNull(fallback.call?.realtime)
    }
}
