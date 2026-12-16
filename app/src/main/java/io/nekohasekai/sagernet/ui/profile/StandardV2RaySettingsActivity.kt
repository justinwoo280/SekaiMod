package io.nekohasekai.sagernet.ui.profile

import android.os.Bundle
import androidx.preference.EditTextPreference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.preference.EditTextPreferenceModifiers
import io.nekohasekai.sagernet.fmt.resolveXHTTPMode
import io.nekohasekai.sagernet.fmt.http.HttpBean
import io.nekohasekai.sagernet.fmt.trojan.TrojanBean
import io.nekohasekai.sagernet.fmt.v2ray.StandardV2RayBean
import io.nekohasekai.sagernet.fmt.v2ray.VMessBean
import moe.matsuri.nb4a.proxy.PreferenceBinding
import moe.matsuri.nb4a.proxy.PreferenceBindingManager
import moe.matsuri.nb4a.proxy.Type
import moe.matsuri.nb4a.ui.SimpleMenuPreference

abstract class StandardV2RaySettingsActivity : ProfileSettingsActivity<StandardV2RayBean>() {

    var tmpBean: StandardV2RayBean? = null

    private val pbm = PreferenceBindingManager()
    private val name = pbm.add(PreferenceBinding(Type.Text, "name"))
    private val serverAddress = pbm.add(PreferenceBinding(Type.Text, "serverAddress"))
    private val serverPort = pbm.add(PreferenceBinding(Type.TextToInt, "serverPort"))
    private val uuid = pbm.add(PreferenceBinding(Type.Text, "uuid"))
    private val username = pbm.add(PreferenceBinding(Type.Text, "username"))
    private val password = pbm.add(PreferenceBinding(Type.Text, "password"))
    private val alterId = pbm.add(PreferenceBinding(Type.TextToInt, "alterId"))
    private val encryption = pbm.add(PreferenceBinding(Type.Text, "encryption"))
    private val type = pbm.add(PreferenceBinding(Type.Text, "type"))
    private val host = pbm.add(PreferenceBinding(Type.Text, "host"))
    private val path = pbm.add(PreferenceBinding(Type.Text, "path"))
    private val packetEncoding = pbm.add(PreferenceBinding(Type.TextToInt, "packetEncoding"))
    private val wsMaxEarlyData = pbm.add(PreferenceBinding(Type.TextToInt, "wsMaxEarlyData"))
    private val earlyDataHeaderName = pbm.add(PreferenceBinding(Type.Text, "earlyDataHeaderName"))
    private val security = pbm.add(PreferenceBinding(Type.Text, "security"))
    private val sni = pbm.add(PreferenceBinding(Type.Text, "sni"))
    private val alpn = pbm.add(PreferenceBinding(Type.Text, "alpn"))
    private val certificates = pbm.add(PreferenceBinding(Type.Text, "certificates"))
    private val allowInsecure = pbm.add(PreferenceBinding(Type.Bool, "allowInsecure"))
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

    private val xhttpMode = pbm.add(PreferenceBinding(Type.Text, "xhttpMode"))
    private val xhttpBrowser = pbm.add(PreferenceBinding(Type.Bool, "xhttpBrowser"))
    private val xhttpGRPCFraming = pbm.add(PreferenceBinding(Type.Bool, "xhttpGRPCFraming"))
    private val xhttpPaddingBytes = pbm.add(PreferenceBinding(Type.Text, "xhttpPaddingBytes"))
    private val xhttpXmuxMaxConcurrency = pbm.add(PreferenceBinding(Type.Text, "xhttpXmuxMaxConcurrency"))
    private val xhttpXmuxMaxConnections = pbm.add(PreferenceBinding(Type.Text, "xhttpXmuxMaxConnections"))
    private val xhttpXmuxCMaxReuseTimes = pbm.add(PreferenceBinding(Type.Text, "xhttpXmuxCMaxReuseTimes"))
    private val xhttpXmuxHMaxRequestTimes = pbm.add(PreferenceBinding(Type.Text, "xhttpXmuxHMaxRequestTimes"))
    private val xhttpXmuxHMaxReusableSecs = pbm.add(PreferenceBinding(Type.Text, "xhttpXmuxHMaxReusableSecs"))
    private val xhttpXmuxHKeepAlivePeriod = pbm.add(PreferenceBinding(Type.TextToInt, "xhttpXmuxHKeepAlivePeriod"))

    override fun StandardV2RayBean.init() {
        if (this is TrojanBean) {
            this@StandardV2RaySettingsActivity.uuid.fieldName = "password"
            this@StandardV2RaySettingsActivity.password.disable = true
        }

        tmpBean = this // copy bean
        pbm.writeToCacheAll(this)
    }

    override fun StandardV2RayBean.serialize() {
        pbm.fromCacheAll(this)
    }

