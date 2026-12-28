package com.stormneogeo.emulator.ui.emulator

import android.content.Context
import com.stormneogeo.emulator.netplay.UnifiedNetplay4ModeSection
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stormneogeo.emulator.R
import com.stormneogeo.emulator.data.NeogeoPrefs
import com.stormneogeo.emulator.ui.common.StormBottomBackBar
import com.stormneogeo.emulator.ui.common.StormDialogImmersiveEffect
import com.stormneogeo.emulator.ui.common.StormDsDialogScaffold
import com.stormneogeo.emulator.ui.common.StormDsPreferenceCategory
import com.stormneogeo.emulator.ui.common.bouncingClickable
import com.stormneogeo.emulator.ui.common.stormHorizontalSafePadding
import com.stormneogeo.emulator.ui.common.stormTopSystemBarPadding
import com.stormneogeo.emulator.ui.theme.SpaceGrotesk
import com.stormneogeo.emulator.ui.theme.WatermelonMono
import com.stormneogeo.emulator.ui.theme.watermelon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.stormgames.neogeo.NativeCore
import java.net.Inet4Address
import java.net.NetworkInterface

data class LinkStatusInfo(
    val mode: Int = NativeCore.LINK_NONE,
    val connected: Boolean = false,
    val playerId: Int = 0,
    val playerCount: Int = 1,
    val pingMs: Int = 0,
    val port: Int = 0,
    val roomName: String = "",
    val peerInfo: String = "",
    val statusText: String = "",
)

data class DiscoveredLanRoom(
    val hostIp: String,
    val port: Int,
    val mode: Int,
    val platform: Int,
    val playerCount: Int,
    val maxPlayers: Int,
    val roomName: String,
    val gameTitle: String,
)

fun parseLinkStatus(raw: String): LinkStatusInfo {
    val p = raw.split('\t')
    if (p.size < 9) return LinkStatusInfo(statusText = raw)
    return LinkStatusInfo(
        mode = p[0].toIntOrNull() ?: 0,
        connected = (p[1].toIntOrNull() ?: 0) != 0,
        playerId = p[2].toIntOrNull() ?: 0,
        playerCount = p[3].toIntOrNull() ?: 1,
        pingMs = p[4].toIntOrNull() ?: 0,
        port = p[5].toIntOrNull() ?: 0,
        roomName = p[6],
        peerInfo = p[7],
        statusText = p[8],
    )
}

fun parseDiscoveredRooms(raw: String): List<DiscoveredLanRoom> {
    if (raw.isBlank()) return emptyList()
    return raw.lineSequence().mapNotNull { line ->
        val p = line.split('\t')
        if (p.size < 8) return@mapNotNull null
        DiscoveredLanRoom(
            hostIp = p[0],
            port = p[1].toIntOrNull() ?: 54320,
            mode = p[2].toIntOrNull() ?: NativeCore.LINK_LAN_HOST,
            platform = p[3].toIntOrNull() ?: NativeCore.PLATFORM_NGP,
            playerCount = p[4].toIntOrNull() ?: 1,
            maxPlayers = p[5].toIntOrNull() ?: 4,
            roomName = p[6],
            gameTitle = p[7],
        )
    }.toList()
}

private fun resolveLocalIpv4Address(context: Context): String {
    return runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching "127.0.0.1"
        for (intf in interfaces) {
            if (!intf.isUp || intf.isLoopback) continue
            for (addr in intf.inetAddresses) {
                if (!addr.isLoopbackAddress && addr is Inet4Address) {
                    val ip = addr.hostAddress ?: continue
                    if (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")) {
                        return@runCatching ip
                    }
                }
            }
        }
        "127.0.0.1"
    }.getOrDefault(context.getString(R.string.mp_status_disconnected))
}

@Composable
fun MultiplayerHubOverlay(
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    var localIp by remember { mutableStateOf("...") }

    LaunchedEffect(Unit) {
        localIp = withContext(Dispatchers.IO) { resolveLocalIpv4Address(context) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        StormDialogImmersiveEffect()
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.bg,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header matching STORM NEOGEO MultiplayerScreen
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bg)
                        .stormTopSystemBarPadding()
                        .stormHorizontalSafePadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.greenDim)
                                .border(1.dp, colors.green.copy(alpha = 0.5f), RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Groups,
                                contentDescription = stringResource(R.string.mp_title),
                                tint = colors.green,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.mp_title),
                                color = colors.text,
                                fontFamily = SpaceGrotesk,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.set_multiplayer_summary),
                                color = colors.text3,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surface2)
                                .border(1.dp, colors.line, RoundedCornerShape(8.dp))
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = localIp,
                                color = colors.green,
                                fontFamily = WatermelonMono,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .stormHorizontalSafePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    MultiplayerPanelContent(nativeHandle = 0L)
                }

                StormBottomBackBar(
                    onBack = onDismiss,
                    backgroundColor = Color.Transparent,
                    showDivider = false,
                )
            }
        }
    }
}

