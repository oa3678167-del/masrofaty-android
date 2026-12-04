package com.masrofaty.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class Tx(val id: Long, val date: String, val type: String, val category: String,
              val note: String, val amount: Double)

class DbHelper(ctx: Context) : SQLiteOpenHelper(ctx, "masrofaty.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE transactions(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            date TEXT NOT NULL, type TEXT NOT NULL, category TEXT NOT NULL,
            note TEXT NOT NULL, amount REAL NOT NULL)""")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    fun add(type: String, category: String, note: String, amount: Double) {
        val v = ContentValues().apply {
            put("date", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
            put("type", type); put("category", category); put("note", note); put("amount", amount)
        }
        writableDatabase.insert("transactions", null, v)
    }
    fun all(): List<Tx> {
        val out = mutableListOf<Tx>()
        readableDatabase.rawQuery("SELECT id,date,type,category,note,amount FROM transactions ORDER BY date,id", null).use { c ->
            while (c.moveToNext()) out.add(Tx(c.getLong(0), c.getString(1), c.getString(2),
                c.getString(3), c.getString(4), c.getDouble(5)))
        }
        return out
    }
    fun delete(id: Long) { writableDatabase.delete("transactions", "id=?", arrayOf(id.toString())) }
}

class MainActivity : Activity() {
    private lateinit var db: DbHelper
    private lateinit var list: LinearLayout
    private lateinit var balanceText: TextView
    private lateinit var incomeText: TextView
    private lateinit var expenseText: TextView
    private val teal = Color.rgb(8, 127, 115)
    private val dark = Color.rgb(16, 24, 32)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = DbHelper(this)
        buildUi()
        refresh()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(18, 22, 18, 12)
            setBackgroundColor(Color.rgb(12, 18, 25))
        }
        val title = TextView(this).apply {
            text = "💰 مصروفاتي"; textSize = 27f; setTextColor(Color.WHITE)
            gravity = Gravity.CENTER; setPadding(8, 8, 8, 18)
        }
        root.addView(title)
        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(18, 18, 18, 18)
            setBackgroundColor(teal)
        }
        balanceText = summaryText("رصيدك الحالي\n0 ج.م", 25f)
        incomeText = summaryText("إجمالي الدخل: 0 ج.م", 16f)
        expenseText = summaryText("إجمالي المصروفات: 0 ج.م", 16f)
        summary.addView(balanceText); summary.addView(incomeText); summary.addView(expenseText)
        root.addView(summary, LinearLayout.LayoutParams(-1, -2))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 14, 0, 8) }
        actions.addView(actionButton("＋ دخل", Color.rgb(24, 125, 85)) { showAdd("دخل") },
            LinearLayout.LayoutParams(0, 54, 1f))
        actions.addView(space(8), LinearLayout.LayoutParams(8, 1))
        actions.addView(actionButton("－ مصروف", Color.rgb(174, 75, 65)) { showAdd("مصروف") },
            LinearLayout.LayoutParams(0, 54, 1f))
        root.addView(actions)
        root.addView(actionButton("تصدير كشف الحساب إلى Excel (.xlsx)", Color.rgb(40, 83, 130)) { createExcel() },
            LinearLayout.LayoutParams(-1, 52))
        val heading = TextView(this).apply {
            text = "المعاملات"; textSize = 20f; setTextColor(Color.WHITE)
            setPadding(4, 18, 4, 10)
        }
        root.addView(heading)
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun summaryText(s: String, size: Float) = TextView(this).apply {
        text = s; textSize = size; setTextColor(Color.WHITE); setPadding(2, 5, 2, 5)
        gravity = Gravity.CENTER
    }
    private fun space(w: Int) = View(this).apply { minimumWidth = w }
    private fun actionButton(label: String, color: Int, click: () -> Unit) =
        Button(this).apply {
            text = label; textSize = 14f; setTextColor(Color.WHITE)
            setBackgroundColor(color); setOnClickListener { click() }
        }

    private fun showAdd(type: String) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(22, 8, 22, 0)
        }
        val amount = EditText(this).apply {
            hint = "المبلغ بالجنيه المصري"; inputType = 8194
        }
        val category = EditText(this).apply { hint = "التصنيف (مثال: طعام، مواصلات، راتب)" }
        val note = EditText(this).apply { hint = "البيان / ملاحظات" }
        box.addView(amount); box.addView(category); box.addView(note)
        AlertDialog.Builder(this).setTitle("إضافة $type").setView(box)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ") { _, _ ->
                val value = amount.text.toString().trim().replace(",", ".").toDoubleOrNull()
                if (value == null || value <= 0) {
                    Toast.makeText(this, "اكتب مبلغ صحيح أكبر من صفر", Toast.LENGTH_LONG).show()
                } else {
                    db.add(type, category.text.toString().ifBlank { "عام" },
                        note.text.toString(), value)
                    refresh()
                }
            }.show()
    }

    private fun refresh() {
        val rows = db.all()
        val income = rows.filter { it.type == "دخل" }.sumOf { it.amount }
        val expense = rows.filter { it.type == "مصروف" }.sumOf { it.amount }
        balanceText.text = "الرصيد الحالي\n${money(income - expense)} ج.م"
        incomeText.text = "إجمالي الدخل: ${money(income)} ج.م"
        expenseText.text = "إجمالي المصروفات: ${money(expense)} ج.م"
        list.removeAllViews()
        if (rows.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "لسه مفيش معاملات. دوس دخل أو مصروف للبدء."
                setTextColor(Color.LTGRAY); textSize = 16f; gravity = Gravity.CENTER
                setPadding(12, 35, 12, 35)
            })
        }
        rows.asReversed().forEach { tx ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(14, 12, 14, 12)
                setBackgroundColor(dark)
            }
            val color = if (tx.type == "دخل") Color.rgb(92, 210, 150) else Color.rgb(255, 145, 130)
            item.addView(TextView(this).apply {
                text = "${tx.type} • ${tx.category}"; textSize = 17f; setTextColor(color)
            })
            item.addView(TextView(this).apply {
                text = "${tx.date}     ${money(tx.amount)} ج.م\n${tx.note}"
                textSize = 14f; setTextColor(Color.WHITE); setPadding(0, 5, 0, 5)
            })
            item.setOnLongClickListener {
                AlertDialog.Builder(this).setMessage("حذف هذه المعاملة؟")
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("حذف") { _, _ -> db.delete(tx.id); refresh() }.show()
                true
            }
            val lp = LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = 8
            list.addView(item, lp)
        }
    }

    private fun money(v: Double) = String.format(Locale.US, "%,.2f", v)

    private fun createExcel() {
        val rows = db.all()
        if (rows.isEmpty()) {
            Toast.makeText(this, "لا توجد معاملات لتصديرها", Toast.LENGTH_SHORT).show(); return
        }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_TITLE, "كشف_مصروفاتي.xlsx")
        }
        startActivityForResult(intent, 77)
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 77 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                exportXlsx(uri, db.all())
                Toast.makeText(this, "تم تصدير ملف Excel بنجاح", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "تعذر التصدير: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun exportXlsx(uri: Uri, rows: List<Tx>) {
        val income = rows.filter { it.type == "دخل" }.sumOf { it.amount }
        val expense = rows.filter { it.type == "مصروف" }.sumOf { it.amount }
        val xmlRows = mutableListOf<List<String>>()
        xmlRows.add(listOf("كشف حساب مصروفاتي"))
        xmlRows.add(listOf("إجمالي الدخل", income.toString()))
        xmlRows.add(listOf("إجمالي المصروفات", expense.toString()))
        xmlRows.add(listOf("صافي الرصيد", (income - expense).toString()))
        xmlRows.add(listOf(""))
        xmlRows.add(listOf("التاريخ", "النوع", "التصنيف", "البيان", "المبلغ (ج.م)", "الرصيد بعد العملية (ج.م)"))
        var balance = 0.0
        rows.forEach { tx ->
            balance += if (tx.type == "دخل") tx.amount else -tx.amount
            xmlRows.add(listOf(tx.date, tx.type, tx.category, tx.note, tx.amount.toString(), balance.toString()))
        }
        val sheet = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            xmlRows.forEachIndexed { ri, cells ->
                val r = ri + 1
                append("<row r=\"$r\">")
                cells.forEachIndexed { ci, value ->
                    val ref = colName(ci + 1) + r
                    val numeric = (ri in 1..3 && ci == 1) || (ri >= 6 && ci >= 4)
                    if (value.isEmpty()) return@forEachIndexed
                    if (numeric) append("""<c r="$ref"><v>${value.toDoubleOrNull() ?: 0.0}</v></c>""")
                    else append("""<c r="$ref" t="inlineStr"><is><t>${xmlEscape(value)}</t></is></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }
        contentResolver.openOutputStream(uri)?.use { raw ->
            ZipOutputStream(raw).use { zip ->
                fun entry(name: String, content: String) {
                    zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray(Charsets.UTF_8)); zip.closeEntry()
                }
                entry("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
                entry("_rels/.rels", """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
                entry("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="مصروفاتي" sheetId="1" r:id="rId1"/></sheets></workbook>""")
                entry("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
                entry("xl/worksheets/sheet1.xml", sheet)
            }
        } ?: throw IllegalStateException("تعذر فتح مكان حفظ الملف")
    }

    private fun colName(n: Int): String {
        var x = n; var s = ""
        while (x > 0) { val r = (x - 1) % 26; s = ('A'.code + r).toChar() + s; x = (x - 1) / 26 }
        return s
    }
    private fun xmlEscape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")
}
