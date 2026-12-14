package com.hortusapp.hortuslogbook.serialization

import com.hortusapp.hortuslogbook.constants.PeriodType
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

object PeriodTypeSerializer : KSerializer<PeriodType> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("PeriodType", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: PeriodType) {
        encoder.encodeString(value.storageKey)
    }

    override fun deserialize(decoder: Decoder): PeriodType {
        val value = decoder.decodeString()
        return PeriodType.fromStorageKey(value)
    }
}