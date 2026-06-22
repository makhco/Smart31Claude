package com.example.slix2

import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.NfcV
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.tabs.TabLayout

class MainActivity : AppCompatActivity(), NfcAdapter.ReaderCallback {

    private var nfcAdapter: NfcAdapter? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var currentTab = 0   // 0 = provision, 1 = recovery
    @Volatile private var busy = false

    private lateinit var panelProvision: View
    private lateinit var panelRecovery: View
    private lateinit var statusProvision: TextView
    private lateinit var statusRecovery: TextView
    private lateinit var logProvision: TextView
    private lateinit var logRecovery: TextView
    private lateinit var scrollProvision: ScrollView
    private lateinit var scrollRecovery: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        panelProvision = findViewById(R.id.panelProvision)
        panelRecovery = findViewById(R.id.panelRecovery)
        statusProvision = findViewById(R.id.statusProvision)
        statusRecovery = findViewById(R.id.statusRecovery)
        logProvision = findViewById(R.id.logProvision)
        logRecovery = findViewById(R.id.logRecovery)
        scrollProvision = findViewById(R.id.scrollProvision)
        scrollRecovery = findViewById(R.id.scrollRecovery)

        findViewById<Button>(R.id.clearProvision).setOnClickListener { logProvision.text = "" }
        findViewById<Button>(R.id.clearRecovery).setOnClickListener { logRecovery.text = "" }

        val tabs = findViewById<TabLayout>(R.id.tabs)
        tabs.addTab(tabs.newTab().setText(getString(R.string.tab_provision)))
        tabs.addTab(tabs.newTab().setText(getString(R.string.tab_recovery)))
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                currentTab = tab.position
                showPanel(currentTab)
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        showPanel(0)

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        if (nfcAdapter == null) {
            statusProvision.text = getString(R.string.no_nfc)
            statusRecovery.text = getString(R.string.no_nfc)
        }
    }

    private fun showPanel(index: Int) {
        panelProvision.visibility = if (index == 0) View.VISIBLE else View.GONE
        panelRecovery.visibility = if (index == 1) View.VISIBLE else View.GONE
    }

    override fun onResume() {
        super.onResume()
        val opts = Bundle().apply {
            // Give long operations time without the platform deciding the tag left.
            putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 2000)
        }
        nfcAdapter?.enableReaderMode(
            this,
            this,
            NfcAdapter.FLAG_READER_NFC_V or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
            opts
        )
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableReaderMode(this)
    }

    /** Called on a background (binder) thread when a tag enters the field. */
    override fun onTagDiscovered(tag: Tag) {
        val tab = currentTab
        val nfcV = NfcV.get(tag)
        if (nfcV == null) {
            appendLog(tab, ">> Unsupported tag (not ISO 15693 / NfcV)")
            return
        }
        if (busy) return
        busy = true
        setStatus(tab, getString(R.string.status_working))

        Thread {
            val log: (String) -> Unit = { line -> appendLog(tab, line) }
            try {
                nfcV.connect()
                val slix = ICodeSlix2(nfcV, tag.id, log)
                val ok = if (tab == 0) Flows.provision(slix, log) else Flows.recovery(slix, log)
                setStatus(tab, if (ok) getString(R.string.status_success) else getString(R.string.status_fail))
            } catch (e: Exception) {
                log(">> ERROR: ${e.message}")
                setStatus(tab, getString(R.string.status_fail))
            } finally {
                try { nfcV.close() } catch (_: Exception) {}
                appendLog(tab, "————————————————————————————")
                busy = false
            }
        }.start()
    }

    private fun appendLog(tab: Int, line: String) {
        mainHandler.post {
            val tv = if (tab == 0) logProvision else logRecovery
            val sv = if (tab == 0) scrollProvision else scrollRecovery
            tv.append(line + "\n")
            sv.post { sv.fullScroll(View.FOCUS_DOWN) }
        }
    }

    private fun setStatus(tab: Int, text: String) {
        mainHandler.post {
            (if (tab == 0) statusProvision else statusRecovery).text = text
        }
    }
}
