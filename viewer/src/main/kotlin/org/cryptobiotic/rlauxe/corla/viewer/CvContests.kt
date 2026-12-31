package org.cryptobiotic.rlauxe.corla.viewer

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.workflow.Config
import org.cryptobiotic.rlauxe.workflow.ContestRound
import org.cryptobiotic.rlauxe.core.CountyTabulation
import org.cryptobiotic.rlauxe.beans.BeanProperties
import org.cryptobiotic.rlauxe.beans.BeanTable
import org.cryptobiotic.rlauxe.beans.printTable
import org.cryptobiotic.rlauxe.beans.showContestWithDesc
import org.cryptobiotic.rlauxe.betting.TestH0Status
import org.cryptobiotic.rlauxe.betting.estRiskStandardBet
import org.cryptobiotic.rlauxe.betting.estSampleSizeStandardBet
import org.cryptobiotic.rlauxe.bridge.Naming
import org.cryptobiotic.rlauxe.co.auditcenter.ContestSamples
import org.cryptobiotic.rlauxe.co.county.estStateSamples
import org.cryptobiotic.rlauxe.core.*
import org.cryptobiotic.rlauxe.estimate.Vunder
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.AuditRecordIF
import org.cryptobiotic.rlauxe.persist.CountyAuditRecord
import org.cryptobiotic.rlauxe.persist.CountyContestData
import org.cryptobiotic.rlauxe.util.ContestTabulation
import org.cryptobiotic.rlauxe.util.Stopwatch
import org.cryptobiotic.rlauxe.util.Welford
import org.cryptobiotic.rlauxe.util.nfn
import org.cryptobiotic.rlauxe.util.roundToClosest
import org.cryptobiotic.rlauxe.util.roundUp
import org.cryptobiotic.rlauxe.util.trunc
import org.cryptobiotic.rlauxe.viewer.AuditRecordViewerIF
import org.cryptobiotic.rlauxe.viewer.SubPanelIF
import org.cryptobiotic.rlauxe.workflow.PersistedAuditManager
import org.cryptobiotic.rlauxe.workflow.saveAuditRound
import ucar.ui.widget.BAMutil
import ucar.ui.widget.IndependentWindow
import ucar.ui.widget.TextHistoryPane
import ucar.util.prefs.PreferencesExt
import java.awt.BorderLayout
import java.awt.event.ActionEvent
import javax.swing.AbstractAction
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JSplitPane

private const val show = false

