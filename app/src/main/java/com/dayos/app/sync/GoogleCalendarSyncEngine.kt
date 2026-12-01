package com.dayos.app.sync

import com.dayos.app.data.local.dao.CalendarDao
import com.dayos.app.data.local.entity.CalendarEventEntity
import com.dayos.app.data.local.entity.SyncStateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

@Serializable
private data class GCalListResponse(
    val items: List<GCalEventDto> = emptyList(),
    val nextSyncToken: String? = null
)

@Serializable
private data class GCalEventDto(
    val id: String? = null,
    val status: String? = null,
    val etag: String? = null,
    val summary: String? = null,
    val description: String? = null,
    val start: GCalDateTimeDto? = null,
    val end: GCalDateTimeDto? = null,
    val extendedProperties: GCalExtendedPropsDto? = null
)

@Serializable
private data class GCalDateTimeDto(
    val dateTime: String? = null,
    val date: String? = null,
    val timeZone: String? = null
)

@Serializable
private data class GCalExtendedPropsDto(
    val private: Map<String, String> = emptyMap()
)

data class CalendarSyncResult(
    val pulledCount: Int,
    val pushedCount: Int,
    val error: String? = null
)

/**
 * Real Google Calendar v3 two-way synchronization engine.
 * - Uses syncToken incremental pull (with HTTP 410 full-resync fallback).
 * - Tags DAYOS-owned events with extendedProperties.private["dayos_managed"] = "true".
 * - Never deletes or modifies non-DAYOS external user events.
 */
