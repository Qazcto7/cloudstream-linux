package com.mihon.common.preference

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FilePreferenceStoreTest {

    private fun tempFile(): java.nio.file.Path =
        Files.createTempDirectory("cloudstream-prefs-test").resolve("settings.properties")

    @Test
    fun persistsPrimitivesAcrossInstances() {
        val file = tempFile()
        val store = FilePreferenceStore(file)
        store.getString("name", "default").set("CloudStream")
        store.getInt("count", 1).set(42)
        store.getLong("big", 0L).set(9_000_000_000L)
        store.getFloat("ratio", 0f).set(1.5f)
        store.getBoolean("flag", false).set(true)

        val reloaded = FilePreferenceStore(file)
        assertEquals("CloudStream", reloaded.getString("name", "default").get())
        assertEquals(42, reloaded.getInt("count", 1).get())
        assertEquals(9_000_000_000L, reloaded.getLong("big", 0L).get())
        assertEquals(1.5f, reloaded.getFloat("ratio", 0f).get())
        assertTrue(reloaded.getBoolean("flag", false).get())
        assertTrue(reloaded.getString("name", "default").isSet())
        assertEquals("CloudStream", reloaded.getAll()["name"])
    }

    @Test
    fun defaultsWhenMissingAndDeleteRemoves() {
        val store = FilePreferenceStore(tempFile())
        assertEquals("fallback", store.getString("missing", "fallback").get())
        assertFalse(store.getString("missing", "fallback").isSet())

        store.getString("key", "a").set("b")
        store.getString("key", "a").delete()
        assertFalse(store.getString("key", "a").isSet())
        assertEquals("a", store.getString("key", "a").get())
    }

    @Test
    fun stringSetsRoundTripIncludingEmptyStrings() {
        val file = tempFile()
        val store = FilePreferenceStore(file)
        store.getStringSet("tags", emptySet()).set(setOf("a", "b,c", "", "ünïcode"))

        val reloaded = FilePreferenceStore(file)
        assertEquals(
            setOf("a", "b,c", "", "ünïcode"),
            reloaded.getStringSet("tags", emptySet()).get()
        )
        assertEquals(emptySet(), reloaded.getStringSet("tags", emptySet()).apply { set(emptySet()) }.get())
    }

    @Test
    fun objectAndEnumConversionsRoundTrip() {
        val file = tempFile()
        val store = FilePreferenceStore(file)
        val serializer: (List<Int>) -> String = { it.joinToString("-") }
        val deserializer: (String) -> List<Int> = { it.split("-").map(String::toInt) }
        store.getObjectFromString("obj", listOf(1), serializer, deserializer)
            .set(listOf(3, 4))

        val reloaded = FilePreferenceStore(file)
        assertEquals(
            listOf(3, 4),
            reloaded.getObjectFromString("obj", listOf(1), serializer, deserializer).get()
        )

        val colors = reloaded.getEnum<TestColor>("color", TestColor.RED)
        assertEquals(TestColor.RED, colors.get())
        colors.set(TestColor.BLUE)
        assertEquals(TestColor.BLUE, FilePreferenceStore(file).getEnum("color", TestColor.RED).get())
    }

    @Test
    fun changesEmitsCurrentValueThenUpdates() = runBlocking {
        val store = FilePreferenceStore(tempFile())
        val pref = store.getInt("counter", 0)
        val emissions = async(Dispatchers.Default) {
            pref.changes().take(2).toList()
        }
        kotlinx.coroutines.delay(300)
        pref.set(7)
        assertEquals(listOf(0, 7), kotlinx.coroutines.withTimeout(5_000) { emissions.await() })
    }

    private enum class TestColor { RED, BLUE }
}
