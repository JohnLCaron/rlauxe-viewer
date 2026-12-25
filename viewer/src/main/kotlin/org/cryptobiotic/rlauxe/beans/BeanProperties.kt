package org.cryptobiotic.rlauxe.beans

import org.cryptobiotic.rlauxe.core.Assertion
import org.cryptobiotic.rlauxe.core.ContestWithAssertions
import org.cryptobiotic.rlauxe.util.Locations.testdataDir
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

object BeanProperties {
    fun getContestBeanProperties() = contests // for java access

    // used by AuditRoundsTable.contestRoundTable
    // ContestsPanel.contestTable
    // BelgiumContestsTable.contestTable
    // CorlaContestsTable.contestTable and SamplingTable.contestTable (same CorlaContestBean)
    var contests = mutableListOf<TableBeanProperty>()

    init {
        contests.add(TableBeanProperty("NCand", "number of candidates"))
        contests.add(TableBeanProperty("NCounties", "number of counties, or the county name if only one"))
        contests.add(TableBeanProperty("contestId", "contest identifier"))
        contests.add(TableBeanProperty("cvrNcards", "number of cards from cvrs"))
        contests.add(TableBeanProperty("diffNcards", "contest.Nc  - cvrNcards"))

        contests.add(TableBeanProperty("id", "contest identifier"))
        contests.add(TableBeanProperty("include", "include the contest in this audit round"))
        contests.add(TableBeanProperty("margin", "voteMargin / population size (smallest assertion)"))
        contests.add(TableBeanProperty("maxRisk", "when included, the maximum risk allowed"))
        // contests.add(TableBeanProperty("missing", "TODO"))
        contests.add(TableBeanProperty("mvrLimit", "limit on number of mvrs to audit; set by auditor"))
        contests.add(TableBeanProperty("mvrsExtra", "(haveMvrs-estMvrs)"))

        contests.add(TableBeanProperty("name", "contest name"))
        contests.add(TableBeanProperty("nc", "trusted upper bound on contest number of cards"))
        // contests.add(TableBeanProperty("ncast", "number of cards cast"))
        contests.add(TableBeanProperty("noerror", "assort value when mvr agrees with the cvr"))
        contests.add(TableBeanProperty("npop", "population size (for diluted margin)"))
        contests.add(TableBeanProperty("nvotes", "total nvotes from CVRs"))
        contests.add(TableBeanProperty("payoff", "payoff factor for each mvr that agrees with the cvr"))
        contests.add(TableBeanProperty("population", "Nc (hasStyle) or Npop (noStyle)"))
        contests.add(TableBeanProperty("phantoms", "number of phantom cards = Nc-Ncast"))
        contests.add(TableBeanProperty("recountMargin", "(winner-loser)/winner (smallest assertion)"))
        contests.add(TableBeanProperty("risk", "measured attained risk from minimum pvalue reached in AuditRoundResult"))
        contests.add(TableBeanProperty("source", "auditcenter or cvrs"))
        contests.add(TableBeanProperty("status", "status of contest"))
        contests.add(TableBeanProperty("target", "is a Corla targeted contest"))
        contests.add(TableBeanProperty("type", "contest type"))
        contests.add(TableBeanProperty("undervotes", "total undervotes"))
        contests.add(TableBeanProperty("uvPct", "percent undervotes"))
        contests.add(TableBeanProperty("voteMargin", "(winner-loser) votes (smallest assertion)"))
        contests.add(TableBeanProperty("votes", "reported vote count"))
        contests.add(TableBeanProperty("winners", "list of winning candidates"))

        //contests.add(TableBeanProperty("dilutedMargin", "voteMargin/Npop (smallest assertion)"))
        //contests.add(TableBeanProperty("reportedMargin", "voteMargin/Nc (smallest assertion)"))
        contests.add(TableBeanProperty("samplePct", "estMvrs/population size"))
        contests.add(TableBeanProperty("Xpop", "nPop - nc"))
        contests.add(TableBeanProperty("NCast", "number of votes cast"))

        // Belgium
        contests.add(TableBeanProperty("failNodes", "number of failure nodes from CandSeatRangeBuilder.countContestedSeats()"))
        contests.add(TableBeanProperty("fail", "number of contested assertions"))
        contests.add(TableBeanProperty("nseats", "nseats to win"))

        // sample count when testH0 terminates

        // ContestRound
        contests.add(TableBeanProperty("done", "contest has completed"))
        contests.add(TableBeanProperty("estMvrs", "estimated number of mvrs needed (contestRound.estMvrs) "))
        contests.add(TableBeanProperty("estNewMvrs", "estimated new samples needed (contestRound.estNewMvrs)"))
        contests.add(TableBeanProperty("estPct", "estMvrs / contest Nc"))
        contests.add(TableBeanProperty("calcMvrs", "calculated mvrs using estSampleSizeStandardBet with maxRisk"))
        contests.add(TableBeanProperty("calcRisk", "calculated risk with estRiskStandardBet and haveMvrs"))
        contests.add(TableBeanProperty("haveMvrs", "number of mvrs to be sampled for this contest (contestRound.haveSampleSize)"))
        contests.add(TableBeanProperty("haveNewMvrs", "new contest cards in sample (contestRound.haveNewSampleSize)"))
        contests.add(TableBeanProperty("maxIndex", "max sample index for this contest"))
        contests.add(TableBeanProperty("mvrsUsed", "mvrs used in this round (sample count when testH0 terminates"))
        contests.add(TableBeanProperty("round", "index of audit round"))

        // Corla
        contests.add(TableBeanProperty("corlaMvrs", "single county: count mvrs in county (from comparison file), else min rate algorithm"))
        contests.add(TableBeanProperty("corlaRisk", "calculated Corla attained risk"))
        contests.add(TableBeanProperty("corlaPop", "Corla population (from contestRoundFile ballot_card_count)"))
        contests.add(TableBeanProperty("corlaVoteDiff", "TODO"))
        contests.add(TableBeanProperty("corlaVoteMargin", "Corla margin in votes (from contestRoundFile min_margin)"))
        contests.add(TableBeanProperty("cvrNvotes", "number of votes from cvrs"))
        contests.add(TableBeanProperty("cvrNundervotes", "number of undervotes from cvrs"))
        contests.add(TableBeanProperty("diffNvotes", "auditcenter.votes.sum() - cvrs.votes.sum()"))
        contests.add(TableBeanProperty("pctNcardsMissing", "diffNcards / contest.Nc"))
        contests.add(TableBeanProperty("pctNvotesMissing", "diffNvotes / auditcenter.votes.sum()"))
        contests.add(
            TableBeanProperty(
                "corlaEstMvrs",
                "Corla estimated nmvrs from contest.csv estimated_samples_to_audit)"
            )
        )

        // CountyContest
        contests.add(TableBeanProperty("contestName", "contest name"))
        contests.add(
            TableBeanProperty(
                "compareNvotes",
                "tabulated nvotes from auditcenter - cvrs for this county and contest"
            )
        )
        contests.add(
            TableBeanProperty(
                "pctCompareNvotes",
                "compareNvotes / (auditcenter nvotes) for this county and contest"
            )
        )

        // ContestCounty
        contests.add(TableBeanProperty("countyName", "county name"))
        contests.add(TableBeanProperty("countyPoolId", "county pool id"))
        contests.add(TableBeanProperty("estNcards", "estimated ncards in this county and contest"))
        contests.add(TableBeanProperty("pctDiffNvotes", "diffNvotes / auditcenter.nvotes"))
        contests.add(TableBeanProperty("voteForN", "allowed number of votes"))

        // CountySampling
        contests.add(TableBeanProperty("CountyMvrs", "number of samples in this county"))
        contests.add(TableBeanProperty("NCvrs", "number of cards for this contest and county"))

        // ClaudeSampling
        contests.add(TableBeanProperty("targeted", "estimate nmvrs from riskLimit, else use auditorMaxMvrs"))
        contests.add(TableBeanProperty("samples", "claude planned nmvrs including opportunistic"))
        contests.add(TableBeanProperty("maxMvrs", "rlauxe auditorMaxMvrs, used for non targeted"))
        contests.add(TableBeanProperty("mean_cards", "claude average nmvrs (including escalation) over 100 simulated audits"))
        contests.add(TableBeanProperty("sampleDiff", "haveMvrs - mean_cards"))
        contests.add(TableBeanProperty("cardDist", "mean_cards +/- stdDev over 100 simulated audits"))
        contests.add(TableBeanProperty("riskLimit", "rlauxe contestRound.auditorWantRisk ?: configLimit"))
        contests.add(TableBeanProperty("mean_risk", "claude average measured risk"))
        contests.add(TableBeanProperty("riskDiff", "not targeted = risk - mean_risk; blank when risk < riskLimit"))
        contests.add(TableBeanProperty("diluted_margin", "claude diluted margin"))
    }

