package org.cryptobiotic.rlauxe.corla.viewer

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.workflow.Config
import org.cryptobiotic.rlauxe.workflow.ContestRound
import org.cryptobiotic.rlauxe.beans.BeanProperties
import org.cryptobiotic.rlauxe.beans.BeanTable
import org.cryptobiotic.rlauxe.beans.TableBeanProperty
import org.cryptobiotic.rlauxe.bridge.Naming
import org.cryptobiotic.rlauxe.co.auditcenter.ContestSamples
import org.cryptobiotic.rlauxe.co.corla.estimateCorla
import org.cryptobiotic.rlauxe.co.county.estCountySamples
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.AuditRecordIF
import org.cryptobiotic.rlauxe.persist.CountyAuditRecord
import org.cryptobiotic.rlauxe.persist.CountyContestData
import org.cryptobiotic.rlauxe.util.Locations.cases
import org.cryptobiotic.rlauxe.util.Welford
import org.cryptobiotic.rlauxe.util.calcProbabilityMassFunction
import org.cryptobiotic.rlauxe.util.dfn
import org.cryptobiotic.rlauxe.util.doubleIsClose
import org.cryptobiotic.rlauxe.util.nfn
import org.cryptobiotic.rlauxe.util.roundToClosest
import org.cryptobiotic.rlauxe.util.sfn
import org.cryptobiotic.rlauxe.util.showDeciles
import org.cryptobiotic.rlauxe.util.showDecilesShort
import org.cryptobiotic.rlauxe.viewer.AuditRecordViewerIF
import org.cryptobiotic.rlauxe.viewer.INFO_BOUNDS
import ucar.ui.widget.BAMutil
import ucar.ui.widget.IndependentWindow
import ucar.ui.widget.TextHistoryPane
import ucar.util.prefs.PreferencesExt
import java.awt.BorderLayout
import java.awt.Rectangle
import java.awt.event.ActionEvent
import java.lang.Math.pow
import javax.swing.*
import kotlin.text.appendLine

// TODO County specific sampling tool
class CvClaudeSampling(
    private val prefs: PreferencesExt,
    infoTA: TextHistoryPane,
    infoWindow: IndependentWindow,
    fontSize: Float,
): JPanel(), AuditRecordViewerIF {

    private val localTA = TextHistoryPane()
    private val localWindow = IndependentWindow("CountySampling Report", BAMutil.getImage("rlauxe-logo.png"), JScrollPane(localTA))

    val samplingTable: BeanTable<CvClaudeSamplingBean>

    // private val split1: JSplitPane
    //private val split2: JSplitPane

    private var countyAudit: CountyAuditRecord? = null

    // var countyMap = emptyMap<String, CountyBean>()
    // var totalBean: CountyBean? = null

    // var contestMap = emptyMap<Int, ContestWithAssertions>()
    var contestRoundMap = emptyMap<Int, ContestRound>()
    var countyContestData = emptyList<CountyContestData>()
    var contestCounties =  mutableMapOf<Int, MutableList<CountyContestData>>() // contestId -> List<CountyContestData>, for each county

    private var config: Config? = null
    private var auditRiskLimit: Double = 0.0
    private var samplingChanged = false
    private var onlyShowInprogressContests = false

    init {
        localWindow.setBounds(prefs.getBean(INFO_BOUNDS, Rectangle(50, 50, 400, 40)) as Rectangle)

        samplingTable = BeanTable(
            CvClaudeSamplingBean::class.java, prefs.node("CvClaudeSampling") as PreferencesExt, false,
            "Compare to Claude Optimal Sampling", "ClaudeSampling", null
        )
        samplingTable.addPopupOption(
            "Show Row",
            samplingTable.makeShowAction(infoTA, infoWindow) { bean: CvClaudeSamplingBean -> showCountyContest((bean)) }
        )

        setFontSize(fontSize)

        // layout of tables
        // split1 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, countyTable, countyContestTable)
        // split1.setDividerLocation(prefs.getInt("splitPos1", 500))
        //split2 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, split1, countyContestTable)
        //split2.setDividerLocation(prefs.getInt("splitPos2", 1000))

        setLayout(BorderLayout())
        add(samplingTable, BorderLayout.CENTER)

        logger.debug { "CvClaudeSampling init" }
    }

    override fun setFontSize(size: Float) {
        // contestTable.setFontSize(size)
        samplingTable.setFontSize(size)
        localTA.setFontSize(size)
    }

    // TODO share the AuditRecord with CvContests, so changes to ContestRound affect both
    // So use functions, not values for those fields like include
    override fun setAuditRecord(auditRecord: AuditRecordIF): Boolean {
        val filename = "/home/stormy/dev/github/rla/rlauxe/cases/src/test/data/corla2020/2020-general.csv"
        // val filename = "/home/joncifer/IdeaProjects/rlauxe/cases/src/test/data/corla2020/2020-general.csv"
        val contestSamples = ContestSamples.readFromFile(filename).associateBy { it.contest }.toSortedMap()

        val auditRecord = auditRecord as AuditRecord
        config = auditRecord.config

        val contestRounds = auditRecord.contestRounds().first
        println("\ncontestRounds round 1 has ${contestRounds.size} contests")

        val beans = mutableListOf<CvClaudeSamplingBean>()
        contestRounds.values.forEach { round ->
            val contestSample = contestSamples[round.name]
            if (round.status.rank < 9 )
                beans.add(CvClaudeSamplingBean(auditRecord, round, contestSample, config!!.riskLimit))
        }
        samplingTable.setBeans(beans)
        logger.debug { "setAuditRecord set ${beans.size} CvClaudeSamplingBean"}
        return true
    }

    fun showCountyContest(countyContestBean: CvClaudeSamplingBean) = buildString {
        appendLine(samplingTable.tableModel.showBean(countyContestBean, BeanProperties.contests))
        appendLine()
        // append(countyContestBean.contestUA.show())
    }

    override fun saveState() {
        samplingTable.saveState(false)
        // countyTable.saveState(false)
        // prefs.putInt("splitPos1", split1.getDividerLocation())
        // prefs.putInt("splitPos2", split2.getDividerLocation())
        prefs.putBeanObject(INFO_BOUNDS, localWindow.getBounds())
    }

    companion object {
        private val logger = KotlinLogging.logger("ClaudeSampling")
    }
}

