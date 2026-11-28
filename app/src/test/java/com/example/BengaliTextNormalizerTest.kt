package com.example

import com.example.data.BengaliTextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BengaliTextNormalizerTest {

  @Test
  fun `detects corrupted nul bytes and visual order bengali`() {
    assertTrue(BengaliTextNormalizer.needsVisualOcr("জাতীয় পিরিচিত তথ\u0000"))
    assertTrue(BengaliTextNormalizer.needsVisualOcr("িপন নম্বর 2003"))
    assertTrue(BengaliTextNormalizer.needsVisualOcr("ছািব্বর"))
    assertFalse(BengaliTextNormalizer.needsVisualOcr("জাতীয় পরিচিতি তথ্য"))
    assertFalse(BengaliTextNormalizer.needsVisualOcr("Plain English PDF text"))
  }

  @Test
  fun `repairs visual order bengali matras cleanly in offline fallback`() {
    assertEquals("জাতীয় পরিচিতি ও পিন", BengaliTextNormalizer.repairOfflineFallback("জাতীয় পিরিচিত ও িপন"))
    assertEquals("পিন নম্বর", BengaliTextNormalizer.repairOfflineFallback("িপন নম্বর"))
    assertEquals("ছাব্বির", BengaliTextNormalizer.repairOfflineFallback("ছািব্বর"))
    assertEquals("পিন নম্বর, উপজেলা", BengaliTextNormalizer.repairOfflineFallback("িপন নম্বর, উপেজলা"))
    assertEquals("ইংরেজি", BengaliTextNormalizer.repairOfflineFallback("ইংেরিজ"))
    assertEquals("তারিখ", BengaliTextNormalizer.repairOfflineFallback("তািরখ"))
    assertEquals("বিভাগ", BengaliTextNormalizer.repairOfflineFallback("িবভাগ"))
    assertEquals("এনআইডি", BengaliTextNormalizer.repairOfflineFallback("এনআইিড"))
    assertEquals("জাতীয় পরিচিতি তথ্য", BengaliTextNormalizer.repairOfflineFallback("জাতীয় পরিচিতি তথ্য"))
  }
}
