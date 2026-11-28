package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.PdfParserRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.File
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfParserRepositoryTest {

  @Test
  fun `extracts multi-page pdf text into structured json`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    PDFBoxResourceLoader.init(context)

    val pdfFile = File(context.cacheDir, "sample_report.pdf")
    PDDocument().use { doc ->
      val page1 = PDPage()
      doc.addPage(page1)
      PDPageContentStream(doc, page1).use { cs ->
        cs.beginText()
        cs.setFont(PDType1Font.HELVETICA, 12f)
        cs.newLineAtOffset(50f, 700f)
        cs.showText("Invoice Header Line")
        cs.newLineAtOffset(0f, -20f)
        cs.showText("Total Amount: 250.00")
        cs.endText()
      }

      val page2 = PDPage()
      doc.addPage(page2)
      PDPageContentStream(doc, page2).use { cs ->
        cs.beginText()
        cs.setFont(PDType1Font.HELVETICA, 12f)
        cs.newLineAtOffset(50f, 700f)
        cs.showText("Page Two Summary")
        cs.endText()
      }

      doc.save(pdfFile)
    }

    val repository = PdfParserRepository(context)
    val outcome = repository.extractPdfToJson(Uri.fromFile(pdfFile))
    assertTrue(outcome is PdfParserRepository.ParseOutcome.Success)

    val result = (outcome as PdfParserRepository.ParseOutcome.Success).result
    assertEquals("sample_report.pdf", result.fileName)
    assertEquals(2, result.totalPages)
    assertTrue(result.hasExtractableText)

    val parsedJson = JSONObject(result.structuredJson)
    assertEquals(2, parsedJson.getInt("totalPages"))
    val pages = parsedJson.getJSONArray("pages")
    assertEquals(2, pages.length())

    val firstPage = pages.getJSONObject(0)
    assertTrue(firstPage.getString("text").contains("Invoice Header Line"))
    assertTrue(firstPage.getString("text").contains("Total Amount: 250.00"))
    assertEquals(2, firstPage.getJSONArray("lines").length())

    val secondPage = pages.getJSONObject(1)
    assertTrue(secondPage.getString("text").contains("Page Two Summary"))

    pdfFile.delete()
  }

  @Test
  fun `rejects non-pdf file cleanly`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val textFile = File(context.cacheDir, "notes.txt")
    textFile.writeText("Hello plain text")

    val repository = PdfParserRepository(context)
    val outcome = repository.extractPdfToJson(Uri.fromFile(textFile))
    assertTrue(outcome is PdfParserRepository.ParseOutcome.Failure)
    val failure = outcome as PdfParserRepository.ParseOutcome.Failure
    assertEquals(PdfParserRepository.ErrorType.NOT_A_PDF, failure.errorType)

    textFile.delete()
  }
}
