/*
 * Copyright (c) 2026 John L. Caron
 * See LICENSE for license information.
 */

package org.cryptobiotic.rlauxe.viewer

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.audit.AuditableCard
import org.cryptobiotic.rlauxe.audit.StyleIF
import org.cryptobiotic.rlauxe.beans.BeanProperties
import org.cryptobiotic.rlauxe.beans.BeanTable
import org.cryptobiotic.rlauxe.persist.AuditRecord
import org.cryptobiotic.rlauxe.persist.AuditRecordIF
import org.cryptobiotic.rlauxe.persist.CompositeAuditRecord
import org.cryptobiotic.rlauxe.persist.SortedManifest
import org.cryptobiotic.rlauxe.persist.csv.AddStyles
import org.cryptobiotic.rlauxe.persist.csv.readCardsAndMergeToList
import org.cryptobiotic.rlauxe.persist.csv.readCardsCsvIterator
import org.cryptobiotic.rlauxe.persist.csv.writeCardCsvFile
import org.cryptobiotic.rlauxe.workflow.PersistedMvrManager
import ucar.ui.widget.IndependentWindow
import ucar.ui.widget.TextHistoryPane
import ucar.util.prefs.PreferencesExt
import java.awt.BorderLayout
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JSplitPane
import javax.swing.event.ListSelectionEvent
import kotlin.use

private val logger = KotlinLogging.logger("CardTable")

class CardTable(
    val prefs: PreferencesExt,
    val infoTA: TextHistoryPane,
    val infoWindow: IndependentWindow,
    fontSize: Float,
) : JPanel(), AuditRecordViewerIF {

    private val cardTable: BeanTable<CardBean>
    var localInfo: TextHistoryPane = TextHistoryPane()

    private val split1: JSplitPane

    private var auditRecord: AuditRecord? = null
    // private var mvrManager: PersistedMvrManager? = null
    private var needsReading = true

    // private var cardManifest: SortedManifest? = null
    var poolMap: MutableMap<String, StyleIF> = mutableMapOf<String, StyleIF>()

    init {
        cardTable = BeanTable(
            CardBean::class.java, prefs.node("cardTable") as PreferencesExt, false,
            "CardManifest", "AuditableCard", null
        )
        cardTable.addListSelectionListener { e: ListSelectionEvent? ->
            val cardBean = cardTable.getSelectedBean()
            if (cardBean != null) {
                setSelectedCard(cardBean)
            }
        }
        cardTable.addPopupOption(
            "Show Row",
            cardTable.makeShowAction(infoTA, infoWindow) { bean: CardBean -> showCard(bean) }
        )

        //cardTable.addPopupOption("Show Population", cardTable.makeShowAction(localInfo,
        //    bean -> ((cardTable) bean).show()));
        setFontSize(fontSize)

        // layout of tables
        split1 = JSplitPane(JSplitPane.VERTICAL_SPLIT, false, cardTable, localInfo)
        split1.setDividerLocation(prefs.getInt("splitPos1", 200))

        setLayout(BorderLayout())
        add(split1, BorderLayout.CENTER)

        logger.debug { "cardTable init" }
    }

    override fun setFontSize(size: Float) {
        cardTable.setFontSize(size)
        localInfo.setFontSize(size)
    }

    override fun setAuditRecord(auditRecord: AuditRecordIF): Boolean {
        if (auditRecord is CompositeAuditRecord) return false

        logger.debug{"CardTable setAuditRecord from ${auditRecord.topdir}"}
        cardTable.setBeans(null)
        this.auditRecord = auditRecord as AuditRecord
        // this.mvrManager = PersistedMvrManager(this.auditRecord!!, false)

        needsReading = true

        return true
    }

    fun setSelectedTab() {
        if (auditRecord != null && needsReading) {
            val ok = if (auditRecord!!.isPartial) readCards() else readSortedCards()
            if (ok) needsReading = false
        }
    }

    fun readSortedCards(): Boolean {
        if (auditRecord == null) return false
        val config = auditRecord!!.config
        val cutoff = config.round.sampling.contestSampleCutoff
        val ncardsToRead = if (cutoff == null || cutoff < 10001) 10001 else cutoff
        val mvrManager = PersistedMvrManager(this.auditRecord!!, false)

        try {
            val cardManifest = mvrManager.sortedManifest()
            val styles = mvrManager.styles()
            val pools = mutableMapOf<String, StyleIF>() // sorted
            for (pool in styles) {
                val cardStyle = "P" + pool.id()
                pools.put(cardStyle, pool)
            }
            this.poolMap = pools

            val beanList = mutableListOf<CardBean>()
            var index = 1
            cardManifest.cardIterable.iterator().use { iter ->
                while (iter.hasNext() && index < ncardsToRead) {
                    val card = iter.next()
                    beanList.add(CardBean(card))
                    index++
                }
            }
            cardTable.setBeans(beanList)
            logger.debug { "readSortedCards $index cards from ${auditRecord!!.topdir}" }
        } catch (e: Exception) {
            e.printStackTrace()
            JOptionPane.showMessageDialog(null, e.message)
            logger.error(e){"setAuditRecord failed"}
            return false
        }

        return true
    }

    fun readCards(): Boolean {
        if (auditRecord == null) return false
        val config = auditRecord!!.config
        val cutoff = config.round.sampling.contestSampleCutoff
        val ncardsToRead = if (cutoff == null || cutoff < 10001) 10001 else cutoff

        try {
            val publisher = auditRecord!!.publisher
            val styles = auditRecord!!.readCardStyles()
            val cardManifestIter = readCardsCsvIterator(publisher.cardManifestFile(), AddStyles(styles))

            val pools = mutableMapOf<String, StyleIF>() // sorted
            for (pool in styles) {
                val cardStyle = "P" + pool.id()
                pools.put(cardStyle, pool)
            }
            this.poolMap = pools

            val beanList = mutableListOf<CardBean>()
            var index = 1
            cardManifestIter.use { iter ->
                while (iter.hasNext() && index < ncardsToRead) {
                    val card = iter.next()
                    beanList.add(CardBean(card))
                    index++
                }
            }
            cardTable.setBeans(beanList)
            logger.debug { "readCards $index cards "}
        } catch (e: Exception) {
            e.printStackTrace()
            JOptionPane.showMessageDialog(null, e.message)
            logger.error(e){"setAuditRecord failed"}
            return false
        }

        return true
    }

    fun findPool(cardStyle: String?): StyleIF? {
        return poolMap.get(cardStyle)
    }

    fun setSelectedCard(bean: CardBean) {
        localInfo.setText(bean.show())
        localInfo.gotoTop()
    }

    fun showCard(bean: CardBean) = buildString {
        append(cardTable.tableModel.showBean(bean, BeanProperties.cards))
    }

    override fun saveState() {
        cardTable.saveState(false)

        prefs.putInt("splitPos1", split1.getDividerLocation())
    }
}

class CardBean(val card: AuditableCard) {
    val id = card.id()
    val county = card.county
    val location = card.location()
    val manifestIndex = card.index()
    val prn = card.prn()
    val phantom = card.phantom()
    val possibleContests: String = card.possibleContests().contentToString()
    val styleId = card.styleId
    val styleName = card.style?.name() ?: "not set"
    val poolId = card.poolId()

    val votes = card.voteString()

    fun show()= buildString {
        appendLine(card.toString())
        appendLine(card.style?.toString() ?: "style not set")
    }

    companion object {
        @JvmStatic
        fun hiddenProperties() = "card";
    }

}
