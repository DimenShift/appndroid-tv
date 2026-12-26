package com.appndroid.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val store: StoreViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { if (store.kidMode) KidRoot(store) else StoreRoot(store) }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) store.lastKey = android.view.KeyEvent.keyCodeToString(event.keyCode)
        return super.dispatchKeyEvent(event)
    }

    // Atualiza a lista depois de instalar ou desinstalar.
    override fun onResume() {
        super.onResume()
        store.refreshInstalled()
    }
}