class CvContests(
    private val prefs: PreferencesExt,
    val infoTA: TextHistoryPane,
    val infoWindow: IndependentWindow,
    fontSize: Float,
    val headerLabel: JLabel,
) : JPanel(), AuditRecordViewerIF, SubPanelIF {

    private val contestTable: BeanTable<CvContestBean>
    private val contestCountyTable: BeanTable<CvContestCountyBean>

    // private val split1: JSplitPane
    private val split2: JSplitPane

    private var auditRecordLocation: String? = "none"
    private var countyAudit: CountyAuditRecord? = null
    private var config: Config? = null
    private var infos: Map<Int, ContestInfo> = emptyMap()
    private var countyAcPools: List<CountyTabulation> = emptyList()

    private var auditRiskLimit: Double = 0.0
    private var samplingChanged = false
    var onlyShowCurrentContests = prefs.getBoolean("onlyInProgress", false)

    var wantNmvrs = emptyMap<Int, Int>()
    var dist = emptyList<Int>()
    var meanNmvrs: Int? = null

    init {
        contestTable =
            BeanTable(
                CvContestBean::class.java,
                prefs.node("contestTable") as PreferencesExt,
                false,
                "Contests",
                "Contests",
                null
            )
        contestTable.addListSelectionListener {
            val contest = contestTable.getSelectedBean()
            if (contest != null) {
                setSelectedContest(contest)
            }
        }
        contestTable.addPopupOption(
            "Show Contest",
            contestTable.makeShowAction(infoTA, infoWindow) { bean: CvContestBean -> showContest(bean) }
        )
        contestTable.addPopupOption(
            "Print Contests", contestTable.makeShowAction(infoTA, infoWindow)
            { printTable(contestTable, BeanProperties.contests, "countyPool") }
        )

        contestCountyTable = BeanTable(
            CvContestCountyBean::class.java,
            prefs.node("contestCountyPoolBean") as PreferencesExt,
            false,
            "County subtotals for selected Contest",
            "County subtotals for selected Contest",
            null
        )
        contestCountyTable.addPopupOption(
            "Show row",
            contestCountyTable.makeShowAction(infoTA, infoWindow) { bean: CvContestCountyBean ->
                showContestInCounty(
                    bean
                )
            }
        )

        // countyTable.addPopupOption("Show County", countyTable.makeShowAction(infoTA, infoWindow, bean -> ((CountyBean) bean).show()));
        setFontSize(fontSize)

        // layout of tables
        split2 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, contestTable, contestCountyTable)
        split2.setDividerLocation(prefs.getInt("splitPos2", 800))

        setLayout(BorderLayout())
        add(split2, BorderLayout.CENTER)

        logger.debug { "CorlaContestsTable init" }
    }

    override fun setFontSize(size: Float) {
        contestTable.setFontSize(size)
        contestCountyTable.setFontSize(size)
    }

    override fun setAuditRecord(auditRecord: AuditRecordIF): Boolean {
        if (auditRecord !is CountyAuditRecord) {
            logger.info { "$auditRecordLocation  must be CountyAuditRecord" }
            return false
        }
        this.countyAudit = auditRecord
        this.config = countyAudit!!.config
        this.auditRiskLimit = config!!.riskLimit
        CvContestBean.auditRiskLimit = config!!.riskLimit

        val mvrManager = PersistedAuditManager(this.countyAudit!!, false)
        val countyPools = mvrManager.countyTabulations()
        if (countyPools == null) return false
        this.countyAcPools = countyPools

        this.infos = countyAudit!!.contests.associate { it.contest.info().id to it.contest.info() }

        return loadAuditRecord()
    }

    fun loadAuditRecord(): Boolean {
        val auditRecord = this.countyAudit!!
        this.config = auditRecord.config
        this.auditRiskLimit = config!!.riskLimit

        // NOTE for each contest, the last round that was used
        val (contestRounds, nmvr) = auditRecord.contestRounds()
        logger.debug { "loadAuditRecord ${contestRounds.size} contestRounds" }

        val contestList = mutableListOf<CvContestBean>()
        auditRecord.contests
            .forEach { cwa ->
                val cr = contestRounds.get(cwa.id)
                val bean = CvContestBean(auditRecord, cwa, cr, null, null) { b -> samplingChanged = b }
                val status = bean.contestRound?.status?.rank ?: 99
                if (!onlyShowCurrentContests || status < 10 ) contestList.add(bean)
            }
        contestTable.setBeans(contestList)
        logger.debug { "loadAuditRecord ${contestList.size} contests" }
        return true
    }

    fun setSelectedContest(contestBean: CvContestBean) {
        val beans = mutableListOf<CvContestCountyBean>()
        this.countyAcPools.forEach { countyPool: CountyTabulation ->
            // contestTab from CountyTabulation (what it should be, according to auditcenter)
            val countyContestTab = countyPool.contestTabs[contestBean.getId()]
            if (countyContestTab != null) {
                val info = this.infos[contestBean.getId()]!!
                val auditcenterBean = CvContestCountyBean(countyPool, countyContestTab, info)
                beans.add(auditcenterBean)
            }
        }
        contestCountyTable.setBeans(beans)
    }

    override fun saveState() {
        contestTable.saveState(false)
        contestCountyTable.saveState(false)

        prefs.putInt("splitPos2", split2.getDividerLocation())
        prefs.putBoolean("onlyInProgress", onlyShowCurrentContests)
    }

    //////////////////////////////////////////////////////////////////////////////////////////////////
    // Actions

    // actions on right side of Audit record chooser
    fun getActions(container: JPanel) {
        val onlyInProgress: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) {
                val state = getValue(BAMutil.STATE)
                val onlyProcess = state as Boolean
                onlyProgress(onlyProcess)
                prefs.putBoolean("onlyInProgress", onlyProcess)
            }
        }
        val savedState = prefs.getBoolean("onlyInProgress", false)
        onlyInProgress.putValue(BAMutil.STATE, savedState)
        BAMutil.setActionProperties(onlyInProgress, "sunrise-icon.png", "Only show Contests InProgress", true, 'S'.code, -1)
        BAMutil.addActionToContainer(container, onlyInProgress)

        val resampleAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) { runEstStateSamples() }
        }
        BAMutil.setActionProperties(resampleAction, "ambition.png", "Estimate state samples", false, 'S'.code, -1)
        BAMutil.addActionToContainer(container, resampleAction)

        val targetAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) { includeTargetedOnly() }
        }
        BAMutil.setActionProperties(targetAction, "goal.png", "Include Targets Only", false, 'T'.code, -1)
        BAMutil.addActionToContainer(container, targetAction)

        val targetLessThanAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) { includeImportant() }
        }
        BAMutil.setActionProperties(targetLessThanAction, "important.png", "Include Important Contests", false, 'T'.code, -1)
        BAMutil.addActionToContainer(container, targetLessThanAction)

        val targetRiskAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) { setRisk() }
        }
        BAMutil.setActionProperties(targetRiskAction, "risk.png", "Set variable risk", false, 'T'.code, -1)
        BAMutil.addActionToContainer(container, targetRiskAction)

        val includeSelectedAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) = setInclude(true)
        }
        BAMutil.setActionProperties(includeSelectedAction, "add-cart.png", "Include selected Contests", false, 'T'.code, -1)
        BAMutil.addActionToContainer(container, includeSelectedAction)

        val excludeSelectedAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) = setInclude(false)
        }
        BAMutil.setActionProperties(excludeSelectedAction, "remove-cart.png", "Exclude selected Contests", false, 'T'.code, -1)
        BAMutil.addActionToContainer(container, excludeSelectedAction)

        val saveAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) { saveContests() }
        }
        BAMutil.setActionProperties(saveAction, "saveConfig.png", "Save contests", false, 'S'.code, -1)
        BAMutil.addActionToContainer(container, saveAction)

        /* val reportAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) {
                if (dist.isEmpty()) return
                infoTA.setText(reportRisks("Election", wantNmvrs, dist, contestTable.beans))
                infoWindow.show()
            }
        }
        BAMutil.setActionProperties(reportAction, "count.png", "Show Sampling Report", false, 'T'.code, -1)
        BAMutil.addActionToContainer(container, reportAction) */
    }

    // all include or exclude
    fun setInclude(include: Boolean) {
        var selectedRows: List<CvContestBean> = contestTable.getSelectedBeans()
        if (selectedRows.size < 2) selectedRows = contestTable.beans // all

        selectedRows.forEach { bean ->
            if (bean.contestRound != null) bean.contestRound!!.included = include
        }
        samplingChanged = true
        contestTable.refresh()
    }

    // only show active contests
    fun onlyProgress(onlyInProgress: Boolean) {
        this.onlyShowCurrentContests = onlyInProgress
        loadAuditRecord()
    }

    // set targeted to be included
    fun includeTargetedOnly() {
        for (bean in contestTable.beans) {
            bean.setInclude(bean.targeted())
            // bean.setMaxRisk(auditRiskLimit)
        }
        samplingChanged = true
        contestTable.refresh()
    }

    // statewide contest (candidates and ballot measures), at a 1% risk limit;
    // congressional, CU Regent and State Board of Education district contest, at 5% (the at-large State Board of Education seat is statewide, at 1%);
    // state senate and state house contest, at 10%;
    // judicial district contest (district attorneys and judicial retention), at 10%.
    fun setRisk() {
        // val filename = "/home/stormy/dev/github/rla/rlauxe/cases/src/test/data/corla2020/2020-general.csv"
        val filename = "/home/joncifer/IdeaProjects/rlauxe/cases/src/test/data/corla2020/2020-general.csv"
        val contestSamples: Map<String, ContestSamples> = ContestSamples.readFromFile(filename).associateBy { it.contest }

        if (show) println("samples, getCalcMvrs, getCorlaEstMvrs, contest" )

        for (bean in contestTable.beans) {
            val contestSample = contestSamples[bean.getName()]
            if (contestSample == null) {
                bean.setTargeted(false)
                bean.setInclude(false)
                bean.setDone(true)
            } else {
                bean.setInclude(true)
                if (contestSample.targeted.lowercase() == "yes") {
                    bean.setTargeted(true)
                    if ((bean.counties()?.size ?: 0) > 55) bean.setMaxRisk(.01) // statewide
                    if (bean.getName().startsWith("Representative to the")) bean.setMaxRisk(.05) // congressional
                    if (bean.getName().startsWith("Regent")) bean.setMaxRisk(.05) // CU Regent
                    if (bean.getName().startsWith("State Board of Education")) bean.setMaxRisk(.05) // State Board of Education
                    if (bean.getName().contains("Judicial District")) bean.setMaxRisk(.10) // judicial
                    if (bean.getName().startsWith("State Senator")) bean.setMaxRisk(.10) // state senate and house
                    if (bean.getName().startsWith("State Representative")) bean.setMaxRisk(.10) // state senate and house

                    if (show) println("${contestSample.samples}, ${bean.getCalcMvrs()}, ${bean.getCorlaEstMvrs()}, ${bean.getName()}" )
                    bean.setEstMvrs(bean.getCalcMvrs())
                } else {
                    bean.setTargeted(false)
                    bean.setMaxMvrs(roundUp(contestSample.samples))
                    // bean.setMaxRisk(contestSample.risk_clean) // ??
                }
            }

        }
        samplingChanged = true
        contestTable.refresh()
    }

    fun includeImportant(): Boolean {

        for (bean in contestTable.beans) {
            if ((bean.counties()?.size ?: 0) > 55) bean.setInclude(true) // statewide
            if (bean.getName().contains("Judicial District")) bean.setInclude(true)
            if (bean.getName().startsWith("Regent")) bean.setInclude(true)
            if (bean.getName().contains("Regional")) bean.setInclude(true)
            if (bean.getName().contains("Conservation District")) bean.setInclude(true)
            if (bean.getName().startsWith("Representative to the")) bean.setInclude(true)
            if (bean.getName().startsWith("State")) bean.setInclude(true)
        }

        samplingChanged = true
        contestTable.refresh()
        return true
    }

    fun saveContests() {
        if (countyAudit == null) return
        val ok = saveAuditRound(countyAudit!!, countyAudit!!.rounds.last())
        logger.info { "saveAuditRound = $ok" }
    }

    fun runEstStateSamples() {
        try {
            if (countyAudit == null) return
            logger.debug { "call resample" }

            // TODO save this state ??
            wantNmvrs = contestTable.beans.filter { it.isInclude() && it.getEstMvrs() != null }.map {
                val nmvrs = if (!it.targeted() ) it.getMaxMvrs() else it.getEstMvrs()!!
                Pair(it.getId(), nmvrs)
            }.toMap()
            logger.debug { "wantNmvrs $wantNmvrs" }

            val stopwatch = Stopwatch()
            val qdist = estStateSamples(countyAudit!!, wantNmvrs, 1)
            if (qdist == null) {
                logger.error{ "resample failed"}
                return
            }
            logger.info{ "resample success took $stopwatch"}

            this.dist = qdist
            logger.debug { "dist $dist" }

            val ddist = dist.map { it.toDouble() }
            val welford = Welford()
            ddist.forEach { welford.update(it)}

            this.meanNmvrs = roundToClosest(welford.mean)
            setHeaderText()

            contestTable.refresh()
            samplingChanged = false // perhaps not needed

        } catch (e: Exception) {
            JOptionPane.showMessageDialog(null, e.message)
            logger.error(e) { "resample failed" }
        }
    }

    fun setHeaderText() {
        val text = "Election included= ${contestTable.beans.filter { it.isInclude() }.count()} estimated nmvrs=${this.meanNmvrs!!}"
        headerLabel.setText(text)
    }

    //////////////////////////////////////////////////////////////////////////////////////
    fun showInfo(): String = buildString {
        if (countyAudit == null) return ""

        val statusCount = mutableMapOf< TestH0Status, Int>()
        countyAudit!!.contests.forEach { contestUI ->
            val count = statusCount.getOrDefault(contestUI.preAuditStatus, 0)
            statusCount[contestUI.preAuditStatus] = count + 1
        }
        appendLine("Contest preAuditStatus ${countyAudit!!.contests.size} contests")
        statusCount.toSortedMap().forEach {
            appendLine("  ${it.value} == ${it.key}")
        }
        appendLine()

        appendLine("Audit record at ${countyAudit!!.topdir}")
        appendLine(config!!.show())

        val lastRound = countyAudit!!.rounds.last()
        var contestSuccess = 0
        countyAudit!!.rounds.forEach { round ->
            val statusCount = mutableMapOf< TestH0Status, Int>()
            round.contestRounds.forEach { contestRound ->
                val count = statusCount.getOrDefault(contestRound.status, 0)
                statusCount[contestRound.status] = count + 1
            }
            contestSuccess += statusCount[TestH0Status.StatRejectNull] ?: 0
            appendLine("Contest Round ${round.roundIdx} audited  ${round.contestRounds.size} contests")
            statusCount.toSortedMap().forEach {
                appendLine("  ${nfn(it.value, 4)} == ${Naming.status(it.key)}")
            }
            appendLine()

            if (round == lastRound) {
                appendLine("AuditRounds summary")
                var totalExtra = 0
                var total = 0

                for (round in countyAudit!!.rounds) {
                    if (round.auditWasDone) {
                        val roundIdx = round.roundIdx
                        appendLine("  number of new Mvrs in round $roundIdx = ${round.newmvrs}")
                        val extra = round.mvrsUnused
                        appendLine("  extraBallots = $extra")
                        totalExtra += extra
                        total += round.newmvrs
                    }
                }
                appendLine("  total extraBallotsUsed = $totalExtra")
                appendLine("  total Mvrs = $total")

                appendLine()
                appendLine("    total contests = ${countyAudit!!.contests.size}")
                appendLine("auditable contests = ${countyAudit!!.rounds.first().contestRounds.size}")
                appendLine(" included contests = ${contestTable.beans.count { it.isInclude() }}")
                appendLine("  success contests = $contestSuccess")
                appendLine()
            }
        }
    }

    /*
    Contest 'Carbondale and Rural Fire Protection District Ballot Issue 7B' (45) PLURALITY voteForN=1 votes={0=5640, 1=2010} undervotes=614, winners=[0] Nc=8264 Nphantoms=0 Nu=614 sumVotes=7650 Npop=8264 hasStyle=true
   minAssertion= 0/1 votes=5640/2010 diff=3630 dilutedMargin=0.439255 noerror=0.6407

   0 'Yes/For': votes=5640 (73.73%)  (winner)
   1 'No/Against': votes=2010 (26.27%)
    Total=7650
Metadata
  CORLAhaveMvrs=298
  CORLAstrataNcards=43334
  CORLAsample=80
  CORLAauditReason=opportunistic_benefits
  CORLAmarginInVotes=3630
  CORLAcounties=[Garfield, Gunnison, Pitkin]
  CORLAcountyMvrs=69
  CORLAstatewideNmvrs=0
  PoolPct=8

sortedVotes   = {0=5640, 1=2010}

         county auditcenter   cvrs
                ncards nvotes ncards nvotes
       Garfield   7542   6978   7329   6781
         Pitkin    722    672    709    660
          Total   8264   7650   8038   7441

ac   = ContestTabulation(id=45 isIrv=false, voteForN=1, votes=[0=5640, 1=2010], nvotes=7650 ncards=8264, undervotes=614
cvrs = ContestTabulation(id=45 isIrv=false, voteForN=1, votes=[0=5496, 1=1945], nvotes=7441 ncards=8038, undervotes=597
acNvotes = 7650, cvrNvotes = 7441 diff = 209
acNu = 614, cvrNu = 597 diff = 17
     */

    fun showContest(bean: CvContestBean) = buildString {
        append(showContestWithDesc(bean, contestTable.tableModel, bean.contestUA))
        appendLine()
        val votes: Map<Int, Int> = bean.contestUA.contest.votes()!!
        val sortedVotes = votes.toList().sortedBy { it.first }.toMap()
        appendLine("sortedVotes   = $sortedVotes")
        appendLine()

        val showSums = buildString {
            var acNcards = 0
            var acNvotes = 0
            var acNu = 0
            val acSum = ContestTabulation(bean.contestUA.contest.info())

            appendLine("         county, ncards, nvotes, undervotes ")
            contestCountyTable.beans.forEach { bean ->
                appendLine("${trunc(bean.countyName, 15)}, ${nfn(bean.ncards, 6)}, ${nfn(bean.nvotes, 6)}, ${nfn(bean.undervotes, 6)} ")
                acSum.sum(bean.contestTab)
                acNcards += bean.ncards
                acNvotes += bean.nvotes
                acNu += bean.undervotes
            }
            appendLine("${trunc("Total", 15)}, ${nfn(acNcards, 6)}, ${nfn(acNvotes, 6)}, ${nfn(acNu, 6)} ")
            appendLine()
        }
        append(showSums)
    }

    fun showContestInCounty(bean: CvContestCountyBean) = buildString {
        append(showContestWithDesc(bean, contestCountyTable.tableModel, null))
        appendLine("    ${bean.contestTab}")
    }


    companion object {
        private val logger = KotlinLogging.logger("CvContests")
    }
}

