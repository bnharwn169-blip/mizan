package com.yazan.core.routing

import com.yazan.core.config.YazanProviderType
import com.yazan.core.config.YazanProxyConfig
import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy

/**
 * Smart proxy helper: routes only geo-blocked providers (e.g. Gemini, OpenAI, Anthropic)
 * through HTTP/SOCKS5 while keeping open providers (OpenRouter, DeepSeek, Groq) direct & fast.
 */
object SmartProxy {
    fun resolveProxy(proxyConfig: YazanProxyConfig, provider: YazanProviderType): Proxy {
        if (!proxyConfig.enabled || proxyConfig.host.isBlank() || proxyConfig.port !in 1..65535) {
            return Proxy.NO_PROXY
        }
        if (proxyConfig.smartRoutingOnlyBlocked && !provider.needsProxyInYemen) {
            return Proxy.NO_PROXY
        }
        if (proxyConfig.username.isNotBlank()) {
            Authenticator.setDefault(object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication {
                    return PasswordAuthentication(proxyConfig.username, proxyConfig.password.toCharArray())
                }
            })
        }
        val type = if (proxyConfig.protocol.equals("SOCKS5", ignoreCase = true)) {
            Proxy.Type.SOCKS
        } else {
            Proxy.Type.HTTP
        }
        return Proxy(type, InetSocketAddress(proxyConfig.host, proxyConfig.port))
    }
}
