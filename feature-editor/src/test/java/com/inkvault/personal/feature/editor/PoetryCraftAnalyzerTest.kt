package com.inkvault.personal.feature.editor

import com.inkvault.personal.core.common.model.DocumentBlockNode
import com.inkvault.personal.core.common.model.DocumentBlockType
import com.inkvault.personal.core.common.model.ParagraphDirection
import com.inkvault.personal.core.common.model.RichDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PoetryCraftAnalyzerTest {

  @Test
  fun analyzeDetectsBilingualLinesStanzasSyllablesAndRhymeRefrain() {
    val doc =
      RichDocument(
        blocks =
          listOf(
            DocumentBlockNode(
              id = "h1",
              type = DocumentBlockType.HEADING,
              text = "Ghazal Title",
            ),
            DocumentBlockNode(
              id = "p1",
              type = DocumentBlockType.PARAGRAPH,
              text = "دلِ ناداں تجھے ہوا کیا ہے\nآخر اس درد کی دوا کیا ہے",
              direction = ParagraphDirection.RTL,
            ),
            DocumentBlockNode(
              id = "p2",
              type = DocumentBlockType.PARAGRAPH,
              text = "Silent lanterns softly glow\nAcross the river far below",
              direction = ParagraphDirection.LTR,
            ),
          )
      )

    val result = PoetryCraftAnalyzer.analyze(doc)
    assertEquals(2, result.stanzaCount)
    assertEquals(4, result.lineStats.size)
    assertTrue(result.lineStats[0].isUrduScript)
    assertTrue(result.lineStats[0].measureUnits > 10)
    assertTrue(!result.lineStats[2].isUrduScript)
    assertTrue(result.lineStats[2].measureUnits >= 6)
    assertTrue(result.rhymeClusters.any { it.ending == "ہے" && it.lineNumbers == listOf(1, 2) })
  }
}
