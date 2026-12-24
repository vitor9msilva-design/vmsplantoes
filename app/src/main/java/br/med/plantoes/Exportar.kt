package br.med.plantoes

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import java.time.format.DateTimeFormatter

/**
 * Exporta as horas livres (já sem plantões, descanso, sono e compromissos) para alimentar um app de estudos:
 * PDF para ler, CSV para planilha e .ics para importar como agenda.
 */
object Exportar {
    /** Blocos livres de [de] a [ate], divididos por dia, com o tamanho mínimo escolhido em Horas livres. */
    fun blocos(d: Dados, de: Long, ate: Long): List<Janela> =
        Livre.porDia(Livre.janelas(d.ativos, de, ate, d.descansoMin, d.extras(de - DAY, ate + DAY)))
            .filter { it.min >= d.minLivreH * 60L }

    private fun fimTxt(j: Janela): String {
        val f = j.fim.ldt()
        return if (f.hour == 0 && f.minute == 0 && f.toLocalDate() != j.ini.ldt().toLocalDate()) "24:00" else hm(j.fim)
    }

    /** Planilha: uma linha por bloco. Ponto e vírgula e vírgula decimal (padrão brasileiro). */
    fun csv(bs: List<Janela>): String {
        val sb = StringBuilder("\uFEFF")
        sb.append("Data;Dia da semana;Início;Fim;Minutos;Horas\n")
        for (j in bs) {
            val l = j.ini.ldt()
            val dia = l.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, PT)
            sb.append("%02d/%02d/%04d;%s;%s;%s;%d;%s\n".format(l.dayOfMonth, l.monthValue, l.year, dia, hm(j.ini), fimTxt(j), j.min,
                "%.2f".format(java.util.Locale.US, j.min / 60.0).replace(".", ",")))
        }
        sb.append(";;;Total;${bs.sumOf { it.min }};${"%.2f".format(java.util.Locale.US, bs.sumOf { it.min } / 60.0).replace(".", ",")}\n")
        return sb.toString()
    }

    /** Calendário: cada bloco vira um evento "Livre para estudo" no horário local. */
    fun ics(bs: List<Janela>): String {
        val f = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
        val agora = java.time.LocalDateTime.now().format(f)
        val sb = StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Plantoes//Horas livres//PT\r\nCALSCALE:GREGORIAN\r\nX-WR-CALNAME:Horas livres\r\n")
        for (j in bs) {
            sb.append("BEGIN:VEVENT\r\n")
            sb.append("UID:livre-${j.ini}-${j.fim}@plantoes\r\n")
            sb.append("DTSTAMP:$agora\r\n")
            sb.append("DTSTART:${j.ini.ldt().format(f)}\r\n")
            sb.append("DTEND:${j.fim.ldt().format(f)}\r\n")
            sb.append("SUMMARY:Livre para estudo (${horas(j.min)})\r\n")
            sb.append("TRANSP:TRANSPARENT\r\n")
            sb.append("END:VEVENT\r\n")
        }
        sb.append("END:VCALENDAR\r\n")
        return sb.toString()
    }

    /** PDF A4: resumo no topo e, dia a dia, os blocos livres com a duração. */
    fun pdf(ctx: Context, d: Dados, bs: List<Janela>, de: Long, ate: Long, out: OutputStream) {
        val doc = PdfDocument()
        val W = 595; val H = 842; val M = 48f
        val tinta = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B1220.toInt() }
        val suave = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF64748B.toInt(); textSize = 10f }
        val verde = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF047857.toInt(); typeface = Typeface.DEFAULT_BOLD; textSize = 11f }
        val linha = Paint().apply { color = 0xFFE2E7EE.toInt(); strokeWidth = 0.8f }
        val faixa = Paint().apply { color = 0xFFE9F8F1.toInt() }
        var pagina = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun novaPagina() {
            page?.let { doc.finishPage(it) }
            pagina++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pagina).create())
            y = M
            page!!.canvas.drawText("Plantões · horas livres · página $pagina", M, H - 24f, suave)
        }
        novaPagina()
        val c0 = page!!.canvas
        tinta.textSize = 22f; tinta.typeface = Typeface.DEFAULT_BOLD
        c0.drawText("Horas livres para estudo", M, y + 18f, tinta); y += 34f
        suave.textSize = 11f
        c0.drawText("${diaCurto(de)} a ${diaCurto(ate - 1)} · blocos de ${d.minLivreH} h ou mais", M, y, suave); y += 15f
        val desc = listOfNotNull("plantões", if (d.descansoMin > 0) "descanso de ${d.descansoMin / 60} h após plantão" else null,
            if (d.sono) "sono das 23h às 06h (noites sem plantão)" else null, if (d.comps.isNotEmpty()) "compromissos" else null)
        c0.drawText("Já descontados: " + desc.joinToString(", "), M, y, suave); y += 22f
        val total = bs.sumOf { it.min }
        val dias = maxOf(1L, (ate - de + DAY - 1) / DAY)
        tinta.textSize = 13f
        c0.drawText("Total livre: ${horas(total)}   ·   média de ${horasCurto(total / dias)} por dia   ·   ${pl(bs.size, "bloco", "blocos")}", M, y, tinta)
        y += 14f; c0.drawLine(M, y, W - M, y, linha); y += 18f

        for ((dia, js) in bs.groupBy { it.ini.ldt().toLocalDate() }) {
            val precisa = 22f + js.size * 18f
            if (y + precisa > H - 50f) novaPagina()
            val c = page!!.canvas
            tinta.textSize = 12.5f; tinta.typeface = Typeface.DEFAULT_BOLD
            c.drawText(diaLongo(dia), M, y, tinta)
            val tot = "${horas(js.sumOf { it.min })} livres"
            c.drawText(tot, W - M - verde.measureText(tot), y, verde)
            y += 8f
            tinta.typeface = Typeface.DEFAULT; tinta.textSize = 11.5f
            for (j in js) {
                y += 16f
                c.drawRect(M, y - 11f, W - M, y + 5f, faixa)
                c.drawText("${hm(j.ini)} – ${fimTxt(j)}", M + 8f, y, tinta)
                val h = horas(j.min)
                c.drawText(h, W - M - 8f - tinta.measureText(h), y, tinta)
            }
            y += 14f; c.drawLine(M, y, W - M, y, linha); y += 18f
        }
        if (bs.isEmpty()) page!!.canvas.drawText("Nenhum bloco livre desse tamanho no período.", M, y, tinta)
        page?.let { doc.finishPage(it) }
        doc.writeTo(out)
        doc.close()
    }
}
