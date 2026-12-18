package com.echayebc.callefil

import android.content.Context
import android.provider.CallLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CallLogEntry(
    val number: String,
    val name: String,
    val typeLabel: String,
    val formattedTime: String
)

object CallLogReader {
    fun readAllCalls(context: Context, limit: Int = 200): List<CallLogEntry> {
        val list = mutableListOf<CallLogEntry>()
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

        val projection = arrayOf(
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE
        )

        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)

                while (cursor.moveToNext() && list.size < limit) {
                    val number = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                    if (number.isBlank()) continue

                    val cachedName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    val name = cachedName?.takeIf { it.isNotBlank() }
                        ?: WhitelistStore.lookupContactName(context, number)
                        ?: "غير معروف"

                    val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else CallLog.Calls.INCOMING_TYPE
                    val typeLabel = when (type) {
                        CallLog.Calls.INCOMING_TYPE -> "واردة"
                        CallLog.Calls.OUTGOING_TYPE -> "صادرة"
                        CallLog.Calls.MISSED_TYPE -> "فائتة"
                        CallLog.Calls.REJECTED_TYPE -> "مرفوضة"
                        CallLog.Calls.BLOCKED_TYPE -> "محظورة"
                        else -> "أخرى"
                    }

                    val dateMillis = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    val timeText = if (dateMillis > 0L) formatter.format(Date(dateMillis)) else ""

                    list.add(
                        CallLogEntry(
                            number = number,
                            name = name,
                            typeLabel = typeLabel,
                            formattedTime = timeText
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }

        return list
    }
}
