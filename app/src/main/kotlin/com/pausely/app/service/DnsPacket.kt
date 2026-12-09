package com.pausely.app.service

import java.io.ByteArrayOutputStream

/**
 * DNS على مستوى UDP/IPv4، من غير مكتبات شبكة: بنقرأ سؤال DNS من نفق الـVPN،
 * ونبني رد 0.0.0.0 للموقع المحجوب أو نغلّف رد الـupstream في باكت IP/UDP.
 *
 * IPv6 وDoH/TCP خارج النطاق حاليًا؛ الواجهة بتشرح الحدود دي للمستخدم.
 */
data class DnsQuestion(val name: String, val type: Int, val endOffset: Int)

data class UdpDnsQuery(
  val sourceIp: ByteArray,
  val sourcePort: Int,
  val payload: ByteArray,
)

object DnsPacket {

  private const val DNS_PORT = 53

  fun parseUdpQuery(packet: ByteArray): UdpDnsQuery? {
    if (packet.size < 28) return null
    val versionAndHeader = packet[0].toInt() and 0xFF
    if (versionAndHeader ushr 4 != 4) return null
    val headerLength = (versionAndHeader and 0x0F) * 4
    if (headerLength < 20 || packet.size < headerLength + 8) return null
    if ((packet[9].toInt() and 0xFF) != 17) return null

    // Fragmented packets: بنتجاهلها بدل ما نبني رد ناقص.
    val flagsAndFragment = readU16(packet, 6)
    if (flagsAndFragment and 0x1FFF != 0) return null

    val udpOffset = headerLength
    val destinationPort = readU16(packet, udpOffset + 2)
    if (destinationPort != DNS_PORT) return null
    val udpLength = readU16(packet, udpOffset + 4).coerceAtMost(packet.size - udpOffset)
    if (udpLength <= 8) return null
    val payload = packet.copyOfRange(udpOffset + 8, udpOffset + udpLength)
    val sourceIp = packet.copyOfRange(12, 16)
    return UdpDnsQuery(sourceIp, readU16(packet, udpOffset), payload)
  }

  fun parseQuestion(payload: ByteArray): DnsQuestion? {
    if (payload.size < 12) return null
    if (readU16(payload, 4) < 1) return null
    if ((payload[2].toInt() and 0x80) != 0) return null

    var offset = 12
    val labels = mutableListOf<String>()
    var steps = 0
    while (offset < payload.size && steps++ < 64) {
      val length = payload[offset].toInt() and 0xFF
      offset++
      if (length == 0) {
        if (offset + 4 > payload.size) return null
        val type = readU16(payload, offset)
        return DnsQuestion(labels.joinToString("."), type, offset + 4)
      }
      // pointers/compression مش متوقعة في سؤال، والأمان إننا نرفضها.
      if (length and 0xC0 != 0 || length > 63 || offset + length > payload.size) return null
      labels += String(payload, offset, length, Charsets.US_ASCII)
      offset += length
    }
    return null
  }

  fun isBlockedName(
    question: DnsQuestion,
    blocked: (String) -> Boolean,
  ): Boolean {
    val name = question.name.lowercase().trimEnd('.')
    if (name.isBlank()) return false
    return blocked(name)
  }

  /** رد NOERROR مع 0.0.0.0/:: للموقع المحجوب. */
  fun blockedResponse(query: ByteArray, question: DnsQuestion): ByteArray {
    val hasAnswer = question.type == TYPE_A || question.type == TYPE_AAAA
    val header = query.copyOfRange(0, 12)
    header[2] = (header[2].toInt() or 0x80).toByte() // QR
    header[3] = (header[3].toInt() or 0x80).toByte() // RA
    writeU16(header, 6, if (hasAnswer) 1 else 0)
    writeU16(header, 8, 0)
    writeU16(header, 10, 0)

    val questionBytes = query.copyOfRange(12, question.endOffset.coerceAtMost(query.size))
    val answer =
      if (hasAnswer) {
        ByteArrayOutputStream().apply {
          writeU16(0xC00C)
          writeU16(question.type)
          writeU16(1)
          writeU32(60)
          writeU16(if (question.type == TYPE_A) 4 else 16)
          write(ByteArray(if (question.type == TYPE_A) 4 else 16))
        }.toByteArray()
      } else {
        ByteArray(0)
      }
    return header + questionBytes + answer
  }

  /** يلفّ رد DNS (من upstream) في IP/UDP ويعيده للجهاز اللي سأل. */
  fun buildUdpResponse(query: UdpDnsQuery, dnsResponse: ByteArray): ByteArray {
    val totalLength = 20 + 8 + dnsResponse.size
    val packet = ByteArray(totalLength)
    packet[0] = 0x45
    writeU16(packet, 2, totalLength)
    writeU16(packet, 4, 0)
    writeU16(packet, 6, 0x4000)
    packet[8] = 64
    packet[9] = 17
    writeU16(packet, 10, 0)
    DNS_SERVER_IP.forEachIndexed { index, byte -> packet[12 + index] = byte }
    query.sourceIp.copyInto(packet, 16, 0, 4)
    writeU16(packet, 10, checksum(packet, 0, 20))

    val udp = 20
    writeU16(packet, udp, DNS_PORT)
    writeU16(packet, udp + 2, query.sourcePort)
    writeU16(packet, udp + 4, 8 + dnsResponse.size)
    writeU16(packet, udp + 6, 0)
    dnsResponse.copyInto(packet, udp + 8)
    return packet
  }

  private fun checksum(data: ByteArray, offset: Int, length: Int): Int {
    var sum = 0
    var i = offset
    while (i < offset + length) {
      sum +=
        if (i + 1 < data.size) readU16(data, i)
        else ((data[i].toInt() and 0xFF) shl 8)
      i += 2
    }
    while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
    return sum.inv() and 0xFFFF
  }

  private fun readU16(data: ByteArray, offset: Int): Int =
    ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

  private fun writeU16(data: ByteArray, offset: Int, value: Int) {
    data[offset] = ((value shr 8) and 0xFF).toByte()
    data[offset + 1] = (value and 0xFF).toByte()
  }

  private fun ByteArrayOutputStream.writeU16(value: Int) {
    write((value shr 8) and 0xFF)
    write(value and 0xFF)
  }

  private fun ByteArrayOutputStream.writeU32(value: Long) {
    write(((value shr 24) and 0xFF).toInt())
    write(((value shr 16) and 0xFF).toInt())
    write(((value shr 8) and 0xFF).toInt())
    write((value and 0xFF).toInt())
  }

  val DNS_SERVER_IP = byteArrayOf(10, 111, 0, 2)
  private const val TYPE_A = 1
  private const val TYPE_AAAA = 28
}