    private lateinit var securityCategory: PreferenceCategory
    private lateinit var tlsCamouflageCategory: PreferenceCategory
    private lateinit var wsCategory: PreferenceCategory
    private lateinit var echCategory: PreferenceCategory
    private lateinit var xhttpCategory: PreferenceCategory
    private lateinit var xhttpXmuxCategory: PreferenceCategory

    override fun PreferenceFragmentCompat.createPreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        addPreferencesFromResource(R.xml.standard_v2ray_preferences)
        pbm.setPreferenceFragment(this)
        securityCategory = findPreference(Key.SERVER_SECURITY_CATEGORY)!!
        tlsCamouflageCategory = findPreference(Key.SERVER_TLS_CAMOUFLAGE_CATEGORY)!!
        echCategory = findPreference(Key.SERVER_ECH_CATEORY)!!
        wsCategory = findPreference(Key.SERVER_WS_CATEGORY)!!
        xhttpCategory = findPreference(Key.SERVER_XHTTP_CATEGORY)!!
        xhttpXmuxCategory = findPreference(Key.SERVER_XHTTP_XMUX_CATEGORY)!!


        // vmess/vless/http/trojan
        val isHttp = tmpBean is HttpBean
        val isVmess = tmpBean is VMessBean && tmpBean?.isVLESS == false
        val isVless = tmpBean?.isVLESS == true
        browserCapable = isVless
        currentBrowser = browserCapable && xhttpBrowser.readBoolFromCache()
        currentGRPCFraming = xhttpGRPCFraming.readBoolFromCache()

        serverPort.preference.apply {
            this as EditTextPreference
            setOnBindEditTextListener(EditTextPreferenceModifiers.Port)
        }

        alterId.preference.apply {
            this as EditTextPreference
            setOnBindEditTextListener(EditTextPreferenceModifiers.Port)
        }

        uuid.preference.summaryProvider = PasswordSummaryProvider

        type.preference.isVisible = !isHttp
        uuid.preference.isVisible = !isHttp
        packetEncoding.preference.isVisible = isVmess || isVless
        alterId.preference.isVisible = isVmess
        encryption.preference.isVisible = isVmess || isVless
        username.preference.isVisible = isHttp
        password.preference.isVisible = isHttp

        if (tmpBean is TrojanBean) {
            uuid.preference.title = resources.getString(R.string.password)
        }

        encryption.preference.apply {
            this as SimpleMenuPreference
            if (isVless) {
                title = resources.getString(R.string.xtls_flow)
                setIcon(R.drawable.ic_baseline_stream_24)
                setEntries(R.array.xtls_flow_value)
                setEntryValues(R.array.xtls_flow_value)
            } else {
                setEntries(R.array.vmess_encryption_value)
                setEntryValues(R.array.vmess_encryption_value)
            }
        }

        // menu with listener

        type.preference.apply {
            updateView(type.readStringFromCache())
            this as SimpleMenuPreference
            if (!isVless) {
                setEntries(R.array.networks_value_no_xhttp)
                setEntryValues(R.array.networks_value_no_xhttp)
            }
            setOnPreferenceChangeListener { _, newValue ->
                updateView(newValue as String)
                true
            }
        }

        security.preference.apply {
            updateTls(security.readStringFromCache())
            this as SimpleMenuPreference
            setOnPreferenceChangeListener { _, newValue ->
                updateTls(newValue as String)
                true
            }
        }

        xhttpBrowser.preference.isVisible = browserCapable
        xhttpGRPCFraming.preference.setOnPreferenceChangeListener { _, newValue ->
            currentGRPCFraming = newValue as Boolean
            updateBrowserView()
            true
        }
        xhttpMode.preference.setOnPreferenceChangeListener { _, _ ->
            view?.post { updateBrowserView() }
            true
        }
        updateBrowserView()

        val realityPubKeyPref = findPreference<EditTextPreference>("realityPubKey")
        val realityShortIdPref = findPreference<EditTextPreference>("realityShortId")
        val disableRealityPqcPref = findPreference<androidx.preference.SwitchPreference>("disableX25519MLKEM768")
        val enableEchPref = findPreference<androidx.preference.SwitchPreference>("enableECH")
        fun syncTlsCamouflageMutex() {
            val realityOn = !realityPubKeyPref?.text.isNullOrBlank()
            val echOn = enableEchPref?.isChecked == true
            echCategory.isEnabled = !realityOn
            realityPubKeyPref?.isEnabled = !echOn
            realityShortIdPref?.isEnabled = !echOn
            disableRealityPqcPref?.isEnabled = realityOn && !echOn && !currentBrowser
        }
        syncTlsCamouflageMutex()
        realityPubKeyPref?.setOnPreferenceChangeListener { _, _ ->
            view?.post { syncTlsCamouflageMutex() }
            true
        }
        enableEchPref?.setOnPreferenceChangeListener { _, _ ->
            view?.post { syncTlsCamouflageMutex() }
            true
        }
        xhttpBrowser.preference.setOnPreferenceChangeListener { _, newValue ->
            currentBrowser = newValue as Boolean
            updateBrowserView()
            syncTlsCamouflageMutex()
            true
        }

