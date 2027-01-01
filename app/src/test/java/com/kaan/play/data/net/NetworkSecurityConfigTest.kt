package com.kaan.play.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.xml.parsers.DocumentBuilderFactory

/** Eklenen kök sertifikalar resmî olanlar mı ve sistem denetimi gevşetilmeden mi ekleniyor? */
class NetworkSecurityConfigTest {

    private val res = File("src/main/res")

    private fun certificate(name: String): X509Certificate =
        File(res, "raw/$name.pem").inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate }

    private fun sha256(cert: X509Certificate) =
        MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02x".format(it) }

    @Test
    fun bundledRootsAreTheOfficialIsrgRoots() {
        assertEquals("96bcec06264976f37460779acf28c5a7cfe8a3c0aae11a8ffcee05c0bddf08c6", sha256(certificate("isrg_root_x1")))
        assertEquals("69729b8e15a86efc177a57afb7171dfc64add28c2fca8cf1507e34453ccb1470", sha256(certificate("isrg_root_x2")))
        for (name in listOf("isrg_root_x1", "isrg_root_x2")) certificate(name).let { it.verify(it.publicKey) }
    }

    @Test
    fun systemRootsStayAndOnlyTheIsrgRootsAreAdded() {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, "xml/network_security_config.xml"))
        val nodes = doc.getElementsByTagName("certificates")
        val sources = (0 until nodes.length).map { nodes.item(it).attributes.getNamedItem("src").nodeValue }
        assertEquals(listOf("system", "@raw/isrg_root_x1", "@raw/isrg_root_x2"), sources)
        for (tag in listOf("debug-overrides", "domain-config")) assertEquals(0, doc.getElementsByTagName(tag).length)
        assertTrue(File("src/main/AndroidManifest.xml").readText().contains("android:networkSecurityConfig=\"@xml/network_security_config\""))
    }
}
