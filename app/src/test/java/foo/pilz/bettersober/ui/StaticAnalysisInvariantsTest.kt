package foo.pilz.bettersober.ui

import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.w3c.dom.Element

class StaticAnalysisInvariantsTest {
  @Test
  fun manifestAndNetworkConfigKeepDataOffline() {
    val factory =
        DocumentBuilderFactory.newInstance().apply {
          setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
          setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
          isXIncludeAware = false
          isExpandEntityReferences = false
        }
    val parser = factory.newDocumentBuilder()
    val manifest = parser.parse(File("src/main/AndroidManifest.xml"))
    val app = manifest.getElementsByTagName("application").item(0) as Element
    assertEquals("false", app.getAttribute("android:allowBackup"))
    assertEquals("false", app.getAttribute("android:usesCleartextTraffic"))
    val permissions = manifest.getElementsByTagName("uses-permission")
    for (i in 0 until permissions.length) {
      val node = permissions.item(i) as Element
      if (node.getAttribute("tools:node") != "remove")
          assertFalse(
              node.getAttribute("android:name") in
                  listOf("android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE")
          )
    }
    val network = parser.parse(File("src/main/res/xml/network_security_config.xml"))
    assertEquals(0, network.getElementsByTagName("domain-config").length)
    assertEquals(
        "false",
        (network.getElementsByTagName("base-config").item(0) as Element).getAttribute(
            "cleartextTrafficPermitted"
        ),
    )
  }
}