// also used in CountySampling
class CvContestBean(auditRecord: AuditRecord, var contestUA: ContestWithAssertions, var contestRound: ContestRound?, val counties: List<CountyContestData>?, val county: String?, val sampleChanged: (Boolean) -> Any) {
    var mvrLimit: Int = -1
    val orgHave = contestRound?.haveSampleSize ?: 0
    val risk = auditRecord.contestMeasuredRisk(contestUA)

    fun canedit(): Boolean {
        return contestRound != null && contestRound!!.roundIdx == 1
    }

    fun isInclude() = contestRound != null && contestRound!!.included
    fun setInclude(include: Boolean) {
        if (contestRound == null) return
        val oldState = contestRound!!.included
        if (oldState != include) {
            contestRound!!.included = include
            if (!include) {
                // contestRound!!.status = TestH0Status.AuditorRemoved
                contestRound!!.haveSampleSize = 0
            } else {
                contestRound!!.status = contestUA.preAuditStatus
                contestRound!!.haveSampleSize = orgHave
            }
            sampleChanged(true)
        }
    }

    fun isDone() = contestRound != null && contestRound!!.done
    fun setDone(done: Boolean) {
        if (contestRound == null) return
        val oldState = contestRound!!.done
        if (oldState != done) {
            contestRound!!.done = done
            if (done) {
                // contestRound!!.status = TestH0Status.AuditorRemoved
                contestRound!!.haveSampleSize = 0
                contestRound!!.status = TestH0Status.AuditorRemoved
            } else {
                contestRound!!.status = contestUA.preAuditStatus
                contestRound!!.haveSampleSize = orgHave
            }
            sampleChanged(true)
        }
    }