@Composable
fun MultiplayerPanelContent(
    nativeHandle: Long,
    romTitle: String? = null,
    onStartLink: ((mode: Int, ip: String, port: Int, clockPort: Int, roomName: String) -> Int)? = null,
    onStopLink: (() -> Unit)? = null,
    onStatusRefresh: (() -> LinkStatusInfo)? = null,
) {
    val colors = watermelon
    val accent = colors.green
    val onAccent = if (accent.luminance() > 0.45f) Color(0xFF0B0F14) else Color.White
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cfg = NeogeoPrefs.coreConfigState.value
    val blockedLinkMsg = stringResource(R.string.ra_hardcore_blocked_link)

    var selectedCategory by remember { mutableIntStateOf(0) } // 0=LAN Link, 1=Wireless RFU, 2=IR, 3=Dolphin, 4=GB Printer, 5=Loopback
    var roomName by remember { mutableStateOf(cfg.mpRoomName) }
    var hostIp by remember { mutableStateOf(cfg.mpLastHostIp) }
    var portStr by remember { mutableStateOf(cfg.mpPort.toString()) }
    var dolphinIp by remember { mutableStateOf(cfg.mpDolphinIp) }
    var dolphinDataPort by remember { mutableStateOf(cfg.mpDolphinDataPort.toString()) }
    var dolphinClockPort by remember { mutableStateOf(cfg.mpDolphinClockPort.toString()) }

    var localIpAddress by remember { mutableStateOf("...") }
    LaunchedEffect(Unit) {
        localIpAddress = withContext(Dispatchers.IO) { resolveLocalIpv4Address(context) }
    }

    var status by remember { mutableStateOf(onStatusRefresh?.invoke() ?: LinkStatusInfo()) }
    var scanning by remember { mutableStateOf(false) }
    var rooms by remember { mutableStateOf<List<DiscoveredLanRoom>>(emptyList()) }
    var feedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(nativeHandle) {
        while (onStatusRefresh != null && isActive) {
            status = onStatusRefresh()
            delay(1000L)
        }
    }

    // Auto-poll LAN rooms when on LAN/Wireless/IR modes
    LaunchedEffect(selectedCategory) {
        if (selectedCategory in 0..2) {
            while (isActive) {
                val raw = withContext(Dispatchers.IO) {
                    runCatching { NativeCore.nativeLanDiscover(500) }.getOrDefault("")
                }
                rooms = parseDiscoveredRooms(raw)
                delay(2000L)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        UnifiedNetplay4ModeSection(nativeHandle = nativeHandle, romTitle = romTitle)

        // Live Status Card
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface2)
                .border(1.dp, colors.line, RoundedCornerShape(14.dp))
                .padding(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(if (status.mode != NativeCore.LINK_NONE && status.connected) Color(0xFF22C55E) else colors.red),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (status.mode == NativeCore.LINK_NONE) {
                        stringResource(R.string.mp_status_disconnected)
                    } else {
                        status.statusText.ifBlank { stringResource(R.string.mp_status_active_fmt, status.playerId + 1, status.playerCount) }
                    },
                    color = colors.text,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                )
                Text(
                    text = if (status.mode != NativeCore.LINK_NONE) {
                        "P${status.playerId + 1} | ${status.playerCount}P | ${status.pingMs} ms | ${status.peerInfo}"
                    } else {
                        "IP: $localIpAddress" + if (!romTitle.isNullOrBlank()) " - $romTitle" else ""
                    },
                    color = accent,
                    fontFamily = WatermelonMono,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (status.mode != NativeCore.LINK_NONE && onStopLink != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.red.copy(alpha = 0.2f))
                        .border(1.dp, colors.red, RoundedCornerShape(9.dp))
                        .clickable {
                            onStopLink()
                            status = onStatusRefresh?.invoke() ?: LinkStatusInfo()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.LinkOff, contentDescription = stringResource(R.string.mp_disconnect), tint = colors.red, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.mp_disconnect), color = colors.red, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Quick Action Hub Cards (2-column grid matching STORM NEOGEO HubActionCard)
        val modes = listOf(
            Triple(0, Icons.Filled.Cable, R.string.mp_mode_lan_link),
            Triple(1, Icons.Filled.Wifi, R.string.mp_mode_wireless),
            Triple(2, Icons.Filled.Sensors, R.string.mp_mode_ir),
            Triple(3, Icons.Filled.SportsEsports, R.string.mp_mode_dolphin),
            Triple(4, Icons.Filled.Print, R.string.mp_mode_printer),
            Triple(5, Icons.Filled.Router, R.string.mp_mode_loopback),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            modes.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pair.forEach { (idx, icon, titleRes) ->
                        HubActionCard(
                            title = stringResource(titleRes),
                            icon = icon,
                            selected = selectedCategory == idx,
                            onClick = { selectedCategory = idx; feedback = null },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Mode-Specific Controls (DS NetplayLobbyDialog style with BasicTextField boxes)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(colors.surface2)
                .border(1.dp, colors.line, RoundedCornerShape(15.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (selectedCategory) {
                0, 1, 2 -> {
                    val hostMode = when (selectedCategory) {
                        1 -> NativeCore.LINK_WIRELESS_HOST
                        2 -> NativeCore.LINK_RELAY_HOST
                        else -> NativeCore.LINK_LAN_HOST
                    }
                    val clientMode = when (selectedCategory) {
                        1 -> NativeCore.LINK_WIRELESS_CLIENT
                        2 -> NativeCore.LINK_RELAY_CLIENT
                        else -> NativeCore.LINK_LAN_CLIENT
                    }

                    DsLobbyInputBox(
                        value = roomName,
                        onValueChange = { roomName = it },
                        placeholder = stringResource(R.string.mp_room_name),
                        accent = accent,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DsLobbyInputBox(
                            value = hostIp,
                            onValueChange = { hostIp = it.trim() },
                            placeholder = stringResource(R.string.mp_host_ip),
                            accent = accent,
                            modifier = Modifier.weight(1.7f),
                        )
                        DsLobbyInputBox(
                            value = portStr,
                            onValueChange = { portStr = it.filter { ch -> ch.isDigit() } },
                            placeholder = stringResource(R.string.mp_port),
                            accent = accent,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.88f), accent)))
                                .bouncingClickable {
                                    val p = portStr.toIntOrNull() ?: 54320
                                    NeogeoPrefs.updateCoreConfig { it.copy(mpRoomName = roomName, mpPort = p) }
                                    if (onStartLink != null) {
                                        val rc = onStartLink(hostMode, "", p, 49420, roomName)
                                        status = onStatusRefresh?.invoke() ?: status
                                        feedback = when (rc) {
                                            0 -> context.getString(R.string.mp_hosted_fmt, p)
                                            NativeCore.STORM_ERR_HARDCORE_BLOCKED -> blockedLinkMsg
                                            else -> context.getString(R.string.mp_host_failed_fmt, p)
                                        }
                                    } else {
                                        feedback = context.getString(R.string.mp_saved_launch_host)
                                    }
                                }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.mp_host_room),
                                color = onAccent,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.bg)
                                .border(1.dp, accent, RoundedCornerShape(11.dp))
                                .bouncingClickable {
                                    val p = portStr.toIntOrNull() ?: 54320
                                    NeogeoPrefs.updateCoreConfig { it.copy(mpLastHostIp = hostIp, mpPort = p) }
                                    if (onStartLink != null) {
                                        scope.launch {
                                            val rc = withContext(Dispatchers.IO) { onStartLink(clientMode, hostIp.trim(), p, 49420, "") }
                                            status = onStatusRefresh?.invoke() ?: status
                                            feedback = when (rc) {
                                                0 -> context.getString(R.string.mp_connected_fmt, hostIp, p)
                                                NativeCore.STORM_ERR_HARDCORE_BLOCKED -> blockedLinkMsg
                                                else -> context.getString(R.string.mp_connect_failed_fmt, hostIp, p)
                                            }
                                        }
                                    } else {
                                        feedback = context.getString(R.string.mp_saved_launch_join)
                                    }
                                }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.mp_join_room),
                                color = accent,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                            )
                        }
                    }

                    // Discovered Rooms Header + Manual Scan Trigger
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${stringResource(R.string.mp_scan_lan)} (${rooms.size})",
                            color = colors.text,
                            fontFamily = SpaceGrotesk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(colors.bg)
                                .border(1.dp, colors.line, RoundedCornerShape(9.dp))
                                .bouncingClickable(enabled = !scanning) {
                                    scope.launch {
                                        scanning = true
                                        feedback = null
                                        val raw = withContext(Dispatchers.IO) {
                                            runCatching { NativeCore.nativeLanDiscover(800) }.getOrDefault("")
                                        }
                                        rooms = parseDiscoveredRooms(raw)
                                        scanning = false
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (scanning) {
                                CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(13.dp))
                            } else {
                                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.mp_scan_lan), tint = accent, modifier = Modifier.size(14.dp))
                            }
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.refresh),
                                color = colors.text,
                                fontFamily = SpaceGrotesk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    if (rooms.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.bg.copy(alpha = 0.6f))
                                .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.mp_no_rooms),
                                color = colors.text2,
                                fontFamily = WatermelonMono,
                                fontSize = 10.5.sp,
                            )
                        }
                    } else {
                        rooms.forEach { r ->
                            LanRoomCard(
                                room = r,
                                accent = accent,
                                onAccent = onAccent,
                                onJoin = {
                                    hostIp = r.hostIp
                                    portStr = r.port.toString()
                                    NeogeoPrefs.updateCoreConfig { it.copy(mpLastHostIp = r.hostIp, mpPort = r.port) }
                                    if (onStartLink != null) {
                                        scope.launch {
                                            val joinMode = when (r.mode) {
                                                NativeCore.LINK_WIRELESS_HOST -> NativeCore.LINK_WIRELESS_CLIENT
                                                NativeCore.LINK_RELAY_HOST -> NativeCore.LINK_RELAY_CLIENT
                                                else -> NativeCore.LINK_LAN_CLIENT
                                            }
                                            val rc = withContext(Dispatchers.IO) { onStartLink(joinMode, r.hostIp, r.port, 49420, "") }
                                            status = onStatusRefresh?.invoke() ?: status
                                            feedback = when (rc) {
                                                0 -> context.getString(R.string.mp_joined_fmt, r.roomName)
                                                NativeCore.STORM_ERR_HARDCORE_BLOCKED -> blockedLinkMsg
                                                else -> context.getString(R.string.mp_conn_failed)
                                            }
                                        }
                                    } else {
                                        feedback = context.getString(R.string.mp_saved_launch_join)
                                    }
                                },
                            )
                        }
                    }
                }

                3 -> {
                    DsLobbyInputBox(
                        value = dolphinIp,
                        onValueChange = { dolphinIp = it.trim() },
                        placeholder = stringResource(R.string.mp_dolphin_ip),
                        accent = accent,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DsLobbyInputBox(
                            value = dolphinDataPort,
                            onValueChange = { dolphinDataPort = it.filter { c -> c.isDigit() } },
                            placeholder = stringResource(R.string.mp_dolphin_data_port),
                            accent = accent,
                            modifier = Modifier.weight(1f),
                        )
                        DsLobbyInputBox(
                            value = dolphinClockPort,
                            onValueChange = { dolphinClockPort = it.filter { c -> c.isDigit() } },
                            placeholder = stringResource(R.string.mp_dolphin_clock_port),
                            accent = accent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(accent)
                            .bouncingClickable {
                                val dp = dolphinDataPort.toIntOrNull() ?: 54970
                                val cp = dolphinClockPort.toIntOrNull() ?: 49420
                                NeogeoPrefs.updateCoreConfig { it.copy(mpDolphinIp = dolphinIp, mpDolphinDataPort = dp, mpDolphinClockPort = cp) }
                                if (onStartLink != null) {
                                    scope.launch {
                                        val rc = withContext(Dispatchers.IO) { onStartLink(NativeCore.LINK_BRIDGE, dolphinIp.trim(), dp, cp, "") }
                                        status = onStatusRefresh?.invoke() ?: status
                                        feedback = when (rc) {
                                            0 -> context.getString(R.string.mp_dolphin_connected)
                                            NativeCore.STORM_ERR_HARDCORE_BLOCKED -> blockedLinkMsg
                                            else -> context.getString(R.string.mp_dolphin_connect_failed)
                                        }
                                    }
                                } else {
                                    feedback = context.getString(R.string.mp_dolphin_saved)
                                }
                            }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.mp_join_room),
                            color = onAccent,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }

                4 -> {
                    Text(
                        text = stringResource(R.string.mp_printer_desc),
                        color = colors.text2,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(accent)
                            .bouncingClickable {
                                if (onStartLink != null) {
                                    val rc = onStartLink(NativeCore.LINK_SNAPSHOT, "", 0, 0, "")
                                    status = onStatusRefresh?.invoke() ?: status
                                    feedback = if (rc == 0) context.getString(R.string.mp_printer_attached) else context.getString(R.string.mp_printer_failed)
                                } else {
                                    feedback = context.getString(R.string.mp_printer_saved)
                                }
                            }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.mp_mode_printer),
                            color = onAccent,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }

                5 -> {
                    Text(
                        text = stringResource(R.string.mp_loopback_desc),
                        color = colors.text2,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(accent)
                            .bouncingClickable {
                                if (onStartLink != null) {
                                    val rc = onStartLink(NativeCore.LINK_LOCAL_LOOPBACK, "127.0.0.1", 0, 0, context.getString(R.string.mp_local_room))
                                    status = onStatusRefresh?.invoke() ?: status
                                    feedback = when (rc) {
                                        0 -> context.getString(R.string.mp_loopback_active)
                                        NativeCore.STORM_ERR_HARDCORE_BLOCKED -> blockedLinkMsg
                                        else -> context.getString(R.string.mp_loopback_failed)
                                    }
                                } else {
                                    feedback = context.getString(R.string.mp_loopback_saved)
                                }
                            }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.mp_mode_loopback),
                            color = onAccent,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            feedback?.let { msg ->
                Text(
                    text = msg,
                    color = accent,
                    fontFamily = WatermelonMono,
                    fontSize = 11.5.sp,
                )
            }
        }
    }
}

