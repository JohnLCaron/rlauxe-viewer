/*
 * Copyright (c) 2026 John L. Caron
 * See LICENSE for license information.
 */

package org.cryptobiotic.rlauxe.corla.input

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.beans.BeanTable
import org.cryptobiotic.rlauxe.beans.TableBeanProperty
import org.cryptobiotic.rlauxe.co.simulate.EstCountyStyleNcards
import org.cryptobiotic.rlauxe.co.simulate.EstMvrStyle
import org.cryptobiotic.rlauxe.corla.CorlaStateContestInfoBuilder
import org.cryptobiotic.rlauxe.corlaCounty.CorlaContestInfo
import org.cryptobiotic.rlauxe.corlaCounty.CountyCardsFromManifest
import org.cryptobiotic.rlauxe.corlaCounty.CountyTabsConverter
import org.cryptobiotic.rlauxe.corlaInput.CountyInput
import org.cryptobiotic.rlauxe.corlaInput.StatewideInput
import org.cryptobiotic.rlauxe.corlacvr.CardStyleId
import org.cryptobiotic.rlauxe.corlacvr.CvrCardStyle
import org.cryptobiotic.rlauxe.util.ContestTabulation
import org.cryptobiotic.rlauxe.viewer.SubPanelIF
import ucar.ui.widget.IndependentWindow
import ucar.ui.widget.TextHistoryPane
import ucar.util.prefs.PreferencesExt
import java.awt.BorderLayout
import javax.swing.JPanel
import javax.swing.JSplitPane

private val logger = KotlinLogging.logger("CiCvrs")

