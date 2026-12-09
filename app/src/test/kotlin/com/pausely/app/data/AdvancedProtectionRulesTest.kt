package com.pausely.app.data

import com.pausely.app.service.DnsPacket
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedProtectionRulesTest {

  @Test
  fun firstHealthReadIsABaselineAndLaterLossIsTampering() {
    val previous =
      ProtectionHealth(
        usageAccess = true,
        overlay = true,
        notifications = true,
        browserService = true,
        batteryExemption = true,
        deviceAdmin = true,
        notificationListener = true,
        dndAccess = true,
        vpnConsent = true,
      )
    val current =
      previous.copy(usageAccess = false, browserService = false, vpnConsent = false)

    assertTrue(AdvancedProtectionRules.lostPermissions(null, current).isEmpty())
    assertEquals(
      listOf(TamperKind.UsageAccess, TamperKind.BrowserService, TamperKind.VpnConsent),
      AdvancedProtectionRules.lostPermissions(previous, current),
    )
  }

  @Test
  fun tamperDetectionCoversNotificationDndAndVpnPermissions() {
    val previous =
      ProtectionHealth(
        notificationListener = true,
        dndAccess = true,
        vpnConsent = true,
      )
    val current = previous.copy(notificationListener = false, dndAccess = false, vpnConsent = false)

    assertEquals(
      listOf(TamperKind.NotificationListener, TamperKind.DndAccess, TamperKind.VpnConsent),
      AdvancedProtectionRules.lostPermissions(previous, current),
    )
  }

  @Test
  fun healthAndEventsRoundTripThroughStorageStrings() {
    val health =
      ProtectionHealth(
        usageAccess = true,
        overlay = false,
        notifications = true,
        browserService = true,
        batteryExemption = false,
        deviceAdmin = true,
        notificationListener = true,
        dndAccess = false,
        vpnConsent = true,
      )
    val events =
      listOf(
        TamperEvent(TamperKind.DeviceAdmin, 2_000L),
        TamperEvent(TamperKind.Overlay, 1_000L),
      )

    assertEquals(health, AdvancedProtectionRules.decodeHealth(AdvancedProtectionRules.encodeHealth(health)))
    assertEquals(events, AdvancedProtectionRules.decodeEvents(AdvancedProtectionRules.encodeEvents(events)))
  }

  @Test
  fun emergencyEndsAtTheChosenMinute() {
    assertTrue(AdvancedProtectionRules.emergencyActive(10_000L, 9_999L))
    assertFalse(AdvancedProtectionRules.emergencyActive(10_000L, 10_000L))
    assertEquals(10, AdvancedProtectionRules.EMERGENCY_MINUTES)
  }

  @Test
  fun dnsQueryIsParsedAndBlockedWithZeroAddress() {
    val query = dnsQuery("pornhub.com", type = 1)
    val question = DnsPacket.parseQuestion(query)
    assertNotNull(question)
    assertEquals("pornhub.com", question!!.name)
    assertEquals(1, question.type)

    val response = DnsPacket.blockedResponse(query, question)
    assertTrue(response[2].toInt() and 0x80 != 0) // QR
    assertTrue(response[3].toInt() and 0x80 != 0) // RA
    assertEquals(1, u16(response, 6)) // ANCOUNT
    assertTrue(response.takeLast(4).all { it.toInt() == 0 })
  }

  @Test
  fun udpDnsPacketIsTurnedIntoAnIpResponseForTheOriginalClient() {
    val query = dnsQuery("example.com", type = 1)
    val packet = ipv4UdpQuery(query, sourcePort = 49152)
    val parsed = DnsPacket.parseUdpQuery(packet)
    assertNotNull(parsed)
    val question = DnsPacket.parseQuestion(parsed!!.payload)!!
    assertEquals("example.com", question.name)

    val response = DnsPacket.buildUdpResponse(parsed, DnsPacket.blockedResponse(parsed.payload, question))
    assertEquals(0x45, response[0].toInt())
    assertEquals(17, response[9].toInt() and 0xFF)
    assertEquals(listOf(10, 111, 0, 2), response.sliceArray(12..15).map { it.toInt() and 0xFF })
    assertEquals(listOf(192, 168, 1, 50), response.sliceArray(16..19).map { it.toInt() and 0xFF })
    assertEquals(53, u16(response, 20))
    assertEquals(49152, u16(response, 22))
    assertTrue(response.size > 28)
  }

  @Test
  fun dnsPacketIgnoresNonDnsTraffic() {
    val packet = ipv4UdpQuery(ByteArray(10), sourcePort = 1000, destinationPort = 443)
    assertEquals(null, DnsPacket.parseUdpQuery(packet))
  }

  private fun dnsQuery(name: String, type: Int): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(0x12)
    out.write(0x34)
    out.write(0x01)
    out.write(0x00)
    out.write(0x00)
    out.write(0x01)
    out.write(0x00)
    out.write(0x00)
    out.write(0x00)
    out.write(0x00)
    out.write(0x00)
    out.write(0x00)
    name.split('.').forEach { label ->
      out.write(label.length)
      out.write(label.toByteArray(Charsets.US_ASCII))
    }
    out.write(0)
    out.write(type shr 8)
    out.write(type and 0xFF)
    out.write(0)
    out.write(1)
    return out.toByteArray()
  }

  private fun ipv4UdpQuery(
    dns: ByteArray,
    sourcePort: Int,
    destinationPort: Int = 53,
  ): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(0x45)
    out.write(0)
    out.write((20 + 8 + dns.size) shr 8)
    out.write((20 + 8 + dns.size) and 0xFF)
    out.write(0)
    out.write(0)
    out.write(0x40)
    out.write(0)
    out.write(64)
    out.write(17)
    out.write(0)
    out.write(0)
    out.write(byteArrayOf(192.toByte(), 168.toByte(), 1, 50))
    out.write(byteArrayOf(8, 8, 8, 8))
    out.write(sourcePort shr 8)
    out.write(sourcePort and 0xFF)
    out.write(destinationPort shr 8)
    out.write(destinationPort and 0xFF)
    out.write((8 + dns.size) shr 8)
    out.write((8 + dns.size) and 0xFF)
    out.write(0)
    out.write(0)
    out.write(dns)
    return out.toByteArray()
  }

  private fun u16(data: ByteArray, offset: Int): Int =
    ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
}
