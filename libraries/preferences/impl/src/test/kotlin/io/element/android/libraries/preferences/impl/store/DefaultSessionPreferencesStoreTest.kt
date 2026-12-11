/*
 * Copyright (c) 2026 Element Creations Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.preferences.impl.store

import android.content.Context
import com.google.common.truth.Truth.assertThat
import io.element.android.libraries.matrix.api.core.UserId
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DefaultSessionPreferencesStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `sticker history survives reopening and stays isolated by account`() = runTest {
        val filesDir = temporaryFolder.newFolder()
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        every { context.filesDir } returns filesDir
        val alice = UserId("@alice:example.org")
        val bob = UserId("@bob:example.net")
        val sticker = "mxc://example.org/sticker"

        val firstJob = Job()
        try {
            val store = DefaultSessionPreferencesStore(context, alice, CoroutineScope(firstJob + Dispatchers.IO))
            store.recordRecentSticker(sticker)
            store.toggleFavouriteSticker(sticker)
        } finally {
            firstJob.cancelAndJoin()
        }

        val secondJob = Job()
        try {
            val scope = CoroutineScope(secondJob + Dispatchers.IO)
            val reopened = DefaultSessionPreferencesStore(context, alice, scope)
            val other = DefaultSessionPreferencesStore(context, bob, scope)
            assertThat(reopened.recentStickerUrls().first()).containsExactly(sticker)
            assertThat(reopened.favouriteStickerUrls().first()).containsExactly(sticker)
            assertThat(other.recentStickerUrls().first()).isEmpty()
            assertThat(other.favouriteStickerUrls().first()).isEmpty()
        } finally {
            secondJob.cancelAndJoin()
        }
    }
}
