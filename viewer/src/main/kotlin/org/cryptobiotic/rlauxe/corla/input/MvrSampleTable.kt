/*
 * Copyright (c) 2026 John L. Caron
 * See LICENSE for license information.
 */
package org.cryptobiotic.rlauxe.corla.input

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.co.input.AuditReason
import org.cryptobiotic.rlauxe.co.input.MvrComparison
import org.cryptobiotic.rlauxe.beans.BeanTable
import org.cryptobiotic.rlauxe.beans.TableBeanProperty
import org.cryptobiotic.rlauxe.co.auditcenter.MvrComparisonLine
import org.cryptobiotic.rlauxe.co.input.MvrFromActivity
import org.cryptobiotic.rlauxe.co.election.ElectionInput
import org.cryptobiotic.rlauxe.co.input.CountMvrErrors
import org.cryptobiotic.rlauxe.viewer.SubPanelIF
import ucar.ui.widget.IndependentWindow
import ucar.ui.widget.TextHistoryPane
import ucar.util.prefs.PreferencesExt
import java.awt.BorderLayout
import javax.swing.JPanel
import javax.swing.JSplitPane

private val logger = KotlinLogging.logger("MvrSampleTable")

class MvrSampleTable(
    val prefs: PreferencesExt,
    val infoTA: TextHistoryPane,
    val infoWindow: IndependentWindow,
    fontSize: Float,
) : JPanel(), SubPanelIF {

    val tables = mutableListOf<BeanTable<out Any>>()
    private val mvrInfoTable: BeanTable<MvrMergedComparisonBean>
    private val comparisonLineTable: BeanTable<ComparisionLineBean>
    // val localInfo = TextHistoryPane()
    private val split1: JSplitPane
    // private val split2: JSplitPane

    var contestMvrComparisons: CountMvrErrors? = null

    init {

        mvrInfoTable = BeanTable(
            MvrMergedComparisonBean::class.java, prefs.node("MvrInfoBean") as PreferencesExt, false,
            "Mvr", "MvrMergedComparison", null
        )
        mvrInfoTable.addListSelectionListener {
            val selected = mvrInfoTable.getSelectedBean()
            if (selected != null) setSelectedSample(selected)
        }
        tables.add(mvrInfoTable)

        comparisonLineTable = BeanTable(
            ComparisionLineBean::class.java, prefs.node("comparisonLineTable") as PreferencesExt, false,
            "Comparison Line", "Mvr", null
        )
        tables.add(comparisonLineTable)

        setFontSize(fontSize)

        // layout of tables
        split1 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, mvrInfoTable, comparisonLineTable)
        split1.setDividerLocation(prefs.getInt("splitPos1", 200))
        //split2 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, split1, comparisonLineTable)
        //split2.setDividerLocation(prefs.getInt("splitPos2", 600))

        setLayout(BorderLayout())
        add(split1, BorderLayout.CENTER)

        logger.debug { "MvrSampleTable init" }
    }

    fun setColoradoInput(stateInput: ElectionInput, county: String?) {
        logger.debug { "MvrSampleTable setColoradoInput ${stateInput.name()} $county" }
        contestMvrComparisons = CountMvrErrors(stateInput, stateInput.mergedContestInfo, keepLines = true)

        mvrInfoTable.setBeans(null)
        comparisonLineTable.setBeans(null)

        if (county != null) {
            val mvrInfos: List<MvrFromActivity> = contestMvrComparisons!!.getMvrsForCounty(county)
            logger.debug { "mvrSampleTable ${mvrInfos.size} mvrs" }
            val beans = mutableListOf<MvrMergedComparisonBean>()
            mvrInfos.forEach { mvr ->
                beans.add(MvrMergedComparisonBean(mvr))
            }
            mvrInfoTable.setBeans(beans)
            logger.debug { "mvrSampleTable setCountyMvrs added ${beans.size} mvrs" }
        } else {
            val mvrInfos: Iterator<MvrFromActivity> = contestMvrComparisons!!.getMvrs()
            val beans = mutableListOf<MvrMergedComparisonBean>()
            mvrInfos.forEach { mvr ->
                beans.add(MvrMergedComparisonBean(mvr))
            }
            mvrInfoTable.setBeans(beans)
            logger.debug { "mvrSampleTable setCountyMvrs added ${beans.size} mvrs" }
        }
    }

    fun setSelectedSample(bean: MvrMergedComparisonBean) {
        comparisonLineTable.setBeans(bean.mvr.lines.map { ComparisionLineBean(it, bean.mvr.auditReason) })
    }

    override fun setFontSize(size: Float) {
        tables.forEach { it.setFontSize(size) }
    }

    override fun saveState() {
        tables.forEach { it.saveState(false) }

        prefs.putInt("splitPos1", split1.getDividerLocation())
        //prefs.putInt("splitPos2", split2.getDividerLocation())
    }

    /* fun showCanonicalContest(bean: CanonicalContestBean) = buildString {
        append(showContestWithDesc(bean, contestTable.tableModel, null))

        appendLine(bean.contest.toString())
    } */

    //////////////////////////////////////////////////////

    class MvrMergedComparisonBean(val mvr: MvrFromActivity) {
        val dbid = mvr.dbId
        val county = mvr.county
        val imprintedId = ImprintedId(mvr.imprintedId)
        val discrepency = mvr.discrepency
        val revision = mvr.revision
        val auditReason = mvr.auditReason
        val timeOfSubmission = mvr.timeOfSubmission

        // val prn = mvr.prn // this is Corla random number modulo county size
        val seq = mvr.seq
        val duplicate = mvr.mult - 1

        val disagree = if (mvr.lines == null) 0 else mvr.lines!!.filter { it.choice_per_voting_computer != it.audit_board_selection }.count()

        companion object {
            @JvmStatic
            fun hiddenProperties() = "mvr"

            @JvmStatic
            val beanProperties = listOf(
                TableBeanProperty("dbid", "CORLA internal database id"),
                TableBeanProperty("county", "county name"),
                TableBeanProperty("imprintedId", "mvr imprintedId"),
                TableBeanProperty("discrepency", "mvr discrepency score"),
                TableBeanProperty("revision", "mvr revision"),
                TableBeanProperty("auditReason", "drawn for statewide sample, else county sample"),
                TableBeanProperty("timeOfSubmission", "time of submission"),
                TableBeanProperty("disagree", "number of choices that disagreed with CVR"),
                TableBeanProperty("prn", "psuedo random number"),
                TableBeanProperty("seq", "sequence in county or statewide draw"),
                TableBeanProperty("duplicate", "number of duplicate times the card was drawn"),
            )
        }
    }

    // data class ComparisonLine(
    //    val countyName: String,
    //    val contestName: String,
    //    val imprintedId: String,
    //    val ballotType: String,
    //    val cvrChoice: String,
    //    val mvrChoice: String,
    //    val dbId: Int, // apparently the opaque "db creation id"
    //    val statewide: Boolean,
    //)
    class ComparisionLineBean(line: MvrComparisonLine, auditReason: AuditReason) {
        val countyName = line.county_name    // could live on the mvr
        val contest = line.contest_name     // could live on the mvr
        val imprintedId = line.imprinted_id     // could live on the mvr
        val ballotType = line.ballot_type   // could live on the mvr
        val cvrChoice = line.choice_per_voting_computer
        val mvrChoice = line.audit_board_selection
        val comment = line.audit_board_comment
        val disagree = line.choice_per_voting_computer != line.audit_board_selection
        val target = auditReason
    }
}

class ImprintedId(val id: String): Comparable<ImprintedId> {
    val token: List<Int?>

    init {
        token = id.split("-").map{ it.toIntOrNull() }
    }

    override fun compareTo(other: ImprintedId) = COMPARATOR.compare(this, other)
    override fun toString() = id

    companion object {
        private val COMPARATOR = compareBy<ImprintedId> { it.token[0] }
            .thenBy { it.token[1] }
            .thenBy { it.token[2] }
    }
}