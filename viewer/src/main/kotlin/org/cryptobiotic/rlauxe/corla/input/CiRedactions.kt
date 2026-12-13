/*
 * Copyright (c) 2026 John L. Caron
 * See LICENSE for license information.
 */
package org.cryptobiotic.rlauxe.corla.input

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.beans.BeanTable
import org.cryptobiotic.rlauxe.beans.TableBeanProperty
import org.cryptobiotic.rlauxe.corlaCounty.CountyCardsFromManifest
import org.cryptobiotic.rlauxe.corlacvr.CardStyleId
import org.cryptobiotic.rlauxe.corlacvr.CvrCardStyle
import org.cryptobiotic.rlauxe.corlacvr.CvrRow
import org.cryptobiotic.rlauxe.corlacvr.CvrSchema
import org.cryptobiotic.rlauxe.corlacvr.RedactedGroup
import org.cryptobiotic.rlauxe.corlacvr.cleanCsvString
import org.cryptobiotic.rlauxe.util.nfn
import org.cryptobiotic.rlauxe.util.sfn
import org.cryptobiotic.rlauxe.viewer.SubPanelIF
import ucar.ui.widget.IndependentWindow
import ucar.ui.widget.TextHistoryPane
import ucar.util.prefs.PreferencesExt
import java.awt.BorderLayout
import javax.swing.JPanel
import javax.swing.JSplitPane

private val logger = KotlinLogging.logger("CiRedactions")

