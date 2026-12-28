package com.brivio.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.brivio.app.brivioApp
import com.brivio.app.data.BrivioRepository

@Composable
inline fun <reified VM : ViewModel> brivioViewModel(
    key: String? = null,
    crossinline create: (BrivioRepository) -> VM,
): VM {
    val repo = LocalContext.current.brivioApp.repository
    return viewModel(key = key, factory = viewModelFactory { initializer { create(repo) } })
}
