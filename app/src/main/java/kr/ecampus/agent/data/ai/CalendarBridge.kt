package kr.ecampus.agent.data.ai

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import kr.ecampus.agent.data.model.StudyBlockEntity

object CalendarBridge {
    /** Opens Google Calendar / system calendar pre-filled with this ADHD study sprint block. */
    fun openInsertEvent(ctx: Context, block: StudyBlockEntity) {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, block.startEpochMs)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, block.endEpochMs)
            putExtra(CalendarContract.Events.TITLE, "⚡ ${block.title}")
            putExtra(
                CalendarContract.Events.DESCRIPTION,
                "Sejong Pulse (${block.courseName})\nEnergy Mode: ${block.energyLevel}\n2-min starter: ${block.microFirstStep}"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(intent) }
    }
}