class CiRedactions(
    val prefs: PreferencesExt,
    val infoTA: TextHistoryPane,
    val infoWindow: IndependentWindow,
    fontSize: Float,
) : JPanel(), SubPanelIF {

    val tables = mutableListOf<BeanTable<out Any>>()

    val redactionTable: BeanTable<RedactionBean>
    val rowTable: BeanTable<RedactedRowBean>
    val precinctStyleTable: BeanTable<PrecinctStyleBean>

    val localInfo = TextHistoryPane()
    val split1: JSplitPane
    val split2: JSplitPane

    init {
        redactionTable = BeanTable(
            RedactionBean::class.java, prefs.node("redactionTable") as PreferencesExt, false,
            "Redaction Aggregations", "RedactionGroup", null)
        //redactionTable.addListSelectionListener { e: ListSelectionEvent? ->
        //    val bean = redactionTable.getSelectedBean()
        //    if (bean != null) setSelectedRow(bean) }
        redactionTable.addPopupOption(
            "Show Redaction",
            redactionTable.makeShowAction(infoTA, infoWindow) { bean: RedactionBean -> showRedaction(bean) }
        )
        tables.add(redactionTable)

        rowTable = BeanTable(
            RedactedRowBean::class.java, prefs.node("cvrTable") as PreferencesExt, false,
            "Redacted Cvr Row", "CvrRow", null
        )
        rowTable.addPopupOption (
            "Show Redacted  Row",
            rowTable.makeShowAction(infoTA, infoWindow) { bean: RedactedRowBean -> showCvr(bean) }
        )
        tables.add(rowTable)

        precinctStyleTable = BeanTable(
            PrecinctStyleBean::class.java, prefs.node("precinctStyleTable") as PreferencesExt, false,
            "Precinct Styles", "CvrRow", null
        )
        tables.add(precinctStyleTable)

        setFontSize(fontSize)

        // layout of tables
        split1 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, redactionTable, rowTable)
        split1.setDividerLocation(prefs.getInt("splitPos1", 200))
        split2 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, split1, precinctStyleTable)
        split2.setDividerLocation(prefs.getInt("splitPos2", 1200))

        setLayout(BorderLayout())
        add(split2, BorderLayout.CENTER)

        logger.debug { "CiRedactions init" }
    }

    fun showRedaction(bean: RedactionBean) = buildString {
        appendLine(redactionTable.tableModel.showBean(bean, RedactionBean.beanProperties))
        appendLine("Accumulation")
        bean.redactedGroup.candVotes.toSortedMap().forEach {
            appendLine("  $it")
        }
    }

    fun showCvr(bean: RedactedRowBean) = buildString {
        appendLine(bean.row)
        appendLine()
        appendLine(bean.styles)
        // ?? appendLine("B${bean.row.batchId}_T${bean.row.tabulatorNum}_R${bean.row.recordId}") // example B28_T30_R68
    }

    fun setCountyInput(countyCards: CountyCardsFromManifest?) {
        if (countyCards == null) return
        logger.debug { "CiRedactions setCountyInput" }
        val ncontests = countyCards.corlaCvrs.schema.contests.size

        redactionTable.setBeans(null)

        val redaction = countyCards.corlaCvrs.redaction()
        if (redaction.groups().isNotEmpty()) {
            val first = redaction.groups().first()
            val totalGroup = RedactedGroup("---Totals---", first.firstCsv, first.corlaCvrs) // adds the first group
            totalGroup.fixedNcards = null

            val beanList = mutableListOf<RedactionBean>()
            var firstGroup = true
            redaction.groups().forEach {
                beanList.add(RedactionBean(it))
                if (!firstGroup) {
                    totalGroup.merge(it) // this adds nlines
                    totalGroup.setNcards += it.ncards()
                }
                firstGroup = false
            }
            beanList.add(RedactionBean(totalGroup))

            redactionTable.setBeans(beanList)
        }

        val beanList2 = mutableListOf<RedactedRowBean>()
        redaction.redactedRows().forEach { redactedRow ->
            beanList2.add(RedactedRowBean(redactedRow, ncontests))
        }
        rowTable.setBeans(beanList2)

        val cardStyleMap = countyCards.corlaCvrs.cardStyleMap()
        val precinctStyles = mutableMapOf<PrecinctCardStyle, PrecinctCardStyle>()
        countyCards.corlaCvrs.cvrs().forEach { cvr ->
            val cleanBallotType = cleanCsvString(cvr.ballotType) // no commas
            val cvrStyleId = CardStyleId(cleanBallotType, cvr.contests())
            val cardStyle = cardStyleMap[cvrStyleId]!!
            val key = PrecinctCardStyle(cardStyle, cvr.precinctPortion ?: "")
            val precinctStyle = precinctStyles.getOrPut(key) { key }
            precinctStyle.ncards++
        }

        val beanList = mutableListOf<PrecinctStyleBean>()
        precinctStyles.values.forEach {
            beanList.add(PrecinctStyleBean(it))
        }
        precinctStyleTable.setBeans(beanList)
    }

    /*
    fun setSelectedRow(bean: RedactionBean) {
        val beanList = mutableListOf<CvrRowBean>()
        bean.redactedGroup.redactedRows().forEach { redactedRow ->
            beanList.add(CvrRowBean(redactedRow))
        }
        cvrTable.setBeans(beanList)
    } */

    override fun setFontSize(size: Float) {
        tables.forEach { it.setFontSize(size) }
    }

    override fun saveState() {
        tables.forEach { it.saveState(false) }
        prefs.putInt("splitPos1", split1.getDividerLocation())
        prefs.putInt("splitPos2", split2.getDividerLocation())
    }

    ////////////////////////////////////////////////////////////////

    // data class SchemaContestInfo(val contestIdx: Int, val contestName: String, val startCol: Int, val ncols: Int) {
    //    val isIRV: Boolean
    //    val nchoices: Int
    //    val voteForN: Int
    class RedactionBean(val redactedGroup: RedactedGroup) {
        val groupName = redactedGroup.groupName
        val nlines = redactedGroup.nlines
        val fixedNcards = redactedGroup.fixedNcards
        val ncards = redactedGroup.ncards()
        val minVotes = redactedGroup.minCards()
        val singleCards = redactedGroup.singleCards
        val totalVotes = redactedGroup.totalVotes()
        val contests = redactedGroup.contests().sorted()
        val ncontests = redactedGroup.contests().size

        companion object {
            @JvmStatic
            fun hiddenProperties() = "redaction redactedGroup"

            @JvmStatic
            val beanProperties = listOf(
                TableBeanProperty("groupName", "name, may be the ballot type or style"),
                TableBeanProperty("nlines", "number of CVR rows"),
                TableBeanProperty("fixedNcards", "if ncards was given in the CVR file"),
                TableBeanProperty("ncards", "estimated number of cards"),
                TableBeanProperty("minVotes", "min number of cards needed for the vote subtotal"),
                TableBeanProperty("singleCards", "from a single row"),
                TableBeanProperty("totalVotes", "total number of votes"),
                TableBeanProperty("contests", "contest ids in the subtotal"),
            )

        }
    }

    class RedactedRowBean(val row: CvrRow, val ncontests: Int) {
        val cvrNumber = row.cvrNumber
        val tabulatorNum = row.tabulatorNum
        val batchId = row.batchId
        val recordId = row.recordId
        val imprintedId = row.imprintedId
        val ballotType = row.ballotType
        val precinctPortion = row.precinctPortion

        val styles = buildString {
            val style = row.contestVotes.map { it.contestId }
            if (style.size == ncontests) append("all")
            else append(style)
            // could also try to lookup the style
        }

        fun show(schema: CvrSchema) = buildString {
            appendLine(row.toString())
            row.contestVotes.forEach {
                val contest = schema.contests.get(it.contestId)
                append("  contest: ${sfn(contest.contestName, 60)} (${nfn(it.contestId, 3)}), ")
                appendLine(" candidate votes: ${it.candVotes()}")
            }
        }

        companion object {
            @JvmStatic
            fun hiddenProperties() = "row"
        }
    }

    data class PrecinctCardStyle(val cardStyle: CvrCardStyle, val precinct: String) {
        var ncards = 0
    }

    class PrecinctStyleBean(precinctStyle: PrecinctCardStyle) {
        val cardType = precinctStyle.cardStyle.cardStyle
        val contestIds = precinctStyle.cardStyle.contestIds
        val ncards = precinctStyle.ncards
        val precinctPortion = precinctStyle.precinct

        companion object {
            @JvmStatic
            fun hiddenProperties() = "unique"
        }
    }
}
