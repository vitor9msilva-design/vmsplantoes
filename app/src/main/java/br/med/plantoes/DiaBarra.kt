package br.med.plantoes

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.view.View
import androidx.core.graphics.ColorUtils
import java.time.LocalDate

/**
 * As 24 horas de um dia numa barra: plantões (cor do hospital), sono, compromissos, descanso e, em verde, o tempo livre.
 * Marcas a cada 6 horas embaixo. Serve para ver de relance onde cabe estudo.
 */
class DiaBarra(ctx: Context, private val pal: Pal) : View(ctx) {
    data class Seg(val ini: Long, val fim: Long, val cor: Int)

    var dia: LocalDate = LocalDate.now()
    var segs: List<Seg> = emptyList()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private fun dpf(v: Float) = context.dpf(v)

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), dpf(40f).toInt())

    override fun onDraw(c: Canvas) {
        val ds = dia.ms(); val de = dia.plusDays(1).ms()
        val alt = dpf(22f); val raio = dpf(7f)
        r.set(0f, 0f, width.toFloat(), alt)
        p.color = pal.surface2; c.drawRoundRect(r, raio, raio, p)
        c.save()
        val clip = android.graphics.Path().apply { addRoundRect(RectF(0f, 0f, width.toFloat(), alt), raio, raio, android.graphics.Path.Direction.CW) }
        c.clipPath(clip)
        for (s in segs) {
            val a = maxOf(s.ini, ds); val b = minOf(s.fim, de)
            if (a >= b) continue
            r.set((a - ds).toFloat() / DAY * width, 0f, (b - ds).toFloat() / DAY * width, alt)
            p.color = s.cor; c.drawRect(r, p)
        }
        c.restore()
        tp.textSize = context.spf(10f); tp.color = pal.mute
        for (h in listOf(0, 6, 12, 18, 24)) {
            val x = h / 24f * width
            p.color = ColorUtils.setAlphaComponent(pal.ink, 40)
            if (h in 1..23) c.drawRect(x - dpf(0.5f), alt, x + dpf(0.5f), alt + dpf(4f), p)
            tp.textAlign = when (h) { 0 -> Paint.Align.LEFT; 24 -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
            c.drawText("%02dh".format(h), x, alt + dpf(16f), tp)
        }
    }
}
