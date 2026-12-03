package com.PulseSync.ble

/**
 * Decodes standard Bluetooth SIG Heart Rate Measurement characteristic (UUID 0x2A37) packets.
 * RR intervals are encoded in units of 1/1024 seconds and converted to milliseconds.
 */
object HeartRateMeasurementParser {

    fun parse(data: ByteArray, timestampMs: Long = System.currentTimeMillis()): HeartRatePacket? {
        if (data.size < 2) return null

        val flags = data[0].toInt() and 0xFF
        val isUint16Bpm = (flags and 0x01) != 0
        val contactBits = (flags shr 1) and 0x03
        val sensorContact = contactBits != 2
        val energyExpendedPresent = (flags and 0x08) != 0
        val rrIntervalPresent = (flags and 0x10) != 0

        var offset = 1
        val bpm = if (isUint16Bpm) {
            if (data.size < offset + 2) return null
            val value = (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
            offset += 2
            value
        } else {
            val value = data[offset].toInt() and 0xFF
            offset += 1
            value
        }

        if (energyExpendedPresent) {
            if (data.size < offset + 2) return null
            offset += 2
        }

        val rrIntervals = mutableListOf<Float>()
        if (rrIntervalPresent) {
            while (offset + 1 < data.size) {
                val rawRr = (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
                offset += 2
                if (rawRr > 0) {
                    val rrMs = rawRr * (1000f / 1024f)
                    rrIntervals.add(rrMs)
                }
            }
        }

        return HeartRatePacket(
            bpm = bpm,
            rrIntervalsMs = rrIntervals,
            sensorContact = sensorContact,
            timestampMs = timestampMs
        )
    }
}
