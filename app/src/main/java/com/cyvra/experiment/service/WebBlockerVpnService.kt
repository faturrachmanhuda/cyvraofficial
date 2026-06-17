package com.cyvra.experiment.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import com.cyvra.experiment.MainActivity
import com.cyvra.experiment.R
import com.cyvra.experiment.data.local.AppDatabase
import androidx.room.Room
import kotlinx.coroutines.*
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer

/**
 * Local VPN Service — DNS-only interception.
 *
 * Arsitektur:
 *  • VPN interface IP  : 10.0.0.2/24
 *  • Fake DNS server   : 10.0.0.1  (berbeda dari interface!)
 *  • Route hanya       : 10.0.0.1/32  → hanya trafik DNS yang masuk VPN
 *
 * Alur:
 *  1. Semua app mengirim DNS ke 10.0.0.1 (karena addDnsServer)
 *  2. Karena addRoute(10.0.0.1/32), paket masuk TUN interface kita
 *  3. Kita baca paket, parse domain
 *  4. Jika domain diblokir → kirim DNS response 0.0.0.0 (blocked)
 *  5. Jika tidak diblokir → forward ke Google DNS (8.8.8.8) via protected socket,
 *     kemudian kirim hasilnya balik ke TUN
 *
 *  Internet lain (HTTP, HTTPS, WS, dll.) TIDAK masuk VPN → tetap lancar.
 */
class WebBlockerVpnService : VpnService() {

