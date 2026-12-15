package io.github.cheryvehiclesdk
import org.junit.Test
import org.junit.Assert.*
import org.json.JSONObject
import org.json.JSONArray
import java.io.File

/** QQ3 客户端（仅 NTSP 链路）的核心行为测试。 */
class ClientTest {
    private val vin="LAAAAAAAAAAAAAAAA"
    private class Fake(val replies: MutableList<HTTPResponse>): HTTPTransport {
        val paths=mutableListOf<String>(); val bodies=mutableListOf<String?>(); val requestHeaders=mutableListOf<Map<String,String>>()
        override fun request(method: String,url: String,headers: Map<String,String>,body: String?,timeoutMillis: Int): HTTPResponse { requestHeaders.add(headers.toMap()); paths.add(URLPath(url)); bodies.add(body); if(replies.isEmpty()) throw CheryException("transport"); return replies.removeAt(0) }
        private fun URLPath(url: String)=java.net.URL(url).path
    }
    private fun session(): Session = Session("00000000000",app=JSONObject().put("accessToken","test-app"),sdk=JSONObject().put("sdk_token","test-sdk").put("userId","test-user"))
    private fun client(f: Fake): CheryClient { val c=CheryClient(Config.fromJson(File("src/main/assets/protocol_defaults.json").readText()),f); c.importSession(session()); return c }
    @Test fun journalBeforeControlAndStorageFailureStopsSend() {
        val f=Fake(mutableListOf(HTTPResponse(200,"""{"code":"A00079"}""")))
        var saved: CommandTicket?=null
        val c=CheryClient(Config.fromJson(File("src/main/assets/protocol_defaults.json").readText()),f,beforeSubmit={
            assertEquals(0,f.paths.size)
            assertFalse(it.accepted)
            saved=it
        })
        c.importSession(session())
        val ticket=c.qqControl(vin,"lock")
        assertEquals(ticket.seq,saved!!.seq)
        assertEquals(ticket.vin,saved!!.vin)
        val blocked=Fake(mutableListOf())
        val c2=CheryClient(Config.fromJson(File("src/main/assets/protocol_defaults.json").readText()),blocked,beforeSubmit={ throw IllegalStateException("storage unavailable") })
        c2.importSession(session())
        assertThrows(IllegalStateException::class.java) { c2.qqControl(vin,"lock") }
        assertEquals(0,blocked.paths.size)
    }
    @Test fun journalSurvivesLostResponseWithOriginalSequence() {
        val f=Fake(mutableListOf())
        var saved: CommandTicket?=null
        val c=CheryClient(Config.fromJson(File("src/main/assets/protocol_defaults.json").readText()),f,beforeSubmit={ saved=it })
        c.importSession(session())
        val error=assertThrows(CheryException::class.java) { c.qqControl(vin,"lock") }
        assertEquals("uncertain",error.kind)
        assertEquals(saved!!.seq,error.ticket!!.seq)
        assertEquals(saved!!.vin,error.ticket!!.vin)
        assertEquals(1,f.paths.size)
    }
    @Test fun cryptoVectors() {
        val v=JSONObject(File("src/test/resources/vectors.json").readText()); val key=v.getString("key").toByteArray(); val iv=v.getString("iv").toByteArray()
        assertEquals(v.getString("app"),ProtocolCrypto.appEncrypt(v.getString("text"),key,iv))
        assertEquals(v.getString("password"),ProtocolCrypto.password("测试-password",v.getString("key"),v.getString("iv")))
        assertEquals(v.getString("canonical"),ProtocolCrypto.canonical(v.getJSONObject("body")))
        assertEquals(v.getString("sign"),ProtocolCrypto.sign(v.getJSONObject("body"),"synthetic-secret","nonce","123"))
    }
    @Test fun nestedArraysRejected() { assertThrows(IllegalArgumentException::class.java) { ProtocolCrypto.canonical(JSONObject().put("x",JSONArray().put(JSONArray()))) } }
    @Test fun noReplayAfterNetworkFailure() { val f=Fake(mutableListOf()); val e=assertThrows(CheryException::class.java) { client(f).qqControl(vin,"lock") }; assertEquals("uncertain",e.kind); assertFalse(e.ticket!!.accepted); assertEquals(1,f.paths.size) }
    @Test fun definitiveRejection() { val f=Fake(mutableListOf(HTTPResponse(200,"""{"code":"DENIED"}"""))); val e=assertThrows(CheryException::class.java) { client(f).qqControl(vin,"lock") }; assertEquals("business",e.kind); assertEquals(1,f.paths.size) }
    @Test fun receiptMatchingAndOutcomes() {
        val t=CommandTicket(vin,"test-seq","lock")
        for(r in listOf("1","2","3","4","5","6")) { val b=JSONObject("""{"content":{"vin":"$vin","data":{"seq":"test-seq","result":"$r"}}}"""); assertEquals(if(r in listOf("2","5")) "success" else "failed",CommandResult.parse(b,t).status); assertEquals("pending",CommandResult.parse(b,t.copy(seq="other")).status) }
        val b=JSONObject("""{"content":{"vin":"$vin","data":{"seq":"test-seq","result":2,"hasAsy":1}}}"""); assertEquals("intermediate",CommandResult.parse(b,t).status)
    }
    @Test fun configSnapshot() { val f=Fake(mutableListOf()); val config=Config.fromJson(File("src/main/assets/protocol_defaults.json").readText()); val c=CheryClient(config,f); c.importSession(session()); config.values.put("ntsp_base","http://invalid.example"); val e=assertThrows(CheryException::class.java) { c.qqControl(vin,"lock") }; assertEquals("uncertain",e.kind); assertEquals(1,f.paths.size) }
    @Test fun sessionCopyAndRedaction() { val f=Fake(mutableListOf()); val c=client(f); val s=c.exportSession(); s.app.put("accessToken","modified"); assertEquals("test-app",c.exportSession().app.getString("accessToken")); assertEquals("Session(<redacted>)",s.toString()); s.app.put("password","never-store"); assertFalse(Session.fromJson(s.toJson()).app.has("password")) }
}