    // CorlaContestsTable.contestCountyTable
    // CountyTable.countyContestTable
    // SamplingTable.CountyContest
    var assertions = mutableListOf<TableBeanProperty>()

    init {
        assertions.add(TableBeanProperty("desc", "assertion description"))
        assertions.add(TableBeanProperty("difficulty", "assertion difficulty measure"))
        assertions.add(TableBeanProperty("estMvrs", "estimated number of mvrs needed for this contest"))
        assertions.add(TableBeanProperty("estMvrs2", "estimated number of mvrs with mu = .5 approximation"))
        assertions.add(TableBeanProperty("estRisk", "estimated risk"))

        assertions.add(TableBeanProperty("loser", "assertion loser candidate"))
        assertions.add(TableBeanProperty("margin", "voteMargin / population size"))
        assertions.add(TableBeanProperty("mean", "average assorter value"))
        assertions.add(TableBeanProperty("name", "assertion short name"))
        assertions.add(TableBeanProperty("noerror", "assort value when mvr agrees with the cvr"))
        assertions.add(TableBeanProperty("payoff", "payoff factor for each mvr that agrees with the cvr"))

        assertions.add(TableBeanProperty("recountMargin", "(winner-loser)/winner"))
        assertions.add(TableBeanProperty("type", "assorter type"))
        assertions.add(TableBeanProperty("upper", "assorter upper bound"))
        assertions.add(TableBeanProperty("winner", "assertion winner candidate"))

        // assertion round
        assertions.add(TableBeanProperty("completed", "round that assertions was proved"))
        assertions.add(TableBeanProperty("estNewMvrs", "estimated new samples needed"))
        assertions.add(TableBeanProperty("mvrsUsed", "mvrs used in this round (sample count when testH0 terminates"))
        assertions.add(TableBeanProperty("prevMvrs", "mvrs from previous rounds"))
        assertions.add(TableBeanProperty("round", "index of audit round"))
        assertions.add(TableBeanProperty("status", "status of assertion completion"))
        assertions.add(TableBeanProperty("risk", "measured risk (minimum PValue of audit)"))

        // belgium dhondt
        assertions.add(TableBeanProperty("scoreDiff", "(winner-loser) score"))
        assertions.add(TableBeanProperty("scoreRange", "max scoreDiff for this number of samples"))
    }