    companion object {
        const val TAG = "WebBlockerVPN"
        const val CHANNEL_ID = "cyvra_vpn_channel"
        const val NOTIFICATION_ID = 100

        private const val VPN_ADDRESS     = "10.0.0.2"
        private const val VPN_DNS_SERVER  = "10.0.0.1"  // harus beda dari VPN_ADDRESS!
        private const val REAL_DNS_SERVER = "8.8.8.8"

        @Volatile var isRunning = false
        @Volatile var blockedDomains: Set<String> = emptySet()
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    private var isVpnThreadActive = false
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var database: AppDatabase? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        database = Room.databaseBuilder(
            applicationContext, AppDatabase::class.java, "cyvra_database"
        ).fallbackToDestructiveMigration().build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopVpn(); return START_NOT_STICKY }
        startForeground(NOTIFICATION_ID, createNotification())
        startVpn()
        return START_STICKY
    }

    // ─── VPN Lifecycle ───────────────────────────────────────────

    private fun startVpn() {
        if (isVpnThreadActive) return
        serviceScope.launch {
            try {
                loadBlockedDomains()

                val builder = Builder()
                    .setSession("Cyvra Web Blocker")
                    .addAddress(VPN_ADDRESS, 24)        // /24 covers 10.0.0.x
                    .addDnsServer(VPN_DNS_SERVER)        // apps send DNS here
                    .addRoute(VPN_DNS_SERVER, 32)        // ONLY this IP goes into TUN
                    .setMtu(1500)

                // Our own app bypasses VPN (prevents infinite loop)
                builder.addDisallowedApplication(packageName)

                vpnInterface = builder.establish()
                if (vpnInterface == null) {
                    Log.e(TAG, "establish() returned null"); return@launch
                }

                isVpnThreadActive = true
                isRunning = true
                Log.i(TAG, "VPN started — blocking ${blockedDomains.size} domains")

                // Enter packet-processing loop (blocking)
                handlePackets()
            } catch (e: Exception) {
                Log.e(TAG, "VPN start failed", e)
                stopVpn()
            }
        }
    }

    private fun stopVpn() {
        isVpnThreadActive = false
        isRunning = false
        try { vpnInterface?.close() } catch (_: Exception) {}
        vpnInterface = null
        serviceScope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        Log.i(TAG, "VPN stopped")
    }

    override fun onDestroy() { stopVpn(); database?.close(); super.onDestroy() }

    // ─── Domain list ─────────────────────────────────────────────

    private suspend fun loadBlockedDomains() {
        try {
            val list = database?.blockedWebsiteDao()?.getEnabledDomains() ?: emptyList()
            blockedDomains = list.map { it.lowercase().trim() }.toSet()
            Log.d(TAG, "Loaded blocked list: $blockedDomains")
        } catch (e: Exception) {
            Log.e(TAG, "loadBlockedDomains failed", e)
        }
    }

    // ─── Packet loop ─────────────────────────────────────────────

    private suspend fun handlePackets() {
        val fd = vpnInterface ?: return
        val input  = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)

        while (isVpnThreadActive) {
            try {
                val len = input.read(buf)
                if (len <= 0) { delay(1); continue }

                // IPv4 only
                if ((buf[0].toInt() shr 4) and 0xF != 4) continue

                val proto = buf[9].toInt() and 0xFF
                if (proto != 17) continue            // UDP only

                val ipHL = (buf[0].toInt() and 0xF) * 4
                if (len < ipHL + 8) continue

                val dstPort = u16(buf, ipHL + 2)
                if (dstPort != 53) continue           // DNS only

                val dnsOff = ipHL + 8
                if (len < dnsOff + 12) continue

                val domain = parseDomain(buf, dnsOff, len)
                if (domain == null) continue

                if (isDomainBlocked(domain)) {
                    Log.d(TAG, "🚫 BLOCKED → $domain")
                    val resp = buildBlockResponse(buf, len, ipHL, dnsOff)
                    if (resp != null) output.write(resp)
                } else {
                    // Forward to real DNS (inline, not coroutine → simpler & safer)
                    val resp = forwardToRealDns(buf, len, ipHL, dnsOff)
                    if (resp != null) output.write(resp)
                }
            } catch (e: Exception) {
                if (isVpnThreadActive) delay(50)
            }
        }
    }

    // ─── DNS Forwarding (non-blocked) ────────────────────────────

    private fun forwardToRealDns(pkt: ByteArray, pktLen: Int, ipHL: Int, dnsOff: Int): ByteArray? {
        var sock: DatagramSocket? = null
        try {
            val dnsPayloadLen = pktLen - dnsOff
            val query = ByteArray(dnsPayloadLen)
            System.arraycopy(pkt, dnsOff, query, 0, dnsPayloadLen)

            sock = DatagramSocket()
            protect(sock)                 // KRITIS: agar tidak masuk VPN lagi
            sock.soTimeout = 5000

            val addr = InetAddress.getByName(REAL_DNS_SERVER)
            sock.send(DatagramPacket(query, query.size, addr, 53))

            val recvBuf = ByteArray(4096)
            val recv = DatagramPacket(recvBuf, recvBuf.size)
            sock.receive(recv)

            val dnsResp = ByteArray(recv.length)
            System.arraycopy(recvBuf, 0, dnsResp, 0, recv.length)

            return wrapDnsResponse(pkt, ipHL, dnsResp)
        } catch (e: Exception) {
            return null
        } finally {
            try { sock?.close() } catch (_: Exception) {}
        }
    }

    /**
     * Bungkus DNS response bytes menjadi IP+UDP packet yang valid untuk TUN.
     * Source IP = VPN_DNS_SERVER (10.0.0.1)
     * Dest   IP = VPN_ADDRESS   (10.0.0.2)
     */
    private fun wrapDnsResponse(origPkt: ByteArray, ipHL: Int, dnsData: ByteArray): ByteArray {
        val udpLen   = 8 + dnsData.size
        val totalLen = ipHL + udpLen
        val r = ByteArray(totalLen)

        // ── IP Header (copy + modify) ──
        System.arraycopy(origPkt, 0, r, 0, ipHL)
        // Swap src↔dst IP
        System.arraycopy(origPkt, 16, r, 12, 4)   // orig dst → new src
        System.arraycopy(origPkt, 12, r, 16, 4)   // orig src → new dst
        // Total length
        r[2] = ((totalLen shr 8) and 0xFF).toByte()
        r[3] = (totalLen and 0xFF).toByte()
        // TTL
        r[8] = 64
        // Recalculate IP checksum
        r[10] = 0; r[11] = 0
        val cksum = ipChecksum(r, 0, ipHL)
        r[10] = ((cksum shr 8) and 0xFF).toByte()
        r[11] = (cksum and 0xFF).toByte()

        // ── UDP Header ──
        val u = ipHL
        r[u]   = origPkt[u+2]; r[u+1] = origPkt[u+3]   // swap ports
        r[u+2] = origPkt[u];   r[u+3] = origPkt[u+1]
        r[u+4] = ((udpLen shr 8) and 0xFF).toByte()
        r[u+5] = (udpLen and 0xFF).toByte()
        r[u+6] = 0; r[u+7] = 0   // UDP checksum optional for IPv4

        // ── DNS payload ──
        System.arraycopy(dnsData, 0, r, u + 8, dnsData.size)
        return r
    }

    // ─── DNS Blocking response ───────────────────────────────────

    private fun buildBlockResponse(pkt: ByteArray, pktLen: Int, ipHL: Int, dnsOff: Int): ByteArray? {
        try {
            // Find end of question section
            var qEnd = dnsOff + 12
            while (qEnd < pktLen && pkt[qEnd].toInt() != 0) {
                qEnd += (pkt[qEnd].toInt() and 0xFF) + 1
            }
            qEnd += 5  // null + QTYPE(2) + QCLASS(2)
            val qLen = qEnd - (dnsOff + 12)

            // DNS: Header(12) + Question(qLen) + Answer(16)
            val dnsLen  = 12 + qLen + 16
            val udpLen  = 8 + dnsLen
            val totalLen = ipHL + udpLen
            val r = ByteArray(totalLen)

            // ── IP Header ──
            System.arraycopy(pkt, 0, r, 0, ipHL)
            System.arraycopy(pkt, 16, r, 12, 4)  // swap IPs
            System.arraycopy(pkt, 12, r, 16, 4)
            r[2] = ((totalLen shr 8) and 0xFF).toByte()
            r[3] = (totalLen and 0xFF).toByte()
            r[8] = 64                              // TTL
            r[10] = 0; r[11] = 0
            val ck = ipChecksum(r, 0, ipHL)
            r[10] = ((ck shr 8) and 0xFF).toByte()
            r[11] = (ck and 0xFF).toByte()

            // ── UDP Header ──
            val u = ipHL
            r[u]   = pkt[u+2]; r[u+1] = pkt[u+3]
            r[u+2] = pkt[u];   r[u+3] = pkt[u+1]
            r[u+4] = ((udpLen shr 8) and 0xFF).toByte()
            r[u+5] = (udpLen and 0xFF).toByte()
            r[u+6] = 0; r[u+7] = 0

            // ── DNS Header ──
            val d = u + 8
            r[d]   = pkt[dnsOff];     r[d+1] = pkt[dnsOff+1]   // Transaction ID
            r[d+2] = 0x81.toByte();   r[d+3] = 0x80.toByte()   // Flags: response
            r[d+4] = 0; r[d+5] = 1   // QDCOUNT = 1
            r[d+6] = 0; r[d+7] = 1   // ANCOUNT = 1
            r[d+8] = 0; r[d+9] = 0   // NSCOUNT
            r[d+10]= 0; r[d+11]= 0   // ARCOUNT

            // ── Question (copy from request) ──
            System.arraycopy(pkt, dnsOff + 12, r, d + 12, qLen)

            // ── Answer: 0.0.0.0 ──
            val a = d + 12 + qLen
            r[a]   = 0xC0.toByte(); r[a+1] = (d - (u+8) + 12).toByte()  // pointer to name
            r[a]   = 0xC0.toByte(); r[a+1] = 0x0C.toByte()
            r[a+2] = 0; r[a+3] = 1       // TYPE A
            r[a+4] = 0; r[a+5] = 1       // CLASS IN
            r[a+6] = 0; r[a+7] = 0; r[a+8] = 0; r[a+9] = 60   // TTL 60s
            r[a+10]= 0; r[a+11]= 4       // RDLENGTH
            r[a+12]= 0; r[a+13]= 0; r[a+14]= 0; r[a+15]= 0   // RDATA: 0.0.0.0

            return r
        } catch (_: Exception) { return null }
    }

    // ─── Helpers ──────────────────────────────────────────────────

    private fun parseDomain(data: ByteArray, dnsOff: Int, len: Int): String? {
        try {
            var pos = dnsOff + 12
            val parts = mutableListOf<String>()
            while (pos < len) {
                val n = data[pos].toInt() and 0xFF
                if (n == 0) break
                if (pos + n + 1 > len) break
                parts.add(String(data, pos + 1, n))
                pos += n + 1
            }
            return if (parts.isNotEmpty()) parts.joinToString(".").lowercase() else null
        } catch (_: Exception) { return null }
    }

    private fun isDomainBlocked(domain: String): Boolean {
        if (blockedDomains.contains(domain)) return true
        for (b in blockedDomains) { if (domain.endsWith(".$b")) return true }
        return false
    }

    /** Read unsigned 16-bit big-endian from byte array */
    private fun u16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off+1].toInt() and 0xFF)

    /** Internet checksum (RFC 1071) */
    private fun ipChecksum(data: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = off
        while (i < off + len - 1) {
            sum += ((data[i].toInt() and 0xFF) shl 8) or (data[i+1].toInt() and 0xFF)
            i += 2
        }
        if (len % 2 != 0) sum += (data[off + len - 1].toInt() and 0xFF) shl 8
        while ((sum shr 16) != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }

    // ─── Notification ────────────────────────────────────────────

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Cyvra Web Blocker", NotificationManager.IMPORTANCE_LOW)
            ch.description = "Active when website blocker is on"
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun createNotification(): Notification {
        val pi = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🛡️ Cyvra Web Blocker")
            .setContentText("Blocking ${blockedDomains.size} websites")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }
}
