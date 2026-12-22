package com.assanai.zeldatranslator

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

/** กรอบที่ผู้ใช้ลากครอบกล่องข้อความ เก็บเป็นสัดส่วน 0..1 ของพื้นที่กล้อง */
class RegionView(context: Context) : View(context) {
    private val prefs = context.getSharedPreferences("region", Context.MODE_PRIVATE)
    val region = RectF(
        prefs.getFloat("l", 0.15f), prefs.getFloat("t", 0.60f),
        prefs.getFloat("r", 0.85f), prefs.getFloat("b", 0.90f)
    )
    private val previous = RectF()
    private var startX = 0f
    private var startY = 0f
    private val border = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.YELLOW
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(
            region.left * width, region.top * height,
            region.right * width, region.bottom * height, border
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = (event.x / width).coerceIn(0f, 1f)
        val y = (event.y / height).coerceIn(0f, 1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { previous.set(region); startX = x; startY = y }
            MotionEvent.ACTION_MOVE -> {
                region.set(min(startX, x), min(startY, y), max(startX, x), max(startY, y))
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // แตะเฉยๆ หรือลากเล็กเกินไป ให้คงกรอบเดิม
                if (region.width() < 0.08f || region.height() < 0.05f) region.set(previous)
                prefs.edit().putFloat("l", region.left).putFloat("t", region.top)
                    .putFloat("r", region.right).putFloat("b", region.bottom).apply()
                invalidate()
            }
        }
        return true
    }
}