    fun getMaxRisk(): Double {
        if (contestRound == null) return auditRiskLimit
        val risk = contestRound!!.auditorWantRisk
        return if (risk != null) risk else auditRiskLimit
    }
    fun setMaxRisk(risk: Double) { // TODO editable properties have to be primitive
        if (contestRound == null) return
        contestRound!!.auditorWantRisk = risk
        // contestRound!!.estMvrs = this.calcEstMvrs(risk) // TODO HEY WTF
        // this.setInclude(true)
        sampleChanged(true)
    }

    fun getName() = contestUA.name
    fun getId() = contestUA.id

    fun getCalcRisk(): Double {
        val minAssertion = contestUA.minClcaAssertion()
        if (minAssertion == null) return 0.0
        val noerror = minAssertion.noerror

        val haveMvrs = this.getHaveMvrs()
        return estRiskStandardBet(contestUA.Npop, noerror, haveMvrs)
    }

    fun getCalcMvrs(): Int {
        return calcEstMvrs(getMaxRisk())
    }

    fun calcEstMvrs(maxRisk: Double): Int {
        val minAssertion = contestUA.minClcaAssertion()
        if (minAssertion == null) return 0
        val noerror = minAssertion.noerror

        return estSampleSizeStandardBet(contestUA.Npop, noerror, maxRisk) // note Npop is not corla pop
    }

