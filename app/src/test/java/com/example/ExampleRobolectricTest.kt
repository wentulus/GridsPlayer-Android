package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.PresetGridLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("GridsPlayer", appName)
  }

  @Test
  fun `verify preset grid layouts`() {
    assertEquals(1, PresetGridLayouts.Single.totalSlots)
    assertEquals(4, PresetGridLayouts.Grid2x2.totalSlots)
    assertEquals(9, PresetGridLayouts.Grid3x3.totalSlots)
    assertTrue(PresetGridLayouts.allPresets.size >= 8)
  }
}
