package com.smart.htu.repo

import com.smart.htu.api.module.FeedbackEntity
import com.smart.htu.api.module.VersionEntity
import com.smart.htu.api.network.AppService
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.UnknownHostException

class AppNetworkRepoTest {
    private val apk = "https://github.com/JiaLiFuNia/SmartHNU/releases/download/v3.2.0/SmartHNU-v3.2.0.202607072.-release.apk"
    private val release = """
        {"name":"v3.2.0_202607072","tag_name":"v3.2.0","body":"更新说明",
         "assets":[{"browser_download_url":"$apk"}]}
    """.trimIndent()

    private fun repository(reply: (Request) -> String): AppNetworkRepo {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK")
                .body(reply(request).toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val service = Retrofit.Builder().baseUrl("https://app.invalid/api/")
            .client(client).addConverterFactory(GsonConverterFactory.create())
            .build().create(AppService::class.java)
        return AppNetworkRepo(service)
    }

    @Test
    fun workingServerKeepsModuleMetadataAndDoesNotCallGitHub() = runBlocking {
        val requests = mutableListOf<String>()
        val repo = repository {
            requests.add(it.url.toString())
            """{"code":200,"message":"ok","data":{"versionCode":12},"captchaModelVersion":{"versionCode":7}}"""
        }
        val result = repo.updateService(VersionEntity(12)).getOrThrow()
        assertEquals(7, result.captchaModelVersion.versionCode)
        assertEquals(listOf("https://app.invalid/api/latest"), requests)
    }

    @Test
    fun dnsFailureUsesOnlyPublicReleaseMetadata() = runBlocking {
        val requests = mutableListOf<Request>()
        val repo = repository {
            requests.add(it)
            if (it.url.host == "app.invalid") throw UnknownHostException("app.invalid")
            release
        }
        val result = repo.updateService(VersionEntity(202511202)).getOrThrow().data
        assertEquals(2, requests.size)
        val fallback = requests.last()
        assertEquals("GET", fallback.method)
        assertEquals("https://api.github.com/repos/JiaLiFuNia/SmartHNU/releases/latest", fallback.url.toString())
        assertNull(fallback.body)
        assertTrue(result.isNeedUpdate)
        assertEquals(202607072, result.versionCode)
        assertEquals(apk, result.update?.downloadUrl)
    }

    @Test
    fun sameOrOlderReleaseDoesNotOfferAnUpdate() = runBlocking {
        val repo = repository {
            if (it.url.host == "app.invalid") throw UnknownHostException()
            release
        }
        for (code in listOf(202607072, 202607073)) {
            val result = repo.updateService(VersionEntity(code)).getOrThrow().data
            assertFalse(result.isNeedUpdate)
            assertNull(result.update)
        }
    }

    @Test
    fun invalidReleaseOrUnexpectedApkHostIsNotReportedAsUpToDate() = runBlocking {
        for (bad in listOf("{}", release.replace("github.com", "example.org"), release.replace("_202607072", ""))) {
            val repo = repository {
                if (it.url.host == "app.invalid") throw UnknownHostException()
                bad
            }
            assertTrue(repo.updateService(VersionEntity(1)).isFailure)
        }
    }

    @Test
    fun offlineErrorsHideHostAndPrivateRequestsNeverFallBack() = runBlocking {
        val hosts = mutableListOf<String>()
        val repo = repository {
            hosts.add(it.url.host)
            throw UnknownHostException("Unable to resolve host app.invalid")
        }
        val feedback = FeedbackEntity("type", "module", "message", "", "13", "", "", 1)
        val results = listOf(
            repo.updateService(VersionEntity(1)),
            repo.shareCourseService("[]"),
            repo.importSharedCourseService("1234"),
            repo.feedbackService(feedback)
        )
        for (result in results) {
            val error = requireNotNull(result.exceptionOrNull())
            assertTrue(error.cause is UnknownHostException)
            assertFalse(error.message.orEmpty().contains("app.invalid"))
        }
        assertEquals(listOf("app.invalid", "api.github.com", "app.invalid", "app.invalid", "app.invalid"), hosts)
    }
}
