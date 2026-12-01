package ir.chameh.app.data.local.database.converters

import androidx.room.TypeConverter

/**
 * Centralized Room type converters prepared for structured columns in upcoming versions.
 */
class DatabaseConverters {

  @TypeConverter
  fun fromStringList(values: List<String>?): String? {
    if (values == null) return null
    if (values.isEmpty()) return ""
    return values.joinToString(separator = DELIMITER)
  }

  @TypeConverter
  fun toStringList(serialized: String?): List<String>? {
    if (serialized == null) return null
    if (serialized.isEmpty()) return emptyList()
    return serialized.split(DELIMITER)
  }

  private companion object {
    const val DELIMITER = "\u001F"
  }
}
