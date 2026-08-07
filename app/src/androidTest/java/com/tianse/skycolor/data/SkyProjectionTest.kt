package com.tianse.skycolor.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class SkyProjectionTest {

    @Test
    fun horizonCardinalDirectionsMapToExpectedHorizontalPositions() {
        assertEquals(0f, SkyProjection.normalize(90.0, 0.0).x, 0.0001f)
        assertEquals(0.5f, SkyProjection.normalize(180.0, 0.0).x, 0.0001f)
        assertEquals(1f, SkyProjection.normalize(270.0, 0.0).x, 0.0001f)
    }

    @Test
    fun dueSouthStaysOnCenterAxisAtEveryElevation() {
        listOf(0.0, 30.0, 60.0, 89.0).forEach { elevation ->
            assertEquals(0.5f, SkyProjection.normalize(180.0, elevation).x, 0.0001f)
        }
    }

    @Test
    fun highSunMovesLessHorizontallyThanLowSunAtSameAzimuth() {
        val lowDisplacement = abs(SkyProjection.normalize(150.0, 10.0).x - 0.5f)
        val highDisplacement = abs(SkyProjection.normalize(150.0, 80.0).x - 0.5f)
        assertTrue(highDisplacement < lowDisplacement * 0.25f)
    }

    @Test
    fun highSunRemainsNearCenterAcrossSolarNoon() {
        val beforeNoon = SkyProjection.normalize(150.0, 80.0).x
        val afterNoon = SkyProjection.normalize(210.0, 80.0).x
        assertTrue(beforeNoon in 0.45f..0.5f)
        assertTrue(afterNoon in 0.5f..0.55f)
    }
}
