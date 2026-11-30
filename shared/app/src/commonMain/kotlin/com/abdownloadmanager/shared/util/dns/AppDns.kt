package com.abdownloadmanager.shared.util.dns

import ir.amirab.util.singleEntryCache
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import okhttp3.internal.OkHttpInternalApi
import okhttp3.internal.platform.Platform
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException


class AppDns(
    private val parentClient: OkHttpClient,
    private val dnsOptionProvider: DnsOptionProvider
) : Dns {

    private var lastUsedDns = singleEntryCache<DNSOption, Dns>(
        threadSafe = true,
    )

    private val fallbackDns: Dns by lazy {
        createFallbackDns()
    }

    private fun getDelegate(option: DNSOption): Dns {
        return lastUsedDns.getOrCreate(option) {
            createDnsFromOptions(it)
        }
    }

    private fun shouldFallback(option: DNSOption): Boolean {
        // Never override an explicitly configured DoH server.
        return option === DNSOption.System
    }

    @OptIn(OkHttpInternalApi::class)
    private fun createDnsFromOptions(dnsOption: DNSOption): Dns {
        return when (dnsOption) {
            is DNSOption.DnsOverHttps -> DnsOverHttps.Builder()
                .client(parentClient)
                .url(dnsOption.url.toHttpUrl())
                .build()

            DNSOption.System -> Platform.get().systemDns
        }
    }

    @OptIn(OkHttpInternalApi::class)
    private fun createFallbackDns(): Dns {
        return DnsOverHttps.Builder()
            .client(parentClient)
            .url(DNSOption.FALLBACK_DOH_URL.toHttpUrl())
            // Bootstrap with literal IPs so even a broken system resolver can't
            // block the DoH request itself.
            .bootstrapDnsHosts(
                InetAddress.getByName("1.1.1.1"),
                InetAddress.getByName("1.0.0.1"),
            )
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val option = dnsOptionProvider.getDNSOption()
        return try {
            getDelegate(option).lookup(hostname)
        } catch (primaryError: UnknownHostException) {
            if (shouldFallback(option)) {
                try {
                    fallbackDns.lookup(hostname)
                } catch (fallbackError: IOException) {
                    // Best-effort only: keep the error the user's network produced.
                    throw primaryError
                }
            } else {
                throw primaryError
            }
        }
    }

    override fun newCall(request: Dns.Request): Dns.Call {
        val option = dnsOptionProvider.getDNSOption()
        val primaryCall = getDelegate(option).newCall(request)
        return if (shouldFallback(option)) {
            FallbackDnsCall(request, primaryCall, fallbackDns)
        } else {
            primaryCall
        }
    }

    /**
     * Async mirror of [Dns.Call]. Retries once with the built-in DoH resolver
     * when the system resolver reports an unknown host, without blocking
     * OkHttp's task runner threads.
     */
    private class FallbackDnsCall(
        override val request: Dns.Request,
        private val primary: Dns.Call,
        private val fallback: Dns,
    ) : Dns.Call {

        @Volatile
        private var canceled = false

        @Volatile
        private var fallbackCall: Dns.Call? = null

        override fun enqueue(callback: Dns.Callback) {
            primary.enqueue(object : Dns.Callback {
                override fun onRecords(
                    call: Dns.Call,
                    successful: Boolean,
                    records: List<Dns.Record>,
                ) {
                    callback.onRecords(this@FallbackDnsCall, successful, records)
                }

                override fun onFailure(call: Dns.Call, primaryError: IOException) {
                    if (!canceled && primaryError is UnknownHostException) {
                        val retry = fallback.newCall(request)
                        fallbackCall = retry
                        retry.enqueue(object : Dns.Callback {
                            override fun onRecords(
                                call: Dns.Call,
                                successful: Boolean,
                                records: List<Dns.Record>,
                            ) {
                                callback.onRecords(this@FallbackDnsCall, successful, records)
                            }

                            override fun onFailure(call: Dns.Call, fallbackError: IOException) {
                                // Keep the original failure; the retry was best-effort.
                                callback.onFailure(this@FallbackDnsCall, primaryError)
                            }
                        })
                    } else {
                        callback.onFailure(this@FallbackDnsCall, primaryError)
                    }
                }
            })
        }

        override fun cancel() {
            canceled = true
            primary.cancel()
            fallbackCall?.cancel()
        }

        override fun isCanceled(): Boolean {
            return canceled || primary.isCanceled() || fallbackCall?.isCanceled() == true
        }
    }
}
