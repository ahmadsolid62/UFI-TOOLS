package com.minikano.f50_sms

import android.content.Context
import com.minikano.f50_sms.configs.AppMeta
import com.minikano.f50_sms.modules.mainModule
import com.minikano.f50_sms.utils.KanoUtils
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs the actual UFI-TOOLS Ktor API locally on the phone.
 * Router-specific goform requests are proxied to the Wi-Fi gateway.
 */
class WebServer(
    private val context: Context,
    private val port: Int,
    gatewayIp: String
) {
    companion object {
        private val running = AtomicBoolean(false)
    }

    private val targetIp = gatewayIp.removePrefix("http://").removeSuffix("/")
    private val server by lazy {
        embeddedServer(CIO, port = port, host = "0.0.0.0") {
            mainModule(context.applicationContext, targetIp)
        }
    }

    fun start() {
        if (!running.compareAndSet(false, true)) {
            throw IllegalStateException("UFI-TOOLS backend is already running")
        }
        try {
            // Initialize the embedded backend's persistent token and preferences
            // before AppMeta and the authenticated API routes read them.
            KanoUtils.initSharedPerfs(context.applicationContext)
            AppMeta.init(context.applicationContext)
            server.start(wait = false)
        } catch (e: Exception) {
            running.set(false)
            throw e
        }
    }

    fun stop() {
        try {
            server.stop(1000, 2000)
        } finally {
            running.set(false)
        }
    }
}
