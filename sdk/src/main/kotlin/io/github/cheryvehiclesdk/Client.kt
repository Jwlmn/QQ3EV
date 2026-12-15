package io.github.cheryvehiclesdk

import org.json.JSONObject
import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec
import java.net.URL
import java.net.URLEncoder
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.net.ssl.HttpsURLConnection

class HTTPResponse(val status: Int, val body: String, val headers: Map<String,String> = emptyMap())
fun interface HTTPTransport { fun request(method: String,url: String,headers: Map<String,String>,body: String?,timeoutMillis: Int): HTTPResponse }
/** No redirects, response caching or automatic application retries. */
class NativeHTTPTransport: HTTPTransport {
    override fun request(method: String,url: String,headers: Map<String,String>,body: String?,timeoutMillis: Int): HTTPResponse {
        val c=URL(url).openConnection() as HttpsURLConnection
        try {
            c.requestMethod=method; c.instanceFollowRedirects=false; c.useCaches=false; c.connectTimeout=timeoutMillis; c.readTimeout=timeoutMillis
            headers.forEach { (k,v)->c.setRequestProperty(k,v) }
            // Fixed-length streaming prevents HttpURLConnection from silently replaying a buffered POST.
            if(body!=null) { val bytes=body.toByteArray(Charsets.UTF_8); c.doOutput=true; c.setFixedLengthStreamingMode(bytes.size); c.outputStream.use { it.write(bytes) } }
            val code=c.responseCode
            val text=(if(code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            return HTTPResponse(code,text,c.headerFields.entries.filter { it.key!=null }.associate { it.key!! to it.value.joinToString(", ") })
        } catch(e: Exception) { throw CheryException("transport") } finally { c.disconnect() }
    }
}
/**
 * QQ3 EV 专用的奇瑞客户端（仅保留 QQ3 使用的 QQ 登录、NTSP 车况/控制链路）。
 *
 * 其他平台（捷途、STSP、DTSP、智云、通用 BFF 车控等）的实现在本地已移除；
 * 需要新功能时请查阅上游 chery-cloud-sdk。
 *
 * 同步串行 API：必须在后台线程调用（如 Dispatchers.IO），禁止主线程。
 */
class CheryClient(config: Config,private val transport: HTTPTransport=NativeHTTPTransport(),private val timeoutMillis: Int=20000,private val beforeSubmit: ((CommandTicket) -> Unit)?=null) {
    private val config=Config.fromJson(config.values.toString())
    private var session=Session()
    private var controlCredential=""
    private var lastSeq=0L
    private val key=Base64.getDecoder().decode(config.get("app_body_key_base64"))
    init { require(timeoutMillis>0 && key.size in listOf(16,24,32)); listOf("auth_base","bff_base","ntsp_base").forEach { val u=URL(config.get(it)); require(u.protocol=="https" && u.host.isNotEmpty() && u.query==null && u.ref==null) } }
    @Synchronized fun importSession(value: Session) { session=Session.fromJson(value.toJson()); controlCredential="" }
    @Synchronized fun exportSession(): Session = Session.fromJson(session.toJson())
    @Synchronized fun clearSession() { session=Session(); controlCredential="" }
    private fun expired(value: Any?): Boolean {
        val text=value?.toString() ?: return false
        var n=text.toDoubleOrNull()
        if(n==null) { for(pattern in listOf("yyyy-MM-dd'T'HH:mm:ss.SSSXXX","yyyy-MM-dd'T'HH:mm:ssXXX")) { try { n=java.text.SimpleDateFormat(pattern,java.util.Locale.ROOT).parse(text)!!.time/1000.0; break } catch(_: Exception) {} } }
        n ?: return false
        if(n>1e12) n/=1000
        return n<=System.currentTimeMillis()/1000.0+30
    }
    private fun http(method: String,url: String,headers: Map<String,String>,body: String?,timeout: Int=timeoutMillis): JSONObject {
        val r=transport.request(method,url,headers,body,timeout)
        if(r.status==401) throw CheryException("authentication")
        if(r.status !in 200..299) throw CheryException("http",r.status.toString())
        return try { JSONObject(r.body) } catch(_: Exception) { throw CheryException("protocol") }
    }
    /** QQ3 的 SDK 票据只能通过 BFF 换取；QQ token 无 refreshToken，过期需重新登录。 */
    private fun bff(path: String,body: JSONObject): Any? {
        val token=session.app.optString("accessToken")
        if(token.isEmpty() || expired(session.app.opt("expireAt"))) throw CheryException("authentication")
        val params=linkedMapOf<String,String>("access_token" to token,"terminal" to "3")
        val encrypted=ProtocolCrypto.appEncrypt(params.entries.joinToString("&") { "${it.key}=${it.value}" },key)
        val url=config.get("bff_base").trimEnd('/')+"/"+path.trimStart('/')+"?encryptParam="+URLEncoder.encode(encrypted,"UTF-8")
        val headers=mapOf("Accept" to "application/json, text/plain, */*","Content-Type" to "application/json; charset=UTF-8","Accept-Language" to "zh-CN,zh;q=0.9","agent" to "android","request-channel" to "app","appVersion" to config.get("app_version"),"appVersionCode" to config.get("app_version_code"),"encryptFlag" to "true")
        val value=http("POST",url,headers,ProtocolCrypto.appEncrypt(body.toString(),key))
        if(value.optString("status")=="401") throw CheryException("authentication")
        if(value.optString("status")!="200") throw CheryException("business",value.optString("status"))
        return value.opt("data").takeUnless { it==JSONObject.NULL }
    }
    private fun qqRequest(path: String,body: JSONObject,accountGet: Boolean=false): Any? {
        val headers=QQLoginProtocol.headers(path,body,session.deviceId).toMutableMap()
        if(accountGet){val token=session.app.opt("accessToken") as? String ?: throw CheryException("authentication");if(token.isBlank()||QQLoginProtocol.hasControl(token))throw CheryException("authentication");headers["Authorization2"]=token}
        val value=http(if(accountGet)"GET" else "POST",QQLoginProtocol.BASE+path,headers,if(accountGet)null else body.toString())
        if(value.optString("code")!="0") {
            val message=value.opt("msg").let {if(it is String) it else ""}
            throw QQLoginException(value.optString("code","missing"),message)
        }
        return value.opt("data").takeUnless {it==JSONObject.NULL}
    }
    /** QQ account records with vinCode. Shared accounts may return an empty list. */
    @Synchronized fun qqVehicles(): List<JSONObject> {
        val rows=qqRequest("/iapp/appUserCar/v2/myCarList",JSONObject(),true) as? org.json.JSONArray ?: throw CheryException("protocol")
        return (0 until rows.length()).map { i ->
            val row=rows.opt(i) as? JSONObject ?: throw CheryException("protocol")
            val vin=row.opt("vinCode") as? String ?: throw CheryException("protocol")
            if(!Regex("[A-HJ-NPR-Z0-9]{17}").matches(vin))throw CheryException("protocol")
            row
        }
    }
    /** Return the challenge image for manual solving; this call does not send an SMS. */
    @Synchronized fun qqImageChallenge(phone: String): String {
        val data=qqRequest(QQLoginProtocol.IMAGE_PATH,QQLoginProtocol.imageBody(phone)) as? JSONObject ?: throw CheryException("protocol")
        val image=data.opt("imageBase64")
        if(image !is String || image.isEmpty()) throw CheryException("protocol")
        return image
    }
    /** Sends one SMS with the user's manually entered image answer. No retry. */
    @Synchronized fun sendQQSMS(phone: String,imageCode: String) {qqRequest(QQLoginProtocol.SMS_PATH,QQLoginProtocol.smsBody(phone,imageCode))}
    @Synchronized fun loginQQSMS(phone: String,code: String) {
        val data=qqRequest(QQLoginProtocol.LOGIN_PATH,QQLoginProtocol.loginBody(phone,code)) as? JSONObject ?: throw CheryException("protocol")
        val token=data.opt("token")
        if(token !is String || token.isEmpty() || QQLoginProtocol.hasControl(token)) throw CheryException("protocol")
        val app=JSONObject().put("accessToken",token)
        if(data.has("tokenExpireTime") && !data.isNull("tokenExpireTime")) app.put("expireAt",data.get("tokenExpireTime"))
        session=Session(phone,session.deviceId,app,JSONObject());controlCredential=""
    }
    @Synchronized fun refreshSDKToken() {
        if(session.phone.isEmpty()) throw CheryException("authentication")
        val v=bff("web/chery/car-service/v2/car-appsdk/getTspSdkToken",JSONObject().put("phone",session.phone)) as? JSONObject ?: throw CheryException("protocol")
        if(v.optString("sdk_token").isEmpty() || v.optString("userId").isEmpty()) throw CheryException("protocol"); session.sdk=v
    }
    private fun ensureSDK() { if(session.sdk.optString("sdk_token").isEmpty() || expired(session.sdk.opt("sdk_token_expire"))) refreshSDKToken(); if(session.sdk.optString("userId").isEmpty()) throw CheryException("authentication") }
    private fun native(path: String,body: JSONObject,accepted: String="000000",timeout: Int=timeoutMillis): Any? {
        ensureSDK(); val stamp=System.currentTimeMillis().toString(); val nonce=UUID.randomUUID().toString().replace("-","")
        val h=mutableMapOf("Content-Type" to "application/json","userId" to session.sdk.get("userId").toString(),"Authorization" to session.sdk.getString("sdk_token"),"x-App-Id" to config.get("brand"),"x-App-Sys" to "Android","x-App-Sys-Version" to "33","x-Mobile-Model" to "Pixel 5","timestamp" to stamp,"nonce" to nonce,"sign" to ProtocolCrypto.sign(body,config.get("ntsp_app_secret"),nonce,stamp,config.get("brand")))
        if(controlCredential.isNotEmpty()) h["x-Rc-Pwd"]=controlCredential
        val v=http("POST",config.get("ntsp_base").trimEnd('/')+path,h,body.toString(),timeout)
        if(v.optString("code")!=accepted) throw CheryException("business",v.optString("code"))
        val b=v.opt("body"); return if(b is String) { if(b.isBlank()) null else try { org.json.JSONTokener(b).nextValue() } catch(_: Exception) { throw CheryException("protocol") } } else b.takeUnless { it==JSONObject.NULL }
    }
    /** Explicit-VIN read-only bridge; QQ3 不走 BFF 车辆列表。 */
    @Synchronized fun queryNtspVehicle(vin: String,path: String,params: JSONObject=JSONObject()): Any? {
        require(Regex("[A-HJ-NPR-Z0-9]{17}").matches(vin))
        require(path in Routes.read)
        val copy=JSONObject(params.toString())
        require(!copy.has("vin") || copy.opt("vin")==vin)
        return native(path,copy.put("vin",vin))
    }
    @Synchronized fun readNtspState(vin: String): JSONObject {
        val value=queryNtspVehicle(vin,"/asd/v1/rt/data") as? JSONObject ?: throw CheryException("protocol")
        if(value.opt("vin")!=vin) throw CheryException("protocol")
        return value
    }
    /** Explicit authorized QQ3 NTSP VIN; air_on uses 25 C for 5 minutes. */
    @Synchronized fun qqControl(vin: String,action: String): CommandTicket {
        require(Regex("[A-HJ-NPR-Z0-9]{17}").matches(vin))
        val (path,params)=when(action) {
            "lock" -> "lockControl" to JSONObject().put("lockType","0")
            "unlock" -> "lockControl" to JSONObject().put("lockType","1")
            "window_open" -> "windowControl" to JSONObject().put("controlType","1")
            "window_close" -> "windowControl" to JSONObject().put("controlType","0")
            "window_vent" -> "windowControl" to JSONObject().put("controlType","2")
            "air_on" -> "airControl" to JSONObject().put("airType","0").put("airControlType","1").put("temperature","25").put("times","5")
            "air_off" -> "airControl" to JSONObject().put("airType","0").put("airControlType","0")
            else -> throw CheryException("unsupported")
        }
        return submitNtsp(action,"/asc/v1/vc/"+path,params,vin)
    }

    /**
     * QQ3 带自定义参数的 NTSP 控制。
     *
     * 用于 air_on 这类需要调用方指定温度/时长的场景。
     * [path] 必须是 `/asc/v1/vc/` 下的已知控制路径，避免误发到任意接口。
     * 参数只做结构校验（不含 VIN/seq/clientType，由 submitNtsp 自动补齐）。
     */
    @Synchronized fun qqControlRaw(vin: String, action: String, path: String, params: JSONObject): CommandTicket {
        require(Regex("[A-HJ-NPR-Z0-9]{17}").matches(vin))
        require(path.startsWith("/asc/v1/vc/") && path.length > "/asc/v1/vc/".length)
        // 禁止调用方覆盖公共字段
        require(!params.has("vin") && !params.has("seq") && !params.has("clientType"))
        return submitNtsp(action, path, JSONObject(params.toString()), vin)
    }

    @Synchronized fun qqChargeSchedule(vin: String): Any? = queryNtspVehicle(vin,"/asd/v1/vehicle/charge")
    /** Replace with one recurring HH:mm plan; weekday protocol values 1..7. */
    @Synchronized fun setQQChargeSchedule(vin: String,start: String,end: String,weekdays: List<Int>,enabled: Boolean=true,planEnabled: Boolean=true): CommandTicket {
        require(Regex("[A-HJ-NPR-Z0-9]{17}").matches(vin))
        fun minute(s: String): Int { require(Regex("(?:[01][0-9]|2[0-3]):[0-5][0-9]").matches(s));return s.substring(0,2).toInt()*60+s.substring(3).toInt() }
        val a=minute(start);val duration=(minute(end)-a+1440)%1440
        require(duration>0&&weekdays.isNotEmpty()&&weekdays.distinct().size==weekdays.size&&weekdays.all{it in 1..7})
        val plan=JSONObject().put("switchStatus",if(planEnabled)1 else 0).put("startTime",a).put("timeConsuming",duration).put("cycleData",org.json.JSONArray(weekdays))
        return submitNtsp("charge_appoint_control","/asc/v1/vc/chargeAppointControl",JSONObject().put("mainSwitch",if(enabled)1 else 0).put("chargeAppointPlans",org.json.JSONArray().put(plan)),vin)
    }
    /** Immediate charging start/stop; QQ3 live verification is pending. */
    @Synchronized fun controlQQCharging(vin: String,enabled: Boolean,allowUnverified: Boolean=false): CommandTicket {
        require(Regex("[A-HJ-NPR-Z0-9]{17}").matches(vin));if(!allowUnverified)throw CheryException("unsupported")
        return submitNtsp("charge_start_stop_control","/asc/v1/vc/chargeStartStopControl",JSONObject().put("controlType",if(enabled)"1" else "0"),vin)
    }

    // ---------------- NTSP 控制密码 → 远程控制 token ----------------
    //
    // 背景：寻车、充电启停等动作不带凭证时返回 A08980「无操作权限」，而官方 App
    // 做这些操作要输入**控制密码**。实测把明文密码放进 `x-Rc-Pwd` 得到 A05064，
    // 说明该请求头承载的不是密码本身。流程（上游 chery-cloud-sdk 为捷途实现的同一套）：
    //
    //   POST /asd/v1/password/getPublicKey {channelCode}        → X509 RSA 公钥
    //   RSA/PKCS1 加密 PIN，Base64
    //   POST /asd/v1/password/valid {tid,channelCode,password,type:0}
    //                                                            → jtwToken + expiresIn
    //   把 jtwToken 作为 `x-Rc-Pwd` 随车控请求发出
    //
    // 请求头与签名一律走现有 [native]，不另写一套。

    /**
      * 取控制密码加密用的 RSA 公钥。**不涉及密码、不动车**，可单独用来探测
      * [channelCode] 是否被服务端接受。
      *
      * @return 公钥对象；同时便于调用方确认位数（服务端应为 2048–4096 位）。
      * @throws CheryException "business" 且 [CheryException.code] 为服务端码，表示该
      *   channelCode 不被接受（或接口不可用）。
      */
    @Synchronized fun ntspPasswordPublicKey(channelCode: String): RSAPublicKey {
        requireChannelCode(channelCode)
        val encoded = ntspPasswordCall("/asd/v1/password/getPublicKey", JSONObject().put("channelCode", channelCode))
            .opt("publicKey") as? String ?: throw CheryException("protocol")
        return parseNtspPublicKey(encoded)
    }

    /**
      * 用控制密码换取远程控制 token。
      *
      * **本方法不保存任何东西**：PIN 不落盘、不进会话，[NtspPasswordVerification.token]
      * 只返回给调用方，由调用方决定何时经 [setControlCredential] 使用、以及何时清除。
      * token 只存内存、不导出、不写日志。
      *
      * @param password 控制密码明文，1..64 个可打印 ASCII 字符（不假定为 6 位数字）。
      * @throws CheryException "business"：服务端拒绝（密码错误、channelCode 不对、
      *   频率限制等），具体看 [CheryException.code]。
      */
    @Synchronized fun verifyNtspControlPassword(password: String, channelCode: String): NtspPasswordVerification {
        requireChannelCode(channelCode)
        val bytes = password.toByteArray(Charsets.UTF_8)
        require(bytes.isNotEmpty() && bytes.size <= 64 && password.all { it.code in 33..126 }) { "Invalid control password" }
        val key = ntspPasswordPublicKey(channelCode)
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = Base64.getEncoder().encodeToString(cipher.doFinal(bytes))
        // tid = 当前 SDK 鉴权的 userId（与请求头 userId 同值）
        val body = JSONObject()
            .put("tid", session.sdk.getString("userId"))
            .put("channelCode", channelCode)
            .put("password", encrypted)
            .put("type", 0)
        val result = ntspPasswordCall("/asd/v1/password/valid", body)
        val token = result.opt("jtwToken") as? String
            ?: throw CheryException("protocol")
        if (token.isEmpty() || token.length > 4096 || token.any { it.code !in 33..126 }) throw CheryException("protocol")
        return NtspPasswordVerification(token = token, expiresInMs = ntspCacheTtl(result.opt("expiresIn")))
    }

    /**
      * 密码接口的原始调用。
      *
      * 不走 [native]：它在业务码非 000000 时只抛码、丢掉服务端原话，而排查时
      * 「密码错误」与「channelCode 不对」只能靠原话区分。这里保留 code 与说明。
      */
    private fun ntspPasswordCall(path: String, body: JSONObject): JSONObject {
        require(path == "/asd/v1/password/getPublicKey" || path == "/asd/v1/password/valid")
        ensureSDK()
        val stamp = System.currentTimeMillis().toString()
        val nonce = UUID.randomUUID().toString().replace("-", "")
        val headers = mutableMapOf(
            "Content-Type" to "application/json",
            "userId" to session.sdk.get("userId").toString(),
            "Authorization" to session.sdk.getString("sdk_token"),
            "x-App-Id" to config.get("brand"),
            "x-App-Sys" to "Android",
            "x-App-Sys-Version" to "33",
            "x-Mobile-Model" to "Pixel 5",
            "timestamp" to stamp,
            "nonce" to nonce,
            "sign" to ProtocolCrypto.sign(body, config.get("ntsp_app_secret"), nonce, stamp, config.get("brand")),
        )
        // 密码接口本身不带 x-Rc-Pwd：只有控制请求携带
        val value = http("POST", config.get("ntsp_base").trimEnd('/') + path, headers, body.toString())
        val code = value.optString("code")
        if (code != "000000") {
            val message = listOf("message", "msg", "description")
                .firstNotNullOfOrNull { value.optString(it).takeIf { m -> m.isNotBlank() } } ?: ""
            throw CheryException("business", if (code.isEmpty()) "protocol" else code)
                .also { it.initCause(NtspPasswordReject(code, message)) }
        }
        val b = value.opt("body")
        return when (b) {
            null, JSONObject.NULL -> throw CheryException("protocol")
            is JSONObject -> b
            is String -> if (b.isBlank()) throw CheryException("protocol") else JSONObject(b)
            else -> throw CheryException("protocol")
        }
    }

    private fun requireChannelCode(channelCode: String) {
        require(Regex("[A-Za-z0-9_-]{1,32}").matches(channelCode)) { "Invalid channel code" }
    }

    /**
     * 解析服务端下发的 X509 公钥（Base64，可含空白）。
     * 位数限定 2048–4096：既排除残缺响应，也避免对异常密钥做加密。
     */
    private fun parseNtspPublicKey(encoded: String): RSAPublicKey {
        try {
            if (encoded.length > 8192) throw CheryException("protocol")
            val key = KeyFactory.getInstance("RSA").generatePublic(
                X509EncodedKeySpec(Base64.getDecoder().decode(encoded.filterNot { it in " \t\r\n" }))
            ) as RSAPublicKey
            if (key.modulus.bitLength() !in 2048..4096) throw CheryException("protocol")
            return key
        } catch (e: CheryException) { throw e }
        catch (_: Exception) { throw CheryException("protocol") }
    }

    /**
     * 解析密码校验响应里的 `expiresIn`（可复用时长，毫秒）。
     *
     * 只接受明确的正整数（数字或纯数字字符串），上限 7 天。
     * 缺失、非法、非正或超限时返回 0——即「只能用一次」，**不**默认成 30 分钟。
     */
    private fun ntspCacheTtl(value: Any?): Long {
        val parsed = when (value) {
            is String -> if (Regex("[0-9]+").matches(value)) value.toLongOrNull() else null
            is Number -> value.toDouble().let {
                if (it.isFinite() && it > 0 && it <= 604_800_000 && it % 1.0 == 0.0) it.toLong() else null
            }
            else -> null
        }
        return parsed?.takeIf { it in 1..604_800_000L } ?: 0L
    }

    private fun submitNtsp(action: String,path: String,params: JSONObject,vin: String): CommandTicket {
        ensureSDK(); lastSeq=maxOf(System.currentTimeMillis(),lastSeq+1)
        val ticket=CommandTicket(vin,vin+"-"+lastSeq,action)
        val body=JSONObject(params.toString()).put("vin",ticket.vin).put("seq",ticket.seq).put("clientType",1)
        beforeSubmit?.invoke(ticket.copy(accepted=false))
        try { native(path,body,"A00079") } catch(e: CheryException) {
            if(e.kind in listOf("business","authentication") || (e.kind=="http" && (e.code.toIntOrNull() ?: 500)<500)) throw e
            throw CheryException("uncertain",ticket=ticket.copy(accepted=false))
        } catch(_: Exception) { throw CheryException("uncertain",ticket=ticket.copy(accepted=false)) }
        return ticket
    }
    @Synchronized fun setControlCredential(value: String) { require(!value.contains('\r') && !value.contains('\n')); controlCredential=value }
    @Synchronized fun commandResult(ticket: CommandTicket): CommandResult = receipt(ticket,timeoutMillis)
    private fun receipt(ticket: CommandTicket,timeout: Int): CommandResult {
        require(ticket.seq.isNotBlank())
        val body=JSONObject().put("vin",ticket.vin).put("seq",ticket.seq)
        return CommandResult.parse(native("/asd/v1/vehicle/control/result",body,timeout=timeout),ticket)
    }
    @Synchronized fun waitForCommand(ticket: CommandTicket,timeoutMillis: Long=50000,intervalMillis: Long=3000): CommandResult {
        require(timeoutMillis>0 && intervalMillis>0); val start=System.nanoTime()
        while(true) { val remaining=timeoutMillis-(System.nanoTime()-start)/1000000; if(remaining<=0) throw CheryException("timeout",ticket=ticket)
            val r=receipt(ticket,minOf(this.timeoutMillis.toLong(),remaining).toInt().coerceAtLeast(1)); if(r.status in listOf("success","failed")) return r
            val rest=timeoutMillis-(System.nanoTime()-start)/1000000; if(rest<=0) throw CheryException("timeout",ticket=ticket); Thread.sleep(minOf(intervalMillis,rest))
        }
    }
}
