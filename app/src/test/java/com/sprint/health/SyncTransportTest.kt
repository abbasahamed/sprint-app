package com.sprint.health

import com.sprint.health.data.auth.SupabaseConfig
import com.sprint.health.data.sync.RealSupabaseSyncService
import java.net.ServerSocket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder

class SyncTransportTest {
    private fun server(block: (String,String) -> Pair<Int,String>, test: (RealSupabaseSyncService) -> Unit) {
        val http=ServerSocket().apply { bind(InetSocketAddress("127.0.0.1",0)) }
        val failure=AtomicReference<Throwable?>()
        val worker=thread(isDaemon=true) {
            try {
                while(!http.isClosed) {
                    http.accept().use { socket ->
                        val input=socket.getInputStream().buffered()
                        fun line(): String {
                            val bytes=java.io.ByteArrayOutputStream()
                            while(true) { val byte=input.read(); if(byte<0 || byte==10) break; if(byte!=13) bytes.write(byte) }
                            return bytes.toString("UTF-8")
                        }
                        val request=line()
                        var length=0
                        while(true) {
                            val header=line(); if(header.isEmpty()) break
                            if(header.startsWith("Content-Length:",true)) length=header.substringAfter(':').trim().toInt()
                        }
                        val data=ByteArray(length)
                        var offset=0
                        while(offset<length) { val read=input.read(data,offset,length-offset); check(read>0); offset+=read }
                        val (code,body)=block(URLDecoder.decode(request.split(' ')[1],"UTF-8"),String(data,Charsets.UTF_8))
                        val bytes=if(code==204) byteArrayOf() else body.toByteArray()
                        val redirect = if (code == 302) "Location: /redirected\r\n" else ""
                        val header="HTTP/1.1 $code Test\r\n${redirect}Content-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().apply { write(header.toByteArray()); write(bytes); flush() }
                    }
                }
            } catch(error: SocketException) { if(!http.isClosed) failure.set(error) }
              catch(error: Throwable) { failure.set(error) }
        }
        try { test(RealSupabaseSyncService(SupabaseConfig("http://127.0.0.1:${http.localPort}","public-test-client"))) }
        finally { http.close(); worker.join(2000); failure.get()?.let { throw AssertionError("Test HTTP fixture failed",it) } }
    }
    @Test fun interruptedPageReturnsNoPartialBatchAndRetryReplays() {
        var interrupted=false
        server({ path,_ -> when {
            path.contains("id=gt.b") -> 200 to "[]"
            path.contains("id=gt.a") && !interrupted -> { interrupted=true; 503 to "{}" }
            path.contains("id=gt.a") -> 200 to "[{\"id\":\"b\",\"updated_at\":\"2030-01-01T00:00:00Z\"}]"
            else -> 200 to "[{\"id\":\"a\",\"updated_at\":\"2030-01-01T00:00:00Z\"}]"
        } }) { service -> runBlocking {
            assertTrue(service.pullRecords("user_step_goals","owner",null,"test-token").isFailure)
            val result=service.pullRecords("user_step_goals","owner","2099-01-01T00:00:00Z","test-token").getOrThrow()
            assertEquals(2,result.length()); assertEquals("b",result.getJSONObject(1).getString("id"))
        } }
    }
    @Test fun repeatedPageCannotLoopOrReturnTruncatedSuccess() {
        server({ _,_ -> 200 to "[{\"id\":\"a\"}]" }) { service -> runBlocking {
            assertTrue(service.pullRecords("user_step_goals","owner",null,"test-token").isFailure)
        } }
    }
    @Test fun sparseDeleteUsesRpcAndNullableBatchFieldsAreExplicit() {
        val requests=mutableListOf<Pair<String,String>>()
        // RPC deletes answer 204; a return=representation upsert answers with its rows (R4.1/B1).
        server({ path,body -> requests+=path to body; if (path.contains("rpc/")) 204 to "" else 201 to body }) { service -> runBlocking {
            service.upsertRecords("user_body_weight_entries",listOf(
                JSONObject().put("id","deleted").put("deleted_at","2030-01-01T00:00:00Z"),
                JSONObject().put("id","a").put("note","Synthetic"),JSONObject().put("id","b")
            ),"test-token").getOrThrow()
        } }
        assertTrue(requests[0].first.endsWith("rpc/delete_sync_record"))
        assertEquals("deleted",JSONObject(requests[0].second).getString("p_id"))
        val batch=JSONArray(requests[1].second)
        assertTrue(batch.getJSONObject(1).has("note")); assertTrue(batch.getJSONObject(1).isNull("note"))
    }
    @Test fun cancellationBetweenPagesStartsNoAdditionalRequest() {
        val entered=java.util.concurrent.CountDownLatch(1)
        val release=java.util.concurrent.CountDownLatch(1)
        val requests=java.util.concurrent.atomic.AtomicInteger()
        server({ _,_ ->
            if(requests.incrementAndGet()==1) {
                entered.countDown(); check(release.await(10,java.util.concurrent.TimeUnit.SECONDS))
                200 to "[{\"id\":\"a\"}]"
            } else 200 to "[]"
        }) { service -> runBlocking {
            val job=kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                service.pullRecords("user_step_goals","owner",null,"test-token")
            }
            assertTrue(entered.await(10,java.util.concurrent.TimeUnit.SECONDS))
            job.cancel(); release.countDown(); job.join()
            assertEquals(1,requests.get())
        } }
    }


    @Test fun consentRevokedAfterFirstPageOrDeleteStopsFollowingHttpRequests() {
        val allowed = java.util.concurrent.atomic.AtomicBoolean(true)
        val paths = java.util.concurrent.ConcurrentLinkedQueue<String>()
        server({ path, _ ->
            paths.add(path)
            allowed.set(false)
            if (path.contains("/rpc/")) 204 to "" else 200 to "[{\"id\":\"a\"}]"
        }) { service -> runBlocking {
            val authorization = com.sprint.health.data.sync.SyncRequestAuthorization { check(allowed.get()) }
            kotlinx.coroutines.withContext(authorization) {
                assertTrue(service.pullRecords("user_step_goals", "owner", null, "synthetic").isFailure)
            }
            assertEquals(1, paths.size)
            allowed.set(true)
            kotlinx.coroutines.withContext(authorization) {
                val deletion = JSONObject().put("id", "deleted").put("deleted_at", "2030-01-01T00:00:00Z")
                val result = service.upsertRecords("user_step_goals",
                    listOf(deletion, JSONObject().put("id", "live")), "synthetic")
                assertTrue(result.isFailure)
            }
            assertEquals(2, paths.size)
            assertTrue(paths.last().endsWith("rpc/delete_sync_record"))
        } }
    }

    @Test fun backendRedirectDoesNotDispatchAnotherRequest() {
        val requests = java.util.concurrent.atomic.AtomicInteger()
        server({ path, _ ->
            requests.incrementAndGet()
            if (path == "/redirected") 200 to "[]" else 302 to "{}"
        }) { service -> runBlocking {
            assertTrue(service.pullRecords("user_step_goals", "owner", null, "test-token").isFailure)
            assertEquals(1, requests.get())
        } }
    }
}
