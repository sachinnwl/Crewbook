package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `gst settings executive layout and bank fields round trip`() {
    val settings = com.example.data.model.GstSettings(
      defaultFirmId = "vedant",
      byFirm = mapOf(
        "vedant" to com.example.data.model.GstFirmSettings(
          firmId = "vedant",
          pdfTemplate = "executive",
          invoiceTheme = "warm_stone",
          bankAccountName = "VEDANT ENGINEERING SERVICES",
          bankAccountType = "CURRENT",
          signatureLabel = "AUTHORIZED SIGNATORY"
        )
      )
    )
    val parsed = com.example.util.GstTaxEngine.parseSettings(com.example.util.GstTaxEngine.serializeSettings(settings))
    val fs = parsed.byFirm["vedant"]!!
    org.junit.Assert.assertEquals("executive", fs.pdfTemplate)
    org.junit.Assert.assertEquals("warm_stone", fs.invoiceTheme)
    org.junit.Assert.assertEquals("VEDANT ENGINEERING SERVICES", fs.bankAccountName)
    org.junit.Assert.assertEquals("CURRENT", fs.bankAccountType)
    org.junit.Assert.assertEquals("AUTHORIZED SIGNATORY", fs.signatureLabel)
  }
}
