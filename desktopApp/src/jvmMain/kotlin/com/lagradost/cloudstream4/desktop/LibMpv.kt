package com.lagradost.cloudstream4.desktop

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference

fun interface RenderUpdateCallback : Callback {
    fun invoke(callbackCtx: Pointer?)
}

/** JNA mapping of the libmpv client + render APIs used by the embedded player. */
interface MpvLibrary : Library {
    fun mpv_create(): Pointer?
    fun mpv_initialize(ctx: Pointer): Int
    fun mpv_terminate_destroy(ctx: Pointer)
    fun mpv_set_option_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_set_property_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_get_property(ctx: Pointer, name: String, format: Int, data: Pointer): Int
    fun mpv_command(ctx: Pointer, args: Pointer): Int
    fun mpv_request_log_messages(ctx: Pointer, minLevel: String): Int
    fun mpv_error_string(error: Int): String?
    fun mpv_wait_event(ctx: Pointer, timeout: Double): Pointer?
    fun mpv_render_context_create(res: PointerByReference, ctx: Pointer, params: Pointer): Int
    fun mpv_render_context_set_update_callback(
        ctx: Pointer,
        callback: RenderUpdateCallback?,
        callbackCtx: Pointer?,
    )

    fun mpv_render_context_update(ctx: Pointer): Long
    fun mpv_render_context_render(ctx: Pointer, params: Pointer): Int
    fun mpv_render_context_report_swap(ctx: Pointer)
    fun mpv_render_context_free(ctx: Pointer)
}

private interface CLibrary : Library {
    fun setlocale(category: Int, locale: String): String?
}

object LibMpv {
    private const val LC_NUMERIC = 1

    private val loaded: MpvLibrary? by lazy {
        runCatching {
            // libmpv refuses to create a client unless LC_NUMERIC is "C".
            runCatching {
                val c = Native.load(Platform.C_LIBRARY_NAME, CLibrary::class.java) as CLibrary
                c.setlocale(LC_NUMERIC, "C")
            }
            Native.load("mpv", MpvLibrary::class.java) as MpvLibrary
        }.getOrNull()
    }

    val isAvailable: Boolean get() = loaded != null

    fun libraryOrThrow(): MpvLibrary = loaded
        ?: throw IllegalStateException("libmpv is not available (install mpv / libmpv.so)")
}
