package io.github.jordanwoodson.tinyscreen.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The default network: whether there is one, and whether it's metered (mobile data, hotspots),
 * which picks between the Wi-Fi and mobile quality settings. VPNs such as Tailscale report the
 * metering of the network underneath. A switch to another network closes the connections left on
 * the old one ([RouteSockets]).
 */
class NetworkMonitor(context: Context, private val sockets: RouteSockets = Http.sockets) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    private val _metered = MutableStateFlow(connectivity.isActiveNetworkMetered)
    val metered: StateFlow<Boolean> = _metered.asStateFlow()

    /**
     * True while the default network reaches the internet (Android has validated it). Collect the
     * false → true edges to retry after a dead zone: a network that has only just connected often
     * can't resolve names yet, so retrying on connect alone would fail and back off.
     */
    private val _online = MutableStateFlow(
        connectivity.activeNetwork?.let(connectivity::getNetworkCapabilities)?.let(::reachesInternet) == true,
    )
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private val _switches = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /**
     * Fires when connections move from one network to another: Wi-Fi to mobile data and back, also
     * under a VPN. [online] usually stays true through a switch, so this is the only sign of one.
     * The connections left on the old network are closed by then.
     */
    val switches: SharedFlow<Unit> = _switches.asSharedFlow()

    /** The last network there was, kept through a spell without one. Touched on the callback's thread. */
    private var lastRoute: Route? = null

    init {
        connectivity.activeNetwork?.let { network ->
            connectivity.getNetworkCapabilities(network)?.let { routeChanged(route(network, it)) }
        }
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            // For the default network this means there's none left: a replacement arrives through
            // onCapabilitiesChanged instead, and activeNetwork can still name the lost one here
            override fun onLost(network: Network) {
                _online.value = false
                sockets.moveTo(null)
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                _online.value = reachesInternet(caps)
                _metered.value = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) &&
                    !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED)
                routeChanged(route(network, caps))
            }
        })
    }

    private fun routeChanged(route: Route) {
        // Signal strength and bandwidth changes arrive here too, on the same route
        if (route == sockets.route) return
        val closed = sockets.moveTo(route)
        val previous = lastRoute
        lastRoute = route
        if (previous != null && previous != route) {
            Log.i(TAG, "default network changed; closed $closed connections left on the old one")
            _switches.tryEmit(Unit)
        }
    }

    @Volatile private var lastReportMs = 0L

    /**
     * Tells Android that connections over the default network stopped answering, so it checks the
     * network again now instead of when its own stall detection notices, which took 45 s in a
     * test. Wi-Fi that is connected but passes nothing then gives way to mobile data sooner. At
     * most every 30 s; a check that finds the network working changes nothing. Blocks on a system
     * call.
     */
    fun reportNotWorking() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastReportMs < REPORT_INTERVAL_MS) return
        lastReportMs = now
        Log.i(TAG, "reporting the default network as not working")
        runCatching { connectivity.reportNetworkConnectivity(connectivity.activeNetwork, false) }
    }

    private fun reachesInternet(caps: NetworkCapabilities): Boolean =
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

    private fun route(network: Network, caps: NetworkCapabilities): Route =
        Route(network.networkHandle, (0..MAX_TRANSPORT).fold(0) { mask, t -> if (caps.hasTransport(t)) mask or (1 shl t) else mask })

    private companion object {
        const val TAG = "NetworkMonitor"
        const val REPORT_INTERVAL_MS = 30_000L

        /** NetworkCapabilities.TRANSPORT_SATELLITE, the highest transport so far; unknown ones read as absent. */
        const val MAX_TRANSPORT = 10
    }
}
