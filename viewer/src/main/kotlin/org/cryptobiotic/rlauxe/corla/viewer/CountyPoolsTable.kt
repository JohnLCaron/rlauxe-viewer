/*
 * Copyright (c) 2026 John L. Caron
 * See LICENSE for license information.
 */
package org.cryptobiotic.rlauxe.corla.viewer

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.beans.BeanTable
import org.cryptobiotic.rlauxe.beans.TableBeanProperty
import org.cryptobiotic.rlauxe.beans.printTable
import org.cryptobiotic.rlauxe.beans.showContestWithDesc
import org.cryptobiotic.rlauxe.core.ContestInfo
import org.cryptobiotic.rlauxe.core.CountyTabulation
import org.cryptobiotic.rlauxe.estimate.Vunder
import org.cryptobiotic.rlauxe.persist.AuditRecordIF
import org.cryptobiotic.rlauxe.persist.CountyAuditRecord
import org.cryptobiotic.rlauxe.strata.Stratum
import org.cryptobiotic.rlauxe.util.ContestTabulation
import org.cryptobiotic.rlauxe.util.dfn
import org.cryptobiotic.rlauxe.util.nfn
import org.cryptobiotic.rlauxe.util.trunc
import org.cryptobiotic.rlauxe.viewer.AuditRecordViewerIF
import org.cryptobiotic.rlauxe.viewer.StyleTable
import org.cryptobiotic.rlauxe.workflow.PersistedAuditManager
import ucar.ui.widget.BAMutil
import ucar.ui.widget.IndependentWindow
import ucar.ui.widget.TextHistoryPane
import ucar.util.prefs.PreferencesExt
import java.awt.BorderLayout
import java.awt.event.ActionEvent
import javax.swing.AbstractAction
import javax.swing.JPanel
import javax.swing.JSplitPane
import javax.swing.event.ListSelectionEvent
import javax.swing.event.ListSelectionListener

private val logger = KotlinLogging.logger("CountyPoolsTable")

