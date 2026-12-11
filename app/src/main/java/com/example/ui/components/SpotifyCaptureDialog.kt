/*
 * Adapted from Mochy-Music (https://github.com/realidkroo/Mochy-Music)
 * Copyright (C) Mochy-Music contributors
 * Modified and adapted for REVEN (2026-12)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details (root LICENSE file).
 */

package com.example.ui.components

import androidx.compose.runtime.Composable
import com.example.data.remote.ImportService

fun clearSpotifyWebSession() {
    clearServiceWebSession(ImportService.SPOTIFY)
}

@Composable
fun SpotifyCaptureDialog(
    onCaptureHeader: (name: String, value: String, url: String) -> Boolean,
    onCookiesUpdated: (String?) -> Boolean,
    onSessionCaptured: () -> Unit,
    onDismiss: () -> Unit,
) {
    ServiceCaptureDialog(
        service = ImportService.SPOTIFY,
        onCaptureHeader = { _, name, value, url -> onCaptureHeader(name, value, url) },
        onCookiesUpdated = { _, cookieString -> onCookiesUpdated(cookieString) },
        onSessionCaptured = { onSessionCaptured() },
        onDismiss = onDismiss,
    )
}
