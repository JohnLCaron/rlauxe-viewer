/*
 * Copyright (c) 2026 John L. Caron
 * See LICENSE for license information.
 */
package org.cryptobiotic.rlauxe.corla.input

import io.github.oshai.kotlinlogging.KotlinLogging
import org.cryptobiotic.rlauxe.co.county.CountyCardsFromManifest
import org.cryptobiotic.rlauxe.co.election.ElectionInput
import org.cryptobiotic.rlauxe.co.county.CountyInput
import org.cryptobiotic.rlauxe.co.county.CountyInputNoCvrs
import org.cryptobiotic.rlauxe.util.nfn
import org.cryptobiotic.rlauxe.verify.VerifyContests
import org.cryptobiotic.rlauxe.viewer.RlauxeViewerMain
import ucar.ui.widget.BAMutil
import ucar.util.prefs.PreferencesExt
import java.awt.BorderLayout
import java.awt.Component
import java.awt.event.ActionEvent
import javax.swing.*

class ColoradoInputViewer(prefs: PreferencesExt, fontSize: Float) : RlauxeViewerMain(prefs, fontSize) {
    var corlaInputPanel: ColoradoInputTable
    var countiesTab: CiCounties
    var allMvrsTable: MvrSampleTable
    var countyMvrsTable: MvrSampleTable
    var mvrComparisonPanel: MvrComparisonTable

    var countyCvrTabs  = JTabbedPane(JTabbedPane.TOP)
    var countyCardsTable: CiCountyCards
    var countyStylesTable: CiStyles
    var countyRedactionTable: CiRedactions
    var countySchemaTable: CiSchema
    // var countyMvrTable: MvrSampleTable

    var currentStateInput: ElectionInput? = null
    var currentCountyInput: CountyInput? = null

