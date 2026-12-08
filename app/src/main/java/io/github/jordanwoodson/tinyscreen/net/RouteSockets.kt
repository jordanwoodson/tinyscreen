package io.github.jordanwoodson.tinyscreen.net

import java.net.InetAddress
import java.net.Socket
import java.util.WeakHashMap
import javax.net.SocketFactory

/**
 * Where new connections go out: the default network ([android.net.Network.getNetworkHandle]) and
 * the transports it reports as a bit mask. Under a VPN such as Tailscale the network stays the same
 * across Wi-Fi and mobile data while the transports beneath it change, and connections the VPN
 * doesn't tunnel go out over the one beneath.
 */
data class Route(val network: Long, val transports: Int)

/**
 * Opens [Http]'s sockets and remembers the [Route] each one was opened on. A socket stays on the
 * network it was opened on, so after a switch from Wi-Fi to mobile data one left on a Wi-Fi that
 * is fading but still connected hangs until a timeout, and one left on mobile data after arriving
 * home keeps using it. HTTP/2 sends every request to a host down one connection, so that means
 * every video segment. [moveTo] closes them: a request in flight fails at once and is tried again
 * on a new connection over the new network.
 */
class RouteSockets(private val delegate: SocketFactory = getDefault()) : SocketFactory() {
    /** The route new sockets are opened on; null while there's no network (or before the first report). */
    @Volatile var route: Route? = null
        private set

    private val open = WeakHashMap<Socket, Route>()

    private fun track(socket: Socket): Socket {
        val current = route ?: return socket
        synchronized(open) { open[socket] = current }
        return socket
    }

    override fun createSocket(): Socket = track(delegate.createSocket())

    override fun createSocket(host: String?, port: Int): Socket = track(delegate.createSocket(host, port))

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        track(delegate.createSocket(host, port, localHost, localPort))

    override fun createSocket(host: InetAddress?, port: Int): Socket = track(delegate.createSocket(host, port))

    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        track(delegate.createSocket(address, port, localAddress, localPort))

    /**
     * New sockets go out over [next] from now on, and the ones still open on any other route are
     * closed (null, no network, closes nothing). Returns how many were closed.
     */
    fun moveTo(next: Route?): Int {
        route = next
        if (next == null) return 0
        val stale = synchronized(open) {
            val left = open.entries.filter { it.value != next }.map { it.key }
            left.forEach(open::remove)
            left
        }
        var closed = 0
        for (socket in stale) {
            if (socket.isClosed) continue
            runCatching { socket.close() }
            closed++
        }
        return closed
    }
}
