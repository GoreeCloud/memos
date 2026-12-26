package com.goreecloud.memos

import android.content.Context
import android.content.Intent
import android.net.Uri

/** The ways into Memos from outside: widgets, shortcuts, the tile and the small sheet. */
object Go {
    private const val PLACE = "com.goreecloud.memos"
    const val MEMO = "$PLACE.MEMO"
    const val ADD = "$PLACE.ADD"
    const val DRAFT = "$PLACE.DRAFT"
    const val WRITE = "$PLACE.WRITE"
    const val LIST = "$PLACE.LIST"

    /** The address makes every request different. Android would otherwise take two of them for the same. */
    private fun address(action: String, id: String?) = Uri.Builder().scheme("memos").authority(action.substringAfterLast('.').lowercase()).apply { id?.let(::appendPath) }.build()

    fun app(context: Context, action: String, id: String? = null): Intent =
        Intent(action, address(action, id), context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun sheet(context: Context, asList: Boolean): Intent = (if (asList) LIST else WRITE).let { Intent(it, address(it, null), context, QuickActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
}
