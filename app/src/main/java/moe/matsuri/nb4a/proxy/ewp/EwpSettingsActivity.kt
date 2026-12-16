package moe.matsuri.nb4a.proxy.ewp

import android.os.Bundle
import androidx.preference.EditTextPreference
import androidx.preference.PreferenceFragmentCompat
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.preference.EditTextPreferenceModifiers
import io.nekohasekai.sagernet.fmt.resolveXHTTPMode
import io.nekohasekai.sagernet.ktx.applyDefaultValues
import io.nekohasekai.sagernet.ui.profile.ProfileSettingsActivity
import moe.matsuri.nb4a.proxy.PreferenceBinding
import moe.matsuri.nb4a.proxy.PreferenceBindingManager
import moe.matsuri.nb4a.proxy.Type
import moe.matsuri.nb4a.ui.SimpleMenuPreference

class EwpSettingsActivity : ProfileSettingsActivity<EwpBean>() {
    override fun createEntity() = EwpBean().applyDefaultValues()

    private val pbm = PreferenceBindingManager()
    private val name = pbm.add(PreferenceBinding(Type.Text, "name"))
    private val serverAddress = pbm.add(PreferenceBinding(Type.Text, "serverAddress"))
    private val serverPort = pbm.add(PreferenceBinding(Type.TextToInt, "serverPort"))
    private val uuid = pbm.add(PreferenceBinding(Type.Text, "uuid"))
    private val serverPublicKey = pbm.add(PreferenceBinding(Type.Text, "serverPublicKey"))
    private val serverId = pbm.add(PreferenceBinding(Type.Text, "serverId"))
    private val routeEpoch = pbm.add(PreferenceBinding(Type.TextToInt, "routeEpoch"))
    private val earlyServerFinished = pbm.add(PreferenceBinding(Type.Bool, "earlyServerFinished"))

    private val type = pbm.add(PreferenceBinding(Type.Text, "type"))
    private val host = pbm.add(PreferenceBinding(Type.Text, "host"))
    private val path = pbm.add(PreferenceBinding(Type.Text, "path"))

    private val xhttpBrowser = pbm.add(PreferenceBinding(Type.Bool, "xhttpBrowser"))
    private val xhttpGRPCFraming = pbm.add(PreferenceBinding(Type.Bool, "xhttpGRPCFraming"))
    private val xhttpMode = pbm.add(PreferenceBinding(Type.Text, "xhttpMode"))
    private val xhttpPaddingBytes = pbm.add(PreferenceBinding(Type.Text, "xhttpPaddingBytes"))
    private val xhttpXmuxMaxConcurrency = pbm.add(PreferenceBinding(Type.Text, "xhttpXmuxMaxConcurrency"))
    private val xhttpXmuxMaxConnections = pbm.add(PreferenceBinding(Type.Text, "xhttpXmuxMaxConnections"))
    private val xhttpXmuxCMaxReuseTimes = pbm.add(PreferenceBinding(Type.Text, "xhttpXmuxCMaxReuseTimes"))
    private val xhttpXmuxHMaxRequestTimes = pbm.add(PreferenceBinding(Type.Text, "xhttpXmuxHMaxRequestTimes"))
    private val xhttpXmuxHMaxReusableSecs = pbm.add(PreferenceBinding(Type.Text, "xhttpXmuxHMaxReusableSecs"))
    private val xhttpXmuxHKeepAlivePeriod = pbm.add(PreferenceBinding(Type.TextToInt, "xhttpXmuxHKeepAlivePeriod"))

    private val sni = pbm.add(PreferenceBinding(Type.Text, "sni"))
    private val alpn = pbm.add(PreferenceBinding(Type.Text, "alpn"))
    private val certificates = pbm.add(PreferenceBinding(Type.Text, "certificates"))
    private val allowInsecure = pbm.add(PreferenceBinding(Type.Bool, "allowInsecure"))
    private val tlsFragment = pbm.add(PreferenceBinding(Type.Bool, "tlsFragment"))
    private val tlsRecordFragment = pbm.add(PreferenceBinding(Type.Bool, "tlsRecordFragment"))

    private val utlsFingerprint = pbm.add(PreferenceBinding(Type.Text, "utlsFingerprint"))
    private val realityPubKey = pbm.add(PreferenceBinding(Type.Text, "realityPubKey"))
    private val realityShortId = pbm.add(PreferenceBinding(Type.Text, "realityShortId"))
    private val disableX25519MLKEM768 = pbm.add(PreferenceBinding(Type.Bool, "disableX25519MLKEM768"))

    private val enableECH = pbm.add(PreferenceBinding(Type.Bool, "enableECH"))
    private val echConfig = pbm.add(PreferenceBinding(Type.Text, "echConfig"))
    private val echQueryServerName = pbm.add(PreferenceBinding(Type.Text, "echQueryServerName"))

    private val enableMux = pbm.add(PreferenceBinding(Type.Bool, "enableMux"))
    private val muxPadding = pbm.add(PreferenceBinding(Type.Bool, "muxPadding"))
    private val muxType = pbm.add(PreferenceBinding(Type.TextToInt, "muxType"))
    private val muxConcurrency = pbm.add(PreferenceBinding(Type.TextToInt, "muxConcurrency"))

    override fun EwpBean.init() {
        pbm.writeToCacheAll(this)
    }

    override fun EwpBean.serialize() {
        pbm.fromCacheAll(this)
    }

