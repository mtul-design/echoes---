package com.echoes.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.data.db.EchoesDatabase
import com.echoes.app.core.model.Segment
import com.echoes.app.core.model.Session
import com.echoes.app.core.model.SessionStatus
import com.echoes.app.core.model.SessionTake
import com.echoes.app.core.model.SortOrder
import com.echoes.app.core.model.Transcript
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class SessionRepositoryTest {
    private lateinit var database: EchoesDatabase
    private lateinit var repository: SessionRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, EchoesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = SessionRepository(database, database.sessionDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun createDraft_isObservableWithSegments() = runTest {
        repository.createDraft(session(), transcript(), segments("t1"))

        val list = repository.observeSessions("", SortOrder.NEWEST).first()
        assertEquals(1, list.size)
        assertEquals("Встреча по проекту", list.first().title)
        assertEquals("Привет мир", list.first().snippet)
        assertTrue(list.first().hasAudio)

        val detail = repository.observeSession("s1").first()
        assertNotNull(detail)
        assertEquals(SessionStatus.DRAFT, detail!!.status)
        assertEquals(2, detail.transcript!!.segments.size)
        assertEquals("Привет", detail.transcript!!.segments.first().text)
    }

    @Test
    fun saveFinal_incrementsRevisionAndKeepsDraft() = runTest {
        repository.createDraft(session(), transcript(), segments("t1"))

        repository.saveFinal(
            sessionId = "s1",
            finalTranscript = transcript(id = "t2", revision = 1, engine = "Whisper · локально")
                .copy(status = SessionStatus.FINAL),
            segments = segments("t2").map { it.copy(text = "${it.text}!") },
        )

        val dao = database.sessionDao()
        val latest = dao.getLatestTranscript("s1")
        assertNotNull("latest transcript", latest)
        assertEquals(2, latest!!.revision)
        assertEquals(2, dao.transcriptCount("s1"))

        val detail = repository.observeSession("s1").first { it?.transcript != null }!!
        assertEquals(SessionStatus.FINAL, detail.status)
        assertEquals(2, detail.revision)
        assertEquals(2, detail.transcript!!.revision)
        assertEquals("Whisper · локально", detail.engine)
        assertEquals("Привет! мир!", detail.text)
        assertEquals(2, repository.transcriptCount("s1"))
    }

    @Test
    fun search_matchesTitleAndText() = runTest {
        repository.createDraft(session(id = "s1", title = "Встреча", text = "обсудили запуск"), transcript(id = "t1"), segments("t1"))
        repository.createDraft(session(id = "s2", title = "Лекция", text = "архитектура приложения", createdAt = 2_000), transcript(id = "t2", sessionId = "s2"), segments("t2"))

        assertEquals(
            listOf("s1"),
            repository.observeSessions("запуск", SortOrder.NEWEST).first().map { it.id },
        )
        assertEquals(
            listOf("s2"),
            repository.observeSessions("Лекц", SortOrder.NEWEST).first().map { it.id },
        )
        assertEquals(
            listOf("s1", "s2"),
            repository.observeSessions("", SortOrder.OLDEST).first().map { it.id },
        )
    }

    @Test
    fun trash_restore_andPurgeExpired() = runTest {
        repository.createDraft(session(), transcript(), segments("t1"))

        repository.trash("s1", at = 1_000)
        assertTrue(repository.observeSessions("", SortOrder.NEWEST).first().isEmpty())

        repository.restore("s1")
        assertEquals(1, repository.observeSessions("", SortOrder.NEWEST).first().size)

        repository.trash("s1", at = 1_000)
        val day = 24L * 60 * 60 * 1000
        val audio = repository.purgeExpired(now = 1_000 + 15 * day, ttlMs = 14 * day)

        assertEquals(listOf("/tmp/s1.m4a"), audio)
        assertTrue(repository.observeSessions("", SortOrder.NEWEST).first().isEmpty())
        assertNull(repository.observeSession("s1").first())
    }

    @Test
    fun clearHistory_movesEverythingToTrash() = runTest {
        repository.createDraft(session(id = "s1"), transcript(id = "t1"), segments("t1"))
        repository.createDraft(
            session(id = "s2", createdAt = 2_000),
            transcript(id = "t2", sessionId = "s2"),
            segments("t2"),
        )

        repository.trashAll(at = 5_000)

        assertTrue(repository.observeSessions("", SortOrder.NEWEST).first().isEmpty())
        assertEquals(2, repository.observeTrash().first().size)
    }

    @Test
    fun purge_removesSessionPermanently() = runTest {
        repository.createDraft(session(), transcript(), segments("t1"))
        repository.trash("s1", at = 1_000)

        repository.purge("s1")

        assertTrue(repository.observeTrash().first().isEmpty())
        assertNull(repository.observeSession("s1").first())
    }

    @Test
    fun clearAudio_removesAudioPath() = runTest {
        repository.createDraft(session(), transcript(), segments("t1"))

        repository.clearAudio("s1")

        assertNull(repository.observeSession("s1").first()!!.audioPath)
    }

    @Test
    fun appendedTake_joinsTextsAndKeepsFirstAudio() = runTest {
        repository.createDraft(session(), transcript(), segments("t1"))
        repository.upsertTake(SessionTake("take1", "s1", 1, "/tmp/s1.m4a", 60_000, "Привет мир", 1_000))
        repository.upsertTake(SessionTake("take2", "s1", 2, "/tmp/s1-b.m4a", 0, "", 2_000))

        repository.saveTakeFinal(
            sessionId = "s1",
            takeId = "take2",
            takeText = "Вторая часть",
            takeDurationMs = 30_000,
            finalTranscript = transcript(id = "t2", revision = 2, engine = "GigaAM · локально")
                .copy(status = SessionStatus.FINAL),
            segments = segments("t2"),
        )

        val detail = repository.observeSession("s1").first { it?.takes?.size == 2 }!!
        assertEquals("Привет мир\n\nВторая часть", detail.text)
        assertEquals(90_000, detail.durationMs)
        assertEquals("/tmp/s1.m4a", detail.audioPath)
        assertEquals(2, detail.takes.size)
    }

    private fun session(
        id: String = "s1",
        title: String = "Встреча по проекту",
        text: String = "Привет мир",
        createdAt: Long = 1_000,
    ) = Session(
        id = id,
        title = title,
        createdAt = createdAt,
        durationMs = 60_000,
        audioPath = "/tmp/$id.m4a",
        status = SessionStatus.DRAFT,
        language = "ru",
        engine = "Черновик · локально",
        revision = 1,
        text = text,
    )

    private fun transcript(
        id: String = "t1",
        sessionId: String = "s1",
        revision: Int = 1,
        engine: String = "Черновик · локально",
    ) = Transcript(
        id = id,
        sessionId = sessionId,
        revision = revision,
        engineId = engine,
        modelId = "vosk-small-ru",
        language = "ru",
        createdAt = 1_000,
        status = SessionStatus.DRAFT,
    )

    private fun segments(transcriptId: String) = listOf(
        Segment("$transcriptId-g1", transcriptId, 0, 500, "Привет"),
        Segment("$transcriptId-g2", transcriptId, 500, 1_000, "мир"),
    )
}