        // XHTTP default values shown when tuning fields are left unset.
        // Values are Xray-aligned and uniform across modes.
        findPreference<androidx.preference.Preference>("xhttpModeDefaultsInfo")
            ?.summary = getString(R.string.xhttp_defaults_summary)
    }

    private fun updateView(network: String) {
        currentNetworkType = network
        host.preference.isVisible = false
        path.preference.isVisible = false
        wsCategory.isVisible = false
        xhttpCategory.isVisible = false
        xhttpXmuxCategory.isVisible = false
        updateCamouflageVisibility()

        when (network) {
            "tcp" -> {
                host.preference.setTitle(R.string.http_host)
                path.preference.setTitle(R.string.http_path)
            }

            "http" -> {
                host.preference.setTitle(R.string.http_host)
                path.preference.setTitle(R.string.http_path)
                host.preference.isVisible = true
                path.preference.isVisible = true
            }

            "ws" -> {
                host.preference.setTitle(R.string.ws_host)
                path.preference.setTitle(R.string.ws_path)
                host.preference.isVisible = true
                path.preference.isVisible = true
                wsCategory.isVisible = true
            }

            "grpc" -> {
                path.preference.setTitle(R.string.grpc_service_name)
                path.preference.isVisible = true
            }

            "httpupgrade" -> {
                host.preference.setTitle(R.string.http_upgrade_host)
                path.preference.setTitle(R.string.http_upgrade_path)
                host.preference.isVisible = true
                path.preference.isVisible = true
            }

            "xhttp" -> {
                host.preference.setTitle(R.string.xhttp_host)
                path.preference.setTitle(R.string.xhttp_path)
                host.preference.isVisible = true
                path.preference.isVisible = true
                xhttpCategory.isVisible = true
                xhttpXmuxCategory.isVisible = true
            }
        }
        xhttpBrowser.preference.isVisible = browserCapable
        updateBrowserView()
    }

    private fun updateTls(tls: String) {
        currentSecurityType = tls
        val isTLS = "tls" in tls
        securityCategory.isVisible = isTLS
        echCategory.isVisible = isTLS
        updateCamouflageVisibility()
    }

    // REALITY and uTLS fingerprint only make sense over TCP/TLS. QUIC-class
    // transports (v2ray "quic") do their own TLS handshake in QUIC, where
    // neither can apply — the kernel would reject or ignore them. Hide the
    // whole camouflage category in that case.
    // NOTE: preference change listeners fire BEFORE the new value is
    // persisted to the cache, so this must use the values tracked by
    // updateView/updateTls — reading the cache here yields the previous
    // selection and inverts the behavior.
    private var currentNetworkType: String = "tcp"
    private var currentSecurityType: String = ""
    private var browserCapable: Boolean = false
    private var currentBrowser: Boolean = false
    private var currentGRPCFraming: Boolean = false
    private var xhttpModeBeforeRestriction: String = ""

    private fun updateCamouflageVisibility() {
        val isTLS = "tls" in currentSecurityType
        tlsCamouflageCategory.isVisible = isTLS && currentNetworkType != "quic"
    }

    private fun updateBrowserView() {
        val browser = browserCapable && currentBrowser && currentNetworkType == "xhttp"
        val modePreference = xhttpMode.preference as SimpleMenuPreference

        if (currentGRPCFraming) {
            modePreference.setEntries(R.array.xhttp_grpc_mode_entry)
            modePreference.setEntryValues(R.array.xhttp_grpc_mode_value)
        } else if (browserCapable && currentBrowser) {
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
            val resolved = resolveXHTTPMode(mode, browserCapable && currentBrowser, currentGRPCFraming)
            if (mode != resolved) {
                if (xhttpModeBeforeRestriction.isBlank()) xhttpModeBeforeRestriction = mode
            }
            // The same mode can have a different index after changing lists.
            modePreference.value = resolved
        }
        if (currentNetworkType == "xhttp") {
            path.preference.setTitle(if (currentGRPCFraming) R.string.grpc_service_name else R.string.xhttp_path)
        }
        val requiresBrowserTLS = browser && (currentGRPCFraming || modePreference.value == "stream-one")
        security.preference.isEnabled = !requiresBrowserTLS
        if (requiresBrowserTLS && currentSecurityType != "tls") {
            (security.preference as SimpleMenuPreference).value = "tls"
            updateTls("tls")
        }

        xhttpXmuxCategory.isEnabled = !browser
        allowInsecure.preference.isEnabled = !browser
        utlsFingerprint.preference.isEnabled = !browser
    }

}