    // same as corlaSampling plot; our estimate of risk
    fun getCorlaRisk(): Double {
        val contest = contestUA.contest
        val haveMvrss: String = contest.info().metadata.get("StrataNmvrs") ?: return 1.0
        val minAssertion: Assertion = contestUA.minAssertion() ?: return 1.0
        return estRiskStandardBet(getCorlaVoteMargin(), getCorlaPop(), minAssertion.upper, haveMvrss.toInt())
    }

    /* fun getCorlaRisk(): Double {
        var pe = mcontest.errors
        if (pe.isEmpty()) pe = listOf(0,0,0,0)
        return pValueApproximation(
            n = mcontest.stratum!!.nmvrs, // n = auditedBallots the number of ballots audited for this strata
            dilutedMargin = margin, // minimum margin of the contest's assertions,
            gamma = 1.03905,  // “inflator” γ > 1; same purpose as MaxRisk I think. Corla uses 1.03905.
            pe[0], pe[1], pe[2], pe[3],
        )
    } */

    fun getNCounties(): String {
        val counties = counties()
        if (counties == null) return "N/A"
        if (counties.size == 1) return counties[0]
        return String.format("%02d", counties.size)
    }

    fun counties(): List<String>? {
        val CORLAcounties = contestUA.contest.info().metadata.get("CanonicalCounties")
        if (CORLAcounties == null) return null
        val stripped = CORLAcounties.drop(1).dropLast(1)
        return stripped.split(",".toRegex()).dropLastWhile { it.isEmpty() }
    }

