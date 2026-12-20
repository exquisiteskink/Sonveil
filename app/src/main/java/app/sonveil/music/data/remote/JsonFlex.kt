package app.sonveil.music.data.remote

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.JsonTransformingSerializer

object FlexibleStringSerializer : KSerializer<String> {
    override val descriptor = PrimitiveSerialDescriptor("FlexString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val element = (decoder as JsonDecoder).decodeJsonElement()
        return when (element) {
            JsonNull -> ""
            is JsonPrimitive -> element.content
            else -> element.toString()
        }
    }

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }
}

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
object FlexibleStringOrNullSerializer : KSerializer<String?> {
    override val descriptor = PrimitiveSerialDescriptor("FlexStringNull", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String? {
        val element = (decoder as JsonDecoder).decodeJsonElement()
        return when (element) {
            JsonNull -> null
            is JsonPrimitive -> element.content.ifBlank { null }
            else -> null
        }
    }

    override fun serialize(encoder: Encoder, value: String?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(value)
    }
}

/**
 * OpenSubsonic `ItemDate` fields (`releaseDate` / `originalReleaseDate`) are JSON objects
 * `{year, month, day}`, while older servers and persisted snapshots may use the string form.
 * Normalize both to an ISO-like string for album identity and grouping comparisons.
 */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
object FlexibleDateStringSerializer : KSerializer<String?> {
    override val descriptor = PrimitiveSerialDescriptor("FlexDateString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String? {
        val element = (decoder as JsonDecoder).decodeJsonElement()
        return when (element) {
            JsonNull -> null
            is JsonPrimitive -> element.content.ifBlank { null }
            is JsonObject -> {
                val year = (element["year"] as? JsonPrimitive)?.intOrNull
                if (year == null || year <= 0) return null
                val month = (element["month"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..12 }
                if (month == null) return year.toString()
                val day = (element["day"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..31 }
                if (day == null) return "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}"
                "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
            }
            else -> null
        }
    }

    override fun serialize(encoder: Encoder, value: String?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(value)
    }
}

open class FlexListSerializer<T>(element: KSerializer<T>) :
    JsonTransformingSerializer<List<T>>(ListSerializer(element)) {
    override fun transformDeserialize(element: JsonElement): JsonElement = when (element) {
        is JsonArray -> element
        JsonNull -> JsonArray(emptyList())
        else -> JsonArray(listOf(element))
    }
}
