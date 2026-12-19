package me.rerere.rikkahub.maginid

import okhttp3.Interceptor
import okhttp3.Response

/** Public Supabase project URL and publishable key; neither is a provider credential. */
internal const val MAGIN_AI_PROXY_BASE_URL = "https://ykutypzblaanhvxzrmar.supabase.co/functions/v1/maginx-ai-proxy"
internal const val MAGIN_SUPABASE_PUBLISHABLE_KEY = "sb_publishable_AsnfV4X9pxGyUzEoa8h8yA_pJvjLh4W"

/** Adds the public Supabase project headers to requests routed through Magin X's proxy. */
internal class MaginAiProxyInstallInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        if (url.host != "ykutypzblaanhvxzrmar.supabase.co" ||
            !url.encodedPath.contains("/functions/v1/maginx-ai-proxy/")) {
            return chain.proceed(request)
        }
        return chain.proceed(
            request.newBuilder()
                // Supabase's function gateway requires the publishable key even with JWT checks off.
                .header("apikey", MAGIN_SUPABASE_PUBLISHABLE_KEY)
                .header("Authorization", "Bearer $MAGIN_SUPABASE_PUBLISHABLE_KEY")
                .build(),
        )
    }
}