// data class CountyContestData(val countyName: String, val contestName: String, val id: Int, val voteDiff: Int, val votes: Map<Int, Int>)
class CvClaudeSamplingBean(val auditRecord: AuditRecord,
                           val contestRound: ContestRound,
                           val contestSamples: ContestSamples?,
                           val configLimit: Double
) {
    val contestUA: ContestWithAssertions = contestRound.contestUA

    fun getRound() = contestRound.roundIdx
    fun isDone() = contestRound.done
    fun isInclude() = contestRound.included
    val risk = auditRecord.contestMeasuredRisk(contestUA) ?: 1.0
    fun getEstMvrs() = contestRound.estMvrs
    fun getMaxMvrs() = contestRound.auditorMaxMvrs
    fun getRiskLimit() = contestRound.auditorWantRisk ?: configLimit

    fun getName() = contestUA.name
    fun getId() = contestUA.id
    fun getNc() = contestUA.Nc
    fun getNpop() = contestUA.Npop

    fun getTargeted(): String {
        if (contestSamples == null) {
            return "NoClaude"
        } else {
            val targetSamples = contestSamples.targeted == "yes"
            return when {
                (targetSamples == contestRound.targeted) -> contestSamples.targeted
                (targetSamples) -> "onlyClaude"
                (contestRound.targeted) -> "onlyRound"
                else -> "wtf"
            }
        }
    }
    val claudeTarget = contestSamples?.targeted
    val rlauxeTarget = contestRound.targeted

    val risk_limit = contestSamples?.risk_limit
    val diluted_margin = contestSamples?.diluted_margin

    //val claudeTargeted = contestSamples?.targeted ?: "N/A"
    val samples = contestSamples?.samples
    val mean_cards = contestSamples?.mean_cards
    val cleanRisk = contestSamples?.risk_clean
    val cards = contestSamples?.cards
    val mean_risk = contestSamples?.mean_risk
    val cardDist = if (contestSamples == null) "" else "${contestSamples.mean_cards} +/- ${contestSamples.sd_cards}"
    val sampleDiff = if (contestSamples == null) null else getHaveMvrs() - contestSamples.mean_cards
    val km_samples = if (contestSamples == null || contestSamples.risk_limit == null) null else estimateCorla(contestSamples.risk_limit!!, contestSamples.diluted_margin)

    fun getRiskDiff(): Double? {
        return if (contestSamples == null || contestRound.targeted) {
            if (risk <= getRiskLimit()) null else risk - getRiskLimit()
        } else {
            if (risk <= getRiskLimit()) null else risk - mean_risk!!
        }
    }

    fun getNoerror(): Double {
        val noerror = contestUA.minNoerror()
        return noerror ?: 0.0
    }

    fun getHaveMvrs() = contestRound.haveSampleSize
    fun getMvrsExtra() = contestRound.haveSampleSize - contestRound.estMvrs

    fun getVoteMargin(): Int {
        val minAssertion = contestUA.minAssertion() ?: return 0
        return contestUA.contest.marginInVotes(minAssertion.assorter)
    }

    fun getMargin(): Double {
        val margin = contestUA.minMargin()
        return if (margin == null) 0.0 else margin
    }

    fun getNCounties(): String {
        val counties = counties()
        if (counties.isEmpty()) return "N/A"
        if (counties.size == 1) return counties[0]
        return String.format("%02d", counties.size)
    }

    fun counties(): List<String> {
        val CORLAcounties = contestUA.contest.info().metadata.get("CanonicalCounties")
        if (CORLAcounties == null) return emptyList()
        val stripped = CORLAcounties.drop(1).dropLast(1)
        return stripped.split(",".toRegex()).dropLastWhile { it.isEmpty() }
    }

    fun getStatus() = Naming.status(contestRound.status)

    companion object {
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

        @JvmStatic
        fun hiddenProperties() = "auditRecord contestRound contestSamples contestUA"
    }
}

