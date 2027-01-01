package com.example.financeapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LogicTest {
    private fun ms(y: Int, m: Int, d: Int) =
        LocalDate.of(y, m, d).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun findsThePayeeInsideANarration() {
        assertEquals("Asha Rao", Payee.name("ABCD0/ASHA RAO/x1/asha1@okbank /UPI/123/UPI/Bank : ATM"))
        assertEquals("Tea Stall", Payee.name("UPI/DR/123456/TEA STALL/SBIN/tea@ybl"))
        assertEquals("City Metro", Payee.name("UPI-City Metro-metro@bank-123"))
        assertEquals("Campus Canteen", Payee.name("Campus Canteen"))
        assertEquals("UPI/123456", Payee.name("UPI/123456"))
    }

    // ------------------------------------------------------------------ dates and amounts

    @Test
    fun parsesCommonDateFormats() {
        val expected = LocalDate.of(2024, 1, 5)
        for (s in listOf("05/01/2024", "5-Jan-24", "2024-01-05", "05 Jan 2024", "05/01/24", "Jan 5, 2024", "2024-01-05 10:30:00")) {
            assertEquals("format $s", expected, StatementParsing.parseLocalDate(s))
        }
        assertNull(StatementParsing.parseLocalDate("not a date"))
    }

    @Test
    fun parsesExcelSerialDates() {
        assertEquals(LocalDate.of(2024, 1, 1), StatementParsing.parseLocalDate("45292"))
    }

    @Test
    fun parsesAmounts() {
        assertEquals(1234.5, StatementParsing.parseAmount("1,234.50")!!.value, 0.001)
        assertEquals(123456.0, StatementParsing.parseAmount("\u20B9 1,23,456.00")!!.value, 0.001)
        assertEquals(TransactionType.DEBIT, StatementParsing.parseAmount("500 Dr")!!.explicitType)
        assertEquals(TransactionType.CREDIT, StatementParsing.parseAmount("500CR")!!.explicitType)
        assertEquals(TransactionType.DEBIT, StatementParsing.parseAmount("(500)")!!.explicitType)
        assertNull(StatementParsing.parseAmount(""))
    }

    // ------------------------------------------------------------------------ tables

    @Test
    fun readsCsvWithPreambleAndQuotedCommas() {
        val csv = "Account Statement,,,\n" +
            "Txn Date,Narration,Withdrawal Amt.,Deposit Amt.\n" +
            "05/01/24,\"UPI-SWIGGY, Chennai\",250.00,\n" +
            "06/01/24,NEFT-STIPEND,,15000.00\n"
        val rows = StatementParsing.parseTable(StatementParsing.parseCsv(csv))
        assertEquals(2, rows.size)
        assertEquals("UPI-SWIGGY, Chennai", rows[0].description)
        assertEquals(TransactionType.DEBIT, rows[0].type)
        assertEquals(250.0, rows[0].amount, 0.001)
        assertEquals(TransactionType.CREDIT, rows[1].type)
    }

    @Test
    fun readsSingleAmountColumnWithTypeColumn() {
        val csv = "Date;Description;Amount;Type\n2024-02-01;Uber ride;180.50;DEBIT\n2024-02-02;Refund;999;CREDIT\n"
        val rows = StatementParsing.parseTable(StatementParsing.parseCsv(csv))
        assertEquals(listOf(TransactionType.DEBIT, TransactionType.CREDIT), rows.map { it.type })
    }

    @Test
    fun returnsNothingWithoutAHeader() {
        assertTrue(StatementParsing.parseTable(listOf(listOf("hello", "world"))).isEmpty())
    }

    // ---------------------------------------------------------------------- PDF text

    @Test
    fun pdfTextUsesBalanceToTellDebitFromCredit() {
        val text = "01/04/24 Opening Balance 10,000.00\n" +
            "02/04/24 UPI-ZOMATO-ZOMATO@HDFC-0001 0000123456 02/04/24 350.00 9,650.00\n" +
            "03/04/24 NEFT CR-STIPEND AMRITA 03/04/24 12,000.00 21,650.00\n" +
            "Page 1 of 2\n" +
            "05/04/24 POS 4567 DMART CHENNAI 05/04/24 1,200.50 20,449.50\n"
        val rows = StatementParsing.parsePdfText(text)
        assertEquals(3, rows.size)
        assertEquals(TransactionType.DEBIT, rows[0].type)
        assertEquals(TransactionType.CREDIT, rows[1].type)
        assertEquals(12000.0, rows[1].amount, 0.001)
        assertEquals(TransactionType.DEBIT, rows[2].type)
        assertFalse(rows[0].description.contains("02/04/24"))
    }

    // ------------------------------------------------------------------- categories

    @Test
    fun categorisesIndianNarrations() {
        assertEquals("Food & Dining", Categorizer.categorize("UPI-SWIGGY-swiggy@ybl-123-NA", TransactionType.DEBIT).first)
        assertEquals("Salary", Categorizer.categorize("NEFT-SALARY-ACME", TransactionType.CREDIT).first)
        val groww = Categorizer.categorize("ACH D- ICCL GROWW", TransactionType.DEBIT)
        assertEquals(Categorizer.INVESTMENT, groww.first)
        assertTrue(groww.second)
    }

    @Test
    fun payeeKeyIgnoresReferencesAndHandles() {
        assertEquals("amma canteen", Categorizer.merchantKey("UPI/P2M/4455667788/AMMA CANTEEN/okaxis"))
        assertEquals("amma canteen", Categorizer.merchantKey("UPI-AMMA CANTEEN-q123456@ybl-5566-NA"))
        assertEquals("", Categorizer.merchantKey("UPI-123456-NA"))
    }

    @Test
    fun learnedRuleBeatsKeywords() {
        val rules = mapOf("ramesh kumar" to "Food & Dining")
        val result = Categorizer.classify("UPI-RAMESH KUMAR-9876543210@ybl-8899", TransactionType.DEBIT, rules)
        assertEquals("Food & Dining", result.first)
    }

    @Test
    fun customCategoryKeywordsAreMatchedAsWords() {
        val config = CategoryConfig(listOf("Hostel canteen" to "tuck, =chai, canteen"), emptySet())
        assertEquals("Hostel canteen", Categorizer.classify("UPI-AMMA CANTEEN-q1@ybl", TransactionType.DEBIT, emptyMap(), config).first)
        assertEquals("Hostel canteen", Categorizer.classify("UPI-CHAI POINT-x@ybl", TransactionType.DEBIT, emptyMap(), config).first)
        assertFalse(Categorizer.classify("UPI-CHAIRMAN FEES-x@ybl", TransactionType.DEBIT, emptyMap(), config).first == "Hostel canteen")
    }

    @Test
    fun removedBuiltInFallsBackToOtherOrIncome() {
        val config = CategoryConfig(emptyList(), setOf("Entertainment", "Salary"))
        assertEquals("Other", Categorizer.classify("UPI-NETFLIX-netflix@ybl", TransactionType.DEBIT, emptyMap(), config).first)
        assertEquals("Income", Categorizer.classify("NEFT-SALARY-ACME", TransactionType.CREDIT, emptyMap(), config).first)
        assertFalse("Entertainment" in config.active)
        assertTrue("Other" in config.active)
    }

    @Test
    fun ruleForARemovedCategoryIsIgnored() {
        val config = CategoryConfig(emptyList(), setOf("Entertainment"))
        val result = Categorizer.classify("UPI-RAMESH KUMAR-9@ybl", TransactionType.DEBIT, mapOf("ramesh kumar" to "Entertainment"), config)
        assertFalse(result.first == "Entertainment")
    }

    // ------------------------------------------------------------------- recurring

    @Test
    fun findsRegularPayeesAndIgnoresIrregularOnes() {
        val tx = ArrayList<TxnLite>()
        for (m in 1..6) tx.add(TxnLite(ms(2026, m, 5), "UPI-NETFLIX-netflix@ybl-1", 649.0, "Entertainment"))
        val days = listOf(1, 2, 4, 5, 9, 10, 13, 18, 19, 22, 27)
        for ((i, d) in days.withIndex()) tx.add(TxnLite(ms(2026, 9, d), "UPI-AMMA CANTEEN-q1@ybl-$i", 30.0 + (i * 17) % 90, "Food & Dining"))
        val found = Recurring.detect(tx)
        assertEquals(1, found.size)
        assertEquals("netflix", found[0].key)
        assertEquals("Monthly", found[0].every)
    }

    // ---------------------------------------------------------------------- crypto

    @Test
    fun backupEncryptionRoundTrips() {
        val plain = "{\"app\":\"FinanceApp\"}".toByteArray()
        val enc = BackupCrypto.encrypt(plain, "correct horse")
        assertTrue(BackupCrypto.isEncrypted(enc))
        assertFalse(BackupCrypto.isEncrypted(plain))
        assertEquals(String(plain), String(BackupCrypto.decrypt(enc, "correct horse")))
    }

    @Test
    fun wrongPasswordOrTamperedFileIsRejected() {
        val enc = BackupCrypto.encrypt("secret".toByteArray(), "right")
        try {
            BackupCrypto.decrypt(enc, "wrong")
            fail("wrong password should be rejected")
        } catch (e: WrongPasswordException) {
            // expected
        }
        val tampered = enc.copyOf()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 1).toByte()
        try {
            BackupCrypto.decrypt(tampered, "right")
            fail("tampered file should be rejected")
        } catch (e: WrongPasswordException) {
            // expected
        }
    }

    // ------------------------------------------------------------------- csv export

    @Test
    fun csvExportQuotesAndDefusesFormulas() {
        val rows = listOf(
            ExportRow(LocalDate.of(2026, 10, 5), "UPI-SWIGGY, Chennai", 250.0, TransactionType.DEBIT, "Food & Dining"),
            ExportRow(LocalDate.of(2026, 10, 6), "=HYPERLINK(\"x\")", 15000.5, TransactionType.CREDIT, "Salary")
        )
        val lines = CsvExport.build(rows).trim().lines()
        assertEquals("Date,Description,Debit,Credit,Category,Note", lines[0])
        assertEquals("2026-10-05,\"UPI-SWIGGY, Chennai\",250.00,,Food & Dining,", lines[1])
        assertTrue(lines[2].startsWith("2026-10-06,\"'=HYPERLINK(\"\"x\"\")\",,15000.50,"))
        assertNotNull(lines[2])
    }

    @Test
    fun compactMoneyLabels() {
        assertEquals("\u20B9950", Money.compact(950.0))
        assertEquals("\u20B94.2K", Money.compact(4200.0))
        assertEquals("\u20B91.5L", Money.compact(150000.0))
    }

    // -------------------------------------------------------------------- insights

    private fun row(date: LocalDate, key: String, amount: Double, type: TransactionType = TransactionType.DEBIT) =
        InsightRow(date, key, key.uppercase(), amount, type, "Other")

    @Test
    fun topPayeesAreRankedByTotal() {
        val d = LocalDate.of(2026, 10, 1)
        val rows = listOf(
            row(d, "amma canteen", 40.0), row(d.plusDays(1), "amma canteen", 60.0), row(d.plusDays(2), "amma canteen", 50.0),
            row(d, "netflix", 649.0), row(d, "stipend", 15000.0, TransactionType.CREDIT)
        )
        val spend = Insights.topPayees(rows, TransactionType.DEBIT)
        assertEquals(listOf("netflix", "amma canteen"), spend.map { it.key })
        assertEquals(3, spend[1].count)
        assertEquals(150.0, spend[1].total, 0.001)
        assertEquals("Amma Canteen", spend[1].label)
        assertEquals(listOf("stipend"), Insights.topPayees(rows, TransactionType.CREDIT).map { it.key })
    }

    @Test
    fun biggestPaymentsIgnoreIncome() {
        val d = LocalDate.of(2026, 10, 1)
        val rows = listOf(row(d, "a", 10.0), row(d, "b", 500.0), row(d, "c", 90000.0, TransactionType.CREDIT), row(d, "d", 200.0))
        assertEquals(listOf(500.0, 200.0), Insights.biggest(rows, 2).map { it.amount })
    }

    @Test
    fun weekdayPatternNeedsTwoWeeksAndAveragesPerWeekday() {
        val monday = LocalDate.of(2026, 10, 5) // a Monday
        assertNull(Insights.weekday(listOf(row(monday, "a", 100.0), row(monday.plusDays(3), "a", 50.0))))
        val rows = listOf(row(monday, "a", 100.0), row(monday.plusDays(7), "a", 300.0), row(monday.plusDays(13), "a", 70.0))
        val w = Insights.weekday(rows)!!
        assertEquals(7, w.size)
        assertEquals(200.0, w[0], 0.001) // two Mondays: (100 + 300) / 2
        assertEquals(35.0, w[6], 0.001)  // two Sundays in the span: 70 / 2
    }

    @Test
    fun forecastProjectsTheMonthFromThePaceSoFar() {
        val f = Insights.forecast(3000.0, LocalDate.of(2026, 10, 10), budgetLeft = 6200.0)!!
        assertEquals(300.0, f.dailyAverage, 0.001)
        assertEquals(9300.0, f.projected, 0.001) // 31 days in October
        assertEquals(21, f.daysLeft)
        assertEquals(6200.0 / 21, f.budgetPerDay!!, 0.001)
        assertNull(Insights.forecast(0.0, LocalDate.of(2026, 10, 10), null))
        assertNull(Insights.forecast(100.0, LocalDate.of(2026, 10, 31), 500.0)!!.budgetPerDay)
    }

    // ----------------------------------------------------------------------- goals

    @Test
    fun goalMonthlyNeed() {
        val today = LocalDate.of(2026, 10, 1)
        assertNull(GoalMath.monthlyNeed(10000.0, 0.0, null, today))
        assertEquals(10000.0, GoalMath.monthlyNeed(10000.0, 0.0, LocalDate.of(2026, 10, 31), today)!!, 0.001) // one month left
        assertEquals(1000.0, GoalMath.monthlyNeed(12000.0, 2000.0, LocalDate.of(2027, 7, 31), today)!!, 0.001)
        assertEquals(0.0, GoalMath.monthlyNeed(5000.0, 6000.0, LocalDate.of(2027, 1, 1), today)!!, 0.001)
        assertEquals(4000.0, GoalMath.monthlyNeed(5000.0, 1000.0, LocalDate.of(2026, 9, 1), today)!!, 0.001)
    }

    // ----------------------------------------------------------- reading messages

    private fun msg(sender: String, body: String, kind: SourceKind = SourceKind.MESSAGES, time: Long = 0L) =
        RawMessage("src", kind, sender, body, time)

    private fun read(sender: String, body: String, kind: SourceKind = SourceKind.MESSAGES) =
        MessageParser.analyze(msg(sender, body, kind))

    @Test
    fun readsDebitsFromDifferentBanksWithoutKnowingTheBank() {
        val bodies = listOf(
            "Rs.250.00 debited from a/c **1234 on 12-10-26 to VPA amma@ybl(AMMA CANTEEN) UPI Ref No 412345678901. Not you? Call 18002586161",
            "Dear UPI user A/C X1234 debited by 250.0 on date 12Oct26 trf to AMMA CANTEEN Refno 412345678901. If not u? call 1800111109",
            "ICICI Bank Acct XX123 debited for Rs 250.00 on 12-Oct-26; AMMA CANTEEN credited. UPI:412345678901. Call 18002662 for dispute.",
            "INR 250.00 debited from A/c no. XX1234 on 12-10-2026 14:32:11 UPI/P2M/412345678901/AMMA CANTEEN",
            "Sent Rs.250.00 From HDFC Bank A/C *1234 To AMMA CANTEEN On 12/10/26 Ref 412345678901 Not You? Call 18002586161"
        )
        for (b in bodies) {
            val p = read("BANK", b).parsed
            assertNotNull(b, p)
            assertEquals(b, TransactionType.DEBIT, p!!.type)
            assertEquals(b, 250.0, p.amount, 0.001)
            assertTrue(b, p.description.contains("AMMA CANTEEN"))
        }
    }

    @Test
    fun readsCreditsAndKeepsThePayeeKeyStable() {
        val p = read("VM-HDFCBK", "Rs 15000.00 credited to your A/c XX1234 on 05-10-26 by NEFT from AMRITA VISHWA VIDYAPEETHAM. Avl Bal Rs 18,200.00").parsed!!
        assertEquals(TransactionType.CREDIT, p.type)
        assertEquals(15000.0, p.amount, 0.001) // the balance must not be mistaken for the amount
        assertEquals("amrita vishwa", Categorizer.merchantKey(p.description))
        // the key from a live capture matches the key from the same payee in a statement narration
        assertEquals(
            Categorizer.merchantKey("UPI-AMMA CANTEEN-q123456@ybl-5566-NA"),
            Categorizer.merchantKey(read("BANK", "Rs.250.00 debited from a/c **1234 to VPA amma@ybl(AMMA CANTEEN) UPI Ref No 412345678901").parsed!!.description)
        )
    }

    @Test
    fun readsUpiAppNotifications() {
        val paid = read("Google Pay", "You paid \u20B9250 to Amma Canteen", SourceKind.PAYMENT_APP).parsed!!
        assertEquals(TransactionType.DEBIT, paid.type)
        assertEquals("AMMA CANTEEN", paid.description)
        val got = read("Google Pay", "You received \u20B91,200 from Priya Sharma", SourceKind.PAYMENT_APP).parsed!!
        assertEquals(TransactionType.CREDIT, got.type)
        assertEquals(1200.0, got.amount, 0.001)
    }

    @Test
    fun readsCardAndAtmAlerts() {
        val card = read("HDFCBK", "Rs 1,299.00 spent on your HDFC Bank Credit Card ending 4321 at AMAZON on 12-10-26. Avl limit Rs 50,000").parsed!!
        assertEquals(1299.0, card.amount, 0.001)
        assertEquals("AMAZON", card.description)
        assertEquals("ATM WITHDRAWAL", read("SBIINB", "Rs 2000.00 withdrawn from a/c XX1234 at ATM on 12-10-26. Avl Bal Rs 8,000.00").parsed!!.description)
    }

    @Test
    fun ignoresMessagesThatAreNotPayments() {
        val ignored = listOf(
            "123456 is your OTP for txn of Rs 250 at AMAZON. Do not share with anyone.",
            "Ramesh requested Rs 500 from you on UPI. Open the app to pay.",
            "Your credit card bill of Rs 5,000 is due on 20-Oct-26. Pay now to avoid charges.",
            "Get 10% cashback up to Rs 100 on UPI payments. Offer valid till 31 Oct.",
            "Your UPI transaction of Rs 250 failed. Amount will be refunded if debited.",
            "Avl Bal Rs 12,000.00 in a/c XX1234 as on 12-10-26.",
            "Refund of Rs 250.00 initiated to your a/c XX1234."
        )
        for (b in ignored) assertNull(b, read("BANK", b).parsed)
    }

    @Test
    fun personalChatsAreNotTreatedAsBankAlerts() {
        assertNull(read("Mum", "I paid Rs 500 to the shop for your books").parsed)
        assertNull(read("Mum", "Did you pay Rs 500 to the shop? Call me").parsed)
    }

    @Test
    fun aSafetyLineMentioningOtpDoesNotHideARealDebit() {
        val p = read("VM-HDFCBK", "Rs.80.00 debited from a/c **1234 on 12-10-26 to VPA tea@ybl(CHAI POINT) UPI Ref No 412345678902. Never share OTP, PIN or CVV with anyone. Call 18002586161").parsed
        assertNotNull(p)
        assertEquals(80.0, p!!.amount, 0.001)
    }

    @Test
    fun confidentCapturesAreHighAndVagueOnesAreLower() {
        val full = read("HDFCBK", "Rs.250.00 debited from a/c **1234 to VPA amma@ybl(AMMA CANTEEN) UPI Ref No 412345678901").parsed!!
        val vague = read("CANBNK", "An amount of INR 250.00 has been DEBITED to your account XX1234 on 12/10/2026").parsed!!
        assertTrue(full.confidence >= 85)
        assertTrue(vague.confidence < full.confidence)
    }

    // ------------------------------------------------------------------ duplicates

    @Test
    fun aGpayAlertAndTheBankSmsForTheSamePaymentCountOnce() {
        val t = 1_000_000L
        val gpay = CaptureDedupe.Seen(t, 250.0, TransactionType.DEBIT, "", "gpay")
        // bank SMS arrives 40 seconds later from a different source
        assertTrue(CaptureDedupe.isDuplicate(listOf(gpay), 250.0, TransactionType.DEBIT, "412345678901", "messages", t + 40_000))
        // same reference number is always the same payment, whatever the timing
        val withRef = CaptureDedupe.Seen(t, 250.0, TransactionType.DEBIT, "412345678901", "messages")
        assertTrue(CaptureDedupe.isDuplicate(listOf(withRef), 250.0, TransactionType.DEBIT, "412345678901", "gpay", t + 3_600_000))
    }

    @Test
    fun twoGenuinePaymentsOfTheSameAmountAreKept() {
        val t = 1_000_000L
        val first = CaptureDedupe.Seen(t, 20.0, TransactionType.DEBIT, "", "gpay")
        // a second chai from the same app a few minutes later is a new payment
        assertFalse(CaptureDedupe.isDuplicate(listOf(first), 20.0, TransactionType.DEBIT, "", "gpay", t + 4 * 60_000))
        // a different amount or direction is never a duplicate
        assertFalse(CaptureDedupe.isDuplicate(listOf(first), 25.0, TransactionType.DEBIT, "", "messages", t + 10_000))
        assertFalse(CaptureDedupe.isDuplicate(listOf(first), 20.0, TransactionType.CREDIT, "", "messages", t + 10_000))
    }

    @Test
    fun aStatementRowIsMatchedToTheLivePaymentOnlyOnce() {
        val day = 1_000L
        val auto = listOf(
            StatementMatch.AutoRow(1, day, TransactionType.DEBIT, 250.0, "amma canteen"),
            StatementMatch.AutoRow(2, day, TransactionType.DEBIT, 250.0, "amma canteen")
        )
        val used = HashSet<Long>()
        val first = StatementMatch.find(auto, used, day, TransactionType.DEBIT, 250.0, "amma canteen")
        assertEquals(1L, first)
        used.add(first!!)
        assertEquals(2L, StatementMatch.find(auto, used, day, TransactionType.DEBIT, 250.0, "amma canteen"))
        used.add(2L)
        // a third identical row has no live payment left to match, so it is kept
        assertNull(StatementMatch.find(auto, used, day, TransactionType.DEBIT, 250.0, "amma canteen"))
        // a different payee or day is never matched
        assertNull(StatementMatch.find(auto, emptySet(), day, TransactionType.DEBIT, 250.0, "netflix"))
        assertNull(StatementMatch.find(auto, emptySet(), day + 1, TransactionType.DEBIT, 250.0, "amma canteen"))
        // when either side has no payee name, amount and day are enough
        assertEquals(1L, StatementMatch.find(auto, emptySet(), day, TransactionType.DEBIT, 250.0, ""))
    }

    // ------------------------------------------------------------- Word and Excel files

    private fun cell(text: String) = "<w:tc><w:tcPr/><w:p><w:r><w:t>$text</w:t></w:r></w:p></w:tc>"

    @Test
    fun readsAStatementTableFromAWordDocument() {
        val xml = "<w:document><w:body><w:p><w:r><w:t>Statement</w:t></w:r></w:p><w:tbl><w:tblPr/>" +
            "<w:tr><w:trPr/>" + cell("Date") + cell("Narration") + cell("Withdrawal Amt.") + cell("Deposit Amt.") + "</w:tr>" +
            "<w:tr>" + cell("05/01/24") + cell("UPI-CHAI &amp; SNACKS") + cell("40.00") + "<w:tc><w:p/></w:tc></w:tr>" +
            "<w:tr>" + cell("06/01/24") + cell("NEFT-STIPEND") + "<w:tc><w:p/></w:tc>" + cell("15,000.00") + "</w:tr>" +
            "</w:tbl></w:body></w:document>"
        val doc = DocxReader.parse(xml)
        assertEquals(1, doc.tables.size)
        assertEquals(listOf("Statement"), doc.paragraphs)
        val rows = StatementParsing.parseTable(doc.tables[0])
        assertEquals(2, rows.size)
        assertEquals("UPI-CHAI & SNACKS", rows[0].description)
        assertEquals(TransactionType.DEBIT, rows[0].type)
        assertEquals(40.0, rows[0].amount, 0.001)
        assertEquals(TransactionType.CREDIT, rows[1].type)
    }

    @Test
    fun aWordFileWithoutDocumentXmlIsRejected() {
        val bytes = java.io.ByteArrayOutputStream().also { out ->
            java.util.zip.ZipOutputStream(out).use { z ->
                z.putNextEntry(java.util.zip.ZipEntry("other.txt")); z.write(1); z.closeEntry()
            }
        }.toByteArray()
        try {
            DocxReader.read(java.io.ByteArrayInputStream(bytes))
            fail("should be rejected")
        } catch (e: StatementException) {
            // expected
        }
    }

    @Test
    fun excelExportIsWellFormedEscapedAndHasNoFormulas() {
        val date = LocalDate.of(2026, 10, 5)
        val rows = listOf(
            ExportRow(date, "UPI-SWIGGY & <Co>", 250.5, TransactionType.DEBIT, "Food & Dining", "late \"dinner\""),
            ExportRow(date, "=HYPERLINK(\"x\")", 15000.0, TransactionType.CREDIT, "Salary"),
            ExportRow(date, "ZERODHA", 5000.0, TransactionType.DEBIT, Categorizer.INVESTMENT)
        )
        val parts = HashMap<String, String>()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(XlsxWriter.build(rows))).use { z ->
            var e = z.nextEntry
            while (e != null) { parts[e.name] = z.readBytes().toString(Charsets.UTF_8); e = z.nextEntry }
        }
        val needed = listOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml")
        for (n in needed) assertTrue("missing part $n", n in parts)
        for ((name, text) in parts) {
            try {
                javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(org.xml.sax.InputSource(java.io.StringReader(text)))
            } catch (ex: Exception) {
                fail("$name is not well-formed XML: ${ex.message}")
            }
        }
        val serial = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.of(1899, 12, 30), date)
        val sheet1 = parts["xl/worksheets/sheet1.xml"]!!
        assertTrue(sheet1.contains("<v>$serial</v>"))          // a real Excel date, not text
        assertTrue(sheet1.contains("UPI-SWIGGY &amp; &lt;Co&gt;"))
        assertTrue(sheet1.contains("<v>250.5</v>"))
        assertFalse(sheet1.contains("<f>"))                       // nothing can run as a formula
        val sheet2 = parts["xl/worksheets/sheet2.xml"]!!
        assertTrue(sheet2.contains("Food &amp; Dining"))
        assertFalse(sheet2.contains("Investment"))                // investments are not spending
    }

    @Test
    fun anEmptyExcelExportStillOpens() {
        assertTrue(XlsxWriter.build(emptyList()).size > 500)
    }

    // ---- calendar and day sheet

    @Test
    fun calendarStartsOnMondayAndFillsWholeWeeks() {
        val dec = DayBook.cells(java.time.YearMonth.of(2026, 12)) // 1 Dec 2026 is a Tuesday
        assertEquals(35, dec.size)
        assertNull(dec[0])
        assertEquals(1, dec[1])
        assertEquals(31, dec[31])
        val feb = DayBook.cells(java.time.YearMonth.of(2027, 2)) // starts on a Monday, 28 days
        assertEquals(28, feb.size)
        assertEquals(1, feb[0])
    }

    @Test
    fun axisValuesAreRoundAndCoverTheData() {
        assertEquals(listOf(0.0, 4000.0, 8000.0, 12000.0), DayBook.ticks(12000.0))
        assertEquals(listOf(0.0, 5000.0, 10000.0, 15000.0), DayBook.ticks(15000.0))
        for (max in listOf(0.0, 1.0, 37.0, 999.0, 10040.0, 123456.0, 9876543.0)) {
            val t = DayBook.ticks(max)
            assertTrue("$max $t", t.last() >= max && t.size in 2..5)
        }
    }

    @Test
    fun sheetOpensOnTodayOrTheLastDayWithPayments() {
        val today = LocalDate.of(2026, 12, 26)
        val days = setOf(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 19), LocalDate.of(2026, 12, 2))
        assertEquals(today, DayBook.startDay(java.time.YearMonth.of(2026, 12), today, days))
        assertEquals(LocalDate.of(2026, 11, 19), DayBook.startDay(java.time.YearMonth.of(2026, 11), today, days))
        assertEquals(LocalDate.of(2026, 10, 1), DayBook.startDay(java.time.YearMonth.of(2026, 10), today, days))
    }

    @Test
    fun roomTodaySharesTheBudgetOverTheDaysLeft() {
        val today = LocalDate.of(2026, 12, 26) // 6 days left including today
        assertEquals(600.0, DayBook.roomToday(3600.0, 0.0, today), 0.001)
        // 340 already spent today: share is (3260 + 340) / 6 = 600, so 260 remains
        assertEquals(260.0, DayBook.roomToday(3260.0, 340.0, today), 0.001)
        assertTrue(DayBook.roomToday(-200.0, 100.0, today) < 0)
        // on the last day everything left can be spent
        assertEquals(500.0, DayBook.roomToday(500.0, 0.0, LocalDate.of(2026, 12, 31)), 0.001)
    }

    // ---- drawings

    @Test
    fun everyBuiltInCategoryHasAPicture() {
        val missing = Categorizer.allCategories.filter { Pictures.of(it) == null }
        assertEquals(emptyList<String>(), missing)
        assertNull(Pictures.of("Hostel canteen"))
    }

    @Test
    fun picturesStayInsideTheirTile() {
        for (name in Pictures.names) for (m in Pictures.of(name)!!) {
            assertTrue(name, m.points.all { it - m.radius >= 0f && it + m.radius <= 24f })
        }
    }

    @Test
    fun streetFitsEveryWidthAndCount() {
        for (width in listOf(280f, 348f, 700f)) for (n in 1..5) for (night in listOf(true, false)) {
            val shops = Street.arrange((1..n).map { Shop("Other", 1f / it) })
            assertEquals(n, shops.size)
            val marks = Street.build(width, shops, night, 1f)
            assertTrue(marks.isNotEmpty())
            for (m in marks) for (i in m.points.indices step 2) assertTrue(m.points[i + 1] in -1f..Street.HEIGHT + 1f)
            val w = Street.shopWidth(width, n)
            for (k in 0 until n) assertEquals(k, Street.hit(8f + w * (k + 0.5f), width, n))
            assertNull(Street.hit(2f, width, n))
        }
    }

    @Test
    fun runningTotalsClimbDayByDay() {
        val m = java.time.YearMonth.of(2026, 12)
        val spent = mapOf(LocalDate.of(2026, 12, 1) to 100.0, LocalDate.of(2026, 12, 3) to 50.0)
        assertEquals(listOf(100.0, 100.0, 150.0), DayBook.runningTotals(m, 3) { spent[it] ?: 0.0 })
    }
}