// countyInput.readCorlaCvrs()
class CiStyles(
    val prefs: PreferencesExt,
    val infoTA: TextHistoryPane,
    val infoWindow: IndependentWindow,
    fontSize: Float,
) : JPanel(), SubPanelIF {

    val tables = mutableListOf<BeanTable<out Any>>()
    // val precinctStyleTable: BeanTable<PrecinctStyleBean>
    val stylesTable: BeanTable<EstStyleBean>
    val contestTabTable: BeanTable<ContestTabulationBean>

    // private val split1: JSplitPane
    private val split2: JSplitPane

    var stateInput: StatewideInput? = null
    var contestInfoBuilder: CorlaStateContestInfoBuilder? = null
    var estCountyCards: EstCountyStyleNcards? = null

    var countyInput: CountyInput? = null
    var converter: CountyTabsConverter? = null
    var mvrStyles: List<EstMvrStyle> = emptyList()
    var currentCountyCards: CountyCardsFromManifest? = null
    var cardStyleMap = emptyMap<CardStyleId, CvrCardStyle>()

    init {
        /* precinctStyleTable = BeanTable(
            PrecinctStyleBean::class.java, prefs.node("precinctStyleTable") as PreferencesExt, false,
            "Precinct Styles", "CvrRow", null
        )
        tables.add(precinctStyleTable) */

        stylesTable = BeanTable(
            EstStyleBean::class.java, prefs.node("stylesTable") as PreferencesExt, false,
            "Cvr/Mvr Styles", "EstCardStyle", null
        )
        tables.add(stylesTable)

        contestTabTable = BeanTable(
            ContestTabulationBean::class.java, prefs.node("contestTable") as PreferencesExt, false,
            "CountyContestTabs", "contest/county from tabulateCountyFile", null
        )
        /* countyContestTable.addPopupOption(
            "Show Canonical Contest",
            countyContestTable.makeShowAction(infoTA, infoWindow) { bean: CountyContestTabBean -> showCanonicalContest(bean) }
        ) */
        tables.add(contestTabTable)

        //cardTable.addPopupOption("Show Population", cardTable.makeShowAction(localInfo,
        //    bean -> ((cardTable) bean).show()));
        setFontSize(fontSize)

        // layout of tables
        split2 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, stylesTable, contestTabTable)
        split2.setDividerLocation(prefs.getInt("splitPos2", 1000))
        //split1 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, precinctStyleTable, split2)
        //split1.setDividerLocation(prefs.getInt("splitPos1", 600))

        setLayout(BorderLayout())
        add(split2, BorderLayout.CENTER)

        logger.debug { "CiCvrs init" }
    }

    override fun setFontSize(size: Float) {
        tables.forEach { it.setFontSize(size) }
    }

    override fun saveState() {
        tables.forEach { it.saveState(false) }
        // prefs.putInt("splitPos1", split1.getDividerLocation())
        prefs.putInt("splitPos2", split2.getDividerLocation())
    }

    // TODO CountyInput knows its StateInput
    fun setCountyInput(stateInput: StatewideInput, countyInput: CountyInput, countyCards: CountyCardsFromManifest?) {
        if (stateInput != this.stateInput) {
            this.stateInput = stateInput
            this.contestInfoBuilder = CorlaStateContestInfoBuilder(stateInput)
            this.estCountyCards = EstCountyStyleNcards(stateInput)
        }
        if (countyInput != this.countyInput) {
            this.countyInput = countyInput
            val countyName = countyInput.countyName
            val countyAcTabs = stateInput.countyTabsAllContests()[countyName]!!
            this.converter = CountyTabsConverter(countyName, countyAcTabs, stateInput, contestInfoBuilder!!.infosByName)
            this.mvrStyles = estCountyCards!!.forCounty(countyName, converter!!, countyInput.countyPopulation())
        }

        if (countyCards == null) return
        if (countyCards == currentCountyCards) return
        logger.debug { "CiStyles setCountyInput" }

        setBeans(countyCards)
        currentCountyCards = countyCards
    }

    fun setBeans(countyCards: CountyCardsFromManifest) {
        this.cardStyleMap = countyCards.corlaCvrs.cardStyleMap()

        val styleList = mutableListOf<EstStyleBean>()
        countyCards.corlaCvrs.cardStyles().forEach {
            styleList.add(EstStyleBean(it.toMvrCardStyle()))
        }
        mvrStyles.forEach {
            styleList.add(EstStyleBean(it))
        }
        stylesTable.setBeans(styleList)

        val mvrContestCount = mutableMapOf<Int, Int>()
        mvrStyles.forEach { mvrStyle ->
            mvrStyle.possibleContests.forEach {
                val accum = mvrContestCount.getOrDefault(it, 0)
                mvrContestCount[it] = accum + mvrStyle.ncards
            }
        }
        val countyContests = mutableListOf<ContestTabulationBean>()
        countyCards.cvrTabs.forEach { (id, tab) ->
            val info = countyCards.infos[id]!!
            val contestId = converter!!.convertContestId(tab.contestId)
            val mvrCards = mvrContestCount[contestId] ?: 0
            countyContests.add(ContestTabulationBean(contestId, tab, info, mvrCards))
        }
        contestTabTable.setBeans(countyContests)
    }

    fun CvrCardStyle.toMvrCardStyle(): EstMvrStyle {
        val contestIds = this.contestIds.map { converter!!.convertContestId(it) }.sorted().toIntArray()
        return EstMvrStyle(countyInput!!.countyName, this.cardStyle, -1, contestIds, true, 0).setNcards(this.ncards)
    }

    ////////////////////////////////////////////////////////////////

    class EstStyleBean(val cvrStyle: EstMvrStyle) {
        val cardType = cvrStyle.name
        val id = cvrStyle.id
        val contestIds = cvrStyle.possibleContests.toList()
        val mvrCards = cvrStyle.mvrCards
        val ncards = cvrStyle.ncards
        val exact = cvrStyle.hasExactContests
        val mvr = cvrStyle.mvrCards > 0

        companion object {
            @JvmStatic
            fun hiddenProperties() = "cvrStyle"
        }
    }

    // tabulation from CountyCardsFromManifest
    class ContestTabulationBean(val contestId: Int, cvrTab: ContestTabulation, info: CorlaContestInfo, val mvrCards: Int) {
        val contestName = info.name
        val cvrCards = cvrTab.ncards()
        val diff = mvrCards - cvrCards
        val pctDiff = 100.0 * (mvrCards - cvrCards) / cvrCards.toDouble()
        // val pct = mvrCards / cvrCards.toDouble()

        //val votes = cvrTab.votes
        //val undervotes = cvrTab.undervotes
        //val uvPct = cvrTab.undervotes / (cvrTab.ncards().toDouble() * cvrTab.voteForN)

        companion object {
            val header =
                " id,                                     name, tabNCards, styleNCards, diffNCards, nvotes, undervotes, uvPct"

            //@JvmStatic
            //fun hiddenProperties() = "cvrTab info"

            @JvmStatic
            val beanProperties = listOf(
                TableBeanProperty("contestId", "contest Id"),
                TableBeanProperty("contestName", "contest name"),
                TableBeanProperty("cvrCards", "number of Cvrs with this contest on it"),
                TableBeanProperty("mvrCards", "estimated Cvrs from Mvr comparisons"),
                TableBeanProperty("diff", "mvrCards - cvrCards"),
                TableBeanProperty("pctDiff", "(mvrCards - cvrCards) / cvrCards"),
                TableBeanProperty("uvPct", "pct undervotes / ncards"),
            )

        }
    }

}

    /*
    fun showPrecinctStyleInfo() = buildString {
        val cardCount = precinctStyleTable.beans.sumOf { it.ncards }

        data class PrecinctStyle(val precinct: String, val style: Set<Int>)

        val uniquePrecinctStyles = mutableMapOf<PrecinctStyle, Int>()
        corlaCvrs!!.cvrs().forEach { row ->
            val ps = PrecinctStyle(row.precinctPortion?: "", row.contests())
            val accum = uniquePrecinctStyles.getOrDefault(ps, 0)
            uniquePrecinctStyles[ps] = accum + 1
        }
        var countRarePrecinctStyles = 0
        var countRarePrecinctStyleCards = 0
        uniquePrecinctStyles.forEach { (style, ncards) ->
            if (ncards < 10) {
                countRarePrecinctStyles++
                countRarePrecinctStyleCards += ncards
            }
        }

        var countRareCvrCardStyle = 0
        var countRareCvrCards = 0
        stylesTable.beans.forEach {
            if (it.ncards < 10) {
                countRareCvrCardStyle++
                countRareCvrCards += it.ncards
            }
        }

        val uniqueStyles = mutableMapOf<Set<Int>, Int>()
        corlaCvrs!!.cvrs().forEach { row ->
            val accum = uniqueStyles.getOrDefault(row.contests(), 0)
            uniqueStyles[row.contests()] = accum + 1
        }
        var countRareStyles = 0
        var countRareStyleCards = 0
        uniqueStyles.forEach { (style, ncards) ->
            if (ncards < 10) {
                countRareStyles++
                countRareStyleCards += ncards
                appendLine("rare style = ${style} ncards=$ncards")
            }
        }

        appendLine("cardCount = $cardCount")
        appendLine("unique precinct/styles = ${precinctStyleTable.beans.size}")
        appendLine("count rare precinct/styles = ${countRarePrecinctStyles} out of ${uniquePrecinctStyles.size} = ${countRarePrecinctStyleCards} cards")
        appendLine()
        appendLine("unique ballotType/styles = ${stylesTable.beans.size}")
        appendLine("count rare ballotType/style = ${countRareCvrCardStyle} out of ${stylesTable.beans.size} = ${countRareCvrCards} cards")
        appendLine()
        appendLine("unique styles = ${uniqueStyles.size}")
        appendLine("count rare styles = ${countRareStyles} out of ${uniqueStyles.size} = ${countRareStyleCards} cards ")
    } */


