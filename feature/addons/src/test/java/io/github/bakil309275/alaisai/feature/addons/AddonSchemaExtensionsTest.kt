package io.github.bakil309275.alaisai.feature.addons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonSchemaExtensionsTest {

    @Test
    fun customizableListsSupportAddRenameDeleteAndPreventEmptyOrDuplicate() {
        val defaults = listOf("نقداً", "حوالة")
        var lists = emptyMap<String, List<String>>()

        assertEquals(defaults, AddonSchemaExtensions.effectiveList(lists, "pm", defaults))

        lists = AddonSchemaExtensions.addListItem(lists, "pm", defaults, "  محفظة  إلكترونية ")
        assertEquals(listOf("نقداً", "حوالة", "محفظة إلكترونية"), AddonSchemaExtensions.effectiveList(lists, "pm", defaults))

        // Duplicate ignored (case-insensitive)
        val dupAttempt = AddonSchemaExtensions.addListItem(lists, "pm", defaults, "حوالة")
        assertEquals(lists, dupAttempt)

        // Rename item
        lists = AddonSchemaExtensions.renameListItem(lists, "pm", defaults, 2, "بطاقة بنكية")
        assertEquals(listOf("نقداً", "حوالة", "بطاقة بنكية"), AddonSchemaExtensions.effectiveList(lists, "pm", defaults))

        // Delete item
        lists = AddonSchemaExtensions.removeListItem(lists, "pm", defaults, 1)
        assertEquals(listOf("نقداً", "بطاقة بنكية"), AddonSchemaExtensions.effectiveList(lists, "pm", defaults))

        // Cannot delete last remaining item
        val oneLeft = AddonSchemaExtensions.removeListItem(lists, "pm", defaults, 0)
        val guard = AddonSchemaExtensions.removeListItem(oneLeft, "pm", defaults, 0)
        assertEquals(1, AddonSchemaExtensions.effectiveList(guard, "pm", defaults).size)
    }

    @Test
    fun customFieldsCrudNormalizesTypesAndPreventsDuplicates() {
        var fields = emptyMap<String, List<AddonCustomField>>()
        fields = AddonSchemaExtensions.addCustomField(fields, "items", "رقم القطعة", "NUMBER", id = "f1")
        fields = AddonSchemaExtensions.addCustomField(fields, "items", "تاريخ الضمان", "date", id = "f2")
        fields = AddonSchemaExtensions.addCustomField(fields, "items", "لون المنتج", "unknown", id = "f3")

        val list = fields["items"].orEmpty()
        assertEquals(3, list.size)
        assertEquals(AddonCustomField.TYPE_NUMBER, list[0].type)
        assertEquals(AddonCustomField.TYPE_DATE, list[1].type)
        assertEquals(AddonCustomField.TYPE_TEXT, list[2].type)

        // Duplicate ignored
        fields = AddonSchemaExtensions.addCustomField(fields, "items", "لون المنتج", "text", id = "f4")
        assertEquals(3, fields["items"].orEmpty().size)

        fields = AddonSchemaExtensions.renameCustomField(fields, "items", "f1", "كود الصنف")
        assertEquals("كود الصنف", fields["items"]?.first()?.name)

        fields = AddonSchemaExtensions.removeCustomField(fields, "items", "f2")
        assertEquals(2, fields["items"].orEmpty().size)
        assertFalse(fields["items"].orEmpty().any { it.id == "f2" })
    }

    @Test
    fun customSectionsAndEntriesSupportFullCrud() {
        var sections = emptyList<AddonCustomSection>()
        sections = AddonSchemaExtensions.addCustomSection(sections, "المشتريات", "📥", id = "s1")
        assertEquals(1, sections.size)
        assertEquals("المشتريات", sections[0].title)

        // Rename section
        sections = AddonSchemaExtensions.renameCustomSection(sections, "s1", "المصروفات", "💸")
        assertEquals("المصروفات", sections[0].title)
        assertEquals("💸", sections[0].emoji)

        // Insert & update entry
        val e1 = AddonCustomSectionEntry(id = "e1", title = "إيجار المحل", amount = 500.0, paid = 200.0, date = "2026-12-30")
        sections = AddonSchemaExtensions.upsertSectionEntry(sections, "s1", e1)
        assertEquals(1, sections[0].entries.size)
        assertEquals(300.0, sections[0].entries[0].remain, 0.001)

        sections = AddonSchemaExtensions.upsertSectionEntry(sections, "s1", e1.copy(paid = 500.0))
        assertEquals(1, sections[0].entries.size)
        assertEquals(0.0, sections[0].entries[0].remain, 0.001)

        // Remove entry & section
        sections = AddonSchemaExtensions.removeSectionEntry(sections, "s1", "e1")
        assertTrue(sections[0].entries.isEmpty())

        sections = AddonSchemaExtensions.removeCustomSection(sections, "s1")
        assertTrue(sections.isEmpty())
    }

    @Test
    fun statementBuildersGenerateCleanTsvShareTextAndEscapedHtml() {
        val headers = listOf("#", "الاسم", "المبلغ")
        val rows = listOf(listOf("1", "أحمد\tعلي", "100"), listOf("2", "<script>x</script>", "250"))
        val totals = listOf("", "الإجمالي", "350")

        val tsv = AddonSchemaExtensions.buildStatementTableTsv("كشف العملاء", headers, rows, totals)
        assertTrue(tsv.contains("كشف العملاء"))
        assertTrue(tsv.contains("#\tالاسم\tالمبلغ"))
        assertTrue(tsv.contains("1\tأحمد علي\t100"))
        assertTrue(tsv.contains("\tالإجمالي\t350"))

        val share = AddonSchemaExtensions.buildStatementShareText("كشف العملاء", "متجر الأمل", "2026-12-30", headers, rows, totals)
        assertTrue(share.contains("*متجر الأمل*"))
        assertTrue(share.contains("الاسم: أحمد\tعلي"))
        assertTrue(share.contains("المبلغ: 350"))

        val html = AddonSchemaExtensions.buildStatementHtmlDocument("كشف العملاء", "متجر الأمل", "2026-12-30", headers, rows, totals)
        assertTrue(html.contains("dir=\"rtl\""))
        assertTrue(html.contains("<tfoot>"))
        assertFalse(html.contains("<script>x</script>"))
        assertTrue(html.contains("&lt;script&gt;x&lt;/script&gt;"))
    }
}
