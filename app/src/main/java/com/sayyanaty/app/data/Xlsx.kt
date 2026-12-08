package com.sayyanaty.app.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * كاتب وقارئ xlsx بسيط من غير أي مكتبة خارجية (عشان حجم الـAPK).
 * بيدعم كذا شيت في نفس الملف، والقراءة بتشتغل على نفس الشكل اللي بنكتبه.
 */
object Xlsx {

    fun colName(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i >= 0) {
            sb.insert(0, ('A' + (i % 26)))
            i = i / 26 - 1
        }
        return sb.toString()
    }

    private fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    /** فك ترميز XML: الكيانات المسمّاة + المراجع الرقمية (&#1606; / &#x646;) اللي إكسل بيكتبها للعربي. */
    private fun unesc(s: String): String {
        if (s.indexOf('&') < 0) return s
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '&') {
                val semi = s.indexOf(';', i + 1)
                if (semi in (i + 1)..(i + 10)) {
                    val ent = s.substring(i + 1, semi)
                    val decoded: Char? = when {
                        ent == "lt" -> '<'
                        ent == "gt" -> '>'
                        ent == "quot" -> '"'
                        ent == "apos" -> '\''
                        ent == "amp" -> '&'
                        ent.startsWith("#x") || ent.startsWith("#X") ->
                            ent.drop(2).toIntOrNull(16)?.let { if (it in 0..0xFFFF) it.toChar() else null }
                        ent.startsWith("#") ->
                            ent.drop(1).toIntOrNull()?.let { if (it in 0..0xFFFF) it.toChar() else null }
                        else -> null
                    }
                    if (decoded != null) {
                        out.append(decoded)
                        i = semi + 1
                        continue
                    }
                }
            }
            out.append(c)
            i++
        }
        return out.toString()
    }

    private fun cell(ref: String, value: String): String {
        if (value.isEmpty()) return ""
        val numeric = value.matches(Regex("-?\\d+(\\.\\d+)?"))
        return if (numeric) "<c r=\"$ref\"><v>$value</v></c>"
        else "<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(value)}</t></is></c>"
    }

    private fun sheetXml(rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>")
        rows.forEachIndexed { r, row ->
            sb.append("<row r=\"${r + 1}\">")
            row.forEachIndexed { c, value -> sb.append(cell(colName(c) + (r + 1), value)) }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    fun safeName(name: String): String {
        var s = name.replace(Regex("[\\\\/*\\[\\]:?]"), " ").trim()
        if (s.isEmpty()) s = "ورقة"
        if (s.length > 28) s = s.substring(0, 28)
        return s
    }

    fun writeSheets(out: OutputStream, sheets: List<Pair<String, List<List<String>>>>) {
        val used = HashSet<String>()
        val names = sheets.mapIndexed { i, s ->
            var n = safeName(s.first)
            var k = 1
            while (!used.add(n)) {
                n = safeName(s.first).take(26) + "_" + k
                k++
            }
            n
        }
        val contentTypes = StringBuilder()
        contentTypes.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        contentTypes.append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
        contentTypes.append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
        contentTypes.append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        contentTypes.append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
        for (i in sheets.indices) {
            contentTypes.append("<Override PartName=\"/xl/worksheets/sheet${i + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
        }
        contentTypes.append("</Types>")

        val rels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
            "</Relationships>"

        val wb = StringBuilder()
        wb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        wb.append("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>")
        names.forEachIndexed { i, n ->
            wb.append("<sheet name=\"${esc(n)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>")
        }
        wb.append("</sheets></workbook>")

        val wbRels = StringBuilder()
        wbRels.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        wbRels.append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        sheets.indices.forEach { i ->
            wbRels.append("<Relationship Id=\"rId${i + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${i + 1}.xml\"/>")
        }
        wbRels.append("</Relationships>")

        ZipOutputStream(out).use { zip ->
            fun put(name: String, body: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(body.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", contentTypes.toString())
            put("_rels/.rels", rels)
            put("xl/workbook.xml", wb.toString())
            put("xl/_rels/workbook.xml.rels", wbRels.toString())
            sheets.forEachIndexed { i, s -> put("xl/worksheets/sheet${i + 1}.xml", sheetXml(s.second)) }
        }
    }

    fun writeBytes(sheets: List<Pair<String, List<List<String>>>>): ByteArray {
        val bos = ByteArrayOutputStream()
        writeSheets(bos, sheets)
        return bos.toByteArray()
    }

    private fun sharedStrings(files: Map<String, ByteArray>): List<String> {
        val xml = files["xl/sharedStrings.xml"]?.toString(Charsets.UTF_8) ?: return emptyList()
        val out = ArrayList<String>()
        for (si in Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL).findAll(xml)) {
            val sb = StringBuilder()
            for (t in Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).findAll(si.groupValues[1])) {
                sb.append(unesc(t.groupValues[1]))
            }
            out.add(sb.toString())
        }
        return out
    }

    private fun attrs(el: String): Map<String, String> {
        val map = HashMap<String, String>()
        for (m in Regex("([A-Za-z_][\\w.:-]*)\\s*=\\s*\"([^\"]*)\"").findAll(el)) {
            map[m.groupValues[1]] = unesc(m.groupValues[2])
        }
        return map
    }

    private fun elements(xml: String, tag: String): List<String> =
        Regex("<" + tag + "\\b[^>]*>").findAll(xml).map { it.value }.toList()

    private fun parseRows(xml: String, shared: List<String>): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val rowRe = Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
        // الخلية الفاضية بتتكتب في إكسل مقفولة على نفسها <c r="B1" s="2"/>. لو الـ regex
        // ما اتخطّاهاش، بتبلع اللي بعدها والقيم بتتحرك عمود — فالملفات اللي جاية من إكسل
        // بتتقري غلط (التواريخ والأرقام بتقع في أعمدة تانية).
        val cellRe = Regex("<c([^>]*?)(?:/>|>(.*?)</c>)", RegexOption.DOT_MATCHES_ALL)
        for (rowMatch in rowRe.findAll(xml)) {
            val cells = HashMap<Int, String>()
            var next = 0
            for (cm in cellRe.findAll(rowMatch.groupValues[1])) {
                val a = attrs(cm.groupValues[1])
                val body = cm.groupValues.getOrNull(2).orEmpty()
                val col = a["r"]?.takeWhile { it.isLetter() }?.uppercase() ?: ""
                val isShared = a["t"] == "s"
                val raw = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1)
                    ?: Regex("<v[^>]*>(.*?)</v>", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1)
                    ?: ""
                val text = if (isShared) {
                    val idx = raw.trim().toIntOrNull()
                    if (idx != null && idx in shared.indices) shared[idx] else ""
                } else unesc(raw)
                var idx = -1
                if (col.isNotEmpty()) {
                    idx = 0
                    for (ch in col) idx = idx * 26 + (ch - 'A' + 1)
                    idx -= 1
                }
                if (idx < 0) idx = next
                if (body.isNotEmpty()) cells[idx] = text
                next = idx + 1
            }
            val max = cells.keys.maxOrNull() ?: -1
            rows.add((0..max).map { cells[it] ?: "" })
        }
        return rows
    }

    private fun resolvePath(target: String): String {
        val t = target.trim()
        if (t.startsWith("/")) return t.drop(1)
        val parts = ArrayList<String>()
        for (seg in ("xl/" + t).split("/")) {
            when (seg) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
                else -> parts.add(seg)
            }
        }
        return parts.joinToString("/")
    }

    /** بترجّع الشيتات بالترتيب زي ما هي في الملف. بترمي استثناء لو الملف مش xlsx. */
    fun readSheets(input: InputStream): List<Pair<String, List<List<String>>>> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                if (!e.isDirectory && (e.name.endsWith(".xml") || e.name.endsWith(".rels"))) {
                    files[e.name] = zip.readBytes()
                }
                zip.closeEntry()
                e = zip.nextEntry
            }
        }
        val wbXml = files["xl/workbook.xml"]?.toString(Charsets.UTF_8)
            ?: throw IllegalArgumentException("الملف مش ملف Excel")
        val relsXml = files["xl/_rels/workbook.xml.rels"]?.toString(Charsets.UTF_8) ?: ""
        val relTargets = HashMap<String, String>()
        for (el in elements(relsXml, "Relationship")) {
            val a = attrs(el)
            val id = a["Id"] ?: continue
            val target = a["Target"] ?: continue
            relTargets[id] = target
        }
        val shared = sharedStrings(files)
        val out = ArrayList<Pair<String, List<List<String>>>>()
        for (el in elements(wbXml, "sheet")) {
            val a = attrs(el)
            val name = a["name"] ?: continue
            val rid = a["r:id"] ?: continue
            val target = relTargets[rid] ?: continue
            val path = resolvePath(target)
            val bytes = files[path]
                ?: files.entries.firstOrNull { it.key.equals(path, ignoreCase = true) }?.value
                ?: continue
            out.add(name to parseRows(bytes.toString(Charsets.UTF_8), shared))
        }
        return out
    }
}