    // data class AuditableCard (
    //    val id: String, // enough info to find the card for a manual audit.
    //    val county: String, // enough info to find the card for a manual audit.
    //    val location: String, // enough info to find the card for a manual audit.
    //    val index: Int,  // index into the original, canonical list of cards, aka manifest index
    //    val prn: Long,   // psuedo random number
    //    val phantom: Boolean,
    //    val styleId: Int, // must have a styleId
    //    val contestIds: IntArray,   // these 3 form the cvr.votes map. will be empty if no cvr.
    //    val contestStarts: IntArray,
    //    val candidates: IntArray,
    //    val poolId: Int?, // must be set if its from a OneAudit CardPool; if not OneAudit, ok to set anyway for visibility
    //)
    var cards = mutableListOf<TableBeanProperty>()

    init {
        cards.add(TableBeanProperty("id", "card identifier"))
        cards.add(TableBeanProperty("county", "county name"))
        cards.add(TableBeanProperty("location", "card location"))
        cards.add(TableBeanProperty("manifestIndex", "index in the canonical card manifest"))
        cards.add(TableBeanProperty("prn", "psuedo random number"))
        cards.add(TableBeanProperty("phantom", "is a phantom card"))
        cards.add(TableBeanProperty("styleId", "card style id"))
        cards.add(TableBeanProperty("styleName", "card style name"))
        cards.add(TableBeanProperty("possibleContests", "(possible or actual) contests on card"))
        cards.add(TableBeanProperty("poolId", "OneAudit pool"))
        cards.add(TableBeanProperty("votes", "votes on CVR"))
    }
}

fun <T> showContestWithDesc(bean: T, tableModel: BeanTableModel<T>, cua: ContestWithAssertions?) = buildString {
    appendLine(tableModel.showBean(bean, BeanProperties.contests))
    if (cua != null) append(cua.show())
}

fun <T> showAssertionWithDesc(bean: T, tableModel: BeanTableModel<T>, cua: ContestWithAssertions, assertion: Assertion) = buildString {
    appendLine(tableModel.showBean(bean, BeanProperties.assertions))
    appendLine(assertion.show())
    appendLine("difficulty: ${cua.contest.showAssertionDifficulty(assertion.assorter)}")
}

fun <T> printTable(
    beanTable: BeanTable<T>,
    properties: List<TableBeanProperty>,
    name: String,
): String {
    val indexBeans = beanTable.indexedBeans()
    val sortedIndexBeans = indexBeans.sortedBy { it.viewIndex }
    val sortedBeans = sortedIndexBeans.map { it.bean }

    val csv = StringBuilder()
    val md = StringBuilder()

    val header: String = beanTable.tableModel.beanTableHeader(properties)
    csv.append(header)
    md.append("| " + header.replace(',', '|'))

    val nfields = header.split(",").size
    md.appendLine(buildString {
        repeat(nfields-1) { append("|----") }
        append("|")
    })

    for (bean in sortedBeans) {
        csv.append(beanTable.tableModel.beanCsv(bean, properties))
        md.append(beanTable.tableModel.beanMd(bean, properties))
    }

    // TODO user settable
    val file = "$testdataDir/temp/" + name + ".csv"
    try {
        FileOutputStream(file).use { fout ->
            OutputStreamWriter(fout, StandardCharsets.UTF_8).use { writer ->
                writer.write(csv.toString())
                writer.flush()
            }
        }
    } catch (e: Exception) {
        throw RuntimeException(e)
    }

    return md.toString()
}