fun reportRisks2(who: String, wantNmvrs: Map<Int, Int>, dist: List<Int>, beans: List<CvContestBean>) = buildString {
    if (dist.isEmpty()) {
        appendLine("please run resample first")
        return@buildString
    }
    appendLine(who)
    if (who != "Election") {
        appendLine("want: ${wantNmvrs}")
        append("mapOf(")
        wantNmvrs.forEach { append("${it.key} to ${it.value},") }
        appendLine(")")
    }
    appendLine()
    appendLine("asking for ${wantNmvrs.values.sum()} nmvrs over ${wantNmvrs.size} contests")
    appendLine()

    val ddist = dist.map { it.toDouble()}

    appendLine("Deciles of sample distribution = ${showDeciles(ddist, 0)}")
    val welford = Welford()
    ddist.forEach { welford.update(it)}
    appendLine()
    appendLine("This will require ${roundToClosest(welford.mean())} samples on average (+/- ${dfn(welford.stddev(), 1)} standard deviation)")
    appendLine("  assuming all mvs match their cvrs")
    appendLine()
    // println(calcDecilesFromInt(dist))
    // println("Probability distribution:")
    val pds = calcProbabilityMassFunction(dist, 10, show = false)
    pds.forEach { (key, probability) ->
        appendLine("  sample range [${nfn(key.first, 4)} to ${nfn(key.second, 4)}) has probability = ${dfn(probability, 2)}")
    }
    appendLine("------------------------------------------------------------------")
    appendLine()

    /* if (totalBean != null) {
        appendLine("rlauxe nmvrs = ${totalBean!!.rlauxeSampling}")
        appendLine(" corla nmvrs = ${totalBean!!.corlaSampling}")
    } */

    var countU = IntArray(5)
    var countS = IntArray(5)
    var countBeans = 0
    val risks = mutableListOf<Double>()
    val riskus = mutableListOf<Double>()
    beans.forEach { bean ->
        countBeans++
        val maxRisk = .04 // CvCountySamplingBean.auditRiskLimit TODO

        val risk = bean.getCalcRisk()
        risks.add(risk)
        if (bean.isInclude()) countS[0]++  // TODO naive
        if (risk <= .05) countS[1]++
        if (risk <= .10) countS[2]++
        if (risk <= .20) countS[3]++
        if (risk <= .30) countS[4]++

        val riskU = bean.getCorlaRisk()
        riskus.add(riskU)
        if (riskU <= maxRisk) countU[0]++
        if (riskU <= .05) countU[1]++
        if (riskU <= .10) countU[2]++
        if (riskU <= .20) countU[3]++
        if (riskU <= .30) countU[4]++
    }
    val pct = 100 * countS[0] / countBeans.toDouble()
    val pctU = 100 * countU[0] / countBeans.toDouble()
    appendLine("contests under maxRisk (rlauxe) = ${countS[0]} / $countBeans = ${nfn(pct.toInt(), 2)}%")
    appendLine("contests under maxRisk (corla) = ${countU[0]} / $countBeans = ${nfn(pctU.toInt(), 2)}%")
    appendLine()

    val under = listOf("maxRisk", "5%", "10%", "20%", "30%")
    appendLine("|               | rlauxe  |   corla  |")
    appendLine("|---------------|---------|----------|")
    repeat(under.size) {
        appendLine("| under ${sfn(under[it], 7)} |   ${nfn(countS[it], 3)}   |    ${nfn(countU[it], 3)}   |")
    }

    /* appendLine()
    appendLine("style based sampling")
    appendLine("  risk cumulative distribution = ${showDeciles(risks, 2)}")

    appendLine()
    appendLine("uniform sampling")
    appendLine("  risk cumulative distribution = ${showDeciles(riskus, 2)}") */

    appendLine()
    appendLine("    style sampling = ${showDecilesShort(risks)}")
    appendLine("  uniform sampling = ${showDecilesShort(riskus)}")
    appendLine()
}

// contestRisk: contestId -> Pair(corla, rlauxe risk), for contests wholly contained in the county
data class CountySample2(val county: String, val nmvrs: Int, val ncountyContests: Int, val contestRisk: Map<Int, Pair<Double, Double>>)