    init {
        ////////////////////////////////////////////
        // topTabs
        corlaInputPanel = ColoradoInputTable((prefs.node("ColoradoInputTable") as PreferencesExt),
            infoTA, infoWindow, fontSize) { setInput(it) }
        corlaInputPanel.getActions(actionsPanel)
        topTabs.addTab("Auditcenter Input", corlaInputPanel)
        activePanels.add(corlaInputPanel)

        countiesTab = CiCounties((prefs.node("CiCounties") as PreferencesExt),
            infoTA, infoWindow, fontSize, { setCountyInput(it) }, { setCounty(it)} )
        topTabs.addTab("Counties", countiesTab)
        activePanels.add(countiesTab)

        allMvrsTable = MvrSampleTable(
            (prefs.node("allMvrsTable") as PreferencesExt),
            infoTA, infoWindow, fontSize
        )
        topTabs.addTab("All Mvrs", allMvrsTable)
        activePanels.add(allMvrsTable)

        countyMvrsTable = MvrSampleTable(
            (prefs.node("mvrSamplePanel") as PreferencesExt),
            infoTA, infoWindow, fontSize
        )
        topTabs.addTab("County Mvrs", countyMvrsTable)
        activePanels.add(countyMvrsTable)

        mvrComparisonPanel = MvrComparisonTable(
            (prefs.node("mvrComparisonPanel") as PreferencesExt),
            infoTA, infoWindow, fontSize
        )
        topTabs.addTab("County Mvr Comparisons", mvrComparisonPanel)
        activePanels.add(mvrComparisonPanel)

        topTabs.addTab("CountyCvrs", countyCvrTabs)
        topTabs.setSelectedIndex(0)

        // countyCvrTabs
        countySchemaTable = CiSchema((prefs.node("countySchemaTable") as PreferencesExt),
            infoTA, infoWindow, fontSize)
        countyCvrTabs.addTab("CountySchema", countySchemaTable)
        activePanels.add(countySchemaTable)

        countyRedactionTable = CiRedactions((prefs.node("countyRedactionTable") as PreferencesExt),
            infoTA, infoWindow, fontSize)
        countyCvrTabs.addTab("Redactions", countyRedactionTable)
        activePanels.add(countyRedactionTable)

        countyStylesTable = CiStyles((prefs.node("cyStyles") as PreferencesExt),
            infoTA, infoWindow, fontSize)
        countyCvrTabs.addTab("MvrStyles", countyStylesTable)
        activePanels.add(countyStylesTable)

        countyCardsTable = CiCountyCards((prefs.node("countyCvrsTable") as PreferencesExt),
            infoTA, infoWindow, fontSize)
        countyCvrTabs.addTab("CountyCards", countyCardsTable)
        activePanels.add(countyCardsTable)

        countyCvrTabs.setSelectedIndex(0)
        countyCvrTabs.addChangeListener {
            val c: Component = countyCvrTabs.getSelectedComponent()
            when (c) {
                // countyCardsTable -> countyCardsTable.setSelectedTab()
                countyCardsTable -> countyCardsTable.setCountyInput(countyCards())
                countyRedactionTable -> countyRedactionTable.setCountyInput(countyCards())
                countyStylesTable -> countyStylesTable.setCountyInput(currentStateInput!!, currentCountyInput!!, countyCards())
                else -> {}
            }
            validate()
        }

        // TODO put into separate thread
        val verifyAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) {
                val verifier = VerifyContests(auditRecordDir, false)
                infoTA.setText(verifier.verify().toString())
                infoWindow.show()
            }
        }
        // Verify-icon.png
        BAMutil.setActionProperties(verifyAction, "Verify-icon.png", "Verify Audit Record", false, 'V'.code, -1)
        BAMutil.addActionToContainer(leftPanel, verifyAction)

        val infoAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) {
                infoTA.setFont(infoTA.getFont().deriveFont(fontSize))
                infoTA.setText(showInfo())
                infoWindow.show()
            }
        }
        BAMutil.setActionProperties(infoAction, "Info-icon.png", "info on Election Record", false, 'I'.code, -1)
        BAMutil.addActionToContainer(leftPanel, infoAction)

        val refreshAction: AbstractAction = object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) {
                // setAuditRecord()
            }
        }
        BAMutil.setActionProperties(refreshAction, "refresh-icon.png", "Reread Audit Record", false, '-'.code, -1)
        BAMutil.addActionToContainer(leftPanel, refreshAction)

        this.rightPanel.add(actionsPanel, BorderLayout.EAST)
        headerLabel.setText("")

        logger.debug{"ColoradoInputViewer started"}
    }

    override fun name() = "Colorado Input Data"
    override fun saveMine() {
        logger.debug{"saveMine"}
    }

    fun setInput(input: ElectionInput) {
        currentStateInput = input
        countiesTab.setColoradoInput(input)
        allMvrsTable.setColoradoInput(input, null)
        headerLabel.setText(input.name())
        logger.info{"ColoradoInput.setAuditRecord to $auditRecordDir"}
    }

    fun setCountyInput(countyInput: CountyInput) {
        currentCountyInput = countyInput
        countyCards = null

        countyMvrsTable.setColoradoInput(currentStateInput!!, countyInput.countyName)
        mvrComparisonPanel.setColoradoInput(currentStateInput!!, countyInput.countyName)

        countySchemaTable.setCorlaInput( currentStateInput!!, countyInput)
        // countyStylesTable.setCountyInput(countyInput)
        // countyRedactionTable.setCorlaCvrs(countySchemaTable.currentCorlaCvrs)
        //countyMvrTable.setColoradoInput(currentStateInput!!, countyInput.countyName)
        // countyCardsTable.setCountyInput(countyCards())

        topTabs.setSelectedComponent(countyCvrTabs)
        countyCvrTabs.setSelectedIndex(0)
        headerLabel.setText("${currentStateInput!!.name()} : ${countyInput.countyName} County")
    }

    fun setCounty(countyName: String) {
        countyMvrsTable.setColoradoInput(currentStateInput!!, countyName)
        mvrComparisonPanel.setColoradoInput(currentStateInput!!, countyName)
        headerLabel.setText("${currentStateInput!!.name()} : ${countyName} County")
    }

    fun showInfo() = buildString {
        if (currentStateInput != null) {
            val cc = currentStateInput!!
            appendLine("electionName = ${cc.name()}")
            appendLine("seed = ${cc.seed}")
            appendLine("year = ${cc.year}")
            appendLine("ncontests = ${cc.ncontests()}")
            appendLine("nuncontested = ${cc.nuncontested()}")
            appendLine("skipCounties = ${cc.skipCounties()}")
            appendLine("counties = ${cc.counties()}")
            appendLine()
        }

        if (currentCountyInput != null) {
            val cc = currentCountyInput!!
            appendLine("electionName = ${cc.electionName}")
            appendLine("countyName = ${cc.countyName}")
            appendLine("manifestSource = ${cc.manifestSource}")
            appendLine("cvrsSource = ${cc.cvrsSource}")
            appendLine()

            if (countyCards() != null) {
                val corlaCvrs = countyCards()!!.corlaCvrs
                appendLine("         cvrs = ${nfn(corlaCvrs.nrows(), 6)}")
                val nredactedCvrs = corlaCvrs.redaction().nredactedCvrs()
                appendLine("redacted cvrs = ${nfn(nredactedCvrs, 6)}")
                appendLine("   total cvrs = ${nfn(corlaCvrs.nrows() + nredactedCvrs, 6)}")
                appendLine()
                appendLine("# contests = ${corlaCvrs.schema.contests.size}")
                appendLine("# redactedGroups = ${corlaCvrs.redaction().groups().size}")
                appendLine("# cardStyles = ${corlaCvrs.cardStyles().size}")
                val sumCardStyles = corlaCvrs.cardStyles().sumOf { it.ncards }
                appendLine("sum cardStyles.count = ${sumCardStyles}")

                appendLine()
                appendLine("cvr file election name = ${corlaCvrs.electionName}")
                appendLine("cvr formatVersion= ${corlaCvrs.formatVersion}")
                appendLine("cvr redactionVersion = ${corlaCvrs.redactionVersion}")
            }
        }
    }

    private var countyCards: CountyCardsFromManifest? = null
    fun countyCards(): CountyCardsFromManifest? {
        if (countyCards != null) return countyCards!!
        if (currentCountyInput is CountyInputNoCvrs) return null
        logger.debug{"make CountyCardsFromManifest for ${currentCountyInput!!.countyName}"}
        countyCards =  CountyCardsFromManifest(currentCountyInput!!)
        return countyCards!!
    }

    companion object {
        private val logger = KotlinLogging.logger("ColoradoInput")
    }

}
