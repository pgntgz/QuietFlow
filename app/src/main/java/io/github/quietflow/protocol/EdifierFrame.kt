package io.github.quietflow.protocol

import java.io.ByteArrayOutputStream

/**
 * Decoded Edifier RFCOMM control frame.
 *
 * Wire format:
 * `[Header(0xAA/0xBB)] [0xEC] [CMD] [LEN_HI] [LEN_LO] [PAYLOAD ^ xorKey] [SUM & 0xFF]`
 */
data class EdifierFrame(
    val header: Int,
    val cmd: Int,
    val payload: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EdifierFrame) return false
        return header == other.header && cmd == other.cmd && payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = header
        result = 31 * result + cmd
        result = 31 * result + payload.contentHashCode()
        return result
    }

    companion object {
        const val HEADER_TX = 0xAA
        const val HEADER_RX = 0xBB
        const val MAGIC = 0xEC
        const val XOR_KEY = 0xA5
        const val XOR_NONE = 0x00
        const val MIN_FRAME_SIZE = 6

        /**
         * Encodes a Host -> Headset command frame with optional XOR obfuscation and 8-bit sum checksum.
         */
        fun encode(
            cmd: Int,
            payload: ByteArray = ByteArray(0),
            header: Int = HEADER_TX,
            xorKey: Int = XOR_KEY,
        ): ByteArray {
            val len = payload.size
            val key = xorKey and 0xFF
            val out = ByteArray(MIN_FRAME_SIZE + len)
            out[0] = (header and 0xFF).toByte()
            out[1] = MAGIC.toByte()
            out[2] = (cmd and 0xFF).toByte()
            out[3] = ((len ushr 8) and 0xFF).toByte()
            out[4] = (len and 0xFF).toByte()
            for (i in payload.indices) {
                out[5 + i] = ((payload[i].toInt() and 0xFF) xor key).toByte()
            }
            var sum = 0
            for (i in 0 until 5 + len) {
                sum += out[i].toInt() and 0xFF
            }
            out[5 + len] = (sum and 0xFF).toByte()
            return out
        }
    }
}

/**
 * Incremental streaming parser for RFCOMM byte chunks that may split or coalesce multiple frames.
 */
class EdifierFrameParser(
    private val xorKey: Int = EdifierFrame.XOR_KEY,
) {
    private val buffer = ByteArrayOutputStream()

    fun feed(chunk: ByteArray, length: Int = chunk.size): List<EdifierFrame> {
        if (length > 0) {
            buffer.write(chunk, 0, length)
        }
        val data = buffer.toByteArray()
        val frames = mutableListOf<EdifierFrame>()
        val key = xorKey and 0xFF
        var offset = 0

        while (offset < data.size) {
            val header = data[offset].toInt() and 0xFF
            if (header != EdifierFrame.HEADER_RX && header != EdifierFrame.HEADER_TX) {
                offset++
                continue
            }
            if (offset + 1 >= data.size) break
            val magic = data[offset + 1].toInt() and 0xFF
            if (magic != EdifierFrame.MAGIC) {
                offset++
                continue
            }
            if (offset + 5 >= data.size) break

            val cmd = data[offset + 2].toInt() and 0xFF
            val payloadLen = ((data[offset + 3].toInt() and 0xFF) shl 8) or
                (data[offset + 4].toInt() and 0xFF)
            if (payloadLen > 1024) {
                offset++
                continue
            }
            val totalLen = EdifierFrame.MIN_FRAME_SIZE + payloadLen
            if (offset + totalLen > data.size) break

            var sum = 0
            for (i in 0 until 5 + payloadLen) {
                sum += data[offset + i].toInt() and 0xFF
            }
            val expectedChecksum = sum and 0xFF
            val actualChecksum = data[offset + 5 + payloadLen].toInt() and 0xFF
            if (expectedChecksum != actualChecksum) {
                offset++
                continue
            }

            val payload = ByteArray(payloadLen) { i ->
                ((data[offset + 5 + i].toInt() and 0xFF) xor key).toByte()
            }
            frames.add(EdifierFrame(header = header, cmd = cmd, payload = payload))
            offset += totalLen
        }

        buffer.reset()
        if (offset < data.size) {
            buffer.write(data, offset, data.size - offset)
        }
        return frames
    }

    fun reset() {
        buffer.reset()
    }
}
