package com.wxwuming.carmate.audio

import com.wxwuming.carmate.airplay.AirPlayCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioInputReceiverTest {
    private val key = ByteArray(32) { (it * 7 + 3).toByte() }

    private fun buildWirePacket(
        pcmLe: ByteArray,
        streamKey: ByteArray = key,
        nonceCounter: Long = 42L,
    ): ByteArray {
        val header = ByteArray(12) { it.toByte() }
        header[0] = 0x80.toByte()
        header[1] = 100.toByte()
        val aad = header.copyOfRange(4, 12)
        val wirePayload = AudioSender.bigEndianS16(pcmLe)
        val sealed = AirPlayCrypto.chachaSeal(streamKey, AirPlayCrypto.nonce64(nonceCounter), wirePayload, aad)
        val wire = ByteArray(12 + sealed.size + 8)
        header.copyInto(wire, 0)
        sealed.copyInto(wire, 12)
        for (i in 0 until 8) {
            wire[wire.size - 8 + i] = ((nonceCounter ushr (8 * i)) and 0xFF).toByte()
        }
        return wire
    }

    @Test
    fun openPacketDecryptsAndSwapsEndianBackToLittleEndian() {
        val original = byteArrayOf(0x12, 0x34, 0x56, 0x78, 0x9A.toByte(), 0xBC.toByte(), 0x00, 0xFF.toByte())
        val wire = buildWirePacket(original, nonceCounter = 0x0102030405060708L)
        val decoded = AudioInputReceiver.openPacket(wire, key)
        assertArrayEquals(original, decoded)
    }

    @Test
    fun openPacketRejectsTruncatedWrongKeyAndTamperedPackets() {
        assertNull(AudioInputReceiver.openPacket(ByteArray(36), key))

        val original = byteArrayOf(1, 2, 3, 4)
        val wire = buildWirePacket(original)
        val wrongKey = key.copyOf().apply { this[0] = (this[0].toInt() xor 0xFF).toByte() }
        assertNull(AudioInputReceiver.openPacket(wire, wrongKey))

        val tampered = wire.copyOf().apply { this[14] = (this[14].toInt() xor 0x01).toByte() }
        assertNull(AudioInputReceiver.openPacket(tampered, key))
    }
}
