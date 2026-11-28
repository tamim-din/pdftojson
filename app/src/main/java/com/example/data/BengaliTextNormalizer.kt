package com.example.data

object BengaliTextNormalizer {

  private const val BENGALI_CONSONANT_CLASS = "\u0995-\u09B9\u09DC\u09DD\u09DF"
  private const val BENGALI_VIRAMA = '\u09CD'
  private const val PRE_BASE_MATRAS = "\u09BF\u09C7\u09C8"

  // Detects pre-base Bengali matras appearing in impossible logical positions:
  // at start of text/word or directly after whitespace, punctuation, ASCII, vowels, or other matras.
  private val VISUAL_ORDER_INDICATOR_REGEX =
    Regex("""(?:^|[\s\p{P}0-9A-Za-z\u0985-\u0994\u09BE-\u09CC\u09D7\u0981-\u0983\u0000])[$PRE_BASE_MATRAS]""")

  // Matches a pre-base matra (ি, ে, ৈ) followed by a Bengali consonant cluster (including nukta/virama conjuncts).
  private val PRE_BASE_MATRA_CLUSTER_REGEX =
    Regex(
      """([$PRE_BASE_MATRAS])((?:[$BENGALI_CONSONANT_CLASS]\u09BC?)(?:$BENGALI_VIRAMA[$BENGALI_CONSONANT_CLASS]\u09BC?)*)"""
    )

  fun hasCorruptedGlyphs(text: String): Boolean {
    for (ch in text) {
      if (ch == '\u0000' || ch == '\uFFFD') return true
      if (ch < ' ' && ch != '\n' && ch != '\r' && ch != '\t') return true
    }
    return false
  }

  fun hasVisualOrderBengali(text: String): Boolean {
    if (text.none { it in '\u0980'..'\u09FF' }) return false
    return VISUAL_ORDER_INDICATOR_REGEX.containsMatchIn(text)
  }

  fun needsVisualOcr(text: String): Boolean {
    if (text.isBlank()) return true
    if (hasCorruptedGlyphs(text)) return true
    if (hasVisualOrderBengali(text)) return true
    return false
  }

  /**
   * Repairs visual-order Bengali matras when falling back to raw PDF text.
   */
  fun repairOfflineFallback(raw: String): String {
    var result = raw.replace("\u0000", "").replace("\uFFFD", "")
    if (hasVisualOrderBengali(result)) {
      result =
        PRE_BASE_MATRA_CLUSTER_REGEX.replace(result) { match ->
          val matra = match.groupValues[1]
          val cluster = match.groupValues[2]
          "$cluster$matra"
        }
      // Merge split two-part Bengali vowel signs: ে + া -> ো and ে + ৗ -> ৌ
      result = result.replace("\u09C7\u09BE", "\u09CB")
      result = result.replace("\u09C7\u09D7", "\u09CC")
    }
    return result
  }

  fun normalizeCleanOcrText(raw: String): String {
    return raw
      .replace("\r\n", "\n")
      .replace('\r', '\n')
      .replace("\u0000", "")
      .replace("\uFFFD", "")
  }
}