/*     fun showPrecinctStyleInfo() = buildString {
        val cardCount = precinctStyleTable.beans.sumOf { it.ncards }

        data class PrecinctStyle(val precinct: String, val style: Set<Int>)

        val uniquePrecinctStyles = mutableMapOf<PrecinctStyle, Int>()
        corlaCvrs!!.cvrs().forEach { row ->
            val ps = PrecinctStyle(row.precinctPortion?: "", row.contests())
            val accum = uniquePrecinctStyles.getOrDefault(ps, 0)
            uniquePrecinctStyles[ps] = accum + 1
        }
        var countRarePrecinctStyles = 0
        var countRarePrecinctStyleCards = 0
        uniquePrecinctStyles.forEach { (style, ncards) ->
            if (ncards < 10) {
                countRarePrecinctStyles++
                countRarePrecinctStyleCards += ncards
            }
        }

        var countRareCvrCardStyle = 0
        var countRareCvrCards = 0
        stylesTable.beans.forEach {
            if (it.ncards < 10) {
                countRareCvrCardStyle++
                countRareCvrCards += it.ncards
            }
        }

        val uniqueStyles = mutableMapOf<Set<Int>, Int>()
        corlaCvrs!!.cvrs().forEach { row ->
            val accum = uniqueStyles.getOrDefault(row.contests(), 0)
            uniqueStyles[row.contests()] = accum + 1
        }
        var countRareStyles = 0
        var countRareStyleCards = 0
        uniqueStyles.forEach { (style, ncards) ->
            if (ncards < 10) {
                countRareStyles++
                countRareStyleCards += ncards
                appendLine("rare style = ${style} ncards=$ncards")
            }
        }

        appendLine("cardCount = $cardCount")
        appendLine("unique precinct/styles = ${precinctStyleTable.beans.size}")
        appendLine("count rare precinct/styles = ${countRarePrecinctStyles} out of ${uniquePrecinctStyles.size} = ${countRarePrecinctStyleCards} cards")
        appendLine()
        appendLine("unique ballotType/styles = ${stylesTable.beans.size}")
        appendLine("count rare ballotType/style = ${countRareCvrCardStyle} out of ${stylesTable.beans.size} = ${countRareCvrCards} cards")
        appendLine()
        appendLine("unique styles = ${uniqueStyles.size}")
        appendLine("count rare styles = ${countRareStyles} out of ${uniqueStyles.size} = ${countRareStyleCards} cards ")
    } */