    fun getCorlaEstMvrs(): Int {
        // if (!targeted()) return -1 // no estimate if not targeted
        val CORLAsample = contestUA.contest.info().metadata.get("CORLAestMvrs") ?: return -1
        return CORLAsample.toInt()
    }

    fun getCorlaMvrs(): Int {
        val haveMvrss = contestUA.contest.info().metadata.get("StrataNmvrs") ?: return -1
        return haveMvrss.toInt()
    }

    fun getCorlaPop(): Int {
        val haveMvrss = contestUA.contest.info().metadata.get("CORLAstrataNcards") ?: return -1
        return haveMvrss.toInt()
    }

    // same as corlaSampling plot
    fun getCorlaVoteMargin(): Int {
        val contest = contestUA.contest
        val minMargin: String = contest.info().metadata.get("CORLAmarginInVotes") ?: return -1
        return minMargin.toInt()
    }

    fun getDiffVoteMargin(): Int {
        return getVoteMargin() - getCorlaVoteMargin()
    }

    fun getCountyMvrs(): Int {
        if (!isInclude()) return 0
        if (counties == null || county == null) return 0

        val myCounty = counties.find{ it.countyName == county }!!
        val sumAll = counties.sumOf { it.nPop }

        val pct = myCounty.nPop/sumAll.toDouble()
        return if (sumAll == 0 || getEstMvrs() == null) 0 else roundToClosest( getEstMvrs()!! * pct)
    }