@Composable
private fun HubActionCard(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    val shape = RoundedCornerShape(14.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.green.copy(alpha = 0.16f) else colors.surface2)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.green else colors.line,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) colors.green.copy(alpha = 0.22f) else colors.bg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.green else colors.text2,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(9.dp))
        Text(
            text = title,
            color = if (selected) colors.green else colors.text,
            fontFamily = SpaceGrotesk,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            lineHeight = 14.sp,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DsLobbyInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.bg)
            .border(
                width = 1.dp,
                color = if (value.isNotEmpty()) accent.copy(alpha = 0.55f) else colors.line,
                shape = RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 11.dp, vertical = 10.dp),
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = colors.text3,
                fontFamily = WatermelonMono,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = colors.text,
                fontFamily = WatermelonMono,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            cursorBrush = SolidColor(accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LanRoomCard(
    room: DiscoveredLanRoom,
    accent: Color,
    onAccent: Color,
    onJoin: () -> Unit,
) {
    val colors = watermelon
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(colors.bg)
            .border(1.dp, colors.line, RoundedCornerShape(15.dp))
            .clickable(onClick = onJoin)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f))
                .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Wifi,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = room.roomName.ifBlank { room.hostIp },
                color = colors.text,
                fontFamily = SpaceGrotesk,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${room.gameTitle} - ${room.hostIp}:${room.port}",
                color = colors.text2,
                fontFamily = WatermelonMono,
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${room.playerCount}/${room.maxPlayers}P",
                color = accent,
                fontFamily = WatermelonMono,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(accent)
                .bouncingClickable(onClick = onJoin)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Text(
                text = stringResource(R.string.mp_join_room),
                color = onAccent,
                fontFamily = SpaceGrotesk,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun MultiplayerDialog(
    nativeHandle: Long,
    romTitle: String? = null,
    onStartLink: ((mode: Int, ip: String, port: Int, clockPort: Int, roomName: String) -> Int)? = null,
    onStopLink: (() -> Unit)? = null,
    onStatusRefresh: (() -> LinkStatusInfo)? = null,
    onDismiss: () -> Unit,
) {
    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.mp_title),
        subtitle = romTitle ?: stringResource(R.string.set_multiplayer_summary),
        icon = Icons.Filled.Wifi,
        maxWidth = 760.dp,
        maxHeightFraction = 0.85f,
        showBottomBackButton = true,
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            MultiplayerPanelContent(
                nativeHandle = nativeHandle,
                romTitle = romTitle,
                onStartLink = onStartLink,
                onStopLink = onStopLink,
                onStatusRefresh = onStatusRefresh,
            )
        }
    }
}
