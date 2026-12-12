package io.github.qq3.shared.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.qq3.shared.TrackPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** 前台取位置的间隔。与爱车页车况轮询同节奏：距离「方向对」即可，不必秒级。 */
private const val PHONE_LOCATION_INTERVAL_MS = 30_000L

/** 等一次新定位结果的上限。超时就退回最近一次已知位置，不让界面一直空着。 */
private const val FIX_TIMEOUT_MS = 20_000L

/**
 * 系统定位的优先顺序：先网络（快、省电、室内可用），再 GPS（室外更准）。
 * 两个同时监听、取最先到的那个结果。
 */
private val PROVIDERS = listOf(
    LocationManager.NETWORK_PROVIDER,
    LocationManager.GPS_PROVIDER,
)

/**
 * 手机位置（WGS84）。
 *
 * ## 权限
 *
 * 这是本 App 第一次申请定位权限：只在 [active] 为 true 时弹一次系统授权框，
 * 用户拒绝后不再反复弹（每次回到爱车页只重新读一次系统授权状态，
 * 用户去系统设置里打开后会自动生效）。
 *
 * ## 生命周期
 *
 * 取位置的循环包在 `repeatOnLifecycle(STARTED)` 里：退到后台即停，
 * 回到前台重新取一次。
 */
@Composable
actual fun rememberPhoneLocation(active: Boolean): TrackPoint? {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(hasFineLocation(context)) }
    var location by remember { mutableStateOf<Location?>(null) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted = it }

    // 只在爱车页可见时申请：别的页用不到位置，不该在那儿弹授权框。
    LaunchedEffect(active) {
        if (active && !granted) launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    LaunchedEffect(active, lifecycleOwner) {
        if (!active) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // 回到前台时重读系统授权状态：用户可能刚去设置里打开
            granted = hasFineLocation(context)
            // 没授权就等，不取位置（没权限时 requestLocationUpdates 会抛异常）
            snapshotFlow { granted }.first { it }
            while (true) {
                val latest = fetchLocation(context)
                if (latest != null) location = latest
                kotlinx.coroutines.delay(PHONE_LOCATION_INTERVAL_MS)
            }
        }
    }
    return location?.toTrackPoint()
}

private fun hasFineLocation(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private fun Location.toTrackPoint(): TrackPoint = TrackPoint(longitude, latitude)

/**
 * 取一次当前位置：优先新定位结果，超时则退回各 provider 最近一次已知位置。
 *
 * 用 `requestLocationUpdates` + 取首个结果后立即注销，而不是常驻监听：
 * 本页 30 秒看一眼就够，常驻监听会在用户停着不动时白耗电。
 */
private suspend fun fetchLocation(context: Context): Location? {
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    if (!hasFineLocation(context)) return null

    val lastKnown = PROVIDERS
        .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }

    val fresh = withTimeoutOrNull(FIX_TIMEOUT_MS) {
        suspendCancellableCoroutine { cont ->
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    runCatching { manager.removeUpdates(this) }
                    if (cont.isActive) cont.resume(location)
                }
            }
            // provider 可能被用户关掉（isProviderEnabled=false），逐个 try，
            // 一个不可用不影响另一个。
            val started = PROVIDERS.any { provider ->
                runCatching {
                    manager.isProviderEnabled(provider)
                    manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                }.isSuccess
            }
            if (!started) {
                if (cont.isActive) cont.resume(null)
                return@suspendCancellableCoroutine
            }
            cont.invokeOnCancellation { runCatching { manager.removeUpdates(listener) } }
        }
    }

    // 新结果优先；但刚拿到的「新结果」也可能是系统缓存的旧修复，
    // 两者按时间取新的那个。
    return listOfNotNull(lastKnown, fresh).maxByOrNull { it.time }
}