    fun getEstMvrs(): Int? {
        return contestRound?.estMvrs
    }
    fun setEstMvrs(estMvrs: Int) {
        if (contestRound == null) return
        val oldState = contestRound!!.estMvrs
        if (oldState != estMvrs) {
            contestRound!!.estMvrs = estMvrs
            sampleChanged(true)
        }
    }

    fun getHaveMvrs() = if (contestRound == null) 0 else contestRound!!.haveSampleSize
    /* fun setHaveMvrs(haveMvrs: Int) {
        if (contestRound == null) return
        val oldState = contestRound!!.haveSampleSize
        if (oldState != haveMvrs) {
            contestRound!!.haveSampleSize = haveMvrs
            sampleChanged(true)
        }
    } */

    fun getMargin(): Double{
        val margin = contestUA.minMargin()
        return if (margin == null) 0.0 else margin
    }

    fun getMaxMvrs() = if (contestRound == null) 0 else contestRound!!.auditorMaxMvrs
    fun setMaxMvrs(maxMvrs: Int) {
        if (contestRound == null) return
        val oldState = contestRound!!.auditorMaxMvrs
        if (oldState != maxMvrs) {
            contestRound!!.auditorMaxMvrs = maxMvrs
            sampleChanged(true)
        }
    }

    fun getOppMvrs() = if (getTargeted()) 0 else (this.getHaveMvrs() - this.getMaxMvrs())
    fun getMvrsExtra() = this.getHaveMvrs() - (this.getEstMvrs() ?: 0)

