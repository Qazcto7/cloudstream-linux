package com.lagradost.cloudstream4.desktop

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Html
import android.text.TextUtils
import android.util.Base64
import com.lagradost.cloudstream3.network.rewriteLegacyDomainListUrl
import com.lagradost.cloudstream3.plugins.Plugin
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopCompatTest {

    @Test
    fun base64MatchesJavaUtil() {
        val input = "CloudStream Linux desktop test!".toByteArray()
        val expected = java.util.Base64.getEncoder().encodeToString(input)
        assertEquals(expected, Base64.encodeToString(input, Base64.NO_WRAP))
        assertContentEquals(input, Base64.decode(expected, Base64.NO_WRAP))

        val urlFlags = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        val urlExpected = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(input)
        assertEquals(urlExpected, Base64.encodeToString(input, urlFlags))
        assertContentEquals(input, Base64.decode(urlExpected, urlFlags))
    }

    @Test
    fun uriParsesComponentsAndQueryParameters() {
        val uri = Uri.parse("https://example.com/watch/abc?title=Hello%20World&x=1&x=2")
        assertEquals("https", uri.getScheme())
        assertEquals("example.com", uri.getHost())
        assertEquals("/watch/abc", uri.getPath())
        assertEquals("abc", uri.getLastPathSegment())
        assertEquals("Hello World", uri.getQueryParameter("title"))
        assertEquals(listOf("1", "2"), uri.getQueryParameters("x"))
        assertNull(uri.getQueryParameter("missing"))
        assertEquals(listOf("watch", "abc"), uri.getPathSegments())
        assertEquals(
            "https://example.com/watch/abc?title=Hello%20World&x=1&x=2",
            uri.toString(),
        )
    }

    @Test
    fun htmlStripsTagsAndDecodesEntities() {
        val text = Html.fromHtml("<p>Hello &amp; <b>world</b><br>&#65;&#x42;</p>").toString()
        assertEquals("Hello & world\nAB\n", text)
    }

    @Test
    fun textUtilsBasics() {
        assertTrue(TextUtils.isEmpty(null))
        assertTrue(TextUtils.isEmpty(""))
        assertFalse(TextUtils.isEmpty("x"))
        assertEquals("a, b", TextUtils.join(", ", listOf("a", "b")))
    }

    @Test
    fun handlerPostsToEdt() {
        val latch = CountDownLatch(1)
        val result = Handler(Looper.getMainLooper()).post { latch.countDown() }
        assertTrue(result)
        assertTrue(latch.await(3, TimeUnit.SECONDS))
    }

    @Test
    fun pluginStubDispatchesLoad() {
        val temp = java.nio.file.Files.createTempDirectory("cs-ctx-test").toFile()
        val context = object : Context() {
            override val filesDir = temp
        }
        assertEquals(temp, context.filesDir)

        val plugin = TestPlugin()
        plugin.load(context)
        assertTrue(plugin.loaded)
        assertNull(plugin.resources)
    }

    @Test
    fun normalizesRepositoryUrls() {
        assertEquals(
            "https://example.com/repo.json",
            normalizeRepositoryUrl("https://example.com/repo.json"),
        )
        assertEquals(
            "https://example.com/repo.json",
            normalizeRepositoryUrl("cloudstreamrepo://https://example.com/repo.json"),
        )
        assertEquals(
            "https://example.com/repo.json",
            normalizeRepositoryUrl("https://cs.repo/?https://example.com/repo.json"),
        )
        assertEquals(
            "https://example.com/repo.json",
            normalizeRepositoryUrl("example.com/repo.json"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/aytzey/cs-kraptor/HEAD/repo.json",
            normalizeRepositoryUrl("https://github.com/aytzey/cs-kraptor"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/owner/repo/main/path/repo.json",
            normalizeRepositoryUrl("https://github.com/owner/repo/blob/main/path/repo.json"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/owner/repo/dev/repo.json",
            normalizeRepositoryUrl("https://github.com/owner/repo/tree/dev"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/Qazcto7/cs-kraptor/refs/heads/master/repo.json",
            normalizeRepositoryUrl(
                "https://raw.githubusercontent.com/Kraptor123/cs-kraptor/refs/heads/master/repo.json"
            ),
        )
        assertEquals(
            "https://raw.githubusercontent.com/Qazcto7/cs-kraptor/refs/heads/master/repo.json",
            normalizeRepositoryUrl("cloudstreamrepo://raw.githubusercontent.com/Kraptor123/cs-kraptor/master/repo.json"),
        )
        assertNull(normalizeRepositoryUrl("   "))
        assertNull(normalizeRepositoryUrl("ftp://example.com/repo.json"))
    }

    @Test
    fun prebuiltRepositoriesIncludeKraptorRepo() {
        assertTrue(
            JvmRepositoryManager.PREBUILT_REPOSITORIES.any {
                it.url == "https://raw.githubusercontent.com/Qazcto7/cs-kraptor/refs/heads/master/repo.json"
            }
        )
    }

    @Test
    fun rewritesLegacyDomainListToMaintainedRepo() {
        val expected = "https://raw.githubusercontent.com/Qazcto7/cs-kraptor/refs/heads/master/doms/eklenti_domainleri.txt"
        assertEquals(
            expected,
            rewriteLegacyDomainListUrl(
                okhttp3.HttpUrl.Builder().scheme("https").host("raw.githubusercontent.com")
                    .addPathSegments("Kraptor123/domainListesi/refs/heads/main/eklenti_domainleri.txt")
                    .build()
            ).toString(),
        )
        assertEquals(
            expected,
            rewriteLegacyDomainListUrl(
                okhttp3.HttpUrl.Builder().scheme("https").host("raw.githubusercontent.com")
                    .addPathSegments("aytzey/cs-kraptor/refs/heads/master/doms/eklenti_domainleri.txt")
                    .build()
            ).toString(),
        )
        assertNull(
            rewriteLegacyDomainListUrl(
                okhttp3.HttpUrl.Builder().scheme("https").host("raw.githubusercontent.com")
                    .addPathSegments("Qazcto7/cloudstream-repo/main/repo.json")
                    .build()
            )
        )
    }

    @Test
    fun persistentSharedPreferencesSurvivesReload() {
        val file = java.nio.file.Files.createTempFile("cs-prefs-", ".properties").toFile()
        file.delete()
        val first = android.content.PersistentSharedPreferences(file)
        assertTrue(
            first.edit()
                .putString("text", "Türkçe içerik")
                .putStringSet("set", setOf("a", "b"))
                .putInt("int", 42)
                .putLong("long", 1234567890123L)
                .putFloat("float", 1.5f)
                .putBoolean("bool", true)
                .commit()
        )
        val second = android.content.PersistentSharedPreferences(file)
        assertEquals("Türkçe içerik", second.getString("text", null))
        assertEquals(setOf("a", "b"), second.getStringSet("set", null))
        assertEquals(42, second.getInt("int", 0))
        assertEquals(1234567890123L, second.getLong("long", 0L))
        assertEquals(1.5f, second.getFloat("float", 0f))
        assertTrue(second.getBoolean("bool", false))
        second.edit().remove("text").putString("added", "yes").apply()
        val third = android.content.PersistentSharedPreferences(file)
        assertNull(third.getString("text", null))
        assertEquals("yes", third.getString("added", null))
        file.delete()
    }

    @Test
    fun desktopLocalizationSupportsTurkishAndEnglish() {
        val tr = desktopStrings(DesktopLanguage.Turkish)
        val en = desktopStrings(DesktopLanguage.English)
        assertEquals(DesktopLanguage.Turkish, desktopLanguageFromCode(""))
        assertEquals(DesktopLanguage.Turkish, desktopLanguageFromCode("tr"))
        assertEquals(DesktopLanguage.English, desktopLanguageFromCode("en"))
        assertEquals(DesktopLanguage.English, desktopLanguageFromCode("en-US"))
        assertEquals("Ana Sayfa", tr.home)
        assertEquals("Home", en.home)
        assertEquals("\"x\" için 1 sonuç", tr.resultsFor("x", 1))
        assertEquals("1 result for \"x\"", en.resultsFor("x", 1))
        assertEquals("2 results for \"x\"", en.resultsFor("x", 2))
        assertEquals("2 eklenti", tr.pluginCount(2))
        assertEquals("1 plugin", en.pluginCount(1))
        assertEquals("2 plugins", en.pluginCount(2))
        assertEquals("Fullscreen", en.fullscreen)
        assertEquals("Tam ekran", tr.fullscreen)
    }

    @Test
    fun formatsPlaybackTime() {
        assertEquals("00:00", formatPlaybackTime(0.0))
        assertEquals("01:05", formatPlaybackTime(65.7))
        assertEquals("1:01:01", formatPlaybackTime(3661.0))
        assertEquals("00:00", formatPlaybackTime(-5.0))
    }

    private class TestPlugin : Plugin() {
        var loaded = false
        override fun load() {
            loaded = true
        }
    }
}