class CountyPoolsTable(
    val prefs: PreferencesExt,
    val infoTA: TextHistoryPane,
    val infoWindow: IndependentWindow,
    fontSize: Float,
) : JPanel(), AuditRecordViewerIF {
    private val countyTable: BeanTable<CountyPoolsBean>
    private val styleTable: BeanTable<StyleTable.StyleBean>
    private val countyContestTable: BeanTable<CountyContestBean>

    // TextHistoryPane localInfo = new TextHistoryPane();
    private val split1: JSplitPane
    private val split2: JSplitPane

    private var auditRecordLocation: String? = "none"
    private var countyRecord: CountyAuditRecord? = null
    var mvrManager: PersistedAuditManager? = null
    var infos: Map<Int, ContestInfo> = emptyMap()
    var countyCvrPoolsMap: Map<String, CountyTabulation> = emptyMap()

    init {
        countyTable = BeanTable(
            CountyPoolsBean::class.java, prefs.node("countyCardPool") as PreferencesExt, false,
            "CountyTabulation", "CountyTabulation", null
        )
        countyTable.addPopupOption(
            "Show CountyPool",
            countyTable.makeShowAction(infoTA, infoWindow,) { bean: CountyPoolsBean -> showCountyPool(bean) }
        )
        countyTable.addPopupOption(
            "Print Table", countyTable.makeShowAction(infoTA, infoWindow)
                { printTable(countyTable, CountyPoolsBean.beanProperties,"countyPool") }
            )
        countyTable.addListSelectionListener(ListSelectionListener { e: ListSelectionEvent ->
            val selected = countyTable.getSelectedBean()
            if (selected != null) {
                setSelectedCounty(selected)
            }
        })

        countyContestTable = BeanTable(
            CountyContestBean::class.java, prefs.node("contestTable") as PreferencesExt, false,
            "Auditcenter and cvr subtotals for all Contests in selected County", "ContestTabulation", null
        )
        countyContestTable.addPopupOption(
            "Show County Contest",
            countyContestTable.makeShowAction(infoTA, infoWindow) { bean: CountyContestBean -> showCountyContest(bean) }
        )

        styleTable = BeanTable(
            StyleTable.StyleBean::class.java, prefs.node("styleTable") as PreferencesExt, false,
            "Style", "Style", null
        )
        styleTable.addPopupOption(
            "Show use in Contests",
            styleTable.makeShowAction(infoTA, infoWindow) { bean: StyleTable.StyleBean -> showCountyStyle(bean) }
        )

        setFontSize(fontSize)

        // layout of tables
        split1 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, countyTable, countyContestTable)
        split1.setDividerLocation(prefs.getInt("splitPos1", 200))
        split2 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, split1, styleTable)
        split2.setDividerLocation(prefs.getInt("splitPos2", 600))

        setLayout(BorderLayout())
        add(split2, BorderLayout.CENTER)

        logger.debug { "CountyPoolsTable init" }
    }

    // actions on right side of Audit record chooser
    fun getActions(container: JPanel) {
        val readMvrAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) {
                val selected = countyTable.getSelectedBean()
                if (selected != null) {
                    // readMvrTabulation(selected)
                }
            }
        }
        BAMutil.setActionProperties(readMvrAction, "sunrise-icon.png", "Read Mvr Tabulation", false, 'T'.code, -1)
        BAMutil.addActionToContainer(container, readMvrAction)
    }

    override fun setFontSize(size: Float) {
        countyTable.setFontSize(size)
        countyContestTable.setFontSize(size)
        styleTable.setFontSize(size)
    }

    override fun setAuditRecord(auditRecord: AuditRecordIF): Boolean {
        logger.debug { "setAuditRecord ${auditRecord.topdir}" }
        countyTable.setBeans(emptyList())
        countyContestTable.setBeans(emptyList())
        styleTable.setBeans(emptyList())

        if (auditRecord !is CountyAuditRecord) return false
        this.countyRecord = auditRecord
        this.mvrManager = PersistedAuditManager(this.countyRecord!!, false)

        val countyPools = mvrManager!!.countyTabulations()
        if (countyPools == null) return false

        // val countyCvrs = mvrManager!!.countyCvrPools() //.associateBy { it.countyName }
        // this.countyCvrPoolsMap = if (countyCvrs == null) emptyMap() else countyCvrs.associateBy { it.countyName }
        // TODO     fun CountyAuditRecord.readCountyCvrsAndTabulate(countyName: String) : Map<Int, ContestTabulation> ?? or write cvrPools again in ElectionBuilder
        logger.debug { "read countyCvrPools=" + countyCvrPoolsMap.size }

        this.infos = auditRecord.contests.associate { it.contest.info().id to it.contest.info() }
        val strata = countyRecord!!.strata.associateBy { it.strataName }

        val beanList = mutableListOf<CountyPoolsBean>()
        countyPools.forEach {
            val stratum = strata[it.countyName]
            if (stratum != null) {
                val bean = CountyPoolsBean(it, stratum)
                val cvrTabs = this.countyCvrPoolsMap[it.countyName]
                if (cvrTabs != null)
                    bean.cvrTabs = cvrTabs.contestTabs
                beanList.add(bean)
            } else {
                logger.warn { "No countyData for ${it.countyName}" }
            }
        }
        countyTable.setBeans(beanList)

        return true
    }

    fun setSelectedCounty(countyBean: CountyPoolsBean) {
        countyContestTable.setBeans(emptyList())
        styleTable.setBeans(emptyList())

        val styleNCards = mutableMapOf<Int, Int>()

        val sbeanList = mutableListOf<StyleTable.StyleBean>()
        countyBean.countyPool.styles.forEach { style ->
            sbeanList.add( StyleTable.StyleBean(style))

            style.possibleContests().forEach { contestId ->
                val contestNcard: Int = styleNCards.getOrPut(contestId) { 0 }
                styleNCards[contestId] = contestNcard + style.ncards()
            }
        }
        styleTable.setBeans(sbeanList)

        val beanList = mutableListOf<CountyContestBean>()
        countyBean.countyPool.contestTabs.forEach { (id, tab) ->
            val info = this.infos[id]!!
            val auditcenterBean = CountyContestBean(countyBean, info, tab, false)
            beanList.add( auditcenterBean )
            val cvrTab = countyBean.cvrTabs[id]
            if (cvrTab != null) {
                val mvrBean = CountyContestBean(countyBean, info, cvrTab, true)
                mvrBean.acBean = auditcenterBean
                beanList.add(mvrBean)
            }
        }
        countyContestTable.setBeans(beanList)
    }

    override fun saveState() {
        countyTable.saveState(false)
        styleTable.saveState(false)
        countyContestTable.saveState(false)

        prefs.putInt("splitPos1", split1.getDividerLocation())
        prefs.putInt("splitPos2", split2.getDividerLocation())
    }

    fun showCountyContest(bean: CountyContestBean) = buildString {
        append(showContestWithDesc(bean, countyContestTable.tableModel, null))

        // appendLine(countyContestTable.tableModel.showBean(this, CountyContestBean.beanProperties))
        appendLine(bean.contestTab)
        appendLine(bean.vunderTab)
        appendLine()
        appendLine("Used in Styles:")
        styleTable.beans.forEach { styleBean ->
            if (styleBean.style.hasContest(bean.contestId)) {
                appendLine("  ${styleBean.style}")
            }
        }
    }

    fun showCountyStyle(bean: StyleTable.StyleBean) = buildString {
        appendLine(bean.style)
        appendLine("Used in Contests:")
        appendLine(CountyContestBean.header)

        countyContestTable.beans.forEach { contestBean ->
            if (bean.style.hasContest(contestBean.contestId)) {
                appendLine(contestBean.show())
            }
        }
    }

    fun showCountyPool(bean: CountyPoolsBean) = buildString {
        appendLine(countyTable.tableModel.showBean(bean, CountyPoolsBean.beanProperties))
        append(bean.show())
    }

    ////////////////////////////////////////////////////////////////

    class CountyPoolsBean(val countyPool: CountyTabulation, val stratum: Stratum) {
        val countyName = countyPool.countyName
        val countyPoolId = countyPool.countyPoolsId
        val totalCards = countyPool.cardCount

        // val nmvrs = countyData.nmvrs
        val population = stratum.population
        val diffCards = population - totalCards
        val diffCardsPct = (population - totalCards) / population.toDouble()

        var cvrTabs: Map<Int, ContestTabulation> = emptyMap()

        val acNvotes = countyPool.contestTabs.values.sumOf { it.nvotes() }
        fun getCvrNvotes() = cvrTabs.values.sumOf { it.nvotes() }

        fun getDiffNvotes() : Int {
            return (acNvotes - getCvrNvotes())
        }
        fun getPctDiffNvotes() : Double {
            return (acNvotes - getCvrNvotes()) / acNvotes.toDouble()
        }

        fun show() = buildString {
            appendLine(stratum.toString())
            val totalCards = countyPool.styles.sumOf { it.ncards() }
            appendLine("sum of countyPool.styles.ncards() = ${totalCards} ")
        }

        companion object {
            @JvmStatic
            fun hiddenProperties() = "countyPool countyData cvrTabs"

            @JvmStatic
            val beanProperties = listOf(
                TableBeanProperty("countyName", "county name"),
                TableBeanProperty("countyPoolId", "county name"),
                TableBeanProperty("population", "county population from round.ballotCardCount"),
                TableBeanProperty("totalCards", "number of cvrs in the pool"),
                TableBeanProperty("diffCards", "population - totalCards"),
                TableBeanProperty("diffCardsPct", "(population - totalCards)/population"),
                TableBeanProperty("acNvotes", "auditcenter.votes"),
                TableBeanProperty("cvrNvotes", "cvr.votes"),
                TableBeanProperty("diffNvotes", "auditcenter.votes - cvr.votes"),
                TableBeanProperty("pctDiffNvotes", "(auditcenter.votes - cvr.votes)/auditcenter.votes"),
            )
        }
    }

    // all the contests in this county
    class CountyContestBean(val countyBean: CountyPoolsBean, val info: ContestInfo, val contestTab: ContestTabulation, val isMvrs: Boolean) {
        val contestId: Int
        val contestName: String
        val countyPoolId = countyBean.countyPoolId
        val vunderTab: Vunder
        var acBean: CountyContestBean? = null

        init {
            contestId = contestTab.contestId
            contestName = info.name
            vunderTab = contestTab.votesAndUndervotes(Pair(countyBean.countyName, countyBean.countyPoolId), contestTab.ncards(), true)
        }

        val undervotes = vunderTab.undervotes  // vunder properly calculates when voteForN > 1
        val uvPct = undervotes / (contestTab.voteForN * contestTab.ncards()).toDouble()
        val voteForN = contestTab.voteForN
        // val missing = vunderTab.missing
        val votes = vunderTab.cands().toString()

        val nvotes = vunderTab.nvotes
        fun getDiffNvotes() : Int {
            return if (acBean == null) -1 else (acBean!!.nvotes - vunderTab.nvotes)
        }
        fun getPctDiffNvotes() : String {
            return if (acBean == null) "" else dfn((acBean!!.nvotes - vunderTab.nvotes) / acBean!!.nvotes.toDouble(), 4)
        }

        val estNcards = contestTab.ncards()
        val source = if (isMvrs) "cvrs" else "auditcenter"

        fun getNCounties(): String {
            val CORLAcounties = info.metadata.get("CanonicalCounties")
            if (CORLAcounties == null) return "N/A"
            val toks: List<String> = CORLAcounties.split(",".toRegex()).dropLastWhile { it.isEmpty() }
            if (toks.size == 1) return toks[0]
            return String.format("%02d", toks.size)
        }

        fun show() = buildString {
            append("${nfn(contestId, 3)}, ${trunc(contestName, 40)},    ${nfn(contestTab.ncards(), 6)}, ") // ${trunc(votes, 25)}, ")
            append("    ${nfn(nvotes, 6)},   ${nfn(undervotes, 6)},    ${dfn(uvPct, 2)}")
        }

        companion object {
            val header = " id,                                     name, tabNCards, styleNCards, diffNCards, nvotes, undervotes, uvPct"

            @JvmStatic
            fun hiddenProperties() = "countyBean contestTab vunderTab info acBean mvrs"

            @JvmStatic
            val beanProperties = listOf(
                TableBeanProperty("contestId", "contest Id"),
                TableBeanProperty("contestName", "contest name"),
                TableBeanProperty("diffNVotes", "auditcenter.votes - cvr.votes"),
                TableBeanProperty("pctDiffNVotes", "(auditcenter.votes - cvr.votes)/auditcenter.votes"),
            )

        }
    }
}