    fun getOppRisk(): Double {
        if (getTargeted()) return 0.0
        val minAssertion = contestUA.minClcaAssertion()
        if (minAssertion == null) return 0.0
        val noerror = minAssertion.noerror
        val with = estRiskStandardBet(contestUA.Npop, noerror, getHaveMvrs())
        val without = estRiskStandardBet(contestUA.Npop, noerror, getMaxMvrs())
        return with - without
    }

    fun getNoerror(): Double {
        val minAssertion = contestUA.minAssertion()
        if (minAssertion == null) return Double.NaN
        return minAssertion.assorter.noerror()
    }

    fun getNCand() = contestUA.ncandidates
    fun getNCast() = contestUA.contest.Ncast()
    fun getNvotes() = contestUA.contest.nvotes()

    fun getNpop() = contestUA.Npop
    fun getNc() = contestUA.contest.Nc()
    fun getXPop() = getNpop() - getNc()
    fun getPhantoms() = contestUA.Nphantoms

    fun getRecountMargin(): Double {
            val min = contestUA.minRecountMargin()
            return min ?: 0.0
        }

    fun getSamplePct() : Double {
        val pop = this.getNpop()
        return if (pop == 0 || this.getEstMvrs() == null) 0.0 else 100 * this.getEstMvrs()!! / pop.toDouble()
    }

    fun getStatus():String {
        return if (contestRound != null) Naming.status(contestRound!!.status)
        else Naming.status(contestUA.preAuditStatus)
    }

    fun getCorlaTarget(): String {
        val reason = contestUA.contest.info().metadata.get("CORLAauditReason") ?: return ""
        if (reason == "state_wide_contest") return "state"
        if (reason == "county_wide_contest") return "county"
        if (reason == "single_county") return "single"
        return ""
    }

    fun targeted(): Boolean {
        val reason = contestUA.contest.info().metadata.get("CORLAauditReason") ?: return false
        return reason == "state_wide_contest" || reason == "county_wide_contest"
    }

    fun getTargeted() =  if (contestRound != null) contestRound!!.targeted else true
    fun setTargeted(targeted: Boolean) {
        if (contestRound == null) return
        contestRound!!.targeted = targeted
    }

    fun getType() = contestUA.choiceFunction.toString()
    fun getUndervotes() = contestUA.contest.Nundervotes()
    fun getUvPct() = contestUA.contest.undervotePct()

    fun getVotes(): String {
        val votes = contestUA.contest.votes()
        if (votes != null) return votes.toString()
        return "N/A"
    }

    fun getVoteMargin(): Int {
        val minAssertion = contestUA.minAssertion() ?: return 0
        return contestUA.contest.marginInVotes(minAssertion.assorter)
    }

    fun getWinners() = contestUA.contest.winners().toString()

    companion object {
        var auditRiskLimit: Double = 0.0

        @JvmStatic
        fun editableProperties() = "include maxRisk"

        @JvmStatic
        fun hiddenProperties() = "contestRound contestUA sampleChanged counties orgHave county"
    }
}

// all the counties for this contest
class CvContestCountyBean(val pool: CountyTabulation, val contestTab: ContestTabulation, val info: ContestInfo) {
    val countyName: String
    val contestId: Int
    val vunderTab: Vunder
    var acBean: CvContestCountyBean? = null

    init {
        countyName = pool.countyName
        contestId = contestTab.contestId
        vunderTab = contestTab.votesAndUndervotes(Pair(pool.countyName, pool.countyPoolsId), contestTab.ncards(), true)
    }

    val undervotes = vunderTab.undervotes  // vunder properly calculates when voteForN > 1
    val missing = vunderTab.missing
    val votes = vunderTab.cands().toString()
    val nvotes = vunderTab.nvotes
    val ncards = contestTab.ncards()

    fun show() = buildString {
        append("${nfn(contestId, 3)}, ${trunc(countyName, 12)},    ${nfn(contestTab.ncards(), 6)}, ") // ${trunc(votes, 25)}, ")
        appendLine("    ${nfn(nvotes, 6)},   ${nfn(undervotes, 6)},    ")
    }

    companion object {
        val header = " id,    countyName, tabNCards, styleNCards, diffNCards, nvotes, undervotes"

        @JvmStatic
        fun hiddenProperties() = "pool contestTab vunderTab info acBean cvrs"
    }
}