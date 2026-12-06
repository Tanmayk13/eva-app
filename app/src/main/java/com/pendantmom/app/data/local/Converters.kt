package com.pendantmom.app.data.local

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.pendantmom.app.data.local.entity.MeetingStatus
import com.pendantmom.app.data.local.entity.RecordingMode

class Converters {
    private val gson = Gson()
    private val listType = object : TypeToken<List<String>>() {}.type

    @TypeConverter
    fun fromStringList(value: List<String>): String = gson.toJson(value)

    @TypeConverter
    fun toStringList(value: String): List<String> =
        if (value.isBlank()) emptyList() else gson.fromJson(value, listType)

    @TypeConverter
    fun fromMeetingStatus(status: MeetingStatus): String = status.name

    @TypeConverter
    fun toMeetingStatus(name: String): MeetingStatus = MeetingStatus.valueOf(name)

    @TypeConverter
    fun fromRecordingMode(mode: RecordingMode): String = mode.name

    @TypeConverter
    fun toRecordingMode(name: String): RecordingMode = RecordingMode.valueOf(name)
}
