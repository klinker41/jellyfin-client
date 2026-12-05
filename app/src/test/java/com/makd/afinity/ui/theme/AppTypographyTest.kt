package com.makd.afinity.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class AppTypographyTest {

    @Test
    fun `AppTypography uses GoogleSansFlex across text styles`() {
        assertEquals(GoogleSansFlex, AppTypography.displayLarge.fontFamily)
        assertEquals(GoogleSansFlex, AppTypography.headlineMedium.fontFamily)
        assertEquals(GoogleSansFlex, AppTypography.titleMedium.fontFamily)
        assertEquals(GoogleSansFlex, AppTypography.bodyLarge.fontFamily)
        assertEquals(GoogleSansFlex, AppTypography.labelSmall.fontFamily)
    }
}
