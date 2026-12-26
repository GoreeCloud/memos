package com.goreecloud.memos

import android.app.Application
import com.goreecloud.memos.data.ChoiceStore
import com.goreecloud.memos.data.MemoStore

/** One store for the whole app, so that a widget and the board never write past each other. */
class MemosApp : Application() {
    val store by lazy { MemoStore(this) }
    val choices by lazy { ChoiceStore(this) }
}