    override fun PreferenceFragmentCompat.createPreferences(
        savedInstanceState: Bundle?,
        rootKey: String?
    ) {
        addPreferencesFromResource(R.xml.ewp_preferences)
        pbm.setPreferenceFragment(this)

        findPreference<EditTextPreference>(Key.SERVER_PORT)!!.apply {
            setOnBindEditTextListener(EditTextPreferenceModifiers.Port)
        }
        findPreference<EditTextPreference>("uuid")!!.apply {
            summaryProvider = PasswordSummaryProvider
        }

        val xhttpCategory = findPreference<androidx.preference.PreferenceCategory>("serverXhttpCategory")
        val xhttpXmuxCategory = findPreference<androidx.preference.PreferenceCategory>("serverXhttpXmuxCategory")
        val modePreference = xhttpMode.preference as SimpleMenuPreference
        var currentNetwork = type.readStringFromCache()
        var currentBrowser = xhttpBrowser.readBoolFromCache()
        var currentGRPCFraming = xhttpGRPCFraming.readBoolFromCache()
        var xhttpModeBeforeRestriction = ""

        fun updateBrowserView() {
            val browser = currentBrowser && currentNetwork == "xhttp"
            if (currentGRPCFraming) {
                modePreference.setEntries(R.array.xhttp_grpc_mode_entry)
                modePreference.setEntryValues(R.array.xhttp_grpc_mode_value)
            } else if (currentBrowser) {
                modePreference.setEntries(R.array.xhttp_browser_mode_entry)
                modePreference.setEntryValues(R.array.xhttp_browser_mode_value)
            } else {
                modePreference.setEntries(R.array.xhttp_mode_entry)
                modePreference.setEntryValues(R.array.xhttp_mode_value)
            }
            if (!currentBrowser && !currentGRPCFraming && xhttpModeBeforeRestriction.isNotBlank()) {
                modePreference.value = xhttpModeBeforeRestriction
                xhttpModeBeforeRestriction = ""
            } else {
                val mode = xhttpMode.readStringFromCache()
                val resolved = resolveXHTTPMode(mode, currentBrowser, currentGRPCFraming)
                if (mode != resolved) {
                    if (xhttpModeBeforeRestriction.isBlank()) xhttpModeBeforeRestriction = mode
                }
                // The same mode can have a different index after changing lists.
                modePreference.value = resolved
            }
            if (currentNetwork == "xhttp") {
                path.preference.setTitle(if (currentGRPCFraming) R.string.grpc_service_name else R.string.xhttp_path)
            } else {
                path.preference.setTitle(R.string.path)
            }

            xhttpXmuxCategory?.isEnabled = !browser
            allowInsecure.preference.isEnabled = !browser
            utlsFingerprint.preference.isEnabled = !browser
            tlsFragment.preference.isEnabled = !browser
            tlsRecordFragment.preference.isEnabled = !browser
        }

        fun updateTransportView(network: String) {
            currentNetwork = network
            xhttpCategory?.isVisible = network == "xhttp"
            xhttpXmuxCategory?.isVisible = network == "xhttp"
            xhttpBrowser.preference.isVisible = true
            updateBrowserView()
        }

        updateTransportView(type.readStringFromCache())

        findPreference<moe.matsuri.nb4a.ui.SimpleMenuPreference>("type")?.setOnPreferenceChangeListener { _, newValue ->
            updateTransportView(newValue as String)
            true
        }
        xhttpGRPCFraming.preference.setOnPreferenceChangeListener { _, newValue ->
            currentGRPCFraming = newValue as Boolean
            updateBrowserView()
            true
        }
        modePreference.setOnPreferenceChangeListener { _, _ ->
            view?.post { updateBrowserView() }
            true
        }
        updateBrowserView()

        // Show the library defaults that apply when the tuning fields are left
        // unset. Values are Xray-aligned and uniform across modes.
        findPreference<androidx.preference.Preference>("xhttpModeDefaultsInfo")
            ?.summary = getString(R.string.xhttp_defaults_summary)

        // REALITY <-> ECH are mutually exclusive (see EwpFmt buildEwpTLS).
        // Hide whichever section is incompatible with the current state
        // so users don't believe both are active.
        val echCategory = findPreference<androidx.preference.Preference>("serverECHCategory")
        val realityPubKeyPref = findPreference<EditTextPreference>("realityPubKey")
        val realityShortIdPref = findPreference<EditTextPreference>("realityShortId")
        val disableRealityPqcPref = findPreference<androidx.preference.SwitchPreference>("disableX25519MLKEM768")
        val enableEchPref = findPreference<androidx.preference.SwitchPreference>("enableECH")

        fun syncMutex() {
            val realityOn = !realityPubKeyPref?.text.isNullOrBlank()
            val echOn = enableEchPref?.isChecked == true
            echCategory?.isEnabled = !realityOn
            realityPubKeyPref?.isEnabled = !echOn
            realityShortIdPref?.isEnabled = !echOn
            disableRealityPqcPref?.isEnabled = realityOn && !echOn && !currentBrowser
        }
        syncMutex()
        realityPubKeyPref?.setOnPreferenceChangeListener { _, _ ->
            view?.post { syncMutex() }; true
        }
        enableEchPref?.setOnPreferenceChangeListener { _, _ ->
            view?.post { syncMutex() }; true
        }
        xhttpBrowser.preference.setOnPreferenceChangeListener { _, newValue ->
            currentBrowser = newValue as Boolean
            updateBrowserView()
            syncMutex()
            true
        }
    }
}