class GoogleCalendarSyncEngine(
    private val oauthManager: GoogleOAuthManager,
    private val calendarDao: CalendarDao,
    private val httpClient: OkHttpClient = OkHttpClient()
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun syncNow(calendarId: String = "primary"): CalendarSyncResult = withContext(Dispatchers.IO) {
        val token = oauthManager.getValidAccessToken()
            ?: return@withContext CalendarSyncResult(0, 0, "Not signed in to Google Calendar")

        var pushed = 0
        var pulled = 0

        try {
            // 1. Push offline local queue (only DAYOS-managed or explicitly created events)
            val pending = calendarDao.getPendingSyncEvents()
            for (event in pending) {
                when (event.syncStatus) {
                    "PENDING_CREATE" -> {
                        val createdId = pushCreateEvent(token, calendarId, event)
                        if (createdId != null) {
                            calendarDao.upsert(event.copy(googleEventId = createdId, syncStatus = "SYNCED"))
                            pushed++
                        }
                    }
                    "PENDING_UPDATE" -> {
                        if (event.isDayosManaged && event.googleEventId != null) {
                            val ok = pushUpdateEvent(token, calendarId, event)
                            if (ok) {
                                calendarDao.upsert(event.copy(syncStatus = "SYNCED"))
                                pushed++
                            }
                        }
                    }
                    "PENDING_DELETE" -> {
                        if (event.isDayosManaged && event.googleEventId != null) {
                            pushDeleteEvent(token, calendarId, event.googleEventId)
                            calendarDao.deleteById(event.id)
                            pushed++
                        }
                    }
                }
            }

            // 2. Pull incremental changes using syncToken
            val state = calendarDao.getSyncState(calendarId) ?: SyncStateEntity(calendarId = calendarId)
            val pullRes = pullEvents(token, calendarId, state.syncToken)
            pulled = pullRes.first
            val nextToken = pullRes.second

            calendarDao.upsertSyncState(
                state.copy(
                    syncToken = nextToken ?: state.syncToken,
                    lastSyncedAtEpochMs = System.currentTimeMillis(),
                    lastError = null
                )
            )

            CalendarSyncResult(pulledCount = pulled, pushedCount = pushed)
        } catch (e: Exception) {
            val state = calendarDao.getSyncState(calendarId) ?: SyncStateEntity(calendarId = calendarId)
            calendarDao.upsertSyncState(state.copy(lastError = e.message))
            CalendarSyncResult(pulled, pushed, e.message ?: "Sync failed")
        }
    }

    private suspend fun pullEvents(
        token: String,
        calendarId: String,
        syncToken: String?
    ): Pair<Int, String?> {
        val baseUrl = "https://www.googleapis.com/calendar/v3/calendars/$calendarId/events"
        val url = if (!syncToken.isNullOrBlank()) {
            "$baseUrl?syncToken=$syncToken&singleEvents=true"
        } else {
            val timeMin = ZonedDateTime.now().minusDays(2).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
            val timeMax = ZonedDateTime.now().plusDays(14).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
            "$baseUrl?singleEvents=true&timeMin=$timeMin&timeMax=$timeMax"
        }

        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 410 && syncToken != null) {
                // Sync token expired -> perform clean full sync
                return pullEvents(token, calendarId, null)
            }
            if (!resp.isSuccessful) {
                error("Google Calendar pull failed (${resp.code})")
            }
            val payload = json.decodeFromString<GCalListResponse>(resp.body?.string().orEmpty())
            var count = 0
            for (dto in payload.items) {
                val gId = dto.id ?: continue
                val existing = calendarDao.getByGoogleEventId(gId)

                if (dto.status == "cancelled") {
                    if (existing != null) calendarDao.deleteById(existing.id)
                    continue
                }

                val startStr = dto.start?.dateTime ?: continue
                val endStr = dto.end?.dateTime ?: continue
                val startZdt = runCatching { OffsetDateTime.parse(startStr).atZoneSameInstant(ZoneId.systemDefault()) }.getOrNull()
                    ?: continue
                val endZdt = runCatching { OffsetDateTime.parse(endStr).atZoneSameInstant(ZoneId.systemDefault()) }.getOrNull()
                    ?: continue

                val isManaged = dto.extendedProperties?.private?.get("dayos_managed") == "true"
                val entity = CalendarEventEntity(
                    id = existing?.id ?: "gcal_$gId",
                    googleEventId = gId,
                    calendarId = calendarId,
                    title = dto.summary ?: "(No title)",
                    description = dto.description.orEmpty(),
                    dateIso = startZdt.toLocalDate().toString(),
                    startMinute = startZdt.hour * 60 + startZdt.minute,
                    endMinute = maxOf(startZdt.hour * 60 + startZdt.minute + 15, endZdt.hour * 60 + endZdt.minute),
                    timeZoneId = ZoneId.systemDefault().id,
                    isDayosManaged = isManaged,
                    isFixedCommitment = !isManaged,
                    etag = dto.etag,
                    syncStatus = "SYNCED"
                )
                calendarDao.upsert(entity)
                count++
            }
            return count to payload.nextSyncToken
        }
    }

    private fun pushCreateEvent(token: String, calendarId: String, event: CalendarEventEntity): String? {
        val dto = toGoogleDto(event)
        val req = Request.Builder()
            .url("https://www.googleapis.com/calendar/v3/calendars/$calendarId/events")
            .header("Authorization", "Bearer $token")
            .post(json.encodeToString(dto).toRequestBody(jsonMedia))
            .build()

        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null
            else json.decodeFromString<GCalEventDto>(resp.body?.string().orEmpty()).id
        }
    }

    private fun pushUpdateEvent(token: String, calendarId: String, event: CalendarEventEntity): Boolean {
        val gId = event.googleEventId ?: return false
        val dto = toGoogleDto(event)
        val req = Request.Builder()
            .url("https://www.googleapis.com/calendar/v3/calendars/$calendarId/events/$gId")
            .header("Authorization", "Bearer $token")
            .patch(json.encodeToString(dto).toRequestBody(jsonMedia))
            .build()

        return httpClient.newCall(req).execute().use { it.isSuccessful }
    }

    private fun pushDeleteEvent(token: String, calendarId: String, googleEventId: String) {
        val req = Request.Builder()
            .url("https://www.googleapis.com/calendar/v3/calendars/$calendarId/events/$googleEventId")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        httpClient.newCall(req).execute().close()
    }

    private fun toGoogleDto(event: CalendarEventEntity): GCalEventDto {
        val zone = runCatching { ZoneId.of(event.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
        val date = LocalDate.parse(event.dateIso)
        val start = ZonedDateTime.of(date, LocalTime.of(event.startMinute / 60, event.startMinute % 60), zone)
        val endMin = event.endMinute.coerceAtMost(1439)
        val end = ZonedDateTime.of(date, LocalTime.of(endMin / 60, endMin % 60), zone)

        return GCalEventDto(
            summary = event.title,
            description = event.description,
            start = GCalDateTimeDto(dateTime = start.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME), timeZone = zone.id),
            end = GCalDateTimeDto(dateTime = end.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME), timeZone = zone.id),
            extendedProperties = GCalExtendedPropsDto(
                private = mapOf(
                    "dayos_managed" to event.isDayosManaged.toString(),
                    "dayos_local_id" to event.id
                )
            )
        )
    }
}
